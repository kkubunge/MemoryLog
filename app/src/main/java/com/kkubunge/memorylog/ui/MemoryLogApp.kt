package com.kkubunge.memorylog.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.kkubunge.memorylog.data.MemoryLogRepository
import com.kkubunge.memorylog.model.CategoryDefaults
import com.kkubunge.memorylog.model.MemoFormat
import com.kkubunge.memorylog.model.MemoItem
import com.kkubunge.memorylog.ui.detail.MemoDetailScreen
import com.kkubunge.memorylog.ui.editor.MemoEditorScreen
import com.kkubunge.memorylog.ui.feed.MemoFeedScreen
import com.kkubunge.memorylog.ui.settings.SettingsScreen
import com.kkubunge.memorylog.ui.theme.MemoryLogTheme
import com.kkubunge.memorylog.update.AppUpdater
import com.kkubunge.memorylog.util.SetupCodeCodec
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private sealed interface ScreenRoute {
    data object Home : ScreenRoute
    data class Detail(val memoId: String) : ScreenRoute
    data class Editor(
        val memoId: String? = null,
        val initialText: String = "",
        val initialImageUris: List<Uri> = emptyList(),
    ) : ScreenRoute
}

@Composable
fun MemoryLogApp(
    repository: MemoryLogRepository,
    updater: AppUpdater,
    incomingShareFlow: StateFlow<IncomingSharePayload?>,
    onConsumeShare: () -> Unit,
    incomingSetupFlow: StateFlow<IncomingSetupLink?>,
    onConsumeSetup: () -> Unit,
    resumeTickFlow: StateFlow<Long>,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val memos by repository.memos.collectAsState()
    val allCategories = remember(memos) { CategoryDefaults.allSelectableCategories(memos) }
    val settings by repository.settings.collectAsState()
    val syncStatus by repository.syncStatus.collectAsState()
    val lastSyncedAt by repository.lastSyncedAt.collectAsState()
    val updateState by updater.state.collectAsState()

    val incomingShare by incomingShareFlow.collectAsState()
    val incomingSetup by incomingSetupFlow.collectAsState()
    val resumeTick by resumeTickFlow.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var currentRoute by remember { mutableStateOf<ScreenRoute>(ScreenRoute.Home) }

    val showMessage: (String) -> Unit = remember {
        { msg ->
            scope.launch {
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    // 앱 시작 시 자동 업데이트 확인
    LaunchedEffect(settings.autoCheckUpdateOnLaunch) {
        if (settings.autoCheckUpdateOnLaunch) {
            updater.checkForUpdate(silentIfUpToDate = true)
        }
    }

    // 앱 시작 및 포그라운드 복귀 시 자동 동기화
    LaunchedEffect(resumeTick, settings.token, settings.autoSyncOnResume) {
        if (settings.token.isNotBlank() && settings.autoSyncOnResume) {
            repository.syncNow()
        }
    }

    // 외부 앱 공유 수신 시 메모 작성 화면 자동 오픈
    LaunchedEffect(incomingShare) {
        val share = incomingShare ?: return@LaunchedEffect
        currentRoute = ScreenRoute.Editor(
            memoId = null,
            initialText = share.text,
            initialImageUris = share.imageUris,
        )
        onConsumeShare()
    }

    // memorylog://setup?data=... 딥링크 수신 시 자동 설정 적용
    LaunchedEffect(incomingSetup) {
        val setup = incomingSetup ?: return@LaunchedEffect
        val decoded = SetupCodeCodec.decode(setup.rawUri)
        if (decoded != null) {
            repository.updateSettings(
                settings.copy(
                    repo = decoded.repo,
                    branch = decoded.branch,
                    token = decoded.token,
                ),
            )
            selectedTab = 0
            currentRoute = ScreenRoute.Home
            repository.syncNow().fold(
                onSuccess = { cnt -> showMessage("빠른 연결 완료! 메모 ${cnt}건을 동기화했습니다.") },
                onFailure = { err -> showMessage("설정은 적용되었으나 동기화 실패: ${err.message}") },
            )
        } else {
            showMessage("올바르지 않은 빠른 연결 링크입니다.")
        }
        onConsumeSetup()
    }

    // 시스템 뒤로가기(제스처/하드웨어 버튼) 처리: 메인 메모 화면에서만 앱 종료
    val canNavigateBack = currentRoute !is ScreenRoute.Home || selectedTab != 0
    BackHandler(enabled = canNavigateBack) {
        when (val route = currentRoute) {
            is ScreenRoute.Editor -> {
                currentRoute = if (route.memoId != null) {
                    ScreenRoute.Detail(route.memoId)
                } else {
                    selectedTab = 0
                    ScreenRoute.Home
                }
            }
            is ScreenRoute.Detail -> {
                selectedTab = 0
                currentRoute = ScreenRoute.Home
            }
            is ScreenRoute.Home -> {
                selectedTab = 0
            }
        }
    }

    MemoryLogTheme {
        when (val route = currentRoute) {
            is ScreenRoute.Editor -> {
                val targetMemo = route.memoId?.let { id -> memos.firstOrNull { it.id == id } }
                Box(modifier = Modifier.fillMaxSize()) {
                    MemoEditorScreen(
                        existingMemo = targetMemo,
                        existingCategories = allCategories,
                        initialText = route.initialText,
                        initialImageUris = route.initialImageUris,
                        repository = repository,
                        onSaved = { saved ->
                            currentRoute = ScreenRoute.Detail(saved.id)
                            showMessage("메모를 저장하고 동기화했습니다.")
                        },
                        onBack = {
                            currentRoute = if (targetMemo != null) {
                                ScreenRoute.Detail(targetMemo.id)
                            } else {
                                ScreenRoute.Home
                            }
                        },
                        onShowMessage = showMessage,
                    )
                    SnackbarHost(hostState = snackbarHostState)
                }
            }

            is ScreenRoute.Detail -> {
                val memo = memos.firstOrNull { it.id == route.memoId }
                if (memo == null) {
                    currentRoute = ScreenRoute.Home
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        MemoDetailScreen(
                            memo = memo,
                            allCategories = allCategories,
                            repository = repository,
                            onBack = { currentRoute = ScreenRoute.Home },
                            onEdit = { target -> currentRoute = ScreenRoute.Editor(memoId = target.id) },
                            onTogglePin = { target ->
                                scope.launch { repository.togglePin(target) }
                            },
                            onUpdateContent = { target, updatedContent ->
                                scope.launch {
                                    repository.updateContentOnly(target, updatedContent)
                                        .onFailure { err -> showMessage(err.message ?: "저장 실패") }
                                }
                            },
                            onToggleFormat = { target ->
                                val nextFormat = if (MemoFormat.fromCode(target.format) == MemoFormat.MARKDOWN) {
                                    MemoFormat.TEXT
                                } else {
                                    MemoFormat.MARKDOWN
                                }
                                scope.launch {
                                    repository.updateFormat(target, nextFormat).onSuccess {
                                        showMessage("포맷을 '${nextFormat.label}'(으)로 변경했습니다.")
                                    }.onFailure { err ->
                                        showMessage(err.message ?: "포맷 변경 실패")
                                    }
                                }
                            },
                            onChangeCategory = { target, newCat ->
                                scope.launch {
                                    repository.updateCategory(target, newCat).onSuccess {
                                        showMessage("카테고리를 '${CategoryDefaults.displayName(newCat)}'(으)로 변경했습니다.")
                                    }.onFailure { err ->
                                        showMessage(err.message ?: "카테고리 변경 실패")
                                    }
                                }
                            },
                            onDeleted = { currentRoute = ScreenRoute.Home },
                            onShowMessage = showMessage,
                        )
                        SnackbarHost(hostState = snackbarHostState)
                    }
                }
            }

            is ScreenRoute.Home -> {
                Scaffold(
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    floatingActionButton = {
                        if (selectedTab == 0) {
                            FloatingActionButton(
                                onClick = { currentRoute = ScreenRoute.Editor() },
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "새 메모")
                            }
                        }
                    },
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.Default.Notes, contentDescription = null) },
                                label = { Text("메모") },
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                label = { Text("동기화·설정") },
                            )
                        }
                    },
                ) { innerPadding ->
                    if (selectedTab == 0) {
                        MemoFeedScreen(
                            memos = memos,
                            syncStatus = syncStatus,
                            lastSyncedAt = lastSyncedAt,
                            updateState = updateState,
                            skippedUpdateVersionCode = settings.skippedUpdateVersionCode,
                            repository = repository,
                            onRefresh = {
                                scope.launch {
                                    repository.syncNow(forceRefresh = true).onFailure { err ->
                                        showMessage(err.message ?: "동기화 실패")
                                    }
                                }
                            },
                            onOpenMemo = { memo: MemoItem ->
                                currentRoute = ScreenRoute.Detail(memo.id)
                            },
                            onTogglePin = { memo: MemoItem ->
                                scope.launch { repository.togglePin(memo) }
                            },
                            onOpenSettings = { selectedTab = 1 },
                            onStartUpdate = { updater.startDownloadAndInstall(it) },
                            onRetryInstall = { info, path -> updater.triggerInstallAgain(info, path) },
                            onOpenPermissionSettings = { updater.openUnknownSourcesSettings(context) },
                            onSkipUpdate = { code -> repository.setSkippedUpdateVersionCode(code) },
                            onShowMessage = showMessage,
                            modifier = Modifier.padding(innerPadding),
                        )
                    } else {
                        SettingsScreen(
                            settings = settings,
                            updateState = updateState,
                            repository = repository,
                            onCheckUpdate = { updater.checkForUpdate(silentIfUpToDate = false) },
                            onStartUpdate = { updater.startDownloadAndInstall(it) },
                            onRetryInstall = { info, path -> updater.triggerInstallAgain(info, path) },
                            onOpenPermissionSettings = { updater.openUnknownSourcesSettings(context) },
                            onShowMessage = showMessage,
                            modifier = Modifier.padding(innerPadding),
                        )
                    }
                }
            }
        }
    }
}

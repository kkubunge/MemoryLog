package com.kkubunge.memorylog.ui.settings

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.kkubunge.memorylog.data.MemoryLogRepository
import com.kkubunge.memorylog.model.SetupPayload
import com.kkubunge.memorylog.model.SyncSettings
import com.kkubunge.memorylog.ui.components.UpdateCenterCard
import com.kkubunge.memorylog.ui.feed.copyToClipboard
import com.kkubunge.memorylog.update.RemoteVersionInfo
import com.kkubunge.memorylog.update.UpdateUiState
import com.kkubunge.memorylog.util.SetupCodeCodec
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: SyncSettings,
    updateState: UpdateUiState,
    repository: MemoryLogRepository,
    onCheckUpdate: () -> Unit,
    onStartUpdate: (RemoteVersionInfo) -> Unit,
    onRetryInstall: (RemoteVersionInfo, String) -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var repo by remember(settings.repo) { mutableStateOf(settings.repo) }
    var branch by remember(settings.branch) { mutableStateOf(settings.branch) }
    var token by remember(settings.token) { mutableStateOf(settings.token) }
    var deviceName by remember(settings.deviceName) { mutableStateOf(settings.deviceName) }
    var autoSyncOnResume by remember(settings.autoSyncOnResume) { mutableStateOf(settings.autoSyncOnResume) }
    var showToken by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("동기화 및 설정", fontWeight = FontWeight.Bold) },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. GitHub Private Repo 연결 카드
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "GitHub 비공개 저장소 동기화",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Text(
                        text = "메모와 이미지는 본인의 비공개 저장소에 암호화 통신(HTTPS)으로 저장됩니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = repo,
                        onValueChange = { repo = it },
                        label = { Text("데이터 저장소 (owner/repo)") },
                        placeholder = { Text("kkubunge/MemoryLog-Data") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = branch,
                            onValueChange = { branch = it },
                            label = { Text("브랜치") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = deviceName,
                            onValueChange = { deviceName = it },
                            label = { Text("내 기기 이름") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f),
                        )
                    }

                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("GitHub Personal Access Token") },
                        singleLine = true,
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "토큰 보기",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (!statusText.isNullOrBlank()) {
                        Text(
                            text = statusText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    Button(
                        onClick = {
                            if (token.isBlank()) {
                                onShowMessage("GitHub 토큰을 입력해 주세요.")
                                return@Button
                            }
                            scope.launch {
                                isTesting = true
                                statusText = null
                                repository.testConnection(repo, token).fold(
                                    onSuccess = { info ->
                                        repository.updateSettings(
                                            settings.copy(
                                                repo = info.fullName,
                                                branch = branch.ifBlank { info.defaultBranch },
                                                token = token.trim(),
                                                deviceName = deviceName.trim(),
                                                autoSyncOnResume = autoSyncOnResume,
                                            ),
                                        )
                                        val syncRes = repository.syncNow()
                                        isTesting = false
                                        val privLabel = if (info.isPrivate) "비공개" else "공개"
                                        statusText = "연결 성공 (${info.fullName} · $privLabel)"
                                        syncRes.onSuccess { cnt ->
                                            onShowMessage("연결 및 동기화 완료 ($cnt 건)")
                                        }.onFailure { err ->
                                            onShowMessage("연결됨 · 동기화 참고: ${err.message}")
                                        }
                                    },
                                    onFailure = { err ->
                                        isTesting = false
                                        statusText = err.message
                                        onShowMessage(err.message ?: "연결 테스트 실패")
                                    },
                                )
                            }
                        },
                        enabled = !isTesting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("연결 테스트 및 저장 · 즉시 동기화")
                    }

                    OutlinedButton(
                        onClick = {
                            if (token.isBlank()) {
                                onShowMessage("먼저 GitHub 토큰을 입력해 주세요.")
                                return@OutlinedButton
                            }
                            scope.launch {
                                isTesting = true
                                repository.createPrivateRepo(repo, token).fold(
                                    onSuccess = { info ->
                                        repo = info.fullName
                                        branch = info.defaultBranch
                                        repository.updateSettings(
                                            settings.copy(
                                                repo = info.fullName,
                                                branch = info.defaultBranch,
                                                token = token.trim(),
                                                deviceName = deviceName.trim(),
                                                autoSyncOnResume = autoSyncOnResume,
                                            ),
                                        )
                                        isTesting = false
                                        statusText = "비공개 저장소 생성 완료: ${info.fullName}"
                                        onShowMessage("비공개 저장소(${info.fullName})를 생성했습니다.")
                                    },
                                    onFailure = { err ->
                                        isTesting = false
                                        statusText = err.message
                                        onShowMessage(err.message ?: "저장소 생성 실패")
                                    },
                                )
                            }
                        },
                        enabled = !isTesting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("비공개 데이터 저장소 새로 만들기")
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "앱 복귀 시 자동 동기화",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "앱을 열거나 다시 돌아올 때 최신 메모를 가져옵니다.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = autoSyncOnResume,
                            onCheckedChange = { checked ->
                                autoSyncOnResume = checked
                                repository.updateSettings(settings.copy(autoSyncOnResume = checked))
                            },
                        )
                    }
                }
            }

            // 2. PC ↔ 폰 빠른 연결 카드
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = "PC ↔ 폰 빠른 설정 코드",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Text(
                        text = "PC 웹의 [폰 연결 코드 복사]로 만든 코드를 클립보드에서 바로 붙여넣거나, 현재 폰 설정을 복사해 PC에 넘길 수 있습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clipText = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                                val decoded = SetupCodeCodec.decode(clipText)
                                if (decoded == null) {
                                    onShowMessage("클립보드에서 올바른 MemoryLog 설정 코드를 찾지 못했습니다.")
                                } else {
                                    repo = decoded.repo
                                    branch = decoded.branch
                                    token = decoded.token
                                    repository.updateSettings(
                                        settings.copy(
                                            repo = decoded.repo,
                                            branch = decoded.branch,
                                            token = decoded.token,
                                            deviceName = deviceName.trim(),
                                            autoSyncOnResume = autoSyncOnResume,
                                        ),
                                    )
                                    scope.launch {
                                        repository.syncNow()
                                    }
                                    onShowMessage("설정 코드를 적용하고 동기화를 시작했습니다.")
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("코드 붙여넣기")
                        }

                        OutlinedButton(
                            onClick = {
                                if (token.isBlank()) {
                                    onShowMessage("먼저 토큰을 입력해 주세요.")
                                    return@OutlinedButton
                                }
                                val code = SetupCodeCodec.encodeToDeepLink(
                                    SetupPayload(
                                        repo = repo.trim(),
                                        branch = branch.trim().ifBlank { "main" },
                                        token = token.trim(),
                                    ),
                                )
                                copyToClipboard(context, code)
                                onShowMessage("빠른 연결 코드를 클립보드에 복사했습니다.")
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("코드 복사")
                        }
                    }
                }
            }

            // 3. 인앱 업데이터 카드
            UpdateCenterCard(
                updateState = updateState,
                autoCheckOnLaunch = settings.autoCheckUpdateOnLaunch,
                onCheckUpdate = onCheckUpdate,
                onStartUpdate = onStartUpdate,
                onRetryInstall = onRetryInstall,
                onOpenPermissionSettings = onOpenPermissionSettings,
                onToggleAutoCheck = { enabled -> repository.setAutoCheckUpdateOnLaunch(enabled) },
            )

            // 4. 캐시 정리
            OutlinedButton(
                onClick = {
                    repository.clearLocalCache()
                    onShowMessage("로컬 메모·이미지 캐시를 초기화했습니다. 다시 동기화하면 원격에서 내려받습니다.")
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("로컬 캐시 초기화")
            }
        }
    }
}

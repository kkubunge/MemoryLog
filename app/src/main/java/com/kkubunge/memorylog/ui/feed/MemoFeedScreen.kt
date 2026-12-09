package com.kkubunge.memorylog.ui.feed

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kkubunge.memorylog.data.MemoryLogRepository
import com.kkubunge.memorylog.model.CategoryDefaults
import com.kkubunge.memorylog.model.DeviceFilter
import com.kkubunge.memorylog.model.MemoFilterLogic
import com.kkubunge.memorylog.model.MemoFormat
import com.kkubunge.memorylog.model.MemoImageRef
import com.kkubunge.memorylog.model.MemoItem
import com.kkubunge.memorylog.model.SyncStatus
import com.kkubunge.memorylog.ui.components.UpdateBannerCard
import com.kkubunge.memorylog.update.RemoteVersionInfo
import com.kkubunge.memorylog.update.UpdateUiState
import com.kkubunge.memorylog.util.MarkdownParser
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoFeedScreen(
    memos: List<MemoItem>,
    syncStatus: SyncStatus,
    lastSyncedAt: Long,
    updateState: UpdateUiState,
    skippedUpdateVersionCode: Int,
    repository: MemoryLogRepository,
    onRefresh: () -> Unit,
    onOpenMemo: (MemoItem) -> Unit,
    onTogglePin: (MemoItem) -> Unit,
    onOpenSettings: () -> Unit,
    onStartUpdate: (RemoteVersionInfo) -> Unit,
    onRetryInstall: (RemoteVersionInfo, String) -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onSkipUpdate: (Int) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var deviceFilter by remember { mutableStateOf(DeviceFilter.ALL) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var groupByCategory by remember { mutableStateOf(false) }
    val collapsedCategories = remember { mutableStateMapOf<String, Boolean>() }

    // 실제 메모가 존재하는 카테고리 목록 + 건수
    val categoryCounts = remember(memos) {
        val counts = linkedMapOf<String, Int>()
        for (memo in memos) {
            val key = memo.category.trim()
            counts[key] = (counts[key] ?: 0) + 1
        }
        val presetOrder = CategoryDefaults.presets.withIndex().associate { it.value to it.index }
        counts.entries.sortedWith(
            compareBy<Map.Entry<String, Int>>(
                { it.key.isBlank() },
                { presetOrder[it.key] ?: Int.MAX_VALUE },
                { it.key },
            ),
        ).map { it.key to it.value }
    }

    val allTags = remember(memos) {
        memos.flatMap { it.tags }.distinct().sorted()
    }
    val filteredMemos = remember(memos, searchQuery, deviceFilter, selectedTag, selectedCategory) {
        MemoFilterLogic.filterMemos(
            memos = memos,
            query = searchQuery,
            deviceFilter = deviceFilter,
            selectedTag = selectedTag,
            selectedCategory = selectedCategory,
        )
    }
    val groupedMemos = remember(filteredMemos, groupByCategory) {
        if (groupByCategory) MemoFilterLogic.groupByCategory(filteredMemos) else emptyList()
    }

    val isSyncing = syncStatus is SyncStatus.Syncing

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = "MemoryLog",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = formatSyncSubtitle(syncStatus, lastSyncedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (syncStatus is SyncStatus.Error) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = {
                        groupByCategory = !groupByCategory
                        onShowMessage(
                            if (groupByCategory) "카테고리별 묶어보기" else "최신순 목록 보기",
                        )
                    },
                ) {
                    Icon(
                        imageVector = if (groupByCategory) Icons.Default.ViewAgenda else Icons.Default.FolderCopy,
                        contentDescription = "카테고리별 보기 전환",
                        tint = if (groupByCategory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { showSearch = !showSearch }) {
                    Icon(
                        imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = "검색",
                    )
                }
                IconButton(onClick = onRefresh, enabled = !isSyncing) {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "동기화")
                    }
                }
            },
        )

        if (showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text("제목, 본문, 카테고리, 태그, 기기 검색...") },
                singleLine = true,
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "지우기")
                        }
                    }
                },
            )
        }

        // 카테고리 필터 칩 행
        if (categoryCounts.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("전체 (${memos.size})") },
                )
                categoryCounts.forEach { (catKey, count) ->
                    val label = CategoryDefaults.displayName(catKey)
                    FilterChip(
                        selected = selectedCategory == catKey,
                        onClick = {
                            selectedCategory = if (selectedCategory == catKey) null else catKey
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                        },
                        label = { Text("$label ($count)") },
                    )
                }
            }
        }

        // 기기·속성·태그 필터 칩 행
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DeviceFilter.entries.forEach { filter ->
                FilterChip(
                    selected = deviceFilter == filter && selectedTag == null,
                    onClick = {
                        deviceFilter = filter
                        selectedTag = null
                    },
                    label = { Text(filter.label) },
                )
            }
            allTags.forEach { tag ->
                FilterChip(
                    selected = selectedTag == tag,
                    onClick = {
                        selectedTag = if (selectedTag == tag) null else tag
                    },
                    label = { Text("#$tag") },
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = isSyncing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "update_banner") {
                    UpdateBannerCard(
                        updateState = updateState,
                        skippedVersionCode = skippedUpdateVersionCode,
                        onStartUpdate = onStartUpdate,
                        onRetryInstall = onRetryInstall,
                        onOpenPermissionSettings = onOpenPermissionSettings,
                        onSkipVersion = onSkipUpdate,
                    )
                }

                if (syncStatus is SyncStatus.NeedsConfig) {
                    item(key = "needs_config") {
                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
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
                                        imageVector = Icons.Default.SyncProblem,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = "GitHub 동기화 연결이 필요합니다",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Text(
                                    text = "비공개 데이터 저장소(kkubunge/MemoryLog-Data)와 토큰을 설정하면 폰과 PC 간 메모·사진이 즉시 동기화됩니다.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = onOpenSettings,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Default.Settings, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("동기화 설정하기")
                                }
                            }
                        }
                    }
                }

                if (filteredMemos.isEmpty()) {
                    item(key = "empty_state") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (memos.isEmpty()) "아직 저장된 메모가 없습니다" else "조건에 맞는 메모가 없습니다",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "오른쪽 아래 + 버튼을 눌러 첫 메모를 남겨보세요.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else if (groupByCategory) {
                    groupedMemos.forEach { (categoryName, catMemos) ->
                        val isCollapsed = collapsedCategories[categoryName] == true
                        item(key = "header_$categoryName") {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        collapsedCategories[categoryName] = !isCollapsed
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = categoryName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = "${catMemos.size}건",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                        contentDescription = if (isCollapsed) "펼치기" else "접기",
                                    )
                                }
                            }
                        }

                        if (!isCollapsed) {
                            items(catMemos, key = { "${categoryName}_${it.id}" }) { memo ->
                                MemoCard(
                                    memo = memo,
                                    repository = repository,
                                    onClick = { onOpenMemo(memo) },
                                    onTogglePin = { onTogglePin(memo) },
                                    onCopy = {
                                        val textToCopy = buildString {
                                            if (memo.title.isNotBlank()) {
                                                append(memo.title)
                                                append("\n\n")
                                            }
                                            append(memo.content)
                                        }.trim()
                                        copyToClipboard(context, textToCopy)
                                        onShowMessage("메모 내용을 클립보드에 복사했습니다.")
                                    },
                                )
                            }
                        }
                    }
                } else {
                    items(filteredMemos, key = { it.id }) { memo ->
                        MemoCard(
                            memo = memo,
                            repository = repository,
                            onClick = { onOpenMemo(memo) },
                            onTogglePin = { onTogglePin(memo) },
                            onCopy = {
                                val textToCopy = buildString {
                                    if (memo.title.isNotBlank()) {
                                        append(memo.title)
                                        append("\n\n")
                                    }
                                    append(memo.content)
                                }.trim()
                                copyToClipboard(context, textToCopy)
                                onShowMessage("메모 내용을 클립보드에 복사했습니다.")
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoCard(
    memo: MemoItem,
    repository: MemoryLogRepository,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onCopy: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        color = if (memo.deviceType.equals("PC", ignoreCase = true)) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (memo.deviceType.equals("PC", ignoreCase = true)) {
                                    Icons.Default.Computer
                                } else {
                                    Icons.Default.Smartphone
                                },
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = memo.deviceName.ifBlank { memo.deviceType },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (MemoFormat.fromCode(memo.format) == MemoFormat.MARKDOWN) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = "MD",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                    }

                    if (memo.category.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = memo.category,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Text(
                        text = formatRelativeTime(memo.updatedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "복사",
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    IconButton(onClick = onTogglePin, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (memo.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = "고정",
                            tint = if (memo.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (memo.title.isNotBlank()) {
                Text(
                    text = memo.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (memo.content.isNotBlank()) {
                val previewText = if (MemoFormat.fromCode(memo.format) == MemoFormat.MARKDOWN) {
                    MarkdownParser.toPlainPreview(memo.content)
                } else {
                    memo.content
                }
                Text(
                    text = previewText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (memo.images.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(memo.images, key = { it.id }) { img ->
                        MemoThumbnail(
                            imageRef = img,
                            repository = repository,
                        )
                    }
                }
            }

            if (memo.tags.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    memo.tags.forEach { tag ->
                        AssistChip(
                            onClick = onClick,
                            label = { Text("#$tag", style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoThumbnail(
    imageRef: MemoImageRef,
    repository: MemoryLogRepository,
) {
    var localFile by remember(imageRef.path, imageRef.sha) { mutableStateOf<File?>(null) }
    var failed by remember(imageRef.path, imageRef.sha) { mutableStateOf(false) }

    LaunchedEffect(imageRef.path, imageRef.sha) {
        failed = false
        repository.getOrDownloadImageFile(imageRef).fold(
            onSuccess = { localFile = it },
            onFailure = { failed = true },
        )
    }

    Box(
        modifier = Modifier
            .size(84.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        when {
            localFile != null -> {
                AsyncImage(
                    model = localFile,
                    contentDescription = imageRef.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            failed -> {
                Icon(
                    imageVector = Icons.Default.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            else -> {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
    }
}

private fun formatSyncSubtitle(status: SyncStatus, lastSyncedAt: Long): String {
    return when (status) {
        is SyncStatus.Syncing -> status.message
        is SyncStatus.Error -> status.message
        is SyncStatus.NeedsConfig -> "GitHub 연결 설정 필요"
        is SyncStatus.Success -> "최근 동기화: ${formatRelativeTime(status.syncedAtMillis)} · ${status.memoCount}건"
        is SyncStatus.Idle -> if (lastSyncedAt > 0L) {
            "최근 동기화: ${formatRelativeTime(lastSyncedAt)}"
        } else {
            "폰 ↔ PC 메모·이미지 공유"
        }
    }
}

fun formatRelativeTime(timestampMillis: Long): String {
    if (timestampMillis <= 0L) return "-"
    val diff = System.currentTimeMillis() - timestampMillis
    return when {
        diff < 60_000L -> "방금 전"
        diff < 3_600_000L -> "${diff / 60_000L}분 전"
        diff < 86_400_000L -> "${diff / 3_600_000L}시간 전"
        else -> SimpleDateFormat("MM/dd HH:mm", Locale.KOREA).format(Date(timestampMillis))
    }
}

fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("MemoryLog", text))
}

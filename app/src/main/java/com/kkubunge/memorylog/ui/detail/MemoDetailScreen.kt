package com.kkubunge.memorylog.ui.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.kkubunge.memorylog.data.MemoryLogRepository
import com.kkubunge.memorylog.model.CategoryDefaults
import com.kkubunge.memorylog.model.MemoFormat
import com.kkubunge.memorylog.model.MemoImageRef
import com.kkubunge.memorylog.model.MemoItem
import com.kkubunge.memorylog.ui.components.MarkdownContent
import com.kkubunge.memorylog.ui.feed.copyToClipboard
import com.kkubunge.memorylog.util.MarkdownParser
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MemoDetailScreen(
    memo: MemoItem,
    allCategories: List<String>,
    repository: MemoryLogRepository,
    onBack: () -> Unit,
    onEdit: (MemoItem) -> Unit,
    onTogglePin: (MemoItem) -> Unit,
    onUpdateContent: (MemoItem, String) -> Unit,
    onToggleFormat: (MemoItem) -> Unit,
    onChangeCategory: (MemoItem, String) -> Unit,
    onDeleted: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isMarkdown = MemoFormat.fromCode(memo.format) == MemoFormat.MARKDOWN
    var showRawMarkdown by remember(memo.id) { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var customCategoryInput by remember { mutableStateOf("") }
    var zoomedImage by remember { mutableStateOf<Pair<MemoImageRef, File>?>(null) }

    val extractedUrls = remember(memo.content) {
        Regex("""https?://[^\s<>"]+""").findAll(memo.content).map { it.value }.distinct().toList()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("메모 상세", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                actions = {
                    IconButton(onClick = { onTogglePin(memo) }) {
                        Icon(
                            imageVector = if (memo.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = "고정",
                            tint = if (memo.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onEdit(memo) }) {
                        Icon(Icons.Default.Edit, contentDescription = "수정")
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "삭제")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = memo.deviceName.ifBlank { memo.deviceType },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Text(
                    text = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA).format(Date(memo.updatedAt)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable {
                        customCategoryInput = ""
                        showCategoryDialog = true
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = "카테고리: ${CategoryDefaults.displayName(memo.category)} (변경)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }

                Surface(
                    color = if (isMarkdown) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable { onToggleFormat(memo) },
                ) {
                    Text(
                        text = if (isMarkdown) "포맷: 마크다운 (전환)" else "포맷: 일반 텍스트 (전환)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isMarkdown) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }

            if (isMarkdown) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showRawMarkdown,
                        onClick = { showRawMarkdown = false },
                        label = { Text("렌더링 보기") },
                    )
                    FilterChip(
                        selected = showRawMarkdown,
                        onClick = { showRawMarkdown = true },
                        label = { Text("원문 보기") },
                    )
                }
            }

            if (memo.title.isNotBlank()) {
                Text(
                    text = memo.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (memo.content.isNotBlank()) {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (isMarkdown && !showRawMarkdown) {
                        MarkdownContent(
                            markdown = memo.content,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            onToggleChecklist = { lineIdx ->
                                val updated = MarkdownParser.toggleChecklistLine(memo.content, lineIdx)
                                if (updated != memo.content) {
                                    onUpdateContent(memo, updated)
                                }
                            },
                            onOpenUrl = { url ->
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }.onFailure {
                                    onShowMessage("링크를 열 수 없습니다.")
                                }
                            },
                        )
                    } else {
                        SelectionContainer {
                            Text(
                                text = memo.content,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                            )
                        }
                    }
                }
            }

            // 빠른 복사 / 공유 액션
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        val fullText = buildString {
                            if (memo.title.isNotBlank()) {
                                append(memo.title)
                                append("\n\n")
                            }
                            append(memo.content)
                        }.trim()
                        copyToClipboard(context, fullText)
                        onShowMessage("전체 내용을 클립보드에 복사했습니다.")
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("전체 복사")
                }

                OutlinedButton(
                    onClick = {
                        val fullText = buildString {
                            if (memo.title.isNotBlank()) {
                                append(memo.title)
                                append("\n\n")
                            }
                            append(memo.content)
                        }.trim()
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, fullText)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "메모 공유"))
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("공유하기")
                }
            }

            if (extractedUrls.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "감지된 링크",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    extractedUrls.forEach { url ->
                        AssistChip(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }.onFailure {
                                    onShowMessage("링크를 열 수 없습니다.")
                                }
                            },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(url, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                        )
                    }
                }
            }

            if (memo.tags.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    memo.tags.forEach { tag ->
                        AssistChip(onClick = {}, label = { Text("#$tag") })
                    }
                }
            }

            if (memo.images.isNotEmpty()) {
                Text(
                    text = "첨부 이미지 (${memo.images.size}장)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                memo.images.forEach { img ->
                    DetailImageCard(
                        imageRef = img,
                        repository = repository,
                        onZoom = { file -> zoomedImage = img to file },
                        onSaveToGallery = {
                            scope.launch {
                                repository.saveImageToGallery(img).fold(
                                    onSuccess = { savedPath -> onShowMessage("갤러리 저장 완료: $savedPath") },
                                    onFailure = { err -> onShowMessage("갤러리 저장 실패: ${err.message}") },
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    if (showCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text("카테고리 변경") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = memo.category.isBlank(),
                            onClick = {
                                showCategoryDialog = false
                                onChangeCategory(memo, "")
                            },
                            label = { Text(CategoryDefaults.UNCATEGORIZED) },
                        )
                        allCategories.forEach { cat ->
                            FilterChip(
                                selected = memo.category.equals(cat, ignoreCase = true),
                                onClick = {
                                    showCategoryDialog = false
                                    onChangeCategory(memo, cat)
                                },
                                label = { Text(cat) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customCategoryInput,
                        onValueChange = { customCategoryInput = it },
                        label = { Text("새 카테고리 직접 입력") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = customCategoryInput.trim()
                        if (trimmed.isNotBlank()) {
                            showCategoryDialog = false
                            onChangeCategory(memo, trimmed)
                        }
                    },
                ) {
                    Text("적용")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCategoryDialog = false }) {
                    Text("닫기")
                }
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("메모 삭제") },
            text = { Text("이 메모와 첨부된 이미지를 모두 삭제할까요? 동기화된 원격 저장소에서도 함께 삭제됩니다.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        scope.launch {
                            repository.deleteMemo(memo).fold(
                                onSuccess = {
                                    onShowMessage("메모를 삭제했습니다.")
                                    onDeleted()
                                },
                                onFailure = { err ->
                                    onShowMessage(err.message ?: "삭제 중 오류가 발생했습니다.")
                                },
                            )
                        }
                    },
                ) {
                    Text("삭제", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("취소")
                }
            },
        )
    }

    zoomedImage?.let { (ref, file) ->
        ZoomImageDialog(
            imageRef = ref,
            imageFile = file,
            onDismiss = { zoomedImage = null },
            onSave = {
                scope.launch {
                    repository.saveImageToGallery(ref).fold(
                        onSuccess = { savedPath -> onShowMessage("갤러리 저장 완료: $savedPath") },
                        onFailure = { err -> onShowMessage("갤러리 저장 실패: ${err.message}") },
                    )
                }
            },
        )
    }
}

@Composable
private fun DetailImageCard(
    imageRef: MemoImageRef,
    repository: MemoryLogRepository,
    onZoom: (File) -> Unit,
    onSaveToGallery: () -> Unit,
) {
    var localFile by remember(imageRef.path, imageRef.sha) { mutableStateOf<File?>(null) }
    var errorMsg by remember(imageRef.path, imageRef.sha) { mutableStateOf<String?>(null) }

    LaunchedEffect(imageRef.path, imageRef.sha) {
        errorMsg = null
        repository.getOrDownloadImageFile(imageRef).fold(
            onSuccess = { localFile = it },
            onFailure = { errorMsg = it.message ?: "이미지 로드 실패" },
        )
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(enabled = localFile != null) { localFile?.let(onZoom) },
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

                    errorMsg != null -> {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(16.dp),
                        )
                    }

                    else -> {
                        CircularProgressIndicator()
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = imageRef.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onSaveToGallery, enabled = localFile != null) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("갤러리 저장")
                }
            }
        }
    }
}

@Composable
private fun ZoomImageDialog(
    imageRef: MemoImageRef,
    imageFile: File,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AsyncImage(
                model = imageFile,
                contentDescription = imageRef.fileName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 4f)
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                    ),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    Icon(Icons.Default.Close, contentDescription = "닫기", tint = Color.White)
                }
                IconButton(
                    onClick = onSave,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    Icon(Icons.Default.Download, contentDescription = "저장", tint = Color.White)
                }
            }
        }
    }
}

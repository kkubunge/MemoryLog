package com.kkubunge.memorylog.ui.editor

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.kkubunge.memorylog.data.MemoryLogRepository
import com.kkubunge.memorylog.data.PendingImageAttachment
import com.kkubunge.memorylog.model.CategoryDefaults
import com.kkubunge.memorylog.model.MemoFormat
import com.kkubunge.memorylog.model.MemoImageRef
import com.kkubunge.memorylog.model.MemoItem
import com.kkubunge.memorylog.ui.components.MarkdownContent
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoEditorScreen(
    existingMemo: MemoItem?,
    existingCategories: List<String>,
    initialText: String = "",
    initialImageUris: List<Uri> = emptyList(),
    repository: MemoryLogRepository,
    onSaved: (MemoItem) -> Unit,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember(existingMemo) { mutableStateOf(existingMemo?.title.orEmpty()) }
    var contentField by remember(existingMemo, initialText) {
        val initStr = existingMemo?.content ?: initialText
        mutableStateOf(TextFieldValue(text = initStr, selection = TextRange(initStr.length)))
    }
    var selectedFormat by remember(existingMemo) {
        mutableStateOf(MemoFormat.fromCode(existingMemo?.format))
    }
    var isPreviewMode by remember(existingMemo) { mutableStateOf(false) }
    var selectedCategory by remember(existingMemo) {
        mutableStateOf(existingMemo?.category?.trim().orEmpty())
    }
    val customCategories = remember(existingCategories) {
        mutableStateListOf<String>().apply { addAll(existingCategories) }
    }
    var showNewCategoryDialog by remember { mutableStateOf(false) }
    var newCategoryInput by remember { mutableStateOf("") }

    var tagsText by remember(existingMemo) {
        mutableStateOf(existingMemo?.tags?.joinToString(", ").orEmpty())
    }
    var pinned by remember(existingMemo) { mutableStateOf(existingMemo?.pinned ?: false) }

    val keptImages = remember(existingMemo) {
        mutableStateListOf<MemoImageRef>().apply {
            addAll(existingMemo?.images.orEmpty())
        }
    }
    val removedImages = remember(existingMemo) { mutableStateListOf<MemoImageRef>() }
    val newAttachments = remember(existingMemo) { mutableStateListOf<PendingImageAttachment>() }

    var isProcessingImage by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    // 저장 중에는 실수로 뒤로가지 않도록 시스템 뒤로가기를 차단한다.
    BackHandler(enabled = isSaving) {}

    // 외부 앱에서 공유받은 이미지 자동 첨부
    LaunchedEffect(initialImageUris) {
        if (initialImageUris.isNotEmpty()) {
            isProcessingImage = true
            for ((idx, uri) in initialImageUris.withIndex()) {
                repository.prepareImageAttachment(uri, "shared_${idx + 1}.jpg")
                    .onSuccess { newAttachments.add(it) }
                    .onFailure { onShowMessage("공유 이미지 처리 실패: ${it.message}") }
            }
            isProcessingImage = false
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessingImage = true
            for ((idx, uri) in uris.withIndex()) {
                repository.prepareImageAttachment(uri, "gallery_${System.currentTimeMillis()}_${idx + 1}.jpg")
                    .onSuccess { newAttachments.add(it) }
                    .onFailure { onShowMessage("이미지 처리 실패: ${it.message}") }
            }
            isProcessingImage = false
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (!success || uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessingImage = true
            repository.prepareImageAttachment(uri, "camera_${System.currentTimeMillis()}.jpg")
                .onSuccess { newAttachments.add(it) }
                .onFailure { onShowMessage("촬영 이미지 처리 실패: ${it.message}") }
            isProcessingImage = false
        }
    }

    val canSave = !isSaving && !isProcessingImage &&
        (contentField.text.isNotBlank() || title.isNotBlank() || keptImages.isNotEmpty() || newAttachments.isNotEmpty())

    fun wrapSelection(prefix: String, suffix: String, placeholder: String) {
        val text = contentField.text
        val start = contentField.selection.min.coerceIn(0, text.length)
        val end = contentField.selection.max.coerceIn(0, text.length)
        val selected = if (start < end) text.substring(start, end) else placeholder
        val replacement = "$prefix$selected$suffix"
        val newText = text.substring(0, start) + replacement + text.substring(end)
        val cursorStart = start + prefix.length
        val cursorEnd = cursorStart + selected.length
        contentField = TextFieldValue(newText, selection = TextRange(cursorStart, cursorEnd))
    }

    fun insertLinePrefix(prefix: String) {
        val text = contentField.text
        val cursor = contentField.selection.start.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', startIndex = (cursor - 1).coerceAtLeast(0)).let {
            if (it < 0) 0 else it + 1
        }
        val newText = text.substring(0, lineStart) + prefix + text.substring(lineStart)
        contentField = TextFieldValue(newText, selection = TextRange(cursor + prefix.length))
    }

    fun submitSave() {
        if (!canSave) return
        scope.launch {
            isSaving = true
            val parsedTags = tagsText.split(",", "#")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            repository.saveMemo(
                existingMemo = existingMemo,
                title = title,
                content = contentField.text,
                format = selectedFormat.code,
                category = selectedCategory,
                tags = parsedTags,
                pinned = pinned,
                keptImages = keptImages.toList(),
                newAttachments = newAttachments.toList(),
                removedImages = removedImages.toList(),
            ).fold(
                onSuccess = { saved ->
                    isSaving = false
                    onSaved(saved)
                },
                onFailure = { err ->
                    isSaving = false
                    onShowMessage(err.message ?: "메모 저장 중 오류가 발생했습니다.")
                },
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (existingMemo == null) "새 메모" else "메모 수정",
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !isSaving) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                actions = {
                    TextButton(enabled = canSave, onClick = { submitSave() }) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("저장", fontWeight = FontWeight.Bold)
                        }
                    }
                },
            )
        },
        bottomBar = {
            // 키보드(IME)가 올라오면 이 바가 키보드 바로 위로 이동하여 본문 입력 영역이 가려지지 않는다.
            Surface(
                tonalElevation = 4.dp,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            enabled = !isSaving && !isProcessingImage,
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = "갤러리 사진")
                        }
                        IconButton(
                            onClick = {
                                val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
                                val photoFile = File(cameraDir, "cap_${System.currentTimeMillis()}.jpg")
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    photoFile,
                                )
                                pendingCameraUri = uri
                                cameraLauncher.launch(uri)
                            },
                            enabled = !isSaving && !isProcessingImage,
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = "카메라 촬영")
                        }
                        IconButton(onClick = { pinned = !pinned }) {
                            Icon(
                                imageVector = if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = "상단 고정",
                                tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Button(enabled = canSave, onClick = { submitSave() }) {
                        Text(if (isSaving) "저장 중..." else "저장 및 동기화")
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 카테고리 선택 행
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "카테고리",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = selectedCategory.isBlank(),
                        onClick = { selectedCategory = "" },
                        label = { Text(CategoryDefaults.UNCATEGORIZED) },
                    )
                    customCategories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory.equals(cat, ignoreCase = true),
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) },
                        )
                    }
                    AssistChip(
                        onClick = {
                            newCategoryInput = ""
                            showNewCategoryDialog = true
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("새 카테고리") },
                    )
                }
            }

            // 포맷 선택 행 (일반 텍스트 / 마크다운)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MemoFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = selectedFormat == fmt,
                        onClick = {
                            selectedFormat = fmt
                            if (fmt == MemoFormat.TEXT) isPreviewMode = false
                        },
                        label = { Text(fmt.label) },
                    )
                }
                if (selectedFormat == MemoFormat.MARKDOWN) {
                    Spacer(modifier = Modifier.width(6.dp))
                    FilterChip(
                        selected = !isPreviewMode,
                        onClick = { isPreviewMode = false },
                        label = { Text("작성") },
                    )
                    FilterChip(
                        selected = isPreviewMode,
                        onClick = { isPreviewMode = true },
                        label = { Text("미리보기") },
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("제목 (선택)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (selectedFormat == MemoFormat.MARKDOWN && !isPreviewMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val toolbarItems = listOf(
                        "H1" to { insertLinePrefix("# ") },
                        "H2" to { insertLinePrefix("## ") },
                        "굵게" to { wrapSelection("**", "**", "텍스트") },
                        "기울임" to { wrapSelection("*", "*", "텍스트") },
                        "취소선" to { wrapSelection("~~", "~~", "텍스트") },
                        "체크" to { insertLinePrefix("- [ ] ") },
                        "목록" to { insertLinePrefix("- ") },
                        "인용" to { insertLinePrefix("> ") },
                        "코드" to { wrapSelection("`", "`", "code") },
                        "코드블록" to { wrapSelection("\n```\n", "\n```\n", "code") },
                        "구분선" to { insertLinePrefix("\n---\n") },
                    )
                    toolbarItems.forEach { (label, action) ->
                        AssistChip(
                            onClick = action,
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }

            if (selectedFormat == MemoFormat.MARKDOWN && isPreviewMode) {
                androidx.compose.material3.ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    MarkdownContent(
                        markdown = contentField.text,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                OutlinedTextField(
                    value = contentField,
                    onValueChange = { contentField = it },
                    label = { Text(if (selectedFormat == MemoFormat.MARKDOWN) "마크다운 내용" else "메모 내용") },
                    placeholder = {
                        Text(
                            if (selectedFormat == MemoFormat.MARKDOWN) {
                                "# 제목, **굵게**, - [ ] 체크리스트, ```코드``` 형식으로 작성하세요..."
                            } else {
                                "PC와 폰에서 바로 확인할 메모나 링크, 텍스트를 입력하세요..."
                            },
                        )
                    },
                    minLines = 7,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = tagsText,
                onValueChange = { tagsText = it },
                label = { Text("태그 (쉼표로 구분)") },
                placeholder = { Text("예: 업무, 아이디, 참고") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (isProcessingImage) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("이미지 최적화 중...", style = MaterialTheme.typography.bodySmall)
                }
            }

            if (keptImages.isNotEmpty() || newAttachments.isNotEmpty()) {
                Text(
                    text = "첨부 이미지 (${keptImages.size + newAttachments.size}장)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(keptImages, key = { it.id }) { img ->
                        ExistingImageThumb(
                            imageRef = img,
                            repository = repository,
                            onRemove = {
                                keptImages.remove(img)
                                removedImages.add(img)
                            },
                        )
                    }
                    items(newAttachments, key = { it.id }) { att ->
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            AsyncImage(
                                model = att.localFile,
                                contentDescription = att.fileName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            IconButton(
                                onClick = { newAttachments.remove(att) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "제거", modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showNewCategoryDialog = false },
            title = { Text("새 카테고리 추가") },
            text = {
                OutlinedTextField(
                    value = newCategoryInput,
                    onValueChange = { newCategoryInput = it },
                    label = { Text("카테고리 이름") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newCategoryInput.trim()
                        if (trimmed.isNotBlank()) {
                            if (customCategories.none { it.equals(trimmed, ignoreCase = true) }) {
                                customCategories.add(trimmed)
                            }
                            selectedCategory = trimmed
                        }
                        showNewCategoryDialog = false
                    },
                ) {
                    Text("추가")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewCategoryDialog = false }) {
                    Text("취소")
                }
            },
        )
    }
}

@Composable
private fun ExistingImageThumb(
    imageRef: MemoImageRef,
    repository: MemoryLogRepository,
    onRemove: () -> Unit,
) {
    var localFile by remember(imageRef.path) { mutableStateOf<File?>(null) }
    LaunchedEffect(imageRef.path) {
        repository.getOrDownloadImageFile(imageRef).onSuccess { localFile = it }
    }

    Box(
        modifier = Modifier
            .size(96.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (localFile != null) {
            AsyncImage(
                model = localFile,
                contentDescription = imageRef.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(20.dp),
                strokeWidth = 2.dp,
            )
        }
        IconButton(
            onClick = onRemove,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
        ) {
            Icon(Icons.Default.Close, contentDescription = "제거", modifier = Modifier.size(14.dp))
        }
    }
}

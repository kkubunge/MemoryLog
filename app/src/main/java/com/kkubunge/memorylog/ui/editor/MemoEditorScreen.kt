package com.kkubunge.memorylog.ui.editor

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.kkubunge.memorylog.data.MemoryLogRepository
import com.kkubunge.memorylog.data.PendingImageAttachment
import com.kkubunge.memorylog.model.MemoImageRef
import com.kkubunge.memorylog.model.MemoItem
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoEditorScreen(
    existingMemo: MemoItem?,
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
    var content by remember(existingMemo, initialText) {
        mutableStateOf(existingMemo?.content ?: initialText)
    }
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
                repository.prepareImageAttachment(uri, "shared_${idx + 1}.jpg").onSuccess {
                    newAttachments.add(it)
                }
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
                    TextButton(
                        enabled = !isSaving && !isProcessingImage && (content.isNotBlank() || title.isNotBlank() || keptImages.isNotEmpty() || newAttachments.isNotEmpty()),
                        onClick = {
                            scope.launch {
                                isSaving = true
                                val parsedTags = tagsText.split(",", "#")
                                    .map { it.trim() }
                                    .filter { it.isNotBlank() }
                                    .distinct()
                                repository.saveMemo(
                                    existingMemo = existingMemo,
                                    title = title,
                                    content = content,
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
                        },
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("저장", fontWeight = FontWeight.Bold)
                        }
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("제목 (선택)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("메모 내용") },
                placeholder = { Text("PC와 폰에서 바로 확인할 메모나 링크, 텍스트를 입력하세요...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp),
            )

            OutlinedTextField(
                value = tagsText,
                onValueChange = { tagsText = it },
                label = { Text("태그 (쉼표로 구분)") },
                placeholder = { Text("예: 업무, 아이디, 참고") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "상단에 고정",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Switch(checked = pinned, onCheckedChange = { pinned = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    enabled = !isSaving && !isProcessingImage,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("갤러리 사진")
                }

                OutlinedButton(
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
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("카메라 촬영")
                }
            }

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

            Button(
                onClick = {
                    scope.launch {
                        isSaving = true
                        val parsedTags = tagsText.split(",", "#")
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                            .distinct()
                        repository.saveMemo(
                            existingMemo = existingMemo,
                            title = title,
                            content = content,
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
                },
                enabled = !isSaving && !isProcessingImage && (content.isNotBlank() || title.isNotBlank() || keptImages.isNotEmpty() || newAttachments.isNotEmpty()),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (isSaving) "저장 및 동기화 중..." else "저장 및 동기화")
            }
        }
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

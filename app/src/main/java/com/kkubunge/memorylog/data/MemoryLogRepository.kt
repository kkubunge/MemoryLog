package com.kkubunge.memorylog.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.kkubunge.memorylog.BuildConfig
import com.kkubunge.memorylog.model.CachedMemoEntry
import com.kkubunge.memorylog.model.MemoFilterLogic
import com.kkubunge.memorylog.model.MemoFormat
import com.kkubunge.memorylog.model.MemoImageRef
import com.kkubunge.memorylog.model.MemoItem
import com.kkubunge.memorylog.model.SyncSettings
import com.kkubunge.memorylog.model.SyncStatus
import com.kkubunge.memorylog.network.GitHubSyncClient
import com.kkubunge.memorylog.network.RepoConnectionInfo
import com.kkubunge.memorylog.util.ImageCompressor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

data class PendingImageAttachment(
    val id: String,
    val localFile: File,
    val fileName: String,
    val mimeType: String = "image/jpeg",
    val sizeBytes: Long,
)

class MemoryLogRepository(
    private val context: Context,
    private val syncClient: GitHubSyncClient = GitHubSyncClient(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val prefs = context.getSharedPreferences("memorylog_prefs", Context.MODE_PRIVATE)
    private val cacheFile = File(context.filesDir, "memos_cache.json")
    private val imageCacheDir = File(context.cacheDir, "memo_images").apply { mkdirs() }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<SyncSettings> = _settings.asStateFlow()

    private val _entries = MutableStateFlow<List<CachedMemoEntry>>(loadCachedEntries())
    private val _memos = MutableStateFlow(MemoFilterLogic.sortMemos(_entries.value.map { it.memo }))
    val memos: StateFlow<List<MemoItem>> = _memos.asStateFlow()

    private val _syncStatus = MutableStateFlow(
        if (_settings.value.token.isBlank()) SyncStatus.NeedsConfig else SyncStatus.Idle,
    )
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private val _lastSyncedAt = MutableStateFlow(prefs.getLong(KEY_LAST_SYNCED_AT, 0L))
    val lastSyncedAt: StateFlow<Long> = _lastSyncedAt.asStateFlow()

    fun updateSettings(newSettings: SyncSettings) {
        val cleaned = newSettings.copy(
            repo = newSettings.repo.trim().ifBlank { BuildConfig.DEFAULT_DATA_REPO },
            branch = newSettings.branch.trim().ifBlank { BuildConfig.DEFAULT_DATA_BRANCH },
            token = newSettings.token.trim(),
            deviceName = newSettings.deviceName.trim().ifBlank { defaultDeviceName() },
        )
        _settings.value = cleaned
        prefs.edit()
            .putString(KEY_SETTINGS_JSON, json.encodeToString(cleaned))
            .apply()

        if (cleaned.token.isBlank()) {
            _syncStatus.value = SyncStatus.NeedsConfig
        } else if (_syncStatus.value is SyncStatus.NeedsConfig) {
            _syncStatus.value = SyncStatus.Idle
        }
    }

    fun setSkippedUpdateVersionCode(versionCode: Int) {
        updateSettings(_settings.value.copy(skippedUpdateVersionCode = versionCode))
    }

    fun setAutoCheckUpdateOnLaunch(enabled: Boolean) {
        updateSettings(_settings.value.copy(autoCheckUpdateOnLaunch = enabled))
    }

    suspend fun testConnection(repo: String, token: String): Result<RepoConnectionInfo> {
        return withContext(Dispatchers.IO) {
            syncClient.testConnection(repo, token)
        }
    }

    suspend fun createPrivateRepo(repoInput: String, token: String): Result<RepoConnectionInfo> {
        return withContext(Dispatchers.IO) {
            syncClient.createPrivateRepo(repoInput, token)
        }
    }

    suspend fun syncNow(forceRefresh: Boolean = false): Result<Int> = withContext(Dispatchers.IO) {
        val currentSettings = _settings.value
        if (currentSettings.token.isBlank() || currentSettings.repo.isBlank()) {
            _syncStatus.value = SyncStatus.NeedsConfig
            return@withContext Result.failure(IllegalStateException("GitHub 연결 설정이 필요합니다."))
        }

        syncMutex.withLock {
            _syncStatus.value = SyncStatus.Syncing("원격 저장소 확인 중...")
            runCatching {
                // 1. 대기 중인 로컬 업로드 먼저 처리
                val pendingEntries = _entries.value.filter { it.pendingUpload }
                if (pendingEntries.isNotEmpty()) {
                    _syncStatus.value = SyncStatus.Syncing("대기 중인 메모 업로드 중...")
                    for (entry in pendingEntries) {
                        val memoPath = "memos/${entry.memo.id}.json"
                        val bytes = json.encodeToString(entry.memo).toByteArray(Charsets.UTF_8)
                        val uploadedSha = syncClient.putFile(
                            repo = currentSettings.repo,
                            branch = currentSettings.branch,
                            path = memoPath,
                            contentBytes = bytes,
                            message = "Sync pending memo ${entry.memo.id}",
                            token = currentSettings.token,
                            existingSha = entry.remoteSha.takeIf { it.isNotBlank() },
                        ).getOrThrow()
                        upsertLocalEntry(
                            CachedMemoEntry(
                                memo = entry.memo,
                                remoteSha = uploadedSha,
                                pendingUpload = false,
                            ),
                        )
                    }
                }

                // 2. 원격 트리 스냅샷 조회
                val tree = syncClient.fetchTree(
                    repo = currentSettings.repo,
                    branch = currentSettings.branch,
                    token = currentSettings.token,
                ).getOrThrow()

                val localById = _entries.value.associateBy { it.memo.id }
                val remoteIds = linkedSetOf<String>()
                val toDownload = mutableListOf<Pair<String, String>>()

                for ((path, sha) in tree.memoShas) {
                    val memoId = path.removePrefix("memos/").removeSuffix(".json")
                    remoteIds += memoId
                    val existing = localById[memoId]
                    if (forceRefresh || existing == null || existing.remoteSha != sha) {
                        toDownload += memoId to sha
                    }
                }

                val updatedEntries = linkedMapOf<String, CachedMemoEntry>()
                // 기존 캐시 중 원격에도 존재하고 SHA가 동일한 항목 유지
                for ((id, entry) in localById) {
                    if (id in remoteIds || entry.pendingUpload) {
                        updatedEntries[id] = entry
                    }
                }

                // 3. 변경/신규 메모 병렬 다운로드
                if (toDownload.isNotEmpty()) {
                    _syncStatus.value = SyncStatus.Syncing("메모 ${toDownload.size}건 내려받는 중...")
                    val downloaded = coroutineScope {
                        toDownload.map { (memoId, sha) ->
                            async {
                                val memo = syncClient.fetchMemoByBlobSha(
                                    repo = currentSettings.repo,
                                    sha = sha,
                                    token = currentSettings.token,
                                ).getOrThrow()
                                val enrichedImages = memo.images.map { img ->
                                    val latestImgSha = tree.imageShas[img.path].orEmpty()
                                    if (latestImgSha.isNotBlank()) img.copy(sha = latestImgSha) else img
                                }
                                CachedMemoEntry(
                                    memo = memo.copy(images = enrichedImages),
                                    remoteSha = sha,
                                    pendingUpload = false,
                                )
                            }
                        }.awaitAll()
                    }
                    for (entry in downloaded) {
                        updatedEntries[entry.memo.id] = entry
                    }
                }

                val finalList = updatedEntries.values.toList()
                commitEntries(finalList)

                val now = System.currentTimeMillis()
                _lastSyncedAt.value = now
                prefs.edit().putLong(KEY_LAST_SYNCED_AT, now).apply()
                _syncStatus.value = SyncStatus.Success(now, finalList.size)
                finalList.size
            }.onFailure { err ->
                _syncStatus.value = SyncStatus.Error(err.message ?: "동기화 실패")
            }
        }
    }

    suspend fun prepareImageAttachment(uri: Uri, fallbackName: String): Result<PendingImageAttachment> {
        return withContext(Dispatchers.IO) {
            ImageCompressor.compressFromUri(context, uri, fallbackName).map { compressed ->
                val imgId = "img_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
                val file = File(imageCacheDir, "$imgId.jpg")
                file.writeBytes(compressed.bytes)
                PendingImageAttachment(
                    id = imgId,
                    localFile = file,
                    fileName = compressed.fileName,
                    mimeType = compressed.mimeType,
                    sizeBytes = compressed.bytes.size.toLong(),
                )
            }
        }
    }

    suspend fun saveMemo(
        existingMemo: MemoItem?,
        title: String,
        content: String,
        format: String = MemoFormat.TEXT.code,
        category: String = "",
        tags: List<String>,
        pinned: Boolean,
        keptImages: List<MemoImageRef>,
        newAttachments: List<PendingImageAttachment>,
        removedImages: List<MemoImageRef>,
    ): Result<MemoItem> = withContext(Dispatchers.IO) {
        val currentSettings = _settings.value
        val now = System.currentTimeMillis()
        val memoId = existingMemo?.id ?: "memo_${now}_${UUID.randomUUID().toString().take(6)}"

        // 새 첨부 이미지 메타데이터 생성 및 캐시 매핑
        val newImageRefs = newAttachments.map { att ->
            val path = "images/$memoId/${att.id}.jpg"
            val cachedFile = imageCacheFile(path)
            cachedFile.parentFile?.mkdirs()
            if (att.localFile.exists() && att.localFile.absolutePath != cachedFile.absolutePath) {
                att.localFile.copyTo(cachedFile, overwrite = true)
            }
            MemoImageRef(
                id = att.id,
                path = path,
                fileName = att.fileName,
                mimeType = att.mimeType,
                sizeBytes = att.sizeBytes,
            )
        }

        val finalMemo = MemoItem(
            id = memoId,
            title = title.trim(),
            content = content.trim(),
            format = MemoFormat.fromCode(format).code,
            category = category.trim(),
            deviceName = existingMemo?.deviceName?.takeIf { existingMemo.deviceType != "MOBILE" }
                ?: currentSettings.deviceName.ifBlank { defaultDeviceName() },
            deviceType = if (existingMemo != null && existingMemo.deviceType == "PC") "PC" else "MOBILE",
            pinned = pinned,
            tags = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct(),
            images = keptImages + newImageRefs,
            createdAt = existingMemo?.createdAt ?: now,
            updatedAt = now,
        )

        val previousEntry = _entries.value.firstOrNull { it.memo.id == memoId }
        upsertLocalEntry(
            CachedMemoEntry(
                memo = finalMemo,
                remoteSha = previousEntry?.remoteSha.orEmpty(),
                pendingUpload = true,
            ),
        )

        if (currentSettings.token.isBlank() || currentSettings.repo.isBlank()) {
            _syncStatus.value = SyncStatus.NeedsConfig
            return@withContext Result.success(finalMemo)
        }

        syncMutex.withLock {
            _syncStatus.value = SyncStatus.Syncing("메모 저장 및 업로드 중...")
            runCatching {
                // 1. 새 이미지 업로드
                val uploadedImages = mutableListOf<MemoImageRef>()
                uploadedImages += keptImages
                for (ref in newImageRefs) {
                    val file = imageCacheFile(ref.path)
                    val bytes = file.readBytes()
                    val sha = syncClient.putFile(
                        repo = currentSettings.repo,
                        branch = currentSettings.branch,
                        path = ref.path,
                        contentBytes = bytes,
                        message = "Upload image ${ref.fileName} for $memoId",
                        token = currentSettings.token,
                    ).getOrThrow()
                    uploadedImages += ref.copy(sha = sha)
                }

                // 2. 제거된 이미지 원격 삭제 (실패해도 메모 저장은 계속)
                for (removed in removedImages) {
                    syncClient.deleteFile(
                        repo = currentSettings.repo,
                        branch = currentSettings.branch,
                        path = removed.path,
                        knownSha = removed.sha,
                        message = "Remove image ${removed.fileName} from $memoId",
                        token = currentSettings.token,
                    )
                    imageCacheFile(removed.path).delete()
                }

                val syncedMemo = finalMemo.copy(images = uploadedImages)
                val memoBytes = json.encodeToString(syncedMemo).toByteArray(Charsets.UTF_8)
                val memoSha = syncClient.putFile(
                    repo = currentSettings.repo,
                    branch = currentSettings.branch,
                    path = "memos/$memoId.json",
                    contentBytes = memoBytes,
                    message = if (existingMemo == null) "Create memo $memoId" else "Update memo $memoId",
                    token = currentSettings.token,
                    existingSha = previousEntry?.remoteSha?.takeIf { it.isNotBlank() },
                ).getOrThrow()

                upsertLocalEntry(
                    CachedMemoEntry(
                        memo = syncedMemo,
                        remoteSha = memoSha,
                        pendingUpload = false,
                    ),
                )
                val syncedNow = System.currentTimeMillis()
                _lastSyncedAt.value = syncedNow
                prefs.edit().putLong(KEY_LAST_SYNCED_AT, syncedNow).apply()
                _syncStatus.value = SyncStatus.Success(syncedNow, _entries.value.size)
                syncedMemo
            }.onFailure { err ->
                _syncStatus.value = SyncStatus.Error("로컬 저장됨 (업로드 대기): ${err.message}")
            }
        }
    }

    suspend fun togglePin(memo: MemoItem): Result<MemoItem> {
        return saveMemo(
            existingMemo = memo,
            title = memo.title,
            content = memo.content,
            format = memo.format,
            category = memo.category,
            tags = memo.tags,
            pinned = !memo.pinned,
            keptImages = memo.images,
            newAttachments = emptyList(),
            removedImages = emptyList(),
        )
    }

    suspend fun updateCategory(memo: MemoItem, newCategory: String): Result<MemoItem> {
        return saveMemo(
            existingMemo = memo,
            title = memo.title,
            content = memo.content,
            format = memo.format,
            category = newCategory.trim(),
            tags = memo.tags,
            pinned = memo.pinned,
            keptImages = memo.images,
            newAttachments = emptyList(),
            removedImages = emptyList(),
        )
    }

    suspend fun updateContentOnly(memo: MemoItem, newContent: String): Result<MemoItem> {
        return saveMemo(
            existingMemo = memo,
            title = memo.title,
            content = newContent,
            format = memo.format,
            category = memo.category,
            tags = memo.tags,
            pinned = memo.pinned,
            keptImages = memo.images,
            newAttachments = emptyList(),
            removedImages = emptyList(),
        )
    }

    suspend fun updateFormat(memo: MemoItem, newFormat: MemoFormat): Result<MemoItem> {
        return saveMemo(
            existingMemo = memo,
            title = memo.title,
            content = memo.content,
            format = newFormat.code,
            category = memo.category,
            tags = memo.tags,
            pinned = memo.pinned,
            keptImages = memo.images,
            newAttachments = emptyList(),
            removedImages = emptyList(),
        )
    }

    suspend fun deleteMemo(memo: MemoItem): Result<Unit> = withContext(Dispatchers.IO) {
        val existingEntry = _entries.value.firstOrNull { it.memo.id == memo.id }
        commitEntries(_entries.value.filterNot { it.memo.id == memo.id })

        val currentSettings = _settings.value
        if (currentSettings.token.isBlank() || currentSettings.repo.isBlank()) {
            return@withContext Result.success(Unit)
        }

        syncMutex.withLock {
            _syncStatus.value = SyncStatus.Syncing("메모 삭제 중...")
            runCatching {
                for (img in memo.images) {
                    syncClient.deleteFile(
                        repo = currentSettings.repo,
                        branch = currentSettings.branch,
                        path = img.path,
                        knownSha = img.sha,
                        message = "Delete image ${img.fileName} for ${memo.id}",
                        token = currentSettings.token,
                    )
                    imageCacheFile(img.path).delete()
                }
                syncClient.deleteFile(
                    repo = currentSettings.repo,
                    branch = currentSettings.branch,
                    path = "memos/${memo.id}.json",
                    knownSha = existingEntry?.remoteSha,
                    message = "Delete memo ${memo.id}",
                    token = currentSettings.token,
                ).getOrThrow()

                val syncedNow = System.currentTimeMillis()
                _lastSyncedAt.value = syncedNow
                prefs.edit().putLong(KEY_LAST_SYNCED_AT, syncedNow).apply()
                _syncStatus.value = SyncStatus.Success(syncedNow, _entries.value.size)
            }.onFailure { err ->
                _syncStatus.value = SyncStatus.Error("원격 삭제 실패: ${err.message}")
            }
        }
    }

    suspend fun getOrDownloadImageFile(imageRef: MemoImageRef): Result<File> = withContext(Dispatchers.IO) {
        val target = imageCacheFile(imageRef.path)
        if (target.exists() && target.length() > 0L) {
            return@withContext Result.success(target)
        }

        val currentSettings = _settings.value
        if (currentSettings.token.isBlank() || currentSettings.repo.isBlank()) {
            return@withContext Result.failure(IllegalStateException("GitHub 연결 설정이 필요합니다."))
        }

        syncClient.downloadImageBytes(
            repo = currentSettings.repo,
            branch = currentSettings.branch,
            path = imageRef.path,
            sha = imageRef.sha,
            token = currentSettings.token,
        ).map { bytes ->
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
            target
        }
    }

    suspend fun saveImageToGallery(imageRef: MemoImageRef): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = getOrDownloadImageFile(imageRef).getOrThrow()
            val fileName = imageRef.fileName.ifBlank { "${imageRef.id}.jpg" }

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, imageRef.mimeType.ifBlank { "image/jpeg" })
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MemoryLog")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("갤러리 저장 URI를 생성하지 못했습니다.")

            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: throw IllegalStateException("갤러리 출력 스트림을 열지 못했습니다.")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            "Pictures/MemoryLog/$fileName"
        }
    }

    fun clearLocalCache() {
        imageCacheDir.deleteRecursively()
        imageCacheDir.mkdirs()
        commitEntries(emptyList())
    }

    private fun imageCacheFile(repoPath: String): File {
        val safePath = repoPath.trim('/').replace("..", "_")
        return File(imageCacheDir, safePath)
    }

    private fun upsertLocalEntry(entry: CachedMemoEntry) {
        val current = _entries.value.toMutableList()
        val idx = current.indexOfFirst { it.memo.id == entry.memo.id }
        if (idx >= 0) {
            current[idx] = entry
        } else {
            current.add(0, entry)
        }
        commitEntries(current)
    }

    private fun commitEntries(entries: List<CachedMemoEntry>) {
        _entries.value = entries
        _memos.value = MemoFilterLogic.sortMemos(entries.map { it.memo })
        runCatching {
            cacheFile.writeText(json.encodeToString(entries), Charsets.UTF_8)
        }
    }

    private fun loadCachedEntries(): List<CachedMemoEntry> {
        val savedVersion = prefs.getInt(KEY_CACHE_SCHEMA_VERSION, 1)
        val entries = if (cacheFile.exists()) {
            runCatching {
                json.decodeFromString<List<CachedMemoEntry>>(cacheFile.readText(Charsets.UTF_8))
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        if (savedVersion < CACHE_SCHEMA_VERSION) {
            // 스키마 변경 시 이전 캐시 SHA를 초기화해 다음 동기화에서 최신 필드(format, category 등)를 다시 내려받도록 한다.
            val migrated = entries.map { entry ->
                if (entry.pendingUpload) entry else entry.copy(remoteSha = "")
            }
            prefs.edit().putInt(KEY_CACHE_SCHEMA_VERSION, CACHE_SCHEMA_VERSION).apply()
            return migrated
        }
        return entries
    }

    private fun loadSettings(): SyncSettings {
        val raw = prefs.getString(KEY_SETTINGS_JSON, null)
        val decoded = if (!raw.isNullOrBlank()) {
            runCatching { json.decodeFromString<SyncSettings>(raw) }.getOrNull()
        } else {
            null
        }
        return (decoded ?: SyncSettings()).let { s ->
            s.copy(
                repo = s.repo.ifBlank { BuildConfig.DEFAULT_DATA_REPO },
                branch = s.branch.ifBlank { BuildConfig.DEFAULT_DATA_BRANCH },
                deviceName = s.deviceName.ifBlank { defaultDeviceName() },
            )
        }
    }

    private fun defaultDeviceName(): String {
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        return if (model.startsWith(manufacturer, ignoreCase = true)) {
            model
        } else {
            "$manufacturer $model".trim()
        }.ifBlank { "Android" }
    }

    companion object {
        private const val CACHE_SCHEMA_VERSION = 2
        private const val KEY_CACHE_SCHEMA_VERSION = "cache_schema_version"
        private const val KEY_SETTINGS_JSON = "sync_settings_json"
        private const val KEY_LAST_SYNCED_AT = "last_synced_at"
    }
}

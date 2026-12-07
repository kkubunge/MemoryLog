package com.kkubunge.memorylog.model

import kotlinx.serialization.Serializable

@Serializable
data class MemoImageRef(
    val id: String,
    val path: String,
    val fileName: String,
    val mimeType: String = "image/jpeg",
    val sizeBytes: Long = 0L,
    val sha: String = "",
)

@Serializable
data class MemoItem(
    val id: String,
    val title: String = "",
    val content: String = "",
    val deviceName: String = "Android",
    val deviceType: String = "MOBILE",
    val pinned: Boolean = false,
    val tags: List<String> = emptyList(),
    val images: List<MemoImageRef> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class SyncSettings(
    val repo: String = "",
    val branch: String = "main",
    val token: String = "",
    val deviceName: String = "",
    val autoSyncOnResume: Boolean = true,
    val autoCheckUpdateOnLaunch: Boolean = true,
    val skippedUpdateVersionCode: Int = 0,
)

@Serializable
data class CachedMemoEntry(
    val memo: MemoItem,
    val remoteSha: String = "",
    val pendingUpload: Boolean = false,
)

@Serializable
data class SetupPayload(
    val repo: String,
    val branch: String = "main",
    val token: String,
)

enum class DeviceFilter(val label: String) {
    ALL("전체"),
    PINNED("고정됨"),
    WITH_IMAGE("사진 포함"),
    MOBILE("폰"),
    PC("PC"),
}

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data class Syncing(val message: String = "동기화 중...") : SyncStatus
    data class Success(val syncedAtMillis: Long, val memoCount: Int) : SyncStatus
    data class Error(val message: String) : SyncStatus
    data object NeedsConfig : SyncStatus
}

object MemoFilterLogic {
    fun sortMemos(memos: List<MemoItem>): List<MemoItem> {
        return memos.sortedWith(
            compareByDescending<MemoItem> { it.pinned }
                .thenByDescending { it.updatedAt }
                .thenByDescending { it.createdAt },
        )
    }

    fun filterMemos(
        memos: List<MemoItem>,
        query: String,
        deviceFilter: DeviceFilter,
        selectedTag: String?,
    ): List<MemoItem> {
        val trimmedQuery = query.trim().lowercase()
        return sortMemos(memos).filter { memo ->
            val matchesDevice = when (deviceFilter) {
                DeviceFilter.ALL -> true
                DeviceFilter.PINNED -> memo.pinned
                DeviceFilter.WITH_IMAGE -> memo.images.isNotEmpty()
                DeviceFilter.MOBILE -> memo.deviceType.equals("MOBILE", ignoreCase = true)
                DeviceFilter.PC -> memo.deviceType.equals("PC", ignoreCase = true)
            }
            val matchesTag = selectedTag.isNullOrBlank() ||
                memo.tags.any { it.equals(selectedTag, ignoreCase = true) }
            val matchesQuery = trimmedQuery.isEmpty() ||
                memo.title.lowercase().contains(trimmedQuery) ||
                memo.content.lowercase().contains(trimmedQuery) ||
                memo.deviceName.lowercase().contains(trimmedQuery) ||
                memo.tags.any { it.lowercase().contains(trimmedQuery) }
            matchesDevice && matchesTag && matchesQuery
        }
    }
}

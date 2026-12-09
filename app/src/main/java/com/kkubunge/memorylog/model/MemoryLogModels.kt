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

enum class MemoFormat(val code: String, val label: String) {
    TEXT("TEXT", "일반 텍스트"),
    MARKDOWN("MARKDOWN", "마크다운"),
    ;

    companion object {
        fun fromCode(code: String?): MemoFormat {
            return if (code.equals(MARKDOWN.code, ignoreCase = true)) MARKDOWN else TEXT
        }
    }
}

@Serializable
data class MemoItem(
    val id: String,
    val title: String = "",
    val content: String = "",
    val format: String = MemoFormat.TEXT.code,
    val category: String = "",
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

object CategoryDefaults {
    val presets = listOf("업무", "개인", "아이디어", "링크/자료", "쇼핑/할일", "일기")
    const val UNCATEGORIZED = "미분류"

    fun displayName(raw: String): String = raw.trim().ifBlank { UNCATEGORIZED }

    fun allSelectableCategories(memos: List<MemoItem>): List<String> {
        val result = linkedSetOf<String>()
        result.addAll(presets)
        for (memo in memos) {
            val cat = memo.category.trim()
            if (cat.isNotBlank()) result.add(cat)
        }
        return result.toList()
    }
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
        selectedCategory: String? = null,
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
            val matchesCategory = when (selectedCategory) {
                null -> true
                "" -> memo.category.isBlank()
                else -> memo.category.trim().equals(selectedCategory.trim(), ignoreCase = true)
            }
            val matchesTag = selectedTag.isNullOrBlank() ||
                memo.tags.any { it.equals(selectedTag, ignoreCase = true) }
            val matchesQuery = trimmedQuery.isEmpty() ||
                memo.title.lowercase().contains(trimmedQuery) ||
                memo.content.lowercase().contains(trimmedQuery) ||
                memo.category.lowercase().contains(trimmedQuery) ||
                memo.deviceName.lowercase().contains(trimmedQuery) ||
                memo.tags.any { it.lowercase().contains(trimmedQuery) }
            matchesDevice && matchesCategory && matchesTag && matchesQuery
        }
    }

    fun groupByCategory(memos: List<MemoItem>): List<Pair<String, List<MemoItem>>> {
        val sorted = sortMemos(memos)
        val grouped = sorted.groupBy { it.category.trim() }
        val presetOrder = CategoryDefaults.presets.withIndex().associate { it.value to it.index }

        val keys = grouped.keys.sortedWith(
            compareBy<String>(
                { it.isBlank() }, // 미분류("")는 항상 맨 뒤
                { presetOrder[it] ?: Int.MAX_VALUE },
                { it },
            ),
        )
        return keys.map { key ->
            CategoryDefaults.displayName(key) to grouped.getValue(key)
        }
    }
}

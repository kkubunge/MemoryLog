package com.kkubunge.memorylog

import com.kkubunge.memorylog.model.CategoryDefaults
import com.kkubunge.memorylog.model.DeviceFilter
import com.kkubunge.memorylog.model.MemoFilterLogic
import com.kkubunge.memorylog.model.MemoFormat
import com.kkubunge.memorylog.model.MemoImageRef
import com.kkubunge.memorylog.model.MemoItem
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class MemoModelTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `memo item serialization preserves korean text category and image refs`() {
        val memo = MemoItem(
            id = "memo_1",
            title = "회의 메모",
            content = "PC에서 적은 한글 메모 내용입니다.",
            category = "업무",
            deviceName = "내 PC",
            deviceType = "PC",
            pinned = true,
            tags = listOf("업무", "참고"),
            images = listOf(
                MemoImageRef(
                    id = "img_1",
                    path = "images/memo_1/img_1.jpg",
                    fileName = "screenshot.jpg",
                    sizeBytes = 20480L,
                ),
            ),
            createdAt = 1000L,
            updatedAt = 2000L,
        )

        val encoded = json.encodeToString(memo)
        val decoded = json.decodeFromString<MemoItem>(encoded)
        assertEquals(memo, decoded)
    }

    @Test
    fun `legacy memo json without category decodes with empty string`() {
        val legacyJson = """{"id":"old_1","title":"기존 메모","content":"본문"}"""
        val decoded = json.decodeFromString<MemoItem>(legacyJson)
        assertEquals("", decoded.category)
        assertEquals(MemoFormat.TEXT.code, decoded.format)
        assertEquals(MemoFormat.TEXT, MemoFormat.fromCode(decoded.format))
        assertEquals(CategoryDefaults.UNCATEGORIZED, CategoryDefaults.displayName(decoded.category))
    }

    @Test
    fun `markdown format roundtrip works`() {
        val memo = MemoItem(id = "md_1", title = "MD", content = "# Hello", format = MemoFormat.MARKDOWN.code)
        val decoded = json.decodeFromString<MemoItem>(json.encodeToString(memo))
        assertEquals(MemoFormat.MARKDOWN, MemoFormat.fromCode(decoded.format))
    }

    @Test
    fun `filter and group by category works with uncategorized last`() {
        val m1 = MemoItem(id = "1", title = "폰 메모", content = "테스트", category = "개인", deviceType = "MOBILE", pinned = false, tags = listOf("일상"), updatedAt = 300L)
        val m2 = MemoItem(id = "2", title = "PC 고정", content = "자료", category = "업무", deviceType = "PC", pinned = true, tags = listOf("업무"), updatedAt = 100L)
        val m3 = MemoItem(id = "3", title = "미분류 메모", content = "이미지", category = "", deviceType = "MOBILE", pinned = false, images = listOf(MemoImageRef("i1", "images/3/i1.jpg", "a.jpg")), updatedAt = 200L)

        val sorted = MemoFilterLogic.sortMemos(listOf(m1, m2, m3))
        assertEquals(listOf("2", "1", "3"), sorted.map { it.id })

        val onlyWork = MemoFilterLogic.filterMemos(sorted, "", DeviceFilter.ALL, null, selectedCategory = "업무")
        assertEquals(listOf("2"), onlyWork.map { it.id })

        val onlyUncategorized = MemoFilterLogic.filterMemos(sorted, "", DeviceFilter.ALL, null, selectedCategory = "")
        assertEquals(listOf("3"), onlyUncategorized.map { it.id })

        val grouped = MemoFilterLogic.groupByCategory(sorted)
        assertEquals(listOf("업무", "개인", CategoryDefaults.UNCATEGORIZED), grouped.map { it.first })
    }
}

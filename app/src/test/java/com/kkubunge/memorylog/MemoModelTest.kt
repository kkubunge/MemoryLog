package com.kkubunge.memorylog

import com.kkubunge.memorylog.model.DeviceFilter
import com.kkubunge.memorylog.model.MemoFilterLogic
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
    fun `memo item serialization preserves korean text and image refs`() {
        val memo = MemoItem(
            id = "memo_1",
            title = "회의 메모",
            content = "PC에서 적은 한글 메모 내용입니다.",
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
    fun `filter and sort orders pinned first and filters by device and tag`() {
        val m1 = MemoItem(id = "1", title = "폰 메모", content = "테스트", deviceType = "MOBILE", pinned = false, tags = listOf("일상"), updatedAt = 300L)
        val m2 = MemoItem(id = "2", title = "PC 고정", content = "자료", deviceType = "PC", pinned = true, tags = listOf("업무"), updatedAt = 100L)
        val m3 = MemoItem(id = "3", title = "사진 메모", content = "이미지", deviceType = "MOBILE", pinned = false, images = listOf(MemoImageRef("i1", "images/3/i1.jpg", "a.jpg")), updatedAt = 200L)

        val sorted = MemoFilterLogic.sortMemos(listOf(m1, m2, m3))
        assertEquals(listOf("2", "1", "3"), sorted.map { it.id })

        val onlyPc = MemoFilterLogic.filterMemos(sorted, "", DeviceFilter.PC, null)
        assertEquals(listOf("2"), onlyPc.map { it.id })

        val onlyImg = MemoFilterLogic.filterMemos(sorted, "", DeviceFilter.WITH_IMAGE, null)
        assertEquals(listOf("3"), onlyImg.map { it.id })

        val byTag = MemoFilterLogic.filterMemos(sorted, "", DeviceFilter.ALL, "일상")
        assertEquals(listOf("1"), byTag.map { it.id })
    }
}

package com.kkubunge.memorylog

import com.kkubunge.memorylog.util.MarkdownBlock
import com.kkubunge.memorylog.util.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {
    @Test
    fun `parse headings code quote list checklist divider and table`() {
        val sample = """
            # 제목 1
            ## 소제목
            일반 **굵은** 문장입니다.
            
            > 인용구 첫 줄
            > 인용구 둘째 줄
            
            - [ ] 할 일 1
            - [x] 완료된 일
            - 일반 목록
            1. 번호 목록
            
            ---
            
            ```kotlin
            val x = 1
            ```
            
            | 이름 | 역할 |
            | --- | --- |
            | 폰 | 작성 |
        """.trimIndent()

        val blocks = MarkdownParser.parseBlocks(sample)
        assertTrue(blocks[0] is MarkdownBlock.Heading && (blocks[0] as MarkdownBlock.Heading).level == 1)
        assertTrue(blocks[1] is MarkdownBlock.Heading && (blocks[1] as MarkdownBlock.Heading).level == 2)
        assertTrue(blocks[2] is MarkdownBlock.Paragraph)
        assertTrue(blocks[3] is MarkdownBlock.Quote)
        assertTrue(blocks[4] is MarkdownBlock.ChecklistItem && !(blocks[4] as MarkdownBlock.ChecklistItem).checked)
        assertTrue(blocks[5] is MarkdownBlock.ChecklistItem && (blocks[5] as MarkdownBlock.ChecklistItem).checked)
        assertTrue(blocks[6] is MarkdownBlock.BulletItem)
        assertTrue(blocks[7] is MarkdownBlock.NumberedItem)
        assertTrue(blocks[8] is MarkdownBlock.Divider)
        assertTrue(blocks[9] is MarkdownBlock.CodeBlock && (blocks[9] as MarkdownBlock.CodeBlock).language == "kotlin")
        assertTrue(blocks[10] is MarkdownBlock.Table)
    }

    @Test
    fun `toggleChecklistLine flips unchecked and checked state`() {
        val md = "- [ ] 첫번째\n- [x] 두번째"
        val toggled1 = MarkdownParser.toggleChecklistLine(md, 0)
        assertEquals("- [x] 첫번째\n- [x] 두번째", toggled1)
        val toggled2 = MarkdownParser.toggleChecklistLine(toggled1, 1)
        assertEquals("- [x] 첫번째\n- [ ] 두번째", toggled2)
    }

    @Test
    fun `toPlainPreview strips markdown syntax cleanly`() {
        val md = "# 회의록\n**중요** 내용과 [구글](https://google.com)"
        val preview = MarkdownParser.toPlainPreview(md)
        assertEquals("회의록\n중요 내용과 구글", preview)
    }
}

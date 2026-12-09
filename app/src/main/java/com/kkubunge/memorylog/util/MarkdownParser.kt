package com.kkubunge.memorylog.util

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class Quote(val lines: List<String>) : MarkdownBlock
    data class BulletItem(val text: String) : MarkdownBlock
    data class NumberedItem(val number: String, val text: String) : MarkdownBlock
    data class ChecklistItem(val lineIndex: Int, val checked: Boolean, val text: String) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

object MarkdownParser {
    private val headingRegex = Regex("""^(#{1,3})\s+(.+)$""")
    private val checklistRegex = Regex("""^[-*]\s+\[([ xX])]\s*(.*)$""")
    private val bulletRegex = Regex("""^[-*+]\s+(.+)$""")
    private val numberedRegex = Regex("""^(\d+)\.\s+(.+)$""")
    private val dividerRegex = Regex("""^([-*_])\1{2,}\s*$""")
    private val tableSepRegex = Regex("""^\|?(\s*:?-{3,}:?\s*\|)+\s*:?-{3,}:?\s*\|?$""")

    fun parseBlocks(markdown: String): List<MarkdownBlock> {
        val lines = markdown.replace("\r\n", "\n").split('\n')
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // 1. 펜스 코드블록 ```
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size) i++
                blocks.add(MarkdownBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n")))
                continue
            }

            // 2. 구분선 --- / *** / ___
            if (dividerRegex.matches(trimmed)) {
                blocks.add(MarkdownBlock.Divider)
                i++
                continue
            }

            // 3. 제목 #, ##, ###
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                blocks.add(
                    MarkdownBlock.Heading(
                        level = headingMatch.groupValues[1].length,
                        text = headingMatch.groupValues[2].trim(),
                    ),
                )
                i++
                continue
            }

            // 4. 표 (헤더 + 구분선)
            if (trimmed.contains('|') && i + 1 < lines.size && tableSepRegex.matches(lines[i + 1].trim())) {
                val headers = parseTableRow(trimmed)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size) {
                    val rowTrimmed = lines[i].trim()
                    if (rowTrimmed.isEmpty() || !rowTrimmed.contains('|')) break
                    rows.add(parseTableRow(rowTrimmed))
                    i++
                }
                blocks.add(MarkdownBlock.Table(headers = headers, rows = rows))
                continue
            }

            // 5. 인용구 >
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trimStart())
                    i++
                }
                blocks.add(MarkdownBlock.Quote(lines = quoteLines))
                continue
            }

            // 6. 체크리스트 - [ ] / - [x]
            val checkMatch = checklistRegex.matchEntire(trimmed)
            if (checkMatch != null) {
                val checked = checkMatch.groupValues[1].equals("x", ignoreCase = true)
                blocks.add(
                    MarkdownBlock.ChecklistItem(
                        lineIndex = i,
                        checked = checked,
                        text = checkMatch.groupValues[2],
                    ),
                )
                i++
                continue
            }

            // 7. 글머리 목록 - / *
            val bulletMatch = bulletRegex.matchEntire(trimmed)
            if (bulletMatch != null) {
                blocks.add(MarkdownBlock.BulletItem(text = bulletMatch.groupValues[1]))
                i++
                continue
            }

            // 8. 번호 목록 1.
            val numberedMatch = numberedRegex.matchEntire(trimmed)
            if (numberedMatch != null) {
                blocks.add(
                    MarkdownBlock.NumberedItem(
                        number = numberedMatch.groupValues[1],
                        text = numberedMatch.groupValues[2],
                    ),
                )
                i++
                continue
            }

            // 9. 일반 문단 (연속된 일반 줄 묶기)
            val paraLines = mutableListOf<String>()
            while (i < lines.size) {
                val cur = lines[i]
                val curTrimmed = cur.trim()
                if (
                    curTrimmed.isEmpty() ||
                    curTrimmed.startsWith("```") ||
                    curTrimmed.startsWith(">") ||
                    dividerRegex.matches(curTrimmed) ||
                    headingRegex.matches(curTrimmed) ||
                    checklistRegex.matches(curTrimmed) ||
                    bulletRegex.matches(curTrimmed) ||
                    numberedRegex.matches(curTrimmed) ||
                    (curTrimmed.contains('|') && i + 1 < lines.size && tableSepRegex.matches(lines[i + 1].trim()))
                ) {
                    break
                }
                paraLines.add(cur)
                i++
            }
            blocks.add(MarkdownBlock.Paragraph(text = paraLines.joinToString("\n")))
        }

        return blocks
    }

    fun toggleChecklistLine(markdown: String, lineIndex: Int): String {
        val lines = markdown.replace("\r\n", "\n").split('\n').toMutableList()
        if (lineIndex !in lines.indices) return markdown
        val line = lines[lineIndex]
        val updated = when {
            Regex("""^(\s*[-*]\s+)\[ ](\s*.*)$""").matches(line) ->
                line.replaceFirst("[ ]", "[x]")
            Regex("""^(\s*[-*]\s+)\[[xX]](\s*.*)$""").matches(line) ->
                line.replaceFirst(Regex("""\[[xX]]"""), "[ ]")
            else -> line
        }
        lines[lineIndex] = updated
        return lines.joinToString("\n")
    }

    fun toPlainPreview(markdown: String): String {
        return markdown
            .replace("\r\n", "\n")
            .replace(Regex("""```[\s\S]*?```"""), "[코드 블록]")
            .replace(Regex("""\[([^\]]+)]\(([^)]+)\)"""), "$1")
            .replace(Regex("""(?m)^#{1,6}\s+"""), "")
            .replace(Regex("""(?m)^>\s?"""), "")
            .replace(Regex("""(?m)^[-*]\s+\[[ xX]]\s*"""), "☑ ")
            .replace(Regex("""\*\*([^*]+)\*\*"""), "$1")
            .replace(Regex("""~~([^~]+)~~"""), "$1")
            .replace("`", "")
            .trim()
    }

    private fun parseTableRow(line: String): List<String> {
        return line.trim()
            .removePrefix("|")
            .removeSuffix("|")
            .split('|')
            .map { it.trim() }
    }
}

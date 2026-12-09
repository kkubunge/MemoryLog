package com.kkubunge.memorylog.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.kkubunge.memorylog.util.MarkdownBlock
import com.kkubunge.memorylog.util.MarkdownParser

@Composable
fun MarkdownContent(
    markdown: String,
    modifier: Modifier = Modifier,
    onToggleChecklist: ((Int) -> Unit)? = null,
    onOpenUrl: (String) -> Unit = {},
) {
    val blocks = MarkdownParser.parseBlocks(markdown)
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    SelectionContainer {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (blocks.isEmpty()) {
                Text(
                    text = "(내용 없음)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = mutedColor,
                )
            }

            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val style = when (block.level) {
                            1 -> MaterialTheme.typography.headlineSmall
                            2 -> MaterialTheme.typography.titleLarge
                            else -> MaterialTheme.typography.titleMedium
                        }
                        MarkdownInlineText(
                            rawText = block.text,
                            style = style.copy(fontWeight = FontWeight.Bold, color = onSurface),
                            linkColor = primaryColor,
                            inlineCodeBg = codeBg,
                            onOpenUrl = onOpenUrl,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }

                    is MarkdownBlock.CodeBlock -> {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                if (block.language.isNotBlank()) {
                                    Text(
                                        text = block.language,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = mutedColor,
                                        modifier = Modifier.padding(bottom = 4.dp),
                                    )
                                }
                                Text(
                                    text = block.code,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                )
                            }
                        }
                    }

                    is MarkdownBlock.Quote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(primaryColor),
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                block.lines.forEach { qLine ->
                                    MarkdownInlineText(
                                        rawText = qLine,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = onSurface.copy(alpha = 0.85f),
                                        ),
                                        linkColor = primaryColor,
                                        inlineCodeBg = codeBg,
                                        onOpenUrl = onOpenUrl,
                                    )
                                }
                            }
                        }
                    }

                    is MarkdownBlock.BulletItem -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = primaryColor,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                            MarkdownInlineText(
                                rawText = block.text,
                                style = MaterialTheme.typography.bodyLarge.copy(color = onSurface),
                                linkColor = primaryColor,
                                inlineCodeBg = codeBg,
                                onOpenUrl = onOpenUrl,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.NumberedItem -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "${block.number}.",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryColor,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                            MarkdownInlineText(
                                rawText = block.text,
                                style = MaterialTheme.typography.bodyLarge.copy(color = onSurface),
                                linkColor = primaryColor,
                                inlineCodeBg = codeBg,
                                onOpenUrl = onOpenUrl,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.ChecklistItem -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = onToggleChecklist != null) {
                                    onToggleChecklist?.invoke(block.lineIndex)
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (block.checked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                contentDescription = if (block.checked) "완료됨" else "미완료",
                                tint = if (block.checked) primaryColor else mutedColor,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            MarkdownInlineText(
                                rawText = block.text,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = if (block.checked) mutedColor else onSurface,
                                    textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None,
                                ),
                                linkColor = primaryColor,
                                inlineCodeBg = codeBg,
                                onOpenUrl = onOpenUrl,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MarkdownBlock.Divider -> {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }

                    is MarkdownBlock.Table -> {
                        val borderColor = MaterialTheme.colorScheme.outlineVariant
                        val colWidths = block.headers.indices.map { colIdx ->
                            val headerLen = block.headers.getOrNull(colIdx)?.length ?: 0
                            val maxCellLen = block.rows.maxOfOrNull { row ->
                                row.getOrNull(colIdx)?.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), " ")?.length ?: 0
                            } ?: 0
                            val maxLen = maxOf(headerLen, maxCellLen)
                            when {
                                maxLen <= 8 -> 104.dp
                                maxLen <= 20 -> 148.dp
                                maxLen <= 45 -> 200.dp
                                else -> 250.dp
                            }
                        }
                        val totalWidth = colWidths.fold(0.dp) { acc, w -> acc + w }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .border(1.dp, borderColor, RoundedCornerShape(8.dp)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .width(totalWidth)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                block.headers.forEachIndexed { idx, header ->
                                    MarkdownInlineText(
                                        rawText = header,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = onSurface,
                                        ),
                                        linkColor = primaryColor,
                                        inlineCodeBg = codeBg,
                                        onOpenUrl = onOpenUrl,
                                        modifier = Modifier
                                            .width(colWidths[idx])
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                    )
                                }
                            }
                            block.rows.forEachIndexed { rowIdx, row ->
                                HorizontalDivider(
                                    modifier = Modifier.width(totalWidth),
                                    color = borderColor,
                                )
                                val rowBg = if (rowIdx % 2 == 1) {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                } else {
                                    Color.Transparent
                                }
                                Row(
                                    modifier = Modifier
                                        .width(totalWidth)
                                        .background(rowBg),
                                ) {
                                    block.headers.indices.forEach { idx ->
                                        val cell = row.getOrNull(idx).orEmpty()
                                        MarkdownInlineText(
                                            rawText = cell,
                                            style = MaterialTheme.typography.bodySmall.copy(color = onSurface),
                                            linkColor = primaryColor,
                                            inlineCodeBg = codeBg,
                                            onOpenUrl = onOpenUrl,
                                            modifier = Modifier
                                                .width(colWidths[idx])
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is MarkdownBlock.Paragraph -> {
                        MarkdownInlineText(
                            rawText = block.text,
                            style = MaterialTheme.typography.bodyLarge.copy(color = onSurface),
                            linkColor = primaryColor,
                            inlineCodeBg = codeBg,
                            onOpenUrl = onOpenUrl,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownInlineText(
    rawText: String,
    style: TextStyle,
    linkColor: Color,
    inlineCodeBg: Color,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val annotated = buildMarkdownInlineAnnotatedString(
        raw = rawText,
        linkColor = linkColor,
        inlineCodeBg = inlineCodeBg,
        onOpenUrl = onOpenUrl,
    )
    Text(
        text = annotated,
        style = style,
        modifier = modifier,
    )
}

private val inlineTokenRegex = Regex(
    """(`[^`]+`|\[[^\]]+]\(https?://[^)\s]+\)|\*\*[^*]+\*\*|~~[^~]+~~|\*[^*\n]+\*|https?://[^\s<>"]+)""",
)

fun buildMarkdownInlineAnnotatedString(
    raw: String,
    linkColor: Color,
    inlineCodeBg: Color,
    onOpenUrl: (String) -> Unit,
): AnnotatedString {
    val normalizedRaw = raw.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
    return buildAnnotatedString {
        var cursor = 0
        for (match in inlineTokenRegex.findAll(normalizedRaw)) {
            if (match.range.first > cursor) {
                append(normalizedRaw.substring(cursor, match.range.first))
            }
            val token = match.value
            when {
                token.startsWith("`") && token.endsWith("`") && token.length >= 2 -> {
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = inlineCodeBg,
                        ),
                    )
                    append(token.substring(1, token.length - 1))
                    pop()
                }

                token.startsWith("[") -> {
                    val splitIdx = token.indexOf("](")
                    if (splitIdx > 1 && token.endsWith(")")) {
                        val label = token.substring(1, splitIdx)
                        val url = token.substring(splitIdx + 2, token.length - 1)
                        val link = LinkAnnotation.Url(
                            url = url,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline,
                                ),
                            ),
                            linkInteractionListener = { onOpenUrl(url) },
                        )
                        pushLink(link)
                        append(label)
                        pop()
                    } else {
                        append(token)
                    }
                }

                token.startsWith("**") && token.endsWith("**") && token.length >= 4 -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(token.substring(2, token.length - 2))
                    pop()
                }

                token.startsWith("~~") && token.endsWith("~~") && token.length >= 4 -> {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(token.substring(2, token.length - 2))
                    pop()
                }

                token.startsWith("*") && token.endsWith("*") && token.length >= 2 -> {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(token.substring(1, token.length - 1))
                    pop()
                }

                token.startsWith("http://") || token.startsWith("https://") -> {
                    val link = LinkAnnotation.Url(
                        url = token,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                            ),
                        ),
                        linkInteractionListener = { onOpenUrl(token) },
                    )
                    pushLink(link)
                    append(token)
                    pop()
                }

                else -> append(token)
            }
            cursor = match.range.last + 1
        }
        if (cursor < normalizedRaw.length) {
            append(normalizedRaw.substring(cursor))
        }
    }
}

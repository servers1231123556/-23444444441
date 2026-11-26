package com.aura.assistant.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.assistant.ui.theme.CodeTextStyle

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    compact: Boolean = false,
) {
    val blocks = remember(markdown) { parseMarkdown(markdown) }
    SelectionContainer {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 9.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is MdBlock.Code -> CodeBlock(block)
                    is MdBlock.Heading -> HeadingBlock(block, textColor)
                    is MdBlock.ListItem -> ListItemBlock(block, textColor)
                    is MdBlock.Quote -> QuoteBlock(block, textColor)
                    is MdBlock.Rule -> Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                    is MdBlock.Table -> TableBlock(block, textColor)
                    is MdBlock.Paragraph -> InlineText(block.text, textColor, compact)
                }
            }
        }
    }
}

@Composable
private fun InlineText(text: String, color: Color, compact: Boolean) {
    val annotated = remember(text, color) { buildInlineMarkdown(text, color) }
    Text(
        text = annotated,
        style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
        color = color,
    )
}

@Composable
private fun HeadingBlock(block: MdBlock.Heading, color: Color) {
    val style = when (block.level) {
        1 -> MaterialTheme.typography.headlineSmall
        2 -> MaterialTheme.typography.titleLarge
        3 -> MaterialTheme.typography.titleMedium
        else -> MaterialTheme.typography.titleSmall
    }
    val annotated = remember(block.text, color) { buildInlineMarkdown(block.text, color) }
    Text(
        text = annotated,
        style = style,
        color = color,
        modifier = Modifier.padding(top = if (block.level <= 2) 4.dp else 1.dp),
    )
}

@Composable
private fun ListItemBlock(block: MdBlock.ListItem, color: Color) {
    val annotated = remember(block.text, color) { buildInlineMarkdown(block.text, color) }
    Row(Modifier.fillMaxWidth()) {
        Spacer(Modifier.width((block.depth * 16).dp))
        Text(
            text = if (block.ordered) "${block.number}." else "•",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(if (block.ordered) 24.dp else 18.dp),
        )
        Text(
            text = annotated,
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun QuoteBlock(block: MdBlock.Quote, color: Color) {
    val annotated = remember(block.text, color) { buildInlineMarkdown(block.text, color) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Box(
            Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(Modifier.width(9.dp))
        Text(annotated, style = MaterialTheme.typography.bodyMedium, color = color.copy(alpha = 0.85f))
    }
}

@Composable
private fun TableBlock(block: MdBlock.Table, color: Color) {
    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .horizontalScroll(scroll)
    ) {
        Row(Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            block.headers.forEach { header ->
                Text(
                    buildInlineMarkdown(header, color),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.widthIn(min = 110.dp, max = 220.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
        block.rows.forEachIndexed { index, row ->
            Row(
                Modifier.background(
                    if (index % 2 == 0) Color.Transparent
                    else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f)
                )
            ) {
                row.forEach { cell ->
                    Text(
                        buildInlineMarkdown(cell, color),
                        style = MaterialTheme.typography.bodySmall,
                        color = color,
                        modifier = Modifier.widthIn(min = 110.dp, max = 220.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CodeBlock(block: MdBlock.Code) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
                .padding(start = 12.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                (block.language.ifBlank { "code" }).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Aura code", block.code))
                },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    Icons.Rounded.ContentCopy,
                    contentDescription = "Скопировать код",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Text(
            text = block.code.trimEnd(),
            style = CodeTextStyle,
            color = MaterialTheme.colorScheme.onSurface,
            softWrap = false,
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 11.dp),
        )
    }
}

// ---------------------------------------------------------------------------
// Inline markdown
// ---------------------------------------------------------------------------

private fun buildInlineMarkdown(text: String, baseColor: Color): AnnotatedString = buildAnnotatedString {
    val codeBg = baseColor.copy(alpha = 0.10f)
    val linkColor = Color(0xFF8B7CFF)
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) || text.startsWith("__", i) -> {
                val marker = text.substring(i, i + 2)
                val end = text.indexOf(marker, i + 2)
                if (end > i) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }
            text.startsWith("~~", i) -> {
                val end = text.indexOf("~~", i + 2)
                if (end > i) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }
            text.startsWith("`", i) -> {
                val end = text.indexOf('`', i + 1)
                if (end > i) {
                    withStyle(
                        SpanStyle(
                            fontFamily = CodeTextStyle.fontFamily,
                            background = codeBg,
                            fontSize = 14.sp,
                        )
                    ) {
                        append(" ${text.substring(i + 1, end)} ")
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            text.startsWith("[", i) -> {
                val close = text.indexOf(']', i + 1)
                if (close > i && close + 1 < text.length && text[close + 1] == '(') {
                    val end = text.indexOf(')', close + 2)
                    if (end > close) {
                        val label = text.substring(i + 1, close)
                        val url = text.substring(close + 2, end)
                        if (url.startsWith("http://") || url.startsWith("https://")) {
                            withLink(
                                LinkAnnotation.Url(
                                    url,
                                    TextLinkStyles(
                                        style = SpanStyle(
                                            color = linkColor,
                                            textDecoration = TextDecoration.Underline,
                                        )
                                    )
                                )
                            ) { append(label) }
                            i = end + 1
                            continue
                        }
                    }
                }
                append(text[i])
                i++
            }
            text.startsWith("http://", i) || text.startsWith("https://", i) -> {
                var end = i
                while (end < text.length && !text[end].isWhitespace() && text[end] !in "),.;!?»") end++
                val url = text.substring(i, end)
                withLink(
                    LinkAnnotation.Url(
                        url,
                        TextLinkStyles(
                            style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
                        )
                    )
                ) { append(url) }
                i = end
            }
            text[i] == '*' || text[i] == '_' -> {
                val marker = text[i]
                if (i + 1 < text.length && text[i + 1] != marker) {
                    val end = text.indexOf(marker, i + 1)
                    if (end > i && end - i < 240) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(text.substring(i + 1, end))
                        }
                        i = end + 1
                        continue
                    }
                }
                append(text[i])
                i++
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Block parser
// ---------------------------------------------------------------------------

private sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Code(val language: String, val code: String) : MdBlock
    data class ListItem(val ordered: Boolean, val number: Int, val text: String, val depth: Int) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock
    data object Rule : MdBlock
}

private fun parseMarkdown(source: String): List<MdBlock> {
    val text = source.replace("\r\n", "\n")
    if (text.isBlank()) return emptyList()
    val lines = text.split("\n")
    val blocks = ArrayList<MdBlock>()
    var i = 0

    while (i < lines.size) {
        val raw = lines[i]
        val line = raw.trimEnd()
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        if (trimmed.startsWith("```")) {
            val language = trimmed.removePrefix("```").trim()
            val code = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                if (code.isNotEmpty()) code.append('\n')
                code.append(lines[i])
                i++
            }
            if (i < lines.size) i++
            blocks.add(MdBlock.Code(language, code.toString()))
            continue
        }

        val heading = Regex("^(#{1,6})\\s+(.*)$").find(trimmed)
        if (heading != null) {
            blocks.add(MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2].trim()))
            i++
            continue
        }

        if (isRule(trimmed)) {
            blocks.add(MdBlock.Rule)
            i++
            continue
        }

        if (isTableStart(lines, i)) {
            val headers = splitTableRow(line)
            i += 2
            val rows = ArrayList<List<String>>()
            while (i < lines.size && lines[i].contains("|") && lines[i].trim().isNotBlank()) {
                rows.add(splitTableRow(lines[i]))
                i++
            }
            blocks.add(MdBlock.Table(headers, rows))
            continue
        }

        if (trimmed.startsWith(">")) {
            val quote = StringBuilder()
            while (i < lines.size && lines[i].trimStart().startsWith(">")) {
                val part = lines[i].trimStart().removePrefix(">").trimStart()
                if (quote.isNotEmpty()) quote.append(' ')
                quote.append(part)
                i++
            }
            blocks.add(MdBlock.Quote(quote.toString()))
            continue
        }

        val listMatch = Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$").find(line)
        if (listMatch != null) {
            val indent = listMatch.groupValues[1].length
            val marker = listMatch.groupValues[2]
            val ordered = marker.first().isDigit()
            val number = marker.dropLast(1).toIntOrNull() ?: 1
            val itemText = StringBuilder(listMatch.groupValues[3])
            i++
            while (i < lines.size) {
                val next = lines[i]
                if (next.trim().isEmpty()) break
                if (Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$").containsMatchIn(next)) break
                if (next.startsWith(" ") || next.startsWith("\t")) {
                    if (itemText.isNotEmpty()) itemText.append(' ')
                    itemText.append(next.trim())
                    i++
                } else break
            }
            blocks.add(
                MdBlock.ListItem(
                    ordered = ordered,
                    number = number,
                    text = itemText.toString(),
                    depth = (indent / 2).coerceIn(0, 4),
                )
            )
            continue
        }

        val paragraph = StringBuilder(trimmed)
        i++
        while (i < lines.size) {
            val next = lines[i]
            if (next.trim().isEmpty()) break
            if (next.trim().startsWith("```") || next.trim().startsWith(">") ||
                next.trim().matches(Regex("^#{1,6}\\s+.*")) ||
                isRule(next.trim()) || isTableStart(lines, i) ||
                Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$").containsMatchIn(next)
            ) break
            if (paragraph.isNotEmpty()) paragraph.append(' ')
            paragraph.append(next.trim())
            i++
        }
        blocks.add(MdBlock.Paragraph(paragraph.toString()))
    }
    return blocks
}

private fun isRule(line: String): Boolean =
    line == "---" || line == "***" || line == "___" ||
        Regex("^([-*_])\\1{2,}$").matches(line)

private fun isTableStart(lines: List<String>, index: Int): Boolean {
    if (index + 1 >= lines.size) return false
    if (!lines[index].contains("|")) return false
    val separator = lines[index + 1].trim()
    if (!separator.contains("-") || !separator.contains("|")) return false
    return separator.replace("|", "").replace(":", "").replace("-", "").replace(" ", "").isEmpty()
}

private fun splitTableRow(line: String): List<String> {
    var clean = line.trim()
    if (clean.startsWith("|")) clean = clean.substring(1)
    if (clean.endsWith("|")) clean = clean.dropLast(1)
    return clean.split("|").map { it.trim() }
}

package com.kodex.agent.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Bullet(val text: String) : MdBlock
    data class Numbered(val number: String, val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val language: String, val code: String) : MdBlock
    data class Table(val rows: List<List<String>>) : MdBlock
    data object Rule : MdBlock
}

@Composable
fun MarkdownContent(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified
) {
    val blocks = remember(text) { parseMarkdown(text) }
    val contentColor = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color
    val bodyStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp, lineHeight = 24.sp)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Paragraph -> InlineMarkdown(block.text, bodyStyle, contentColor)
                is MdBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleLarge
                        else -> MaterialTheme.typography.titleMedium
                    }
                    InlineMarkdown(block.text, style, contentColor)
                }
                is MdBlock.Bullet -> BulletRow("•", block.text, bodyStyle, contentColor)
                is MdBlock.Numbered -> BulletRow("${block.number}.", block.text, bodyStyle, contentColor)
                is MdBlock.Quote -> {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier
                                .padding(top = 3.dp, bottom = 3.dp)
                                .width(3.dp)
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                        )
                        Spacer(Modifier.width(11.dp))
                        InlineMarkdown(
                            block.text,
                            bodyStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                is MdBlock.Code -> CodeBlock(block.language, block.code)
                is MdBlock.Table -> TableBlock(block.rows)
                MdBlock.Rule -> HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun BulletRow(marker: String, text: String, style: TextStyle, color: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            text = marker,
            style = style.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.widthIn(min = 21.dp, max = 34.dp)
        )
        Spacer(Modifier.width(7.dp))
        InlineMarkdown(text, style, color, Modifier.weight(1f))
    }
}

@Composable
fun InlineMarkdown(
    text: String,
    style: TextStyle,
    color: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val resolvedColor = if (color == Color.Unspecified) scheme.onSurface else color
    val annotated = remember(text, scheme.tertiary, scheme.surfaceVariant, scheme.primary) {
        buildInlineMarkdown(
            text = text,
            linkColor = scheme.tertiary,
            codeBackground = scheme.surfaceVariant,
            codeColor = scheme.primary
        )
    }
    Text(
        text = annotated,
        style = style.copy(color = resolvedColor),
        modifier = modifier
    )
}

@Composable
private fun CodeBlock(language: String, code: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 13.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language.ifBlank { "code" }.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        copied = true
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = "Salin kode",
                        tint = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 13.dp, vertical = 12.dp)
            ) {
                Text(
                    text = code.trimEnd(),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun TableBlock(rows: List<List<String>>) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp)
        ) {
            rows.forEachIndexed { rowIndex, row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { cell ->
                        Box(
                            Modifier
                                .widthIn(min = 120.dp, max = 220.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            InlineMarkdown(
                                text = cell,
                                style = if (rowIndex == 0) MaterialTheme.typography.titleSmall
                                else MaterialTheme.typography.bodySmall,
                                color = if (rowIndex == 0) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (rowIndex == 0 && rows.size > 1) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

private fun parseMarkdown(text: String): List<MdBlock> {
    val blocks = mutableListOf<MdBlock>()
    val lines = text.replace("\r\n", "\n").lines()
    var i = 0
    val paragraph = StringBuilder()

    fun flushParagraph() {
        if (paragraph.isNotBlank()) {
            blocks += MdBlock.Paragraph(paragraph.toString().trim())
            paragraph.clear()
        }
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.startsWith("```")) {
            flushParagraph()
            val language = trimmed.removePrefix("```").trim()
            val code = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                code.appendLine(lines[i])
                i++
            }
            if (i < lines.size) i++ // closing fence
            blocks += MdBlock.Code(language, code.toString().trimEnd())
            continue
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
            i++
            continue
        }

        val heading = Regex("^(#{1,4})\\s+(.+)$").matchEntire(trimmed)
        if (heading != null) {
            flushParagraph()
            blocks += MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2].trim())
            i++
            continue
        }

        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            flushParagraph()
            blocks += MdBlock.Rule
            i++
            continue
        }

        if (trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.count { it == '|' } >= 3) {
            flushParagraph()
            val rows = mutableListOf<List<String>>()
            while (i < lines.size) {
                val rowLine = lines[i].trim()
                if (!(rowLine.startsWith("|") && rowLine.endsWith("|") && rowLine.count { it == '|' } >= 3)) break
                val cells = rowLine.trim('|').split("|").map { it.trim() }
                val separator = cells.isNotEmpty() && cells.all { Regex("^:?-{2,}:?$").matches(it) }
                if (!separator) rows += cells
                i++
            }
            if (rows.isNotEmpty()) blocks += MdBlock.Table(rows)
            continue
        }

        val bullet = Regex("^\\s*[-*+]\\s+(.+)$").matchEntire(line)
        if (bullet != null) {
            flushParagraph()
            blocks += MdBlock.Bullet(bullet.groupValues[1].trim())
            i++
            continue
        }

        val numbered = Regex("^\\s*(\\d+)[.)]\\s+(.+)$").matchEntire(line)
        if (numbered != null) {
            flushParagraph()
            blocks += MdBlock.Numbered(numbered.groupValues[1], numbered.groupValues[2].trim())
            i++
            continue
        }

        if (trimmed.startsWith(">")) {
            flushParagraph()
            blocks += MdBlock.Quote(trimmed.removePrefix(">").trim())
            i++
            continue
        }

        if (paragraph.isNotEmpty()) paragraph.append("\n")
        paragraph.append(line.trimEnd())
        i++
    }
    flushParagraph()
    return blocks
}

private fun buildInlineMarkdown(
    text: String,
    linkColor: Color,
    codeBackground: Color,
    codeColor: Color
): AnnotatedString = buildAnnotatedString {
    appendInline(this, text, linkColor, codeBackground, codeColor, 0)
}

private fun appendInline(
    builder: AnnotatedString.Builder,
    text: String,
    linkColor: Color,
    codeBackground: Color,
    codeColor: Color,
    depth: Int
) {
    if (depth > 4) {
        builder.append(text)
        return
    }
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) || text.startsWith("__", i) -> {
                val marker = text.substring(i, i + 2)
                val end = text.indexOf(marker, i + 2)
                if (end > i + 2) {
                    val inner = text.substring(i + 2, end)
                    builder.withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        appendInline(this, inner, linkColor, codeBackground, codeColor, depth + 1)
                    }
                    i = end + 2
                } else {
                    builder.append(text[i])
                    i++
                }
            }

            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    val code = text.substring(i + 1, end)
                    builder.withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBackground,
                            color = codeColor
                        )
                    ) { append(code) }
                    i = end + 1
                } else {
                    builder.append(text[i])
                    i++
                }
            }

            text[i] == '[' -> {
                val labelEnd = text.indexOf(']', i + 1)
                val urlStart = if (labelEnd > i + 1 && labelEnd + 1 < text.length && text[labelEnd + 1] == '(') labelEnd + 2 else -1
                val urlEnd = if (urlStart > 0) text.indexOf(')', urlStart) else -1
                if (labelEnd > i + 1 && urlStart > 0 && urlEnd > urlStart) {
                    val label = text.substring(i + 1, labelEnd)
                    val url = text.substring(urlStart, urlEnd).trim()
                    if (url.startsWith("http://") || url.startsWith("https://")) {
                        builder.withLink(
                            LinkAnnotation.Url(
                                url,
                                TextLinkStyles(
                                    style = SpanStyle(
                                        color = linkColor,
                                        textDecoration = TextDecoration.Underline
                                    )
                                )
                            )
                        ) {
                            appendInline(this, label, linkColor, codeBackground, codeColor, depth + 1)
                        }
                        i = urlEnd + 1
                    } else {
                        builder.append(text[i])
                        i++
                    }
                } else {
                    builder.append(text[i])
                    i++
                }
            }

            (text[i] == '*' || text[i] == '_') && i + 1 < text.length && !text[i + 1].isWhitespace() -> {
                val marker = text[i]
                val end = text.indexOf(marker, i + 1)
                if (end > i + 1 && !text[end - 1].isWhitespace()) {
                    val inner = text.substring(i + 1, end)
                    builder.withStyle(SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)) {
                        appendInline(this, inner, linkColor, codeBackground, codeColor, depth + 1)
                    }
                    i = end + 1
                } else {
                    builder.append(text[i])
                    i++
                }
            }

            else -> {
                builder.append(text[i])
                i++
            }
        }
    }
}

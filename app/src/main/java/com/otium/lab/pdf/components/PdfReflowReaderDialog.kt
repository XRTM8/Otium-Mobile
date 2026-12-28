package com.otium.lab.pdf.components

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatLineSpacing
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.otium.lab.R
import com.otium.lab.pdf.model.PageColorMode
import com.otium.lab.pdf.text.PdfColumnLayoutAnalyzer
import com.otium.lab.pdf.text.PdfTextExtractor

/**
 * Continuous multi-page Reflow Reader Mode for comfortable e-book style reading.
 */
@Composable
fun PdfReflowReaderDialog(
    uri: Uri,
    currentPage: Int,
    pageCount: Int,
    pageColorMode: PageColorMode,
    textExtractor: PdfTextExtractor,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val safeTotal = pageCount.coerceAtLeast(1)
    val initialIdx = (currentPage - 1).coerceIn(0, safeTotal - 1)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIdx)
    var fontSizeSp by remember { mutableIntStateOf(18) }
    var lineHeightMultiplier by remember { mutableFloatStateOf(1.65f) }

    val visiblePage by remember {
        derivedStateOf { (listState.firstVisibleItemIndex + 1).coerceIn(1, safeTotal) }
    }

    val bgColor = pageColorMode.cardBg
    val fgColor = pageColorMode.textColor

    Dialog(
        onDismissRequest = {
            onSelectPage(visiblePage - 1)
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = bgColor
        ) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().displayCutoutPadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = {
                        onSelectPage(visiblePage - 1)
                        onDismiss()
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close), tint = fgColor)
                    }
                    Text(
                        text = stringResource(R.string.page_of_total, visiblePage, safeTotal),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = fgColor
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            lineHeightMultiplier = when {
                                lineHeightMultiplier < 1.55f -> 1.65f
                                lineHeightMultiplier < 1.80f -> 1.90f
                                else -> 1.45f
                            }
                        }) {
                            Icon(Icons.Rounded.FormatLineSpacing, contentDescription = stringResource(R.string.reflow_line_spacing), tint = fgColor)
                        }
                        IconButton(
                            onClick = { fontSizeSp = (fontSizeSp - 2).coerceAtLeast(13) },
                            enabled = fontSizeSp > 13
                        ) {
                            Icon(
                                Icons.Rounded.TextDecrease,
                                contentDescription = stringResource(R.string.reflow_text_smaller),
                                tint = if (fontSizeSp > 13) fgColor else fgColor.copy(alpha = 0.3f)
                            )
                        }
                        IconButton(
                            onClick = { fontSizeSp = (fontSizeSp + 2).coerceAtMost(30) },
                            enabled = fontSizeSp < 30
                        ) {
                            Icon(
                                Icons.Rounded.TextIncrease,
                                contentDescription = stringResource(R.string.reflow_text_larger),
                                tint = if (fontSizeSp < 30) fgColor else fgColor.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
                HorizontalDivider(color = fgColor.copy(alpha = 0.12f))

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().widthIn(max = 720.dp).align(Alignment.CenterHorizontally),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(safeTotal, key = { it }) { pageIdx ->
                        var paragraphs by remember(uri, pageIdx) { mutableStateOf<List<String>?>(null) }

                        LaunchedEffect(uri, pageIdx) {
                            if (paragraphs == null) {
                                val spans = textExtractor.extractPageSpans(uri, pageIdx)
                                val hasArabic = spans.any { s -> s.text.any { it in '\u0600'..'\u06FF' } }
                                val built = if (spans.isNotEmpty()) {
                                    PdfColumnLayoutAnalyzer.buildReflowParagraphs(spans, isRtlDocument = hasArabic)
                                } else {
                                    val raw = textExtractor.extractPageText(uri, pageIdx)
                                    raw.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }
                                }
                                paragraphs = built
                            }
                        }

                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = stringResource(R.string.page_label, pageIdx + 1),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            val loaded = paragraphs
                            when {
                                loaded == null -> {
                                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    }
                                }
                                loaded.isEmpty() -> {
                                    Text(
                                        text = stringResource(R.string.scanned_pdf_no_text),
                                        color = fgColor.copy(alpha = 0.55f),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                else -> {
                                    loaded.forEach { para ->
                                        Text(
                                            text = para,
                                            color = fgColor,
                                            fontSize = fontSizeSp.sp,
                                            lineHeight = (fontSizeSp * lineHeightMultiplier).sp,
                                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Content)
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = fgColor.copy(alpha = 0.1f))
                        }
                    }
                }
            }
        }
    }
}

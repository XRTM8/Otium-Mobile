package com.otium.lab.pdf.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.pdf.NativePdfRenderer
import com.otium.lab.pdf.model.PdfOutlineItem
import com.otium.shared.theme.OtiumMotion
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfBottomScrubber(
    visible: Boolean,
    currentPage: Int,
    pageCount: Int,
    sliderValue: Float,
    isDraggingSlider: Boolean,
    barBg: Color,
    textColor: Color,
    outline: List<PdfOutlineItem> = emptyList(),
    renderer: NativePdfRenderer? = null,
    isSelectionModeActive: Boolean = false,
    onToggleSelectionMode: () -> Unit = {},
    onSliderValueChange: (Float) -> Unit,
    onSliderValueChangeFinished: () -> Unit,
    onOpenJumpDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val lastTickPage = remember { mutableIntStateOf(currentPage) }
    val highlightBg by animateColorAsState(
        targetValue = if (isSelectionModeActive) MaterialTheme.colorScheme.primary else textColor.copy(alpha = 0.08f),
        animationSpec = tween(160),
        label = "scrubber_highlight_bg"
    )
    val highlightTint by animateColorAsState(
        targetValue = if (isSelectionModeActive) MaterialTheme.colorScheme.onPrimary else textColor,
        animationSpec = tween(160),
        label = "scrubber_highlight_tint"
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(OtiumMotion.chromeTween()) + slideInVertically(OtiumMotion.chromeTween()) { it / 3 },
        exit = fadeOut(OtiumMotion.chromeTween()) + slideOutVertically(OtiumMotion.chromeTween()) { it / 3 },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(visible = isDraggingSlider && pageCount > 1, enter = fadeIn(tween(100)), exit = fadeOut(tween(100)), modifier = Modifier.padding(bottom = 8.dp)) {
                val activePage = sliderValue.toInt().coerceIn(1, pageCount)
                var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(activePage, renderer) {
                    if (renderer != null) {
                        delay(55)
                        previewBitmap = runCatching { renderer.renderThumbnail(activePage - 1, targetWidth = 140) }.getOrNull()
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)),
                    shadowElevation = 8.dp
                ) {
                    val percent = ((activePage.toFloat() / pageCount.toFloat()) * 100).toInt().coerceIn(0, 100)
                    val activeChapter = outline.lastOrNull { it.pageIndex <= activePage - 1 }?.title
                    Column(
                        modifier = Modifier.widthIn(max = 220.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val bmp = previewBitmap
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .height(88.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.22f))
                                .border(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (bmp != null && !bmp.isRecycled) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = stringResource(R.string.page_label, activePage),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.page_percent_chapter, activePage, pageCount, percent),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (!activeChapter.isNullOrBlank()) {
                            Text(
                                text = activeChapter,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = barBg.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, textColor.copy(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(20.dp))
            ) {
                Row(modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = textColor.copy(alpha = 0.08f),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = pageCount > 1, onClick = onOpenJumpDialog)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            val displayNum = if (isDraggingSlider) sliderValue.toInt() else currentPage
                            AnimatedContent(
                                targetState = displayNum,
                                transitionSpec = { fadeIn(tween(OtiumMotion.COUNTER_DURATION_MS)) togetherWith fadeOut(tween(OtiumMotion.COUNTER_DURATION_MS)) },
                                label = "scrubber_page_num"
                            ) { num ->
                                Text(text = "\u200E$num / $pageCount\u200E", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = textColor)
                            }
                            if (pageCount > 1) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.Rounded.UnfoldMore, contentDescription = stringResource(R.string.quick_jump), tint = textColor.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    if (pageCount > 1) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Slider(
                            value = sliderValue,
                            onValueChange = { next ->
                                val nextInt = next.toInt().coerceIn(1, pageCount)
                                if (nextInt != lastTickPage.intValue) {
                                    lastTickPage.intValue = nextInt
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSliderValueChange(next)
                            },
                            onValueChangeFinished = onSliderValueChangeFinished,
                            valueRange = 1f..pageCount.toFloat().coerceAtLeast(1f),
                            steps = 0,
                            interactionSource = interactionSource,
                            thumb = { Box(modifier = Modifier.size(16.dp).shadow(2.dp, CircleShape).background(MaterialTheme.colorScheme.primary, CircleShape)) },
                            track = { sliderState ->
                                val fraction = ((sliderState.value - sliderState.valueRange.start) / (sliderState.valueRange.endInclusive - sliderState.valueRange.start).coerceAtLeast(1f)).coerceIn(0f, 1f)
                                Box(modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(textColor.copy(alpha = 0.18f))) {
                                    Box(modifier = Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.primary))
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleSelectionMode()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = highlightBg,
                        border = if (isSelectionModeActive) BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)) else null,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Highlight,
                                contentDescription = stringResource(if (isSelectionModeActive) R.string.highlight_disable else R.string.highlight_enable),
                                tint = highlightTint,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

package com.otium.lab.pdf.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.pdf.model.HighlightStyle
import com.otium.lab.pdf.model.PdfHighlight

val HighlightPalette = listOf(
    0xFFFACC15L, // Golden Yellow
    0xFF22C55EL, // Emerald Green
    0xFF38BDF8L, // Sky Blue
    0xFFF43F5EL, // Coral Rose
    0xFFA855F7L, // Royal Violet
    0xFF881337L  // Regal Burgundy
)

@Composable
fun PdfSelectionActionBar(
    visible: Boolean,
    selectedText: String,
    selectedHighlight: PdfHighlight?,
    activeStyle: HighlightStyle = HighlightStyle.HIGHLIGHT,
    onCycleStyle: () -> Unit = {},
    onCopy: () -> Unit,
    onShareText: () -> Unit,
    onHighlight: (Long) -> Unit,
    onOpenNoteDialog: () -> Unit,
    onDeleteHighlight: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val highlightLabel = stringResource(R.string.highlight_action)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)) + slideInVertically(tween(180)) { it / 2 },
        exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { it / 2 },
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .shadow(12.dp, RoundedCornerShape(22.dp)),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val activeColor = selectedHighlight?.colorArgb ?: HighlightPalette.first()
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onHighlight(activeColor)
                    },
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(Icons.Rounded.Highlight, contentDescription = highlightLabel, tint = Color(activeColor), modifier = Modifier.size(19.dp))
                }

                val shownStyle = selectedHighlight?.style ?: activeStyle
                val styleIcon = when (shownStyle) {
                    HighlightStyle.HIGHLIGHT -> Icons.Rounded.FormatColorFill
                    HighlightStyle.UNDERLINE -> Icons.Rounded.FormatUnderlined
                    HighlightStyle.STRIKETHROUGH -> Icons.Rounded.FormatStrikethrough
                }
                val styleActiveBg = if (shownStyle != HighlightStyle.HIGHLIGHT) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                } else Color.Transparent
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCycleStyle()
                    },
                    modifier = Modifier.size(38.dp).clip(CircleShape).background(styleActiveBg)
                ) {
                    Icon(styleIcon, contentDescription = shownStyle.name, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                }

                Spacer(modifier = Modifier.width(2.dp))
                HighlightPalette.forEachIndexed { idx, colorArgb ->
                    val isCurrent = if (selectedHighlight != null) selectedHighlight.colorArgb == colorArgb else idx == 0
                    val scale by animateFloatAsState(if (isCurrent) 1.15f else 1f, tween(140), label = "swatchScale")
                    val swatchColor = Color(colorArgb)
                    val checkTint = if (swatchColor.luminance() > 0.5f) Color(0xFF0F172A) else Color.White
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.RadioButton) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onHighlight(colorArgb)
                            }
                            .semantics {
                                selected = isCurrent
                                contentDescription = "$highlightLabel ${idx + 1}"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .scale(scale)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .then(
                                    if (isCurrent) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isCurrent && selectedHighlight != null) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = checkTint, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))
                Box(modifier = Modifier.height(22.dp).width(1.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)))
                Spacer(modifier = Modifier.width(2.dp))

                IconButton(onClick = onOpenNoteDialog, modifier = Modifier.size(38.dp)) {
                    val hasNote = !selectedHighlight?.note.isNullOrBlank()
                    Icon(
                        Icons.Rounded.EditNote,
                        contentDescription = stringResource(if (hasNote) R.string.edit_note else R.string.add_note),
                        tint = if (hasNote) Color(0xFFFACC15) else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCopy()
                    },
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.copy), tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(17.dp))
                }
                if (selectedText.isNotBlank()) {
                    IconButton(onClick = onShareText, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.share_document), tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(17.dp))
                    }
                }
                if (selectedHighlight != null) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDeleteHighlight()
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.delete_highlight), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
                    }
                }
                IconButton(onClick = onClear, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cancel), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f), modifier = Modifier.size(17.dp))
                }
            }
        }
    }
}

package com.otium.desktop.reader.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.shared.core.OtiumHighlightColor
import com.otium.shared.core.SharedHighlightGeometry

internal fun highlightColorLabel(color: OtiumHighlightColor, isArabic: Boolean): String = when (color) {
    OtiumHighlightColor.YELLOW -> if (isArabic) "أصفر" else "Yellow"
    OtiumHighlightColor.GREEN -> if (isArabic) "أخضر" else "Green"
    OtiumHighlightColor.PINK -> if (isArabic) "وردي" else "Pink"
    OtiumHighlightColor.BLUE -> if (isArabic) "أزرق" else "Blue"
    OtiumHighlightColor.VIOLET -> if (isArabic) "بنفسجي" else "Violet"
    OtiumHighlightColor.BURGUNDY -> if (isArabic) "عنابي" else "Burgundy"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HighlightColorSwatches(
    activeColor: OtiumHighlightColor?,
    isArabic: Boolean,
    swatchSizeDp: Int = 22,
    spacingDp: Int = 5,
    onSelectColor: (OtiumHighlightColor) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacingDp.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OtiumHighlightColor.entries.forEach { hlColor ->
            val isSelected = hlColor == activeColor
            val interactionSource = remember { MutableInteractionSource() }
            val isHovered by interactionSource.collectIsHoveredAsState()
            val scale by animateFloatAsState(
                targetValue = when {
                    isHovered -> 1.18f
                    isSelected -> 1.08f
                    else -> 1f
                },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
            )
            val label = highlightColorLabel(hlColor, isArabic)
            val swatchColor = Color(hlColor.badgeArgb)

            TooltipBox(
                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                tooltip = { PlainTooltip { Text(label) } },
                state = rememberTooltipState()
            ) {
                Box(
                    modifier = Modifier
                        .size(swatchSizeDp.dp)
                        .scale(scale)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(
                            width = if (isSelected || isHovered) 2.dp else 1.2.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            shape = CircleShape
                        )
                        .hoverable(interactionSource)
                        .clickable { onSelectColor(hlColor) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        val checkTint = if (SharedHighlightGeometry.contrastCheckTintIsDark(hlColor.hex)) {
                            Color(0xFF1F1F1F)
                        } else {
                            Color.White
                        }
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = label,
                            tint = checkTint,
                            modifier = Modifier.size((swatchSizeDp * 0.54f).dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SelectionActionBar(
    activeColor: OtiumHighlightColor,
    strings: DesktopStrings,
    onCopy: () -> Unit,
    onSelectColor: (OtiumHighlightColor) -> Unit,
    onAddNote: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
        shadowElevation = 10.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
                Icon(
                    Icons.Rounded.ContentCopy,
                    contentDescription = strings.copyAllText,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            VerticalPillDivider()

            Box(modifier = Modifier.padding(horizontal = 4.dp)) {
                HighlightColorSwatches(
                    activeColor = activeColor,
                    isArabic = strings.isArabic,
                    onSelectColor = onSelectColor
                )
            }

            VerticalPillDivider()

            IconButton(onClick = onAddNote, modifier = Modifier.size(30.dp)) {
                Icon(
                    Icons.AutoMirrored.Rounded.NoteAdd,
                    contentDescription = strings.addNote,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(onClick = onCancel, modifier = Modifier.size(26.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = strings.cancel,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun VerticalPillDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(18.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

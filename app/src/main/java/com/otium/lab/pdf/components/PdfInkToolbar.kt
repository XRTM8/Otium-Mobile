package com.otium.lab.pdf.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.LineWeight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.otium.lab.R

val InkPalette = listOf(
    0xFFEF4444L, // Crimson Red
    0xFF111827L, // Deep Charcoal
    0xFF2563EBL, // Royal Blue
    0xFF16A34AL, // Emerald Green
    0xFFFACC15L  // Gold
)

@Composable
fun PdfInkToolbar(
    visible: Boolean,
    activeColorArgb: Long,
    activeWidthNorm: Float = 0.003f,
    isEraserActive: Boolean = false,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onSelectColor: (Long) -> Unit,
    onToggleStrokeWidth: () -> Unit = {},
    onToggleEraser: () -> Unit = {},
    onUndo: () -> Unit,
    onRedo: () -> Unit = {},
    onClearPage: () -> Unit = {},
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .shadow(10.dp, RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.inverseSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                InkPalette.forEach { colorArgb ->
                    val isSelected = !isEraserActive && activeColorArgb == colorArgb
                    val dotScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.2f else 1f,
                        label = "ink_color_scale"
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectColor(colorArgb)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer(scaleX = dotScale, scaleY = dotScale)
                                .clip(CircleShape)
                                .background(Color(colorArgb))
                                .then(
                                    if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.inverseOnSurface, CircleShape)
                                    else Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CircleShape)
                                )
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .height(22.dp)
                        .width(1.dp)
                        .background(MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.2f))
                )
                IconButton(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleStrokeWidth()
                }, modifier = Modifier.size(36.dp)) {
                    val isThick = activeWidthNorm >= 0.006f
                    Icon(
                        imageVector = Icons.Rounded.LineWeight,
                        contentDescription = stringResource(R.string.ink_width_toggle),
                        tint = if (isThick) MaterialTheme.colorScheme.inversePrimary else MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.size(if (isThick) 20.dp else 16.dp)
                    )
                }
                IconButton(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleEraser()
                }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixNormal,
                        contentDescription = stringResource(R.string.ink_eraser_toggle),
                        tint = if (isEraserActive) MaterialTheme.colorScheme.inversePrimary else MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onUndo()
                }, enabled = canUndo, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = stringResource(R.string.ink_undo),
                        tint = if (canUndo) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.3f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRedo()
                }, enabled = canRedo, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = stringResource(R.string.ink_redo),
                        tint = if (canRedo) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.3f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onClearPage, enabled = canUndo, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.clear_page_ink),
                        tint = if (canUndo) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.3f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(2.dp))
                FilledTonalButton(
                    onClick = onDone,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(text = stringResource(R.string.done), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

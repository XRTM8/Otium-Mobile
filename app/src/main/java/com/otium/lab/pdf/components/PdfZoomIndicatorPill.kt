package com.otium.lab.pdf.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
internal fun PdfZoomIndicatorPill(
    visible: Boolean,
    scale: Float,
    showControls: Boolean,
    barBg: Color,
    textColor: Color,
    onResetZoom: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(150)),
        modifier = modifier
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(top = if (showControls) 72.dp else 12.dp, end = 14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = barBg.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, textColor.copy(alpha = 0.16f)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onResetZoom)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.ZoomOutMap, contentDescription = null, tint = textColor, modifier = Modifier.size(14.dp))
                Text(
                    text = "\u200E${String.format(Locale.US, "%.1fx", scale)}\u200E",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
            }
        }
    }
}

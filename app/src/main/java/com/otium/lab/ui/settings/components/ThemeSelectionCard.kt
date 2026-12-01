package com.otium.lab.ui.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.otium.lab.ui.theme.AppThemeMode
import com.otium.lab.ui.theme.ThemePreferences

private data class ThemePreviewSpec(
    val mode: AppThemeMode,
    val bg: Color,
    val cardBg: Color,
    val border: Color,
    val textLine: Color,
    val accent: Color
)

private val themePreviewSpecs = listOf(
    ThemePreviewSpec(AppThemeMode.LIGHT, Color(0xFFFFFFFF), Color(0xFFF6F7F9), Color(0x1F000000), Color(0xFF0F1014), Color(0xFF72142B)),
    ThemePreviewSpec(AppThemeMode.CREAM, Color(0xFFFBF7EE), Color(0xFFF4ECE0), Color(0x1F000000), Color(0xFF231815), Color(0xFF72142B)),
    ThemePreviewSpec(AppThemeMode.AMOLED, Color(0xFF000000), Color(0xFF14151B), Color(0x24FFFFFF), Color(0xFFF5F6F8), Color(0xFF9E1B42))
)

@Composable
fun ThemeSelectionCard(themePreferences: ThemePreferences, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val currentTheme = themePreferences.currentTheme.value

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            themePreviewSpecs.forEach { spec ->
                ThemeOptionItem(
                    spec = spec,
                    isSelected = currentTheme == spec.mode,
                    onSelect = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        themePreferences.setTheme(spec.mode)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ThemeOptionItem(spec: ThemePreviewSpec, isSelected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onSelect).padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = spec.bg,
            border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) MaterialTheme.colorScheme.primary else spec.border),
            modifier = Modifier.fillMaxWidth().height(72.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.width(28.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(spec.textLine.copy(alpha = 0.75f)))
                    if (isSelected) {
                        Box(modifier = Modifier.size(18.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(11.dp))
                        }
                    }
                }
                Surface(shape = RoundedCornerShape(7.dp), color = spec.cardBg, border = BorderStroke(0.5.dp, spec.border), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(modifier = Modifier.fillMaxWidth(0.75f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(spec.textLine.copy(alpha = 0.65f)))
                        Box(modifier = Modifier.fillMaxWidth(0.45f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(spec.textLine.copy(alpha = 0.3f)))
                        Box(modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(spec.accent))
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(spec.mode.labelResId),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

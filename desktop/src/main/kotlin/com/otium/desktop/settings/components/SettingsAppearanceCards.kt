package com.otium.desktop.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.shared.theme.OtiumLanguageMode
import com.otium.shared.theme.OtiumThemeMode

@Composable
internal fun ThemeSelectionCard(
    themeMode: OtiumThemeMode,
    strings: DesktopStrings,
    onThemeSelected: (OtiumThemeMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(strings.themeSection, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                ThemeOptionCard(
                    label = strings.themeLight,
                    bgPreview = Color(0xFFFFFFFF),
                    surfacePreview = Color(0xFFF6F7F9),
                    accentPreview = Color(0xFF0A0A0A),
                    selected = themeMode == OtiumThemeMode.LIGHT,
                    onClick = { onThemeSelected(OtiumThemeMode.LIGHT) },
                    modifier = Modifier.weight(1f)
                )
                ThemeOptionCard(
                    label = strings.themeCream,
                    bgPreview = Color(0xFFFBF7EE),
                    surfacePreview = Color(0xFFF4ECE0),
                    accentPreview = Color(0xFF0A0A0A),
                    selected = themeMode == OtiumThemeMode.CREAM,
                    onClick = { onThemeSelected(OtiumThemeMode.CREAM) },
                    modifier = Modifier.weight(1f)
                )
                ThemeOptionCard(
                    label = strings.themeAmoled,
                    bgPreview = Color(0xFF000000),
                    surfacePreview = Color(0xFF0E0F14),
                    accentPreview = Color(0xFFFFFFFF),
                    selected = themeMode == OtiumThemeMode.AMOLED,
                    onClick = { onThemeSelected(OtiumThemeMode.AMOLED) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
internal fun LanguageSelectionCard(
    languageMode: OtiumLanguageMode,
    strings: DesktopStrings,
    onLanguageSelected: (OtiumLanguageMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(strings.languageSection, style = MaterialTheme.typography.titleMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = languageMode == OtiumLanguageMode.ARABIC,
                    onClick = { onLanguageSelected(OtiumLanguageMode.ARABIC) },
                    label = { Text(strings.langArabic) }
                )
                FilterChip(
                    selected = languageMode == OtiumLanguageMode.ENGLISH,
                    onClick = { onLanguageSelected(OtiumLanguageMode.ENGLISH) },
                    label = { Text(strings.langEnglish) }
                )
            }
        }
    }
}

@Composable
private fun ThemeOptionCard(
    label: String,
    bgPreview: Color,
    surfacePreview: Color,
    accentPreview: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (hovered && !selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = when {
                selected -> MaterialTheme.colorScheme.primary
                hovered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier.clip(RoundedCornerShape(16.dp)).hoverable(hoverSource).clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgPreview)
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(6.dp))
                            .background(surfacePreview)
                    )
                    Box(modifier = Modifier.size(16.dp).clip(CircleShape).background(accentPreview))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge)
                if (selected) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

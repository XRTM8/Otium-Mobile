package com.otium.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.ArabicStrings
import com.otium.desktop.i18n.EnglishStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.DesktopPageNote
import com.otium.desktop.reader.components.HighlightActionPopover
import com.otium.desktop.reader.components.InspectorAnnotationsTab
import com.otium.desktop.reader.components.SelectionActionBar
import com.otium.shared.core.OtiumHighlightColor
import com.otium.shared.theme.OtiumAmoledPalette
import com.otium.shared.theme.OtiumCreamPalette
import com.otium.shared.theme.OtiumLightPalette
import org.jetbrains.skia.Image
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Headless Compose Desktop UI smoke tests using [ImageComposeScene] (zero extra dependencies).
 * Verifies real Skia rendering, non-uniform pixel output, and zero runtime exceptions across
 * LIGHT / CREAM / AMOLED themes and Arabic RTL / English LTR layouts.
 */
class DesktopComposeUiSmokeTest {

    private fun renderAndAssertNonEmpty(
        label: String,
        width: Int = 520,
        height: Int = 180,
        palette: ColorScheme,
        layoutDirection: LayoutDirection,
        content: @Composable () -> Unit
    ) {
        val scene = ImageComposeScene(
            width = width,
            height = height,
            density = Density(1f)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                MaterialTheme(colorScheme = palette) {
                    Surface(color = palette.background, modifier = Modifier.fillMaxSize()) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            content()
                        }
                    }
                }
            }
        }
        try {
            val image: Image = scene.render(nanoTime = 0L)
            assertTrue("$label width must be > 0", image.width == width)
            assertTrue("$label height must be > 0", image.height == height)
            val data = image.encodeToData()
            assertTrue("$label encoded PNG data must be non-empty", data != null && data.size > 0)
            val bitmap = org.jetbrains.skia.Bitmap.makeFromImage(image)
            val firstPixel = bitmap.getColor(0, 0)
            var foundDifferent = false
            outer@ for (y in 0 until height step 4) {
                for (x in 0 until width step 4) {
                    if (bitmap.getColor(x, y) != firstPixel) {
                        foundDifferent = true
                        break@outer
                    }
                }
            }
            assertTrue("$label must render non-uniform pixels (real UI drawn)", foundDifferent)
        } finally {
            scene.close()
        }
    }

    @Test
    fun selectionActionBarRendersInLightAndAmoledArabicRtl() {
        for ((name, palette) in listOf("LIGHT" to OtiumLightPalette, "AMOLED" to OtiumAmoledPalette)) {
            renderAndAssertNonEmpty(
                label = "SelectionActionBar[$name,RTL]",
                width = 480,
                height = 120,
                palette = palette,
                layoutDirection = LayoutDirection.Rtl
            ) {
                SelectionActionBar(
                    activeColor = OtiumHighlightColor.YELLOW,
                    strings = ArabicStrings,
                    onCopy = {},
                    onSelectColor = {},
                    onAddNote = {},
                    onCancel = {}
                )
            }
        }
    }

    @Test
    fun highlightActionPopoverRendersInCreamAndAmoledArabicRtl() {
        val sampleHighlight = DesktopHighlight(
            id = "hl-1",
            page = 12,
            xFraction = 0.1f,
            yFraction = 0.2f,
            wFraction = 0.4f,
            hFraction = 0.03f,
            colorHex = OtiumHighlightColor.BLUE.hex,
            textSnippet = "هذا اقتباس عربي تجريبي مع Otium"
        )
        for ((name, palette) in listOf("CREAM" to OtiumCreamPalette, "AMOLED" to OtiumAmoledPalette)) {
            renderAndAssertNonEmpty(
                label = "HighlightActionPopover[$name,RTL]",
                width = 540,
                height = 120,
                palette = palette,
                layoutDirection = LayoutDirection.Rtl
            ) {
                HighlightActionPopover(
                    highlight = sampleHighlight,
                    strings = ArabicStrings,
                    onCopy = {},
                    onUpdateColor = {},
                    onEditNote = {},
                    onDelete = {},
                    onDismiss = {}
                )
            }
        }
    }

    @Test
    fun inspectorAnnotationsTabRendersMixedArabicAndEnglishContent() {
        val sampleNotes = listOf(
            DesktopPageNote("n1", 3, "ملاحظة عربية مهمة عن الفصل الأول"),
            DesktopPageNote("n2", 7, "English summary note for chapter 2")
        )
        val sampleHighlights = listOf(
            DesktopHighlight("h1", 3, 0.1f, 0.2f, 0.6f, 0.03f, OtiumHighlightColor.YELLOW.hex, "نص عربي مظلل للاختبار"),
            DesktopHighlight("h2", 5, 0.1f, 0.4f, 0.5f, 0.03f, OtiumHighlightColor.GREEN.hex, "Highlighted English quote"),
            DesktopHighlight("h3", 9, 0.1f, 0.6f, 0.4f, 0.03f, OtiumHighlightColor.PINK.hex, "تظليل ثالث لاختبار شريط التصفية")
        )
        renderAndAssertNonEmpty(
            label = "InspectorAnnotationsTab[AMOLED,RTL]",
            width = 320,
            height = 600,
            palette = OtiumAmoledPalette,
            layoutDirection = LayoutDirection.Rtl
        ) {
            Box(modifier = Modifier.width(300.dp).height(580.dp)) {
                InspectorAnnotationsTab(
                    filePath = "sample.pdf",
                    totalPages = 24,
                    notes = sampleNotes,
                    highlights = sampleHighlights,
                    strings = ArabicStrings,
                    onSelectPage = {},
                    onDeleteNote = {},
                    onDeleteHighlight = {},
                    onExportMarkdown = {}
                )
            }
        }
        renderAndAssertNonEmpty(
            label = "InspectorAnnotationsTab[LIGHT,LTR]",
            width = 320,
            height = 600,
            palette = OtiumLightPalette,
            layoutDirection = LayoutDirection.Ltr
        ) {
            Box(modifier = Modifier.width(300.dp).height(580.dp)) {
                InspectorAnnotationsTab(
                    filePath = "sample.pdf",
                    totalPages = 24,
                    notes = sampleNotes,
                    highlights = sampleHighlights,
                    strings = EnglishStrings,
                    onSelectPage = {},
                    onDeleteNote = {},
                    onDeleteHighlight = {},
                    onExportMarkdown = {}
                )
            }
        }
    }
}

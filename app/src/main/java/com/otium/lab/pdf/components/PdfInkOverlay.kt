package com.otium.lab.pdf.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.otium.lab.pdf.model.NormalizedPoint
import com.otium.lab.pdf.model.PdfInkStroke
import com.otium.lab.pdf.util.PdfInkEraserMath

/**
 * Independent freehand ink / signature overlay for a single PDF page.
 */
@Composable
fun PdfInkOverlay(
    pageIndex: Int,
    strokes: List<PdfInkStroke>,
    isInkModeActive: Boolean,
    activeColorArgb: Long,
    activeWidthNorm: Float = 0.004f,
    isEraserActive: Boolean = false,
    onStrokeCompleted: (PdfInkStroke) -> Unit,
    onReplaceErasedStroke: (String, List<PdfInkStroke>) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var activePoints by remember(pageIndex) { mutableStateOf<List<NormalizedPoint>>(emptyList()) }

    fun eraseNear(normX: Float, normY: Float) {
        for (stroke in strokes) {
            val replacement = PdfInkEraserMath.eraseFromStroke(stroke, normX, normY)
            if (replacement != null) {
                onReplaceErasedStroke(stroke.id, replacement)
                break
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (isInkModeActive) {
                    Modifier.pointerInput(pageIndex, activeColorArgb, activeWidthNorm, isEraserActive, strokes) {
                        detectDragGestures(
                            onDragStart = { start ->
                                if (size.width <= 0 || size.height <= 0) return@detectDragGestures
                                val nx = (start.x / size.width).coerceIn(0f, 1f)
                                val ny = (start.y / size.height).coerceIn(0f, 1f)
                                if (isEraserActive) {
                                    eraseNear(nx, ny)
                                } else {
                                    activePoints = listOf(NormalizedPoint(nx, ny))
                                }
                            },
                            onDrag = { change, _ ->
                                if (size.width <= 0 || size.height <= 0) return@detectDragGestures
                                change.consume()
                                val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                                val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                                if (isEraserActive) {
                                    eraseNear(nx, ny)
                                } else {
                                    activePoints = activePoints + NormalizedPoint(nx, ny)
                                }
                            },
                            onDragEnd = {
                                if (!isEraserActive && activePoints.size >= 2) {
                                    onStrokeCompleted(
                                        PdfInkStroke(
                                            pageIndex = pageIndex,
                                            colorArgb = activeColorArgb,
                                            strokeWidthNorm = activeWidthNorm,
                                            points = activePoints
                                        )
                                    )
                                }
                                activePoints = emptyList()
                            },
                            onDragCancel = { activePoints = emptyList() }
                        )
                    }
                } else Modifier
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            fun drawStroke(points: List<NormalizedPoint>, color: Color, widthNorm: Float) {
                if (points.size < 2) return
                val path = Path().apply {
                    moveTo(points[0].x * w, points[0].y * h)
                    for (i in 1 until points.size) {
                        lineTo(points[i].x * w, points[i].y * h)
                    }
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(
                        width = (widthNorm * w).coerceAtLeast(2.5f),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            strokes.forEach { stroke ->
                drawStroke(stroke.points, Color(stroke.colorArgb), stroke.strokeWidthNorm)
            }
            if (activePoints.size >= 2) {
                drawStroke(activePoints, Color(activeColorArgb), activeWidthNorm)
            }
        }
    }
}

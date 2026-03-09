package com.richaa2.aiobjectrecognition.presentation.components

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.richaa2.aiobjectrecognition.domain.model.DetectedObject
import kotlin.math.max

@Composable
fun ObjectOverlay(
    detectedObjects: List<DetectedObject>,
    modifier: Modifier = Modifier,
    sourceImageWidth: Int,
    sourceImageHeight: Int
) {
    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier = modifier.fillMaxSize()) {
        if (sourceImageWidth == 0 || sourceImageHeight == 0) return@Canvas

        val canvasWidth = size.width
        val canvasHeight = size.height

        val scaleX = canvasWidth / sourceImageWidth
        val scaleY = canvasHeight / sourceImageHeight
        val scale = max(scaleX, scaleY)

        val offsetX = (canvasWidth - sourceImageWidth * scale) / 2f
        val offsetY = (canvasHeight - sourceImageHeight * scale) / 2f

        detectedObjects.forEach { obj ->

            val transformedBox = transformBoundingBox(
                obj.boundingBox,
                scale,
                offsetX,
                offsetY
            )

            val (boxColor, strokeWidth) = getBoxColorAndStroke(obj.confidence)
            drawRect(
                color = boxColor,
                topLeft = Offset(transformedBox.left, transformedBox.top),
                size = Size(
                    transformedBox.width(),
                    transformedBox.height()
                ),
                style = Stroke(width = strokeWidth)
            )

            val labelText = "${obj.label} ${(obj.confidence * 100).toInt()}%"
            val textLayoutResult = textMeasurer.measure(
                text = labelText,
                style = TextStyle(fontSize = 14.sp)
            )

            val labelWidth = textLayoutResult.size.width + 16f
            val labelHeight = textLayoutResult.size.height + 8f

            val labelTop = if (transformedBox.top - labelHeight >= 0) {
                transformedBox.top - labelHeight
            } else {
                transformedBox.bottom
            }.coerceAtLeast(0f)

            val labelLeft =
                transformedBox.left.coerceAtLeast(0f).coerceAtMost(canvasWidth - labelWidth)
            if (labelLeft >= 0 && labelTop >= 0 &&
                labelLeft + labelWidth <= canvasWidth &&
                labelTop + labelHeight <= canvasHeight
            ) {
                drawRect(
                    color = boxColor.copy(alpha = 0.8f),
                    topLeft = Offset(labelLeft, labelTop),
                    size = Size(labelWidth, labelHeight)
                )

                drawText(
                    textMeasurer = textMeasurer,
                    text = labelText,
                    topLeft = Offset(
                        labelLeft + 8f,
                        labelTop  + 4f
                    ),
                    style = TextStyle(
                        color = if (obj.confidence >= 0.5f) Color.Black else Color.White,
                        fontSize = 14.sp
                    )
                )
            }
        }
    }
}

private fun transformBoundingBox(
    rect: RectF,
    scale: Float,
    offsetX: Float,
    offsetY: Float
): RectF {
    return RectF(
        rect.left * scale + offsetX,
        rect.top * scale + offsetY,
        rect.right * scale + offsetX,
        rect.bottom * scale + offsetY

    )
}

private fun getBoxColorAndStroke(confidence: Float): Pair<Color, Float> {
    return when {
        confidence >= 0.5f -> Color.White to 4f
        confidence >= 0.3f -> Color.Gray to 3f
        else -> Color.DarkGray.copy(alpha = 0.6f) to 2f
    }
}
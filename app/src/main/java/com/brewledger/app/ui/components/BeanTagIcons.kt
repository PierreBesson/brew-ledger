package com.brewledger.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Style 2 Duotone pastel-filled icons with crisp espresso ink outlines for
 * coffee process (Washed, Natural, Hybrid, Honey) and flavor profile (Floral, Fruity, Chocolate).
 */
@Composable
fun ProcessTagIcon(
    processCategory: String,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(modifier = modifier.size(size)) {
        val stroke = Stroke(width = this.size.minDimension * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (processCategory.lowercase()) {
            "washed" -> drawWashedIcon(ink, stroke)
            "natural" -> drawNaturalIcon(ink, stroke)
            "hybrid" -> drawHybridIcon(ink, stroke)
            "honey" -> drawHoneyIcon(ink, stroke)
        }
    }
}

@Composable
fun FlavorTagIcon(
    flavorProfile: String,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(modifier = modifier.size(size)) {
        val stroke = Stroke(width = this.size.minDimension * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (flavorProfile.lowercase()) {
            "floral" -> drawFloralIcon(ink, stroke)
            "fruity" -> drawFruityIcon(ink, stroke)
            "chocolate" -> drawChocolateIcon(ink, stroke)
        }
    }
}

private fun DrawScope.drawWashedIcon(ink: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val drop = Path().apply {
        moveTo(w * 0.50f, h * 0.10f)
        cubicTo(w * 0.78f, h * 0.44f, w * 0.84f, h * 0.62f, w * 0.80f, h * 0.74f)
        cubicTo(w * 0.74f, h * 0.89f, w * 0.62f, h * 0.92f, w * 0.50f, h * 0.92f)
        cubicTo(w * 0.38f, h * 0.92f, w * 0.26f, h * 0.89f, w * 0.20f, h * 0.74f)
        cubicTo(w * 0.16f, h * 0.62f, w * 0.22f, h * 0.44f, w * 0.50f, h * 0.10f)
        close()
    }
    drawPath(drop, color = Color(0xFFA8CBE0))
    drawPath(drop, color = ink, style = stroke)
}

private fun DrawScope.drawNaturalIcon(ink: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // Warm sun behind
    val sunCenter = Offset(w * 0.42f, h * 0.44f)
    val sunR = w * 0.22f
    drawCircle(color = Color(0xFFE6B64E), radius = sunR, center = sunCenter)
    drawCircle(color = ink, radius = sunR, center = sunCenter, style = stroke)
    // Short sun rays
    val rayAngles = listOf(-150.0, -110.0, -70.0, 170.0)
    rayAngles.forEach { deg ->
        val rad = deg * PI / 180.0
        val start = Offset(
            sunCenter.x + (sunR * 1.35f) * cos(rad).toFloat(),
            sunCenter.y + (sunR * 1.35f) * sin(rad).toFloat()
        )
        val end = Offset(
            sunCenter.x + (sunR * 1.85f) * cos(rad).toFloat(),
            sunCenter.y + (sunR * 1.85f) * sin(rad).toFloat()
        )
        drawLine(color = ink, start = start, end = end, strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
    // Two coffee cherries in front-right
    val c1 = Offset(w * 0.56f, h * 0.75f)
    val c2 = Offset(w * 0.78f, h * 0.75f)
    val cr = w * 0.14f
    drawLine(ink, Offset(w * 0.67f, h * 0.45f), Offset(c1.x, c1.y - cr), stroke.width, StrokeCap.Round)
    drawLine(ink, Offset(w * 0.67f, h * 0.45f), Offset(c2.x, c2.y - cr), stroke.width, StrokeCap.Round)
    drawCircle(Color(0xFFC04B3B), cr, c1)
    drawCircle(ink, cr, c1, style = stroke)
    drawCircle(Color(0xFFC04B3B), cr, c2)
    drawCircle(ink, cr, c2, style = stroke)
}

private fun DrawScope.drawHybridIcon(ink: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val center = Offset(w * 0.48f, h * 0.48f)
    val n1 = Offset(w * 0.22f, h * 0.24f)
    val n2 = Offset(w * 0.78f, h * 0.26f)
    val n3 = Offset(w * 0.24f, h * 0.76f)
    val n4 = Offset(w * 0.74f, h * 0.74f)

    listOf(n1, n2, n3, n4).forEach { node ->
        drawLine(ink, center, node, stroke.width, StrokeCap.Round)
    }
    drawCircle(Color(0xFF93AD92), w * 0.16f, center)
    drawCircle(ink, w * 0.16f, center, style = stroke)

    drawCircle(Color(0xFF93AD92), w * 0.10f, n1)
    drawCircle(ink, w * 0.10f, n1, style = stroke)
    drawCircle(Color(0xFFD6AC54), w * 0.10f, n2)
    drawCircle(ink, w * 0.10f, n2, style = stroke)
    drawCircle(Color(0xFFD6AC54), w * 0.10f, n3)
    drawCircle(ink, w * 0.10f, n3, style = stroke)
    drawCircle(Color(0xFFD6AC54), w * 0.13f, n4)
    drawCircle(ink, w * 0.13f, n4, style = stroke)
}

private fun DrawScope.drawHoneyIcon(ink: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    fun drawHex(cx: Float, cy: Float, r: Float) {
        val hex = Path().apply {
            for (i in 0..5) {
                val angle = (60.0 * i - 30.0) * PI / 180.0
                val x = cx + r * cos(angle).toFloat()
                val y = cy + r * sin(angle).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawPath(hex, Color(0xFFE5B54D))
        drawPath(hex, ink, style = stroke)
    }
    drawHex(w * 0.34f, h * 0.32f, w * 0.19f)
    drawHex(w * 0.34f, h * 0.66f, w * 0.19f)
    // Honey drop on right
    val drop = Path().apply {
        moveTo(w * 0.72f, h * 0.32f)
        cubicTo(w * 0.90f, h * 0.56f, w * 0.90f, h * 0.78f, w * 0.72f, h * 0.84f)
        cubicTo(w * 0.54f, h * 0.78f, w * 0.54f, h * 0.56f, w * 0.72f, h * 0.32f)
        close()
    }
    drawPath(drop, Color(0xFFDF9E38))
    drawPath(drop, ink, style = stroke)
}

private fun DrawScope.drawFloralIcon(ink: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.5f
    val petalDist = w * 0.25f
    val petalR = w * 0.18f
    for (i in 0 until 5) {
        val angle = (i * 72.0 - 90.0) * PI / 180.0
        val px = cx + petalDist * cos(angle).toFloat()
        val py = cy + petalDist * sin(angle).toFloat()
        drawCircle(Color(0xFFE7A9A9), petalR, Offset(px, py))
        drawCircle(ink, petalR, Offset(px, py), style = stroke)
    }
    drawCircle(Color(0xFFE8BE55), w * 0.13f, Offset(cx, cy))
    drawCircle(ink, w * 0.13f, Offset(cx, cy), style = stroke)
}

private fun DrawScope.drawFruityIcon(ink: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // Peach body
    val peachCenter = Offset(w * 0.44f, h * 0.58f)
    val peachR = w * 0.30f
    drawCircle(Color(0xFFEC8D6D), peachR, peachCenter)
    drawCircle(ink, peachR, peachCenter, style = stroke)
    // Leaf on top
    val leaf = Path().apply {
        moveTo(w * 0.44f, h * 0.28f)
        quadraticTo(w * 0.62f, h * 0.10f, w * 0.72f, h * 0.24f)
        quadraticTo(w * 0.58f, h * 0.34f, w * 0.44f, h * 0.28f)
        close()
    }
    drawPath(leaf, Color(0xFF79A874))
    drawPath(leaf, ink, style = stroke)
    // Small dark berry cluster bottom-right
    val berryR = w * 0.11f
    val b1 = Offset(w * 0.74f, h * 0.66f)
    val b2 = Offset(w * 0.68f, h * 0.78f)
    val b3 = Offset(w * 0.80f, h * 0.78f)
    listOf(b1, b2, b3).forEach { pos ->
        drawCircle(Color(0xFF7D486A), berryR, pos)
        drawCircle(ink, berryR, pos, style = stroke)
    }
}

private fun DrawScope.drawChocolateIcon(ink: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val left = w * 0.22f
    val top = h * 0.14f
    val barW = w * 0.56f
    val barH = h * 0.74f
    drawRoundRect(
        color = Color(0xFF6F4633),
        topLeft = Offset(left, top),
        size = Size(barW, barH),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
    )
    // Wrapper lower half
    drawRoundRect(
        color = Color(0xFFD2C7B8),
        topLeft = Offset(left, h * 0.52f),
        size = Size(barW, h * 0.36f),
        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
    )
    // Chocolate grid lines on top half
    drawLine(ink, Offset(w * 0.50f, top), Offset(w * 0.50f, h * 0.52f), stroke.width * 0.85f)
    drawLine(ink, Offset(left, h * 0.33f), Offset(left + barW, h * 0.33f), stroke.width * 0.85f)
    drawLine(ink, Offset(left, h * 0.52f), Offset(left + barW, h * 0.52f), stroke.width)
    drawRoundRect(
        color = ink,
        topLeft = Offset(left, top),
        size = Size(barW, barH),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
        style = stroke
    )
}

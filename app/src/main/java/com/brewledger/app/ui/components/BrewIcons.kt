package com.brewledger.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom 24dp Material-style espresso portafilter icon (basket + spout + handle).
 */
val PortafilterIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Portafilter",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Basket rim
        path(fill = SolidColor(Color.Black)) {
            moveTo(2.5f, 7f)
            horizontalLineTo(12.5f)
            arcTo(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = true, 13.5f, 8f)
            verticalLineTo(9.2f)
            horizontalLineTo(1.5f)
            verticalLineTo(8f)
            arcTo(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2.5f, 7f)
            close()
        }
        // Basket body
        path(fill = SolidColor(Color.Black)) {
            moveTo(2.6f, 10f)
            horizontalLineTo(12.4f)
            lineTo(11.6f, 14.2f)
            arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 9.25f, 16.2f)
            horizontalLineTo(5.75f)
            arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3.4f, 14.2f)
            close()
        }
        // Double spout
        path(fill = SolidColor(Color.Black)) {
            moveTo(6.6f, 16.4f)
            horizontalLineTo(8.4f)
            verticalLineTo(17.8f)
            lineTo(10.1f, 19.3f)
            arcTo(0.8f, 0.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 9.0f, 20.5f)
            lineTo(7.5f, 19.2f)
            lineTo(6.0f, 20.5f)
            arcTo(0.8f, 0.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 4.9f, 19.3f)
            lineTo(6.6f, 17.8f)
            close()
        }
        // Handle shaft + grip
        path(fill = SolidColor(Color.Black)) {
            moveTo(12.6f, 10.6f)
            lineTo(20.8f, 9.6f)
            arcTo(1.6f, 1.6f, 0f, isMoreThanHalf = false, isPositiveArc = true, 22.5f, 11.2f)
            verticalLineTo(11.8f)
            arcTo(1.6f, 1.6f, 0f, isMoreThanHalf = false, isPositiveArc = true, 20.8f, 13.4f)
            lineTo(12.3f, 12.7f)
            close()
        }
    }.build()
}

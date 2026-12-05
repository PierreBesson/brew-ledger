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

/**
 * Custom 24dp Material-style roasted coffee beans icon (two angled beans with center crease).
 */
val CoffeeBeansIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "CoffeeBeans",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Left bean (upper-left oval with S-crease carved via two halves)
        path(fill = SolidColor(Color.Black)) {
            moveTo(9.4f, 3.3f)
            curveTo(6.3f, 3.0f, 3.6f, 5.7f, 3.5f, 9.4f)
            curveTo(3.4f, 12.1f, 4.7f, 14.3f, 6.7f, 15.1f)
            curveTo(6.9f, 12.6f, 8.0f, 10.3f, 8.1f, 8.2f)
            curveTo(8.2f, 6.4f, 8.7f, 4.7f, 9.4f, 3.3f)
            close()
        }
        path(fill = SolidColor(Color.Black)) {
            moveTo(10.8f, 3.8f)
            curveTo(10.1f, 5.1f, 9.6f, 6.7f, 9.5f, 8.4f)
            curveTo(9.4f, 10.6f, 8.3f, 12.8f, 8.1f, 15.3f)
            curveTo(10.8f, 15.1f, 13.1f, 12.5f, 13.2f, 9.1f)
            curveTo(13.3f, 6.6f, 12.3f, 4.7f, 10.8f, 3.8f)
            close()
        }
        // Right bean (lower-right oval with S-crease carved via two halves)
        path(fill = SolidColor(Color.Black)) {
            moveTo(18.6f, 9.4f)
            curveTo(16.1f, 8.6f, 13.0f, 10.3f, 11.8f, 13.4f)
            curveTo(10.8f, 16.0f, 11.4f, 18.7f, 13.1f, 20.1f)
            curveTo(14.0f, 17.8f, 15.6f, 16.0f, 16.5f, 13.9f)
            curveTo(17.1f, 12.3f, 17.8f, 10.7f, 18.6f, 9.4f)
            close()
        }
        path(fill = SolidColor(Color.Black)) {
            moveTo(19.8f, 10.3f)
            curveTo(19.0f, 11.5f, 18.4f, 12.9f, 17.8f, 14.4f)
            curveTo(16.9f, 16.6f, 15.3f, 18.4f, 14.5f, 20.6f)
            curveTo(17.1f, 21.1f, 19.8f, 19.3f, 20.9f, 16.4f)
            curveTo(21.7f, 14.1f, 21.2f, 11.7f, 19.8f, 10.3f)
            close()
        }
    }.build()
}

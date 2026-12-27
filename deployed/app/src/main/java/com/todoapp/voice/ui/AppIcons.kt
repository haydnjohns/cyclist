package com.todoapp.voice.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight inline Material Rounded vector icons replacing the entire
 * material-icons-extended artifact (~44 MB uncompressed DEX savings).
 */
object AppIcons {
    val DeleteOutline: ImageVector by lazy {
        ImageVector.Builder(
            name = "DeleteOutline",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.Black)) {
            moveTo(6f, 19f)
            curveTo(6f, 20.1f, 6.9f, 21f, 8f, 21f)
            horizontalLineToRelative(8f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(9f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            horizontalLineTo(8f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(10f)
            close()
            moveTo(9f, 9f)
            horizontalLineToRelative(6f)
            curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
            verticalLineToRelative(8f)
            curveToRelative(0f, 0.55f, -0.45f, 1f, -1f, 1f)
            horizontalLineTo(9f)
            curveToRelative(-0.55f, 0f, -1f, -0.45f, -1f, -1f)
            verticalLineToRelative(-8f)
            curveToRelative(0f, -0.55f, 0.45f, -1f, 1f, -1f)
            close()
            moveTo(15.5f, 4f)
            lineToRelative(-0.71f, -0.71f)
            curveTo(14.61f, 3.11f, 14.35f, 3f, 14.09f, 3f)
            horizontalLineTo(9.91f)
            curveToRelative(-0.26f, 0f, -0.52f, 0.11f, -0.7f, 0.29f)
            lineTo(8.5f, 4f)
            horizontalLineTo(6f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            reflectiveCurveToRelative(0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(12f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            reflectiveCurveToRelative(-0.45f, -1f, -1f, -1f)
            horizontalLineToRelative(-2.5f)
            close()
        }.build()
    }

    val DragIndicator: ImageVector by lazy {
        ImageVector.Builder(
            name = "DragIndicator",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.Black)) {
            val cols = floatArrayOf(9f, 15f)
            val rows = floatArrayOf(6f, 12f, 18f)
            for (cx in cols) {
                for (cy in rows) {
                    moveTo(cx - 2f, cy)
                    curveTo(cx - 2f, cy - 1.1f, cx - 1.1f, cy - 2f, cx, cy - 2f)
                    reflectiveCurveTo(cx + 2f, cy - 1.1f, cx + 2f, cy)
                    reflectiveCurveTo(cx + 1.1f, cy + 2f, cx, cy + 2f)
                    reflectiveCurveTo(cx - 2f, cy + 1.1f, cx - 2f, cy)
                    close()
                }
            }
        }.build()
    }

    val HelpOutline: ImageVector by lazy {
        ImageVector.Builder(
            name = "HelpOutline",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f)
            close()
            moveTo(12f, 20f)
            curveToRelative(-4.41f, 0f, -8f, -3.59f, -8f, -8f)
            reflectiveCurveToRelative(3.59f, -8f, 8f, -8f)
            reflectiveCurveToRelative(8f, 3.59f, 8f, 8f)
            reflectiveCurveToRelative(-3.59f, 8f, -8f, 8f)
            close()
            moveTo(11f, 16f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-2f)
            close()
            moveTo(12.61f, 6.04f)
            curveToRelative(-2.06f, -0.3f, -3.88f, 0.97f, -4.43f, 2.79f)
            curveToRelative(-0.18f, 0.58f, 0.26f, 1.17f, 0.87f, 1.17f)
            horizontalLineToRelative(0.2f)
            curveToRelative(0.41f, 0f, 0.74f, -0.29f, 0.88f, -0.67f)
            curveToRelative(0.32f, -0.89f, 1.27f, -1.5f, 2.3f, -1.28f)
            curveToRelative(0.95f, 0.2f, 1.65f, 1.13f, 1.57f, 2.1f)
            curveToRelative(-0.1f, 1.34f, -1.62f, 1.63f, -2.45f, 2.88f)
            lineToRelative(-0.08f, 0.13f)
            curveToRelative(-0.27f, 0.41f, -0.45f, 0.87f, -0.46f, 1.36f)
            lineTo(11f, 15f)
            horizontalLineToRelative(2f)
            lineToRelative(0.01f, -0.35f)
            curveToRelative(0.02f, -0.63f, 0.36f, -1.16f, 0.89f, -1.54f)
            curveToRelative(1.03f, -0.74f, 2.09f, -1.53f, 2.1f, -3.11f)
            curveToRelative(0.01f, -2.01f, -1.49f, -3.69f, -3.39f, -3.96f)
            close()
        }.build()
    }

    val Mic: ImageVector by lazy {
        ImageVector.Builder(
            name = "Mic",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 14f)
            curveToRelative(1.66f, 0f, 3f, -1.34f, 3f, -3f)
            verticalLineTo(5f)
            curveToRelative(0f, -1.66f, -1.34f, -3f, -3f, -3f)
            reflectiveCurveTo(9f, 3.34f, 9f, 5f)
            verticalLineToRelative(6f)
            curveToRelative(0f, 1.66f, 1.34f, 3f, 3f, 3f)
            close()
            moveTo(17.91f, 11f)
            curveToRelative(-0.49f, 0f, -0.9f, 0.36f, -0.98f, 0.85f)
            curveTo(16.52f, 14.2f, 14.47f, 16f, 12f, 16f)
            reflectiveCurveToRelative(-4.52f, -1.8f, -4.93f, -4.15f)
            curveToRelative(-0.08f, -0.49f, -0.49f, -0.85f, -0.98f, -0.85f)
            curveToRelative(-0.61f, 0f, -1.09f, 0.54f, -1f, 1.14f)
            curveToRelative(0.49f, 3f, 2.89f, 5.35f, 5.91f, 5.78f)
            verticalLineTo(20f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            reflectiveCurveToRelative(1f, -0.45f, 1f, -1f)
            verticalLineToRelative(-2.08f)
            curveToRelative(3.02f, -0.43f, 5.42f, -2.78f, 5.91f, -5.78f)
            curveToRelative(0.1f, -0.6f, -0.39f, -1.14f, -1f, -1.14f)
            close()
        }.build()
    }

    val Tune: ImageVector by lazy {
        ImageVector.Builder(
            name = "Tune",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 17f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(6f)
            verticalLineToRelative(-2f)
            horizontalLineTo(3f)
            close()
            moveTo(3f, 5f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(10f)
            verticalLineTo(5f)
            horizontalLineTo(3f)
            close()
            moveTo(13f, 21f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-8f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(6f)
            horizontalLineToRelative(2f)
            close()
            moveTo(7f, 9f)
            verticalLineToRelative(2f)
            horizontalLineTo(3f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(2f)
            verticalLineTo(9f)
            horizontalLineTo(7f)
            close()
            moveTo(21f, 13f)
            verticalLineToRelative(-2f)
            horizontalLineTo(11f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(10f)
            close()
            moveTo(15f, 9f)
            horizontalLineToRelative(2f)
            verticalLineTo(7f)
            horizontalLineToRelative(4f)
            verticalLineTo(5f)
            horizontalLineToRelative(-4f)
            verticalLineTo(3f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(6f)
            close()
        }.build()
    }
}

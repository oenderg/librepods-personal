package me.kavishdevar.librepods.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * SF-Symbols-style AirPods component badge vectors ported directly from LibrePods
 * (LeftCircleFill, RightCircleFill, AirPodsPro3CaseFill).
 */
internal object LpDeviceIcons {
    val LeftCircleFill: ImageVector by lazy {
        ImageVector.Builder(
            name = "LpLeftCircleFill",
            defaultWidth = 63.938.dp,
            defaultHeight = 63.781.dp,
            viewportWidth = 63.938f,
            viewportHeight = 63.781f,
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(x = 63.75f, y = 31.88f)
                arcToRelative(a = 31.9f, b = 31.9f, theta = 0.0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -31.87f, dy1 = 31.87f)
                arcTo(horizontalEllipseRadius = 31.93f, verticalEllipseRadius = 31.93f, theta = 0.0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 0.0f, y1 = 31.88f)
                arcTo(horizontalEllipseRadius = 31.9f, verticalEllipseRadius = 31.9f, theta = 0.0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 31.88f, y1 = 0.0f)
                arcToRelative(a = 31.9f, b = 31.9f, theta = 0.0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 31.87f, dy1 = 31.88f)
                moveTo(x = 23.31f, y = 19.4f)
                verticalLineToRelative(dy = 23.93f)
                curveToRelative(dx1 = 0.0f, dy1 = 1.72f, dx2 = 0.9f, dy2 = 2.91f, dx3 = 2.57f, dy3 = 2.91f)
                horizontalLineToRelative(dx = 14.84f)
                curveToRelative(dx1 = 1.25f, dy1 = 0.0f, dx2 = 2.16f, dy2 = -0.81f, dx3 = 2.16f, dy3 = -2.12f)
                curveToRelative(dx1 = 0.0f, dy1 = -1.32f, dx2 = -0.91f, dy2 = -2.13f, dx3 = -2.16f, dy3 = -2.13f)
                horizontalLineTo(x = 28.5f)
                verticalLineTo(y = 19.4f)
                curveToRelative(dx1 = 0.0f, dy1 = -1.77f, dx2 = -0.9f, dy2 = -2.93f, dx3 = -2.62f, dy3 = -2.93f)
                curveToRelative(dx1 = -1.66f, dy1 = 0.0f, dx2 = -2.57f, dy2 = 1.22f, dx3 = -2.57f, dy3 = 2.94f)
            }
        }.build()
    }

    val RightCircleFill: ImageVector by lazy {
        ImageVector.Builder(
            name = "LpRightCircleFill",
            defaultWidth = 63.938.dp,
            defaultHeight = 63.781.dp,
            viewportWidth = 63.938f,
            viewportHeight = 63.781f,
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(x = 63.75f, y = 31.88f)
                arcToRelative(a = 31.9f, b = 31.9f, theta = 0.0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -31.87f, dy1 = 31.87f)
                arcTo(horizontalEllipseRadius = 31.93f, verticalEllipseRadius = 31.93f, theta = 0.0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 0.0f, y1 = 31.88f)
                arcTo(horizontalEllipseRadius = 31.9f, verticalEllipseRadius = 31.9f, theta = 0.0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 31.88f, y1 = 0.0f)
                arcToRelative(a = 31.9f, b = 31.9f, theta = 0.0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = 31.87f, dy1 = 31.88f)
                moveToRelative(dx = -40.19f, dy = -15.0f)
                curveToRelative(dx1 = -1.62f, dy1 = 0.0f, dx2 = -2.5f, dy2 = 1.18f, dx3 = -2.5f, dy3 = 2.93f)
                verticalLineToRelative(dy = 23.94f)
                curveToRelative(dx1 = 0.0f, dy1 = 1.72f, dx2 = 0.9f, dy2 = 2.9f, dx3 = 2.53f, dy3 = 2.9f)
                curveToRelative(dx1 = 1.7f, dy1 = 0.0f, dx2 = 2.63f, dy2 = -1.12f, dx3 = 2.63f, dy3 = -2.9f)
                verticalLineToRelative(dy = -8.0f)
                horizontalLineToRelative(dx = 6.0f)
                lineToRelative(dx = 5.56f, dy = 9.19f)
                curveToRelative(dx1 = 0.78f, dy1 = 1.25f, dx2 = 1.44f, dy2 = 1.72f, dx3 = 2.6f, dy3 = 1.72f)
                curveToRelative(dx1 = 1.37f, dy1 = 0.0f, dx2 = 2.34f, dy2 = -0.91f, dx3 = 2.34f, dy3 = -2.22f)
                arcToRelative(a = 3.3f, b = 3.3f, theta = 0.0f, isMoreThanHalf = false, isPositiveArc = false, dx1 = -0.6f, dy1 = -1.88f)
                lineTo(x = 37.33f, y = 35.0f)
                arcToRelative(a = 8.9f, b = 8.9f, theta = 0.0f, isMoreThanHalf = false, isPositiveArc = false, dx1 = 6.21f, dy1 = -8.62f)
                curveToRelative(dx1 = 0.0f, dy1 = -5.82f, dx2 = -4.16f, dy2 = -9.5f, dx3 = -10.69f, dy3 = -9.5f)
                close()
                moveToRelative(dx = 14.88f, dy = 9.62f)
                curveToRelative(dx1 = 0.0f, dy1 = 3.5f, dx2 = -2.47f, dy2 = 5.47f, dx3 = -6.35f, dy3 = 5.47f)
                horizontalLineToRelative(dx = -5.87f)
                verticalLineTo(y = 20.84f)
                horizontalLineToRelative(dx = 6.0f)
                curveToRelative(dx1 = 3.69f, dy1 = 0.0f, dx2 = 6.22f, dy2 = 2.07f, dx3 = 6.22f, dy3 = 5.66f)
            }
        }.build()
    }

    val AirPodsPro3CaseFill: ImageVector by lazy {
        ImageVector.Builder(
            name = "LpAirPodsPro3CaseFill",
            defaultWidth = 70.938.dp,
            defaultHeight = 54.531.dp,
            viewportWidth = 70.938f,
            viewportHeight = 54.531f,
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(x = 18.94f, y = 54.5f)
                horizontalLineTo(x = 51.8f)
                curveToRelative(dx1 = 12.78f, dy1 = 0.0f, dx2 = 18.94f, dy2 = -6.12f, dx3 = 18.94f, dy3 = -18.84f)
                verticalLineTo(y = 20.8f)
                horizontalLineTo(x = 51.41f)
                arcToRelative(a = 3.6f, b = 3.6f, theta = 0.0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -3.5f, dy1 = 2.32f)
                horizontalLineTo(x = 22.88f)
                curveToRelative(dx1 = -1.63f, dy1 = 0.0f, dx2 = -3.0f, dy2 = -0.91f, dx3 = -3.5f, dy3 = -2.32f)
                horizontalLineTo(x = 0.0f)
                verticalLineToRelative(dy = 14.85f)
                curveTo(x1 = 0.0f, y1 = 48.38f, x2 = 6.19f, y2 = 54.5f, x3 = 18.94f, y3 = 54.5f)
                moveTo(x = 0.0f, y = 17.97f)
                horizontalLineToRelative(dx = 19.31f)
                curveToRelative(dx1 = 0.5f, dy1 = -1.44f, dx2 = 1.88f, dy2 = -2.31f, dx3 = 3.5f, dy3 = -2.31f)
                horizontalLineToRelative(dx = 25.07f)
                curveToRelative(dx1 = 1.62f, dy1 = 0.0f, dx2 = 2.96f, dy2 = 0.87f, dx3 = 3.46f, dy3 = 2.3f)
                horizontalLineToRelative(dx = 19.32f)
                verticalLineToRelative(dy = -1.0f)
                curveTo(x1 = 70.66f, y1 = 5.57f, x2 = 63.9f, y2 = 0.0f, x3 = 51.72f, y3 = 0.0f)
                horizontalLineTo(x = 18.94f)
                curveTo(x1 = 6.78f, y1 = 0.0f, x2 = 0.0f, y2 = 5.56f, x3 = 0.0f, y3 = 16.97f)
                close()
            }
        }.build()
    }

    /** Apple SF Symbol: airpodpro.left (two-tone hierarchical). */
    val AirPodsProLeft: ImageVector by lazy {
        ImageVector.Builder(
            name = "LpAirPodsProLeft",
            defaultWidth = 42.094.dp,
            defaultHeight = 61.783.dp,
            viewportWidth = 42.094f,
            viewportHeight = 61.783f,
        ).apply {
            path(fill = SolidColor(Color.White), fillAlpha = 0.90f) {
                moveTo(24.4f, 37.51f)
                verticalLineToRelative(17.52f)
                curveToRelative(0.0f, 2.69f, -1.65f, 3.78f, -4.12f, 3.78f)
                horizontalLineTo(17.5f)
                curveToRelative(-2.4f, 0.0f, -4.06f, -1.28f, -4.06f, -3.78f)
                verticalLineTo(34.28f)
                arcTo(32.0f, 32.0f, 0.0f, false, false, 24.4f, 37.5f)
                moveToRelative(6.12f, -27.7f)
                lineTo(30.2f, 9.77f)
                curveToRelative(-8.53f, 0.0f, -15.07f, 7.85f, -15.07f, 14.85f)
                curveToRelative(0.0f, 2.9f, 0.6f, 5.34f, 1.67f, 7.28f)
                curveToRelative(-8.85f, -3.28f, -13.76f, -9.73f, -13.76f, -16.25f)
                curveTo(3.03f, 8.38f, 8.66f, 3.06f, 15.81f, 3.0f)
                curveToRelative(4.53f, -0.03f, 10.08f, 1.86f, 14.71f, 6.8f)
                moveTo(8.47f, 9.62f)
                arcTo(2.17f, 2.17f, 0.0f, false, false, 9.0f, 12.75f)
                lineToRelative(1.19f, 0.84f)
                curveToRelative(1.1f, 0.75f, 2.53f, 0.57f, 3.22f, -0.46f)
                arcToRelative(2.3f, 2.3f, 0.0f, false, false, -0.5f, -3.25f)
                lineToRelative(-1.2f, -0.85f)
                curveToRelative(-1.12f, -0.78f, -2.46f, -0.47f, -3.24f, 0.6f)
            }
            path(fill = SolidColor(Color.White), fillAlpha = 0.45f) {
                moveTo(27.06f, 34.69f)
                curveToRelative(6.32f, 0.0f, 11.85f, -6.1f, 11.85f, -12.38f)
                curveToRelative(0.0f, -4.65f, -3.32f, -9.5f, -8.72f, -9.5f)
                curveToRelative(-6.75f, 0.0f, -12.07f, 6.35f, -12.07f, 11.82f)
                curveToRelative(0.0f, 6.8f, 3.82f, 10.06f, 8.94f, 10.06f)
                moveToRelative(2.19f, -6.4f)
                curveToRelative(-0.84f, 0.0f, -1.22f, -0.45f, -1.19f, -1.73f)
                curveToRelative(0.03f, -2.18f, 2.35f, -5.37f, 4.32f, -5.37f)
                curveToRelative(0.78f, 0.0f, 1.4f, 0.44f, 1.4f, 1.84f)
                curveToRelative(0.0f, 2.06f, -2.37f, 5.25f, -4.53f, 5.25f)
            }
        }.build()
    }

    /** Apple SF Symbol: airpodpro.right (two-tone hierarchical). */
    val AirPodsProRight: ImageVector by lazy {
        ImageVector.Builder(
            name = "LpAirPodsProRight",
            defaultWidth = 42.094.dp,
            defaultHeight = 61.783.dp,
            viewportWidth = 42.094f,
            viewportHeight = 61.783f,
        ).apply {
            path(fill = SolidColor(Color.White), fillAlpha = 0.90f) {
                moveTo(28.47f, 55.03f)
                curveToRelative(0.0f, 2.5f, -1.63f, 3.78f, -4.06f, 3.78f)
                horizontalLineToRelative(-2.78f)
                curveToRelative(-2.44f, 0.0f, -4.1f, -1.09f, -4.1f, -3.78f)
                verticalLineTo(37.51f)
                arcToRelative(32.0f, 32.0f, 0.0f, false, false, 10.94f, -3.23f)
                close()
                moveTo(38.9f, 15.66f)
                curveToRelative(0.0f, 6.52f, -4.93f, 12.97f, -13.8f, 16.25f)
                arcToRelative(15.0f, 15.0f, 0.0f, false, false, 1.67f, -7.28f)
                curveToRelative(0.0f, -7.0f, -6.5f, -14.85f, -15.06f, -14.85f)
                quadToRelative(-0.15f, 0.0f, -0.3f, 0.02f)
                curveTo(16.05f, 4.86f, 21.59f, 2.97f, 26.09f, 3.0f)
                curveToRelative(7.2f, 0.06f, 12.82f, 5.38f, 12.82f, 12.66f)
                moveToRelative(-8.7f, -6.63f)
                lineTo(29.0f, 9.88f)
                arcToRelative(2.25f, 2.25f, 0.0f, false, false, -0.47f, 3.25f)
                curveToRelative(0.66f, 1.03f, 2.1f, 1.21f, 3.19f, 0.46f)
                lineToRelative(1.19f, -0.84f)
                arcToRelative(2.17f, 2.17f, 0.0f, false, false, 0.53f, -3.12f)
                curveToRelative(-0.78f, -1.07f, -2.13f, -1.38f, -3.22f, -0.6f)
            }
            path(fill = SolidColor(Color.White), fillAlpha = 0.45f) {
                moveTo(14.84f, 34.69f)
                curveToRelative(5.13f, 0.0f, 8.94f, -3.25f, 8.94f, -10.06f)
                curveToRelative(0.0f, -5.47f, -5.28f, -11.82f, -12.06f, -11.82f)
                curveToRelative(-5.38f, 0.0f, -8.69f, 4.85f, -8.69f, 9.5f)
                curveToRelative(0.0f, 6.28f, 5.5f, 12.38f, 11.81f, 12.38f)
                moveToRelative(-2.15f, -6.4f)
                curveToRelative(-2.19f, 0.0f, -4.56f, -3.2f, -4.56f, -5.26f)
                curveToRelative(0.0f, -1.4f, 0.62f, -1.84f, 1.4f, -1.84f)
                curveToRelative(1.97f, 0.0f, 4.28f, 3.19f, 4.31f, 5.37f)
                curveToRelative(0.04f, 1.28f, -0.34f, 1.72f, -1.15f, 1.72f)
            }
        }.build()
    }

    /** Apple SF Symbol: airpodspro (pair, two-tone hierarchical). */
    val AirPodsProPair: ImageVector by lazy {
        ImageVector.Builder(
            name = "LpAirPodsProPair",
            defaultWidth = 82.281.dp,
            defaultHeight = 61.783.dp,
            viewportWidth = 82.281f,
            viewportHeight = 61.783f,
        ).apply {
            path(fill = SolidColor(Color.White), fillAlpha = 0.90f) {
                moveTo(28.47f, 55.03f)
                curveToRelative(0.0f, 2.5f, -1.63f, 3.78f, -4.06f, 3.78f)
                horizontalLineToRelative(-2.78f)
                curveToRelative(-2.44f, 0.0f, -4.1f, -1.09f, -4.1f, -3.78f)
                verticalLineTo(37.51f)
                arcToRelative(32.0f, 32.0f, 0.0f, false, false, 10.94f, -3.23f)
                close()
                moveToRelative(36.1f, -17.52f)
                verticalLineToRelative(17.52f)
                curveToRelative(0.0f, 2.69f, -1.66f, 3.78f, -4.1f, 3.78f)
                horizontalLineToRelative(-2.78f)
                curveToRelative(-2.44f, 0.0f, -4.06f, -1.28f, -4.06f, -3.78f)
                verticalLineTo(34.28f)
                arcToRelative(32.0f, 32.0f, 0.0f, false, false, 10.93f, 3.23f)
                moveTo(38.9f, 15.66f)
                curveToRelative(0.0f, 6.52f, -4.93f, 12.97f, -13.8f, 16.25f)
                arcToRelative(15.0f, 15.0f, 0.0f, false, false, 1.67f, -7.28f)
                curveToRelative(0.0f, -7.0f, -6.5f, -14.85f, -15.06f, -14.85f)
                quadToRelative(-0.15f, 0.0f, -0.3f, 0.02f)
                curveTo(16.05f, 4.86f, 21.59f, 2.97f, 26.09f, 3.0f)
                curveToRelative(7.2f, 0.06f, 12.82f, 5.38f, 12.82f, 12.66f)
                moveTo(70.68f, 9.8f)
                lineToRelative(-0.3f, -0.02f)
                curveToRelative(-8.57f, 0.0f, -15.07f, 7.85f, -15.07f, 14.85f)
                curveToRelative(0.0f, 2.9f, 0.6f, 5.34f, 1.67f, 7.28f)
                curveToRelative(-8.86f, -3.28f, -13.8f, -9.73f, -13.8f, -16.25f)
                curveTo(43.19f, 8.38f, 48.82f, 3.06f, 56.0f, 3.0f)
                curveToRelative(4.5f, -0.03f, 10.04f, 1.86f, 14.68f, 6.8f)
                moveTo(30.22f, 9.03f)
                lineTo(29.0f, 9.88f)
                arcToRelative(2.25f, 2.25f, 0.0f, false, false, -0.47f, 3.25f)
                curveToRelative(0.66f, 1.03f, 2.1f, 1.21f, 3.19f, 0.46f)
                lineToRelative(1.19f, -0.84f)
                arcToRelative(2.17f, 2.17f, 0.0f, false, false, 0.53f, -3.12f)
                curveToRelative(-0.78f, -1.07f, -2.13f, -1.38f, -3.22f, -0.6f)
                moveToRelative(18.44f, 0.6f)
                arcToRelative(2.17f, 2.17f, 0.0f, false, false, 0.53f, 3.12f)
                lineToRelative(1.19f, 0.84f)
                curveToRelative(1.09f, 0.75f, 2.53f, 0.57f, 3.18f, -0.46f)
                arcToRelative(2.25f, 2.25f, 0.0f, false, false, -0.47f, -3.25f)
                lineToRelative(-1.22f, -0.85f)
                curveToRelative(-1.09f, -0.78f, -2.43f, -0.47f, -3.21f, 0.6f)
            }
            path(fill = SolidColor(Color.White), fillAlpha = 0.45f) {
                moveTo(14.84f, 34.69f)
                curveToRelative(5.13f, 0.0f, 8.94f, -3.25f, 8.94f, -10.06f)
                curveToRelative(0.0f, -5.47f, -5.28f, -11.82f, -12.06f, -11.82f)
                curveToRelative(-5.38f, 0.0f, -8.69f, 4.85f, -8.69f, 9.5f)
                curveToRelative(0.0f, 6.28f, 5.5f, 12.38f, 11.81f, 12.38f)
                moveToRelative(-2.15f, -6.4f)
                curveToRelative(-2.19f, 0.0f, -4.56f, -3.2f, -4.56f, -5.26f)
                curveToRelative(0.0f, -1.4f, 0.62f, -1.84f, 1.4f, -1.84f)
                curveToRelative(1.97f, 0.0f, 4.28f, 3.19f, 4.31f, 5.37f)
                curveToRelative(0.04f, 1.28f, -0.34f, 1.72f, -1.15f, 1.72f)
                moveToRelative(54.56f, 6.4f)
                curveToRelative(6.31f, 0.0f, 11.81f, -6.1f, 11.81f, -12.38f)
                curveToRelative(0.0f, -4.65f, -3.31f, -9.5f, -8.69f, -9.5f)
                curveToRelative(-6.78f, 0.0f, -12.06f, 6.35f, -12.06f, 11.82f)
                curveToRelative(0.0f, 6.8f, 3.81f, 10.06f, 8.94f, 10.06f)
                moveToRelative(2.16f, -6.4f)
                curveToRelative(-0.82f, 0.0f, -1.2f, -0.45f, -1.16f, -1.73f)
                curveToRelative(0.03f, -2.18f, 2.34f, -5.37f, 4.31f, -5.37f)
                curveToRelative(0.78f, 0.0f, 1.4f, 0.44f, 1.4f, 1.84f)
                curveToRelative(0.0f, 2.06f, -2.37f, 5.25f, -4.55f, 5.25f)
            }
        }.build()
    }

    /** Apple SF Symbol: airpodsmax (two-tone hierarchical). */
    val AirPodsMax: ImageVector by lazy {
        ImageVector.Builder(
            name = "LpAirPodsMax",
            defaultWidth = 64.52.dp,
            defaultHeight = 69.531.dp,
            viewportWidth = 64.52f,
            viewportHeight = 69.531f,
        ).apply {
            path(fill = SolidColor(Color.White), fillAlpha = 0.90f) {
                moveTo(2.0f, 40.1f)
                horizontalLineToRelative(2.84f)
                verticalLineTo(33.8f)
                horizontalLineTo(1.99f)
                close()
                moveToRelative(14.78f, 29.43f)
                curveToRelative(3.9f, 0.0f, 5.71f, -3.6f, 3.59f, -7.4f)
                lineTo(8.68f, 41.47f)
                curveToRelative(-1.0f, -1.72f, -2.5f, -2.5f, -4.37f, -2.5f)
                curveToRelative(-2.94f, 0.0f, -4.53f, 2.19f, -4.28f, 5.1f)
                curveToRelative(0.62f, 3.71f, 3.12f, 9.65f, 6.15f, 14.52f)
                curveToRelative(4.78f, 8.1f, 7.56f, 10.94f, 10.6f, 10.94f)
                moveTo(62.34f, 40.1f)
                verticalLineToRelative(-6.28f)
                horizontalLineToRelative(-2.85f)
                verticalLineToRelative(6.28f)
                close()
                moveTo(47.56f, 69.53f)
                curveToRelative(3.03f, 0.0f, 5.8f, -2.84f, 10.6f, -10.94f)
                curveToRelative(3.0f, -4.87f, 5.52f, -10.8f, 6.15f, -14.53f)
                curveToRelative(0.25f, -2.9f, -1.35f, -5.1f, -4.28f, -5.1f)
                arcToRelative(4.8f, 4.8f, 0.0f, false, false, -4.38f, 2.5f)
                lineTo(43.96f, 62.14f)
                curveToRelative(-2.15f, 3.8f, -0.3f, 7.4f, 3.6f, 7.4f)
                moveTo(0.93f, 33.28f)
                curveToRelative(0.0f, 1.47f, 0.94f, 2.38f, 2.4f, 2.38f)
                curveToRelative(1.48f, 0.0f, 2.35f, -0.91f, 2.35f, -2.38f)
                curveTo(5.84f, 16.44f, 15.87f, 5.75f, 32.15f, 5.75f)
                curveToRelative(16.31f, 0.0f, 26.31f, 10.69f, 26.47f, 27.53f)
                curveToRelative(0.0f, 1.47f, 0.9f, 2.38f, 2.37f, 2.38f)
                reflectiveCurveToRelative(2.38f, -0.91f, 2.38f, -2.38f)
                curveToRelative(0.0f, -19.15f, -11.78f, -32.31f, -31.22f, -32.31f)
                reflectiveCurveTo(0.93f, 14.13f, 0.93f, 33.28f)
            }
            path(fill = SolidColor(Color.White), fillAlpha = 0.45f) {
                moveTo(26.12f, 63.34f)
                curveToRelative(2.0f, -1.15f, 2.53f, -3.75f, 1.25f, -5.97f)
                lineTo(16.84f, 38.78f)
                curveToRelative(-1.28f, -2.22f, -3.78f, -3.03f, -5.75f, -1.87f)
                curveToRelative(-1.22f, 0.65f, -1.5f, 1.8f, -0.88f, 2.9f)
                lineToRelative(12.94f, 22.75f)
                curveToRelative(0.66f, 1.13f, 1.78f, 1.44f, 2.97f, 0.78f)
                moveToRelative(12.1f, 0.0f)
                curveToRelative(1.18f, 0.66f, 2.3f, 0.35f, 2.93f, -0.78f)
                lineTo(54.1f, 39.81f)
                curveToRelative(0.65f, -1.1f, 0.37f, -2.25f, -0.85f, -2.9f)
                curveToRelative(-2.0f, -1.16f, -4.46f, -0.35f, -5.78f, 1.87f)
                lineToRelative(-10.53f, 18.6f)
                curveToRelative(-1.28f, 2.21f, -0.72f, 4.8f, 1.28f, 5.96f)
                moveTo(13.9f, 16.63f)
                curveToRelative(5.13f, -2.79f, 11.13f, -4.16f, 18.25f, -4.16f)
                curveToRelative(7.16f, 0.0f, 13.16f, 1.37f, 18.25f, 4.15f)
                curveToRelative(-4.1f, -5.25f, -9.94f, -7.87f, -18.25f, -7.87f)
                curveToRelative(-8.28f, 0.0f, -14.12f, 2.63f, -18.25f, 7.88f)
            }
        }.build()
    }
}

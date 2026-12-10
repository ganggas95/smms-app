package com.alhikmah.smms.feature.display

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path

/**
 * Ornamental plaque used by the priority countdown screens. The path is normalized so the same
 * shape works on 1080p and 4K. It is intentionally a little softer than the reference mockup:
 * rounded corners with decorative side lobes and a straight top/bottom edge.
 */
fun countdownFramePath(size: Size): Path {
    val width = size.width
    val height = size.height
    return Path().apply {
        moveTo(width * 0.16f, height * 0.03f)
        cubicTo(
            width * 0.08f, height * 0.03f,
            width * 0.04f, height * 0.07f,
            width * 0.04f, height * 0.15f,
        )
        cubicTo(
            width * 0.04f, height * 0.28f,
            width * 0.04f, height * 0.36f,
            width * 0.08f, height * 0.43f,
        )
        cubicTo(
            width * 0.095f, height * 0.46f,
            width * 0.095f, height * 0.48f,
            width * 0.08f, height * 0.51f,
        )
        cubicTo(
            width * 0.04f, height * 0.58f,
            width * 0.04f, height * 0.66f,
            width * 0.04f, height * 0.80f,
        )
        cubicTo(
            width * 0.04f, height * 0.90f,
            width * 0.08f, height * 0.97f,
            width * 0.16f, height * 0.97f,
        )
        lineTo(width * 0.84f, height * 0.97f)
        cubicTo(
            width * 0.92f, height * 0.97f,
            width * 0.96f, height * 0.90f,
            width * 0.96f, height * 0.80f,
        )
        cubicTo(
            width * 0.96f, height * 0.66f,
            width * 0.96f, height * 0.58f,
            width * 0.92f, height * 0.51f,
        )
        cubicTo(
            width * 0.905f, height * 0.48f,
            width * 0.905f, height * 0.46f,
            width * 0.92f, height * 0.43f,
        )
        cubicTo(
            width * 0.96f, height * 0.36f,
            width * 0.96f, height * 0.28f,
            width * 0.96f, height * 0.15f,
        )
        cubicTo(
            width * 0.96f, height * 0.07f,
            width * 0.92f, height * 0.03f,
            width * 0.84f, height * 0.03f,
        )
        close()
    }
}

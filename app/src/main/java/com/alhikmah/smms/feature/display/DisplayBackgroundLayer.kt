package com.alhikmah.smms.feature.display

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.alhikmah.smms.domain.model.BackgroundMode
import com.alhikmah.smms.domain.model.DisplayBackground
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val DEFAULT_TOP = Color(0xFF06131A)
private val DEFAULT_BOTTOM = Color(0xFF0A1F2A)

@Composable
fun DisplayBackgroundLayer(
    background: DisplayBackground,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (background.mode) {
            BackgroundMode.THEME -> ThemeBackground()
            BackgroundMode.COLOR -> {
                Box(Modifier.fillMaxSize().background(parseColor(background.colorHex)))
                DimOverlay(background.dimPercent)
            }
            BackgroundMode.IMAGE -> ImageBackground(background)
        }
    }
}

@Composable
private fun ThemeBackground() {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DEFAULT_TOP, DEFAULT_BOTTOM))),
    )
}

@Composable
private fun ImageBackground(background: DisplayBackground) {
    val path = background.imagePath
    val version = background.imageVersion
    val image by produceState<ImageBitmap?>(initialValue = null, path, version) {
        value = if (path == null) {
            null
        } else {
            withContext(Dispatchers.IO) { decodeSampled(path) }
        }
    }

    val bitmap = image
    if (bitmap == null) {
        ThemeBackground()
    } else {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        DimOverlay(background.dimPercent)
    }
}

@Composable
private fun DimOverlay(percent: Int) {
    if (percent <= 0) return
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (percent.coerceIn(0, 80) / 100f))),
    )
}

private fun parseColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(DEFAULT_TOP)

private fun decodeSampled(path: String): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= TARGET_MAX_EDGE) {
        sample *= 2
    }
    val bitmap = BitmapFactory.decodeFile(
        path,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return@runCatching null
    bitmap.asImageBitmap()
}.getOrNull()

private const val TARGET_MAX_EDGE = 2560

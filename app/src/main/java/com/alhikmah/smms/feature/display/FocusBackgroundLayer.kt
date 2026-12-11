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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.alhikmah.smms.domain.model.FocusBackground
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Solid theme background plus an optional uploaded image. The image is only an ambient layer:
 * the ornamental focus card remains opaque so the wording stays readable.
 */
@Composable
internal fun FocusBackgroundLayer(
    background: FocusBackground,
    modifier: Modifier = Modifier,
) {
    val theme = LocalDisplayTheme.current
    Box(modifier = modifier.fillMaxSize().background(theme.backgroundTop)) {
        val path = background.imagePath
        if (path == null) return@Box
        val opacity = background.opacityPercent.coerceIn(
            FocusBackground.MIN_OPACITY,
            FocusBackground.MAX_OPACITY,
        )
        if (opacity <= 0) return@Box
        val image by produceState<ImageBitmap?>(
            initialValue = null,
            path,
            background.imageVersion,
        ) {
            value = withContext(Dispatchers.IO) { decodeSampled(path) }
        }
        image?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().alpha(opacity / 100f),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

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

private const val TARGET_MAX_EDGE = 1920

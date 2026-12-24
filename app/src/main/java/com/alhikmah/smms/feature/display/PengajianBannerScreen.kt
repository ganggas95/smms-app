package com.alhikmah.smms.feature.display

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Full-screen pengajian banner. The uploaded file is validated to a 16:9 aspect ratio (any
 * resolution), so it fills the TV without cropping; a plain fallback keeps the mosque name on
 * screen if the file cannot be decoded.
 */
@Composable
internal fun PengajianBannerScreen(frame: DisplayFrame) {
    val banner = frame.pengajian.banner
    val image by produceState<ImageBitmap?>(
        initialValue = null,
        banner?.imagePath,
        banner?.imageVersion,
    ) {
        value = banner?.imagePath?.let { path ->
            withContext(Dispatchers.IO) { decodeBannerSampled(path) }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val decoded = image
        when {
            decoded != null -> Image(
                bitmap = decoded,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )

            banner != null -> Column(
                modifier = Modifier.fillMaxSize().padding(64.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = frame.mosqueName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color(0xFFD7E6EA),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = banner.title,
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * The banner is validated to 16:9 and stored at most at the TV edge, so decoding at full size is
 * safe. The bound only protects against legacy or restored files that are larger than a 4K panel.
 */
private fun decodeBannerSampled(path: String): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= BANNER_MAX_EDGE) {
        sample *= 2
    }
    val bitmap = BitmapFactory.decodeFile(
        path,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return@runCatching null
    bitmap.asImageBitmap()
}.getOrNull()

private const val BANNER_MAX_EDGE = 3840

package com.alhikmah.smms.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MosqueLogoProcessorTest {
    @Test
    fun `logo is normalized to a bounded png`() = runBlocking {
        val source = Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.RED)
        val encoded = ByteArrayOutputStream()
        source.compress(Bitmap.CompressFormat.PNG, 100, encoded)
        source.recycle()

        val processed = MosqueLogoProcessor().process(encoded.toByteArray())
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(processed.bytes, 0, processed.bytes.size, bounds)

        assertTrue(processed.bytes.isNotEmpty())
        assertTrue(max(bounds.outWidth, bounds.outHeight) <= 512)
        assertTrue(bounds.outWidth > 0 && bounds.outHeight > 0)
    }
}

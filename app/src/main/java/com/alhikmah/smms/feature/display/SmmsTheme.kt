package com.alhikmah.smms.feature.display

import android.content.res.AssetManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

data class SmmsFontFamilies(
    val googleSans: FontFamily = FontFamily.Default,
    val amiri: FontFamily = FontFamily.Default,
)

val LocalSmmsFonts = staticCompositionLocalOf { SmmsFontFamilies() }

fun loadSmmsFonts(assets: AssetManager): SmmsFontFamilies = SmmsFontFamilies(
    googleSans = FontFamily(
        Font("fonts/GoogleSans-Regular.ttf", assets, FontWeight.Normal, FontStyle.Normal),
        Font("fonts/GoogleSans-Italic.ttf", assets, FontWeight.Normal, FontStyle.Italic),
        Font("fonts/GoogleSans-Medium.ttf", assets, FontWeight.Medium, FontStyle.Normal),
        Font("fonts/GoogleSans-SemiBold.ttf", assets, FontWeight.SemiBold, FontStyle.Normal),
        Font("fonts/GoogleSans-Bold.ttf", assets, FontWeight.Bold, FontStyle.Normal),
        Font("fonts/GoogleSans-BoldItalic.ttf", assets, FontWeight.Bold, FontStyle.Italic),
    ),
    amiri = FontFamily(
        Font("fonts/Amiri-Regular.ttf", assets, FontWeight.Normal, FontStyle.Normal),
        Font("fonts/Amiri-Bold.ttf", assets, FontWeight.Bold, FontStyle.Normal),
    ),
)

fun smmsTypography(googleSans: FontFamily): Typography {
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = googleSans),
        displayMedium = base.displayMedium.copy(fontFamily = googleSans),
        displaySmall = base.displaySmall.copy(fontFamily = googleSans),
        headlineLarge = base.headlineLarge.copy(fontFamily = googleSans),
        headlineMedium = base.headlineMedium.copy(fontFamily = googleSans),
        headlineSmall = base.headlineSmall.copy(fontFamily = googleSans),
        titleLarge = base.titleLarge.copy(fontFamily = googleSans),
        titleMedium = base.titleMedium.copy(fontFamily = googleSans),
        titleSmall = base.titleSmall.copy(fontFamily = googleSans),
        bodyLarge = base.bodyLarge.copy(fontFamily = googleSans),
        bodyMedium = base.bodyMedium.copy(fontFamily = googleSans),
        bodySmall = base.bodySmall.copy(fontFamily = googleSans),
        labelLarge = base.labelLarge.copy(fontFamily = googleSans),
        labelMedium = base.labelMedium.copy(fontFamily = googleSans),
        labelSmall = base.labelSmall.copy(fontFamily = googleSans),
    )
}

object ArabicTextSupport {
    fun isArabicChar(ch: Char): Boolean {
        val code = ch.code
        return code in 0x0600..0x06FF ||
            code in 0x0750..0x077F ||
            code in 0x08A0..0x08FF ||
            code in 0xFB50..0xFDFF ||
            code in 0xFE70..0xFEFF
    }

    fun containsArabic(text: String): Boolean = text.any(::isArabicChar)

    fun formatMixedText(
        text: String,
        nonArabicFont: FontFamily,
        arabicFont: FontFamily,
        boldRanges: List<IntRange> = emptyList(),
    ): AnnotatedString {
        val base = if (text.isEmpty() || !containsArabic(text)) {
            AnnotatedString(text)
        } else {
            buildAnnotatedString {
                var index = 0
                while (index < text.length) {
                    val startArabic = isArabicChar(text[index])
                    var end = index + 1
                    while (end < text.length) {
                        val ch = text[end]
                        if (ch.isWhitespace() || isArabicChar(ch) == startArabic) {
                            end++
                        } else {
                            break
                        }
                    }
                    val font = if (startArabic) arabicFont else nonArabicFont
                    pushStyle(SpanStyle(fontFamily = font))
                    append(text, index, end)
                    pop()
                    index = end
                }
            }
        }
        if (boldRanges.isEmpty() || text.isEmpty()) return base
        return buildAnnotatedString {
            append(base)
            boldRanges.forEach { range ->
                val start = range.first.coerceIn(0, text.length)
                val end = (range.last + 1).coerceIn(start, text.length)
                if (end > start) {
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
                }
            }
        }
    }
}

@Composable
fun SmmsTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val fonts = remember(context) { loadSmmsFonts(context.assets) }
    val typography = remember(fonts) { smmsTypography(fonts.googleSans) }
    CompositionLocalProvider(LocalSmmsFonts provides fonts) {
        MaterialTheme(
            colorScheme = darkColorScheme(),
            typography = typography,
            content = content,
        )
    }
}

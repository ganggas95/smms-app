package com.alhikmah.smms.feature.display

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import java.time.ZonedDateTime

internal data class HeroClockParts(
    val hour: String,
    val minute: String,
    val second: String,
    val colonVisible: Boolean,
)

internal fun heroClockParts(now: ZonedDateTime): HeroClockParts = HeroClockParts(
    hour = now.hour.twoDigits(),
    minute = now.minute.twoDigits(),
    second = now.second.twoDigits(),
    colonVisible = now.second % 2 == 0,
)

private fun Int.twoDigits(): String = toString().padStart(2, '0')

/**
 * Hero header clock with a smaller seconds suffix. The main colon blinks on even/odd seconds while
 * the seconds separator stays static, so the minute digits never shift horizontally.
 */
@Composable
internal fun HeroClock(now: ZonedDateTime, compact: Boolean) {
    val theme = LocalDisplayTheme.current
    val parts = heroClockParts(now)
    val mainStyle = MaterialTheme.typography.displayMedium.copy(
        fontSize = if (compact) 46.sp else 62.sp,
        lineHeight = if (compact) 48.sp else 66.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    )
    val secondsStyle = MaterialTheme.typography.displayMedium.copy(
        fontSize = if (compact) 24.sp else 31.sp,
        lineHeight = if (compact) 26.sp else 34.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )
    val colonAlpha = if (parts.colonVisible) 1f else 0.15f

    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = parts.hour,
            style = mainStyle,
            color = theme.primaryText,
            maxLines = 1,
        )
        Text(
            text = ":",
            style = mainStyle,
            color = theme.primaryText.copy(alpha = colonAlpha),
            maxLines = 1,
        )
        Text(
            text = parts.minute,
            style = mainStyle,
            color = theme.primaryText,
            maxLines = 1,
        )
        Text(
            text = ":${parts.second}",
            modifier = Modifier.padding(bottom = if (compact) 5.dp else 7.dp),
            style = secondsStyle,
            color = theme.primaryText.copy(alpha = 0.78f),
            maxLines = 1,
        )
    }
}

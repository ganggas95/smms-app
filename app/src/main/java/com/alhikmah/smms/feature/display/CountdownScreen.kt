package com.alhikmah.smms.feature.display

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.alhikmah.smms.R
import com.alhikmah.smms.domain.model.FocusBackground
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow

private val COUNTDOWN_LOCALE = Locale.forLanguageTag("id-ID")
private val COUNTDOWN_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", COUNTDOWN_LOCALE)

/**
 * Full-screen priority takeover for every focus state: pre-azan/iqamah, azan/iqamah moments,
 * recovery, khutbah, and Friday prayer. Uses a solid theme colour and a single ornamental plaque.
 */
@Composable
internal fun CountdownScreen(
    frame: DisplayFrame,
    clockStateFlow: StateFlow<DisplayClockState>?,
    focusBackground: FocusBackground = FocusBackground(),
) {
    val theme = LocalDisplayTheme.current
    val content = focusScreenContent(frame) ?: return
    val targetTime = content.target
        ?.atZone(frame.now.zone)
        ?.format(COUNTDOWN_TIME_FORMAT)
        ?: "--:--"
    val resolved = CountdownWordingResolver.resolve(
        copy = content.copy,
        context = CountdownWordingContext(
            prayerLabel = content.prayerLabel,
            targetTime = targetTime,
            mosqueName = frame.mosqueName,
            hijriDate = frame.hijriDate,
        ),
        fallbackTitle = content.fallbackTitle,
    )
    val clockState = clockStateFlow?.collectAsStateWithLifecycle()?.value
    val seconds = clockState?.countdownSeconds ?: frame.countdownSeconds ?: 0L
    val panelOpacity = focusBackground.panelOpacityPercent.coerceIn(
        FocusBackground.MIN_OPACITY,
        FocusBackground.MAX_OPACITY,
    ) / 100f

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        FocusBackgroundLayer(background = focusBackground)
        val compact = maxHeight < 640.dp
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.88f),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val path = countdownFramePath(size)
                drawPath(path = path, color = theme.card.copy(alpha = panelOpacity))
                drawPath(
                    path = path,
                    color = theme.highlight,
                    style = Stroke(width = if (compact) 4.dp.toPx() else 6.dp.toPx()),
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth(0.74f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 18.dp),
            ) {
                Text(
                    text = "-${formatCountdown(seconds)}",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = if (compact) 84.sp else 132.sp,
                        lineHeight = if (compact) 88.sp else 138.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-2).sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = theme.primaryText,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
                CountdownDivider(color = theme.highlight, compact = compact)
                Text(
                    text = resolved.title,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = if (compact) 34.sp else 48.sp,
                        lineHeight = if (compact) 38.sp else 54.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = theme.primaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                content.officers.forEach { officer ->
                    Row(
                        modifier = Modifier.fillMaxWidth(0.92f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "${officer.label} · ",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = if (compact) 18.sp else 22.sp,
                                lineHeight = if (compact) 24.sp else 28.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = theme.accent,
                            maxLines = 1,
                        )
                        Text(
                            text = officer.name,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = if (compact) 18.sp else 22.sp,
                                lineHeight = if (compact) 24.sp else 28.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = theme.primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (resolved.body.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(0.94f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 20.dp),
                    ) {
                        if (resolved.silentIcons) SilentPhoneIcon(compact)
                        SmartText(
                            text = resolved.body,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = if (compact) 18.sp else 24.sp,
                                lineHeight = if (compact) 24.sp else 32.sp,
                            ),
                            color = theme.secondaryText,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        if (resolved.silentIcons) SilentPhoneIcon(compact)
                    }
                    if (resolved.source.isNotEmpty()) {
                        Text(
                            text = "— ${resolved.source}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = if (compact) 14.sp else 18.sp,
                            ),
                            color = theme.mutedText,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SilentPhoneIcon(compact: Boolean) {
    val theme = LocalDisplayTheme.current
    Image(
        painter = painterResource(R.drawable.ic_phone_silent),
        contentDescription = null,
        modifier = Modifier.size(if (compact) 32.dp else 44.dp),
        colorFilter = ColorFilter.tint(theme.primaryText),
    )
}

@Composable
private fun CountdownDivider(color: Color, compact: Boolean) {
    Canvas(
        modifier = Modifier
            .width(if (compact) 180.dp else 240.dp)
            .height(if (compact) 16.dp else 20.dp),
    ) {
        val centerY = size.height / 2f
        val stroke = 2.dp.toPx()
        drawLine(
            color = color.copy(alpha = 0.8f),
            start = Offset(0f, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = stroke,
        )
        val centerX = size.width / 2f
        val diamond = if (compact) 6.dp.toPx() else 8.dp.toPx()
        drawPath(
            path = Path().apply {
                moveTo(centerX, centerY - diamond)
                lineTo(centerX + diamond, centerY)
                lineTo(centerX, centerY + diamond)
                lineTo(centerX - diamond, centerY)
                close()
            },
            color = color,
        )
        val dotRadius = if (compact) 2.dp.toPx() else 2.5.dp.toPx()
        listOf(0.2f, 0.8f).forEach { fraction ->
            drawCircle(
                color = color.copy(alpha = 0.85f),
                radius = dotRadius,
                center = Offset(size.width * fraction, centerY),
            )
        }
    }
}
package com.alhikmah.smms.feature.display

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.alhikmah.smms.R
import com.alhikmah.smms.domain.model.DisplayBackground
import com.alhikmah.smms.domain.model.SlideType
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow

private val HERO_LOCALE = Locale.forLanguageTag("id-ID")
private val HERO_DATE_FORMAT = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", HERO_LOCALE)
private val HERO_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", HERO_LOCALE)
private val EVENT_BANNER_COLOR = Color(0xFFDC2626)
private val HERO_COMPACT_HEIGHT = 640.dp

/**
 * Full-bleed "Sinematik" template: overlay header, mode chip, event pill, settings hint, and a
 * bottom prayer strip. All component data comes from the pure [DisplayTemplatePolicy].
 */
@Composable
internal fun HeroDisplayScreen(
    frame: DisplayFrame,
    background: DisplayBackground,
    setupPin: String?,
    clockStateFlow: StateFlow<DisplayClockState>?,
    videoPlayer: Player?,
    audioActive: Boolean,
) {
    val theme = LocalDisplayTheme.current
    val clockState = clockStateFlow?.collectAsStateWithLifecycle()?.value
    val now = clockState?.now ?: frame.now
    val mode = DisplayTemplatePolicy.modeChip(frame)
    val banner = if (theme.showEventBanner) DisplayTemplatePolicy.eventBanner(frame) else null
    val ticker = RunningTextPolicy.visibleText(
        slide = frame.currentSlide,
        text = frame.runningText,
        priorityActive = frame.priority.isPriority,
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compact = maxHeight < HERO_COMPACT_HEIGHT
        Box(modifier = Modifier.fillMaxSize()) {
            DisplayBackgroundLayer(background = background, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.28f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.34f),
                            ),
                        ),
                    ),
            )
            Column(modifier = Modifier.fillMaxSize()) {
                HeroHeader(
                    frame = frame,
                    setupPin = setupPin,
                    now = now,
                    mode = mode,
                    showModeChip = theme.showModeChip,
                    compact = compact,
                )
                if (banner != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = if (compact) 24.dp else 34.dp,
                                vertical = if (compact) 8.dp else 10.dp,
                            ),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        HeroEventBanner(text = banner, compact = compact)
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    when {
                        frame.currentSlide == SlideType.PRAYER -> {
                            if (!frame.hasData) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    HeroEmptyPrayerState(compact, frame.clockWarning)
                                }
                            }
                        }

                        else -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = if (compact) 18.dp else 28.dp),
                        ) {
                            SlideContentView(
                                frame = frame,
                                clockStateFlow = clockStateFlow,
                                videoPlayer = videoPlayer,
                                audioActive = audioActive,
                            )
                        }
                    }
                }
                if (!frame.priority.isPriority && frame.currentSlide == SlideType.PRAYER) {
                    if (ticker != null) {
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (compact) 16.dp else 24.dp),
                        ) {
                            RunningTextTicker(
                                text = ticker,
                                compact = true,
                                boldRanges = frame.runningTextBoldRanges,
                            )
                        }
                    }
                    if (frame.prayerRows.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        HeroPrayerStrip(
                            frame = frame,
                            clockStateFlow = clockStateFlow,
                            compact = compact,
                        )
                    }
                } else if (ticker != null) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (compact) 16.dp else 24.dp),
                    ) {
                        RunningTextTicker(
                            text = ticker,
                            compact = true,
                            boldRanges = frame.runningTextBoldRanges,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            if (theme.showSettingsBadge &&
                frame.currentSlide == SlideType.PRAYER &&
                !frame.priority.isPriority
            ) {
                HeroSettingsBadge(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = if (compact) 14.dp else 22.dp),
                    compact = compact,
                )
            }
        }
    }
}

@Composable
private fun HeroHeader(
    frame: DisplayFrame,
    setupPin: String?,
    now: ZonedDateTime,
    mode: DisplayModeChip,
    showModeChip: Boolean,
    compact: Boolean,
) {
    val theme = LocalDisplayTheme.current
    val shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.card, shape)
            .border(1.dp, theme.cardBorder, shape)
            .padding(
                horizontal = if (compact) 22.dp else 32.dp,
                vertical = if (compact) 10.dp else 16.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(0.26f)) {
            HeroClock(now = now, compact = compact)
            if (showModeChip) {
                HeroModeChip(mode = mode, compact = compact)
            }
        }
        DottedDivider(
            modifier = Modifier.height(if (compact) 56.dp else 76.dp),
            color = theme.highlight,
        )
        Column(
            modifier = Modifier
                .weight(0.46f)
                .padding(horizontal = if (compact) 14.dp else 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (frame.logoPath != null) {
                    MosqueLogo(
                        path = frame.logoPath,
                        size = if (compact) 34.dp else 44.dp,
                        spacerWidth = 10.dp,
                    )
                } else {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = null,
                        modifier = Modifier.size(if (compact) 34.dp else 42.dp),
                        colorFilter = ColorFilter.tint(theme.primaryText),
                    )
                    Spacer(Modifier.width(10.dp))
                }
                SmartText(
                    text = frame.mosqueName,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = if (compact) 22.sp else 28.sp,
                        lineHeight = if (compact) 26.sp else 32.sp,
                    ),
                    color = theme.primaryText,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            frame.mosqueAddress?.let { address ->
                Spacer(Modifier.height(2.dp))
                SmartText(
                    text = address,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = if (compact) 12.sp else 14.sp,
                        lineHeight = if (compact) 15.sp else 18.sp,
                    ),
                    color = theme.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
            val setupBadge = setupPin != null || frame.clockWarning
            if (setupBadge) {
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    setupPin?.let { pin ->
                        HeroBadge(text = "PIN: $pin", compact = compact, emphasized = true)
                    }
                    if (frame.clockWarning) {
                        HeroBadge(text = "Periksa jam", compact = compact, emphasized = true)
                    }
                }
            }
        }
        DottedDivider(
            modifier = Modifier.height(if (compact) 56.dp else 76.dp),
            color = theme.highlight,
        )
        Column(
            modifier = Modifier.weight(0.28f),
            horizontalAlignment = Alignment.End,
        ) {
            frame.hijriDate?.let { hijri ->
                Text(
                    text = hijri,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = if (compact) 18.sp else 22.sp,
                        lineHeight = if (compact) 22.sp else 26.sp,
                    ),
                    color = theme.primaryText,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = now.format(HERO_DATE_FORMAT),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = if (compact) 12.sp else 14.sp,
                ),
                color = theme.secondaryText,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HeroModeChip(mode: DisplayModeChip, compact: Boolean) {
    val theme = LocalDisplayTheme.current
    Row(
        modifier = Modifier
            .padding(top = if (compact) 4.dp else 6.dp)
            .background(theme.innerCard, RoundedCornerShape(999.dp))
            .border(1.dp, theme.cardBorder, RoundedCornerShape(999.dp))
            .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 4.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_speaker),
            contentDescription = null,
            modifier = Modifier.size(if (compact) 13.dp else 15.dp),
            colorFilter = ColorFilter.tint(theme.accent),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = mode.label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = if (compact) 12.sp else 13.sp),
            color = theme.secondaryText,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun HeroBadge(text: String, compact: Boolean, emphasized: Boolean) {
    val theme = LocalDisplayTheme.current
    Text(
        text = text,
        modifier = Modifier
            .background(theme.innerCard, RoundedCornerShape(6.dp))
            .border(1.dp, if (emphasized) theme.highlight else theme.cardBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = if (compact) 10.sp else 11.sp),
        color = if (emphasized) theme.highlight else theme.mutedText,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
    )
}

@Composable
private fun HeroEventBanner(text: String, compact: Boolean) {
    Row(
        modifier = Modifier
            .widthIn(max = if (compact) 500.dp else 620.dp)
            .background(EVENT_BANNER_COLOR, RoundedCornerShape(999.dp))
            .padding(
                horizontal = if (compact) 14.dp else 18.dp,
                vertical = if (compact) 6.dp else 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmartText(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = if (compact) 13.sp else 15.sp,
            ),
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HeroPrayerStrip(
    frame: DisplayFrame,
    clockStateFlow: StateFlow<DisplayClockState>?,
    compact: Boolean,
) {
    val theme = LocalDisplayTheme.current
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val entries = DisplayTemplatePolicy.prayerStrip(frame)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.card, shape)
            .border(1.dp, theme.cardBorder, shape)
            .padding(
                horizontal = if (compact) 10.dp else 16.dp,
                vertical = if (compact) 7.dp else 10.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        entries.forEachIndexed { index, entry ->
            if (index > 0) {
                DottedDivider(
                    modifier = Modifier.height(if (compact) 38.dp else 50.dp),
                    color = theme.highlight,
                )
            }
            HeroPrayerStripItem(
                entry = entry,
                frame = frame,
                clockStateFlow = clockStateFlow,
                compact = compact,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun HeroPrayerStripItem(
    entry: PrayerStripEntry,
    frame: DisplayFrame,
    clockStateFlow: StateFlow<DisplayClockState>?,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val theme = LocalDisplayTheme.current
    val shape = RoundedCornerShape(if (compact) 10.dp else 14.dp)
    val highlight = entry.isNext
    Column(
        modifier = modifier
            .padding(horizontal = 2.dp)
            .then(
                if (highlight) {
                    Modifier
                        .background(theme.highlight, shape)
                        .padding(horizontal = if (compact) 4.dp else 6.dp, vertical = if (compact) 4.dp else 5.dp)
                } else {
                    Modifier.padding(horizontal = if (compact) 4.dp else 6.dp, vertical = if (compact) 4.dp else 5.dp)
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = entry.label,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = if (compact) 12.sp else 14.sp,
                ),
                color = if (highlight) {
                    theme.highlightContent.copy(alpha = 0.9f)
                } else {
                    theme.mutedText
                },
                fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (entry.isTomorrow) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Besok",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = if (compact) 9.sp else 10.sp),
                    color = theme.highlightContent.copy(alpha = 0.85f),
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(1.dp))
        Text(
            text = entry.time?.format(HERO_TIME_FORMAT) ?: "—",
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = if (compact) 24.sp else 30.sp,
                lineHeight = if (compact) 26.sp else 32.sp,
            ),
            color = if (highlight) theme.highlightContent else theme.primaryText,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        if (highlight) {
            CountdownText(
                clockStateFlow = clockStateFlow,
                fallbackSeconds = frame.countdownSeconds,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (compact) 10.sp else 11.sp,
                ),
                color = theme.highlightContent.copy(alpha = 0.85f),
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun HeroEmptyPrayerState(compact: Boolean, clockWarning: Boolean) {
    val theme = LocalDisplayTheme.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .padding(horizontal = 32.dp)
            .wrapContentWidth()
            .background(theme.card, shape)
            .border(1.dp, theme.cardBorder, shape)
            .padding(horizontal = if (compact) 22.dp else 28.dp, vertical = if (compact) 14.dp else 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = scheduleUnavailableTitle(clockWarning),
            style = MaterialTheme.typography.headlineSmall,
            color = theme.primaryText,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = scheduleUnavailableHint(clockWarning),
            style = MaterialTheme.typography.bodyMedium,
            color = theme.mutedText,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun HeroSettingsBadge(modifier: Modifier = Modifier, compact: Boolean) {
    val theme = LocalDisplayTheme.current
    Box(
        modifier = modifier
            .size(if (compact) 38.dp else 46.dp)
            .background(theme.card, RoundedCornerShape(12.dp))
            .border(1.dp, theme.cardBorder, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_settings),
            contentDescription = "Tekan OK/Info untuk status dan QR",
            modifier = Modifier.size(if (compact) 19.dp else 23.dp),
            colorFilter = ColorFilter.tint(theme.primaryText),
        )
    }
}

@Composable
private fun DottedDivider(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier = modifier.width(1.dp)) {
        val dash = 4.dp.toPx()
        val gap = 3.dp.toPx()
        var y = 0f
        while (y < size.height) {
            drawLine(
                color = color.copy(alpha = 0.55f),
                start = Offset(size.width / 2f, y),
                end = Offset(size.width / 2f, (y + dash).coerceAtMost(size.height)),
                strokeWidth = 1.dp.toPx(),
            )
            y += dash + gap
        }
    }
}

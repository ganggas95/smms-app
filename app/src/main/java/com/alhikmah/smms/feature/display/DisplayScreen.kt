package com.alhikmah.smms.feature.display

import android.graphics.BitmapFactory
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.alhikmah.smms.BuildConfig
import com.alhikmah.smms.domain.display.AudioCueKind
import com.alhikmah.smms.domain.display.PriorityState
import com.alhikmah.smms.domain.display.TarawihNightDisplay
import com.alhikmah.smms.domain.media.MediaDisplay
import com.alhikmah.smms.domain.model.DisplayBackground
import com.alhikmah.smms.domain.model.DisplayThemeId
import com.alhikmah.smms.domain.model.FridayRole
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.RamadhanRole
import com.alhikmah.smms.domain.model.SlideType
import com.alhikmah.smms.platform.NetworkState
import com.alhikmah.smms.platform.QrCodeGenerator
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

private val LOCALE = Locale.forLanguageTag("id-ID")
private val CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss", LOCALE)
private val DATE_FORMAT = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", LOCALE)
private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", LOCALE)
private val SHORT_DATE_FORMAT = DateTimeFormatter.ofPattern("EEEE, d MMM", LOCALE)

// The slide content area is roughly 314dp when the 46dp running text is visible and roughly
// 370dp without it on a 1080p/4K TV. Below this breakpoint the prayer and Friday slides use
// tighter metrics so their bottom content is never clipped.
private val COMPACT_LAYOUT_HEIGHT = 365.dp

private const val SHOW_DISPLAY_FOOTER = false

internal fun Modifier.themeCard(theme: DisplayThemeSpec): Modifier {
    val shape = RoundedCornerShape(theme.cardCornerDp.dp)
    return this
        .background(theme.card, shape)
        .border(1.dp, theme.cardBorder, shape)
}

@Composable
fun DisplayScreen(
    frame: DisplayFrame,
    network: NetworkState,
    modifier: Modifier = Modifier,
    clockStateFlow: StateFlow<DisplayClockState>? = null,
    background: DisplayBackground = DisplayBackground(),
    themeId: DisplayThemeId = DisplayThemeId.DEFAULT,
    setupPin: String? = null,
    overlayVisible: Boolean = false,
    videoPlayer: Player? = null,
    audioActive: Boolean = false,
) {
    ProvideDisplayTheme(themeId) {
        val theme = LocalDisplayTheme.current
        val fullBleedMedia = frame.currentSlide == SlideType.MEDIA &&
            frame.media?.presentation == com.alhikmah.smms.domain.model.MediaPresentation.TAKEOVER &&
            !frame.priority.isPriority
        val lowPowerActive = frame.lowPower.active && !frame.priority.isPriority
        val countdownActive = frame.priority.state == PriorityState.PRE_AZAN ||
            frame.priority.state == PriorityState.PRE_IQAMAH
        Box(modifier = modifier.fillMaxSize()) {
            when {
                countdownActive -> {
                    CountdownScreen(frame = frame, clockStateFlow = clockStateFlow)
                }

                lowPowerActive -> {
                    LowPowerScreen(frame = frame, setupPin = setupPin, clockStateFlow = clockStateFlow)
                }

                fullBleedMedia -> {
                    DisplayBackgroundLayer(background = background, modifier = Modifier.fillMaxSize())
                    SlideContentView(
                        frame = frame,
                        clockStateFlow = clockStateFlow,
                        videoPlayer = videoPlayer,
                        audioActive = audioActive,
                    )
                }

                theme.template == DisplayTemplate.HERO_OVERLAY -> {
                    HeroDisplayScreen(
                        frame = frame,
                        background = background,
                        setupPin = setupPin,
                        clockStateFlow = clockStateFlow,
                        videoPlayer = videoPlayer,
                        audioActive = audioActive,
                    )
                }

                else -> {
                    DisplayBackgroundLayer(background = background, modifier = Modifier.fillMaxSize())
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 44.dp, vertical = 28.dp),
                    ) {
                        Header(
                            frame = frame,
                            network = network,
                            setupPin = setupPin,
                            clockStateFlow = clockStateFlow,
                        )
                        Spacer(Modifier.height(18.dp))
                        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                            SlideContentView(
                                frame = frame,
                                clockStateFlow = clockStateFlow,
                                videoPlayer = videoPlayer,
                                audioActive = audioActive,
                            )
                        }
                        RunningTextPolicy
                            .visibleText(
                                slide = frame.currentSlide,
                                text = frame.runningText,
                                priorityActive = frame.priority.isPriority,
                            )
                            ?.let { text ->
                                Spacer(Modifier.height(10.dp))
                                RunningTextTicker(text = text)
                            }
                        if (SHOW_DISPLAY_FOOTER) {
                            Spacer(Modifier.height(16.dp))
                            Footer(frame = frame, network = network, setupPin = setupPin)
                        }
                    }
                }
            }

            if (overlayVisible) {
                StatusOverlay(network = network, setupPin = setupPin)
            }
        }
    }
}

@Composable
internal fun SlideContentView(
    frame: DisplayFrame,
    clockStateFlow: StateFlow<DisplayClockState>?,
    videoPlayer: Player?,
    audioActive: Boolean,
) {
    if (frame.priority.isPriority) {
        PriorityView(frame, clockStateFlow = clockStateFlow)
    } else {
        when (frame.currentSlide) {
            SlideType.PRAYER -> PrayerSlide(frame, clockStateFlow = clockStateFlow)
            SlideType.OFFICERS -> OfficersSlide(frame)
            SlideType.FRIDAY -> FridaySlide(frame)
            SlideType.TARAWIH -> TarawihSlide(frame)
            SlideType.ANNOUNCEMENTS -> AnnouncementsSlide(frame)
            SlideType.MEDIA -> MediaSlideView(
                frame = frame,
                player = videoPlayer,
                audioActive = audioActive,
            )
        }
    }
}

@Composable
private fun LowPowerScreen(
    frame: DisplayFrame,
    setupPin: String?,
    clockStateFlow: StateFlow<DisplayClockState>?,
) {
    val clockState = clockStateFlow?.collectAsStateWithLifecycle()?.value
    val now = clockState?.now ?: frame.now
    val countdownSeconds = clockState?.countdownSeconds ?: frame.countdownSeconds
    val dim = frame.lowPower.dimPercent.coerceIn(0, 100)
    val end = frame.lowPower.windowEnd?.atZone(now.zone)?.toLocalTime()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 64.dp, vertical = 24.dp)
                .graphicsLayer { alpha = 1f - (dim / 100f) },
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "MODE HEMAT DAYA",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFF8FB3BC),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = frame.mosqueName,
                style = MaterialTheme.typography.headlineSmall,
                color = Color(0xFFD7E6EA),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = now.format(CLOCK_FORMAT),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 96.sp),
                color = Color.White,
                fontWeight = FontWeight.Light,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = now.format(DATE_FORMAT),
                style = MaterialTheme.typography.headlineSmall,
                color = Color(0xFFD7E6EA),
            )
            frame.hijriDate?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFF8FB3BC),
                )
            }
            Spacer(Modifier.height(16.dp))
            val next = frame.nextPrayer
            if (next == null) {
                Text(
                    text = "Jadwal shalat belum tersedia",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color(0xFFFFD166),
                )
            } else {
                Text(
                    text = "Shalat berikutnya",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF8FB3BC),
                )
                Text(
                    text = "${next.prayer.label} · ${formatTime(next.azan.atZone(now.zone).toLocalTime())}",
                    style = MaterialTheme.typography.displaySmall,
                    color = Color(0xFFFFD166),
                )
                Text(
                    text = formatCountdown(countdownSeconds ?: 0),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color(0xFF2DD4BF),
                )
            }
            frame.ramadhan.imsak?.let { imsak ->
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Imsak",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF8FB3BC),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = imsak.time.format(TIME_FORMAT),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFFFFD166),
                    )
                    imsak.countdownTarget?.let { target ->
                        LiveCountdownText(
                            target = target,
                            clockStateFlow = clockStateFlow,
                            fallbackNow = now,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color(0xFF2DD4BF),
                        )
                    }
                }
            }
            if (end != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Kembali normal pukul ${formatTime(end)}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFF5E7D86),
                )
            }
            setupPin?.let { pin ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "PIN setup: $pin",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFFFD166),
                )
            }
        }
    }
}

@Composable
private fun Header(
    frame: DisplayFrame,
    network: NetworkState,
    setupPin: String?,
    clockStateFlow: StateFlow<DisplayClockState>?,
) {
    val theme = LocalDisplayTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MosqueLogo(path = frame.logoPath)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 24.dp),
            ) {
                SmartText(
                    text = frame.mosqueName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = theme.accent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                frame.mosqueAddress?.let { address ->
                    SmartText(
                        text = address,
                        style = MaterialTheme.typography.bodyMedium,
                        color = theme.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "OK/Info: QR",
                        modifier = Modifier
                            .background(theme.card, RoundedCornerShape(8.dp))
                            .border(1.dp, theme.cardBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (network.connected) theme.accent else theme.highlight,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                    setupPin?.let { pin ->
                        Text(
                            text = "PIN: $pin",
                            modifier = Modifier
                                .background(theme.card, RoundedCornerShape(8.dp))
                                .border(1.dp, theme.highlight, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.highlight,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                    if (frame.clockWarning) {
                        Text(
                            text = "Periksa jam",
                            modifier = Modifier
                                .background(theme.card, RoundedCornerShape(8.dp))
                                .border(1.dp, theme.highlight, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.highlight,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        HeaderClockBlock(
            clockStateFlow = clockStateFlow,
            fallback = frame,
            theme = theme,
        )
    }
}

@Composable
private fun HeaderClockBlock(
    clockStateFlow: StateFlow<DisplayClockState>?,
    fallback: DisplayFrame,
    theme: DisplayThemeSpec,
) {
    val now = clockStateFlow?.collectAsStateWithLifecycle()?.value?.now ?: fallback.now
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = now.format(CLOCK_FORMAT),
            style = MaterialTheme.typography.displayMedium.copy(fontSize = 52.sp),
            color = theme.primaryText,
            fontWeight = FontWeight.Light,
        )
        Text(
            text = now.format(DATE_FORMAT),
            style = MaterialTheme.typography.bodyLarge,
            color = theme.mutedText,
        )
        fallback.hijriDate?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = theme.accent,
            )
        }
    }
}

@Composable
internal fun CountdownText(
    clockStateFlow: StateFlow<DisplayClockState>?,
    fallbackSeconds: Long?,
    style: TextStyle,
    color: Color,
    fontWeight: FontWeight = FontWeight.Bold,
) {
    val seconds = clockStateFlow?.collectAsStateWithLifecycle()?.value?.countdownSeconds
        ?: fallbackSeconds
        ?: 0L
    Text(
        text = formatCountdown(seconds),
        style = style,
        color = color,
        fontWeight = fontWeight,
        maxLines = 1,
    )
}

@Composable
internal fun MosqueLogo(
    path: String?,
    size: Dp = 76.dp,
    spacerWidth: Dp = 16.dp,
) {
    if (path == null) return
    val logo by produceState<ImageBitmap?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
    }
    logo?.let { bitmap ->
        Image(
            bitmap = bitmap,
            contentDescription = "Logo masjid",
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(14.dp)),
            contentScale = ContentScale.Fit,
        )
        Spacer(Modifier.width(spacerWidth))
    }
}

@Composable
private fun PrayerSlide(
    frame: DisplayFrame,
    clockStateFlow: StateFlow<DisplayClockState>?,
) {
    val theme = LocalDisplayTheme.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compact = maxHeight < COMPACT_LAYOUT_HEIGHT
        when (theme.prayerLayout) {
            PrayerLayoutStyle.SPLIT_LEFT -> Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                NextPrayerCard(
                    frame = frame,
                    clockStateFlow = clockStateFlow,
                    theme = theme,
                    compact = compact,
                    modifier = Modifier.weight(0.42f).fillMaxSize(),
                )
                PrayerScheduleCard(
                    frame = frame,
                    clockStateFlow = clockStateFlow,
                    theme = theme,
                    compact = compact,
                    modifier = Modifier.weight(0.58f).fillMaxSize(),
                )
            }

            PrayerLayoutStyle.SPLIT_RIGHT -> Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                PrayerScheduleCard(
                    frame = frame,
                    clockStateFlow = clockStateFlow,
                    theme = theme,
                    compact = compact,
                    modifier = Modifier.weight(0.58f).fillMaxSize(),
                )
                NextPrayerCard(
                    frame = frame,
                    clockStateFlow = clockStateFlow,
                    theme = theme,
                    compact = compact,
                    modifier = Modifier.weight(0.42f).fillMaxSize(),
                )
            }

            PrayerLayoutStyle.TOP_BANNER_GRID -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                NextPrayerBanner(
                    frame = frame,
                    clockStateFlow = clockStateFlow,
                    theme = theme,
                    modifier = Modifier.fillMaxWidth().weight(0.48f),
                )
                PrayerGridRow(
                    frame = frame,
                    clockStateFlow = clockStateFlow,
                    theme = theme,
                    compact = compact,
                    modifier = Modifier.fillMaxWidth().weight(0.52f),
                )
            }
        }
    }
}

@Composable
private fun NextPrayerCard(
    frame: DisplayFrame,
    clockStateFlow: StateFlow<DisplayClockState>?,
    theme: DisplayThemeSpec,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val cardPadding = if (compact) 22.dp else 30.dp
    val labelGap = if (compact) 8.dp else 10.dp
    val countdownGap = if (compact) 12.dp else 18.dp
    val prayerFontSize = if (compact) 56.sp else 60.sp
    val timeFontSize = if (compact) 40.sp else 44.sp
    val countdownFontSize = if (compact) 46.sp else 50.sp
    Column(
        modifier = modifier
            .themeCard(theme)
            .padding(cardPadding),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("SHALAT BERIKUTNYA", style = MaterialTheme.typography.labelLarge, color = theme.accent)
        Spacer(Modifier.height(labelGap))
        val next = frame.nextPrayer
        if (next != null) {
            Text(
                text = next.prayer.label,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = prayerFontSize,
                    lineHeight = prayerFontSize * 1.05f,
                ),
                color = theme.primaryText,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatTime(next.azan.atZone(frame.now.zone).toLocalTime()),
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = timeFontSize,
                    lineHeight = timeFontSize * 1.08f,
                ),
                color = theme.highlight,
                maxLines = 1,
            )
            if (next.date != frame.now.toLocalDate()) {
                Text("Besok", style = MaterialTheme.typography.bodyLarge, color = theme.mutedText)
            }
            Spacer(Modifier.height(countdownGap))
            CountdownText(
                clockStateFlow = clockStateFlow,
                fallbackSeconds = frame.countdownSeconds,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = countdownFontSize,
                    lineHeight = countdownFontSize * 1.05f,
                ),
                color = theme.accent,
            )
            Text("menuju azan", style = MaterialTheme.typography.bodyLarge, color = theme.mutedText)
        } else {
            Text(
                text = "Jadwal shalat belum tersedia",
                style = MaterialTheme.typography.headlineSmall,
                color = theme.highlight,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Tambahkan jadwal dari dashboard atau sinkronkan EQuran.id.",
                style = MaterialTheme.typography.bodyMedium,
                color = theme.mutedText,
            )
        }
    }
}

@Composable
private fun NextPrayerBanner(
    frame: DisplayFrame,
    clockStateFlow: StateFlow<DisplayClockState>?,
    theme: DisplayThemeSpec,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .themeCard(theme)
            .padding(horizontal = 32.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        val compactHeight = maxHeight < 150.dp
        val compactWidth = maxWidth < 820.dp
        val prayerFontSize = when {
            compactHeight || compactWidth -> 42.sp
            else -> 54.sp
        }
        val timeFontSize = when {
            compactHeight || compactWidth -> 32.sp
            else -> 40.sp
        }
        val countdownFontSize = when {
            compactHeight || compactWidth -> 44.sp
            else -> 54.sp
        }
        val next = frame.nextPrayer
        if (next != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 20.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("SHALAT BERIKUTNYA", style = MaterialTheme.typography.labelLarge, color = theme.accent)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = next.prayer.label,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = prayerFontSize,
                                lineHeight = prayerFontSize * 1.08f,
                            ),
                            color = theme.primaryText,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = formatTime(next.azan.atZone(frame.now.zone).toLocalTime()),
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontSize = timeFontSize,
                                lineHeight = timeFontSize * 1.08f,
                            ),
                            color = theme.highlight,
                            maxLines = 1,
                        )
                        if (next.date != frame.now.toLocalDate()) {
                            Text(
                                text = "Besok",
                                style = MaterialTheme.typography.bodyLarge,
                                color = theme.mutedText,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    CountdownText(
                        clockStateFlow = clockStateFlow,
                        fallbackSeconds = frame.countdownSeconds,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = countdownFontSize,
                            lineHeight = countdownFontSize * 1.05f,
                        ),
                        color = theme.accent,
                    )
                    Text("menuju azan", style = MaterialTheme.typography.bodyLarge, color = theme.mutedText)
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Jadwal shalat belum tersedia",
                    style = MaterialTheme.typography.headlineSmall,
                    color = theme.highlight,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Tambahkan jadwal dari dashboard atau sinkronkan EQuran.id.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = theme.mutedText,
                )
            }
        }
    }
}

@Composable
private fun PrayerGridRow(
    frame: DisplayFrame,
    clockStateFlow: StateFlow<DisplayClockState>?,
    theme: DisplayThemeSpec,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val columnGap = if (compact) 12.dp else 16.dp
    val rowGap = if (compact) 8.dp else 10.dp
    val cardPadding = if (compact) 12.dp else 18.dp
    val titleGap = if (compact) 4.dp else 10.dp
    val timeFontSize = if (compact) 30.sp else 38.sp
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(rowGap),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(columnGap),
        ) {
            frame.prayerRows.forEach { row ->
                val shape = RoundedCornerShape(theme.cardCornerDp.dp)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (row.isNext) theme.nextRowBackground else theme.card, shape)
                        .border(
                            width = if (row.isNext) 2.dp else 1.dp,
                            color = if (row.isNext) theme.highlight else theme.cardBorder,
                            shape = shape,
                        )
                        .padding(cardPadding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = row.prayer.label,
                        style = MaterialTheme.typography.titleLarge,
                        color = if (row.isNext) theme.highlight else theme.mutedText,
                        fontWeight = if (row.isNext) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(titleGap))
                    Text(
                        text = row.time?.format(TIME_FORMAT) ?: "—",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = timeFontSize,
                            lineHeight = timeFontSize * 1.08f,
                        ),
                        color = if (row.isNext) theme.primaryText else theme.secondaryText,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
        AuxiliaryTimeStrip(frame, theme, compact, clockStateFlow)
        if (frame.missingPrayers.isNotEmpty()) {
            Text(
                text = "Data belum lengkap: " + frame.missingPrayers.joinToString(", ") { it.label },
                style = MaterialTheme.typography.bodySmall,
                color = theme.highlight,
            )
        }
    }
}

@Composable
private fun PrayerScheduleCard(
    frame: DisplayFrame,
    clockStateFlow: StateFlow<DisplayClockState>?,
    theme: DisplayThemeSpec,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val horizontalPadding = if (compact) 24.dp else 30.dp
    val verticalPadding = if (compact) 14.dp else 20.dp
    Column(
        modifier = modifier
            .themeCard(theme)
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        frame.prayerRows.forEach { row ->
            PrayerRowView(row, theme, compact)
        }
        AuxiliaryTimeStrip(frame, theme, compact, clockStateFlow)
        if (frame.missingPrayers.isNotEmpty()) {
            Text(
                text = "Data belum lengkap: " +
                    frame.missingPrayers.joinToString(", ") { it.label },
                style = MaterialTheme.typography.bodySmall,
                color = theme.highlight,
            )
        }
    }
}

@Composable
private fun AuxiliaryTimeStrip(
    frame: DisplayFrame,
    theme: DisplayThemeSpec,
    compact: Boolean,
    clockStateFlow: StateFlow<DisplayClockState>?,
) {
    val imsak = frame.ramadhan.imsak
    if (frame.auxiliaryRows.isEmpty() && imsak == null) return
    val chipVerticalPadding = if (compact) 4.dp else 6.dp
    val timeStyle = if (compact) {
        MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp)
    } else {
        MaterialTheme.typography.titleLarge
    }
    val labelStyle = if (compact) {
        MaterialTheme.typography.labelMedium
    } else {
        MaterialTheme.typography.labelLarge
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "TAMBAHAN",
            style = labelStyle,
            color = theme.subtleText,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            frame.auxiliaryRows.forEach { row ->
                Row(
                    modifier = Modifier
                        .background(theme.innerCard, RoundedCornerShape(10.dp))
                        .border(1.dp, theme.cardBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = chipVerticalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = row.name.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.mutedText,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = row.time.format(TIME_FORMAT),
                        style = timeStyle,
                        color = theme.primaryText,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            imsak?.let { row ->
                Row(
                    modifier = Modifier
                        .background(theme.innerCard, RoundedCornerShape(10.dp))
                        .border(1.dp, theme.highlight, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = chipVerticalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Imsak",
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.highlight,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = row.time.format(TIME_FORMAT),
                        style = timeStyle,
                        color = theme.primaryText,
                        fontWeight = FontWeight.Bold,
                    )
                    row.countdownTarget?.let { target ->
                        Spacer(Modifier.width(8.dp))
                        LiveCountdownText(
                            target = target,
                            clockStateFlow = clockStateFlow,
                            fallbackNow = frame.now,
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.highlight,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveCountdownText(
    target: Instant,
    clockStateFlow: StateFlow<DisplayClockState>?,
    fallbackNow: java.time.ZonedDateTime,
    style: TextStyle,
    color: Color,
) {
    val clockState = clockStateFlow?.collectAsStateWithLifecycle()?.value
    val now = clockState?.now ?: fallbackNow
    val remaining = Duration.between(now.toInstant(), target).seconds.coerceAtLeast(0)
    Text(
        text = formatCountdown(remaining),
        style = style,
        color = color,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
    )
}

@Composable
private fun PrayerRowView(row: PrayerRow, theme: DisplayThemeSpec, compact: Boolean) {
    val labelFontSize = if (compact) 26.sp else 28.sp
    val timeFontSize = if (compact) 32.sp else 34.sp
    val barHeight = if (compact) 26.dp else 34.dp
    val verticalPadding = if (compact) 2.dp else 4.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (row.isNext) theme.nextRowBackground else Color.Transparent,
                RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 10.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(barHeight)
                    .background(if (row.isNext) theme.highlight else Color.Transparent),
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = row.prayer.label,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = labelFontSize,
                    lineHeight = labelFontSize * 1.12f,
                ),
                color = if (row.isNext) theme.primaryText else theme.secondaryText,
                fontWeight = if (row.isNext) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = row.time?.format(TIME_FORMAT) ?: "—",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = timeFontSize,
                lineHeight = timeFontSize * 1.12f,
            ),
            color = if (row.isNext) theme.highlight else theme.primaryText,
            maxLines = 1,
        )
    }
}

@Composable
private fun OfficersSlide(frame: DisplayFrame) {
    val theme = LocalDisplayTheme.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .themeCard(theme)
            .padding(horizontal = 32.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        SlideTitle("PETUGAS SHALAT HARI INI")
        OfficerHeader()
        frame.officerRows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(theme.innerCard, RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = row.prayer.label,
                    modifier = Modifier.weight(0.22f),
                    style = MaterialTheme.typography.titleLarge,
                    color = theme.accent,
                )
                OfficerName(row.imam, Modifier.weight(0.39f))
                OfficerName(row.muazin, Modifier.weight(0.39f))
            }
        }
    }
}

@Composable
private fun OfficerHeader() {
    val theme = LocalDisplayTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 2.dp),
    ) {
        Text("Shalat", modifier = Modifier.weight(0.22f), style = MaterialTheme.typography.bodySmall, color = theme.mutedText)
        Text("Imam", modifier = Modifier.weight(0.39f), style = MaterialTheme.typography.bodySmall, color = theme.mutedText)
        Text("Muazin", modifier = Modifier.weight(0.39f), style = MaterialTheme.typography.bodySmall, color = theme.mutedText)
    }
}

@Composable
private fun OfficerName(name: String?, modifier: Modifier) {
    val theme = LocalDisplayTheme.current
    Text(
        text = name ?: "Belum ditentukan",
        modifier = modifier,
        style = MaterialTheme.typography.bodyLarge,
        color = if (name != null) theme.primaryText else theme.highlight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun FridaySlide(frame: DisplayFrame) {
    val theme = LocalDisplayTheme.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compact = maxHeight < COMPACT_LAYOUT_HEIGHT
        if (frame.fridays.isEmpty()) {
            Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                Text(
                    "Belum ada jadwal Jumat.",
                    style = MaterialTheme.typography.headlineSmall,
                    color = theme.mutedText,
                )
            }
            return@BoxWithConstraints
        }
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
        ) {
            frame.fridays.take(2).forEachIndexed { index, friday ->
                FridayCard(
                    friday = friday,
                    label = if (index == 0) "JUMAT TERDEKAT" else "JUMAT BERIKUTNYA",
                    compact = compact,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        }
    }
}

@Composable
private fun FridayCard(
    friday: FridayDisplay,
    label: String,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val theme = LocalDisplayTheme.current
    val colors = fridayCardTextColors(theme)
    val cardPadding = if (compact) 8.dp else 10.dp
    val headerGap = if (compact) 4.dp else 6.dp
    val roleGap = if (compact) 6.dp else 8.dp
    val labelStyle = if (compact) {
        MaterialTheme.typography.titleSmall
    } else {
        MaterialTheme.typography.labelLarge
    }
    val dateStyle = if (compact) {
        MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp)
    } else {
        MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp)
    }
    Column(
        modifier = modifier
            .background(theme.innerCard, RoundedCornerShape(18.dp))
            .padding(cardPadding),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = labelStyle,
                color = colors.label,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = friday.date.format(DATE_FORMAT),
                modifier = Modifier.weight(1f),
                style = dateStyle,
                color = colors.date,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(headerGap))
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(roleGap),
        ) {
            FridayRole.entries.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(roleGap),
                ) {
                    row.forEach { role ->
                        RoleInfoCell(
                            label = role.label,
                            name = friday.roles[role],
                            compact = compact,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoleInfoCell(
    label: String,
    name: String?,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val theme = LocalDisplayTheme.current
    val horizontalPadding = if (compact) 10.dp else 14.dp
    val verticalPadding = 2.dp
    val labelStyle = if (compact) {
        MaterialTheme.typography.bodySmall
    } else {
        MaterialTheme.typography.bodyMedium
    }
    val nameStyle = if (compact) {
        MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp)
    } else {
        MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 32.sp)
    }
    Column(
        modifier = modifier
            .background(theme.card, RoundedCornerShape(12.dp))
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, style = labelStyle, color = theme.mutedText, maxLines = 1)
        Text(
            text = name ?: "Belum ditentukan",
            style = nameStyle,
            color = if (name != null) theme.primaryText else theme.highlight,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TarawihSlide(frame: DisplayFrame) {
    val theme = LocalDisplayTheme.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compact = maxHeight < COMPACT_LAYOUT_HEIGHT
        val nights = frame.ramadhan.tarawih
        if (nights.isEmpty()) {
            Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                Text(
                    "Belum ada petugas Tarawih.",
                    style = MaterialTheme.typography.headlineSmall,
                    color = theme.mutedText,
                )
            }
            return@BoxWithConstraints
        }
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
        ) {
            SlideTitle("PETUGAS TARAWIH")
            nights.take(2).forEachIndexed { index, night ->
                TarawihCard(
                    night = night,
                    label = if (index == 0) "MALAM INI" else "MALAM BERIKUTNYA",
                    compact = compact,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        }
    }
}

@Composable
private fun TarawihCard(
    night: TarawihNightDisplay,
    label: String,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val theme = LocalDisplayTheme.current
    val cardPadding = if (compact) 8.dp else 10.dp
    val headerGap = if (compact) 4.dp else 6.dp
    val roleGap = if (compact) 6.dp else 8.dp
    val labelStyle = if (compact) {
        MaterialTheme.typography.titleSmall
    } else {
        MaterialTheme.typography.labelLarge
    }
    val dateStyle = if (compact) {
        MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp)
    } else {
        MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp)
    }
    Column(
        modifier = modifier
            .background(theme.innerCard, RoundedCornerShape(18.dp))
            .padding(cardPadding),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$label · MALAM ${night.nightIndex}",
                style = labelStyle,
                color = theme.accent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = night.date.format(SHORT_DATE_FORMAT),
                modifier = Modifier.weight(1f),
                style = dateStyle,
                color = theme.highlight,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(headerGap))
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(roleGap),
        ) {
            RamadhanRole.entries.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(roleGap),
                ) {
                    row.forEach { role ->
                        RoleInfoCell(
                            label = role.label,
                            name = night.roles[role],
                            compact = compact,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun MediaSlideView(frame: DisplayFrame, player: Player?, audioActive: Boolean) {
    val theme = LocalDisplayTheme.current
    val media = frame.media
    Box(
        modifier = Modifier
            .fillMaxSize()
            .themeCard(theme),
        contentAlignment = Alignment.Center,
    ) {
        when {
            audioActive -> AudioActiveView(frame)
            media == null -> Text(
                "Media belum tersedia",
                style = MaterialTheme.typography.headlineSmall,
                color = theme.mutedText,
            )
            media.youtube && WebView.getCurrentWebViewPackage() == null -> Text(
                "WebView/YouTube tidak tersedia di perangkat ini",
                style = MaterialTheme.typography.headlineSmall,
                color = theme.highlight,
                textAlign = TextAlign.Center,
            )
            media.youtube -> key(media.source) { YouTubeEmbedView(media.source) }
            player == null -> Text(
                "Player video belum siap",
                style = MaterialTheme.typography.headlineSmall,
                color = theme.highlight,
            )
            else -> AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    PlayerView(context).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                        this.player = player
                        setBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                update = { view ->
                    view.player = player
                },
            )
        }
    }
}

@Composable
private fun AudioActiveView(frame: DisplayFrame) {
    val theme = LocalDisplayTheme.current
    val cue = frame.audioCue
    val label = when (cue?.kind) {
        AudioCueKind.AZAN_MARKER -> "PENANDA AZAN"
        AudioCueKind.IQAMAH_MARKER -> "PENANDA IQAMAH"
        AudioCueKind.FRIDAY_AUDIO -> "AUDIO JUMAT"
        AudioCueKind.IMSAK_COUNTDOWN -> "HITUNG MUNDUR IMSAK"
        else -> "AUDIO SEBELUM SHALAT"
    }
    val detail = when (cue?.kind) {
        AudioCueKind.AZAN_MARKER -> "Waktu azan ${cue.prayer.label} telah tiba"
        AudioCueKind.IQAMAH_MARKER -> "Waktu iqamah ${cue.prayer.label} telah tiba"
        AudioCueKind.FRIDAY_AUDIO -> "Menuju azan Jumat"
        AudioCueKind.IMSAK_COUNTDOWN -> cue.eventLabel ?: "Menuju Imsak"
        else -> "Menuju ${cue?.prayer?.label ?: "shalat"}"
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.displaySmall, color = theme.accent)
        Spacer(Modifier.height(12.dp))
        Text(
            text = cue?.title ?: "Memutar audio",
            style = MaterialTheme.typography.displayMedium,
            color = theme.primaryText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(detail, style = MaterialTheme.typography.headlineSmall, color = theme.mutedText)
    }
}

@Composable
private fun YouTubeEmbedView(source: String) {
    val embed = remember(source) { youtubeEmbedUrl(source) }
    val webView = remember { arrayOfNulls<WebView>(1) }
    DisposableEffect(source) {
        onDispose {
            webView[0]?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            webView[0] = null
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            if (!BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(false)
            WebView(context).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.setSupportMultipleWindows(false)
                settings.setSupportZoom(false)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: android.webkit.WebResourceRequest?,
                    ): Boolean {
                        val host = request?.url?.host?.lowercase()
                        return host !in YOUTUBE_HOSTS
                    }
                }
                webChromeClient = WebChromeClient()
                isFocusable = true
                requestFocus()
                loadDataWithBaseURL(
                    "https://smms.local/",
                    youtubeHtml(embed),
                    "text/html",
                    "UTF-8",
                    null,
                )
                tag = embed
                webView[0] = this
            }
        },
        update = { view ->
            if (view.tag != embed && webView[0] === view) {
                view.loadDataWithBaseURL(
                    "https://smms.local/",
                    youtubeHtml(embed),
                    "text/html",
                    "UTF-8",
                    null,
                )
                view.tag = embed
            }
        },
    )
}

@Composable
internal fun RunningTextTicker(text: String, compact: Boolean = false) {
    val theme = LocalDisplayTheme.current
    val textStyle = if (compact) {
        MaterialTheme.typography.bodySmall
    } else {
        MaterialTheme.typography.bodyLarge
    }
    val infoStyle = if (compact) {
        MaterialTheme.typography.labelSmall
    } else {
        MaterialTheme.typography.labelLarge
    }
    val barHeight = if (compact) 34.dp else 46.dp
    val horizontalPadding = if (compact) 12.dp else 16.dp
    val density = LocalDensity.current
    val speedPxPerSec = remember(density) { with(density) { 68.dp.toPx() } }
    val gapPx = remember(density) { with(density) { 96.dp.toPx() } }

    var containerWidthPx by remember { mutableIntStateOf(0) }
    var textWidthPx by remember(text) { mutableIntStateOf(0) }
    var offsetPx by remember(text) { mutableFloatStateOf(0f) }

    val cyclePx = remember(textWidthPx, containerWidthPx, gapPx) {
        if (textWidthPx <= 0) 0f else maxOf(textWidthPx.toFloat(), containerWidthPx.toFloat()) + gapPx
    }

    LaunchedEffect(text, cyclePx) {
        if (cyclePx <= 0f) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    offsetPx = (offsetPx + speedPxPerSec * dt) % cyclePx
                }
                lastNanos = nanos
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(barHeight)
            .background(theme.card, RoundedCornerShape(10.dp))
            .border(1.dp, theme.cardBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "INFO",
            style = infoStyle,
            color = theme.accent,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .onSizeChanged { containerWidthPx = it.width }
                .clipToBounds(),
            contentAlignment = Alignment.CenterStart,
        ) {
            Layout(
                content = {
                    SmartText(
                        text = text,
                        modifier = Modifier
                            .onSizeChanged { if (it.width != textWidthPx) textWidthPx = it.width }
                            .graphicsLayer { translationX = -offsetPx },
                        style = textStyle,
                        color = theme.primaryText,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                    if (cyclePx > 0f) {
                        SmartText(
                            text = text,
                            modifier = Modifier.graphicsLayer { translationX = cyclePx - offsetPx },
                            style = textStyle,
                            color = theme.primaryText,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                        )
                    }
                },
            ) { measurables, constraints ->
                val unconstrained = Constraints(
                    minWidth = 0,
                    maxWidth = Constraints.Infinity,
                    minHeight = 0,
                    maxHeight = constraints.maxHeight,
                )
                val placeables = measurables.map { it.measure(unconstrained) }
                val height = placeables.maxOfOrNull { it.height } ?: constraints.minHeight
                layout(constraints.maxWidth, height) {
                    placeables.forEach { it.placeRelative(0, 0) }
                }
            }
        }
    }
}

private fun youtubeHtml(embed: String): String {
    val safe = embed.replace("&", "&amp;").replace("\"", "&quot;")
    return """
        <!DOCTYPE html><html><head>
        <meta name="referrer" content="strict-origin-when-cross-origin">
        <meta name="viewport" content="width=device-width, initial-scale=1.0">
        <style>html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden}
        iframe{border:0;width:100%;height:100%}</style></head><body>
        <iframe src="$safe" title="YouTube" referrerpolicy="strict-origin-when-cross-origin"
        allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen></iframe>
        </body></html>
    """.trimIndent()
}

private fun youtubeEmbedUrl(source: String): String {
    val params = "autoplay=1&playsinline=1&rel=0&modestbranding=1"
    return if (source.contains('?')) "$source&$params" else "$source?$params"
}

private val YOUTUBE_HOSTS = setOf(
    "youtube.com",
    "www.youtube.com",
    "m.youtube.com",
    "youtube-nocookie.com",
    "www.youtube-nocookie.com",
)

@Composable
private fun AnnouncementsSlide(frame: DisplayFrame) {
    val theme = LocalDisplayTheme.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .themeCard(theme)
            .padding(34.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SlideTitle("PENGUMUMAN")
        if (frame.announcements.isEmpty()) {
            Text("Belum ada pengumuman aktif.", style = MaterialTheme.typography.headlineSmall, color = theme.mutedText)
            return@Column
        }
        frame.announcements.forEach { announcement ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(theme.innerCard, RoundedCornerShape(18.dp))
                    .padding(20.dp),
            ) {
                SmartText(
                    text = announcement.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = theme.highlight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                SmartText(
                    text = announcement.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = theme.primaryText,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun PriorityView(
    frame: DisplayFrame,
    clockStateFlow: StateFlow<DisplayClockState>?,
) {
    val theme = LocalDisplayTheme.current
    val state = frame.priority.state
    val friday = frame.priority.friday
    val title = when (state) {
        PriorityState.PRE_AZAN -> if (friday) "MENUJU AZAN JUMAT" else "MENUJU AZAN"
        PriorityState.AZAN_TIME -> if (friday) "AZAN JUMAT" else "WAKTU AZAN"
        PriorityState.PRE_IQAMAH -> "MENUJU IQAMAH"
        PriorityState.IQAMAH_TIME -> "WAKTU IQAMAH"
        PriorityState.RECOVERY -> if (friday) "SHALAT JUMAT" else "SHALAT BERJAMAAH"
        PriorityState.FRIDAY_KHUTBAH -> "KHUTBAH JUMAT"
        PriorityState.FRIDAY_SHALAT -> "SHALAT JUMAT"
        PriorityState.NORMAL_ROTATION -> ""
    }
    val subtitle = when (state) {
        PriorityState.PRE_AZAN -> if (friday) {
            "Bersiaplah untuk shalat Jumat"
        } else {
            "Bersiaplah untuk shalat"
        }
        PriorityState.AZAN_TIME -> if (friday) {
            "Menuju khutbah Jumat"
        } else {
            "Seruan azan dikumandangkan"
        }
        PriorityState.PRE_IQAMAH -> "Menuju iqamah"
        PriorityState.IQAMAH_TIME -> "Iqamah dikumandangkan"
        PriorityState.RECOVERY -> if (friday) {
            "Mohon tenang, shalat Jumat sedang berlangsung"
        } else {
            "Mohon tenang, shalat sedang berlangsung"
        }
        PriorityState.FRIDAY_KHUTBAH -> "Mohon tenang, khutbah sedang berlangsung"
        PriorityState.FRIDAY_SHALAT -> "Marilah menunaikan shalat Jumat"
        PriorityState.NORMAL_ROTATION -> ""
    }
    val isLightTheme = theme.lightPanels
    val priorityText = if (isLightTheme) Color.White else theme.primaryText
    val priorityAccent = if (isLightTheme) Color(0xFF2DD4BF) else theme.accent
    val priorityHighlight = if (isLightTheme) Color(0xFFFFD166) else theme.highlight
    val priorityMuted = if (isLightTheme) Color(0xFF94A3B8) else theme.mutedText
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.priorityScrim, RoundedCornerShape(theme.cardCornerDp.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.displaySmall, color = priorityAccent)
            Spacer(Modifier.height(8.dp))
            Text(
                text = frame.priority.prayer?.label ?: "",
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 84.sp),
                color = priorityText,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            CountdownText(
                clockStateFlow = clockStateFlow,
                fallbackSeconds = frame.countdownSeconds,
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 92.sp),
                color = priorityHighlight,
            )
            Text(subtitle, style = MaterialTheme.typography.headlineSmall, color = priorityMuted)
        }
    }
}

@Composable
private fun Footer(frame: DisplayFrame, network: NetworkState, setupPin: String?) {
    val theme = LocalDisplayTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            frame.attribution?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = theme.mutedText)
            }
            Text(
                text = network.url?.let { "Dashboard: $it" } ?: "Menunggu koneksi LAN...",
                style = MaterialTheme.typography.bodyMedium,
                color = if (network.connected) theme.mutedText else theme.highlight,
            )
            frame.audioCue?.let { cue ->
                val prefix = when (cue.kind) {
                    AudioCueKind.AZAN_MARKER -> "Penanda azan: "
                    AudioCueKind.IQAMAH_MARKER -> "Penanda iqamah: "
                    AudioCueKind.FRIDAY_AUDIO -> "Audio Jumat: "
                    AudioCueKind.IMSAK_COUNTDOWN -> "Audio Imsak: "
                    AudioCueKind.PRIORITY -> "Audio prioritas: "
                    AudioCueKind.PRE_PRAYER -> "Audio: "
                }
                Text(
                    text = prefix + "${cue.title} · menuju ${cue.prayer.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.accent,
                )
            }
            if (frame.clockWarning) {
                Text(
                    text = "Waktu perangkat berubah — periksa pengaturan waktu",
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.highlight,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            setupPin?.let {
                Text(
                    text = "PIN setup: $it",
                    style = MaterialTheme.typography.bodyMedium,
                    color = theme.highlight,
                )
                Spacer(Modifier.width(18.dp))
            }
            Text(
                text = "OK/Info: status & QR",
                style = MaterialTheme.typography.bodySmall,
                color = theme.subtleText,
            )
        }
    }
}

@Composable
private fun StatusOverlay(network: NetworkState, setupPin: String?) {
    val theme = LocalDisplayTheme.current
    val qr: ImageBitmap? by produceState<ImageBitmap?>(initialValue = null, network.url) {
        value = withContext(Dispatchers.Default) {
            network.url?.let { url ->
                runCatching {
                    val png = QrCodeGenerator.png(url)
                    BitmapFactory.decodeByteArray(png, 0, png.size)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF206131A)),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(48.dp),
            horizontalArrangement = Arrangement.spacedBy(44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .background(Color.White, RoundedCornerShape(22.dp))
                    .padding(14.dp),
            ) {
                if (qr != null) {
                    Image(
                        bitmap = qr!!,
                        contentDescription = "QR dashboard",
                        modifier = Modifier.size(260.dp),
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
                        Text("QR belum tersedia", color = Color(0xFF06131A))
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("STATUS PERANGKAT", style = MaterialTheme.typography.labelLarge, color = theme.accent)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = network.url ?: "Tidak ada koneksi LAN",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (network.url != null) Color.White else Color(0xFFFFD166),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "IP ${network.ipAddress ?: "—"} · port ${network.port}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFF8FB3BC),
                )
                Text(
                    text = if (network.connected) "Jaringan aktif" else "Jaringan tidak terhubung",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (network.connected) Color(0xFF2DD4BF) else Color(0xFFFFD166),
                )
                setupPin?.let {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "PIN setup dashboard: $it",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color(0xFFFFD166),
                    )
                }
                Spacer(Modifier.height(28.dp))
                Text(
                    text = "Pindai QR dari HP untuk membuka dashboard.\nTekan OK/Info untuk menutup.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF8FB3BC),
                )
            }
        }
    }
}

@Composable
internal fun SmartText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    softWrap: Boolean = true,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign = TextAlign.Unspecified,
) {
    val fonts = LocalSmmsFonts.current
    val styled = remember(text, fonts) {
        ArabicTextSupport.formatMixedText(text, fonts.googleSans, fonts.amiri)
    }
    Text(
        text = styled,
        modifier = modifier,
        style = style,
        color = color,
        fontWeight = fontWeight,
        maxLines = maxLines,
        softWrap = softWrap,
        overflow = overflow,
        textAlign = textAlign,
    )
}

@Composable
private fun SlideTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = LocalDisplayTheme.current.accent,
    )
}

internal fun formatTime(time: LocalTime): String = time.format(TIME_FORMAT)

internal fun formatCountdown(totalSeconds: Long): String {
    val seconds = totalSeconds.coerceAtLeast(0)
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hours > 0) {
        String.format(LOCALE, "%d:%02d:%02d", hours, minutes, secs)
    } else {
        String.format(LOCALE, "%02d:%02d", minutes, secs)
    }
}

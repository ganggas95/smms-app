package com.alhikmah.smms.feature.display

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.alhikmah.smms.domain.display.PriorityState
import com.alhikmah.smms.domain.model.DisplayBackground
import com.alhikmah.smms.domain.model.FridayRole
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.SlideType
import com.alhikmah.smms.platform.NetworkState
import com.alhikmah.smms.platform.QrCodeGenerator
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val LOCALE = Locale.forLanguageTag("id-ID")
private val CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss", LOCALE)
private val DATE_FORMAT = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", LOCALE)
private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", LOCALE)
private val SHORT_DATE_FORMAT = DateTimeFormatter.ofPattern("EEEE, d MMM", LOCALE)

private val TEAL = Color(0xFF2DD4BF)
private val AMBER = Color(0xFFFFD166)
private val MUTED = Color(0xFF8FB3BC)
private val CARD = Color(0xCC0B2230)
private val CARD_BORDER = Color(0x332DD4BF)

@Composable
fun DisplayScreen(
    frame: DisplayFrame,
    network: NetworkState,
    modifier: Modifier = Modifier,
    background: DisplayBackground = DisplayBackground(),
    setupPin: String? = null,
    overlayVisible: Boolean = false,
) {
    Box(modifier = modifier.fillMaxSize()) {
        DisplayBackgroundLayer(background = background, modifier = Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 44.dp, vertical = 28.dp),
        ) {
            Header(frame = frame)
            Spacer(Modifier.height(18.dp))
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (frame.priority.isPriority) {
                    PriorityView(frame)
                } else {
                    when (frame.currentSlide) {
                        SlideType.PRAYER -> PrayerSlide(frame)
                        SlideType.OFFICERS -> OfficersSlide(frame)
                        SlideType.FRIDAY -> FridaySlide(frame)
                        SlideType.ANNOUNCEMENTS -> AnnouncementsSlide(frame)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Footer(frame = frame, network = network, setupPin = setupPin)
        }

        if (overlayVisible) {
            StatusOverlay(network = network, setupPin = setupPin)
        }
    }
}

@Composable
private fun Header(frame: DisplayFrame) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                text = frame.mosqueName,
                style = MaterialTheme.typography.headlineMedium,
                color = TEAL,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Smart Mosque Management System",
                style = MaterialTheme.typography.bodyMedium,
                color = MUTED,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = frame.now.format(CLOCK_FORMAT),
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 52.sp),
                color = Color.White,
                fontWeight = FontWeight.Light,
            )
            Text(
                text = frame.now.format(DATE_FORMAT),
                style = MaterialTheme.typography.bodyLarge,
                color = MUTED,
            )
            frame.hijriDate?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TEAL,
                )
            }
        }
    }
}

@Composable
private fun PrayerSlide(frame: DisplayFrame) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(0.42f)
                .fillMaxSize()
                .background(CARD, RoundedCornerShape(28.dp))
                .padding(30.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("SHALAT BERIKUTNYA", style = MaterialTheme.typography.labelLarge, color = TEAL)
            Spacer(Modifier.height(10.dp))
            val next = frame.nextPrayer
            if (next != null) {
                Text(
                    text = next.prayer.label,
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 72.sp),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = formatTime(next.azan.atZone(frame.now.zone).toLocalTime()),
                    style = MaterialTheme.typography.displayMedium.copy(fontSize = 56.sp),
                    color = AMBER,
                )
                if (next.date != frame.now.toLocalDate()) {
                    Text("Besok", style = MaterialTheme.typography.bodyLarge, color = MUTED)
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = formatCountdown(frame.countdownSeconds ?: 0),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp),
                    color = TEAL,
                    fontWeight = FontWeight.Bold,
                )
                Text("menuju azan", style = MaterialTheme.typography.bodyLarge, color = MUTED)
            } else {
                Text(
                    text = "Jadwal shalat belum tersedia",
                    style = MaterialTheme.typography.headlineSmall,
                    color = AMBER,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Tambahkan jadwal dari dashboard atau sinkronkan EQuran.id.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MUTED,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(0.58f)
                .fillMaxSize()
                .background(CARD, RoundedCornerShape(28.dp))
                .padding(horizontal = 30.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            frame.prayerRows.forEach { row ->
                PrayerRowView(row)
            }
            if (frame.missingPrayers.isNotEmpty()) {
                Text(
                    text = "Data belum lengkap: " +
                        frame.missingPrayers.joinToString(", ") { it.label },
                    style = MaterialTheme.typography.bodySmall,
                    color = AMBER,
                )
            }
        }
    }
}

@Composable
private fun PrayerRowView(row: PrayerRow) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(34.dp)
                    .background(if (row.isNext) AMBER else Color.Transparent),
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = row.prayer.label,
                style = MaterialTheme.typography.headlineMedium,
                color = if (row.isNext) Color.White else Color(0xFFD7E6EA),
                fontWeight = if (row.isNext) FontWeight.Bold else FontWeight.Normal,
            )
        }
        Text(
            text = row.time?.format(TIME_FORMAT) ?: "—",
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 34.sp),
            color = if (row.isNext) AMBER else Color.White,
        )
    }
}

@Composable
private fun OfficersSlide(frame: DisplayFrame) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CARD, RoundedCornerShape(28.dp))
            .padding(horizontal = 32.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        SlideTitle("PETUGAS SHALAT HARI INI")
        OfficerHeader()
        frame.officerRows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x66061A24), RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = row.prayer.label,
                    modifier = Modifier.weight(0.22f),
                    style = MaterialTheme.typography.titleLarge,
                    color = TEAL,
                )
                OfficerName(row.imam, Modifier.weight(0.39f))
                OfficerName(row.muazin, Modifier.weight(0.39f))
            }
        }
    }
}

@Composable
private fun OfficerHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 2.dp),
    ) {
        Text("Shalat", modifier = Modifier.weight(0.22f), style = MaterialTheme.typography.bodySmall, color = MUTED)
        Text("Imam", modifier = Modifier.weight(0.39f), style = MaterialTheme.typography.bodySmall, color = MUTED)
        Text("Muazin", modifier = Modifier.weight(0.39f), style = MaterialTheme.typography.bodySmall, color = MUTED)
    }
}

@Composable
private fun OfficerName(name: String?, modifier: Modifier) {
    Text(
        text = name ?: "Belum ditentukan",
        modifier = modifier,
        style = MaterialTheme.typography.bodyLarge,
        color = if (name != null) Color.White else AMBER,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun FridaySlide(frame: DisplayFrame) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CARD, RoundedCornerShape(28.dp))
            .padding(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SlideTitle("INFORMASI JUMAT")
        if (frame.fridays.isEmpty()) {
            Text("Belum ada jadwal Jumat.", style = MaterialTheme.typography.headlineSmall, color = MUTED)
            return@Column
        }
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            frame.fridays.take(2).forEachIndexed { index, friday ->
                FridayCard(
                    friday = friday,
                    label = if (index == 0) "JUMAT TERDEKAT" else "JUMAT BERIKUTNYA",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun FridayCard(friday: FridayDisplay, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color(0x88061A24), RoundedCornerShape(18.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = TEAL)
        Text(
            text = friday.date.format(DATE_FORMAT),
            style = MaterialTheme.typography.headlineSmall,
            color = AMBER,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        friday.topic?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = "Tema: $it",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.weight(1f))
        val roles = FridayRole.entries
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            roles.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    row.forEach { role ->
                        FridayRoleCell(role = role, name = friday.roles[role], modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun FridayRoleCell(role: FridayRole, name: String?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color(0x66061A24), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(role.label, style = MaterialTheme.typography.bodySmall, color = MUTED)
        Text(
            text = name ?: "Belum ditentukan",
            style = MaterialTheme.typography.bodyMedium,
            color = if (name != null) Color.White else AMBER,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AnnouncementsSlide(frame: DisplayFrame) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CARD, RoundedCornerShape(28.dp))
            .padding(34.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SlideTitle("PENGUMUMAN")
        if (frame.announcements.isEmpty()) {
            Text("Belum ada pengumuman aktif.", style = MaterialTheme.typography.headlineSmall, color = MUTED)
            return@Column
        }
        frame.announcements.forEach { announcement ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x66061A24), RoundedCornerShape(18.dp))
                    .padding(20.dp),
            ) {
                Text(
                    text = announcement.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = AMBER,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = announcement.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PriorityView(frame: DisplayFrame) {
    val state = frame.priority.state
    val title = when (state) {
        PriorityState.PRE_AZAN -> "MENUJU AZAN"
        PriorityState.AZAN_TIME -> "WAKTU AZAN"
        PriorityState.PRE_IQAMAH -> "MENUJU IQAMAH"
        PriorityState.IQAMAH_TIME -> "WAKTU IQAMAH"
        PriorityState.RECOVERY -> "SHALAT BERJAMAAH"
        PriorityState.NORMAL_ROTATION -> ""
    }
    val subtitle = when (state) {
        PriorityState.PRE_AZAN -> "Bersiaplah untuk shalat"
        PriorityState.AZAN_TIME -> "Seruan azan dikumandangkan"
        PriorityState.PRE_IQAMAH -> "Menuju iqamah"
        PriorityState.IQAMAH_TIME -> "Iqamah dikumandangkan"
        PriorityState.RECOVERY -> "Mohon tenang, shalat sedang berlangsung"
        PriorityState.NORMAL_ROTATION -> ""
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEE06131A), RoundedCornerShape(28.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.displaySmall, color = TEAL)
            Spacer(Modifier.height(8.dp))
            Text(
                text = frame.priority.prayer?.label ?: "",
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 84.sp),
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = formatCountdown(frame.countdownSeconds ?: 0),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 92.sp),
                color = AMBER,
                fontWeight = FontWeight.Bold,
            )
            Text(subtitle, style = MaterialTheme.typography.headlineSmall, color = MUTED)
        }
    }
}

@Composable
private fun Footer(frame: DisplayFrame, network: NetworkState, setupPin: String?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            frame.attribution?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MUTED)
            }
            Text(
                text = network.url?.let { "Dashboard: $it" } ?: "Menunggu koneksi LAN...",
                style = MaterialTheme.typography.bodyMedium,
                color = if (network.connected) MUTED else AMBER,
            )
            if (frame.clockWarning) {
                Text(
                    text = "Waktu perangkat berubah — periksa pengaturan waktu",
                    style = MaterialTheme.typography.bodySmall,
                    color = AMBER,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            setupPin?.let {
                Text(
                    text = "PIN setup: $it",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AMBER,
                )
                Spacer(Modifier.width(18.dp))
            }
            Text(
                text = "OK/Info: status & QR",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF5E7D86),
            )
        }
    }
}

@Composable
private fun StatusOverlay(network: NetworkState, setupPin: String?) {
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
                Text("STATUS PERANGKAT", style = MaterialTheme.typography.labelLarge, color = TEAL)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = network.url ?: "Tidak ada koneksi LAN",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (network.url != null) Color.White else AMBER,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "IP ${network.ipAddress ?: "—"} · port ${network.port}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MUTED,
                )
                Text(
                    text = if (network.connected) "Jaringan aktif" else "Jaringan tidak terhubung",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (network.connected) TEAL else AMBER,
                )
                setupPin?.let {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "PIN setup dashboard: $it",
                        style = MaterialTheme.typography.headlineSmall,
                        color = AMBER,
                    )
                }
                Spacer(Modifier.height(28.dp))
                Text(
                    text = "Pindai QR dari HP untuk membuka dashboard.\nTekan OK/Info untuk menutup.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MUTED,
                )
            }
        }
    }
}

@Composable
private fun SlideTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = TEAL,
    )
}

private fun formatTime(time: LocalTime): String = time.format(TIME_FORMAT)

private fun formatCountdown(totalSeconds: Long): String {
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

package com.alhikmah.smms.feature.display

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.alhikmah.smms.platform.AppClock
import com.alhikmah.smms.platform.NetworkState
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private val TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm:ss", Locale.forLanguageTag("id-ID"))
private val DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("id-ID"))

/**
 * Phase 0 display shell. The real rotation/priority engine arrives in Phase 3.
 */
@Composable
fun DisplayScreen(
    network: NetworkState,
    clock: AppClock,
    modifier: Modifier = Modifier,
    setupPin: String? = null,
) {
    var now by remember { mutableStateOf(clock.now()) }
    LaunchedEffect(clock) {
        while (true) {
            now = clock.now()
            delay(500)
        }
    }
    val zonedNow = remember(now) { now.atZone(clock.zone()) }

    Box(modifier = modifier.fillMaxSize().background(Color(0xFF06131A))) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 64.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "SMMS",
                style = MaterialTheme.typography.displayLarge,
                color = Color(0xFF2DD4BF),
            )
            Text(
                text = "Smart Mosque Management System",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
            )
            Spacer(Modifier.height(32.dp))
            Text(
                text = zonedNow.format(TIME_FORMATTER),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 96.sp),
                color = Color.White,
            )
            Text(
                text = zonedNow.format(DATE_FORMATTER),
                style = MaterialTheme.typography.headlineSmall,
                color = Color(0xFFB8CED4),
            )
            Spacer(Modifier.height(32.dp))
            Text(
                text = "Jadwal shalat belum tersedia",
                style = MaterialTheme.typography.headlineMedium,
                color = Color(0xFFFFD166),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = network.url?.let { "Dashboard: $it" }
                    ?: "Menunggu koneksi LAN...",
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFF8FB3BC),
                textAlign = TextAlign.Center,
            )
            if (setupPin != null) {
                Spacer(Modifier.height(24.dp))
                Text(
                    text = "PIN setup dashboard: $setupPin",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color(0xFFFFD166),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Buka /setup dari HP di jaringan yang sama",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF8FB3BC),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

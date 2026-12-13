package com.philips.tah6519companion.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.philips.tah6519companion.viewmodel.HeadphonesViewModel
import android.content.Intent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(navController: NavController) {
    val context = LocalContext.current
    val vm: HeadphonesViewModel = viewModel(factory = object : androidx.lifecycle.ViewModelProvider.Factory {
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return HeadphonesViewModel(context) as T
        }
    })
    val device by vm.connectedDevice.collectAsState()
    val battery by vm.batteryLevel.collectAsState()
    val connected by vm.isConnected.collectAsState()
    val lastUpdate by vm.lastUpdate.collectAsState()
    val address by vm.deviceAddress.collectAsState()
    val history by vm.batteryHistory.collectAsState()
    val drainRate by vm.drainRate.collectAsState()
    val avgDrain by vm.avgDrain.collectAsState()
    val remaining by vm.remainingHours.collectAsState()
    val officialRemaining by vm.officialRemaining.collectAsState()
    val source by vm.batterySource.collectAsState()
    val lastSeen by vm.lastSeen.collectAsState()

    LaunchedEffect(Unit) { vm.refresh() }

    fun shareHistory(asCsv: Boolean) {
        val text = if (asCsv) {
            val rows = history.joinToString("\n") { entry ->
                val parts = entry.split(": ")
                if (parts.size >= 2) {
                    val time = parts[0]
                    val pct = parts[1].removeSuffix("%")
                    "$time,$pct"
                } else entry
            }
            "tijd,batterij_pct\n$rows"
        } else {
            "TAH6519 Batterijgeschiedenis:\n" + history.joinToString("\n")
        }
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, text)
            type = "text/plain"
            if (asCsv) putExtra(Intent.EXTRA_SUBJECT, "TAH6519_batterij_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date()) + ".csv")
        }
        context.startActivity(Intent.createChooser(sendIntent, if (asCsv) "Exporteer CSV" else "Deel geschiedenis"))
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Headphones, contentDescription = null, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(8.dp))
        Text("Philips TAH6519", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(24.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Status: ${if (connected) "Verbonden" else "Niet verbonden"}", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text("Apparaat: ${device?.name ?: "Niet gevonden"}")
                if (address.isNotEmpty()) Text("MAC: $address", style = MaterialTheme.typography.bodySmall)
                if (lastSeen.isNotEmpty()) Text("Laatst gezien: $lastSeen", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val icon = if (battery in 0..15) Icons.Default.BatteryAlert else Icons.Default.BatteryFull
                    Icon(icon, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Batterij: ${if (battery >= 0) "$battery%" else "Onbekend"}")
                }
                if (battery >= 0) {
                    LinearProgressIndicator(
                        progress = { battery / 100f },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                }
                Text("Bron: $source", style = MaterialTheme.typography.bodySmall)
                if (drainRate > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text("Geschat verbruik (regressie): ~${String.format("%.1f", drainRate)}%/uur", style = MaterialTheme.typography.bodySmall)
                }
                if (avgDrain > 0) {
                    Text("Gem. verbruik (punten): ~${String.format("%.1f", avgDrain)}%/uur", style = MaterialTheme.typography.bodySmall)
                }
                remaining?.let { hrs ->
                    Spacer(Modifier.height(4.dp))
                    Text("Geschatte resterende tijd: ~${String.format("%.1f", hrs)} uur", style = MaterialTheme.typography.bodySmall)
                }
                officialRemaining?.let { off ->
                    Spacer(Modifier.height(4.dp))
                    Text("Officiële schatting: $off", style = MaterialTheme.typography.bodySmall)
                }
                if (lastUpdate.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Laatst bijgewerkt: $lastUpdate", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (history.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Batterij-geschiedenis", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { shareHistory(false) }) {
                    Icon(Icons.Default.Share, contentDescription = "Deel")
                }
            }
            BatteryHistoryChart(history)
            Spacer(Modifier.height(8.dp))
            history.take(5).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { shareHistory(true) }, modifier = Modifier.weight(1f)) {
                    Text("Exporteer CSV")
                }
                OutlinedButton(onClick = { vm.clearHistory() }, modifier = Modifier.weight(1f)) {
                    Text("Wissen")
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("Batterij-tips", style = MaterialTheme.typography.titleSmall)
                Text("• Zet ANC uit als niet nodig voor langere speeltijd", style = MaterialTheme.typography.bodySmall)
                Text("• Laad op tussen 20-80% voor betere levensduur", style = MaterialTheme.typography.bodySmall)
                Text("• Zet volume lager en multipoint uit", style = MaterialTheme.typography.bodySmall)
                Text("• Officiële app voor Adaptive ANC + Dynamic Bass", style = MaterialTheme.typography.bodySmall)
                Text("• Geschiedenis wissen voor schone start", style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("ANC / Transparantie: fysieke knop op koptelefoon\n(Officiële Philips-app ondersteunt Awareness + Adaptive)", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))

        Button(onClick = { navController.navigate("media") }, modifier = Modifier.fillMaxWidth()) {
            Text("Media Controls")
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { navController.navigate("eq") }, modifier = Modifier.fillMaxWidth()) {
            Text("Equalizer")
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { navController.navigate("settings") }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Settings, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Instellingen")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { vm.refresh() }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Vernieuwen")
        }
    }
}

@Composable
fun BatteryHistoryChart(history: List<String>) {
    val levels = history.mapNotNull { entry ->
        entry.substringAfter(": ").removeSuffix("%").toIntOrNull()
    }.reversed().takeLast(15)
    if (levels.size < 2) return

    Canvas(modifier = Modifier.fillMaxWidth().height(140.dp).padding(vertical = 8.dp)) {
        val path = Path()
        val stepX = size.width / (levels.size - 1).coerceAtLeast(1)
        levels.forEachIndexed { i, level ->
            val x = i * stepX
            val y = size.height - (level / 100f * size.height)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Color(0xFF1976D2), style = Stroke(width = 4f))
        levels.forEachIndexed { i, level ->
            val x = i * stepX
            val y = size.height - (level / 100f * size.height)
            drawCircle(Color(0xFF1976D2), 6f, Offset(x, y))
        }
        for (p in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val y = size.height * (1 - p)
            drawLine(Color.Gray.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
    }
}

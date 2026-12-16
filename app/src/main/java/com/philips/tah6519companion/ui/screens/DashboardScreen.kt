package com.philips.tah6519companion.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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

@Composable
fun DashboardScreen(navController: NavController) {
    val context = LocalContext.current
    val vm: HeadphonesViewModel = viewModel(factory = object : androidx.lifecycle.ViewModelProvider.Factory {
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return HeadphonesViewModel(context) as T
        }
    })
    val battery by vm.battery.collectAsState()
    val history by vm.history.collectAsState()
    val threshold by vm.batteryThreshold.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("TAH6519 Companion", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (battery.isConnected) Icons.Default.BluetoothConnected else Icons.Default.BluetoothDisabled,
                        contentDescription = null,
                        tint = if (battery.isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            if (battery.isConnected) "Verbonden" else "Niet verbonden",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (battery.deviceName.isNotBlank()) {
                            Text(battery.deviceName, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (battery.mac.isNotBlank()) {
                            Text(battery.mac, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (battery.level in 0..100) {
                    Text("Batterij: ${battery.level}%", style = MaterialTheme.typography.headlineSmall)
                    LinearProgressIndicator(
                        progress = { battery.level / 100f },
                        modifier = Modifier.fillMaxWidth().height(8.dp)
                    )
                    Text("Bron: ${battery.source}", style = MaterialTheme.typography.labelSmall)
                    battery.drainPerHour?.let {
                        Text("Verbruik: ~${String.format("%.1f", it)}%/u", style = MaterialTheme.typography.bodySmall)
                    }
                    battery.remainingHours?.let {
                        val h = it.toInt()
                        val m = ((it - h) * 60).toInt()
                        Text("Geschat resterend: ${h}u ${m}m", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (battery.level <= threshold) {
                        Spacer(Modifier.height(8.dp))
                        Text("⚠ Lage batterij (≤$threshold%)", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    Text("Batterij onbekend", style = MaterialTheme.typography.bodyLarge)
                    Text("Koppel koptelefoon via Bluetooth en geef permissies.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (history.size >= 2) {
            Spacer(Modifier.height(16.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Batterijgeschiedenis", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    BatteryChart(history.map { it.level to it.timestamp })
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        val csv = vm.exportHistoryCsv()
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("battery_csv", csv))
                        Toast.makeText(context, "CSV naar klembord gekopieerd", Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("Exporteer geschiedenis (CSV)")
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("Navigatie", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { navController.navigate("media") }, modifier = Modifier.weight(1f)) {
                Text("Media")
            }
            Button(onClick = { navController.navigate("eq") }, modifier = Modifier.weight(1f)) {
                Text("EQ")
            }
            Button(onClick = { navController.navigate("settings") }, modifier = Modifier.weight(1f)) {
                Text("Instellingen")
            }
        }

        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { vm.refresh() }, modifier = Modifier.fillMaxWidth()) {
            Text("Vernieuwen")
        }

        Spacer(Modifier.height(16.dp))
        Text("Officieel: ~40u met ANC / ~80u zonder", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun BatteryChart(points: List<Pair<Int, Long>>) {
    if (points.isEmpty()) return
    val levels = points.map { it.first.toFloat() }
    val minL = (levels.minOrNull() ?: 0f).coerceAtMost(0f)
    val maxL = (levels.maxOrNull() ?: 100f).coerceAtLeast(100f)
    val range = (maxL - minL).coerceAtLeast(1f)

    Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
        val w = size.width
        val h = size.height
        val stepX = if (points.size > 1) w / (points.size - 1) else w

        val path = Path()
        points.forEachIndexed { i, (level, _) ->
            val x = i * stepX
            val y = h - ((level - minL) / range) * h
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = Color(0xFF1976D2), style = Stroke(width = 4f))

        // baseline 20%
        val y20 = h - ((20f - minL) / range) * h
        drawLine(Color.Red.copy(alpha = 0.4f), Offset(0f, y20), Offset(w, y20), strokeWidth = 2f)
    }
}

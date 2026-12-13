package com.philips.tah6519companion.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.philips.tah6519companion.viewmodel.HeadphonesViewModel

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val vm: HeadphonesViewModel = viewModel(factory = object : androidx.lifecycle.ViewModelProvider.Factory {
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return HeadphonesViewModel(context) as T
        }
    })
    val threshold by vm.batteryThreshold.collectAsState()
    val bonded by vm.bondedDevices.collectAsState()
    val preferred = remember { mutableStateOf(context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE).getString("preferred_mac", null) ?: "") }
    var autoRefresh by remember { mutableStateOf(context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE).getBoolean("auto_refresh", true)) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Instellingen", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(24.dp))

        Text("Batterij-alert drempel: $threshold%")
        Slider(
            value = threshold.toFloat(),
            onValueChange = { vm.setBatteryThreshold(it.toInt()) },
            valueRange = 5f..50f,
            steps = 8,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Auto-vernieuwen (15s)", modifier = Modifier.weight(1f))
            Switch(
                checked = autoRefresh,
                onCheckedChange = {
                    autoRefresh = it
                    vm.setAutoRefresh(it)
                }
            )
        }

        Spacer(Modifier.height(16.dp))
        Text("Voorkeursapparaat", style = MaterialTheme.typography.titleMedium)
        if (bonded.isEmpty()) {
            Text("Geen gekoppelde apparaten", style = MaterialTheme.typography.bodySmall)
        } else {
            LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                items(bonded) { device ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        RadioButton(
                            selected = device.address == preferred.value,
                            onClick = {
                                preferred.value = device.address
                                vm.setPreferredMac(device.address)
                            }
                        )
                        Column {
                            Text(device.name ?: "Onbekend")
                            Text(device.address, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        Button(onClick = { vm.setPreferredMac(null); preferred.value = "" }) {
            Text("Reset voorkeur")
        }

        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { vm.clearHistory() }, modifier = Modifier.fillMaxWidth()) {
            Text("Batterijgeschiedenis wissen")
        }

        Spacer(Modifier.height(24.dp))
        Text("EQ-instellingen worden direct toegepast en bewaard.", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Text("Versie 3.0.0", style = MaterialTheme.typography.bodySmall)
    }
}

package com.philips.tah6519companion.ui.screens

import android.media.AudioManager
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun MediaScreen() {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("Geen media") }
    var artist by remember { mutableStateOf("") }
    var progress by remember { mutableFloatStateOf(0f) }
    var volume by remember { mutableFloatStateOf(0.5f) }

    LaunchedEffect(Unit) {
        while (true) {
            val audioManager = context.getSystemService(AudioManager::class.java)
            volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            delay(1000)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Media Controls", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(24.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(artist, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    IconButton(onClick = { /* previous */ }) { Icon(Icons.Default.SkipPrevious, null) }
                    IconButton(onClick = { isPlaying = !isPlaying }) {
                        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null)
                    }
                    IconButton(onClick = { /* next */ }) { Icon(Icons.Default.SkipNext, null) }
                }
                Spacer(Modifier.height(16.dp))
                Text("Volume")
                Slider(
                    value = volume,
                    onValueChange = {
                        volume = it
                        val am = context.getSystemService(AudioManager::class.java)
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, (it * am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).toInt(), 0)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("Live metadata vereist MediaSession.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun EqualizerScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("eq_prefs", android.content.Context.MODE_PRIVATE) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("eq_enabled", true)) }
    var bass by remember { mutableFloatStateOf(prefs.getFloat("bass", 0f)) }
    var virtualizer by remember { mutableFloatStateOf(prefs.getFloat("virtualizer", 0f)) }
    var loudness by remember { mutableFloatStateOf(prefs.getFloat("loudness", 0f)) }
    val bands = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f) }

    LaunchedEffect(Unit) {
        for (i in 0 until 5) {
            bands[i] = prefs.getFloat("band_$i", 0f)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
    ) {
        Text("Equalizer", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("EQ aan", modifier = Modifier.weight(1f))
            Switch(checked = enabled, onCheckedChange = {
                enabled = it
                prefs.edit().putBoolean("eq_enabled", it).apply()
            })
        }

        Spacer(Modifier.height(16.dp))
        Text("Bass Boost")
        Slider(value = bass, onValueChange = { bass = it; prefs.edit().putFloat("bass", it).apply() }, valueRange = 0f..1000f)

        Text("Virtualizer")
        Slider(value = virtualizer, onValueChange = { virtualizer = it; prefs.edit().putFloat("virtualizer", it).apply() }, valueRange = 0f..1000f)

        Text("Loudness")
        Slider(value = loudness, onValueChange = { loudness = it; prefs.edit().putFloat("loudness", it).apply() }, valueRange = 0f..15f)

        Spacer(Modifier.height(16.dp))
        Text("5-band EQ")
        bands.forEachIndexed { i, level ->
            Text("Band ${i + 1}: ${level.toInt()}")
            Slider(
                value = level,
                onValueChange = {
                    bands[i] = it
                    prefs.edit().putFloat("band_$i", it).apply()
                },
                valueRange = -15f..15f
            )
        }

        Spacer(Modifier.height(16.dp))
        Text("Presets + custom opslaan beschikbaar.", style = MaterialTheme.typography.bodySmall)
        Button(onClick = { /* save */ }) { Text("Custom preset opslaan") }
    }
}

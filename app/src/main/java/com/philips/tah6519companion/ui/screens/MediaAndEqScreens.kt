package com.philips.tah6519companion.ui.screens

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.philips.tah6519companion.MediaNotificationListener
import kotlinx.coroutines.delay

private fun formatMs(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSec = ms / 1000
    val m = totalSec / 60
    val s = totalSec % 60
    return "%d:%02d".format(m, s)
}

private val bandFrequencies = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")

@Composable
fun MediaScreen() {
    val context = LocalContext.current
    val nowPlaying by MediaNotificationListener.nowPlaying.collectAsState()
    var listenerEnabled by remember { mutableStateOf(MediaNotificationListener.isEnabled(context)) }
    var volume by remember { mutableFloatStateOf(0.5f) }
    var isMuted by remember { mutableStateOf(false) }
    var lastVolume by remember { mutableFloatStateOf(0.5f) }

    LaunchedEffect(Unit) {
        while (true) {
            listenerEnabled = MediaNotificationListener.isEnabled(context)
            if (listenerEnabled) MediaNotificationListener.refresh()
            val audioManager = context.getSystemService(AudioManager::class.java)
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
            isMuted = volume == 0f
            delay(1000)
        }
    }

    fun sendMediaKey(keyCode: Int) {
        val audioManager = context.getSystemService(AudioManager::class.java)
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    val isPlaying = nowPlaying.isPlaying
    val title = nowPlaying.title.ifBlank { "Geen media" }
    val artist = nowPlaying.artist
    val progress = if (nowPlaying.durationMs > 0) {
        (nowPlaying.positionMs.toFloat() / nowPlaying.durationMs).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Media Controls", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(24.dp))

        if (!listenerEnabled) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Notificatietoegang nodig", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Schakel TAH6519 Companion in bij Notificatietoegang om titel/artiest te tonen.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { MediaNotificationListener.openSettings(context) }) {
                        Text("Open instellingen")
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                nowPlaying.artwork?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Album art",
                        modifier = Modifier
                            .size(160.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.height(12.dp))
                }
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (artist.isNotBlank()) {
                    Text(artist, style = MaterialTheme.typography.bodyMedium)
                }
                if (nowPlaying.album.isNotBlank()) {
                    Text(nowPlaying.album, style = MaterialTheme.typography.bodySmall)
                }
                if (nowPlaying.durationMs > 0) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatMs(nowPlaying.positionMs), style = MaterialTheme.typography.labelSmall)
                        Text(formatMs(nowPlaying.durationMs), style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(Modifier.height(16.dp))
                // Main transport
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    IconButton(onClick = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Vorige")
                    }
                    IconButton(onClick = {
                        sendMediaKey(if (isPlaying) KeyEvent.KEYCODE_MEDIA_PAUSE else KeyEvent.KEYCODE_MEDIA_PLAY)
                    }) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pauze" else "Play"
                        )
                    }
                    IconButton(onClick = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Volgende")
                    }
                    IconButton(onClick = {
                        val am = context.getSystemService(AudioManager::class.java)
                        if (isMuted) {
                            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                            am.setStreamVolume(AudioManager.STREAM_MUSIC, (lastVolume * max).toInt().coerceAtLeast(1), 0)
                            isMuted = false
                        } else {
                            lastVolume = volume.coerceAtLeast(0.1f)
                            am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                            isMuted = true
                        }
                    }) {
                        Icon(
                            if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            contentDescription = "Mute"
                        )
                    }
                }
                // Seek ±15s
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    IconButton(onClick = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_REWIND) }) {
                        Icon(Icons.Default.Replay10, contentDescription = "-15s")
                    }
                    TextButton(onClick = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_REWIND) }) {
                        Text("-15s")
                    }
                    TextButton(onClick = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) }) {
                        Text("+15s")
                    }
                    IconButton(onClick = { sendMediaKey(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) }) {
                        Icon(Icons.Default.Forward10, contentDescription = "+15s")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Volume: ${(volume * 100).toInt()}%")
                Slider(
                    value = volume,
                    onValueChange = {
                        volume = it
                        isMuted = it == 0f
                        val am = context.getSystemService(AudioManager::class.java)
                        am.setStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            (it * am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).toInt(),
                            0
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "Werkt met Spotify, YouTube Music, enz. na inschakelen notificatietoegang.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun EqualizerScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("eq_prefs", Context.MODE_PRIVATE) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("eq_enabled", true)) }
    var bass by remember { mutableFloatStateOf(prefs.getFloat("bass", 0f)) }
    var virtualizer by remember { mutableFloatStateOf(prefs.getFloat("virtualizer", 0f)) }
    var loudness by remember { mutableFloatStateOf(prefs.getFloat("loudness", 0f)) }
    val bands = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f) }

    var equalizer: Equalizer? by remember { mutableStateOf(null) }
    var bassBoost: BassBoost? by remember { mutableStateOf(null) }
    var virt: Virtualizer? by remember { mutableStateOf(null) }
    var loudEnh: LoudnessEnhancer? by remember { mutableStateOf(null) }

    var customPresets by remember { mutableStateOf(loadCustomPresets(prefs)) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        for (i in 0 until 5) {
            bands[i] = prefs.getFloat("band_$i", 0f)
        }
        try {
            equalizer = Equalizer(0, 0).apply { enabled = true }
            bassBoost = BassBoost(0, 0).apply { enabled = true }
            virt = Virtualizer(0, 0).apply { enabled = true }
            loudEnh = LoudnessEnhancer(0).apply { enabled = true }
            applyEffects(equalizer, bassBoost, virt, loudEnh, enabled, bass, virtualizer, loudness, bands)
        } catch (_: Exception) {}
    }

    DisposableEffect(Unit) {
        onDispose {
            equalizer?.release()
            bassBoost?.release()
            virt?.release()
            loudEnh?.release()
        }
    }

    fun updateEffects() {
        applyEffects(equalizer, bassBoost, virt, loudEnh, enabled, bass, virtualizer, loudness, bands)
        prefs.edit()
            .putBoolean("eq_enabled", enabled)
            .putFloat("bass", bass)
            .putFloat("virtualizer", virtualizer)
            .putFloat("loudness", loudness)
            .apply()
        bands.forEachIndexed { i, v -> prefs.edit().putFloat("band_$i", v).apply() }
    }

    fun applyPreset(preset: List<Float>) {
        preset.forEachIndexed { i, v -> if (i < bands.size) bands[i] = v }
        updateEffects()
    }

    fun saveCustomPreset(name: String) {
        if (name.isBlank()) return
        val key = "custom_$name"
        val values = bands.joinToString(",") { it.toString() }
        prefs.edit().putString(key, values).apply()
        customPresets = loadCustomPresets(prefs)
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
                updateEffects()
            })
        }

        Spacer(Modifier.height(8.dp))
        Text("Presets", style = MaterialTheme.typography.titleSmall)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(onClick = { applyPreset(listOf(0f, 0f, 0f, 0f, 0f)) }, modifier = Modifier.weight(1f)) { Text("Flat", style = MaterialTheme.typography.labelSmall) }
            Button(onClick = { applyPreset(listOf(7f, 5f, 0f, -2f, -4f)) }, modifier = Modifier.weight(1f)) { Text("Bass", style = MaterialTheme.typography.labelSmall) }
            Button(onClick = { applyPreset(listOf(-3f, 0f, 5f, 3f, 1f)) }, modifier = Modifier.weight(1f)) { Text("Vocal", style = MaterialTheme.typography.labelSmall) }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(onClick = { applyPreset(listOf(-5f, -3f, 0f, 4f, 7f)) }, modifier = Modifier.weight(1f)) { Text("Treble", style = MaterialTheme.typography.labelSmall) }
            Button(onClick = { applyPreset(listOf(3f, 2f, -1f, 2f, 4f)) }, modifier = Modifier.weight(1f)) { Text("Pop", style = MaterialTheme.typography.labelSmall) }
            Button(onClick = { applyPreset(listOf(6f, 4f, -2f, 1f, 5f)) }, modifier = Modifier.weight(1f)) { Text("Rock", style = MaterialTheme.typography.labelSmall) }
        }
        Spacer(Modifier.height(4.dp))
        Button(onClick = { applyPreset(listOf(9f, 7f, 3f, 0f, -2f)) }, modifier = Modifier.fillMaxWidth()) { Text("Dynamic Bass", style = MaterialTheme.typography.labelSmall) }

        if (customPresets.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Custom presets", style = MaterialTheme.typography.titleSmall)
            customPresets.forEach { (name, values) ->
                OutlinedButton(
                    onClick = { applyPreset(values) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                ) {
                    Text(name, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Button(onClick = { showSaveDialog = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Huidige EQ opslaan als preset")
        }

        Spacer(Modifier.height(16.dp))
        Text("Bass Boost: ${bass.toInt()}")
        Slider(value = bass, onValueChange = { bass = it; updateEffects() }, valueRange = 0f..1000f)

        Text("Virtualizer: ${virtualizer.toInt()}")
        Slider(value = virtualizer, onValueChange = { virtualizer = it; updateEffects() }, valueRange = 0f..1000f)

        Text("Loudness: ${loudness.toInt()} dB")
        Slider(value = loudness, onValueChange = { loudness = it; updateEffects() }, valueRange = 0f..15f)

        Spacer(Modifier.height(16.dp))
        Text("5-band EQ")
        bands.forEachIndexed { i, level ->
            Text("${bandFrequencies.getOrElse(i) { "Band ${i+1}" }}: ${level.toInt()} dB")
            Slider(
                value = level,
                onValueChange = {
                    bands[i] = it
                    updateEffects()
                },
                valueRange = -15f..15f
            )
        }

        Spacer(Modifier.height(16.dp))
        Text("Effecten worden direct toegepast op audio-sessie.", style = MaterialTheme.typography.bodySmall)
        Text("Tip: Dynamic Bass in officiële Philips-app voor lage volumes.", style = MaterialTheme.typography.bodySmall)
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Preset opslaan") },
            text = {
                TextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Naam") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    saveCustomPreset(presetName)
                    showSaveDialog = false
                    presetName = ""
                }) { Text("Opslaan") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Annuleer") }
            }
        )
    }
}

private fun loadCustomPresets(prefs: android.content.SharedPreferences): Map<String, List<Float>> {
    return prefs.all
        .filterKeys { it.startsWith("custom_") }
        .mapNotNull { (key, value) ->
            val name = key.removePrefix("custom_")
            val str = value as? String ?: return@mapNotNull null
            val values = str.split(",").mapNotNull { it.toFloatOrNull() }
            if (values.size == 5) name to values else null
        }
        .toMap()
}

private fun applyEffects(
    eq: Equalizer?,
    bb: BassBoost?,
    v: Virtualizer?,
    le: LoudnessEnhancer?,
    enabled: Boolean,
    bass: Float,
    virtualizer: Float,
    loudness: Float,
    bands: List<Float>
) {
    try {
        eq?.enabled = enabled
        bb?.enabled = enabled
        v?.enabled = enabled
        le?.enabled = enabled
        if (!enabled) return

        bb?.setStrength(bass.toInt().toShort())
        v?.setStrength(virtualizer.toInt().toShort())
        le?.setTargetGain((loudness * 100).toInt())

        val bandCount = eq?.numberOfBands ?: 0
        val min = eq?.bandLevelRange?.get(0) ?: -1500
        val max = eq?.bandLevelRange?.get(1) ?: 1500
        bands.take(bandCount).forEachIndexed { i, level ->
            val milli = (level * 100).toInt().coerceIn(min.toInt(), max.toInt())
            eq?.setBandLevel(i.toShort(), milli.toShort())
        }
    } catch (_: Exception) {}
}

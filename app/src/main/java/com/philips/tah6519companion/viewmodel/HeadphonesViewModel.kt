package com.philips.tah6519companion.viewmodel

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.philips.tah6519companion.MainActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HeadphonesViewModel(private val context: Context) : ViewModel() {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager.adapter
    private var headsetProxy: BluetoothHeadset? = null
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    private val _connectedDevice = MutableStateFlow<BluetoothDevice?>(null)
    val connectedDevice: StateFlow<BluetoothDevice?> = _connectedDevice

    private val _batteryLevel = MutableStateFlow(-1)
    val batteryLevel: StateFlow<Int> = _batteryLevel

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected

    private val _lastUpdate = MutableStateFlow("")
    val lastUpdate: StateFlow<String> = _lastUpdate

    private val _deviceAddress = MutableStateFlow("")
    val deviceAddress: StateFlow<String> = _deviceAddress

    private val _batteryHistory = MutableStateFlow<List<String>>(emptyList())
    val batteryHistory: StateFlow<List<String>> = _batteryHistory

    private val _batteryThreshold = MutableStateFlow(prefs.getInt("battery_threshold", 20))
    val batteryThreshold: StateFlow<Int> = _batteryThreshold

    private val _drainRate = MutableStateFlow(0f)
    val drainRate: StateFlow<Float> = _drainRate

    private val _remainingHours = MutableStateFlow<Float?>(null)
    val remainingHours: StateFlow<Float?> = _remainingHours

    private val _officialRemaining = MutableStateFlow<String?>(null)
    val officialRemaining: StateFlow<String?> = _officialRemaining

    private val _batterySource = MutableStateFlow("onbekend")
    val batterySource: StateFlow<String> = _batterySource

    private val _bondedDevices = MutableStateFlow<List<BluetoothDevice>>(emptyList())
    val bondedDevices: StateFlow<List<BluetoothDevice>> = _bondedDevices

    private val _avgDrain = MutableStateFlow(0f)
    val avgDrain: StateFlow<Float> = _avgDrain

    private val _lastSeen = MutableStateFlow("")
    val lastSeen: StateFlow<String> = _lastSeen

    private var lowBatteryNotified = false
    private var lastHfBattery = -1

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.HEADSET) {
                headsetProxy = proxy as BluetoothHeadset
                refresh()
            }
        }
        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HEADSET) headsetProxy = null
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED,
                BluetoothDevice.ACTION_ACL_DISCONNECTED,
                BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED",
                BluetoothHeadset.ACTION_HF_INDICATORS_VALUE_CHANGED -> {
                    if (intent.action == BluetoothHeadset.ACTION_HF_INDICATORS_VALUE_CHANGED) {
                        val id = intent.getIntExtra(BluetoothHeadset.EXTRA_HF_INDICATORS_IND_ID, -1)
                        if (id == 2) {
                            val value = intent.getIntExtra(BluetoothHeadset.EXTRA_HF_INDICATORS_IND_VALUE, -1)
                            if (value >= 0) {
                                lastHfBattery = value
                                _batteryLevel.value = value
                                _batterySource.value = "HF indicator"
                            }
                        }
                    }
                    refresh()
                }
            }
        }
    }

    init {
        createNotificationChannel()
        adapter?.getProfileProxy(context, profileListener, BluetoothProfile.HEADSET)
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
            addAction(BluetoothHeadset.ACTION_HF_INDICATORS_VALUE_CHANGED)
        }
        context.registerReceiver(receiver, filter)
        loadHistory()
        loadBondedDevices()
        startPeriodicRefresh()
        refresh()
        _lastSeen.value = prefs.getString("last_seen", "") ?: ""
    }

    fun loadBondedDevices() {
        _bondedDevices.value = try {
            adapter?.bondedDevices?.toList() ?: emptyList()
        } catch (_: Exception) { emptyList() }
    }

    private fun loadHistory() {
        val hist = prefs.getStringSet("battery_history", emptySet())?.toList()?.sortedDescending()?.take(30) ?: emptyList()
        _batteryHistory.value = hist
        calculateDrainRate(hist)
    }

    private fun calculateDrainRate(hist: List<String>) {
        if (hist.size < 3) {
            _drainRate.value = 0f
            _avgDrain.value = 0f
            updateRemaining()
            return
        }
        val parsed = hist.mapNotNull { entry ->
            val parts = entry.split(": ")
            if (parts.size >= 2) {
                val timeStr = parts[0]
                val level = parts[1].removeSuffix("%").toIntOrNull()
                if (level != null) {
                    try {
                        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                        val date = fmt.parse(timeStr)
                        Pair(date?.time ?: 0L, level)
                    } catch (_: Exception) { null }
                } else null
            } else null
        }.sortedBy { it.first }.takeLast(12)
        if (parsed.size < 3) {
            _drainRate.value = 0f
            _avgDrain.value = 0f
            updateRemaining()
            return
        }
        var sumX = 0.0
        var sumY = 0.0
        var sumXY = 0.0
        var sumXX = 0.0
        val n = parsed.size
        val baseTime = parsed.first().first
        parsed.forEach { (time, level) ->
            val x = (time - baseTime) / 3600000.0
            val y = level.toDouble()
            sumX += x
            sumY += y
            sumXY += x * y
            sumXX += x * x
        }
        val slope = (n * sumXY - sumX * sumY) / (n * sumXX - sumX * sumX)
        val drain = -slope.toFloat().coerceAtLeast(0f)
        _drainRate.value = if (drain.isFinite()) drain else 0f

        val diffs = parsed.zipWithNext { a, b ->
            val hours = (b.first - a.first) / 3600000.0
            if (hours > 0) (a.second - b.second) / hours else 0.0
        }.filter { it > 0 }
        _avgDrain.value = if (diffs.isNotEmpty()) diffs.average().toFloat() else 0f

        updateRemaining()
    }

    private fun updateRemaining() {
        val bat = _batteryLevel.value
        val drain = if (_drainRate.value > 0.05f) _drainRate.value else _avgDrain.value
        _remainingHours.value = if (bat > 0 && drain > 0.05f) bat / drain else null
        if (bat >= 0) {
            val ancHours = bat / 100f * 40f
            val noAncHours = bat / 100f * 80f
            _officialRemaining.value = "~${String.format("%.1f", ancHours)}u ANC / ~${String.format("%.1f", noAncHours)}u zonder"
        } else {
            _officialRemaining.value = null
        }
    }

    private fun addToHistory(level: Int) {
        if (level < 0) return
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val entry = "$time: $level%"
        val current = prefs.getStringSet("battery_history", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        val recent = current.filter { it.startsWith(time.take(16)) }
        if (recent.isEmpty() || !recent.any { it.endsWith("$level%") }) {
            current.add(entry)
        }
        if (current.size > 50) {
            val sorted = current.sortedDescending()
            current.clear()
            current.addAll(sorted.take(40))
        }
        prefs.edit().putStringSet("battery_history", current).apply()
        loadHistory()
    }

    fun clearHistory() {
        prefs.edit().remove("battery_history").apply()
        _batteryHistory.value = emptyList()
        _drainRate.value = 0f
        _avgDrain.value = 0f
        updateRemaining()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel("tah6519", "TAH6519 Status", NotificationManager.IMPORTANCE_LOW)
            notificationManager.createNotificationChannel(channel)
            val alertChannel = NotificationChannel("tah6519_alert", "TAH6519 Alerts", NotificationManager.IMPORTANCE_DEFAULT)
            notificationManager.createNotificationChannel(alertChannel)
        }
    }

    private fun updateNotification(battery: Int, connected: Boolean, name: String?) {
        val intent = Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP }
        val pending = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val batteryText = if (battery >= 0) "$battery%" else "batterij onbekend"
        val text = if (connected) "${name ?: "TAH6519"} • $batteryText" else "Niet verbonden"
        val notif = NotificationCompat.Builder(context, "tah6519")
            .setSmallIcon(if (battery in 0.._batteryThreshold.value) android.R.drawable.stat_notify_error else android.R.drawable.ic_lock_silent_mode)
            .setContentTitle("Philips TAH6519")
            .setContentText(text)
            .setContentIntent(pending)
            .setOngoing(connected)
            .setOnlyAlertOnce(true)
            .build()
        notificationManager.notify(1, notif)

        val threshold = _batteryThreshold.value
        if (connected && battery in 1 until threshold && !lowBatteryNotified) {
            val alert = NotificationCompat.Builder(context, "tah6519_alert")
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Lage batterij TAH6519")
                .setContentText("Batterij is $battery%. Laad op.")
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            notificationManager.notify(2, alert)
            lowBatteryNotified = true
        } else if (battery >= threshold || !connected) {
            lowBatteryNotified = false
            notificationManager.cancel(2)
        }
    }

    private fun startPeriodicRefresh() {
        viewModelScope.launch {
            while (true) {
                val interval = if (prefs.getBoolean("auto_refresh", true)) 15_000L else 60_000L
                delay(interval)
                refresh()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        try { context.unregisterReceiver(receiver) } catch (_: Exception) {}
        adapter?.closeProfileProxy(BluetoothProfile.HEADSET, headsetProxy)
        notificationManager.cancel(1)
        notificationManager.cancel(2)
    }

    fun refresh() {
        viewModelScope.launch {
            loadBondedDevices()
            val bonded = _bondedDevices.value
            val preferredMac = prefs.getString("preferred_mac", null)
            val device = bonded.firstOrNull { it.address == preferredMac }
                ?: bonded.firstOrNull {
                    it.name?.contains("TAH6519", ignoreCase = true) == true ||
                    it.name?.contains("Philips", ignoreCase = true) == true
                }
            _connectedDevice.value = device
            _deviceAddress.value = device?.address ?: ""
            val connectedViaProxy = headsetProxy?.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED
            val connected = device != null && (connectedViaProxy || isDeviceConnected(device))
            _isConnected.value = connected

            if (connected) {
                val now = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
                _lastSeen.value = now
                prefs.edit().putString("last_seen", now).apply()
            }

            var battery = lastHfBattery
            var source = if (battery >= 0) "HF indicator" else "onbekend"
            if (battery < 0) {
                device?.let {
                    battery = getBatteryLevel(it)
                    if (battery >= 0) source = "reflectie"
                }
            }
            _batterySource.value = source
            if (battery >= 0) {
                _batteryLevel.value = battery
                addToHistory(battery)
            }
            updateRemaining()
            _lastUpdate.value = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            updateNotification(battery, connected, device?.name)
        }
    }

    fun setBatteryThreshold(value: Int) {
        _batteryThreshold.value = value
        prefs.edit().putInt("battery_threshold", value).apply()
        refresh()
    }

    fun setAutoRefresh(enabled: Boolean) {
        prefs.edit().putBoolean("auto_refresh", enabled).apply()
    }

    fun setPreferredMac(mac: String?) {
        prefs.edit().putString("preferred_mac", mac).apply()
        refresh()
    }

    private fun getBatteryLevel(device: BluetoothDevice): Int {
        try {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val level = method.invoke(device) as? Int
            if (level != null && level >= 0) return level
        } catch (_: Exception) {}
        return -1
    }

    private fun isDeviceConnected(device: BluetoothDevice): Boolean {
        return try {
            val method = device.javaClass.getMethod("isConnected")
            method.invoke(device) as? Boolean ?: false
        } catch (_: Exception) { false }
    }
}

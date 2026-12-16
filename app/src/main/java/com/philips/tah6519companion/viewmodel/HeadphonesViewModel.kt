package com.philips.tah6519companion.viewmodel

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

data class BatterySample(val timestamp: Long, val level: Int)

data class BatteryInfo(
    val level: Int = -1,
    val isConnected: Boolean = false,
    val deviceName: String = "",
    val mac: String = "",
    val source: String = "none",
    val remainingHours: Float? = null,
    val drainPerHour: Float? = null
)

class HeadphonesViewModel(private val context: Context) : ViewModel() {

    private val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
    private val historyPrefs = context.getSharedPreferences("battery_history", Context.MODE_PRIVATE)

    private val _battery = MutableStateFlow(BatteryInfo())
    val battery: StateFlow<BatteryInfo> = _battery.asStateFlow()

    private val _history = MutableStateFlow<List<BatterySample>>(emptyList())
    val history: StateFlow<List<BatterySample>> = _history.asStateFlow()

    private val _batteryThreshold = MutableStateFlow(prefs.getInt("battery_threshold", 20))
    val batteryThreshold: StateFlow<Int> = _batteryThreshold.asStateFlow()

    private val _bondedDevices = MutableStateFlow<List<BluetoothDevice>>(emptyList())
    val bondedDevices: StateFlow<List<BluetoothDevice>> = _bondedDevices.asStateFlow()

    private var autoRefresh = prefs.getBoolean("auto_refresh", true)
    private var refreshJob: Job? = null
    private var headsetProxy: BluetoothHeadset? = null

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED,
                BluetoothDevice.ACTION_ACL_DISCONNECTED,
                BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED -> refresh()
            }
        }
    }

    init {
        loadHistory()
        refreshBonded()
        registerReceivers()
        connectHeadsetProfile()
        if (autoRefresh) startAutoRefresh()
        refresh()
    }

    fun setBatteryThreshold(value: Int) {
        _batteryThreshold.value = value.coerceIn(5, 50)
        prefs.edit().putInt("battery_threshold", _batteryThreshold.value).apply()
    }

    fun setAutoRefresh(enabled: Boolean) {
        autoRefresh = enabled
        prefs.edit().putBoolean("auto_refresh", enabled).apply()
        if (enabled) startAutoRefresh() else refreshJob?.cancel()
    }

    fun setPreferredMac(mac: String?) {
        prefs.edit().putString("preferred_mac", mac).apply()
        refresh()
    }

    fun exportHistoryCsv(): String {
        val sb = StringBuilder("timestamp,level\n")
        _history.value.forEach { sb.append("${it.timestamp},${it.level}\n") }
        return sb.toString()
    }

    fun refresh() {
        viewModelScope.launch {
            val preferred = prefs.getString("preferred_mac", null)
            val adapter = BluetoothAdapter.getDefaultAdapter() ?: run {
                _battery.value = BatteryInfo()
                return@launch
            }
            if (!adapter.isEnabled) {
                _battery.value = BatteryInfo()
                return@launch
            }

            val devices = adapter.bondedDevices?.toList().orEmpty()
            _bondedDevices.value = devices

            val target = when {
                preferred != null -> devices.firstOrNull { it.address.equals(preferred, true) }
                else -> devices.firstOrNull { nameLooksLikeTah(it.name) }
                    ?: devices.firstOrNull()
            }

            if (target == null) {
                _battery.value = BatteryInfo()
                return@launch
            }

            val connected = isDeviceConnected(target)
            var level = -1
            var source = "none"

            // Prefer HFP battery indicator
            headsetProxy?.let { hs ->
                try {
                    val method = hs.javaClass.getMethod("getBatteryUsageHint", BluetoothDevice::class.java)
                    val hint = method.invoke(hs, target) as? Int
                    if (hint != null && hint in 0..100) {
                        level = hint
                        source = "HFP"
                    }
                } catch (_: Exception) {}
            }

            // Reflection fallback on device
            if (level < 0) {
                level = readBatteryViaReflection(target)
                if (level >= 0) source = "reflection"
            }

            // Last resort: Android battery intent (rarely useful for BT)
            if (level < 0) {
                val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                val sticky = context.registerReceiver(null, filter)
                val pct = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                if (pct in 0..100 && connected) {
                    level = pct
                    source = "system"
                }
            }

            val (drain, remaining) = estimateDrainAndRemaining(level)
            _battery.value = BatteryInfo(
                level = level,
                isConnected = connected,
                deviceName = target.name ?: "Philips TAH6519",
                mac = target.address,
                source = source,
                remainingHours = remaining,
                drainPerHour = drain
            )

            if (level in 0..100) {
                recordSample(level)
            }
        }
    }

    private fun nameLooksLikeTah(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        val n = name.lowercase()
        return n.contains("tah6519") || n.contains("philips") || n.contains("tah")
    }

    private fun isDeviceConnected(device: BluetoothDevice): Boolean {
        return try {
            val m = device.javaClass.getMethod("isConnected")
            m.invoke(device) as? Boolean ?: false
        } catch (_: Exception) {
            headsetProxy?.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED
        }
    }

    private fun readBatteryViaReflection(device: BluetoothDevice): Int {
        return try {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val v = method.invoke(device) as? Int ?: -1
            if (v in 0..100) v else -1
        } catch (_: Exception) {
            -1
        }
    }

    private fun recordSample(level: Int) {
        val now = System.currentTimeMillis()
        val list = _history.value.toMutableList()
        val last = list.lastOrNull()
        if (last != null && abs(now - last.timestamp) < 30_000 && last.level == level) return
        list.add(BatterySample(now, level))
        // Keep last ~48h or 200 samples
        while (list.size > 200) list.removeAt(0)
        _history.value = list
        persistHistory(list)
    }

    private fun estimateDrainAndRemaining(currentLevel: Int): Pair<Float?, Float?> {
        if (currentLevel !in 0..100) return null to null
        val samples = _history.value.filter { it.level in 0..100 }
        if (samples.size < 3) {
            // Official estimates: ~40h ANC / ~80h without → mid ~60h
            val estHours = 60f * (currentLevel / 100f)
            return null to estHours
        }
        // Simple linear regression on recent samples (last 6h)
        val cutoff = System.currentTimeMillis() - 6 * 3600_000L
        val recent = samples.filter { it.timestamp >= cutoff }.ifEmpty { samples.takeLast(20) }
        if (recent.size < 2) return null to (60f * currentLevel / 100f)

        val n = recent.size.toFloat()
        val xs = recent.map { (it.timestamp - recent.first().timestamp) / 3_600_000.0 } // hours
        val ys = recent.map { it.level.toDouble() }
        val sumX = xs.sum()
        val sumY = ys.sum()
        val sumXY = xs.zip(ys).sumOf { it.first * it.second }
        val sumX2 = xs.sumOf { it * it }
        val denom = n * sumX2 - sumX * sumX
        if (abs(denom) < 1e-6) return null to (60f * currentLevel / 100f)

        val slope = ((n * sumXY - sumX * sumY) / denom).toFloat() // % per hour (negative = drain)
        val drain = if (slope < 0) -slope else null
        val remaining = if (drain != null && drain > 0.05f) currentLevel / drain else 60f * currentLevel / 100f
        return drain to remaining.coerceAtLeast(0f)
    }

    private fun loadHistory() {
        val raw = historyPrefs.getString("samples", null) ?: return
        val list = raw.split(";").mapNotNull { part ->
            val bits = part.split(",")
            if (bits.size == 2) {
                val t = bits[0].toLongOrNull() ?: return@mapNotNull null
                val l = bits[1].toIntOrNull() ?: return@mapNotNull null
                BatterySample(t, l)
            } else null
        }
        _history.value = list
    }

    private fun persistHistory(list: List<BatterySample>) {
        val raw = list.joinToString(";") { "${it.timestamp},${it.level}" }
        historyPrefs.edit().putString("samples", raw).apply()
    }

    private fun refreshBonded() {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return
        _bondedDevices.value = adapter.bondedDevices?.toList().orEmpty()
    }

    private fun registerReceivers() {
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
        }
        try {
            context.registerReceiver(btReceiver, filter)
        } catch (_: Exception) {}
    }

    private fun connectHeadsetProfile() {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return
        adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
                if (profile == BluetoothProfile.HEADSET) {
                    headsetProxy = proxy as? BluetoothHeadset
                    refresh()
                }
            }
            override fun onServiceDisconnected(profile: Int) {
                if (profile == BluetoothProfile.HEADSET) headsetProxy = null
            }
        }, BluetoothProfile.HEADSET)
    }

    private fun startAutoRefresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            while (isActive) {
                delay(15_000)
                refresh()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        refreshJob?.cancel()
        try { context.unregisterReceiver(btReceiver) } catch (_: Exception) {}
        val adapter = BluetoothAdapter.getDefaultAdapter()
        headsetProxy?.let { adapter?.closeProfileProxy(BluetoothProfile.HEADSET, it) }
    }
}

package com.aeropad.console.viewmodel

import android.content.Context
import android.os.BatteryManager
import android.os.PowerManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeropad.console.domain.ConnectionHealthTracker
import com.aeropad.console.domain.SettingsStore
import com.aeropad.console.domain.usecase.SendHidActionUseCase
import com.aeropad.console.domain.HidRuntime
import com.aeropad.console.model.GamepadSnapshot
import com.aeropad.console.model.HidAction
import com.aeropad.console.model.HidConnectionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ADV SECTION 5 — Connection Health dashboard driver.
 *
 * ALL surfaced numbers are real:
 *  - report counters / send durations: measured in HidEngine around the
 *    actual sendReport() framework call,
 *  - battery level/current: BatteryManager (hardware fuel gauge),
 *  - battery saver: PowerManager.isPowerSaveMode,
 *  - reconnect status: HidEngine's real backoff state.
 * What Android does NOT provide (host round-trip time, RSSI on a HID
 * Device-role link) is labeled as unavailable in the UI — never invented.
 */

class ConnectionHealthViewModel constructor(
    context: Context,
    private val engine: HidRuntime,
    private val sendAction: SendHidActionUseCase,
    settingsStore: SettingsStore,
    private val historyStore: com.aeropad.console.data.history.ConnectionHistoryStore
) : ViewModel() {

    private val appContext: Context = context.applicationContext ?: context

    val connection: StateFlow<HidConnectionState> = engine.state

    val reconnectStatus: StateFlow<Pair<Int, Int>?> = engine.reconnectStatus

    /** AEROPAD v1.0 #39 — real next-retry timestamp for countdown UI. */
    val reconnectNextAtMs: StateFlow<Long?> = engine.reconnectNextAtMs

    // AEROPAD v1.0 #41 — real past sessions (refreshed on screen open).
    private val _history = MutableStateFlow<List<com.aeropad.console.data.history.ConnectionSession>>(emptyList())
    val history: StateFlow<List<com.aeropad.console.data.history.ConnectionSession>> = _history.asStateFlow()
    fun refreshHistory() { viewModelScope.launch { _history.value = withContext(Dispatchers.IO) { historyStore.all() } } }

    private val _snapshot = MutableStateFlow(engine.health.snapshot())
    val snapshot: StateFlow<ConnectionHealthTracker.Snapshot> = _snapshot.asStateFlow()

    private val _batterySaver = MutableStateFlow(false)
    val batterySaver: StateFlow<Boolean> = _batterySaver.asStateFlow()

    /** (levelPercent, currentMicroAmps?) — both from BatteryManager. */
    private val _battery = MutableStateFlow<Pair<Int, Int?>>(-1 to null)
    private val permission = com.aeropad.console.permission.PermissionManager(appContext)
    val battery: StateFlow<Pair<Int, Int?>> = _battery.asStateFlow()

    /** F1 — Setup Doctor report, recomputed whenever any input moves. */
    val setupReport: StateFlow<com.aeropad.console.domain.SetupDoctor.Report> =
        combine(
            connection,
            _snapshot,
            _batterySaver,
            _battery,
            reconnectNextAtMs
        ) { conn, snap, saver, battery, nextRetry ->
            com.aeropad.console.domain.SetupDoctor.diagnose(
                com.aeropad.console.domain.SetupDoctor.SetupInputs(
                    bluetoothOn = runCatching {
                        (appContext.getSystemService(Context.BLUETOOTH_SERVICE)
                            as? android.bluetooth.BluetoothManager)?.adapter?.isEnabled
                    }.getOrNull() ?: (conn !is HidConnectionState.BluetoothDisabled),
                    permissionsGranted = permission.hasAllBluetoothPermissions(),
                    hidUnsupportedReason = (conn as? HidConnectionState.HidUnsupported)?.reason,
                    errorMessage = (conn as? HidConnectionState.Error)?.message,
                    connected = conn is HidConnectionState.Connected,
                    hostName = (conn as? HidConnectionState.Connected)?.device?.name,
                    batterySaverOn = saver,
                    batteryPercent = battery.first.takeIf { it in 0..100 },
                    sendFailures = snap.totalFailed,
                    sendTotal = snap.totalSent,
                    recentMaxSendUs = snap.recentMaxSendUs,
                    rssiDbm = snap.rssiDbm,
                    disconnects = snap.disconnects,
                    extendedDescriptor = runCatching { engine.isExtendedDescriptorActive() }
                        .getOrDefault(false),
                    reconnecting = nextRetry != null,
                    reconnectAttempts = engine.reconnectStatus.value?.first,
                    reconnectNextInSeconds = nextRetry?.let { at ->
                        ((at - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
                    }
                )
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            com.aeropad.console.domain.SetupDoctor.diagnose(
                com.aeropad.console.domain.SetupDoctor.SetupInputs()
            )
        )

    /**
     * F1 — fire the system screen that fixes a doctor finding. Every target is
     * a real Settings intent; nothing is faked, and failures are swallowed so a
     * ROM without the activity can't crash us.
     */
    fun applyFix(fix: com.aeropad.console.domain.SetupDoctor.Fix) {
        val intent = when (fix) {
            com.aeropad.console.domain.SetupDoctor.Fix.BLUETOOTH ->
                android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
            com.aeropad.console.domain.SetupDoctor.Fix.BATTERY ->
                android.content.Intent(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS)
            com.aeropad.console.domain.SetupDoctor.Fix.PERMISSIONS,
            com.aeropad.console.domain.SetupDoctor.Fix.APP_SETTINGS ->
                android.content.Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", appContext.packageName, null)
                )
            com.aeropad.console.domain.SetupDoctor.Fix.RECONNECT -> {
                engine.retryNow()
                return
            }
            com.aeropad.console.domain.SetupDoctor.Fix.NONE -> return
        }
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appContext.startActivity(intent) }
    }

    val appSettings = settingsStore.appSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.aeropad.console.model.AppSettings())

    init {
        // A back-stack ViewModel or the app-wide connection observer alone
        // must not keep sampling counters and calling battery binder APIs.
        viewModelScope.launch(Dispatchers.Default) {
            combine(_snapshot.subscriptionCount,_battery.subscriptionCount,_batterySaver.subscriptionCount) { a,b,c -> a+b+c>0 }
                .distinctUntilChanged().collectLatest { visible ->
                    if(visible) while(true) {
                        _snapshot.value=engine.health.snapshot()
                        readBattery()
                        delay(1000)
                    }
                }
        }
    }

    private fun readBattery() {
        runCatching {
            val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            _batterySaver.value = pm?.isPowerSaveMode == true
            val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: -1
            // CURRENT_NOW: microamps; negative = discharging on most devices.
            val current = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
                ?.takeIf { it != Int.MIN_VALUE && it != 0 }
            _battery.value = level to current
        }
    }

    // ------------------------------------------------------------------
    // Diagnostic test: sends a burst of REAL neutral gamepad reports and
    // reports the measured stats for exactly that burst.
    // ------------------------------------------------------------------

    data class DiagnosticResult(
        val sent: Int,
        val failed: Int,
        val meanUs: Long,
        val maxUs: Long,
        val totalMs: Long,
        val complete:Boolean
    )

    private val _diagnostic = MutableStateFlow<DiagnosticResult?>(null)
    val diagnostic: StateFlow<DiagnosticResult?> = _diagnostic.asStateFlow()

    private val _diagRunning = MutableStateFlow(false)
    val diagRunning: StateFlow<Boolean> = _diagRunning.asStateFlow()

    private var checkJob:kotlinx.coroutines.Job?=null
    fun runDiagnostic() {
        if (_diagRunning.value || !connection.value.isConnected) return
        _diagRunning.value=true;_diagnostic.value=null
        checkJob=viewModelScope.launch {
            try {
                val d=engine.diagnosticBurst()
                _diagnostic.value=if(d==null) DiagnosticResult(0,0,0,0,0,false) else DiagnosticResult(d.attempted,d.failed,d.meanUs,d.maxUs,d.elapsedMs,d.complete)
            } finally { _diagRunning.value=false }
        }
    }
    fun stopDiagnostic() { checkJob?.cancel() }

    /** Export a plain-text diagnostic log (real values only). */
    fun buildDiagnosticLog(): String {
        val s = _snapshot.value
        val conn = connection.value
        val diag = _diagnostic.value
        return buildString {
            appendLine("AeroPad Remote — diagnostic log")
            appendLine("generated: ${java.util.Date()}")
            appendLine("connection: ${conn::class.simpleName}" +
                ((conn as? HidConnectionState.Connected)?.device?.let { "  host=${it.name} (${it.address})" } ?: ""))
            appendLine("session: ${s.sessionMs / 1000}s, disconnects=${s.disconnects}")
            appendLine("reports: sent=${s.totalSent} failed=${s.totalFailed} rate=${s.reportsPerSecond}/s")
            appendLine("send-time (BluetoothHidDevice.sendReport, measured): mean=${s.recentMeanSendUs}µs max=${s.recentMaxSendUs}µs (last 5s)")
            appendLine("rssi: ${s.rssiDbm?.let { "$it dBm" } ?: "not exposed by platform for HID-device role"}")
            appendLine("battery: " + (_battery.value.first.takeIf { it in 0..100 }?.let { "$it%" } ?: "not available") +
                (_battery.value.second?.let { ", current=${it / 1000}mA" } ?: "") +
                if (_batterySaver.value) ", BATTERY SAVER ON" else "")
            diag?.let {
                appendLine("last diagnostic burst: attempted=${it.sent} failed=${it.failed} mean=${it.meanUs}µs max=${it.maxUs}µs over ${it.totalMs}ms; complete=${it.complete}")
            }
            appendLine("recent state transitions:")
            engine.recentStateTransitions().forEach { appendLine("  $it") }
            appendLine()
            appendLine("history (per second: sent/failed/mean µs):")
            s.history.takeLast(60).forEach { b ->
                appendLine("  t${b.epochSecond % 100000}: ${b.sent}/${b.failed}/${b.meanSendUs}")
            }
        }
    }

    private val _exportPayload = MutableStateFlow<Pair<String, String>?>(null)
    val exportPayload: StateFlow<Pair<String, String>?> = _exportPayload.asStateFlow()
    fun requestExport() {
        _exportPayload.value = "aeropad-diagnostics.txt" to buildDiagnosticLog()
    }
    fun consumeExport() { _exportPayload.value = null }
}

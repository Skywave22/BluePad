package com.aeropad.console.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeropad.console.domain.NearbyScanner
import com.aeropad.console.domain.PermissionChecker
import com.aeropad.console.domain.usecase.ConnectDeviceUseCase
import com.aeropad.console.domain.usecase.DisconnectDeviceUseCase
import com.aeropad.console.domain.usecase.GetBondedDevicesUseCase
import com.aeropad.console.domain.usecase.ObserveConnectionUseCase
import com.aeropad.console.domain.usecase.StartHidEngineUseCase
import com.aeropad.console.model.HidConnectionState
import com.aeropad.console.model.RemoteDevice
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.aeropad.console.diagnostics.Timber

/**
 * Drives Permission, Connection, and Devices screens.
 *
 * All dependencies are interfaces/UseCases — unit tests inject fakes.
 */

class ConnectionViewModel constructor(
    observeConnection: ObserveConnectionUseCase,
    private val startEngine: StartHidEngineUseCase,
    private val connectDevice: ConnectDeviceUseCase,
    private val disconnectDevice: DisconnectDeviceUseCase,
    private val getBondedDevices: GetBondedDevicesUseCase,
    /** Round 10 — retry affordance for a link that dropped. */
    private val hidController: com.aeropad.console.domain.HidController,
    private val permissionChecker: PermissionChecker,
    private val scanner: NearbyScanner,
    // V2 M4 deferred-item — save bonded hosts as quick-switch profiles.
    private val hostStore: com.aeropad.console.data.hosts.HostProfiles
) : ViewModel() {

    /** V2 M4 — saved-host addresses (for the ☆/★ toggle on device rows). */
    val savedHostAddresses: StateFlow<Set<String>> =
        hostStore.profiles
            .map { list ->
                list.filter { it.transport == com.aeropad.console.data.hosts.HostProfile.TRANSPORT_BT }
                    .map { it.address }.toSet()
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Toggle a bonded device as a saved quick-switch host. */
    fun toggleSavedHost(device: RemoteDevice) {
        val existing = hostStore.profiles.value.firstOrNull {
            it.transport == com.aeropad.console.data.hosts.HostProfile.TRANSPORT_BT &&
                it.address == device.address
        }
        if (existing != null) hostStore.remove(existing.id)
        else hostStore.saveBt(label = device.name, mac = device.address)
    }

    companion object {
        private const val SCAN_DURATION_MS = 15_000L
    }

    /** Connection state straight from the engine (sealed class). */
    val connectionState: StateFlow<HidConnectionState> = observeConnection()
        .stateIn(viewModelScope, SharingStarted.Eagerly, HidConnectionState.Idle)

    /**
     * B3 — one-tap diagnostics for the share sheet: live engine burst
     * measurements, recent state transitions and device/app context.
     * Safe when the platform has no HID runtime (static report only).
     */
    suspend fun collectDiagnostics(): String {
        val runtime = hidController as? com.aeropad.console.domain.HidRuntime
        val burst = runCatching { runtime?.diagnosticBurst() }.getOrNull()
        val transitions = runCatching { runtime?.recentStateTransitions() ?: emptyList() }.getOrDefault(emptyList())
        return com.aeropad.console.domain.DiagnosticsReport.build(
            state = connectionState.value,
            extended = runtime?.isExtendedDescriptorActive() ?: false,
            burst = burst,
            transitions = transitions,
            descriptorMode = runtime?.activeDescriptorMode(),
            bootProtocol = runtime?.isBootProtocolActive() ?: false
        )
    }

    private val _lastPaired=MutableStateFlow<RemoteDevice?>(null)
    val lastPaired=_lastPaired.asStateFlow()
    fun forgetRecent(){_lastPaired.value=null;hidController.forgetReconnectShortcut()}

    private val _bondedDevices = MutableStateFlow<List<RemoteDevice>>(emptyList())
    val bondedDevices: StateFlow<List<RemoteDevice>> = _bondedDevices.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<RemoteDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<RemoteDevice>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _permissionsGranted = MutableStateFlow(permissionChecker.hasAllBluetoothPermissions())
    val permissionsGranted: StateFlow<Boolean> = _permissionsGranted.asStateFlow()

    private val _scanError = MutableStateFlow<String?>(null)
    val scanError = _scanError.asStateFlow()
    private var scanJob: Job? = null
    private var scanTimeoutJob: Job? = null
    /** Generation counter: a stale auto-stop can never kill a newer scan. */
    private var scanGeneration = 0

    // ------------------------------------------------------------------

    /** Called by the permission screen after the system dialog returns. */
    fun onPermissionsResult() {
        val granted = permissionChecker.hasAllBluetoothPermissions()
        _permissionsGranted.value = granted
        if (granted) {
            startEngine()
            refreshBondedDevices()
        }
    }

    /** Permissions the UI launcher should request. */
    fun permissionsToRequest(): List<String> = permissionChecker.missingPermissions()

    /** Boot engine + load devices (call when entering the connection flow). */
    fun initialize() {
        if (permissionChecker.hasAllBluetoothPermissions()) {
            _permissionsGranted.value = true
            startEngine()
            refreshBondedDevices()
        } else {
            _permissionsGranted.value = false
            refreshJob?.cancel();_lastPaired.value=null;_bondedDevices.value=emptyList();_discoveredDevices.value=emptyList();stopScan()
        }
    }

    private var refreshJob:Job?=null
    fun refreshBondedDevices() {
        refreshJob?.cancel()
        refreshJob=viewModelScope.launch {
            val (list,address)=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){getBondedDevices().distinctBy {it.address}.sortedBy {it.name.lowercase(java.util.Locale.ROOT)} to hidController.lastPairedAddress()}
            _bondedDevices.value=list;_lastPaired.value=list.firstOrNull{it.address.equals(address,true)}
        }
    }

    fun connect(address: String) {
        if(_isScanning.value)stopScan()
        connectDevice(address)
    }

    /**
     * Round 10 — "try again now". Clears backoff and starts a fast-phase attempt
     * against the remembered host, which is what people expect when they walk
     * back to a PC that went to sleep.
     */
    fun retryNow() {
        runCatching { hidController.retryNow() }
    }

    fun disconnect() {
        disconnectDevice()
    }

    /** Runs a time-boxed discovery scan; results accumulate without duplicates. */
    fun startScan() {
        if (_isScanning.value) return
        _discoveredDevices.value = emptyList()
        _scanError.value = null
        _isScanning.value = true
        val generation = ++scanGeneration
        scanJob = scanner.scan()
            .onEach { device ->
                val current = _discoveredDevices.value
                if (current.none { it.address == device.address }) {
                    _discoveredDevices.value = current + device
                }
            }
            .catch { _scanError.value = "Could not scan. Check Bluetooth and Nearby devices access, then try again."; Timber.w(it, "scan flow error") }
            .onCompletion { if (generation == scanGeneration) _isScanning.value = false }
            .launchIn(viewModelScope)
        // Auto-stop after the scan window. Generation check prevents a stale
        // timer (from a previous scan) cancelling a scan the user restarted.
        scanTimeoutJob = viewModelScope.launch {
            delay(SCAN_DURATION_MS)
            if (generation == scanGeneration) stopScan()
        }
    }

    fun stopScan() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        scanJob?.cancel()
        scanJob = null
        _isScanning.value = false
    }

    override fun onCleared() {
        stopScan()
        super.onCleared()
    }
}

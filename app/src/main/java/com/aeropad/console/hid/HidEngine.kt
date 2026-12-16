package com.aeropad.console.hid

import androidx.core.content.edit
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import com.aeropad.console.model.GamepadSnapshot
import com.aeropad.console.model.HidAction
import com.aeropad.console.model.HidConnectionState
import com.aeropad.console.model.MouseButton
import com.aeropad.console.model.PowerProfile
import com.aeropad.console.model.RemoteDevice
import com.aeropad.console.permission.PermissionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.aeropad.console.diagnostics.Timber
import java.util.concurrent.Executors

/**
 * The heart of AeroPad: registers this phone as a Bluetooth HID Device
 * (keyboard + mouse + consumer + system + gamepad in one descriptor) and
 * sends input reports to the connected host.
 *
 * Crash-safety rules enforced here:
 *  - EVERY framework call is wrapped (SecurityException, IllegalState, remote errors).
 *  - Disconnects NEVER throw into UI; they only move the state machine.
 *  - Reports are serialized on a single-thread dispatcher (low latency, ordered).
 *  - Auto-reconnect with capped exponential backoff after unexpected drops.
 *
 * State is exposed as StateFlow<HidConnectionState> (sealed class) — the
 * only thing UI layers ever observe.
 */

@SuppressLint("MissingPermission") // guarded manually via PermissionManager before every call
class HidEngine constructor(
    private val context: Context,
    private val permissionManager: PermissionManager,
    // AEROPAD v1.0 #41 — real session history log.
    private val history: com.aeropad.console.data.history.ConnectionHistoryStore,
    // Round 9 — descriptor mode (legacy = stable 3.3.0 wire format).
    private val settingsStore: com.aeropad.console.domain.SettingsStore
) : com.aeropad.console.domain.HidRuntime {

    private companion object {
        const val SDP_NAME = "AeroPad"
        const val SDP_DESCRIPTION = "Keyboard, mouse, media and gamepad remote"
        const val SDP_PROVIDER = "AeroPad"
        /** HID subclass: 0xC0 = combo keyboard+pointing device. */
        const val SUBCLASS_COMBO: Byte = 0xC0.toByte()
        const val KEY_TAP_DELAY_MS = 8L
        /** Kept for the status UI (attempt N of M in the fast phase). */
        const val RECONNECT_MAX_ATTEMPTS = 4
        /** How long to wait for the stack to answer a connect attempt. */
        const val CONNECT_RESULT_WAIT_MS = 3_000L
        const val RECONNECT_BASE_DELAY_MS = 1000L
        /** Round 6: "Connecting…" can never hang forever anymore. */
        const val CONNECT_TIMEOUT_MS = 15_000L
        // Round 8 — anti-flap: detect connect/drop ping-pong and break it.
        const val CONNECT_DEBOUNCE_MS = 3_000L
        const val STABLE_LINK_MS = 5_000L
        const val MAX_FLAPS = 3
        /** Round 10 — gentle idle keep-alive so power-hungry host stacks
         *  (notably some Android HID hosts) never see a "silent" link. */
        const val KEEPALIVE_MS = 4_000L
    }

    // Single-thread executor keeps report order deterministic and latency low.
    // V2 PART A — RT-input thread: raised to URGENT_AUDIO (highest priority
    // Android grants unrooted apps; true SCHED_FIFO needs root — flagged).
    @Volatile private var worker:Thread?=null
    private val hidExecutor = Executors.newSingleThreadExecutor { r ->
        Thread({
            worker=Thread.currentThread()
            runCatching {
                android.os.Process.setThreadPriority(
                    android.os.Process.THREAD_PRIORITY_URGENT_AUDIO
                )
            }
            r.run()
        }, "AeroPad-HID").apply { priority = Thread.MAX_PRIORITY }
    }
    private val hidDispatcher = hidExecutor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + hidDispatcher)

    private val bluetoothAdapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private var hidDevice: BluetoothHidDevice? = null
    @Volatile private var connectedDevice: BluetoothDevice? = null
    @Volatile private var inputSession = Any()
    private val keyboardLane = Mutex()
    private val consumerLane = Mutex()
    private val clickLane = Mutex()
    @Volatile private var heldBoard = HidAction.KeyboardFrame()
    private var macroBoard = HidAction.KeyboardFrame()
    @Volatile private var keyboardLeds: Byte = 0
    private val attempt=com.aeropad.console.domain.HostAttempt(android.os.SystemClock::elapsedRealtime)
    private val lastLink by lazy { context.getSharedPreferences("aeropad_last_link",Context.MODE_PRIVATE) }
    private var retryTarget:BluetoothDevice?=null
    private var bootWatchdog:kotlinx.coroutines.Job?=null
    private var pendingRegistration=false
    private var proxyRound=0L
    private var registrationRound=0L
    private var wantExtended=false
    private var switchingDescriptor=false
    private var restJob:kotlinx.coroutines.Job?=null
    private fun onWorker(block:()->Unit){if(Thread.currentThread()===worker)block() else scope.launch {block()} }
    private var pendingConnect: BluetoothDevice? = null
    private var appRegistered = false
    private var proxyRequested = false
    @Volatile private var userInitiatedDisconnect = false
    private var reconnectAttempts = 0
    /** Round 10 — never-give-up reconnect (see ReconnectPolicy). */
    private val reconnectPolicy = com.aeropad.console.domain.ReconnectPolicy()
    private val flapGuard = com.aeropad.console.domain.FlapGuard()
    private var reconnectJob: kotlinx.coroutines.Job? = null
    private var lastHostDevice: BluetoothDevice? = null
    // Round 6 — lifecycle resilience: adapter on/off recovery + connect watchdog.
    private var stopped = false
    private var btReceiverRegistered = false
    private var connectWatchdog: kotlinx.coroutines.Job? = null
    private var connectingSinceMs = 0L
    private var connectedAtMs = 0L
    private var flapCount = 0
    private var extendedReports = false
    private var keepAlive: kotlinx.coroutines.Job? = null
    // C1 / C2 / M7 / A1 — single authoritative mouse button mask.
    private val mouseButtons = MouseButtonTracker()
    // L2 — configurable key tap delay (default 12ms; adjustable for TVs/BIOS).
    private var keyTapDelayMs: Long = 12L
    // A12 — power profile adjusts idle keep-alive cadence.
    private var keepAliveIntervalMs: Long = KEEPALIVE_MS
    // A6 — last 20 state transitions for diagnostics export.
    private val transitionLog = ArrayDeque<String>()

    init {
        scope.launch {
            settingsStore.appSettings.collect { a ->
                val changed = a.extendedReports != wantExtended
                wantExtended = a.extendedReports
                keepAliveIntervalMs = when (a.powerProfile) {
                    PowerProfile.PERFORMANCE -> 3_000L
                    PowerProfile.BALANCED -> 4_000L
                    PowerProfile.BATTERY_SAVER -> 8_000L
                }
                if (changed && appRegistered && !switchingDescriptor) changeDescriptor()
            }
        }
        scope.launch {
            settingsStore.keyboardSettings.collect { k ->
                keyTapDelayMs = k.sanitized().keyTapDelayMs.toLong()
            }
        }
    }

    private val _state = MutableStateFlow<HidConnectionState>(HidConnectionState.Idle)
    override val state: StateFlow<HidConnectionState> = _state.asStateFlow()

    private fun updateState(next: HidConnectionState) {
        if (_state.value != next) {
            val label = when (next) {
                is HidConnectionState.Connected -> "Connected(${next.device.name})"
                is HidConnectionState.Connecting -> "Connecting(${next.device.name})"
                is HidConnectionState.HidUnsupported -> "HidUnsupported(${next.reason})"
                is HidConnectionState.Error -> "Error(${next.message})"
                else -> next::class.simpleName ?: "Unknown"
            }
            synchronized(transitionLog) {
                transitionLog.addLast("${System.currentTimeMillis() % 100000}ms: $label")
                while (transitionLog.size > 20) transitionLog.removeFirst()
            }
        }
        _state.value = next
    }

    /** A6 — recent state transitions for diagnostics export. */
    override fun recentStateTransitions(): List<String> = synchronized(transitionLog) { transitionLog.toList() }

    /** A6 — whether the extended HID descriptor is currently active. */
    override fun isExtendedDescriptorActive(): Boolean = extendedReports

    /** ADV S5 — real measured connection-health metrics (public read). */
    override val health = com.aeropad.console.domain.ConnectionHealthTracker()

    /** ADV S5 — reconnect status for the dashboard (attempt#, max). */
    private val _reconnectStatus = MutableStateFlow<Pair<Int, Int>?>(null)
    override val reconnectStatus: StateFlow<Pair<Int, Int>?> = _reconnectStatus.asStateFlow()

    /** AEROPAD v1.0 #39 — epoch ms of the next retry (real backoff timer). */
    private val _reconnectNextAtMs = MutableStateFlow<Long?>(null)
    override val reconnectNextAtMs: StateFlow<Long?> = _reconnectNextAtMs.asStateFlow()

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    /**
     * Boots the engine: checks permissions/adapter, obtains the HID_DEVICE
     * proxy and registers our combined HID app. Safe to call repeatedly.
     */
    override fun start() = onWorker { startEngine() }

    private fun startEngine() {
        stopped = false
        ensureBtStateReceiver()
        when {
            !permissionManager.hasAllBluetoothPermissions() -> {
                updateState(HidConnectionState.PermissionMissing)
                Timber.w("HidEngine.start: missing Bluetooth permissions")
                return
            }
            bluetoothAdapter == null -> {
                updateState(HidConnectionState.HidUnsupported("This device has no Bluetooth adapter."))
                return
            }
            !safeIsEnabled() -> {
                updateState(HidConnectionState.BluetoothDisabled)
                return
            }
        }
        if (hidDevice != null && appRegistered) {
            Timber.d("HidEngine.start: already registered")
            return
        }
        if (proxyRequested || pendingRegistration || switchingDescriptor) return
        if(hidDevice!=null){registerApp();return}
        updateState(HidConnectionState.Initializing)
        proxyRequested = try {
            bluetoothAdapter?.getProfileProxy(context, serviceListener(++proxyRound), BluetoothProfile.HID_DEVICE) == true
        } catch (t: Throwable) {
            Timber.e(t, "getProfileProxy failed")
            false
        }
        if (!proxyRequested) {
            updateState(HidConnectionState.HidUnsupported("Android refused the HID Device profile on this phone."))
        } else armBootTimeout()
    }

    private fun armBootTimeout(){
        bootWatchdog?.cancel()
        bootWatchdog=scope.launch {
            delay(12_000L)
            if(stopped || !(proxyRequested || pendingRegistration || switchingDescriptor))return@launch
            proxyRound++;registrationRound++;proxyRequested=false;pendingRegistration=false;switchingDescriptor=false;appRegistered=false
            val old=hidDevice;hidDevice=null
            if(old!=null){runCatching {old.unregisterApp()};runCatching {bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE,old)}}
            updateState(HidConnectionState.Error("Bluetooth setup timed out. Keep Bluetooth on and tap Try again."))
        }
    }

    /** Fully tears down registration + proxy. Called from service shutdown. */
    override fun stop() = onWorker { stopEngine() }
    private fun stopEngine() {
        stopped = true
        bootWatchdog?.cancel();restJob?.cancel();pendingRegistration=false;switchingDescriptor=false
        proxyRound++;registrationRound++;attempt.clear();retryTarget=null
        _reconnectStatus.value=null;_reconnectNextAtMs.value=null
        if(connectedDevice!=null)history.onDisconnected("BLUETOOTH","session ended")
        userInitiatedDisconnect = true
        reconnectJob?.cancel()
        reconnectJob = null
        connectWatchdog?.cancel()
        keepAlive?.cancel()
        resetInputs()
        if (btReceiverRegistered) {
            runCatching { context.unregisterReceiver(btStateReceiver) }
                .onFailure { Timber.w(it, "unregisterReceiver failed") }
            btReceiverRegistered = false
        }
        runCatching { hidDevice?.let { hd -> connectedDevice?.let { hd.disconnect(it) } } }
            .onFailure { Timber.w(it, "disconnect during stop failed") }
        runCatching { hidDevice?.unregisterApp() }
            .onFailure { Timber.w(it, "unregisterApp failed") }
        runCatching { bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice) }
            .onFailure { Timber.w(it, "closeProfileProxy failed") }
        hidDevice = null
        connectedDevice = null
        pendingConnect = null
        appRegistered = false
        proxyRequested = false
        updateState(HidConnectionState.Idle)
        Timber.i("HidEngine stopped")
    }

    // ------------------------------------------------------------------
    // Connection control
    // ------------------------------------------------------------------

    /** User-initiated connect: resets backoff + flap counters. */
    private fun connect(device: BluetoothDevice) {
        if(connectedDevice==device && state.value.isConnected)return
        if(attempt.target==device.address && state.value is HidConnectionState.Connecting)return
        reconnectJob?.cancel();reconnectJob=null;restJob?.cancel();connectWatchdog?.cancel()
        _reconnectStatus.value=null;_reconnectNextAtMs.value=null
        reconnectAttempts=0;flapGuard.forgive();userInitiatedDisconnect=false
        val oldTarget=attempt.target
        pendingConnect=null
        attempt.choose(device.address);retryTarget=device
        if(oldTarget!=null && oldTarget!=device.address)runCatching { bluetoothAdapter?.getRemoteDevice(oldTarget)?.let{hidDevice?.disconnect(it)} }
        val old=connectedDevice
        if(old!=null && old!=device){
            // Never send the new host's keys to the host we are leaving.
            pendingConnect=device;attempt.retire(old.address);resetInputs()
            updateState(HidConnectionState.Connecting(device.toRemote()))
            if(!runCatching{hidDevice?.disconnect(old)==true}.getOrDefault(false)){
                pendingConnect=null;attempt.clear();updateState(HidConnectionState.Connected(old.toRemote()));return
            }
            connectWatchdog=scope.launch {delay(CONNECT_TIMEOUT_MS);if(connectedDevice==old && pendingConnect==device){pendingConnect=null;attempt.clear();updateState(HidConnectionState.Error("Could not switch hosts. Disconnect the current host, then try again."))}}
            return
        }
        autoConnect(device)
    }

    /**
     * Round 8 — anti-flap connect core. Duplicate connects to the same host
     * inside the debounce window are ignored (the #1 cause of
     * connect/disconnect ping-pong is stacking connect() calls on a link
     * that is still settling), and the watchdog no longer force-tears the
     * stack on timeout.
     */
    private fun autoConnect(device: BluetoothDevice) {
        userInitiatedDisconnect = false
        val now = System.currentTimeMillis()
        val cur = _state.value
        if (cur is HidConnectionState.Connecting &&
            cur.device.address == device.address &&
            now - connectingSinceMs < CONNECT_DEBOUNCE_MS
        ) {
            Timber.d("connect(%s) debounced", device.address)
            return
        }
        if (connectedDevice==device) {
            attempt.established(device.address);retryTarget=null
            updateState(HidConnectionState.Connected(device.toRemote()))
            return
        }
        val hd = hidDevice
        if (hd == null || !appRegistered) {
            Timber.d("connect: engine not ready, queueing %s", device.address)
            pendingConnect = device
            start()
            return
        }
        attempt.choose(device.address)
        connectingSinceMs = now
        updateState(HidConnectionState.Connecting(device.toRemote()))
        val ok = runCatching { hd.connect(device) }
            .onFailure { Timber.e(it, "connect() threw") }
            .getOrDefault(false)
        if (!ok) {
            attempt.cancel();retryTarget=device
            updateState(HidConnectionState.Error("Could not start connection to ${device.safeName()}."))
            return
        }
        // Round 6 watchdog — reports the stall but never yanks the stack.
        connectWatchdog?.cancel()
        connectWatchdog = scope.launch {
            delay(CONNECT_TIMEOUT_MS)
            if (connectedDevice == null && _state.value is HidConnectionState.Connecting) {
                Timber.w("Host connection timed out")
                attempt.cancel();retryTarget=device;runCatching{hd.disconnect(device)}
                _reconnectStatus.value = null
                updateState(
                    HidConnectionState.Error(
                        "Connection to ${device.safeName()} timed out. " +
                            "Make sure the host is paired and awake, then try again."
                    )
                )
            }
        }
    }

    /**
     * Connect by MAC address (domain-facing entry point).
     * Uses getRemoteDevice so even a host that is mid-pairing can be targeted.
     */
    override fun connectTo(address: String) = onWorker { connectAddress(address) }
    private fun connectAddress(address: String) {
        val device = runCatching { bluetoothAdapter?.getRemoteDevice(address) }
            .onFailure { Timber.e(it, "getRemoteDevice(%s) failed", address) }
            .getOrNull()
        if (device == null) {
            updateState(HidConnectionState.Error("Device $address not found."))
            return
        }
        connect(device)
    }

    /** Round 7 — Quick Connect: re-target the most recent host. */
    override fun lastPairedAddress():String? = runCatching{lastLink.getString("confirmed_host",null)}.getOrNull()
    override fun forgetReconnectShortcut() = onWorker {lastLink.edit{remove("confirmed_host")};lastHostDevice=null;retryTarget=null}
    override fun reconnectLast() = onWorker {
        val target=lastPairedAddress()?.let(::bondedDeviceByAddress)
        if(target!=null)connect(target)
        else if(permissionManager.hasAllBluetoothPermissions())updateState(HidConnectionState.Error("No previous paired host is available. Open Paired devices or start a new pairing."))
    }

    /** User-initiated disconnect — suppresses auto-reconnect. */
    override fun disconnect() = onWorker {
        userInitiatedDisconnect=true
        val active=connectedDevice
        val pending=attempt.target?.let {runCatching{bluetoothAdapter?.getRemoteDevice(it)}.getOrNull()}
        attempt.cancel(active?.address);pendingConnect=null;retryTarget=null
        reconnectJob?.cancel();reconnectJob=null;restJob?.cancel();connectWatchdog?.cancel();keepAlive?.cancel()
        _reconnectStatus.value=null;_reconnectNextAtMs.value=null;resetInputs()
        listOfNotNull(active,pending).distinct().forEach {runCatching{hidDevice?.disconnect(it)}}
        if(active==null)updateState(HidConnectionState.Idle)
    }

    /** Bonded devices for the picker UI (never throws). */
    override fun bondedDevices(): List<RemoteDevice> =
        runCatching {
            bluetoothAdapter?.bondedDevices.orEmpty().map { it.toRemote() }
        }.getOrDefault(emptyList())

    /** Resolve a bonded BluetoothDevice by MAC (for connect-by-address). */
    fun bondedDeviceByAddress(address: String): BluetoothDevice? =
        runCatching {
            bluetoothAdapter?.bondedDevices.orEmpty().firstOrNull { it.address == address }
        }.getOrNull()

    // ------------------------------------------------------------------
    // Action dispatch — the single entry point for all input
    // ------------------------------------------------------------------

    /**
     * Executes any [HidAction]. Fire-and-forget; runs on the HID thread.
     * Returns immediately — never blocks the UI thread.
     */
    override fun playbackSession():Any? = inputSession.takeIf { !userInitiatedDisconnect && connectedDevice!=null && state.value.isConnected }
    override fun send(action:HidAction) {
        val session=playbackSession() ?: return
        scope.launch { deliver(action,session,false) }
    }
    override suspend fun playAction(action:HidAction,session:Any):Boolean = kotlinx.coroutines.withContext(hidDispatcher) { deliver(action,session,true) }
    private suspend fun deliver(action:HidAction,session:Any,playback:Boolean):Boolean {
            if(session !== playbackSession())return false
            // A single-thread dispatcher alone is NOT FIFO across delay(). Do not
            // let a previous text/key release erase the following chord or character.
            val lane = when (action) {
                is HidAction.KeyTap, is HidAction.KeyDown, HidAction.KeyRelease, is HidAction.KeyboardFrame, is HidAction.TypeText -> keyboardLane
                is HidAction.MouseScroll -> if (!extendedReports && action.horizontal != 0) keyboardLane else null
                is HidAction.MediaTap -> consumerLane
                is HidAction.MouseClick, is HidAction.MouseDoubleClick -> clickLane
                else -> null
            }
            if (lane == null) executeAction(action,session,playback) else lane.withLock {
                if (session === playbackSession()) executeAction(action,session,playback)
            }
            return session === playbackSession()
    }

    private fun resetInputs() {
        inputSession = Any()
        heldBoard = HidAction.KeyboardFrame();macroBoard=HidAction.KeyboardFrame()
        keyboardLeds = 0
        mouseButtons.clear()
    }

    private fun keyReport(extraMods: Byte = 0, extraKey: Byte = 0, matchPrintedCase:Boolean=false): ByteArray {
        val board = heldBoard
        val combined=if(macroBoard.keys.isEmpty())board.keys else board.keys+macroBoard.keys
        val keys=(if(extraKey==0.toByte()) combined else combined+extraKey).distinct().take(6)
        val mask=(board.modifiers.toInt() or macroBoard.modifiers.toInt() or extraMods.toInt()).toByte()
        val compensate=if(extraKey==0.toByte())board.matchPrintedCase else matchPrintedCase
        val mods=if(compensate) com.aeropad.console.domain.BoardInput.forHost(keys.lastOrNull() ?: 0,mask,keyboardLeds.toInt() and 2 != 0) else mask
        return HidReportBuilder.keyboard(mods,keys)
    }

    private suspend fun executeAction(action: HidAction, session: Any,playback:Boolean) {
        fun report(id: Int, data: ByteArray) = session === inputSession && this.report(id, data)
        suspend fun pulse(button:MouseButton) {
            if(session !== inputSession)return
            report(HidDescriptors.REPORT_ID_MOUSE,HidReportBuilder.mouse(mouseButtons.beginTap(button)))
            try { delay(keyTapDelayMs) } finally {
                if(session===inputSession) report(HidDescriptors.REPORT_ID_MOUSE,HidReportBuilder.mouse(mouseButtons.endTap(button)))
            }
        }
        try {
            when (action) {
                is HidAction.KeyTap -> {
                    report(HidDescriptors.REPORT_ID_KEYBOARD, keyReport(action.modifiers,action.key,action.matchPrintedCase))
                    try { delay(keyTapDelayMs) } finally { report(HidDescriptors.REPORT_ID_KEYBOARD,keyReport()) }
                }
                is HidAction.KeyDown -> {
                    val frame=HidAction.KeyboardFrame(action.modifiers,listOf(action.key).filter {it!=0.toByte()})
                    if(playback)macroBoard=frame else heldBoard=frame
                    report(HidDescriptors.REPORT_ID_KEYBOARD,keyReport())
                }
                HidAction.KeyRelease -> {
                    if(playback)macroBoard=HidAction.KeyboardFrame() else heldBoard = HidAction.KeyboardFrame()
                    report(HidDescriptors.REPORT_ID_KEYBOARD,keyReport())
                }
                is HidAction.KeyboardFrame -> {
                    heldBoard = action.copy(keys=action.keys.filter { it != 0.toByte() }.distinct().take(6))
                    report(HidDescriptors.REPORT_ID_KEYBOARD,keyReport())
                }
                is HidAction.TypeText -> typeText(action.text, session)
                is HidAction.MouseMove -> {
                    val submitTime = android.os.SystemClock.uptimeMillis()
                    var sent = false
                    HidReportBuilder.relativeSteps(action.dx,action.dy){x,y->
                        if(report(HidDescriptors.REPORT_ID_MOUSE,ReportPool.mouseInto(mouseButtons.currentByte,x,y,0))) sent=true
                    }
                    if(sent) action.touchUptimeMs?.let { health.onTouchSubmitted(it,submitTime) }
                }
                is HidAction.MouseClick -> pulse(action.button)
                is HidAction.MouseDoubleClick -> { pulse(action.button); delay(30L); pulse(action.button) }
                is HidAction.MouseDown ->
                    // C1 / A1: set button bit in persistent engine state.
                    report(
                        HidDescriptors.REPORT_ID_MOUSE,
                        HidReportBuilder.mouse(buttons = mouseButtons.onDown(action.button))
                    )
                is HidAction.MouseUp ->
                    // M7 / C1: clear ONLY the released button bit, keeping any other held buttons.
                    report(
                        HidDescriptors.REPORT_ID_MOUSE,
                        HidReportBuilder.mouse(buttons = mouseButtons.onUp(action.button))
                    )
                is HidAction.MouseScroll -> {
                    val base = ReportPool.mouseInto(mouseButtons.currentByte, 0, 0, action.amount)
                    if (extendedReports) report(HidDescriptors.REPORT_ID_MOUSE,ReportPool.withPan(base,action.horizontal))
                    else {
                        if (action.amount != 0) report(HidDescriptors.REPORT_ID_MOUSE,base)
                        if (action.horizontal != 0) {
                            // Classic hosts have no AC Pan field. Shift+wheel works in
                            // supporting apps without modifying the legacy SDP descriptor.
                            report(HidDescriptors.REPORT_ID_KEYBOARD,keyReport(com.aeropad.console.model.HidModifiers.LEFT_SHIFT))
                            report(HidDescriptors.REPORT_ID_MOUSE,ReportPool.mouseInto(mouseButtons.currentByte,0,0,-action.horizontal))
                            report(HidDescriptors.REPORT_ID_KEYBOARD,keyReport())
                        }
                    }
                }
                is HidAction.MouseDrag ->
                    report(
                        HidDescriptors.REPORT_ID_MOUSE,
                        HidReportBuilder.mouse(
                            buttons = mouseButtons.withTransientPress(action.button),
                            dx = action.dx,
                            dy = action.dy
                        )
                    )
                is HidAction.MediaTap -> {
                    report(HidDescriptors.REPORT_ID_CONSUMER, HidReportBuilder.consumer(action.usage))
                    try { delay(keyTapDelayMs) } finally { report(HidDescriptors.REPORT_ID_CONSUMER,HidReportBuilder.consumerRelease()) }
                }
                is HidAction.SystemTap -> {
                    report(HidDescriptors.REPORT_ID_SYSTEM, HidReportBuilder.system(action.bits))
                    try { delay(keyTapDelayMs) } finally { report(HidDescriptors.REPORT_ID_SYSTEM,HidReportBuilder.systemRelease()) }
                }
                is HidAction.GamepadUpdate ->
                    // V2 PART A — pooled buffer: zero alloc on the hot path.
                    report(
                        HidDescriptors.REPORT_ID_GAMEPAD,
                        ReportPool.gamepadInto(action.snapshot, extendedReports)
                    )
                is HidAction.TouchUpdate -> {
                    if (!extendedReports) return // digitizer not registered (legacy mode)
                    // Normalized 0..1 → absolute 15-bit digitizer space.
                    report(HidDescriptors.REPORT_ID_TOUCH, HidReportBuilder.touchFrame(listOf(com.aeropad.console.model.TouchContact(0,action.contact,action.x,action.y))))
                }
                is HidAction.TouchFrame -> if (extendedReports) {
                    report(HidDescriptors.REPORT_ID_TOUCH, HidReportBuilder.touchFrame(action.fingers))
                }
            }
        } catch (t: Throwable) {
            if(t is kotlinx.coroutines.CancellationException)throw t
            Timber.e(t, "executeAction(%s) failed", action::class.simpleName)
        }
    }

    /** Types a string as individual keystrokes, handling repeated chars correctly. */
    private suspend fun typeText(text: String, session: Any) {
        for (char in text) {
            if (session !== inputSession) return
            val stroke = CharToHidMapper.map(char)
            if (stroke == null) {
                // Do not put the user's typed characters in logs, even in debug builds.
                continue
            }
            val mods = com.aeropad.console.domain.BoardInput.forHost(stroke.key,stroke.modifiers,keyboardLeds.toInt() and 2 != 0)
            // Literal text must not inherit a physically held Ctrl or Alt key.
            report(HidDescriptors.REPORT_ID_KEYBOARD, HidReportBuilder.keyboard(mods,listOf(stroke.key)))
            try { delay(keyTapDelayMs) } finally {if(session===inputSession)report(HidDescriptors.REPORT_ID_KEYBOARD,keyReport())}
            if(session!==inputSession)return
            delay(keyTapDelayMs)
        }
    }

    override suspend fun diagnosticBurst():com.aeropad.console.domain.DiagnosticBurst? = kotlinx.coroutines.withContext(hidDispatcher) {
        val host=connectedDevice ?: return@withContext null
        val session=inputSession
        val start=android.os.SystemClock.elapsedRealtime()
        var attempted=0;var failed=0;var sum=0L;var peak=0L
        for(i in 0 until 25) {
            if(inputSession!==session || connectedDevice!=host || hidDevice==null)break
            val t=System.nanoTime()
            // Keep all held buttons intact; neither a cursor move nor a neutral
            // gamepad snapshot should disturb active input during diagnosis.
            val ok=report(HidDescriptors.REPORT_ID_MOUSE,ReportPool.mouseInto(mouseButtons.currentByte,0,0,0))
            val us=(System.nanoTime()-t)/1000
            attempted++;if(!ok)failed++;sum+=us;peak=maxOf(peak,us)
            if(i!=24)delay(20L)
        }
        com.aeropad.console.domain.DiagnosticBurst(attempted,failed,if(attempted>0)sum/attempted else 0L,peak,android.os.SystemClock.elapsedRealtime()-start,attempted==25)
    }

    /** Sends one raw report; false (and log) on any failure. Never throws.
     *  ADV S5: every send is timed (System.nanoTime around the REAL
     *  framework call) and fed to the health tracker. */
    private fun report(id: Int, data: ByteArray): Boolean {
        val hd = hidDevice
        val dev = connectedDevice
        if (hd == null || dev == null) return false
        val t0 = System.nanoTime()
        val payload = if (id == HidDescriptors.REPORT_ID_MOUSE && extendedReports && data.size == HidDescriptors.SIZE_MOUSE) ReportPool.withPan(data) else data
        val ok = runCatching { hd.sendReport(dev, id, payload) }
            .onFailure { Timber.w(it, "sendReport(id=%d) failed", id) }
            .getOrDefault(false)
        health.onReport(ok, (System.nanoTime() - t0) / 1000)
        return ok
    }

    // ------------------------------------------------------------------
    // Framework callbacks
    // ------------------------------------------------------------------

    private fun serviceListener(generation:Long):BluetoothProfile.ServiceListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) = onWorker {
            if(profile!=BluetoothProfile.HID_DEVICE)return@onWorker
            if(stopped || generation!=proxyRound || !safeIsEnabled()){
                if(proxy!==hidDevice)runCatching{bluetoothAdapter?.closeProfileProxy(profile,proxy)}
                return@onWorker
            }
            Timber.i("HID_DEVICE proxy connected")
            bootWatchdog?.cancel();hidDevice=proxy as? BluetoothHidDevice;proxyRequested=false
            registerApp()
        }

        override fun onServiceDisconnected(profile: Int) = onWorker {
            if (profile != BluetoothProfile.HID_DEVICE || generation!=proxyRound || stopped) return@onWorker
            registrationRound++;bootWatchdog?.cancel();pendingRegistration=false;switchingDescriptor=false
            connectWatchdog?.cancel();keepAlive?.cancel()
            if(connectedDevice!=null){health.markDisconnected();history.onDisconnected("BLUETOOTH","Bluetooth service unavailable")}
            attempt.clear()
            Timber.w("HID_DEVICE proxy disconnected")
            hidDevice = null
            connectedDevice = null
            resetInputs()
            appRegistered = false
            proxyRequested = false
            updateState(HidConnectionState.Idle)
            // Round 6 — the BT stack restarts the profile when the adapter is
            // toggled; re-arm instead of leaving the engine dead until app restart.
            if (!stopped) {
                scope.launch {
                    delay(1000)
                    if (!stopped && hidDevice == null && !proxyRequested) start()
                }
            }
        }
    }

    /**
     * Round 6 — adapter on/off receiver. Before this, toggling Bluetooth
     * (or the system restarting the BT stack) left AeroPad permanently
     * unregistered until the app was force-stopped.
     */
    private val btStateReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context?, intent: android.content.Intent?) = onWorker { if(!stopped)handleRadioEvent(intent) }
    }
    private fun handleRadioEvent(intent:android.content.Intent?) {
            // Round 10 — wake triggers. A link that died while the phone was in
            // Doze used to stay dead until the user did something; unlocking or
            // simply turning the screen on is the strongest possible signal that
            // they want to use the remote again, so retry immediately.
            when (intent?.action) {
                android.content.Intent.ACTION_SCREEN_ON,
                android.content.Intent.ACTION_USER_PRESENT -> {
                    if (connectedDevice == null &&
                        !userInitiatedDisconnect &&
                        lastHostDevice != null
                    ) {
                        Timber.i("screen woke with no link — retrying immediately")
                        retryNow()
                    }
                    return
                }
            }
            if (intent?.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_OFF -> {
                    Timber.w("Bluetooth adapter turned off")
                    bootWatchdog?.cancel();connectWatchdog?.cancel();restJob?.cancel();keepAlive?.cancel();reconnectJob?.cancel();reconnectJob=null
                    _reconnectStatus.value=null;_reconnectNextAtMs.value=null
                    proxyRound++;registrationRound++;pendingRegistration=false;switchingDescriptor=false;proxyRequested=false
                    if(connectedDevice!=null){health.markDisconnected();history.onDisconnected("BLUETOOTH","Bluetooth turned off")}
                    hidDevice?.let {runCatching{bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE,it)}}
                    hidDevice=null;connectedDevice=null;resetInputs();attempt.clear();appRegistered=false
                    updateState(HidConnectionState.BluetoothDisabled)
                }
                BluetoothAdapter.STATE_ON -> {
                    Timber.i("Bluetooth adapter turned on — re-initializing HID engine")
                    proxyRequested = false
                    start()
                    // Round 10 — resume the link we lost when the radio went off.
                    if (lastHostDevice != null && !userInitiatedDisconnect) {
                        retryNow()
                    }
                }
            }
        }

    private fun ensureBtStateReceiver() {
        if (btReceiverRegistered) return
        val filter = android.content.IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            // Round 10 — wake triggers (neither needs a permission).
            addAction(android.content.Intent.ACTION_SCREEN_ON)
            addAction(android.content.Intent.ACTION_USER_PRESENT)
        }
        // Round 16 — ContextCompat handles the API 33+ "flags are mandatory"
        // rule and the pre-33 overloads in one call. The hand-rolled
        // try/recover chain before this compiled to an API-33-only method
        // reference and depended on NoSuchMethodError being swallowed.
        btReceiverRegistered = runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                context,
                btStateReceiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_EXPORTED // all three filter actions are protected system broadcasts
            )
        }.isSuccess
        if (!btReceiverRegistered) Timber.w("could not register BT state receiver")
    }

    private fun changeDescriptor() {
        val hd=hidDevice ?: return
        if(stopped || switchingDescriptor)return
        if(!runCatching{hd.unregisterApp()}.getOrDefault(false)){
            updateState(HidConnectionState.Error("The host could not change input modes. Disconnect and retry."));return
        }
        switchingDescriptor=true;pendingConnect=pendingConnect ?: connectedDevice
        if(connectedDevice!=null)history.onDisconnected("BLUETOOTH","input mode changed")
        connectedDevice=null;resetInputs();connectWatchdog?.cancel();keepAlive?.cancel()
        updateState(HidConnectionState.Initializing);armBootTimeout()
    }

    private fun registerApp() {
        val hd = hidDevice ?: return
        if(stopped || pendingRegistration || switchingDescriptor || appRegistered)return
        val mode=wantExtended
        updateState(HidConnectionState.Initializing)
        // Round 9: default = the proven-stable 3.3.0 descriptor; the
        // extended one (touch digitizer + analog triggers) is opt-in.
        val descriptor = if (mode) HidDescriptors.COMBINED else HidDescriptors.LEGACY
        val sdp = BluetoothHidDeviceAppSdpSettings(
            SDP_NAME, SDP_DESCRIPTION, SDP_PROVIDER,
            SUBCLASS_COMBO, descriptor
        )
        val ok = runCatching { hd.registerApp(sdp, null, null, hidExecutor, hidCallback(++registrationRound,mode)) }
            .onFailure { Timber.e(it, "registerApp threw") }
            .getOrDefault(false)
        if(ok){pendingRegistration=true;armBootTimeout()} else {
            pendingRegistration=false
            updateState(
                HidConnectionState.HidUnsupported(
                    "Android refused HID registration. This phone or ROM may not support HID Device mode."
                )
            )
        }
    }

    private fun hidCallback(round:Long, mode:Boolean) = object : BluetoothHidDevice.Callback() {

        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            if(stopped || round!=registrationRound)return
            val refused=pendingRegistration && !registered
            bootWatchdog?.cancel();pendingRegistration=false
            Timber.i("onAppStatusChanged registered=%s", registered)
            appRegistered = registered
            if (!registered) {
                if(connectedDevice!=null){health.markDisconnected();history.onDisconnected("BLUETOOTH","HID registration lost")}
                connectedDevice = null
                resetInputs();keepAlive?.cancel();connectWatchdog?.cancel()
                if(switchingDescriptor){switchingDescriptor=false;registerApp();return}
                if(refused){updateState(HidConnectionState.Error("Android did not register the input device. Check Bluetooth and try again."));return}
                if (_state.value !is HidConnectionState.HidUnsupported) {
                    updateState(HidConnectionState.Idle)
                }
                // Round 10 — this used to be a dead end: the app lost its HID
                // registration (ROM cleanup, radio reset, host stack restart)
                // and nothing ever re-registered it. Now the loop takes over.
                if (!stopped && !userInitiatedDisconnect) {
                    startReconnectLoop(reason = "HID app unregistered")
                }
                return
            }
            extendedReports=mode
            if(mode!=wantExtended){changeDescriptor();return}
            if(connectedDevice==null)updateState(HidConnectionState.Idle)
            // Flush a queued connect request, if any.
            pendingConnect?.let { queued ->
                pendingConnect = null
                if(!userInitiatedDisconnect && attempt.accepts(queued.address))autoConnect(queued)
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice?, btState: Int) {
            if(stopped || round!=registrationRound || switchingDescriptor || device==null)return
            val address=device.address
            if(btState==BluetoothProfile.STATE_CONNECTING || btState==BluetoothProfile.STATE_CONNECTED){
                if(!attempt.accepts(address) || (connectedDevice!=null && connectedDevice!=device)){
                    runCatching{hidDevice?.disconnect(device)};return
                }
            }
            Timber.i("HID host state=%d",btState)
            when (btState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if(connectedDevice==device && state.value.isConnected)return
                    attempt.established(address);userInitiatedDisconnect=false;retryTarget=null;restJob?.cancel()
                    if(device.safeBonded())lastLink.edit{putString("confirmed_host",address)}
                    connectWatchdog?.cancel()
                    connectedDevice = device
                    resetInputs()
                    connectedAtMs = System.currentTimeMillis()
                    device?.let { startKeepAlive(it) }
                    lastHostDevice = device
                    reconnectAttempts = 0
                    // The link has only just opened. onDrop(heldMs, …) decides
                    // whether it was stable; resetting here hid every short flap.
                    reconnectJob?.cancel()
                    reconnectJob = null
                    _reconnectStatus.value = null           // ADV S5
                    _reconnectNextAtMs.value = null
                    health.markConnected()                   // ADV S5
                    device?.let {
                        history.onConnected("BLUETOOTH", it.safeName())   // #41
                        updateState(HidConnectionState.Connected(it.toRemote()))
                    }
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    if(connectedDevice!=device){attempt.choose(address);updateState(HidConnectionState.Connecting(device.toRemote()))}
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if(!attempt.appliesToDrop(address,connectedDevice?.address))return
                    connectWatchdog?.cancel();keepAlive?.cancel()
                    resetInputs()
                    val wasConnected = connectedDevice != null
                    connectedDevice = null
                    updateState(HidConnectionState.Idle)
                    if (wasConnected) {
                        health.markDisconnected()   // ADV S5
                        history.onDisconnected("BLUETOOTH",
                            if (userInitiatedDisconnect) "user disconnect" else "link dropped")  // #41
                    }
                    val selected=pendingConnect
                    if(selected!=null && !userInitiatedDisconnect){pendingConnect=null;autoConnect(selected);return}
                    if(!wasConnected && !userInitiatedDisconnect){
                        retryTarget=device;attempt.cancel();updateState(HidConnectionState.Error("Could not connect to ${device.safeName()}. Wake the host and retry."));return
                    }
                    if (wasConnected && !userInitiatedDisconnect) {
                        // Round 8 — break the connect/drop ping-pong.
                        // Round 10 — but never punish permanently: a flapping
                        // link now *rests* (60 s, doubling to a 15-min cap) and
                        // then resumes on its own, because "the host was mid-
                        // wake" is exactly the case the user wants fixed.
                        val heldMs = System.currentTimeMillis() - connectedAtMs
                        val rest = flapGuard.onDrop(heldMs, System.currentTimeMillis())
                        if (rest != null) {
                            Timber.w("link flapping — resting %dms before retrying", rest.restMs)
                            _reconnectStatus.value = null
                            updateState(
                                HidConnectionState.Error(
                                    "The link keeps dropping right after connecting. " +
                                        "AeroPad will keep retrying every " +
                                        "${rest.restMs / 1000}s — keep the host awake " +
                                        "and nearby. Re-pair if it keeps happening."
                                )
                            )
                            restJob?.cancel()
                            restJob=scope.launch {
                                delay(rest.restMs)
                                if (connectedDevice == null && !userInitiatedDisconnect) {
                                    updateState(HidConnectionState.Idle)
                                    startReconnectLoop(reason = "after flapping rest")
                                }
                            }
                        } else {
                            startReconnectLoop(reason = "link dropped")
                        }
                    }
                }
                // STATE_DISCONNECTING: transient; we wait for DISCONNECTED.
            }
        }

        /**
         * Round 10 — answer host control requests. Android's HID host issues
         * GET_REPORT after connecting; a device that never replies can be
         * dropped by the host stack, which matches the "connected then
         * suddenly disconnected" symptom on Android hosts.
         */
        override fun onGetReport(device: BluetoothDevice?, type: Byte, id: Byte, bufferSize: Int) {
            if(stopped || round!=registrationRound || device==null || (connectedDevice!=null && connectedDevice!=device))return
            val hd = hidDevice ?: return
            runCatching {
                val payload: ByteArray = if (type == BluetoothHidDevice.REPORT_TYPE_FEATURE && extendedReports && id.toInt() == HidDescriptors.REPORT_ID_TOUCH) {
                    byteArrayOf(HidDescriptors.MAX_CONTACTS.toByte())
                } else if(type == BluetoothHidDevice.REPORT_TYPE_OUTPUT && id.toInt() == HidDescriptors.REPORT_ID_KEYBOARD) {
                    byteArrayOf(keyboardLeds)
                } else if (type != BluetoothHidDevice.REPORT_TYPE_INPUT) {
                    hd.reportError(device,BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ); return@runCatching
                } else when (id.toInt()) {
                    HidDescriptors.REPORT_ID_KEYBOARD -> keyReport()
                    HidDescriptors.REPORT_ID_MOUSE -> HidReportBuilder.mouse(buttons = mouseButtons.currentByte).copyOf(if(extendedReports) HidDescriptors.SIZE_PAN_MOUSE else HidDescriptors.SIZE_MOUSE)
                    HidDescriptors.REPORT_ID_CONSUMER -> HidReportBuilder.consumerRelease()
                    HidDescriptors.REPORT_ID_SYSTEM -> HidReportBuilder.systemRelease()
                    HidDescriptors.REPORT_ID_GAMEPAD ->
                        // Fresh array, not the pooled buffer: this is a control
                        // channel reply, and nothing should hand the shared
                        // report buffer to the framework.
                        HidReportBuilder.gamepadNeutral().copyOf(if(extendedReports) HidDescriptors.SIZE_GAMEPAD else HidDescriptors.SIZE_GAMEPAD_LEGACY)
                    HidDescriptors.REPORT_ID_TOUCH -> if (extendedReports) HidReportBuilder.touchFrame(emptyList()) else byteArrayOf()
                    else -> byteArrayOf()
                }
                if (payload.isEmpty()) hd.reportError(device,BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID)
                else hd.replyReport(device,type,id,if(bufferSize in 1 until payload.size) payload.copyOf(bufferSize) else payload)
            }.onFailure { Timber.w(it, "replyReport(id=%s) failed", id) }
        }

        /** Host→device output report (keyboard LEDs etc.) — acknowledged by returning. */
        override fun onSetReport(device: BluetoothDevice?, type: Byte, id: Byte, data: ByteArray?) {
            if(stopped || round!=registrationRound || device==null || device!=connectedDevice)return
            val valid = type == BluetoothHidDevice.REPORT_TYPE_OUTPUT && id.toInt() == HidDescriptors.REPORT_ID_KEYBOARD && data?.size==1
            if(valid)keyboardLeds=data!![0]
            runCatching { hidDevice?.reportError(device, if(valid)BluetoothHidDevice.ERROR_RSP_SUCCESS else BluetoothHidDevice.ERROR_RSP_INVALID_PARAM) }
        }

        override fun onInterruptData(device: BluetoothDevice?, reportId: Byte, data: ByteArray?) {
            if (!stopped && round==registrationRound && device!=null && reportId.toInt() == HidDescriptors.REPORT_ID_KEYBOARD && device == connectedDevice) keyboardLeds = data?.firstOrNull() ?: 0
        }

        override fun onSetProtocol(device: BluetoothDevice?, protocol: Byte) {
            Timber.d("onSetProtocol protocol=%s", protocol)
        }

        override fun onVirtualCableUnplug(device: BluetoothDevice?) {
            if(stopped || round!=registrationRound || device==null || device!=connectedDevice)return
            history.onDisconnected("BLUETOOTH","host ended session");health.markDisconnected()
            attempt.cancel(device.address);bootWatchdog?.cancel();connectWatchdog?.cancel();keepAlive?.cancel();restJob?.cancel()
            reconnectJob?.cancel();reconnectJob=null;pendingConnect=null;retryTarget=null
            _reconnectStatus.value=null;_reconnectNextAtMs.value=null
            Timber.i("onVirtualCableUnplug")
            userInitiatedDisconnect = true // host asked us to unplug: do not fight it
            connectedDevice = null
            resetInputs()
            updateState(HidConnectionState.Idle)
        }
    }

    /**
     * Round 10 + C2 fix — idle keep-alive: a neutral mouse report every few
     * seconds while connected, so host stacks with idle-link power policies
     * never consider the link dead.
     *
     * C2 fix: never emit a keep-alive while any mouse button is held down,
     * and always pass [mouseButtons.currentByte] so a drag can never be
     * interrupted by the timer.
     */
    private fun startKeepAlive(dev: BluetoothDevice) {
        keepAlive?.cancel()
        keepAlive = scope.launch {
            while (true) {
                delay(keepAliveIntervalMs)
                if (connectedDevice == dev) {
                    if (!mouseButtons.hasHeldButtons) {
                        report(
                            HidDescriptors.REPORT_ID_MOUSE,
                            ReportPool.mouseInto(mouseButtons.currentByte, 0, 0, 0)
                        )
                    }
                } else {
                    break
                }
            }
        }
    }

    /**
     * Round 10 — persistent reconnect.
     *
     * Replaces the old 15-second-and-give-up timer. Runs until the link is back,
     * the user disconnects, or the engine stops. Each pass:
     *
     *  1. re-registers the HID app if Android dropped it (this used to silently
     *     end the story: the old code required `appRegistered` and did nothing
     *     when it was false);
     *  2. waits the policy delay (fast phase, then a calm 15–30 s cadence);
     *  3. asks the stack to connect and gives the callback time to answer.
     *
     * Idempotent: a second call while the loop is alive is a no-op, so a burst
     * of disconnect callbacks cannot start two competing loops.
     */
    private fun startReconnectLoop(reason: String, immediate: Boolean = false) {
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            Timber.i("reconnect loop start (%s)", reason)
            var first = true
            while (!stopped && !userInitiatedDisconnect && connectedDevice == null) {
                val decision = com.aeropad.console.domain.ReconnectDecision.decide(
                    adapterOn = safeIsEnabled(),
                    appRegistered = appRegistered,
                    hasRememberedHost = lastHostDevice != null,
                    userInitiatedDisconnect = userInitiatedDisconnect,
                    resting = flapGuard.isResting(System.currentTimeMillis())
                )
                when (decision) {
                    com.aeropad.console.domain.ReconnectDecision.Action.STOP -> break

                    com.aeropad.console.domain.ReconnectDecision.Action.WAIT_FOR_ADAPTER -> {
                        // Radio is off (or resting). Do not poll hot — a cheap
                        // 2 s tick keeps us responsive without waking the CPU
                        // constantly.
                        _reconnectStatus.value = null
                        _reconnectNextAtMs.value = null
                        delay(2_000)
                        continue
                    }

                    com.aeropad.console.domain.ReconnectDecision.Action.RE_REGISTER -> {
                        Timber.i("reconnect: HID app was unregistered — re-registering")
                        reRegisterApp()
                        delay(1_500)
                        continue
                    }

                    com.aeropad.console.domain.ReconnectDecision.Action.CONNECT -> Unit
                }

                val target = lastHostDevice ?: break
                if (!first || !immediate) {
                    reconnectAttempts++
                    val delayMs = reconnectPolicy.delayFor(
                        attempt = reconnectAttempts,
                        random = kotlin.random.Random.nextFloat()
                    )
                    _reconnectStatus.value = reconnectAttempts to
                        RECONNECT_MAX_ATTEMPTS
                    _reconnectNextAtMs.value = System.currentTimeMillis() + delayMs
                    Timber.i("reconnect attempt %d in %dms", reconnectAttempts, delayMs)
                    delay(delayMs)
                    _reconnectNextAtMs.value = null
                }
                first = false

                if (userInitiatedDisconnect || connectedDevice != null) break
                autoConnect(target)
                // Give the Bluetooth callback a moment to report back before
                // deciding whether to schedule another pass.
                delay(CONNECT_RESULT_WAIT_MS)
            }
            _reconnectStatus.value = null
            _reconnectNextAtMs.value = null
            reconnectJob = null
            Timber.i("reconnect loop end (connected=%s)", connectedDevice != null)
        }
    }

    /** Re-register the HID app after the system or a ROM dropped it. */
    private fun reRegisterApp() {
        if (appRegistered) return
        val hd = hidDevice
        if (hd == null) {
            // The proxy itself is gone — rebuild it from scratch.
            proxyRequested = false
            start()
            return
        }
        if(!pendingRegistration && !switchingDescriptor)registerApp()
    }

    /**
     * User pressed "retry now" (or the screen turned on and we noticed the link
     * was gone). Clears any penalty, cancels the waiting loop and starts a fresh
     * fast-phase attempt immediately.
     */
    override fun retryNow() = onWorker { retryOnWorker() }
    private fun retryOnWorker() {
        userInitiatedDisconnect = false
        restJob?.cancel()
        if(appRegistered && wantExtended!=extendedReports){changeDescriptor();return}
        retryTarget?.let { connect(it);return }
        flapGuard.forgive()
        reconnectAttempts = 0
        reconnectJob?.cancel()
        reconnectJob = null
        _reconnectStatus.value = null
        _reconnectNextAtMs.value = null
        if (lastHostDevice == null) {
            // Nothing remembered yet — make sure the engine is at least ready.
            if (!appRegistered) {
                proxyRequested = if (hidDevice != null) proxyRequested else false
                start()
            }
            return
        }
        startReconnectLoop(reason = "user retry", immediate = true)
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private fun safeIsEnabled(): Boolean =
        runCatching { bluetoothAdapter?.isEnabled == true }.getOrDefault(false)

    private fun BluetoothDevice.toRemote(): RemoteDevice =
        RemoteDevice(address = address, name = safeName(), isPaired = safeBonded())

    private fun BluetoothDevice.safeName(): String =
        runCatching { name }.getOrNull() ?: "Unknown device"

    private fun BluetoothDevice.safeBonded(): Boolean =
        runCatching { bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
}

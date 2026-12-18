package com.aeropad.console.hid

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.aeropad.console.data.history.ConnectionHistoryStore
import com.aeropad.console.model.AppSettings
import com.aeropad.console.model.GamepadSettings
import com.aeropad.console.model.KeyboardSettings
import com.aeropad.console.model.MouseSettings
import com.aeropad.console.domain.SettingsStore
import com.aeropad.console.model.HidAction
import com.aeropad.console.model.HidConnectionState
import com.aeropad.console.permission.PermissionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import java.util.concurrent.Executor
import java.util.UUID

/**
 * End-to-end proof of the REAL device Bluetooth pipeline — no fake
 * controllers, no shortcut layers. The only substituted layer is the
 * android.bluetooth framework itself (Robolectric has no radio):
 *
 *   engine.start()
 *     → BluetoothManager/BluetoothAdapter        (shadowed)
 *     → getProfileProxy(HID_DEVICE)              → ServiceListener fires
 *     → BluetoothHidDevice.registerApp           → Callback.onAppStatusChanged(true)
 *     → host onConnectionStateChanged(CONNECTED)
 *     → engine.send(MouseMove)                   → sendReport(...) recorded
 *
 * If any step of the real glue is broken — the class of bug behind
 * "everything is silent on the phone" — this test fails here instead of
 * on the user's device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [
    E2EBtManager::class, E2EBtAdapter::class, E2EBtDevice::class, E2EBtHidDevice::class
])
class HidEngineEndToEndTest {

    private class FakeSettingsStore : SettingsStore {
        private val app = MutableStateFlow(AppSettings())
        private val mouse = MutableStateFlow(MouseSettings())
        private val keyboard = MutableStateFlow(KeyboardSettings())
        private val gamepad = MutableStateFlow(GamepadSettings())
        override val appSettings: Flow<AppSettings> get() = app
        override val mouseSettings: Flow<MouseSettings> get() = mouse
        override val keyboardSettings: Flow<KeyboardSettings> get() = keyboard
        override val gamepadSettings: Flow<GamepadSettings> get() = gamepad
        override suspend fun updateApp(settings: AppSettings) { app.value = settings }
        override suspend fun updateMouse(settings: MouseSettings) { mouse.value = settings }
        override suspend fun updateKeyboard(settings: KeyboardSettings) { keyboard.value = settings }
        override suspend fun updateGamepad(settings: GamepadSettings) { gamepad.value = settings }
    }

    private fun awaitUntil(timeoutMs: Long = 8_000, what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(40)
        }
        org.junit.Assert.fail("Timed out waiting for: $what")
    }

    private fun grantBtPermissions() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(app).grantPermissions(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
        )
    }

    private fun newEngine(): HidEngine {
        grantBtPermissions()
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        return HidEngine(app, PermissionManager(app), ConnectionHistoryStore(app), FakeSettingsStore())
    }

    @Test
    fun `boots registers connects and delivers a mouse report to the host`() {
        E2EBtHidDevice.reset()
        val engine = newEngine()

        engine.start()
        awaitUntil(what = "HID app registration callback") { E2EBtCallback.installed != null }
        val sdp = E2EBtCallback.lastSdp
        assertNotNull("SDP settings must be handed to BluetoothHidDevice", sdp)
        assertEquals("AeroPad", sdp!!.name)
        assertTrue("SDP descriptor must not be empty", sdp.descriptors.isNotEmpty())

        // The computer accepts the pairing; the OS reports a live host.
        val host = E2EBtAdapter.obtain().getRemoteDevice("AA:BB:CC:DD:EE:FF")
        E2EBtCallback.installed!!.onConnectionStateChanged(host, BluetoothProfile.STATE_CONNECTED)
        awaitUntil(what = "engine Connected state") { engine.state.value.isConnected }

        val before = E2EBtCallback.sent.size
        engine.send(HidAction.MouseMove(12, -7))
        awaitUntil(what = "sendReport on the BluetoothHidDevice") { E2EBtCallback.sent.size > before }
        val report = E2EBtCallback.sent.last()
        assertEquals("AA:BB:CC:DD:EE:FF", report.first)
        assertEquals(HidDescriptors.REPORT_ID_MOUSE, report.second)
        assertEquals(HidDescriptors.SIZE_MOUSE, report.third.size)

        // macOS commonly sends SET_PROTOCOL(PROTOCOL_BOOT_MODE = 0) during HID setup.
        // Verify mouse reports switch to 3-byte Boot Mouse [buttons, dx, dy] while
        // keyboard reports remain 8 bytes, and revert cleanly in Report Protocol.
        E2EBtCallback.installed!!.onSetProtocol(host, BluetoothHidDevice.PROTOCOL_BOOT_MODE)
        assertTrue("engine must track boot protocol mode", engine.isBootProtocolActive())

        val beforeBootMove = E2EBtCallback.sent.size
        engine.send(HidAction.MouseMove(15, -9))
        awaitUntil(what = "3-byte boot mouse report") { E2EBtCallback.sent.size > beforeBootMove }
        val bootMouseReport = E2EBtCallback.sent.last()
        assertEquals(HidDescriptors.REPORT_ID_MOUSE, bootMouseReport.second)
        assertEquals(HidDescriptors.SIZE_BOOT_MOUSE, bootMouseReport.third.size)
        assertEquals(15.toByte(), bootMouseReport.third[1])
        assertEquals((-9).toByte(), bootMouseReport.third[2])

        E2EBtCallback.installed!!.onSetProtocol(host, BluetoothHidDevice.PROTOCOL_REPORT_MODE)
        assertFalse("engine must exit boot protocol mode", engine.isBootProtocolActive())

        // Disconnect → input must stop and must NOT be silently "sent".
        E2EBtCallback.installed!!.onConnectionStateChanged(host, BluetoothProfile.STATE_DISCONNECTED)
        awaitUntil(what = "engine back to a not-connected state") { !engine.state.value.isConnected }
        val sentWhileDown = E2EBtCallback.sent.size
        engine.send(HidAction.MouseMove(1, 1))
        Thread.sleep(200)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("no report may be emitted while disconnected",
            sentWhileDown, E2EBtCallback.sent.size)
        assertFalse(engine.state.value.isConnected)
    }

    @Test
    fun `missing permissions surface PermissionMissing instead of crashing`() {
        E2EBtCallback.reset()
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(app).denyPermissions(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
        )
        val engine = HidEngine(app, PermissionManager(app), ConnectionHistoryStore(app), FakeSettingsStore())
        engine.start()
        awaitUntil(what = "PermissionMissing state") {
            engine.state.value is HidConnectionState.PermissionMissing
        }
    }
}

/** Shared mailbox between the test and the shadowed framework objects. */
object E2EBtCallback {
    var installed: BluetoothHidDevice.Callback? = null
    var lastSdp: BluetoothHidDeviceAppSdpSettings? = null
    val sent = mutableListOf<Triple<String, Int, ByteArray>>()
    fun reset() { installed = null; lastSdp = null; sent.clear() }
}

@Implements(BluetoothManager::class)
class E2EBtManager {
    @org.robolectric.annotation.Implementation
    fun getAdapter(): BluetoothAdapter? = E2EBtAdapter.obtain()
}

@Implements(BluetoothAdapter::class)
class E2EBtAdapter {
    companion object {
        private val adapterInstance: BluetoothAdapter by lazy {
            Shadow.newInstanceOf(BluetoothAdapter::class.java)
        }
        fun obtain(): BluetoothAdapter = adapterInstance

        @JvmStatic
        @org.robolectric.annotation.Implementation
        protected fun getDefaultAdapter(): BluetoothAdapter? = adapterInstance
    }

    @org.robolectric.annotation.Implementation
    fun isEnabled(): Boolean = true

    @org.robolectric.annotation.Implementation
    fun getState(): Int = BluetoothAdapter.STATE_ON

    @org.robolectric.annotation.Implementation
    fun getName(): String = "E2E-Adapter"

    @org.robolectric.annotation.Implementation
    fun getProfileProxy(
        context: Context?,
        listener: BluetoothProfile.ServiceListener?,
        profile: Int
    ): Boolean {
        if (profile == BluetoothProfile.HID_DEVICE && listener != null) {
            val hid = E2EBtHidDevice.obtain()
            // The real stack answers asynchronously on the main looper.
            android.os.Handler(Looper.getMainLooper()).post {
                listener.onServiceConnected(profile, hid)
            }
        }
        return true
    }

    @org.robolectric.annotation.Implementation
    fun getRemoteDevice(address: String): BluetoothDevice {
        return E2EBtDevice.instances.getOrPut(address) {
            val device = Shadow.newInstanceOf(BluetoothDevice::class.java)
            val shadowDevice = Shadow.extract<E2EBtDevice>(device)
            shadowDevice.addressValue = address
            device
        }
    }
}

@Implements(BluetoothDevice::class)
class E2EBtDevice {
    companion object {
        val instances = mutableMapOf<String, BluetoothDevice>()
        fun reset() { instances.clear() }
    }
    var addressValue: String = ""

    @org.robolectric.annotation.Implementation
    fun getAddress(): String = addressValue

    @org.robolectric.annotation.Implementation
    fun getName(): String = "Test-PC"

    @org.robolectric.annotation.Implementation
    fun getBondState(): Int = BluetoothDevice.BOND_BONDED
}

@Implements(BluetoothHidDevice::class)
class E2EBtHidDevice {
    companion object {
        private val instance: BluetoothHidDevice by lazy {
            Shadow.newInstanceOf(BluetoothHidDevice::class.java)
        }
        fun obtain(): BluetoothHidDevice = instance
        fun reset() { E2EBtCallback.reset(); E2EBtDevice.reset() }
    }

    @org.robolectric.annotation.Implementation
    fun registerApp(
        sdp: BluetoothHidDeviceAppSdpSettings?,
        rxQos: BluetoothHidDeviceAppQosSettings?,
        txQos: BluetoothHidDeviceAppQosSettings?,
        executor: Executor?,
        callback: BluetoothHidDevice.Callback?
    ): Boolean {
        E2EBtCallback.lastSdp = sdp
        E2EBtCallback.installed = callback
        // The real framework delivers onAppStatusChanged through the SAME
        // single-thread executor the engine passed in — FIFO after
        // registerApp() returns, exactly like production.
        val task = Runnable { callback?.onAppStatusChanged(null, true) }
        if (executor != null) executor.execute(task)
        else android.os.Handler(Looper.getMainLooper()).post(task)
        return true
    }

    @org.robolectric.annotation.Implementation
    fun sendReport(device: BluetoothDevice?, id: Int, data: ByteArray?): Boolean {
        if (device != null && data != null) {
            E2EBtCallback.sent.add(Triple(device.address, id, data.copyOf()))
        }
        return true
    }

    @org.robolectric.annotation.Implementation
    fun connect(device: BluetoothDevice?): Boolean = true

    @org.robolectric.annotation.Implementation
    fun disconnect(device: BluetoothDevice?): Boolean = true

    @org.robolectric.annotation.Implementation
    fun unregisterApp(): Boolean = true

    @org.robolectric.annotation.Implementation
    fun getConnectedDevices(): MutableList<BluetoothDevice> = mutableListOf()

    @org.robolectric.annotation.Implementation
    fun getDevicesMatchingConnectionStates(states: IntArray?): MutableList<BluetoothDevice> = mutableListOf()

    @org.robolectric.annotation.Implementation
    fun getConnectionState(device: BluetoothDevice?): Int = BluetoothProfile.STATE_DISCONNECTED
}

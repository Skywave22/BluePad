package com.aeropad.console.domain.usecase

import com.aeropad.console.domain.HidController
import com.aeropad.console.model.HidAction
import com.aeropad.console.model.HidConnectionState
import com.aeropad.console.model.RemoteDevice
import kotlinx.coroutines.flow.StateFlow

/**
 * UseCase layer (Clean Architecture).
 *
 * Each class is one intention. ViewModels compose these instead of talking
 * to the engine directly, so business rules have a single home and tests
 * can inject fakes trivially.
 */

/** Observe the connection state machine. */
class ObserveConnectionUseCase constructor(
    private val controller: HidController
) {
    operator fun invoke(): StateFlow<HidConnectionState> = controller.state
}

/** Boot the HID engine (registers the combined HID app). */
class StartHidEngineUseCase constructor(
    private val controller: HidController
) {
    operator fun invoke() = controller.start()
}

/** Shut the HID engine down completely. */
class StopHidEngineUseCase constructor(
    private val controller: HidController
) {
    operator fun invoke() = controller.stop()
}

/** Connect to a host by MAC address. */
class ConnectDeviceUseCase constructor(
    private val controller: HidController
) {
    operator fun invoke(address: String) {
        // Input validation: a malformed MAC must never reach the framework.
        val mac = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")
        if (mac.matches(address)) controller.connectTo(address)
    }
}

/** User-initiated disconnect. */
class DisconnectDeviceUseCase constructor(
    private val controller: HidController
) {
    operator fun invoke() = controller.disconnect()
}

/** List bonded devices for pickers. */
class GetBondedDevicesUseCase constructor(
    private val controller: HidController
) {
    operator fun invoke(): List<RemoteDevice> = controller.bondedDevices()
}

/** Send any HID input action (keyboard/mouse/media/system/gamepad). */
class SendHidActionUseCase constructor(
    private val controller: HidController,
    private val recorder: com.aeropad.console.domain.MacroRecorder
) {
    operator fun invoke(action: HidAction) {
        // Macro recorder taps the pipeline: captures recordable actions
        // from EVERY screen while armed; zero overhead when idle.
        recorder.capture(action)
        // AeroPad is Bluetooth-only: every action goes to the HID link.
        controller.send(action)
    }
    fun playbackSession():Any? = controller.playbackSession()
    suspend fun play(action:HidAction,session:Any):Boolean = controller.playAction(action,session)
}

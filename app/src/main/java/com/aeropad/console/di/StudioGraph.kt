package com.aeropad.console.di

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aeropad.console.data.db.StudioDatabase
import com.aeropad.console.bluetooth.BluetoothDeviceScanner
import com.aeropad.console.data.gamepad.GamepadProfileRepository
import com.aeropad.console.data.gamepad.GamepadProfileStore
import com.aeropad.console.data.gamepad.GamepadVersionStore
import com.aeropad.console.data.history.ConnectionHistoryStore
import com.aeropad.console.data.hosts.HostProfileStore
import com.aeropad.console.data.keyboard.KeyboardLayoutStore
import com.aeropad.console.data.keys.CustomComboStore
import com.aeropad.console.data.layout.LayoutRepository
import com.aeropad.console.data.macros.MacroRepository
import com.aeropad.console.data.settings.DataStoreSettings
import com.aeropad.console.data.text.TextToolsStore
import com.aeropad.console.domain.HostTriggerRunner
import com.aeropad.console.domain.KeyboardModifierState
import com.aeropad.console.domain.MacroEngine
import com.aeropad.console.domain.MacroRecorder
import com.aeropad.console.domain.MotionSource
import com.aeropad.console.domain.usecase.ConnectDeviceUseCase
import com.aeropad.console.domain.usecase.DisconnectDeviceUseCase
import com.aeropad.console.domain.usecase.GetBondedDevicesUseCase
import com.aeropad.console.domain.usecase.ObserveConnectionUseCase
import com.aeropad.console.domain.usecase.SendHidActionUseCase
import com.aeropad.console.domain.usecase.StartHidEngineUseCase
import com.aeropad.console.domain.usecase.StopHidEngineUseCase
import com.aeropad.console.haptics.HapticEngine
import com.aeropad.console.hid.HidEngine
import com.aeropad.console.permission.PermissionManager
import com.aeropad.console.sensors.MotionSensorSource
import com.aeropad.console.viewmodel.AirMouseViewModel
import com.aeropad.console.viewmodel.ConnectionHealthViewModel
import com.aeropad.console.viewmodel.ConnectionViewModel
import com.aeropad.console.viewmodel.FullKeyboardViewModel
import com.aeropad.console.viewmodel.GamepadBuilderViewModel
import com.aeropad.console.viewmodel.HostLayoutsViewModel
import com.aeropad.console.viewmodel.LayoutEditorViewModel
import com.aeropad.console.viewmodel.LayoutsViewModel
import com.aeropad.console.viewmodel.MacrosViewModel
import com.aeropad.console.viewmodel.MyLayoutViewModel
import com.aeropad.console.viewmodel.PcComboViewModel
import com.aeropad.console.viewmodel.RemoteControlViewModel
import com.aeropad.console.viewmodel.SettingsViewModel
import com.aeropad.console.viewmodel.TextToolsViewModel
import com.aeropad.console.viewmodel.VoiceInputViewModel
import com.aeropad.console.voice.VoiceInputManager

/** Explicit application-scoped dependencies. No runtime reflection or generated DI code. */
object StudioGraph : ViewModelProvider.Factory {
    private lateinit var context: Context
    fun initialize(application: Context) { context = application.applicationContext }
    private val database by lazy { StudioDatabase(context) }
    val bluetoothDeviceScanner: BluetoothDeviceScanner by lazy { BluetoothDeviceScanner(context, permissionManager) }
    val hostTriggerRunner: HostTriggerRunner by lazy { HostTriggerRunner(hidEngine, hostProfileStore, macroEngine) }
    val keyboardModifierState: KeyboardModifierState by lazy { KeyboardModifierState() }
    val macroEngine: MacroEngine by lazy { MacroEngine(macroRepository, sendHidActionUseCase) }
    val macroRecorder: MacroRecorder by lazy { MacroRecorder() }
    val motionSource: MotionSource by lazy { MotionSource(context) }
    val hapticEngine: HapticEngine by lazy { HapticEngine(context) }
    val hidEngine: com.aeropad.console.domain.HidRuntime by lazy {
        HidEngine(context, permissionManager, connectionHistoryStore, dataStoreSettings)
    }
    val permissionManager: PermissionManager by lazy { PermissionManager(context) }
    val motionSensorSource: MotionSensorSource by lazy { MotionSensorSource(context, dataStoreSettings) }
    val gamepadProfileRepository: GamepadProfileRepository by lazy { GamepadProfileRepository(database.gamepads) }
    val gamepadProfileStore: GamepadProfileStore by lazy { GamepadProfileStore(context) }
    val gamepadVersionStore: GamepadVersionStore by lazy { GamepadVersionStore(context) }
    val connectionHistoryStore: ConnectionHistoryStore by lazy { ConnectionHistoryStore(context) }
    val hostProfileStore: HostProfileStore by lazy { HostProfileStore(context) }
    val keyboardLayoutStore: KeyboardLayoutStore by lazy { KeyboardLayoutStore(context) }
    val customComboStore: CustomComboStore by lazy { CustomComboStore(context) }
    val layoutRepository: LayoutRepository by lazy { LayoutRepository(database.layouts) }
    val macroRepository: MacroRepository by lazy { MacroRepository(database.macros) }
    val dataStoreSettings: DataStoreSettings by lazy { DataStoreSettings(context) }
    val textToolsStore: TextToolsStore by lazy { TextToolsStore(context) }
    val observeConnectionUseCase: ObserveConnectionUseCase by lazy { ObserveConnectionUseCase(hidEngine) }
    val startHidEngineUseCase: StartHidEngineUseCase by lazy { StartHidEngineUseCase(hidEngine) }
    val stopHidEngineUseCase: StopHidEngineUseCase by lazy { StopHidEngineUseCase(hidEngine) }
    val connectDeviceUseCase: ConnectDeviceUseCase by lazy { ConnectDeviceUseCase(hidEngine) }
    val disconnectDeviceUseCase: DisconnectDeviceUseCase by lazy { DisconnectDeviceUseCase(hidEngine) }
    val getBondedDevicesUseCase: GetBondedDevicesUseCase by lazy { GetBondedDevicesUseCase(hidEngine) }
    val sendHidActionUseCase: SendHidActionUseCase by lazy { SendHidActionUseCase(hidEngine, macroRecorder) }
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
        when (modelClass) {
            AirMouseViewModel::class.java -> AirMouseViewModel(motionSensorSource, observeConnectionUseCase, sendHidActionUseCase)
            ConnectionHealthViewModel::class.java -> ConnectionHealthViewModel(context, hidEngine, sendHidActionUseCase, dataStoreSettings, connectionHistoryStore)
            ConnectionViewModel::class.java -> ConnectionViewModel(observeConnectionUseCase, startHidEngineUseCase, connectDeviceUseCase, disconnectDeviceUseCase, getBondedDevicesUseCase, hidEngine, permissionManager, bluetoothDeviceScanner, hostProfileStore)
            FullKeyboardViewModel::class.java -> FullKeyboardViewModel(keyboardLayoutStore, keyboardModifierState, observeConnectionUseCase, sendHidActionUseCase)
            GamepadBuilderViewModel::class.java -> GamepadBuilderViewModel(gamepadProfileRepository, observeConnectionUseCase, sendHidActionUseCase, motionSensorSource, hapticEngine, gamepadVersionStore, dataStoreSettings)
            HostLayoutsViewModel::class.java -> HostLayoutsViewModel(hostProfileStore, layoutRepository, macroRepository)
            LayoutEditorViewModel::class.java -> LayoutEditorViewModel(layoutRepository, sendHidActionUseCase, dataStoreSettings, macroEngine, macroRepository, extras.createSavedStateHandle())
            LayoutsViewModel::class.java -> LayoutsViewModel(layoutRepository, observeConnectionUseCase, sendHidActionUseCase, dataStoreSettings, macroEngine)
            MacrosViewModel::class.java -> MacrosViewModel(macroRepository, macroEngine, macroRecorder, observeConnectionUseCase)
            MyLayoutViewModel::class.java -> MyLayoutViewModel(layoutRepository, hostProfileStore, customComboStore, sendHidActionUseCase, hidEngine, dataStoreSettings, macroEngine)
            PcComboViewModel::class.java -> PcComboViewModel(keyboardLayoutStore, dataStoreSettings, observeConnectionUseCase, sendHidActionUseCase, layoutRepository)
            RemoteControlViewModel::class.java -> RemoteControlViewModel(keyboardModifierState, observeConnectionUseCase, sendHidActionUseCase, dataStoreSettings, motionSource, gamepadProfileStore)
            SettingsViewModel::class.java -> SettingsViewModel(dataStoreSettings, hapticEngine)
            TextToolsViewModel::class.java -> TextToolsViewModel(textToolsStore)
            VoiceInputViewModel::class.java -> VoiceInputViewModel(VoiceInputManager(context), observeConnectionUseCase, sendHidActionUseCase)
            else -> error("No studio model registered for ${modelClass.simpleName}")
        } as T
}

@Composable
inline fun <reified T : ViewModel> studioViewModel(): T = viewModel(factory = StudioGraph)

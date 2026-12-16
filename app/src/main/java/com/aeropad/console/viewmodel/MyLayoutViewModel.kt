package com.aeropad.console.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeropad.console.data.keys.CustomComboStore
import com.aeropad.console.data.layout.LayoutRepository
import com.aeropad.console.data.layout.LayoutProfile
import com.aeropad.console.data.hosts.HostProfiles
import com.aeropad.console.domain.HidController
import com.aeropad.console.domain.KeyPlacement
import com.aeropad.console.domain.MacroEngine
import com.aeropad.console.domain.SettingsStore
import com.aeropad.console.domain.WidgetInteractor
import com.aeropad.console.domain.usecase.SendHidActionUseCase
import com.aeropad.console.model.HidAction
import com.aeropad.console.model.HidConnectionState
import com.aeropad.console.model.MouseSettings
import com.aeropad.console.model.keys.KeyCatalog
import com.aeropad.console.model.keys.NamedCombo
import com.aeropad.console.model.widgets.LayoutSpec
import com.aeropad.console.model.widgets.WidgetAction
import com.aeropad.console.model.widgets.WidgetSpec
import com.aeropad.console.model.widgets.WidgetStyle
import com.aeropad.console.model.widgets.WidgetType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Multi-device profiles: the "My Layout" surface. The layout shown is
 * whatever the CURRENTLY CONNECTED host has bound to it — connect the
 * laptop and its panel appears; switch to the TV and its panel appears.
 * Picking a layout while connected also remembers it for that host, so
 * you never rebuild controls per device.
 *
 * Also owns the key pad: adding single keys (A, B, Enter…), adding named
 * combos the user created, and sending them live to the host.
 */

class MyLayoutViewModel constructor(
    private val repository: LayoutRepository,
    private val hosts: HostProfiles,
    private val comboStore: CustomComboStore,
    private val sendAction: SendHidActionUseCase,
    hid: HidController,
    settingsStore: SettingsStore,
    macroEngine: MacroEngine
) : ViewModel() {

    private val mouseSettings: StateFlow<MouseSettings> = settingsStore.mouseSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, MouseSettings())

    /** Live behavior for the rendered layout. */
    val interactor = WidgetInteractor(
        send = { sendAction(it) },
        mouseSettings = { mouseSettings.value },
        runMacro = { macroEngine.play(it) }
    )

    val profiles = repository.observeProfiles()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val hostProfiles = hosts.profiles
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val connectedAddress: StateFlow<String?> = hid.state
        .map { (it as? HidConnectionState.Connected)?.device?.address }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Keep the temporary selection scoped to its host (null = offline editing).
    private val _overrideId = MutableStateFlow<Pair<String?,Long>?>(null)

    private val _profile = MutableStateFlow<LayoutProfile?>(null)

    /** The layout on screen, if any. */
    val layout: StateFlow<LayoutSpec?> = _profile
        .map { it?.spec }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Row id of the layout on screen — needed to save edits back. */
    val currentLayoutId: StateFlow<Long?> = _profile
        .map { it?.id }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** True when the visible layout is a sealed built-in template. */
    val currentIsBuiltIn: StateFlow<Boolean> = _profile
        .map { it?.isBuiltIn == true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** The user's own named shortcuts. */
    val combos: StateFlow<List<NamedCombo>> = comboStore.combos

    private val _message = MutableStateFlow<String?>(null)

    /** One-shot text for the snackbar. Call [consumeMessage] after showing. */
    val message: StateFlow<String?> = _message.asStateFlow()

    fun consumeMessage() { _message.value = null }

    init {
        viewModelScope.launch {
            combine(hostProfiles,connectedAddress,_overrideId,profiles){hs,addr,override,available->
                val bound=hs.firstOrNull{addr!=null && it.address==addr}?.layoutId
                val chosen=override?.takeIf{it.first==addr}?.second ?: bound
                available.find{it.id==chosen}
            }.collect{next->if(_profile.value?.id!=next?.id)interactor.resetSurface();_profile.value=next}
        }
    }

    /** Show a layout now, and remember it for the connected host. */
    private val appendLock=Mutex()
    private var selectionEpoch=0L
    private var lastFork:Pair<Triple<Long,String?,Long>,Long>?=null

    fun show(layoutId: Long) {
        val selected=profiles.value.find {it.id==layoutId} ?: return
        selectionEpoch++;lastFork=null
        if(_profile.value?.id!=selected.id)interactor.resetSurface()
        _profile.value=selected
        _overrideId.value = connectedAddress.value to layoutId
        connectedAddress.value?.let { hosts.bindLayout(it, layoutId) }
    }

    // ------------------------------------------------------------------
    // Live key sending
    // ------------------------------------------------------------------

    /**
     * Send one key press with the given modifier mask. Used by the key pad in
     * "Send" mode, so the pad doubles as a real keyboard instead of only a
     * builder.
     */
    fun playKey(key: Byte, mods: Int) {
        viewModelScope.launch {
            runCatching { sendAction(HidAction.KeyTap(key, (mods and 0xFF).toByte())) }
                .onFailure { _message.value = "Couldn't send — is the host connected?" }
        }
    }

    fun playCombo(combo: NamedCombo) = playKey(combo.key.toByte(), combo.mods)

    // ------------------------------------------------------------------
    // Adding keys to the layout
    // ------------------------------------------------------------------

    /**
     * Add a single-key button to the layout on screen.
     *
     * Built-in templates are never modified in place — the first edit forks
     * them into a personal copy so a user can always go back to the original.
     */
    fun addKeyToLayout(label: String, key: Byte, mods: Int, turbo: Boolean = false) {
        appendKeys(listOf(KeyEntry(label, key, mods, turbo)))
    }

    /** Add a small ready-made group of keys (WASD, arrows, …) in one write. */
    fun addPreset(preset: KeyPreset, turbo: Boolean = false) {
        appendKeys(preset.keys.map { KeyEntry(it.label, it.code, 0, turbo) })
    }

    data class KeyEntry(
        val label: String,
        val key: Byte,
        val mods: Int,
        /** F10 — hold-to-repeat on this key button. */
        val turbo: Boolean = false
    )

    /**
     * One coroutine for the whole batch: the fork of a built-in happens once,
     * every widget is placed, and the layout is written a single time. Two
     * separate writes could interleave and fork the template twice.
     */
    private fun appendKeys(entries: List<KeyEntry>) {
        if(entries.isEmpty())return
        val source=_profile.value ?: run { _message.value="Choose a layout before adding keys.";return }
        val request=Triple(selectionEpoch,connectedAddress.value,source.id)
        fun isCurrent()=selectionEpoch==request.first && connectedAddress.value==request.second
        viewModelScope.launch {
            try {
                appendLock.withLock {
                    if(!isCurrent())return@withLock
                    val id=lastFork?.takeIf {it.first==request}?.second ?: source.id
                    val current=repository.byId(id) ?: run {_message.value="The selected layout no longer exists.";return@withLock}
                    val widgets=current.spec.widgets.toMutableList()
                    for(entry in entries){
                        if(widgets.size>=LayoutSpec.MAX_WIDGETS)break
                        val spot=KeyPlacement.firstFreeThumbFirst(widgets.map {it.frame}) ?: break
                        widgets+=WidgetSpec(id=UUID.randomUUID().toString(),type=WidgetType.BUTTON,frame=spot,
                            style=WidgetStyle(label=entry.label,backgroundColor=KEY_BG),action=WidgetAction.KeyTap(entry.key,(entry.mods and 255).toByte()),turbo=entry.turbo)
                    }
                    val added=widgets.size-current.spec.widgets.size
                    if(added==0){_message.value="This layout is full. Remove a control first.";return@withLock}
                    val name=if(current.isBuiltIn)current.spec.name.take(LayoutSpec.NAME_MAX-7)+" (mine)" else current.spec.name
                    val update=current.spec.copy(name=name,widgets=widgets).sanitized()
                    val row=repository.save(current.id.takeUnless {current.isBuiltIn},update)
                    if(current.isBuiltIn){lastFork=request to row;request.second?.let { hosts.bindLayout(it,row) }}
                    if(isCurrent()){
                        _profile.value=LayoutProfile(row,update,false);_overrideId.value=request.second to row
                        _message.value=if(added<entries.size)"Added $added of ${entries.size} keys. No more free space." else if(added==1)"Added “${entries.first().label}”." else "Added $added keys."
                    }
                }
            } catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;_message.value="Could not save these keys. Check your storage and try again."}
        }
    }

    // ------------------------------------------------------------------
    // Named combos
    // ------------------------------------------------------------------

    /**
     * Save the user's own shortcut. Returns the stored combo, or null when the
     * input was unusable (no key, or no name and no modifiers to describe).
     */
    fun saveCombo(name: String, key: Byte, mods: Int): NamedCombo? {
        val stored = comboStore.save(name, key.toInt(), mods)
        _message.value = when {
            stored == null -> "Pick a key on the pad first."
            else -> "Saved “${stored.displayName()}”."
        }
        return stored
    }

    fun deleteCombo(id: String) {
        comboStore.delete(id)
        _message.value = "Shortcut deleted."
    }

    /** Add a saved combo to the layout as one button. */
    fun addComboToLayout(combo: NamedCombo) {
        val label = combo.name.ifBlank {
            NamedCombo.chord(combo.mods, KeyCatalog.byCode(combo.key.toByte())?.label ?: "?")
        }
        addKeyToLayout(label.take(12), combo.key.toByte(), combo.mods)
    }

    companion object {
        /** Slightly different tint so key buttons read as keys, not actions. */
        const val KEY_BG = 0xFF23305A
    }
}

/** Ready-made key groups the pad can drop in one tap. */
enum class KeyPreset(val title: String, val keys: List<com.aeropad.console.model.keys.KeyDef>) {
    WASD("WASD", listOf(
        com.aeropad.console.model.keys.KeyCatalog.letters.first { it.label == "W" },
        com.aeropad.console.model.keys.KeyCatalog.letters.first { it.label == "A" },
        com.aeropad.console.model.keys.KeyCatalog.letters.first { it.label == "S" },
        com.aeropad.console.model.keys.KeyCatalog.letters.first { it.label == "D" }
    )),
    ARROWS("Arrows", com.aeropad.console.model.keys.KeyCatalog.navigation
        .filter { it.label in setOf("↑", "↓", "←", "→") }),
    ENTER_ESC("Esc + Enter", com.aeropad.console.model.keys.KeyCatalog.navigation
        .filter { it.label in setOf("Esc", "⏎") })
}

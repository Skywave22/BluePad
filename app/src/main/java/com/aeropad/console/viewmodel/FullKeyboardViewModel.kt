package com.aeropad.console.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeropad.console.data.keyboard.KeyboardLayoutStore
import com.aeropad.console.domain.usecase.ObserveConnectionUseCase
import com.aeropad.console.domain.usecase.SendHidActionUseCase
import com.aeropad.console.model.HidAction
import com.aeropad.console.model.keyboard.KeySpec
import com.aeropad.console.model.keyboard.KeyboardLayoutSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Full keyboard driver: renders the persisted board, sends HID on tap
 * (primary) / long-press (secondary), and powers the per-key editor.
 */

class FullKeyboardViewModel constructor(
    private val store: KeyboardLayoutStore,
    private val keyboardModifiers: com.aeropad.console.domain.KeyboardModifierState,
    observeConnection: ObserveConnectionUseCase,
    private val sendAction: SendHidActionUseCase
) : ViewModel() {

    val layout: StateFlow<KeyboardLayoutSpec> = store.layout
        .stateIn(viewModelScope, SharingStarted.Eagerly, KeyboardLayoutSpec())

    val fullMode: StateFlow<Boolean> = store.fullMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // V2 MATRIX 7 b2 — one-handed mode (OFF / LEFT / RIGHT), persisted.
    val oneHanded: StateFlow<com.aeropad.console.data.keyboard.OneHandedMode> =
        store.oneHanded.stateIn(
            viewModelScope, SharingStarted.Eagerly,
            com.aeropad.console.data.keyboard.OneHandedMode.OFF
        )

    fun cycleOneHanded() = viewModelScope.launch {
        val next = when (oneHanded.value) {
            com.aeropad.console.data.keyboard.OneHandedMode.OFF ->
                com.aeropad.console.data.keyboard.OneHandedMode.RIGHT
            com.aeropad.console.data.keyboard.OneHandedMode.RIGHT ->
                com.aeropad.console.data.keyboard.OneHandedMode.LEFT
            com.aeropad.console.data.keyboard.OneHandedMode.LEFT ->
                com.aeropad.console.data.keyboard.OneHandedMode.OFF
        }
        store.setOneHanded(next)
    }

    val isConnected: StateFlow<Boolean> = observeConnection()
        .map { it.isConnected }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Key currently open in the editor sheet (null = none). */
    private val _editingKey = MutableStateFlow<KeySpec?>(null)
    val editingKey: StateFlow<KeySpec?> = _editingKey.asStateFlow()
    private var baseId=""
    private var editingFn=false
    private var originalKey:KeySpec?=null
    private var originalPosition=0
    private val _position=MutableStateFlow(0)
    val position=_position.asStateFlow()
    private val _saving=MutableStateFlow(false)
    val saving=_saving.asStateFlow()
    private val _feedback=MutableStateFlow<String?>(null)
    val feedback=_feedback.asStateFlow()
    fun clearFeedback(){_feedback.value=null}
    val changed get() = originalKey!=_editingKey.value || originalPosition!=_position.value
    val rowSize get() = layout.value.rows.find { row->row.any {it.id==baseId} }?.size ?: 0
    val layerName get() = if(editingFn) "Function layer" else "Base layer"
    fun openKey(key:KeySpec){
        val base=layout.value.findKey(key.id) ?: return
        originalPosition=layout.value.rows.first{row->row.any {it.id==base.id}}.indexOfFirst {it.id==base.id}
        _position.value=originalPosition;baseId=base.id;editingFn=_fnActive.value && base.id in layout.value.fnOverlay
        originalKey=layout.value.effectiveKey(base,editingFn).copy(widthWeight=base.widthWeight);_editingKey.value=originalKey;_feedback.value=null
    }

    /** Edit mode: long-press opens the key editor instead of sending secondary. */
    private val _editMode = MutableStateFlow(false)
    val editMode: StateFlow<Boolean> = _editMode.asStateFlow()

    // ------------------------------------------------------------------
    // V2 MATRIX 7 — FN layer (latched: tap FN chip, next taps use overlay;
    // stays on until toggled off, like phone symbol layers)
    // ------------------------------------------------------------------
    private val _fnActive = MutableStateFlow(false)
    val fnActive: StateFlow<Boolean> = _fnActive.asStateFlow()
    fun toggleFn() { _fnActive.value = !_fnActive.value }

    // ------------------------------------------------------------------
    // Input
    // ------------------------------------------------------------------

    /** Latch/caps state for the board UI. */
    val modifiers: kotlinx.coroutines.flow.StateFlow<
        com.aeropad.console.domain.KeyboardModifierState.Ui
        > = keyboardModifiers.state

    fun toggleModifier(mod: Byte) = keyboardModifiers.toggle(mod)
    fun clearModifiers() = keyboardModifiers.clear()
    fun toggleCaps() = keyboardModifiers.toggleCaps()

    private val contacts = com.aeropad.console.domain.BoardContacts()
    private val _heldMask = MutableStateFlow(0)
    val heldMask = _heldMask.asStateFlow()
    fun contact(key: KeySpec, down: Boolean) {
        if (down) {
            val effective = layout.value.effectiveKey(key, _fnActive.value)
            val mask = effective.modifiers.toInt() or keyboardModifiers.mask
            contacts.press(key.id,effective.keyCode,mask.toByte())
            if (effective.keyCode != com.aeropad.console.model.HidKeys.NONE && keyboardModifiers.mask != 0) keyboardModifiers.consume()
        } else contacts.release(key.id)
        _heldMask.value = contacts.physicalMask
        sendAction(contacts.frame(keyboardModifiers.capsLock).copy(matchPrintedCase=true))
    }
    fun releaseContacts() {
        if (contacts.empty) return
        contacts.clear(); _heldMask.value = 0
        sendAction(HidAction.KeyboardFrame())
    }
    override fun onCleared() { releaseContacts(); super.onCleared() }

    /**
     * Round 15 — a modifier key on the board (Ctrl/Shift/Alt/Win have
     * `keyCode == NONE` and a modifier bit) now LATCHES instead of tapping.
     *
     * It used to send `KeyTap(NONE, SHIFT)`: modifier down and released inside
     * the same ~8 ms, so the host never saw a held modifier and Ctrl+ / Shift+ /
     * Alt+ could not be produced from this board at all. Likewise Caps Lock now
     * toggles a tracked state so the letters can show the case you will get.
     */
    fun tap(key: KeySpec) {
        if(_editMode.value){openKey(key);return}
        // V2 M7 — resolve through the FN overlay first (pure, unit-tested).
        val effective = layout.value.effectiveKey(key, _fnActive.value)
        val usage = effective.consumerUsage
        val text = effective.typeText

        // A bare modifier key: latch it.
        if (usage == null && text.isNullOrEmpty() &&
            effective.keyCode == com.aeropad.console.model.HidKeys.NONE &&
            effective.modifiers.toInt() != 0
        ) {
            keyboardModifiers.toggle(effective.modifiers)
            return
        }

        // Caps: a local case switch, deliberately NOT the host's CAPS_LOCK.
        //
        // Never toggle the user's host-wide Caps Lock. Keep the board's local
        // case preference and compensate for reported host LEDs at the HID boundary.
        if (usage == null && text.isNullOrEmpty() &&
            effective.keyCode == com.aeropad.console.model.HidKeys.CAPS_LOCK
        ) {
            keyboardModifiers.toggleCaps()
            return
        }

        val latch = keyboardModifiers.mask
        val reportModifiers = com.aeropad.console.domain.BoardInput.modifiers(effective.keyCode, effective.modifiers.toInt() or latch, keyboardModifiers.capsLock)
        when {
            usage != null -> sendAction(HidAction.MediaTap(usage))
            !text.isNullOrEmpty() -> sendAction(HidAction.TypeText(text))
            else -> sendAction(
                HidAction.KeyTap(
                    effective.keyCode,
                    reportModifiers,
                    matchPrintedCase = true
                )
            )
        }
        if (latch != 0) keyboardModifiers.consume()
    }

    fun longPress(key: KeySpec) {
        if (_editMode.value) {
            openKey(key)
            return
        }
        val effective=layout.value.effectiveKey(key,_fnActive.value)
        val secondary = effective.secondaryKeyCode ?: return
        sendAction(
            HidAction.KeyTap(
                secondary,
                ((effective.secondaryModifiers.toInt() or keyboardModifiers.mask) and 0xFF).toByte()
            )
        )
        if (keyboardModifiers.mask != 0) keyboardModifiers.consume()
    }

    // ------------------------------------------------------------------
    // Modes / editor
    // ------------------------------------------------------------------

    fun setFullMode(value: Boolean) = viewModelScope.launch { store.setFullMode(value) }

    fun toggleEditMode() {
        _editMode.value = !_editMode.value
        if (!_editMode.value) _editingKey.value = null
    }

    fun closeEditor() { if(!_saving.value){_editingKey.value=null;originalKey=null;_feedback.value=null} }

    fun commitEditor(addFavorite:Boolean=false){
        val draft=_editingKey.value ?: return
        if(_saving.value || draft.label.isBlank())return
        val id=baseId;val place=_position.value;val fn=editingFn
        _saving.value=true
        viewModelScope.launch {
            try {
                store.change { board->
                    checkNotNull(board.findKey(id));val next=board.applyKeyEdit(id,draft,place,fn)
                    if(addFavorite && next.favorites.none{it.sameBinding(draft)}){
                        check(next.favorites.size<KeyboardLayoutSpec.FAVORITES_MAX)
                        next.copy(favorites=next.favorites+draft.copy(id="fav-"+UUID.randomUUID()).sanitized())
                    }else next
                }
                _editingKey.value=null;originalKey=null;_feedback.value=null
            }catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;_feedback.value="Could not save this key. Your draft is still open."}
            finally{_saving.value=false}
        }
    }

    private fun changeBoard(transform:(KeyboardLayoutSpec)->KeyboardLayoutSpec){viewModelScope.launch {
        try {store.change(transform)}catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;_feedback.value="Could not update the keyboard. Check your storage and try again."}
    }}

    /** Sliders and edits update only the draft; Save commits once. */
    fun updateEditingKey(transform: (KeySpec) -> KeySpec) {
        val target = _editingKey.value ?: return
        if(_saving.value)return
        // Allow a temporarily blank label while replacing its text. Sanitize
        // only on Save, not after each backspace or every slider tick.
        _editingKey.value=transform(target).let {it.copy(label=it.label.take(KeySpec.LABEL_MAX))}
    }

    /** Move the edited key within its row (reposition left/right). */
    fun moveEditingKey(offset: Int) {
        if(!_saving.value && _editingKey.value!=null)_position.value=(_position.value+offset).coerceIn(0,(rowSize-1).coerceAtLeast(0))
    }

    /** Add the edited key (or any combo) to the Favorites row. */
    /**
     * V2 MATRIX 7 — apply a shortcut pack: REPLACES the favorites row with
     * the pack's curated keys (explicit user action from the pack chips;
     * the old favorites are recoverable only by re-adding — communicated
     * in the UI label "Replace favorites").
     */
    fun applyPack(pack: com.aeropad.console.model.keyboard.ShortcutPacks.Pack) {
        changeBoard{it.copy(favorites=pack.keys.take(KeyboardLayoutSpec.FAVORITES_MAX).map(KeySpec::sanitized))}
    }

    fun addToFavorites(key: KeySpec) {
        changeBoard { current->
            if(current.favorites.size>=KeyboardLayoutSpec.FAVORITES_MAX || current.favorites.any{it.sameBinding(key)})current
            else current.copy(favorites=current.favorites+key.copy(id="fav-"+UUID.randomUUID()).sanitized())
        }
    }

    fun removeFavorite(id: String) {
        changeBoard{board->board.copy(favorites=board.favorites.filterNot{it.id==id})}
    }

    /** Create a custom combo key straight into Favorites (e.g. Ctrl+C). */
    fun addComboFavorite(label: String, keyCode: Byte, modifiers: Byte) {
        addToFavorites(
            KeySpec(
                id = "fav-" + UUID.randomUUID().toString(),
                label = label,
                keyCode = keyCode,
                modifiers = modifiers
            )
        )
    }

    fun resetBoard() { releaseContacts();clearModifiers();changeBoard { com.aeropad.console.model.keyboard.DefaultKeyboards.fullQwerty() } }
}

package com.aeropad.console.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeropad.console.domain.VoiceCommandParser
import com.aeropad.console.domain.usecase.ObserveConnectionUseCase
import com.aeropad.console.domain.usecase.SendHidActionUseCase
import com.aeropad.console.model.HidAction
import com.aeropad.console.voice.VoiceInputManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ADV SECTION 4 — Voice input driver.
 *
 * Recognized speech → VoiceCommandParser → either HID actions (voice
 * shortcuts) or text typed to the host via HidAction.TypeText. With
 * confirm-before-send ON, text lands in [pendingText] for user approval.
 */

class VoiceInputViewModel constructor(
    val voice: VoiceInputManager,
    observeConnection: ObserveConnectionUseCase,
    private val sendAction: SendHidActionUseCase
) : ViewModel() {

    val isConnected: StateFlow<Boolean> = observeConnection()
        .map { it.isConnected }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // ----- Options (session-scoped) -----
    private val _language = MutableStateFlow("")
    val language: StateFlow<String> = _language.asStateFlow()
    fun setLanguage(tag: String) { _language.value = tag }

    private val _continuous = MutableStateFlow(false)
    val continuous: StateFlow<Boolean> = _continuous.asStateFlow()
    fun setContinuous(v: Boolean) { _continuous.value = v }

    private val _preferOffline = MutableStateFlow(false)
    val preferOffline: StateFlow<Boolean> = _preferOffline.asStateFlow()
    fun setPreferOffline(v: Boolean) { _preferOffline.value = v }

    private val _confirmBeforeSend = MutableStateFlow(true)
    val confirmBeforeSend: StateFlow<Boolean> = _confirmBeforeSend.asStateFlow()
    fun setConfirmBeforeSend(v: Boolean) { _confirmBeforeSend.value = v }

    private val _commandsEnabled = MutableStateFlow(true)
    val commandsEnabled: StateFlow<Boolean> = _commandsEnabled.asStateFlow()
    fun setCommandsEnabled(v: Boolean) { _commandsEnabled.value = v }

    private val _manualPunctuation = MutableStateFlow(false)
    val manualPunctuation: StateFlow<Boolean> = _manualPunctuation.asStateFlow()
    fun setManualPunctuation(v: Boolean) { _manualPunctuation.value = v }

    // ----- Results -----
    /** Text awaiting user confirmation (confirm-before-send mode). */
    private val _pendingText = MutableStateFlow<String?>(null)
    val pendingText: StateFlow<String?> = _pendingText.asStateFlow()

    /** Last thing actually sent (text or command description). */
    private val _lastSent = MutableStateFlow("")
    val lastSent: StateFlow<String> = _lastSent.asStateFlow()

    private val _pendingCommand=MutableStateFlow<VoiceCommandParser.Parsed.Actions?>(null)
    val pendingCommand=_pendingCommand.asStateFlow()
    private var restart:kotlinx.coroutines.Job?=null
    private var wantMore=false
    private var foreground=false
    private var session:Any?=null
    fun visible(){foreground=true}
    fun hidden(){foreground=false;wantMore=false;restart?.cancel();voice.stop();session=null}
    fun dismiss(){hidden();_pendingCommand.value=null;_pendingText.value=null;_lastSent.value=""}
    private fun continueIfWanted(){
        restart?.cancel()
        if(wantMore && foreground && _continuous.value && _pendingText.value==null && _pendingCommand.value==null)restart=viewModelScope.launch {
            delay(250);if(wantMore && foreground && _continuous.value && session===sendAction.playbackSession())voice.start(_language.value,_preferOffline.value,true)
        }
    }
    init {
        // Route recognizer results through the parser automatically.
        viewModelScope.launch {
            voice.result.collect { text ->
                if (text.isNullOrBlank()) return@collect
                voice.consumeResult()
                if(foreground){handleRecognized(text);continueIfWanted()}
            }
        }
    }

    fun startListening() {
        if(!foreground || _pendingText.value!=null || _pendingCommand.value!=null)return
        restart?.cancel();wantMore=true;session=sendAction.playbackSession()
        voice.start(_language.value,_preferOffline.value,_continuous.value)
    }
    fun finishListening(){wantMore=false;restart?.cancel();voice.finish()}

    private fun handleRecognized(text: String) {
        when (val parsed = VoiceCommandParser.parse(
            text, _commandsEnabled.value, _manualPunctuation.value
        )) {
            is VoiceCommandParser.Parsed.Actions -> {
                if(_confirmBeforeSend.value || session==null || session!==sendAction.playbackSession()) _pendingCommand.value=parsed
                else {parsed.actions.forEach {sendAction(it)};_lastSent.value=parsed.description}
            }
            is VoiceCommandParser.Parsed.Text -> {
                if (parsed.text.isBlank()) return
                if (_confirmBeforeSend.value || session==null || session!==sendAction.playbackSession() || parsed.text.any{com.aeropad.console.hid.CharToHidMapper.map(it)==null}) {
                    _pendingText.value = parsed.text
                } else {
                    typeNow(parsed.text)
                }
            }
        }
    }

    fun confirmPending() {
        if(!foreground || sendAction.playbackSession()==null)return
        _pendingText.value?.let {if(it.isBlank() || it.any{c->com.aeropad.console.hid.CharToHidMapper.map(c)==null})return;typeNow(it)}
        _pendingCommand.value?.let {p->p.actions.forEach{sendAction(it)};_lastSent.value=p.description}
        _pendingText.value=null;_pendingCommand.value=null;continueIfWanted()
    }
    fun editPending(newText: String) { _pendingText.value = newText.take(2000) }
    fun discardPending(){_pendingText.value=null;_pendingCommand.value=null;continueIfWanted()}

    private fun typeNow(text: String) {
        sendAction(HidAction.TypeText(text))
        _lastSent.value = text
    }

    override fun onCleared() {
        dismiss()
        super.onCleared()
    }
}

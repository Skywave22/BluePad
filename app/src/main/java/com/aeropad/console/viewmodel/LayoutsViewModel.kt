package com.aeropad.console.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeropad.console.data.layout.LayoutProfile
import com.aeropad.console.data.layout.LayoutRepository
import com.aeropad.console.domain.MacroEngine
import com.aeropad.console.domain.SettingsStore
import com.aeropad.console.domain.WidgetInteractor
import com.aeropad.console.domain.usecase.ObserveConnectionUseCase
import com.aeropad.console.domain.usecase.SendHidActionUseCase
import com.aeropad.console.model.MouseSettings
import com.aeropad.console.model.widgets.LayoutSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.aeropad.console.diagnostics.Timber

/**
 * Drives the Layouts list + the layout player (use mode).
 * Playback behavior is delegated to WidgetInteractor (shared with the
 * editor's preview mode). Also handles create/duplicate/delete and
 * JSON import/export.
 */

class LayoutsViewModel constructor(
    private val repository: LayoutRepository,
    observeConnection: ObserveConnectionUseCase,
    sendAction: SendHidActionUseCase,
    settingsStore: SettingsStore,
    private val macroEngine: MacroEngine
) : ViewModel() {

    val profiles: StateFlow<List<LayoutProfile>> = repository.observeProfiles()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // SECTION 2 — profile list search/filter (name, category, notes).
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    fun setSearchQuery(q: String) { _searchQuery.value = q }

    /** Profiles filtered by the search query, grouped by category. */
    val filteredProfiles: StateFlow<List<LayoutProfile>> =
        kotlinx.coroutines.flow.combine(profiles, _searchQuery) { list, q ->
            if (q.isBlank()) list
            else list.filter {
                it.spec.name.contains(q, true) ||
                    it.spec.category.contains(q, true) ||
                    it.spec.notes.contains(q, true)
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val isConnected: StateFlow<Boolean> = observeConnection()
        .map { it.isConnected }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val mouseSettings: StateFlow<MouseSettings> = settingsStore.mouseSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, MouseSettings())

    /** Shared use-mode behavior. */
    val interactor = WidgetInteractor(
        send = { sendAction(it) },
        mouseSettings = { mouseSettings.value },
        runMacro = { macroEngine.play(it) }
    )

    private val _activeProfile = MutableStateFlow<LayoutProfile?>(null)
    val activeProfile: StateFlow<LayoutProfile?> = _activeProfile.asStateFlow()

    /** One-shot user messages (import errors etc.). Null = nothing to show. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** JSON produced by an export request; UI writes it to the picked file. */
    private val _exportPayload = MutableStateFlow<Pair<String, String>?>(null) // (suggestedName, json)
    val exportPayload: StateFlow<Pair<String, String>?> = _exportPayload.asStateFlow()

    init {
        viewModelScope.launch { repository.seedIfEmpty() }
    }

    // ------------------------------------------------------------------
    // Player
    // ------------------------------------------------------------------

    fun openProfile(id: Long) {
        val chosen=profiles.value.find {it.id==id}
        if(chosen!=null) {interactor.resetSurface();_activeProfile.value=chosen} else _message.value="This layout is no longer in your collection."
    }

    fun closeProfile() {
        _activeProfile.value = null
    }

    /**
     * Combo-profile switching: swipe left/right in the player moves to the
     * next/previous saved layout (wraps around).
     */
    fun switchProfile(direction: Int) {
        val list = profiles.value
        if (list.size < 2) return
        val currentId = _activeProfile.value?.id ?: return
        val index = list.indexOfFirst { it.id == currentId }
        if (index < 0) return
        val next = list[(index + direction + list.size) % list.size]
        interactor.resetSurface()
        _activeProfile.value = next
    }

    // ------------------------------------------------------------------
    // Management
    // ------------------------------------------------------------------

    /** Create an empty layout; returns via [onCreated] with the new row id. */
    fun createNew(onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            runCatching {
                repository.save(null, LayoutSpec(name = "My layout"))
            }.onSuccess(onCreated)
                .onFailure { Timber.e(it, "create layout failed") }
        }
    }

    /** R1 + R3 — Create a new layout pre-populated from a built-in template. */
    fun createFromTemplate(template: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val spec = when (template) {
                "gamepad" -> repository.starterGamepadLayout().copy(name = "Custom Gamepad")
                "pc_combo", "combo" -> repository.starterTrackpadCombo().copy(name = "PC Combo")
                "media" -> repository.starterMediaRemote().copy(name = "Media Remote")
                else -> LayoutSpec(name = "My layout")
            }
            runCatching { repository.save(null, spec) }
                .onSuccess(onCreated)
                .onFailure { Timber.e(it, "create template layout failed") }
        }
    }

    fun createNamed(name: String, template: String, onDone: (Long?) -> Unit) {
        viewModelScope.launch {
            val spec = when (template) {
                "pc_combo" -> repository.starterTrackpadCombo()
                "gamepad" -> repository.starterGamepadLayout()
                "media" -> repository.starterMediaRemote()
                else -> LayoutSpec(name = "Untitled layout")
            }
            val id = runCatching { repository.save(null, spec.copy(name = name.trim().take(LayoutSpec.NAME_MAX).ifBlank { "My layout" })) }.getOrNull()
            if (id == null) _message.value = "Layout could not be saved. Check available storage and retry."
            onDone(id)
        }
    }

    fun duplicate(id: Long) {
        viewModelScope.launch {
            runCatching {
                val profile = repository.byId(id) ?: return@launch
                repository.save(null, profile.spec.copy(name = profile.spec.name.take(LayoutSpec.NAME_MAX-7) + " (copy)"))
            }.onSuccess { _message.value="Layout duplicated." }.onFailure { _message.value="Could not duplicate this layout.";Timber.e(it, "duplicate failed") }
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            runCatching { repository.delete(id) }
                .onSuccess { _message.value="Layout deleted." }.onFailure { _message.value="Could not delete this layout.";Timber.e(it, "delete failed") }
        }
    }

    // ------------------------------------------------------------------
    // Import / export
    // ------------------------------------------------------------------

    /** Prepare export: UI opens a file picker, then calls consumeExport(). */
    fun requestExport(id: Long) {
        viewModelScope.launch {
            val profile = repository.byId(id)
            val json = repository.exportJson(id)
            if (profile != null && json != null) {
                val fileName = profile.spec.name
                    .replace(Regex("[^A-Za-z0-9 _-]"), "")
                    .ifBlank { "layout" }
                    .replace(' ', '_') + ".bplayout.json"
                _exportPayload.value = fileName to json
            } else {
                _message.value = "Export failed - layout not found."
            }
        }
    }

    fun consumeExport() { _exportPayload.value = null }

    /** Import raw JSON text read from a user-picked file. */
    fun importFromJson(raw: String?) {
        viewModelScope.launch {
            if (raw.isNullOrBlank()) {
                _message.value = "Import failed - file was empty."
                return@launch
            }
            try {
                val newId=repository.importJson(raw)
                _message.value=if(newId!=null) "Layout imported." else "This file is not an AeroPad layout. Choose a .bplayout.json export."
            } catch(e:Exception) {
                if(e is kotlinx.coroutines.CancellationException)throw e
                _message.value="Could not save the imported layout. Check available storage."
            }
        }
    }

    fun consumeMessage() { _message.value = null }
}

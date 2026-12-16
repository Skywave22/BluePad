package com.aeropad.console.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeropad.console.data.macros.Macro
import com.aeropad.console.data.macros.MacroRepository
import com.aeropad.console.domain.MacroEngine
import com.aeropad.console.domain.MacroRecorder
import com.aeropad.console.domain.usecase.ObserveConnectionUseCase
import com.aeropad.console.model.macros.MacroSpec
import com.aeropad.console.model.macros.MacroStep
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.aeropad.console.diagnostics.Timber

/**
 * Macros hub: list stored macros, build/edit step sequences, test-play.
 *
 * The editor works on an in-memory draft (spec + optional row id); Save
 * persists through the sanitizing repository.
 */

class MacrosViewModel constructor(
    private val repository: MacroRepository,
    private val engine: MacroEngine,
    private val recorder: MacroRecorder,
    observeConnection: ObserveConnectionUseCase
) : ViewModel() {

    /** Live recorder state for the REC banner. */
    val isRecording = recorder.recording
    val recordedSteps = recorder.stepCount

    val macros: StateFlow<List<Macro>> = repository.observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val isConnected: StateFlow<Boolean> = observeConnection()
        .map { it.isConnected }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Draft being edited; null = list view. */
    private val _draft = MutableStateFlow<Pair<Long?, MacroSpec>?>(null)
    val draft: StateFlow<Pair<Long?, MacroSpec>?> = _draft.asStateFlow()
    private var baseline: MacroSpec?=null
    val hasDraftChanges get() = _draft.value?.second?.let {it!=baseline} == true
    private val _saving=MutableStateFlow(false)
    val saving=_saving.asStateFlow()
    private val _notice=MutableStateFlow<String?>(null)
    val notice=_notice.asStateFlow()
    fun consumeNotice(){_notice.value=null}

    // ------------------------------------------------------------------
    // List actions
    // ------------------------------------------------------------------

    fun newMacro() {
        val spec=MacroSpec(name="New macro");baseline=spec;_draft.value=null to spec
    }

    /** SECTION 3A — Recorder: arm capture; user then plays any screen. */
    fun startRecording() {
        recorder.start()
    }

    /** Stop and open the captured sequence as an editable draft. */
    fun stopRecording() {
        val steps = recorder.stop()
        if(steps.isEmpty()){_notice.value="No steps were recorded. Try keyboard, mouse or media inputs, then stop recording.";return}
        baseline=null;_draft.value = null to MacroSpec(name = "Recorded macro", steps = steps)
    }

    fun edit(macro: Macro) {
        baseline=macro.spec;_draft.value = macro.id to macro.spec
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            runCatching { repository.delete(id) }
                .onSuccess { _notice.value="Macro deleted." }.onFailure { _notice.value="Could not delete the macro.";Timber.e(it, "macro delete failed") }
        }
    }

    fun play(id: Long) = engine.play(id)
    // AEROPAD v1.0 #27/#28 — loop playback + panic stop + real running state.
    fun playLooped(id: Long) = engine.playLooped(id)
    fun panicStop() = engine.stop()
    val isRunning: kotlinx.coroutines.flow.StateFlow<Boolean> get() = engine.isRunning
    val progress get() = engine.progress

    // ------------------------------------------------------------------
    // Draft editing
    // ------------------------------------------------------------------

    fun closeDraft() {
        if(!_saving.value){baseline=null;_draft.value=null}
    }

    fun renameDraft(name: String) {
        val (id, spec) = _draft.value ?: return
        _draft.value = id to spec.copy(name = name.take(MacroSpec.NAME_MAX))
    }

    fun addStep(step: MacroStep) {
        val (id, spec) = _draft.value ?: return
        if (spec.steps.size >= MacroSpec.STEPS_MAX) return
        _draft.value = id to spec.copy(steps = spec.steps + step.sanitized())
    }

    fun removeStep(index: Int) {
        val (id, spec) = _draft.value ?: return
        if (index !in spec.steps.indices) return
        _draft.value = id to spec.copy(steps = spec.steps.filterIndexed { i, _ -> i != index })
    }

    fun moveStepUp(index: Int) {
        val (id, spec) = _draft.value ?: return
        if (index !in 1 until spec.steps.size) return
        val steps = spec.steps.toMutableList()
        val tmp = steps[index - 1]; steps[index - 1] = steps[index]; steps[index] = tmp
        _draft.value = id to spec.copy(steps = steps)
    }

    fun moveStepDown(index:Int) { moveStepUp(index+1) }

    /** Test-play the current draft without saving. */
    fun testDraft() {
        _draft.value?.let { engine.playSpec(it.second) }
    }

    fun saveDraft() {
        val (id,spec)=_draft.value ?: return
        if(_saving.value || spec.name.isBlank() || spec.steps.isEmpty())return
        _saving.value=true
        viewModelScope.launch {
            try {
                val savedId=repository.save(id,spec)
                val current=_draft.value
                baseline=spec
                if(current?.second==spec){_draft.value=null;_notice.value="Macro saved."}
                else if(current!=null){_draft.value=savedId to current.second;_notice.value="Earlier edits saved. Save again to keep the latest changes."}
            } catch(e:Exception){if(e is kotlinx.coroutines.CancellationException)throw e;_notice.value="Could not save the macro. Your draft is still open."}
            finally {_saving.value=false}
        }
    }
}

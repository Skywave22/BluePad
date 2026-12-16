package com.aeropad.console.domain

import com.aeropad.console.data.macros.MacroRepository
import com.aeropad.console.domain.usecase.SendHidActionUseCase
import com.aeropad.console.model.HidAction
import com.aeropad.console.model.macros.MacroSpec
import com.aeropad.console.model.macros.MacroStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import com.aeropad.console.diagnostics.Timber

/**
 * Macro playback.
 *
 * [expand] is a pure function (unit-tested): MacroStep list → timed HidAction
 * plan. [play] runs the plan on a background scope; only one macro runs at a
 * time (a new play cancels the previous run — prevents runaway loops).
 */

class MacroEngine constructor(
    private val repository: MacroRepository,
    private val sendAction: SendHidActionUseCase
) {

    companion object {
        /** Pause inserted between consecutive steps so hosts keep up. */
        const val INTER_STEP_DELAY_MS = 30L

        /** One entry of the executable plan: optional wait, then optional action. */
        data class PlanEntry(val delayMs: Long, val action: HidAction?)

        /** V2 M2 b2 — hard cap on the expanded plan (repeat/sub-macro can
         *  multiply steps; a plan can never explode past this). */
        const val PLAN_MAX = 512

        /** V2 M2 b2 — max sub-macro nesting depth (A→B→C ok, deeper cut). */
        const val CALL_DEPTH_MAX = 3

        /**
         * Pure expansion of macro steps into an executable plan.
         * Invalid steps (unknown mouse mask, empty text) are skipped, never fatal.
         * [random] is injectable so RandomDelay is deterministic in tests;
         * playback uses the default source. [resolve] looks up sub-macros for
         * RunMacro steps (null = step skipped). Recursion is fully guarded:
         * cycle set + depth cap + PLAN_MAX hard cap — expansion always halts.
         */
        fun expand(
            spec: MacroSpec,
            random: kotlin.random.Random = kotlin.random.Random.Default,
            resolve: (Long) -> MacroSpec? = { null }
        ): List<PlanEntry> {
            val plan = mutableListOf<PlanEntry>()
            expandInto(plan, spec, random, resolve, depth = 0, visiting = mutableSetOf(), budget=intArrayOf(PLAN_MAX*4))
            return plan
        }

        private fun expandInto(
            plan: MutableList<PlanEntry>,
            spec: MacroSpec,
            random: kotlin.random.Random,
            resolve: (Long) -> MacroSpec?,
            depth: Int,
            visiting: MutableSet<Long>,
            budget:IntArray
        ) {
            // V2 M2 b2 — per-step plan boundaries for RepeatLast unrolling.
            val boundaries = mutableListOf<Int>()
            spec.sanitized().steps.forEach { step ->
                if (plan.size >= PLAN_MAX || budget[0]-- <= 0) return   // includes subcalls that expand to zero actions
                boundaries += plan.size
                when (step) {
                    is MacroStep.KeyTap ->
                        plan += PlanEntry(INTER_STEP_DELAY_MS, HidAction.KeyTap(step.key, step.modifiers))
                    is MacroStep.TypeText ->
                        if (step.text.isNotEmpty()) {
                            plan += PlanEntry(INTER_STEP_DELAY_MS, HidAction.TypeText(step.text))
                        }
                    is MacroStep.Media ->
                        plan += PlanEntry(INTER_STEP_DELAY_MS, HidAction.MediaTap(step.usage))
                    is MacroStep.MouseClick ->
                        WidgetActionMapper.maskToButton(step.buttonMask)?.let {
                            plan += PlanEntry(INTER_STEP_DELAY_MS, HidAction.MouseClick(it))
                        }
                    is MacroStep.Delay ->
                        plan += PlanEntry(step.ms, null)
                    // V2 MATRIX 2 — timed key hold: down → wait → release.
                    // KeyRelease is ALWAYS in the plan right after its down,
                    // so even mid-plan cancellation risk is one entry wide
                    // (play() additionally neutralizes on cancel).
                    is MacroStep.KeyHold -> {
                        // Never truncate a hold between its down and release reports.
                        if (plan.size + 2 > PLAN_MAX) return
                        plan += PlanEntry(INTER_STEP_DELAY_MS, HidAction.KeyDown(step.key, step.modifiers))
                        plan += PlanEntry(step.ms, HidAction.KeyRelease)
                    }
                    // V2 MATRIX 2 — humanizer jitter, resolved at expand time.
                    is MacroStep.RandomDelay -> {
                        val span = (step.maxMs - step.minMs).coerceAtLeast(0)
                        val ms = step.minMs + if (span > 0) random.nextLong(span + 1) else 0L
                        plan += PlanEntry(ms, null)
                    }
                    // V2 MATRIX 2 — scroll wheel step.
                    is MacroStep.Scroll ->
                        if (step.amount != 0) {
                            plan += PlanEntry(INTER_STEP_DELAY_MS, HidAction.MouseScroll(step.amount))
                        }
                    // V2 M2 b2 — flat loop: re-append the plan entries the
                    // previous [span] steps generated, (times-1) more times.
                    is MacroStep.RepeatLast -> {
                        // boundaries includes THIS step — look back past it.
                        val prior = boundaries.dropLast(1)
                        if (prior.isNotEmpty()) {
                            val from = prior.getOrElse(prior.size - step.span) { prior.first() }
                            val block = plan.subList(from, plan.size).toList()
                            repeat(step.times - 1) {
                                if (plan.size + block.size <= PLAN_MAX) plan += block
                            }
                        }
                    }
                    // V2 M2 b2 — sub-macro call: inline expansion with cycle
                    // + depth guards (self-call or A→B→A is skipped, logged
                    // by the caller's plan simply not growing).
                    is MacroStep.RunMacro -> {
                        if (depth < CALL_DEPTH_MAX && step.macroId !in visiting) {
                            val sub = resolve(step.macroId)
                            if (sub != null) {
                                visiting += step.macroId
                                expandInto(plan, sub, random, resolve, depth + 1, visiting,budget)
                                visiting -= step.macroId
                            }
                        }
                    }
                }
            }
        }
    }

    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
    private val execution=Mutex()
    private var currentRun:Job?=null
    private val _isRunning=kotlinx.coroutines.flow.MutableStateFlow(false)
    val isRunning:kotlinx.coroutines.flow.StateFlow<Boolean> = _isRunning
    data class Progress(val name:String,val operation:Int,val count:Int,val pass:Int,val passes:Int)
    private val _progress=kotlinx.coroutines.flow.MutableStateFlow<Progress?>(null)
    val progress:kotlinx.coroutines.flow.StateFlow<Progress?> = _progress

    /** Cancel in-flight typing as well as waiting steps. The old run finishes
     * its own release on its original connection before a replacement starts. */
    @Synchronized private fun replaceRun(block:suspend (Any)->Unit) {
        currentRun?.cancel()
        val host=sendAction.playbackSession() ?: return
        currentRun=scope.launch {
            execution.withLock {
                currentCoroutineContext().ensureActive()
                if(sendAction.playbackSession()!==host)return@withLock
                _isRunning.value=true
                try { block(host) }
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){Timber.e(e,"macro playback failed")}
                finally { _progress.value=null;_isRunning.value=false }
            }
        }
    }

    private suspend fun runPlan(host:Any,spec:MacroSpec,macros:Map<Long,MacroSpec>,loops:Int,root:Long?) {
        val plan=expand(spec,resolve={ id->if(id==root)null else macros[id] })
        val count=loops.coerceIn(1,1000)
        var held=false
        try {
            repeat(count){ pass->
                plan.forEachIndexed { index,entry->
                    currentCoroutineContext().ensureActive()
                    if(host!==sendAction.playbackSession())return
                    _progress.value=Progress(spec.name,index+1,plan.size,pass+1,count)
                    if(entry.delayMs>0)delay(entry.delayMs)
                    entry.action?.let { action->
                        if(action is HidAction.KeyDown)held=true
                        if(!sendAction.play(action,host))return
                        if(action==HidAction.KeyRelease)held=false
                    }
                }
            }
        } finally {
            if(held)kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable){sendAction.play(HidAction.KeyRelease,host)}
        }
    }
    fun play(macroId:Long)=playLooped(macroId,1)
    fun playLooped(macroId:Long,maxLoops:Int=100)=replaceRun {host->
        val all=repository.observeAll().first().associate{it.id to it.spec}
        all[macroId]?.let{runPlan(host,it,all,maxLoops,macroId)}
    }
    fun playSpec(spec:MacroSpec)=replaceRun{host->
        val all=if(spec.steps.any{it is MacroStep.RunMacro})repository.observeAll().first().associate{it.id to it.spec} else emptyMap()
        runPlan(host,spec,all,1,null)
    }
    @Synchronized fun stop(){currentRun?.cancel();currentRun=null}
}

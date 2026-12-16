package com.aeropad.console.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aeropad.console.data.macros.MacroRepository
import com.aeropad.console.domain.AutomationCommands
import com.aeropad.console.domain.HidController
import com.aeropad.console.domain.MacroEngine
import com.aeropad.console.domain.SettingsStore
import com.aeropad.console.model.HidAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.aeropad.console.diagnostics.Timber

/**
 * V2 MATRIX 8 b2 — Tasker/automation broadcast receiver.
 *
 * SECURITY MODEL (layered):
 *  1. The Settings toggle "Automation API" is OFF by default — every
 *     broadcast is dropped until the user opts in.
 *  2. Command parsing is total (AutomationCommands.parse) — malformed
 *     extras can't throw.
 *  3. Only four verbs exist: macro / media / type / disconnect. No raw
 *     keycodes, no connect-to-arbitrary-MAC — an automation app can only
 *     trigger things the user has already built or standard media taps.
 *
 * Example (Tasker "Send Intent" / adb):
 *   am broadcast -a com.aeropad.console.AUTOMATION \
 *      -n com.aeropad.console/.service.AutomationReceiver \
 *      --es cmd macro --es name "Open browser"
 */

class AutomationReceiver : BroadcastReceiver() {

    companion object {
        // L4 fix: single shared scope across receiver invocations instead of
        // leaking a new SupervisorJob on every broadcast.
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    val settings: SettingsStore get() = com.aeropad.console.di.StudioGraph.dataStoreSettings
    val macros: MacroRepository get() = com.aeropad.console.di.StudioGraph.macroRepository
    val engine: MacroEngine get() = com.aeropad.console.di.StudioGraph.macroEngine
    val hid: HidController get() = com.aeropad.console.di.StudioGraph.hidEngine

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AutomationCommands.ACTION) return
        val token = intent.getStringExtra(AutomationCommands.EXTRA_TOKEN)
        val command = AutomationCommands.parse(
            cmd = intent.getStringExtra(AutomationCommands.EXTRA_CMD),
            name = intent.getStringExtra(AutomationCommands.EXTRA_NAME),
            key = intent.getStringExtra(AutomationCommands.EXTRA_KEY),
            text = intent.getStringExtra(AutomationCommands.EXTRA_TEXT)
        ) ?: run {
            Timber.w("automation: unparseable command dropped")
            return
        }
        // goAsync: broadcast handlers must return fast; the gate check +
        // macro lookup are suspend work. Result finished within the 10s
        // async window (all operations here are quick local reads/sends).
        val pending = goAsync()
        scope.launch {
            try {
                val app = runCatching { settings.appSettings.first() }.getOrNull()
                if (app == null || !app.automationApi) {
                    Timber.w("automation: API disabled in Settings — dropped")
                    return@launch
                }
                // H2 fix: require matching non-blank secret token in broadcast extras.
                if (!AutomationCommands.verifyToken(app.automationToken, token)) {
                    Timber.w("automation: invalid or missing secret token — dropped")
                    return@launch
                }
                when (command) {
                    is AutomationCommands.Command.PlayMacro -> {
                        val all = runCatching { macros.observeAll().first() }
                            .getOrDefault(emptyList())
                        val match = all.firstOrNull {
                            it.spec.name.equals(command.name, ignoreCase = true)
                        }
                        if (match != null) engine.play(match.id)
                        else Timber.w("automation: macro '%s' not found", command.name)
                    }
                    is AutomationCommands.Command.MediaKey ->
                        hid.send(HidAction.MediaTap(command.usage))
                    is AutomationCommands.Command.TypeText ->
                        hid.send(HidAction.TypeText(command.text))
                    AutomationCommands.Command.Disconnect ->
                        hid.disconnect()
                }
            } catch (t: Throwable) {
                Timber.w(t, "automation command failed")
            } finally {
                pending.finish()
            }
        }
    }
}

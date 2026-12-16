package com.aeropad.console.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.domain.VoiceCommandParser
import com.aeropad.console.viewmodel.VoiceInputViewModel
import com.aeropad.console.voice.VoiceInputManager

/**
 * ADV SECTION 4 — Voice input bottom sheet.
 *
 * Mic permission flow: rationale dialog BEFORE the system prompt (rule 8),
 * graceful denied state, waveform driven by the recognizer's REAL RMS dB
 * stream, text preview with confirm-before-send, language picker, modes,
 * commands help and typed error messages with retry.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun VoiceInputSheet(
    onDismiss: () -> Unit,
    viewModel: VoiceInputViewModel = studioViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.voice.state.collectAsStateWithLifecycle()
    val partial by viewModel.voice.partial.collectAsStateWithLifecycle()
    val rms by viewModel.voice.rmsDb.collectAsStateWithLifecycle()
    val error by viewModel.voice.error.collectAsStateWithLifecycle()
    val pending by viewModel.pendingText.collectAsStateWithLifecycle()
    val command by viewModel.pendingCommand.collectAsStateWithLifecycle()
    val onDevice=remember(viewModel){viewModel.voice.supportsOnDevice}
    val available=remember(viewModel){viewModel.voice.isAvailable}
    val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner,viewModel){
        val observer=androidx.lifecycle.LifecycleEventObserver{_,event->when(event){androidx.lifecycle.Lifecycle.Event.ON_RESUME->viewModel.visible();androidx.lifecycle.Lifecycle.Event.ON_PAUSE->viewModel.hidden();else->Unit}}
        owner.lifecycle.addObserver(observer)
        onDispose{owner.lifecycle.removeObserver(observer);viewModel.dismiss()}
    }
    val lastSent by viewModel.lastSent.collectAsStateWithLifecycle()
    val isConnected by viewModel.isConnected.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val continuous by viewModel.continuous.collectAsStateWithLifecycle()
    val preferOffline by viewModel.preferOffline.collectAsStateWithLifecycle()
    val confirm by viewModel.confirmBeforeSend.collectAsStateWithLifecycle()
    val commands by viewModel.commandsEnabled.collectAsStateWithLifecycle()
    val punctuation by viewModel.manualPunctuation.collectAsStateWithLifecycle()

    var showRationale by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    var startAfterGrant by remember { mutableStateOf(false) }
    LaunchedEffect(startAfterGrant,owner){if(startAfterGrant)owner.lifecycle.withResumed {viewModel.visible();viewModel.startListening();startAfterGrant=false}}

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionDenied = !granted
        if (granted) startAfterGrant=true
    }

    fun micTapped() {
        when {
            state != VoiceInputManager.State.IDLE -> viewModel.finishListening()
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED -> viewModel.startListening()
            else -> showRationale = true   // rationale BEFORE system prompt
        }
    }

    // Rationale dialog (rule 8 — clear explanation before asking).
    if (showRationale) {
        AlertDialog(
            onDismissRequest = { showRationale = false },
            title = { Text("Microphone access") },
            text = {
                Text(
                    "Your system speech service turns speech into text. It may use its network unless you select On-device only. AeroPad does not store audio. Closing this sheet or leaving the app cancels listening."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showRationale = false
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showRationale = false }) { Text("Not now") }
            }
        )
    }

    ModalBottomSheet(onDismissRequest = { viewModel.dismiss(); onDismiss() }) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                "Voice to text",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            if (!isConnected) {
                Text(
                    "Not connected — recognized text can't be typed until you connect.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(10.dp))

            // ---------- Waveform (real RMS dB) + mic button ----------
            val bars=remember {androidx.compose.runtime.mutableStateListOf<Float>().apply{repeat(24){add(0f)}}}
            LaunchedEffect(rms){bars.removeAt(0);bars.add(((rms+2f)/12f).coerceIn(.05f,1f))}
            val active = state == VoiceInputManager.State.LISTENING
            val barColor = if (active) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outline
            Canvas(modifier = Modifier.fillMaxWidth().height(48.dp)) {
                val bw = size.width / bars.size
                bars.forEachIndexed { i, v ->
                    val h = (if (active) v else 0.08f) * size.height
                    drawRect(
                        color = barColor,
                        topLeft = androidx.compose.ui.geometry.Offset(i * bw + bw * 0.2f, (size.height - h) / 2f),
                        size = androidx.compose.ui.geometry.Size(bw * 0.6f, h)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if(!available && !onDevice)Text("No speech recognizer is installed. You can still use the keyboard.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Button(enabled=(if(preferOffline)onDevice else available) && state!=VoiceInputManager.State.PROCESSING && pending==null && command==null,onClick = { micTapped() }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    when (state) {
                        VoiceInputManager.State.IDLE -> "Start dictation"
                        VoiceInputManager.State.STARTING -> "Starting…"
                        VoiceInputManager.State.LISTENING -> "Finish dictation"
                        VoiceInputManager.State.PROCESSING -> "Processing…"
                    }
                )
            }

            // Live partial text.
            if (partial.isNotBlank()) {
                Text(
                    "“$partial”",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            // ---------- Errors (typed, with retry) ----------
            error?.let { e ->
                Spacer(Modifier.height(8.dp))
                Text(e.message, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error)
                if (e.canRetry) {
                    OutlinedButton(
                        onClick = { viewModel.voice.consumeError(); micTapped() },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    ) { Text("Retry") }
                }
            }
            if (permissionDenied) {
                Text(
                    "Microphone permission denied — enable it in system Settings → Apps → AeroPad.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            // ---------- Confirm-before-send preview ----------
            command?.let {p->
                Text("Review command: ${p.description}",style=MaterialTheme.typography.titleSmall,modifier=Modifier.padding(top=10.dp))
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(enabled=isConnected,onClick=viewModel::confirmPending){Text("Run command")};OutlinedButton(onClick=viewModel::discardPending){Text("Discard")}}
            }
            pending?.let { p ->
                val supported=p.all {com.aeropad.console.hid.CharToHidMapper.map(it)!=null}
                if(!supported)Text("This host keyboard layout supports US characters. Edit the preview before sending.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(10.dp))
                Text("Preview — edit then send:", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = p,
                    onValueChange = { viewModel.editPending(it) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Button(
                        onClick = { viewModel.confirmPending() },
                        enabled = isConnected && supported && p.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Type on host") }
                    OutlinedButton(
                        onClick = { viewModel.discardPending() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Discard") }
                }
            }
            if (lastSent.isNotBlank()) {
                Text(
                    "Queued for host: $lastSent",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            Spacer(Modifier.height(12.dp))

            // ---------- Options ----------
            Text("Language", style = MaterialTheme.typography.bodyMedium)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VoiceCommandParser.LANGUAGES.forEach { (tag, name) ->
                    FilterChip(
                        selected = language == tag,
                        onClick = { viewModel.setLanguage(tag) },
                        label = { Text(name) }
                    )
                }
            }
            OptionRow("Confirm before sending", confirm, viewModel::setConfirmBeforeSend)
            OptionRow("Continuous dictation", continuous, viewModel::setContinuous)
            OptionRow(
                "On-device only" + if(!onDevice) " (unavailable)" else "",
                preferOffline, viewModel::setPreferOffline,enabled=onDevice && state==VoiceInputManager.State.IDLE
            )
            OptionRow("Voice commands (\"new line\", \"delete that\")", commands, viewModel::setCommandsEnabled)
            OptionRow("Spoken punctuation (\"comma\" → , )", punctuation, viewModel::setManualPunctuation)

            Text(
                "Commands: new line • delete that • delete N characters • tab • space",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun OptionRow(label: String, value: Boolean, onChange: (Boolean) -> Unit,enabled:Boolean=true) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange,enabled=enabled)
    }
}

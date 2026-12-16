package com.aeropad.console.ui.screens.macros

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.aeropad.console.ui.studio.StudioTopAppBar as TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.model.HidConsumer
import com.aeropad.console.model.HidKeys
import com.aeropad.console.model.HidModifiers
import com.aeropad.console.model.macros.MacroSpec
import com.aeropad.console.model.macros.MacroStep
import com.aeropad.console.ui.components.ScrollableChipRow
import com.aeropad.console.ui.components.GlassCard
import com.aeropad.console.ui.components.NotConnectedBanner
import com.aeropad.console.ui.theme.LocalAppTheme
import com.aeropad.console.viewmodel.MacrosViewModel

/**
 * Macros hub: list + step-sequence editor.
 * Editor: add key/chord/text/media/mouse/delay steps, reorder, delete,
 * test-play live, save to Room. Saved macros are bindable to any custom
 * button via the layout editor's action picker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MacrosScreen(
    onBack: () -> Unit,
    viewModel: MacrosViewModel = studioViewModel()
) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val notification=remember{androidx.compose.material3.SnackbarHostState()}
    androidx.compose.runtime.LaunchedEffect(notice){notice?.let{notification.showSnackbar(it);viewModel.consumeNotice()}}
    var pendingDelete by remember{mutableStateOf<com.aeropad.console.data.macros.Macro?>(null)}
    pendingDelete?.let{m->androidx.compose.material3.AlertDialog(onDismissRequest={pendingDelete=null},title={Text("Delete macro?")},text={Text("Remove “${m.spec.name}”? Buttons bound to this macro will no longer play it.")},confirmButton={androidx.compose.material3.TextButton(onClick={viewModel.delete(m.id);pendingDelete=null}){Text("Delete",color=MaterialTheme.colorScheme.error)}},dismissButton={androidx.compose.material3.TextButton(onClick={pendingDelete=null}){Text("Keep macro")}})}
    if (draft != null) {
        MacroEditor(viewModel,notification)
        return
    }

    val macros by viewModel.macros.collectAsStateWithLifecycle()
    val isConnected by viewModel.isConnected.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val recordedSteps by viewModel.recordedSteps.collectAsStateWithLifecycle()
    val playback by viewModel.progress.collectAsStateWithLifecycle()
    val spec = LocalAppTheme.current

    val recRedColor = Color(0xFFB34456)

    Scaffold(
        snackbarHost={androidx.compose.material3.SnackbarHost(notification)},
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (spec.monoFont) "MACROS" else "Macros",
                        style = if (spec.monoFont) MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace)
                        else MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                actions = {
                    // AEROPAD v1.0 #28 — panic button: instant macro cancel.
                    val isRunning by viewModel.isRunning.collectAsStateWithLifecycle()
                    if (isRunning) {
                        androidx.compose.material3.Button(
                            onClick = { viewModel.panicStop() },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        ) { Text("■ STOP") }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { viewModel.newMacro() },
                containerColor = spec.primary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New macro", tint = spec.onPrimary)
            }
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=9.dp).clip(RoundedCornerShape(15.dp)).background(MaterialTheme.colorScheme.surface).border(.8.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(15.dp)).padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).background(if(isRecording)recRedColor.copy(alpha=.15f) else MaterialTheme.colorScheme.primaryContainer,RoundedCornerShape(10.dp)),contentAlignment=Alignment.Center){Icon(Icons.Rounded.FiberManualRecord,null,Modifier.size(15.dp),tint=if(isRecording)recRedColor else MaterialTheme.colorScheme.primary)}
                Spacer(Modifier.size(10.dp));Column(Modifier.weight(1f)) {
                    Text(if(isRecording)"Recording · $recordedSteps steps" else "Macro recorder",style=MaterialTheme.typography.titleSmall)
                    Text(if(isRecording)"Use a control, then return to stop." else "Capture a sequence of inputs.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.size(6.dp));Button(onClick={if(isRecording)viewModel.stopRecording() else viewModel.startRecording()},shape=RoundedCornerShape(10.dp)) {Text(if(isRecording)"Stop" else "Record")}
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column {
                    NotConnectedBanner(!isConnected)
                    playback?.let { p -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(12.dp)) {
                        com.aeropad.console.ui.studio.CodeLabel("PLAYING · PASS ${p.pass}/${p.passes}",color=MaterialTheme.colorScheme.primary,size=9.sp)
                        Text(p.name,style=MaterialTheme.typography.titleMedium);Text("Action ${p.operation} of ${p.count}",style=MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(7.dp));androidx.compose.material3.LinearProgressIndicator(progress={p.operation.toFloat()/p.count.coerceAtLeast(1)},modifier=Modifier.fillMaxWidth())
                    } }
                    Text(
                        text = if (spec.monoFont)
                            "MACROS ARE STEP SEQUENCES (KEYS, CHORDS, TEXT, DELAYS). BIND ONE TO ANY CUSTOM BUTTON IN THE LAYOUT EDITOR."
                        else
                            "Macros are step sequences (keys, chords, text, delays). " +
                                "Bind one to any custom button in the Layout editor.",
                        style = if (spec.monoFont) MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                        else MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
            // Round 14 — with no macros this screen was a long empty page with a
            // floating + button and no explanation. A first-run empty state says
            // what a macro is and offers the two ways to make one.
            if (macros.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.PlaylistPlay,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "No macros yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Record a sequence of keys on the next screen, or build one " +
                                "step by step with +. Macros can be bound to any button " +
                                "you place in the Layout editor.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
            }
            items(macros, key = { it.id }) { macro ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (spec.monoFont) macro.spec.name.uppercase() else macro.spec.name,
                                style = if (spec.monoFont) MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace)
                                else MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${macro.spec.steps.size} steps  •  id ${macro.id}",
                                style = if (spec.monoFont) MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                                else MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(enabled=isConnected && macro.spec.steps.isNotEmpty(),onClick={viewModel.play(macro.id)}) { Icon(Icons.Rounded.PlayArrow,"Play ${macro.spec.name}") }
                        var menu by remember{mutableStateOf(false)}
                        Box{IconButton(onClick={menu=true}){Icon(Icons.Rounded.MoreVert,"Options for ${macro.spec.name}")}
                            androidx.compose.material3.DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                                androidx.compose.material3.DropdownMenuItem(text={Text("Edit macro")},onClick={menu=false;viewModel.edit(macro)})
                                androidx.compose.material3.DropdownMenuItem(enabled=isConnected && macro.spec.steps.isNotEmpty(),text={Text("Repeat playback")},onClick={menu=false;viewModel.playLooped(macro.id)})
                                androidx.compose.material3.DropdownMenuItem(text={Text("Delete",color=MaterialTheme.colorScheme.error)},onClick={menu=false;pendingDelete=macro})
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}

// ----------------------------------------------------------------------
// Editor
// ----------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MacroEditor(viewModel: MacrosViewModel,notification:androidx.compose.material3.SnackbarHostState) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val (rowId, spec) = draft ?: return
    val themeSpec = LocalAppTheme.current
    var textInput by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var choose by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var leaving by remember {mutableStateOf(false)}
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val connected by viewModel.isConnected.collectAsStateWithLifecycle()
    val running by viewModel.isRunning.collectAsStateWithLifecycle()
    val leave:()->Unit={if(!saving){if(viewModel.hasDraftChanges)leaving=true else viewModel.closeDraft()}}
    androidx.activity.compose.BackHandler(onBack=leave)
    if(leaving) androidx.compose.material3.AlertDialog(onDismissRequest={leaving=false},title={Text("Keep your macro edits?")},text={Text("Your sequence has unsaved changes. Return to editing or discard this draft.")},confirmButton={androidx.compose.material3.TextButton(onClick={leaving=false}){Text("Keep editing")}},dismissButton={androidx.compose.material3.TextButton(onClick={leaving=false;viewModel.closeDraft()}){Text("Discard")}})
    Scaffold(
        snackbarHost={androidx.compose.material3.SnackbarHost(notification)},
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (themeSpec.monoFont) {
                            if (rowId == null) "NEW MACRO" else "EDIT MACRO"
                        } else {
                            if (rowId == null) "New macro" else "Edit macro"
                        },
                        style = if (themeSpec.monoFont) MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace)
                        else MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = leave,enabled=!saving) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { if(running)viewModel.panicStop() else viewModel.testDraft() },enabled=running || (connected && spec.steps.isNotEmpty() && !saving)) {
                        Icon(if(running)Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = if(running)"Stop playback" else "Test-play")
                    }
                    IconButton(onClick = { viewModel.saveDraft() },enabled=spec.name.isNotBlank() && spec.steps.isNotEmpty() && !saving) {
                        Icon(Icons.Rounded.Save, contentDescription = "Save")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = spec.name,
                onValueChange = viewModel::renameDraft,
                label = {
                    Text(
                        if (themeSpec.monoFont) "MACRO NAME" else "Macro name",
                        style = if (themeSpec.monoFont) MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                        else MaterialTheme.typography.bodyMedium
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){com.aeropad.console.ui.studio.CodeLabel("ACTION SEQUENCE",color=MaterialTheme.colorScheme.primary);Text("${spec.steps.size} of ${MacroSpec.STEPS_MAX} steps",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                Button(onClick={choose=true},enabled=spec.steps.size<MacroSpec.STEPS_MAX && !saving,shape=RoundedCornerShape(11.dp)){Icon(Icons.Rounded.Add,null,Modifier.size(16.dp));Spacer(Modifier.size(4.dp));Text("Add step")}
            }
            if(choose) androidx.compose.material3.ModalBottomSheet(onDismissRequest={choose=false},sheetState=androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=MaterialTheme.colorScheme.background) {
            LazyColumn(Modifier.fillMaxWidth(),contentPadding=androidx.compose.foundation.layout.PaddingValues(start=16.dp,end=16.dp,bottom=18.dp)) { item { Column {
            Text(
                text = if (themeSpec.monoFont) "ADD STEP (${spec.steps.size}/${MacroSpec.STEPS_MAX})"
                else "Add step (${spec.steps.size}/${MacroSpec.STEPS_MAX})",
                style = if (themeSpec.monoFont) MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace)
                else MaterialTheme.typography.titleMedium,
                color = themeSpec.primary,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
            )
            com.aeropad.console.ui.studio.CodeLabel("KEYBOARD",Modifier.padding(top=10.dp),size=9.sp)
            StepChipRow(
                entries = listOf(
                    "Enter" to MacroStep.KeyTap(HidKeys.ENTER),
                    "Tab" to MacroStep.KeyTap(HidKeys.TAB),
                    "Esc" to MacroStep.KeyTap(HidKeys.ESCAPE),
                    "Space" to MacroStep.KeyTap(HidKeys.SPACE),
                    "Copy" to MacroStep.KeyTap(HidKeys.C, HidModifiers.LEFT_CTRL),
                    "Paste" to MacroStep.KeyTap(HidKeys.V, HidModifiers.LEFT_CTRL),
                    "Alt+Tab" to MacroStep.KeyTap(HidKeys.TAB, HidModifiers.LEFT_ALT),
                    "Win+D" to MacroStep.KeyTap(HidKeys.D, HidModifiers.LEFT_GUI),
                    "Ctl+Alt+Del" to MacroStep.KeyTap(
                        HidKeys.DELETE,
                        (HidModifiers.LEFT_CTRL.toInt() or HidModifiers.LEFT_ALT.toInt()).toByte()
                    )
                ),
                onAdd = {viewModel.addStep(it);choose=false}
            )
            com.aeropad.console.ui.studio.CodeLabel("MEDIA & POINTER",Modifier.padding(top=8.dp),size=9.sp)
            StepChipRow(
                entries = listOf(
                    "Play/Pause" to MacroStep.Media(HidConsumer.PLAY_PAUSE),
                    "Vol +" to MacroStep.Media(HidConsumer.VOLUME_UP),
                    "Vol −" to MacroStep.Media(HidConsumer.VOLUME_DOWN),
                    "L-click" to MacroStep.MouseClick(0x01),
                    "R-click" to MacroStep.MouseClick(0x02),
                    "Wait 0.5s" to MacroStep.Delay(500),
                    "Wait 1s" to MacroStep.Delay(1000)
                ),
                onAdd = {viewModel.addStep(it);choose=false}
            )
            com.aeropad.console.ui.studio.CodeLabel("HOLD & SCROLL",Modifier.padding(top=8.dp),size=9.sp)
            StepChipRow(
                entries = listOf(
                    "Hold Space 0.5s" to MacroStep.KeyHold(HidKeys.SPACE, ms = 500),
                    "Hold W 1s" to MacroStep.KeyHold(HidKeys.W, ms = 1000),
                    "Hold Shift 1s" to MacroStep.KeyHold(0x00, HidModifiers.LEFT_SHIFT, 1000),
                    "Rnd 0.1–0.3s" to MacroStep.RandomDelay(100, 300),
                    "Rnd 0.5–1.5s" to MacroStep.RandomDelay(500, 1500),
                    "Scroll ↑" to MacroStep.Scroll(3),
                    "Scroll ↓" to MacroStep.Scroll(-3)
                ),
                onAdd = {viewModel.addStep(it);choose=false}
            )
            com.aeropad.console.ui.studio.CodeLabel("REPEAT",Modifier.padding(top=8.dp),size=9.sp)
            StepChipRow(
                entries = listOf(
                    "Repeat last ×2" to MacroStep.RepeatLast(1, 2),
                    "Repeat last ×5" to MacroStep.RepeatLast(1, 5),
                    "Repeat 2 steps ×3" to MacroStep.RepeatLast(2, 3)
                ),
                onAdd = {viewModel.addStep(it);choose=false}
            )
            // Sub-macro palette: every OTHER saved macro is one chip. The
            // macro being edited is excluded (self-call = infinite intent;
            // engine guards anyway, but don't even offer it).
            val allMacros by viewModel.macros.collectAsStateWithLifecycle()
            val subEntries = allMacros
                .filter { it.id != rowId }
                .take(8)
                .map { m -> "▶ ${m.spec.name.take(14)}" to MacroStep.RunMacro(m.id) as MacroStep }
            if (subEntries.isNotEmpty()) {
                com.aeropad.console.ui.studio.CodeLabel("SAVED MACROS",Modifier.padding(top=8.dp),size=9.sp)
                StepChipRow(entries = subEntries, onAdd = { viewModel.addStep(it);choose=false })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it.take(MacroSpec.TEXT_MAX) },
                    label = {
                        Text(
                            if (themeSpec.monoFont) "TEXT STEP" else "Text step",
                            style = if (themeSpec.monoFont) MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                            else MaterialTheme.typography.bodyMedium
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.size(8.dp))
                AssistChip(
                    onClick = {
                        if (textInput.isNotBlank()) {
                            viewModel.addStep(MacroStep.TypeText(textInput))
                            textInput = "";choose=false
                        }
                    },
                    enabled=textInput.isNotBlank(),
                    label = { Text(if (themeSpec.monoFont) "ADD" else "Add") }
                )
            }

            } } }
            }
            // ---------- Step list ----------
            Text(
                text = if (themeSpec.monoFont) "STEPS" else "Steps",
                style = if (themeSpec.monoFont) MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace)
                else MaterialTheme.typography.titleMedium,
                color = themeSpec.primary,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if(spec.steps.isEmpty()) item {Column(Modifier.fillMaxWidth().padding(vertical=28.dp),horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.AutoMirrored.Rounded.PlaylistPlay,null,Modifier.size(34.dp),tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.height(7.dp));Text("Your sequence starts here",style=MaterialTheme.typography.titleMedium);Text("Add a key, a media command, text or a delay.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
                itemsIndexed(spec.steps) { index, step ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}. ${stepLabel(step)}",
                                style = if (themeSpec.monoFont) MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                                else MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(enabled=index<spec.steps.lastIndex && !saving,onClick={viewModel.moveStepDown(index)}){Icon(Icons.Rounded.ArrowDownward,"Move step ${index+1} down",Modifier.size(17.dp))}
                            IconButton(enabled=index>0 && !saving,onClick = { viewModel.moveStepUp(index) }) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { viewModel.removeStep(index) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun StepChipRow(
    entries: List<Pair<String, MacroStep>>,
    onAdd: (MacroStep) -> Unit
) {
    val themeSpec = LocalAppTheme.current
ScrollableChipRow(modifier = Modifier.padding(vertical = 2.dp)) {
        entries.forEach { (label, step) ->
            AssistChip(
                onClick = { onAdd(step) },
                label = {
                    Text(
                        text = if (themeSpec.monoFont) label.uppercase() else label,
                        style = if (themeSpec.monoFont) MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace)
                        else MaterialTheme.typography.labelLarge
                    )
                }
            )
        }
    }
}

private fun stepLabel(step: MacroStep): String = when (step) {
    is MacroStep.KeyTap -> {
        val mods = mutableListOf<String>()
        val m = step.modifiers.toInt()
        if (m and 0x01 != 0) mods += "Ctrl"
        if (m and 0x02 != 0) mods += "Shift"
        if (m and 0x04 != 0) mods += "Alt"
        if (m and 0x08 != 0) mods += "Win"
        val prefix = if (mods.isEmpty()) "" else mods.joinToString("+") + "+"
        "Key: " + prefix + "0x%02X".format(step.key)
    }
    is MacroStep.TypeText -> "Type: \"${step.text.take(30)}${if (step.text.length > 30) "…" else ""}\""
    is MacroStep.Media -> "Media: 0x%04X".format(step.usage)
    is MacroStep.MouseClick -> "Mouse: " + when (step.buttonMask) {
        0x01 -> "left click"; 0x02 -> "right click"; 0x04 -> "middle click"; else -> "?"
    }
    is MacroStep.Delay -> "Wait ${step.ms} ms"
    // V2 MATRIX 2 — new step types.
    is MacroStep.KeyHold -> "Hold 0x%02X for %d ms".format(step.key, step.ms)
    is MacroStep.RandomDelay -> "Wait ${step.minMs}–${step.maxMs} ms (random)"
    is MacroStep.Scroll -> if (step.amount > 0) "Scroll up ${step.amount}" else "Scroll down ${-step.amount}"
    // V2 MATRIX 2 b2 — flow steps.
    is MacroStep.RepeatLast -> "Repeat last ${step.span} step${if (step.span > 1) "s" else ""} ×${step.times}"
    is MacroStep.RunMacro -> "Run macro #${step.macroId}"
}

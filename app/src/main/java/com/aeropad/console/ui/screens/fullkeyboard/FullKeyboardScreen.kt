package com.aeropad.console.ui.screens.fullkeyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.sp
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import com.aeropad.console.ui.studio.StudioTopAppBar as TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.aeropad.console.ui.components.bestContentColor
import com.aeropad.console.ui.components.toComposeColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.model.HidKeys
import com.aeropad.console.model.HidModifiers
import com.aeropad.console.model.keyboard.KeySpec
import com.aeropad.console.ui.components.HintBar
import com.aeropad.console.ui.components.NotConnectedBanner
import com.aeropad.console.ui.components.ScrollableChipRow
import com.aeropad.console.ui.components.rememberHaptic
import com.aeropad.console.viewmodel.FullKeyboardViewModel

/**
 * SECTION: Full Keyboard — complete QWERTY board with per-key customization.
 * Toggle Full/Compact; enable Edit mode then long-press any key to
 * resize/recolor/relabel/remap/add secondary function/move it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FullKeyboardScreen(
    onBack: () -> Unit,
    viewModel: FullKeyboardViewModel = studioViewModel()
) {
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    val fullMode by viewModel.fullMode.collectAsStateWithLifecycle()
    val isConnected by viewModel.isConnected.collectAsStateWithLifecycle()
    val editMode by viewModel.editMode.collectAsStateWithLifecycle()
    val editingKey by viewModel.editingKey.collectAsStateWithLifecycle()
    val haptic = rememberHaptic(true)
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    var pack by remember {mutableStateOf<com.aeropad.console.model.keyboard.ShortcutPacks.Pack?>(null)}
    var remove by remember {mutableStateOf<KeySpec?>(null)}
    var reset by remember {mutableStateOf(false)}
    val confirmTitle=when{reset->"Restore the factory keyboard?";pack!=null->"Replace your favorites?";remove!=null->"Remove favorite?";else->null}
    fun closeConfirm(){reset=false;pack=null;remove=null}
    if(confirmTitle!=null) AlertDialog(onDismissRequest={closeConfirm()},title={Text(confirmTitle)},text={Text(when{reset->"This restores the original rows, colors, function layer and favorites.";pack!=null->"The ${pack?.name} pack will replace your current favorites. The rest of the keyboard stays unchanged.";else->"Remove “${remove?.label}” from favorites? The original key is not affected."})},confirmButton={TextButton(onClick={when{reset->viewModel.resetBoard();pack!=null->pack?.let(viewModel::applyPack);else->remove?.let{viewModel.removeFavorite(it.id)}};closeConfirm()}){Text(if(reset)"Restore" else if(pack!=null)"Replace" else "Remove")}},dismissButton={TextButton(onClick={closeConfirm()}){Text("Cancel")}})
    if(feedback!=null && editingKey==null)AlertDialog(onDismissRequest=viewModel::clearFeedback,title={Text("Keyboard storage")},text={Text(feedback.orEmpty())},confirmButton={TextButton(onClick=viewModel::clearFeedback){Text("OK")}})

    // Round 15 — landscape is the orientation people actually type in with the
    // phone propped on a stand, and the board did not fit: five rows of ~56 dp
    // under an app bar, a mode row, a banner, a favourites row, a modifier row
    // and a status line left room for two and a half rows, so the rest of the
    // keyboard was below the fold. Landscape now draws one slim header, ONE
    // chip row, and then shares every remaining dp between the key rows.
    val landscape = com.aeropad.console.ui.components.isLandscape()
    val mods by viewModel.modifiers.collectAsStateWithLifecycle()
    var symbolLayer by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var chordMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(editMode){if(editMode){symbolLayer=false;viewModel.releaseContacts()}}
    val heldMask by viewModel.heldMask.collectAsStateWithLifecycle()
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner,viewModel) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) viewModel.releaseContacts()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer); viewModel.releaseContacts() }
    }
    androidx.compose.runtime.LaunchedEffect(isConnected) { viewModel.releaseContacts() }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            if (landscape) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        "Full Keyboard",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    if (!isConnected) {
                        Text(
                            "• Not connected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    IconButton(
                        onClick = { viewModel.toggleEditMode() },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "Edit keys",
                            tint = if (editMode) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else TopAppBar(
                title = { Text("Full Keyboard") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    // Round 14 — the app bar used to hold FN, Compact, Full,
                    // 1-hand AND the edit button. On a 360 dp screen the title
                    // "Full Keyboard" was squeezed to "FN" and the back arrow
                    // looked like part of a chip. Mode switches now live in a
                    // row inside the keyboard (below), which also puts them
                    // nearer the keys; the app bar keeps only the title.
                    IconButton(onClick = { viewModel.toggleEditMode() }) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "Edit keys",
                            tint = if (editMode) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { padding ->
        val compactBoard = landscape
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 8.dp)
                .then(if (landscape) Modifier else Modifier.verticalScroll(rememberScrollState()))
        ) {
            // Round 14 — mode switches moved here from the crowded app bar,
            // which had squeezed the title down to "FN".
            run {
                val fnOn by viewModel.fnActive.collectAsStateWithLifecycle()
                val oneHand by viewModel.oneHanded.collectAsStateWithLifecycle()
                com.aeropad.console.ui.components.ScrollableChipRow(
                    modifier = Modifier.padding(vertical = if (landscape) 2.dp else 4.dp)
                ) {
                    FilterChip(selected = chordMode && !editMode,enabled=!editMode, onClick = { viewModel.releaseContacts(); chordMode = !chordMode }, label = { Text("Live chords") })
                    if (layout.fnOverlay.isNotEmpty()) {
                        FilterChip(
                            selected = fnOn,
                            onClick = { viewModel.toggleFn() },
                            label = { Text("FN") }
                        )
                    }
                    FilterChip(
                        selected = !fullMode,
                        onClick = { viewModel.setFullMode(false) },
                        label = { Text("Compact") }
                    )
                    FilterChip(
                        selected = fullMode,
                        onClick = { viewModel.setFullMode(true) },
                        label = { Text("Full") }
                    )
                    FilterChip(
                        selected = oneHand != com.aeropad.console.data.keyboard.OneHandedMode.OFF,
                        onClick = { viewModel.cycleOneHanded() },
                        label = {
                            Text(
                                when (oneHand) {
                                    com.aeropad.console.data.keyboard.OneHandedMode.OFF -> "1-hand"
                                    com.aeropad.console.data.keyboard.OneHandedMode.RIGHT -> "1-hand right"
                                    com.aeropad.console.data.keyboard.OneHandedMode.LEFT -> "1-hand left"
                                }
                            )
                        }
                    )
                    // Landscape: the modifiers travel in this same row, because
                    // a second chip row costs a whole key row of height.
                    if (landscape && !editMode) {
                        ModifierChips(
                            mods = mods,
                            symbolLayer = symbolLayer,
                            onToggleModifier = { haptic(); viewModel.toggleModifier(it) },
                            onCaps = { haptic(); viewModel.toggleCaps() },
                            onSymbols = { haptic(); symbolLayer = !symbolLayer },
                            onClear = { haptic(); viewModel.clearModifiers() }
                        )
                    }
                }
            }

            // Landscape already carries the connection state in the header, and
            // a 44 dp banner is a whole key row there.
            if (!landscape) NotConnectedBanner(!isConnected)

            // Round 11 — in landscape a phone window is only ~190 dp tall and
            // the board needs every one of those dp for keys: the hint bar cost
            // a whole row of them, which is why only two key rows were visible
            // sideways. (The same tip lives in Help.)
            if (!compactBoard) {
                HintBar(if (chordMode && !editMode) "Hold keys together for live chords. Lift a finger to release just that key." else "Shift changes letters, numbers and punctuation. Hold a symbol key for its alternate.")
            }
            if (editMode) {
                Text(
                    "Edit mode · Tap a key to customize it. No keys are sent.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            // ---------- Favorites row ----------
            // Landscape needs the dp for keys; Copy/Paste/Undo are one tap away
            // in portrait and in the Text & Clips screen.
            if (layout.favorites.isNotEmpty() && !landscape) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Star, contentDescription = "Favorites",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    layout.favorites.forEach { fav ->
                        AssistChip(
                            onClick = {
                                if (editMode) remove=fav
                                else { haptic(); viewModel.tap(fav) }
                            },
                            label = { Text(if (editMode) "✕ ${fav.label}" else fav.label) }
                        )
                    }
                }
            }

            // ---------- Shortcut packs (edit mode only) ----------
            if (editMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Packs:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    com.aeropad.console.model.keyboard.ShortcutPacks.ALL.forEach { choice ->
                        AssistChip(
                            onClick = { pack=choice },
                            label = { Text(choice.name) }
                        )
                    }
                    AssistChip(onClick={reset=true},label={Text("Restore defaults")})
                }
            }

            // ---------- Round 15: modifiers, caps and symbols ----------
            // The board is the only screen with letters, and it had no way to
            // produce Ctrl+/Shift+/Alt+ or any symbol. Every modifier is a
            // latch chip here, the Caps state is drawn, and ?123 swaps in the
            // symbol layer.
            // The status line sits directly above the modifier row: it is the
            // answer to "I pressed Caps and nothing changed", so it has to be
            // next to the control that changes it.
            if (!landscape) Text(
                text = when {
                    mods.capsLock && mods.mask != 0 -> "CAPS LOCK on  •  modifier latched"
                    mods.capsLock -> "CAPS LOCK on — letters will be capitals"
                    mods.mask != 0 -> "Modifier latched: applies to the next key"
                    else -> "Letters are lower case — tap Caps or Shift for capitals"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (mods.anyActive) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!landscape && !editMode) ScrollableChipRow(modifier = Modifier.padding(bottom = 4.dp)) {
                ModifierChips(
                    mods = mods,
                    symbolLayer = symbolLayer,
                    onToggleModifier = { haptic(); viewModel.toggleModifier(it) },
                    onCaps = { haptic(); viewModel.toggleCaps() },
                    onSymbols = { haptic(); symbolLayer = !symbolLayer },
                    onClear = { haptic(); viewModel.clearModifiers() }
                )
            }

            // ---------- The board ----------
            // V2 MATRIX 7 — FN active: keys with an overlay entry render
            // their FN binding's label (real what-you-see-is-what-you-send).
            val fnOnBoard by viewModel.fnActive.collectAsStateWithLifecycle()
            // V2 M7 b2 — one-handed: board occupies 78% width, hugging the
            // chosen thumb side. Pure layout change — bindings untouched.
            val oneHandMode by viewModel.oneHanded.collectAsStateWithLifecycle()
            val boardWidthFraction =
                if (oneHandMode == com.aeropad.console.data.keyboard.OneHandedMode.OFF) 1f else 0.78f
            val boardAlign = when (oneHandMode) {
                com.aeropad.console.data.keyboard.OneHandedMode.LEFT -> Alignment.Start
                com.aeropad.console.data.keyboard.OneHandedMode.RIGHT -> Alignment.End
                else -> Alignment.CenterHorizontally
            }
            val boardRows = if (symbolLayer) layout.symbolRows else layout.rows
            boardRows.forEachIndexed { rowIndex, row ->
                if (!symbolLayer && !fullMode && rowIndex in layout.compactHiddenRows) return@forEachIndexed
                Row(
                    modifier = Modifier
                        .fillMaxWidth(boardWidthFraction)
                        .align(boardAlign)
                        .then(if (landscape) Modifier.weight(1f) else Modifier)
                        .padding(vertical = if (compactBoard) 1.dp else 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    row.forEach { key ->
                        val shown = layout.effectiveKey(key, fnOnBoard)
                        // Length-1 alphabetic labels follow the real case that
                        // will be typed, so Caps and Shift are visible on the
                        // board itself rather than only in a settings toggle.
                        val legend = com.aeropad.console.domain.BoardInput.legend(shown,mods.mask or heldMask,mods.capsLock)
                        val canHold = chordMode && !editMode && shown.consumerUsage == null && shown.typeText.isNullOrEmpty() && shown.keyCode != HidKeys.CAPS_LOCK
                        KeyCap(
                            // Label/color from the effective key; width stays
                            // the BASE key's (board geometry never shifts).
                            key = shown.copy(
                                widthWeight = key.widthWeight,
                                label = legend, secondaryLabel = shown.secondaryLabel.takeUnless { it == legend }.orEmpty()
                            ),
                            editMode = editMode,
                            highlight = fnOnBoard && shown !== key,
                            modifier = Modifier
                                .weight(key.widthWeight)
                                .then(if (landscape) Modifier.fillMaxHeight() else Modifier),
                            compact = compactBoard,
                            stretch = landscape,
                            onTap = { haptic(); viewModel.tap(key) },
                            onLongPress = { haptic(); viewModel.longPress(key) },
                            onContact = if (canHold) { down -> if(down)haptic();viewModel.contact(key,down) } else null
                        )
                    }
                }
            }
            // STITCH REDESIGN — live status strip (REAL measured values).
            // Portrait only: the same numbers live in Connection Health.
            if (!landscape) run {
                Spacer(Modifier.height(10.dp))
                val healthVm: com.aeropad.console.viewmodel.ConnectionHealthViewModel =
                    com.aeropad.console.di.studioViewModel()
                val snap by healthVm.snapshot.collectAsStateWithLifecycle()
                val battery by healthVm.battery.collectAsStateWithLifecycle()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.aeropad.console.ui.components.GlassCard(modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(10.dp)) {
                            Text("HID SEND", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                if (snap.totalSent > 0) "${snap.recentMeanSendUs}µs" else "—",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    com.aeropad.console.ui.components.GlassCard(modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(10.dp)) {
                            Text("REPORTS", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${snap.reportsPerSecond}/s",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    com.aeropad.console.ui.components.GlassCard(modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(10.dp)) {
                            Text("BATTERY", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(battery.first.takeIf { it in 0..100 }?.let { "$it%" } ?: "—",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (editingKey != null) {
        var discard by remember {mutableStateOf(false)}
        var favorite by remember {mutableStateOf(false)}
        val sheet=rememberModalBottomSheetState(skipPartiallyExpanded=true,confirmValueChange={next->
            if(next==SheetValue.Hidden && saving)false else if(next==SheetValue.Hidden && (viewModel.changed||favorite)){discard=true;false}else true
        })
        ModalBottomSheet(onDismissRequest={if(!saving){if(viewModel.changed||favorite)discard=true else viewModel.closeEditor()}},sheetState=sheet,containerColor=MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().imePadding().padding(horizontal=18.dp)) {
                com.aeropad.console.ui.studio.CodeLabel("KEY EDITOR  /  ${viewModel.layerName.uppercase()}",color=MaterialTheme.colorScheme.primary,size=9.sp)
                Spacer(Modifier.height(3.dp));Text("Customize key",style=MaterialTheme.typography.headlineMedium);Spacer(Modifier.height(10.dp))
                KeyEditorPanel(viewModel,Modifier.weight(1f,fill=false),favorite){favorite=it}
                if(feedback!=null)Text(feedback.orEmpty(),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
                Row(Modifier.fillMaxWidth().padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                    TextButton(enabled=!saving,onClick=viewModel::closeEditor){Text("Cancel")}
                    Button(enabled=!saving && !editingKey?.label.isNullOrBlank(),onClick={viewModel.commitEditor(favorite)},modifier=Modifier.weight(1f),shape=MaterialTheme.shapes.small){Text(if(saving)"Saving…" else "Save key")}
                }
            }
        }
        if(discard)AlertDialog(onDismissRequest={discard=false},title={Text("Discard key changes?")},text={Text("The keyboard has not been changed yet.")},confirmButton={TextButton(onClick={discard=false}){Text("Keep editing")}},dismissButton={TextButton(onClick={discard=false;viewModel.closeEditor()}){Text("Discard")}})
    }
}

// ----------------------------------------------------------------------

/**
 * Round 15 — the modifier / caps / symbol controls, in one place so the
 * portrait and landscape layouts cannot drift apart again.
 */
@Composable
private fun ModifierChips(
    mods: com.aeropad.console.domain.KeyboardModifierState.Ui,
    symbolLayer: Boolean,
    onToggleModifier: (Byte) -> Unit,
    onCaps: () -> Unit,
    onSymbols: () -> Unit,
    onClear: () -> Unit
) {
    // Order matters: this row scrolls on a 360 dp phone, so the two controls
    // people reach for most — the symbol layer and Caps — come first and are
    // always on screen. The four latches follow.
    FilterChip(
        selected = symbolLayer,
        onClick = onSymbols,
        label = { Text(if (symbolLayer) "abc" else "?123") }
    )
    // Caps lives here as well as on the keycap: the keycap sits at the far
    // left of the number row, and hunting for it was the reported problem.
    FilterChip(
        selected = mods.capsLock,
        onClick = onCaps,
        label = { Text(if (mods.capsLock) "CAPS on" else "Caps") }
    )
    com.aeropad.console.domain.KeyboardModifierState.CHIPS.forEach { (label, bit) ->
        FilterChip(
            selected = mods.isOn(bit),
            onClick = { onToggleModifier(bit) },
            label = { Text(if (mods.isLocked(bit)) "$label locked" else label) }
        )
    }
    if (mods.anyActive) {
        AssistChip(onClick = onClear, label = { Text("Clear") })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeyCap(
    key: KeySpec,
    editMode: Boolean,
    modifier: Modifier = Modifier,
    /** V2 M7 — FN overlay is remapping this key: tinted so it's obvious. */
    highlight: Boolean = false,
    /**
     * Round 11 — landscape squeezes the board into ~130 dp of window, so the
     * keycaps shrink rather than pushing whole rows off-screen.
     */
    compact: Boolean = false,
    /** Landscape rows share the leftover height, so the cap must not have a floor. */
    stretch: Boolean = false,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onContact: ((Boolean) -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val tapped by interaction.collectIsPressedAsState()
    var held by remember { mutableStateOf(false) }
    val pressed = tapped || held
    val custom = key.colorArgb?.let { it.toComposeColor() }
    val bg = when {
        highlight -> MaterialTheme.colorScheme.primaryContainer
        // Colored touch feedback (C2): pressed caps tint toward the primary
        // container so every key press is visible, not just the scale/shadow.
        pressed -> androidx.compose.ui.graphics.lerp(custom ?: MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.primaryContainer, 0.65f)
        else -> custom ?: MaterialTheme.colorScheme.surfaceVariant
    }
    val shape = MaterialTheme.shapes.small
    // Round 18 — the press ripple was painted into the keycap's square layout
    // bounds while only the background was rounded, so in a light theme every
    // pressed key showed a grey square behind its rounded cap (in dark theme
    // the ripple is nearly invisible on the dark background, which is why it
    // only showed up in light mode). Clip the whole chain to the cap shape, and
    // drive the press animation from the same interaction source the ripple
    // uses so the sink and the ripple can never disagree.
    val currentContact by rememberUpdatedState(onContact)
    Box(
        modifier = modifier
            .then(if (stretch) Modifier else Modifier.heightIn(min = if (compact) 30.dp else 40.dp))
            .graphicsLayer {
                if (pressed) {
                    scaleX = 0.95f; scaleY = 0.95f
                    translationY = 2f * density
                }
            }
            // Round 19 — keycap depth. A flat fill under a drop shadow reads as
            // a coloured rectangle; a physical cap has a lit top face, a body
            // and a darker bottom lip. Three gradient stops plus a 2 dp lip buy
            // that with no asset and no extra layer.
            .shadow(
                elevation = if (pressed) 0.dp else 2.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.26f),
                spotColor = Color.Black.copy(alpha = 0.32f)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        androidx.compose.ui.graphics.lerp(bg, Color.White, 0.16f),
                        bg,
                        androidx.compose.ui.graphics.lerp(bg, Color.Black, 0.06f)
                    )
                ),
                shape
            )
            .drawWithContent {
                drawContent()
                val lip = 2.dp.toPx()
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.10f),
                    topLeft = Offset(0f, size.height - lip),
                    size = Size(size.width, lip),
                    cornerRadius = CornerRadius(3.dp.toPx())
                )
            }
            .then(
                if (editMode) Modifier.border(
                    1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    shape
                ) else Modifier
            )
            .then(if (onContact != null) Modifier
                .background(if(held) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,shape)
                .semantics { role=Role.Button;onClick(label="Press ${key.label}") { onTap();true } }
                .pointerInput(key.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed=false); down.consume()
                        val callback=currentContact
                        held=true;callback?.invoke(true)
                        try {
                            do { val e=awaitPointerEvent();val p=e.changes.firstOrNull { it.id==down.id };p?.consume() }
                            while (p?.pressed==true)
                        } finally {held=false;callback?.invoke(false)}
                    }
                } else Modifier.clip(shape).combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = if(editMode)"Customize ${key.label}" else "Press ${key.label}",
                onLongClickLabel = if(editMode)"Customize ${key.label}" else "Secondary action for ${key.label}",
                onClick = onTap,
                onLongClick = onLongPress
            )),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = key.label, maxLines=1,softWrap=false,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
                color = if (custom != null) custom.bestContentColor() else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(
                    horizontal = 2.dp,
                    vertical = if (stretch) 1.dp else 6.dp
                )
            )
            // On a shared-height row there is not room for two lines of text.
            if (!stretch && key.secondaryKeyCode != null && key.secondaryLabel.isNotBlank()) {
                Text(
                    text = key.secondaryLabel,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize * 0.7f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ----------------------------------------------------------------------
// Key editor
// ----------------------------------------------------------------------

/** Remappable HID targets shown in the editor (name → code+mods). */
private val remapTargets: List<Triple<String, Byte, Byte>> = listOf(
    Triple("Enter", HidKeys.ENTER, 0.toByte()),
    Triple("Esc", HidKeys.ESCAPE, 0.toByte()),
    Triple("Tab", HidKeys.TAB, 0.toByte()),
    Triple("Space", HidKeys.SPACE, 0.toByte()),
    Triple("Bksp", HidKeys.BACKSPACE, 0.toByte()),
    Triple("Del", HidKeys.DELETE, 0.toByte()),
    Triple("Copy", HidKeys.C, HidModifiers.LEFT_CTRL),
    Triple("Paste", HidKeys.V, HidModifiers.LEFT_CTRL),
    Triple("Cut", HidKeys.X, HidModifiers.LEFT_CTRL),
    Triple("Undo", HidKeys.Z, HidModifiers.LEFT_CTRL),
    Triple("Save", HidKeys.S, HidModifiers.LEFT_CTRL),
    Triple("SelAll", HidKeys.A, HidModifiers.LEFT_CTRL),
    Triple("Alt+Tab", HidKeys.TAB, HidModifiers.LEFT_ALT),
    Triple("Win+D", HidKeys.D, HidModifiers.LEFT_GUI),
    Triple("F5", HidKeys.F5, 0.toByte()),
    Triple("PgUp", HidKeys.PAGE_UP, 0.toByte()),
    Triple("PgDn", HidKeys.PAGE_DOWN, 0.toByte())
)

private val keyPalette = listOf<Long>(
    0xFF2F6BFF, 0xFF29C5FF, 0xFF2ECC71, 0xFFF1C40F,
    0xFFE67E22, 0xFFE74C3C, 0xFFFF2D95, 0xFF9B59B6, 0xFF34495E
)

@Composable
private fun KeyEditorPanel(viewModel:FullKeyboardViewModel,modifier:Modifier,favorite:Boolean,onFavorite:(Boolean)->Unit) {
    val editing by viewModel.editingKey.collectAsStateWithLifecycle()
    val key = editing ?: return
    val position by viewModel.position.collectAsStateWithLifecycle()
    val board by viewModel.layout.collectAsStateWithLifecycle()
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("Label, binding and position are saved together.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))

        // Label
        OutlinedTextField(
            value = key.label,
            onValueChange = { new -> viewModel.updateEditingKey { it.copy(label = new) } },
            label = { Text("Label") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // Size (width weight)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("Width", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                String.format(java.util.Locale.getDefault(), "%.1f×", key.widthWeight),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = key.widthWeight,
            onValueChange = { v -> viewModel.updateEditingKey { it.copy(widthWeight = v) } },
            valueRange = KeySpec.WEIGHT_MIN..KeySpec.WEIGHT_MAX
        )

        // Position
        Text("Position in row · ${position+1} of ${viewModel.rowSize}", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
            AssistChip(enabled=position>0,onClick = { viewModel.moveEditingKey(-1) }, label = { Text("← Move left") })
            AssistChip(enabled=position+1<viewModel.rowSize,onClick = { viewModel.moveEditingKey(1) }, label = { Text("Move right →") })
        }

        // Color
        Text("Key color", style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // "Default" swatch clears the override
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                    .border(
                        width = if (key.colorArgb == null) 3.dp else 1.dp,
                        color = if (key.colorArgb == null) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
                    .selectable(selected=key.colorArgb==null,role=Role.RadioButton,onClick={viewModel.updateEditingKey {it.copy(colorArgb=null)}}).semantics{contentDescription="Default key color"}
            )
            keyPalette.forEach { argb ->
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(argb.toComposeColor(), CircleShape)
                        .border(
                            width = if (key.colorArgb == argb) 3.dp else 1.dp,
                            color = if (key.colorArgb == argb) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .selectable(selected=key.colorArgb==argb,role=Role.RadioButton,onClick={viewModel.updateEditingKey {it.copy(colorArgb=argb)}}).semantics{contentDescription=listOf("Indigo","Sky","Mint","Yellow","Orange","Coral","Pink","Violet","Slate")[keyPalette.indexOf(argb)]+" key color"}
                )
            }
        }

        // Remap primary
        Text("Sends (remap)", style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            remapTargets.forEach { (name, code, mods) ->
                FilterChip(
                    selected = key.consumerUsage==null && key.typeText.isNullOrEmpty() && key.keyCode == code && key.modifiers == mods,
                    onClick = { viewModel.updateEditingKey { it.copy(keyCode = code, modifiers = mods,consumerUsage=null,typeText=null) } },
                    label = { Text(name) }
                )
            }
        }

        // Secondary function
        Text("Long-press function", style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = key.secondaryKeyCode == null,
                onClick = {
                    viewModel.updateEditingKey {
                        it.copy(secondaryKeyCode = null, secondaryModifiers = 0, secondaryLabel = "")
                    }
                },
                label = { Text("None") }
            )
            remapTargets.forEach { (name, code, mods) ->
                FilterChip(
                    selected = key.secondaryKeyCode == code && key.secondaryModifiers == mods,
                    onClick = {
                        viewModel.updateEditingKey {
                            it.copy(secondaryKeyCode = code, secondaryModifiers = mods, secondaryLabel = name)
                        }
                    },
                    label = { Text(name) }
                )
            }
        }

        // Favorites
        Spacer(Modifier.height(6.dp))
        val already=board.favorites.any{it.sameBinding(key)}
        FilterChip(selected=already || favorite,enabled=!already && board.favorites.size<com.aeropad.console.model.keyboard.KeyboardLayoutSpec.FAVORITES_MAX,onClick={onFavorite(!favorite)},label={Text(when{already->"Already in favorites";board.favorites.size>=com.aeropad.console.model.keyboard.KeyboardLayoutSpec.FAVORITES_MAX->"Favorites are full";else->"Add to favorites when saved"})})
    }
}

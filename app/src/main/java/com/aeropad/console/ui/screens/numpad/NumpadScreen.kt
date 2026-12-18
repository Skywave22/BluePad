package com.aeropad.console.ui.screens.numpad

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.domain.Calculation
import com.aeropad.console.domain.DeskCalculator
import com.aeropad.console.model.HidKeys
import com.aeropad.console.ui.components.isLandscape
import com.aeropad.console.ui.components.rememberHaptic
import com.aeropad.console.ui.navigation.Routes
import com.aeropad.console.ui.studio.Blueprint
import com.aeropad.console.ui.studio.CodeLabel
import com.aeropad.console.ui.studio.Edge
import com.aeropad.console.ui.studio.HubShape
import com.aeropad.console.ui.studio.LocalStudioNavigate
import com.aeropad.console.ui.studio.StudioTopAppBar
import com.aeropad.console.ui.theme.Graphite
import com.aeropad.console.ui.theme.Signal
import com.aeropad.console.viewmodel.RemoteControlViewModel
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json

/**
 * Key definition for the full-screen 4×5 ergonomic Bluetooth numpad.
 */
internal data class NumpadKeySpec(
    val label: String,
    val keyCode: Byte,
    val description: String = label,
    val isBackspaceIcon: Boolean = false,
    val repeatable: Boolean = false
)

/**
 * Column-major definition of the full-screen 4×5 numpad layout:
 *  - Row 1: NUM, /, *, Backspace
 *  - Row 2: 7, 8, 9, -
 *  - Row 3: 4, 5, 6, +
 *  - Row 4: 1, 2, 3, [Enter top]
 *  - Row 5: 0, =, ., [Enter bottom]
 */
internal object FullScreenNumpadLayout {
    val column1 = listOf(
        NumpadKeySpec(label = "NUM", keyCode = HidKeys.NUM_LOCK, description = "Num Lock"),
        NumpadKeySpec(label = "7", keyCode = HidKeys.KP_7),
        NumpadKeySpec(label = "4", keyCode = HidKeys.KP_4),
        NumpadKeySpec(label = "1", keyCode = HidKeys.KP_1),
        NumpadKeySpec(label = "0", keyCode = HidKeys.KP_0)
    )

    val column2 = listOf(
        NumpadKeySpec(label = "/", keyCode = HidKeys.KP_DIVIDE, description = "Divide"),
        NumpadKeySpec(label = "8", keyCode = HidKeys.KP_8),
        NumpadKeySpec(label = "5", keyCode = HidKeys.KP_5),
        NumpadKeySpec(label = "2", keyCode = HidKeys.KP_2),
        NumpadKeySpec(label = "=", keyCode = HidKeys.EQUAL, description = "Equals")
    )

    val column3 = listOf(
        NumpadKeySpec(label = "*", keyCode = HidKeys.KP_MULTIPLY, description = "Multiply"),
        NumpadKeySpec(label = "9", keyCode = HidKeys.KP_9),
        NumpadKeySpec(label = "6", keyCode = HidKeys.KP_6),
        NumpadKeySpec(label = "3", keyCode = HidKeys.KP_3),
        NumpadKeySpec(label = ".", keyCode = HidKeys.KP_PERIOD, description = "Decimal point")
    )

    val column4SingleKeys = listOf(
        NumpadKeySpec(
            label = "⌫",
            keyCode = HidKeys.BACKSPACE,
            description = "Backspace",
            isBackspaceIcon = true,
            repeatable = true
        ),
        NumpadKeySpec(label = "-", keyCode = HidKeys.KP_MINUS, description = "Subtract"),
        NumpadKeySpec(label = "+", keyCode = HidKeys.KP_ADD_ALIAS, description = "Add")
    )

    val enterKey = NumpadKeySpec(
        label = "Enter",
        keyCode = HidKeys.KP_ENTER,
        description = "Enter"
    )
}

private val HidKeys.KP_ADD_ALIAS: Byte
    get() = HidKeys.KP_PLUS

private val calculatorRows = listOf(
    listOf("AC", "±", "%", "÷"),
    listOf("7", "8", "9", "×"),
    listOf("4", "5", "6", "−"),
    listOf("1", "2", "3", "+"),
    listOf("⌫", "0", ".", "=")
)

private val calculatorSaver = Saver<DeskCalculator, String>(
    save = { Json.encodeToString(it) },
    restore = { saved -> runCatching { Json.decodeFromString<DeskCalculator>(saved) }.getOrNull() }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NumpadScreen(
    onBack: () -> Unit,
    viewModel: RemoteControlViewModel = studioViewModel()
) {
    val connected by viewModel.isConnected.collectAsStateWithLifecycle()
    val vibrations by viewModel.vibrationsEnabled.collectAsStateWithLifecycle()
    val haptic = rememberHaptic(vibrations)
    val navigate = LocalStudioNavigate.current
    val context = LocalContext.current

    val prefs = remember(context) {
        context.getSharedPreferences("studio_calculator", Context.MODE_PRIVATE)
    }

    var isCalculatorMode by rememberSaveable { mutableStateOf(false) }
    var calculator by rememberSaveable(stateSaver = calculatorSaver) {
        val savedTape = runCatching {
            Json.decodeFromString<List<Calculation>>(prefs.getString("tape", "[]").orEmpty())
                .filter { it.value.length <= 100 && it.value.toBigDecimalOrNull() != null }
                .take(DeskCalculator.TAPE_LIMIT)
        }.getOrDefault(emptyList())
        mutableStateOf(DeskCalculator(tape = savedTape))
    }

    var showHistory by rememberSaveable { mutableStateOf(false) }
    var confirmClearHistory by rememberSaveable { mutableStateOf(false) }
    var statusNote by remember { mutableStateOf("") }

    LaunchedEffect(statusNote) {
        if (statusNote.isNotEmpty()) {
            delay(2_200L)
            statusNote = ""
        }
    }

    fun updateCalculator(next: DeskCalculator) {
        if (calculator.tape != next.tape) {
            prefs.edit { putString("tape", Json.encodeToString(next.tape)) }
        }
        calculator = next
    }

    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.35f
    val padBackground = if (isDarkSurface) Color(0xFF020408) else MaterialTheme.colorScheme.background

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(padBackground)
    ) {
        StudioTopAppBar(
            title = { Text(if (isCalculatorMode) "Calculator" else "Numpad") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                if (!isCalculatorMode && !connected) {
                    TextButton(
                        onClick = { navigate(Routes.CONNECTION) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "Pair",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (isCalculatorMode) {
                    IconButton(onClick = { showHistory = true }) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = "Calculation history"
                        )
                    }
                }
                TextButton(
                    onClick = {
                        isCalculatorMode = !isCalculatorMode
                        statusNote = ""
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = if (isCalculatorMode) "Numpad" else "Calculator",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        )

        if (!isCalculatorMode) {
            FullScreenNumpadGrid(
                isDarkSurface = isDarkSurface,
                onKeyPress = { keySpec ->
                    haptic()
                    viewModel.keyTap(keySpec.keyCode)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            )
        } else {
            CalculatorWorkspace(
                calculator = calculator,
                connected = connected,
                statusNote = statusNote,
                onKey = { symbol ->
                    haptic()
                    statusNote = ""
                    updateCalculator(calculator.key(symbol))
                },
                onCopyResult = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(
                            ClipData.newPlainText("Calculation", calculator.entry)
                        )
                        statusNote = "Result copied."
                    }
                },
                onSendResult = {
                    if (viewModel.isConnected.value) {
                        viewModel.typeText(calculator.entry)
                        statusNote = "Result sent to the input queue."
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = Edge, vertical = 10.dp)
            )
        }
    }

    if (showHistory) {
        ModalBottomSheet(
            onDismissRequest = { showHistory = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Edge)
            ) {
                CodeLabel(
                    text = "NUMERIC MODULE  /  ON DEVICE",
                    color = MaterialTheme.colorScheme.primary,
                    size = 9.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Calculation tape",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "Your last eight results. Tap a line to reuse its value.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(calculator.tape) { entry ->
                        val rowShape = RoundedCornerShape(11.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rowShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant, rowShape)
                                .clickable(role = Role.Button) {
                                    updateCalculator(calculator.recall(entry))
                                    showHistory = false
                                    statusNote = "Result recalled."
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.formula,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.value,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (calculator.tape.isEmpty()) {
                        item {
                            Text(
                                text = "No results yet. Complete a calculation with =.",
                                modifier = Modifier.padding(vertical = 16.dp),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        enabled = calculator.tape.isNotEmpty(),
                        onClick = { confirmClearHistory = true }
                    ) {
                        Text("Clear tape")
                    }
                    TextButton(onClick = { showHistory = false }) {
                        Text("Done")
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("Clear calculation tape?") },
            text = {
                Text(
                    "Saved results will be removed from this phone. " +
                        "The current calculation will stay open."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        updateCalculator(calculator.copy(tape = emptyList()))
                        confirmClearHistory = false
                    }
                ) {
                    Text("Clear tape")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearHistory = false }) {
                    Text("Keep results")
                }
            }
        )
    }
}

/**
 * Full-screen 4×5 blind-touch numpad grid filling all available screen space.
 * Column 4's `Enter` key spans Rows 4 and 5 with exact pixel alignment.
 */
@Composable
private fun FullScreenNumpadGrid(
    isDarkSurface: Boolean,
    onKeyPress: (NumpadKeySpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val gap = if (isLandscape()) 5.dp else 6.dp

    BoxWithConstraints(modifier = modifier) {
        val standardKeyHeight = ((maxHeight - gap * 4) / 5).coerceAtLeast(36.dp)
        val enterKeyHeight = standardKeyHeight * 2 + gap

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            NumpadColumn(
                keys = FullScreenNumpadLayout.column1,
                keyHeight = standardKeyHeight,
                gap = gap,
                isDarkSurface = isDarkSurface,
                onKeyPress = onKeyPress,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )

            NumpadColumn(
                keys = FullScreenNumpadLayout.column2,
                keyHeight = standardKeyHeight,
                gap = gap,
                isDarkSurface = isDarkSurface,
                onKeyPress = onKeyPress,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )

            NumpadColumn(
                keys = FullScreenNumpadLayout.column3,
                keyHeight = standardKeyHeight,
                gap = gap,
                isDarkSurface = isDarkSurface,
                onKeyPress = onKeyPress,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                FullScreenNumpadLayout.column4SingleKeys.forEach { keySpec ->
                    NumpadKeyTile(
                        spec = keySpec,
                        isDarkSurface = isDarkSurface,
                        onPress = { onKeyPress(keySpec) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(standardKeyHeight)
                    )
                }

                NumpadKeyTile(
                    spec = FullScreenNumpadLayout.enterKey,
                    isDarkSurface = isDarkSurface,
                    onPress = { onKeyPress(FullScreenNumpadLayout.enterKey) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(enterKeyHeight)
                )
            }
        }
    }
}

@Composable
private fun NumpadColumn(
    keys: List<NumpadKeySpec>,
    keyHeight: Dp,
    gap: Dp,
    isDarkSurface: Boolean,
    onKeyPress: (NumpadKeySpec) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        keys.forEach { keySpec ->
            NumpadKeyTile(
                spec = keySpec,
                isDarkSurface = isDarkSurface,
                onPress = { onKeyPress(keySpec) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(keyHeight)
            )
        }
    }
}

@Composable
private fun NumpadKeyTile(
    spec: NumpadKeySpec,
    isDarkSurface: Boolean,
    onPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    if (spec.repeatable) {
        LaunchedEffect(isPressed) {
            if (!isPressed) return@LaunchedEffect
            delay(420L)
            while (isPressed) {
                onPress()
                delay(65L)
            }
        }
    }

    val compact = isLandscape()
    val shape = RoundedCornerShape(if (compact) 16.dp else 22.dp)

    val borderColor = if (isDarkSurface) {
        if (isPressed) Color(0xFFB5DCFF) else Color(0xFF7CA8D6)
    } else {
        if (isPressed) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        }
    }

    val containerColor = if (isDarkSurface) {
        if (isPressed) Color(0xFF132235) else Color(0xFF04070D)
    } else {
        if (isPressed) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        }
    }

    val contentColor = if (isDarkSurface) {
        Color(0xFF9AC8F5)
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    val labelSize = when {
        compact && spec.label.length > 1 -> 17.sp
        compact -> 22.sp
        spec.label.length > 3 -> 23.sp
        spec.label.length > 1 -> 24.sp
        else -> 30.sp
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(containerColor, shape)
            .border(
                width = if (isPressed) 1.6.dp else 1.15.dp,
                color = borderColor,
                shape = shape
            )
            .semantics { contentDescription = spec.description }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onPress
            ),
        contentAlignment = Alignment.Center
    ) {
        if (spec.isBackspaceIcon) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Backspace,
                contentDescription = null,
                modifier = Modifier.size(if (compact) 22.dp else 28.dp),
                tint = contentColor
            )
        } else {
            Text(
                text = spec.label,
                fontSize = labelSize,
                fontWeight = FontWeight.Normal,
                letterSpacing = if (spec.label == "NUM") 1.2.sp else 0.sp,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CalculatorWorkspace(
    calculator: DeskCalculator,
    connected: Boolean,
    statusNote: String,
    onKey: (String) -> Unit,
    onCopyResult: () -> Unit,
    onSendResult: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier) {
        val wide = maxWidth >= 560.dp && maxWidth > maxHeight

        val displayCard: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(HubShape)
                    .background(Graphite, HubShape)
            ) {
                Blueprint(modifier = Modifier.matchParentSize())
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Calculate,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = Signal
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        CodeLabel(
                            text = "LOCAL CALCULATOR",
                            color = Signal,
                            size = 9.sp
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        CodeLabel(
                            text = "DEC",
                            color = Color(0xFFB9CDC5),
                            size = 8.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = calculator.expression.ifBlank { "Ready" },
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCAD8D0),
                        maxLines = 1
                    )
                    val valueScroll = rememberScrollState()
                    LaunchedEffect(calculator.display) {
                        valueScroll.scrollTo(valueScroll.maxValue)
                    }
                    val displayFontSize = when {
                        calculator.display.length > 16 -> 26.sp
                        calculator.display.length > 10 -> 32.sp
                        else -> 40.sp
                    }
                    Text(
                        text = calculator.display,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(valueScroll)
                            .semantics {
                                contentDescription = "Calculator value: ${calculator.display}"
                            },
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        fontSize = displayFontSize,
                        lineHeight = 46.sp,
                        color = Color.White,
                        maxLines = 1,
                        letterSpacing = (-1.5).sp
                    )
                    if (calculator.message.isNotEmpty()) {
                        Text(
                            text = calculator.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFCFB5)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCopyResult,
                    enabled = calculator.finished,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(11.dp),
                    contentPadding = PaddingValues(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Copy result", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onSendResult,
                    enabled = connected && calculator.finished,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(11.dp),
                    contentPadding = PaddingValues(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Send,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Type result", style = MaterialTheme.typography.labelMedium)
                }
            }
            if (statusNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = statusNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (wide) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.Center
                ) {
                    displayCard()
                }
                CalculatorKeyGrid(
                    onKey = onKey,
                    modifier = Modifier
                        .weight(1.2f)
                        .fillMaxHeight()
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                displayCard()
                Spacer(modifier = Modifier.height(10.dp))
                CalculatorKeyGrid(
                    onKey = onKey,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CalculatorKeyGrid(
    onKey: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        calculatorRows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { symbol ->
                    CalculatorKeyButton(
                        symbol = symbol,
                        onClick = { onKey(symbol) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun CalculatorKeyButton(
    symbol: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isEquals = symbol == "="
    val isOperator = symbol in DeskCalculator.ops || symbol in listOf("±", "%", "AC")
    val shape = RoundedCornerShape(14.dp)

    val backgroundColor = when {
        isEquals -> MaterialTheme.colorScheme.primary
        isOperator -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = if (isOperator || isEquals) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.outline
    }
    val textColor = when {
        isEquals -> MaterialTheme.colorScheme.onPrimary
        isOperator -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor, shape)
            .border(width = 0.9.dp, color = borderColor, shape = shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            style = if (symbol.length == 1) {
                MaterialTheme.typography.titleLarge
            } else {
                MaterialTheme.typography.titleMedium
            },
            color = textColor,
            maxLines = 1
        )
    }
}

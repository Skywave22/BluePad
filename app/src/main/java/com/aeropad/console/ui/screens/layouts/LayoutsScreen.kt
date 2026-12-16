package com.aeropad.console.ui.screens.layouts

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.aeropad.console.ui.studio.StudioTopAppBar as TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aeropad.console.di.studioViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeropad.console.model.widgets.WidgetSpec
import com.aeropad.console.ui.components.ScrollableChipRow
import com.aeropad.console.ui.components.NotConnectedBanner
import com.aeropad.console.ui.widgets.LayoutCanvas
import com.aeropad.console.ui.widgets.WidgetEvents
import com.aeropad.console.viewmodel.LayoutsViewModel
import com.aeropad.console.diagnostics.Timber

/**
 * Layouts hub:
 *  - list of profiles (built-in + user)
 *  - tap = USE (live player)   - pencil = EDIT (Module 6 editor)
 *  - duplicate / delete / export per row, import + new via toolbar/FAB.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayoutsScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenGamepadBuilder: (() -> Unit)? = null,
    onOpenPcCombo: (() -> Unit)? = null,
    onOpenMyLayout: (() -> Unit)? = null,
    initiallyCreate:Boolean=false,
    viewModel: LayoutsViewModel = studioViewModel()
) {
    val profiles by viewModel.filteredProfiles.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val active by viewModel.activeProfile.collectAsStateWithLifecycle()
    val isConnected by viewModel.isConnected.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val exportPayload by viewModel.exportPayload.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val fileScope = androidx.compose.runtime.rememberCoroutineScope()

    // ---------- SAF: import ----------
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        fileScope.launch {
            val result=runCatching{com.aeropad.console.data.layout.StudioDocuments.read(context.contentResolver,uri)}
            result.onSuccess { viewModel.importFromJson(it) }.onFailure { snackbar.showSnackbar(it.message ?: "Could not read the layout file.") }
        }
    }

    // ---------- SAF: export ----------
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val payload = exportPayload
        if (uri != null && payload != null) {
            fileScope.launch {
                val saved=runCatching{com.aeropad.console.data.layout.StudioDocuments.write(context.contentResolver,uri,payload.second)}.isSuccess
                snackbar.showSnackbar(if (saved) "Layout exported." else "Could not write to this location.")
            }
        }
        viewModel.consumeExport()
    }

    // Launch export picker when a payload is ready.
    LaunchedEffect(exportPayload) {
        exportPayload?.let { exportLauncher.launch(it.first) }
    }

    // Snackbar messages.
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    val activeProfile = active
    if (activeProfile != null) {
        androidx.activity.compose.BackHandler { viewModel.closeProfile() }
        // ---------------- Player (use mode) ----------------
        // Swipe accumulation for combo-profile switching (top strip only,
        // so it never fights trackpad/joystick gestures on the canvas).
        val swipeAccum = remember { floatArrayOf(0f) }
        Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(activeProfile.spec.name) },
                    navigationIcon = {
                        IconButton(onClick = { viewModel.closeProfile() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.switchProfile(-1) }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous layout")
                        }
                        IconButton(onClick = { viewModel.switchProfile(1) }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForwardIos, contentDescription = "Next layout")
                        }
                    },
                    modifier = Modifier.pointerInput(activeProfile.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { swipeAccum[0] = 0f },
                            onDragEnd = {
                                when {
                                    swipeAccum[0] < -120f -> viewModel.switchProfile(1)
                                    swipeAccum[0] > 120f -> viewModel.switchProfile(-1)
                                }
                            }
                        ) { change, dragAmount ->
                            change.consume()
                            swipeAccum[0] += dragAmount
                        }
                    }
                )
            }
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding).padding(8.dp)) {
                NotConnectedBanner(!isConnected)
                com.aeropad.console.ui.components.HintBar("Swipe the title bar left/right to switch layouts")
                // Perf: remember(viewModel) — stable events object, so
                // LayoutCanvas skips recomposition of unchanged widgets.
                val canvasEvents = remember(viewModel) {
                    object : WidgetEvents {
                        override fun onPrimary(widget: WidgetSpec) = viewModel.interactor.primary(widget)
                        override fun onSecondary(widget: WidgetSpec) = viewModel.interactor.secondary(widget)
                        override fun onDoubleTap(widget:WidgetSpec) = viewModel.interactor.doubleTap(widget)
                        override fun onTrackpadEnd() = viewModel.interactor.trackpadEnd()
                        override fun onTrackpadPan(dx:Float,dy:Float) = viewModel.interactor.pan(dx,dy)
                        override fun onTrackpadStart() = viewModel.interactor.trackpadStart()
                        override fun onTrackpadDelta(dx: Float, dy: Float) = viewModel.interactor.trackpadDelta(dx, dy)
                        override fun onScrollDelta(dy: Float) = viewModel.interactor.scrollDelta(dy)
                        override fun onJoystick(x: Float, y: Float) = viewModel.interactor.joystick(x, y)
                        override fun onDpad(dirX: Int, dirY: Int) = viewModel.interactor.dpad(dirX, dirY)
                        override fun onSwipe(widget: WidgetSpec, direction: com.aeropad.console.domain.SwipeDirection) =
                            viewModel.interactor.swipe(widget, direction)
                        override fun onTwoFingerTap(widget: WidgetSpec) =
                            viewModel.interactor.twoFingerTap(widget)
                    }
                }
                LayoutCanvas(
                    layout = activeProfile.spec,
                    events = canvasEvents,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        return
    }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        com.aeropad.console.ui.studio.LayoutStudio(viewModel, onEdit, initiallyCreate=initiallyCreate,onBack=onBack,onImport = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) })
        SnackbarHost(snackbar,Modifier.align(Alignment.BottomCenter))
    }
}

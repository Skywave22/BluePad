package com.aeropad.console.ui.screens.androidremote

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.aeropad.console.ui.studio.StudioTopAppBar as TopAppBar
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.ui.components.NotConnectedBanner
import com.aeropad.console.ui.components.rememberHaptic
import com.aeropad.console.viewmodel.RemoteControlViewModel
import kotlin.math.roundToInt

/**
 * Touch Screen control — turns this device into an absolute digitizer for
 * the host. Your finger position on the pad maps 1:1 to the host screen
 * over a real HID Digitizer (Usage Page 0x0D) report: touch down = finger
 * touch, drag = swipe, release = lift off.
 *
 * Works on hosts that accept HID touch input (Android phones/tablets/TV
 * hosts with digitizer support, Windows). Hosts without touch support
 * simply ignore the report — nothing can break.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TouchControlScreen(
    onBack: () -> Unit,
    viewModel: RemoteControlViewModel = studioViewModel()
) {
    val isConnected by viewModel.isConnected.collectAsStateWithLifecycle()
    val vibration by viewModel.vibrationsEnabled.collectAsStateWithLifecycle()
    val extended by viewModel.extendedReports.collectAsStateWithLifecycle()
    val haptic = rememberHaptic(vibration)

    var areaSize by remember { mutableStateOf(IntSize.Zero) }
    var finger by remember { mutableStateOf<Offset?>(null) }
    val contacts = remember { mutableMapOf<androidx.compose.ui.input.pointer.PointerId,com.aeropad.console.model.TouchContact>() }

    val navigate = com.aeropad.console.ui.studio.LocalStudioNavigate.current

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Touch Screen") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NotConnectedBanner(!isConnected)

            if (!extended) {
                // Round 14 — in landscape this two-line paragraph plus the
                // footer note squeezed the actual touch surface down to about
                // 70 dp: a full-width pad the height of a button. Prose now
                // collapses to one short line when the window is short.
                val compact = com.aeropad.console.ui.components.isLandscape()
                Text(
                    text = if (compact) "Preview only · Configure extended HID →"
                    else "Preview only. Open extended HID settings to enable two-contact input. Re-pair if the host cached the old descriptor.",
                    modifier = Modifier.clickable(onClickLabel="Configure extended HID") { navigate("${com.aeropad.console.ui.navigation.Routes.ADVANCED}?section=extended") },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (compact) 1 else 3,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .onSizeChanged { areaSize = it }
                    .pointerInput(areaSize,extended,isConnected) {
                        if (areaSize.width <= 0 || areaSize.height <= 0) return@pointerInput
                        try {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    for (p in event.changes) {
                                        val previous = contacts[p.id]
                                        val slot = previous?.id ?: if(p.pressed) (0 until com.aeropad.console.hid.HidDescriptors.MAX_CONTACTS).firstOrNull { id -> contacts.values.none { it.id == id } } else null
                                        if(slot != null) {
                                            if(previous==null) haptic()
                                            contacts[p.id] = com.aeropad.console.model.TouchContact(slot,p.pressed,(p.position.x/areaSize.width).coerceIn(0f,1f),(p.position.y/areaSize.height).coerceIn(0f,1f))
                                            p.consume()
                                        }
                                    }
                                    if(extended && contacts.isNotEmpty()) viewModel.touchFrame(contacts.values.sortedBy { it.id })
                                    contacts.entries.removeAll { !it.value.down }
                                    finger=event.changes.firstOrNull { it.pressed }?.position
                                }
                            }
                        } finally {
                            if(extended && contacts.isNotEmpty()) viewModel.touchFrame(contacts.values.map { it.copy(down=false) })
                            contacts.clear();finger=null
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                // Crosshair guides — mirrors the host's X/Y axes.
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val tint = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.06f)
                    drawLine(tint, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 2f)
                    drawLine(tint, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 2f)
                }

                if (finger == null) {
                    Text(
                        text = "Touch & drag anywhere",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Same reason as above: in landscape the footer note cost the pad a
            // third of its height, so it is capped to one line there.
            val footerCompact = com.aeropad.console.ui.components.isLandscape()
            Text(
                text = if (footerCompact)
                    "Two-contact digitizer · tap, swipe or pinch."
                else "Tap, swipe or pinch with two fingers. Each contact maps to the host screen. Multi-touch requires a host that accepts a Bluetooth digitizer.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (footerCompact) 1 else 3,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

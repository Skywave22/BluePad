package com.aeropad.console.ui.screens.devices

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.aeropad.console.ui.studio.*
import com.aeropad.console.ui.navigation.Routes
import com.aeropad.console.ui.theme.*
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.aeropad.console.ui.studio.StudioTopAppBar as TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import com.aeropad.console.di.studioViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeropad.console.model.GamepadMappingMode
import com.aeropad.console.model.HidConnectionState
import com.aeropad.console.model.RemoteDevice
import com.aeropad.console.model.ThemeMode
import com.aeropad.console.ui.components.ScrollableChipRow
import com.aeropad.console.ui.components.ConnectionStatusCard
import com.aeropad.console.viewmodel.ConnectionViewModel

/**
 * Paired devices + nearby scan results + Per-Host Settings Binding (A4).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(
    onBack: () -> Unit,
    onOpenConnection: (() -> Unit)? = null,
    viewModel: ConnectionViewModel = studioViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.connectionState.collectAsStateWithLifecycle()
    val permissionsGranted by viewModel.permissionsGranted.collectAsStateWithLifecycle()
    val bonded by viewModel.bondedDevices.collectAsStateWithLifecycle()
    val savedHosts by viewModel.savedHostAddresses.collectAsStateWithLifecycle()
    val navigate=com.aeropad.console.ui.studio.LocalStudioNavigate.current
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("Paired") }
    val hostLayouts: com.aeropad.console.viewmodel.HostLayoutsViewModel = studioViewModel()
    val layouts by hostLayouts.layouts.collectAsStateWithLifecycle()
    val hostProfiles by hostLayouts.hostProfiles.collectAsStateWithLifecycle()
    // F6 — macros available as connect/disconnect triggers.
    val macros by hostLayouts.macros.collectAsStateWithLifecycle()
    var bindTarget by remember { mutableStateOf<RemoteDevice?>(null) }
    val discovered by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    var hasScanned by androidx.compose.runtime.saveable.rememberSaveable {mutableStateOf(false)}
    var resumeScan by androidx.compose.runtime.saveable.rememberSaveable {mutableStateOf(false)}

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.onPermissionsResult()
        if(resumeScan && viewModel.permissionsGranted.value){viewModel.startScan();hasScanned=true}
        resumeScan=false
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onPermissionsResult()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer);viewModel.stopScan() }
    }

    LaunchedEffect(permissionsGranted) {
        viewModel.initialize()
        if(permissionsGranted && context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_BLUETOOTH))com.aeropad.console.service.HidService.start(context)
    }

    val hardware=remember(context){context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_BLUETOOTH)}
    val live=state as? HidConnectionState.Connected
    val remembered by viewModel.lastPaired.collectAsStateWithLifecycle()
    val scanError by viewModel.scanError.collectAsStateWithLifecycle()
    val nearby=remember(discovered,bonded){discovered.filterNot {d->bonded.any{it.address==d.address}}}
    fun scan(){
        if(isScanning){viewModel.stopScan();return}
        if(!permissionsGranted){resumeScan=true;val missing=viewModel.permissionsToRequest();if(missing.isNotEmpty())permissionLauncher.launch(missing.toTypedArray()) else {viewModel.onPermissionsResult();if(viewModel.permissionsGranted.value){hasScanned=true;viewModel.startScan()}}}
        else {hasScanned=true;viewModel.startScan()}
    }
    Column(Modifier.fillMaxSize()) {
        BrandBar(state){onOpenConnection?.invoke()}
        LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=Edge,end=Edge,bottom=20.dp)) {
            item{PageIntro("CONNECTIONS","Device manager","")}
            item{
                Box(Modifier.fillMaxWidth().clip(HubShape).background(Graphite)) {
                    Blueprint(Modifier.matchParentSize());Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Box(Modifier.size(42.dp).background(Color.White.copy(alpha=.12f),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){Icon(Icons.Outlined.Bluetooth,null,Modifier.size(23.dp),tint=Color.White)}
                            Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)) {CodeLabel(if(live!=null)"ACTIVE HOST" else "BLUETOOTH LINK",color=ConsoleOrange,size=8.5.sp);Text(when{live!=null->live.device.name;state is HidConnectionState.Connecting->"Connecting…";state is HidConnectionState.Initializing->"Starting Bluetooth…";state is HidConnectionState.BluetoothDisabled->"Bluetooth is off";!hardware||state is HidConnectionState.HidUnsupported->"Bluetooth HID unavailable";state is HidConnectionState.Error->"Link needs attention";else->"No active device"},style=MaterialTheme.typography.titleLarge,color=Color.White,maxLines=2)}
                        }
                        Spacer(Modifier.height(12.dp));Text(if(live!=null)"Your controls send input to this host." else if(!hardware)"You can still explore controls and create layouts on this phone." else "Pair a computer, tablet or TV that accepts Bluetooth input.",style=MaterialTheme.typography.bodySmall,color=Color(0xFFCAD4E5))
                        Spacer(Modifier.height(10.dp));Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                            Button(onClick={onOpenConnection?.invoke()},shape=RoundedCornerShape(10.dp),colors=androidx.compose.material3.ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Ink),contentPadding=PaddingValues(horizontal=13.dp,vertical=6.dp)){Text(if(live!=null)"Manage link" else "Open device pairing")}
                            TextButton(onClick={navigate(Routes.CONNECTION_HEALTH)}){Text("Diagnostics",color=Color.White)}
                        }
                    }
                }
                if(permissionsGranted && live==null && state is HidConnectionState.Idle)remembered?.let{h->Spacer(Modifier.height(9.dp));StudioRow("Reconnect",h.name,Icons.Outlined.History,MintTile,{viewModel.connect(h.address)})}
                Spacer(Modifier.height(19.dp));SectionTitle("Host library");Spacer(Modifier.height(9.dp));FilterTabs(listOf("Paired","Saved","Nearby"),tab,{next->if(next!="Nearby" && isScanning)viewModel.stopScan();tab=next});Spacer(Modifier.height(12.dp))
            }
            if(tab!="Nearby"){
                val hosts=(if(tab=="Saved")bonded.filter{it.address in savedHosts} else bonded).sortedWith(compareByDescending<RemoteDevice>{it.address==live?.device?.address}.thenByDescending{it.address in savedHosts}.thenBy{it.name.lowercase()})
                if(hosts.isEmpty())item{HostHint(when{!permissionsGranted->"Paired devices are private";tab=="Saved"->"No saved hosts";else->"No pairings yet"},when{!permissionsGranted->"Allow nearby device access from Device pairing to see your hosts.";tab=="Saved"->"Use the star on a paired device to keep it here.";else->"Start pairing above, then select this phone on your host."})}
                items(hosts,key={"host/"+it.address}){device->
                    val bound=hostProfiles.firstOrNull{it.address==device.address};val name=layouts.firstOrNull{it.id==bound?.layoutId}?.spec?.name
                    DeviceRow(device,connected=device.address==live?.device?.address,saved=device.address in savedHosts,onToggleSave={viewModel.toggleSavedHost(device)},boundLayoutName=name,onBindLayout={bindTarget=device}){if(device.address==live?.device?.address)onOpenConnection?.invoke() else viewModel.connect(device.address)}
                    Spacer(Modifier.height(7.dp))
                }
            }else{
                item{Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(if(isScanning)"Scanning nearby…" else "Nearby hosts",style=MaterialTheme.typography.titleMedium);Text("Keep the host visible to Bluetooth.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};if(isScanning)CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp);OutlinedButton(onClick=::scan,enabled=hardware && state !is HidConnectionState.BluetoothDisabled){Text(if(isScanning)"Stop scan" else if(hasScanned)"Scan again" else "Scan")}};Spacer(Modifier.height(10.dp))}
                if(scanError!=null)item{HostHint("Scan unavailable",scanError.orEmpty())}
                else if(nearby.isEmpty())item{HostHint(if(isScanning)"Looking for devices" else if(hasScanned)"No new hosts found" else "Find a new host",if(!hardware)"Bluetooth discovery is unavailable on this device." else if(state is HidConnectionState.BluetoothDisabled)"Turn on Bluetooth from the pairing screen before scanning." else if(isScanning)"Discovered hosts will appear here." else "Previously paired devices are listed under Paired, not repeated here.")}
                items(nearby,key={"near/"+it.address}){device->DeviceRow(device,false){viewModel.stopScan();viewModel.connect(device.address)};Spacer(Modifier.height(7.dp))}
            }
        }
    }

    // A4 — Per-host layout & tuning binding dialog.
    val target = bindTarget
    if (target != null) {
        val current = hostProfiles.firstOrNull { it.address == target.address }
        var selectedLayoutId by remember(current) { mutableStateOf(current?.layoutId ?: 0L) }
        var overrideMouse by remember(current) { mutableStateOf((current?.mouseSensitivity ?: -1) >= 0) }
        var mouseSens by remember(current) {
            mutableIntStateOf((current?.mouseSensitivity?.takeIf { it >= 0 }) ?: 75)
        }
        var overrideKeyDelay by remember(current) { mutableStateOf((current?.keyTapDelayMs ?: -1) >= 0) }
        var keyDelay by remember(current) {
            mutableIntStateOf((current?.keyTapDelayMs?.takeIf { it >= 0 }) ?: 12)
        }
        var selectedGamepadMode by remember(current) { mutableStateOf(current?.gamepadMode.orEmpty()) }
        var selectedThemeMode by remember(current) { mutableStateOf(current?.themeMode.orEmpty()) }
        // F19 — remaining overrides.
        var overrideScroll by remember(current) { mutableStateOf((current?.scrollSpeed ?: -1) >= 0) }
        var scrollSpeed by remember(current) {
            mutableIntStateOf(current?.scrollSpeed?.takeIf { it >= 0 } ?: 55)
        }
        var selectedHaptics by remember(current) { mutableStateOf(current?.hapticIntensity.orEmpty()) }
        // F6 — trigger macros.
        var onConnectMacro by remember(current) { mutableStateOf(current?.onConnectMacroId ?: 0L) }
        var onDisconnectMacro by remember(current) { mutableStateOf(current?.onDisconnectMacroId ?: 0L) }

        androidx.compose.material3.AlertDialog(
            onDismissRequest = { bindTarget = null },
            title = { Text("Host profile for ${target.name}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Remembered and auto-applied whenever ${target.name} connects:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Layout", style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedLayoutId == 0L, onClick = { selectedLayoutId = 0L })
                        Text("Default")
                    }
                    layouts.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selectedLayoutId == p.id, onClick = { selectedLayoutId = p.id })
                            Text(p.spec.name)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Override mouse sensitivity", modifier = Modifier.weight(1f))
                        Switch(checked = overrideMouse, onCheckedChange = { overrideMouse = it })
                    }
                    if (overrideMouse) {
                        Text("Mouse sensitivity: $mouseSens%")
                        Slider(
                            value = mouseSens.toFloat(),
                            onValueChange = { mouseSens = it.toInt() },
                            valueRange = 0f..100f
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Override key tap delay", modifier = Modifier.weight(1f))
                        Switch(checked = overrideKeyDelay, onCheckedChange = { overrideKeyDelay = it })
                    }
                    if (overrideKeyDelay) {
                        Text("Key delay: $keyDelay ms (raise for Smart TVs)")
                        Slider(
                            value = keyDelay.toFloat(),
                            onValueChange = { keyDelay = it.toInt() },
                            valueRange = 5f..100f
                        )
                    }

                    Text("Gamepad mode override", style = MaterialTheme.typography.labelLarge)
                    ScrollableChipRow {
                        FilterChip(
                            selected = selectedGamepadMode.isBlank(),
                            onClick = { selectedGamepadMode = "" },
                            label = { Text("Default") }
                        )
                        GamepadMappingMode.entries.forEach { mode ->
                            FilterChip(
                                selected = selectedGamepadMode == mode.name,
                                onClick = { selectedGamepadMode = mode.name },
                                label = {
                                    Text(
                                        when (mode) {
                                            GamepadMappingMode.HID_GAMEPAD -> "HID Pad"
                                            GamepadMappingMode.KEYBOARD_FALLBACK -> "WASD"
                                            GamepadMappingMode.MOUSE_KEYBOARD -> "Hybrid"
                                        }
                                    )
                                }
                            )
                        }
                    }

                    Text("Theme override", style = MaterialTheme.typography.labelLarge)
                    ScrollableChipRow {
                        FilterChip(
                            selected = selectedThemeMode.isBlank(),
                            onClick = { selectedThemeMode = "" },
                            label = { Text("Default") }
                        )
                        ThemeMode.entries.forEach { tm ->
                            FilterChip(
                                selected = selectedThemeMode == tm.name,
                                onClick = { selectedThemeMode = tm.name },
                                label = { Text(tm.name) }
                            )
                        }
                    }

                    // ---------- F19: scroll speed ----------
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Override scroll speed", modifier = Modifier.weight(1f))
                        Switch(checked = overrideScroll, onCheckedChange = { overrideScroll = it })
                    }
                    if (overrideScroll) {
                        Text("Scroll speed: $scrollSpeed%")
                        Slider(
                            value = scrollSpeed.toFloat(),
                            onValueChange = { scrollSpeed = it.toInt() },
                            valueRange = 0f..100f
                        )
                    }

                    // ---------- F19: haptics ----------
                    Text("Haptic intensity override", style = MaterialTheme.typography.labelLarge)
                    ScrollableChipRow {
                        FilterChip(
                            selected = selectedHaptics.isBlank(),
                            onClick = { selectedHaptics = "" },
                            label = { Text("Default") }
                        )
                        com.aeropad.console.model.HapticIntensity.entries.forEach { h ->
                            FilterChip(
                                selected = selectedHaptics == h.name,
                                onClick = { selectedHaptics = h.name },
                                label = { Text(h.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }

                    // ---------- F6: automation triggers ----------
                    Text("When this host connects", style = MaterialTheme.typography.labelLarge)
                    if (macros.isEmpty()) {
                        Text(
                            "No macros yet — record one on the Macros screen to use triggers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        ScrollableChipRow {
                            FilterChip(
                                selected = onConnectMacro == 0L,
                                onClick = { onConnectMacro = 0L },
                                label = { Text("Nothing") }
                            )
                            macros.forEach { m ->
                                FilterChip(
                                    selected = onConnectMacro == m.id,
                                    onClick = { onConnectMacro = m.id },
                                    label = { Text("▶ " + m.spec.name, maxLines = 1) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("When this host disconnects", style = MaterialTheme.typography.labelLarge)
                        ScrollableChipRow {
                            FilterChip(
                                selected = onDisconnectMacro == 0L,
                                onClick = { onDisconnectMacro = 0L },
                                label = { Text("Nothing") }
                            )
                            macros.forEach { m ->
                                FilterChip(
                                    selected = onDisconnectMacro == m.id,
                                    onClick = { onDisconnectMacro = m.id },
                                    label = { Text("▶ " + m.spec.name, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        hostLayouts.bindTuning(
                            address = target.address,
                            layoutId = selectedLayoutId,
                            mouseSensitivity = if (overrideMouse) mouseSens else -1,
                            keyTapDelayMs = if (overrideKeyDelay) keyDelay else -1,
                            gamepadMode = selectedGamepadMode,
                            themeMode = selectedThemeMode,
                            scrollSpeed = if (overrideScroll) scrollSpeed else -1,
                            hapticIntensity = selectedHaptics,
                            onConnectMacroId = onConnectMacro,
                            onDisconnectMacroId = onDisconnectMacro
                        )
                        bindTarget = null
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                Row {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            hostLayouts.clearTuning(target.address)
                            bindTarget = null
                        }
                    ) {
                        Text("Clear")
                    }
                    androidx.compose.material3.TextButton(onClick = { bindTarget = null }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}

@Composable private fun HostHint(title:String,detail:String){
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(16.dp)){
        Text(title,style=MaterialTheme.typography.titleSmall);Spacer(Modifier.height(3.dp));Text(detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable private fun DeviceRow(device:RemoteDevice,connected:Boolean,saved:Boolean=false,onToggleSave:(()->Unit)?=null,boundLayoutName:String?=null,onBindLayout:(()->Unit)?=null,onClick:()->Unit){
    val shape=RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(if(connected)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface).border(.8.dp,MaterialTheme.colorScheme.outline,shape).padding(horizontal=9.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
        Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(role=Role.Button,onClickLabel=if(connected)"Manage ${device.name}" else "Connect to ${device.name}",onClick=onClick).padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
            Icon(Icons.Outlined.LaptopMac,null,Modifier.size(24.dp),tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(10.dp));Column{Text(device.name,style=MaterialTheme.typography.titleSmall,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis);Text(if(connected)"Connected" else boundLayoutName ?: device.address,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)}
        }
        if(onBindLayout!=null) IconButton(onClick=onBindLayout,modifier=Modifier.size(38.dp)){Icon(Icons.Outlined.Tune,"Profile for ${device.name}",Modifier.size(18.dp))}
        if(onToggleSave!=null)IconButton(onClick=onToggleSave,modifier=Modifier.size(38.dp)){Icon(if(saved)Icons.Outlined.Star else Icons.Outlined.StarBorder,if(saved)"Remove ${device.name} from saved" else "Save ${device.name}",Modifier.size(19.dp),tint=if(saved)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)}
    }
}

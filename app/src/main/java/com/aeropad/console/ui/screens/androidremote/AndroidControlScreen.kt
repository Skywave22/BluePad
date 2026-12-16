package com.aeropad.console.ui.screens.androidremote

import androidx.core.content.edit
import android.content.Context
import android.hardware.ConsumerIrManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.SettingsInputHdmi
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeropad.console.MainActivity
import com.aeropad.console.R
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.domain.TelevisionIr
import com.aeropad.console.domain.TvKey
import com.aeropad.console.domain.TvProfile
import com.aeropad.console.model.HidKeys
import com.aeropad.console.model.HidModifiers
import com.aeropad.console.ui.components.KeyCard
import com.aeropad.console.ui.components.NotConnectedBanner
import com.aeropad.console.ui.components.PhoneKeyboardRelay
import com.aeropad.console.ui.components.rememberHaptic
import com.aeropad.console.ui.screens.Panel
import com.aeropad.console.ui.screens.PreferenceToggle
import com.aeropad.console.ui.studio.Blueprint
import com.aeropad.console.ui.studio.CodeLabel
import com.aeropad.console.ui.studio.Edge
import com.aeropad.console.ui.studio.FilterTabs
import com.aeropad.console.ui.studio.HubShape
import com.aeropad.console.ui.studio.SectionTitle
import com.aeropad.console.ui.studio.StudioRow
import com.aeropad.console.ui.studio.StudioTopAppBar
import com.aeropad.console.ui.theme.Graphite
import com.aeropad.console.ui.theme.Ink
import com.aeropad.console.ui.theme.Lilac
import com.aeropad.console.ui.theme.MintTile
import com.aeropad.console.ui.theme.Signal
import com.aeropad.console.viewmodel.RemoteControlViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AndroidControlScreen(onBack:()->Unit,onOpenTouch:()->Unit={},viewModel:RemoteControlViewModel=studioViewModel()) {
    val connected by viewModel.isConnected.collectAsStateWithLifecycle()
    val vibrations by viewModel.vibrationsEnabled.collectAsStateWithLifecycle()
    val haptic=rememberHaptic(vibrations)
    val ctx=LocalContext.current
    val prefs=remember(ctx){ctx.getSharedPreferences("studio_television", Context.MODE_PRIVATE)}
    var profile by remember {mutableStateOf(runCatching {TvProfile.valueOf(prefs.getString("profile","ANDROID").orEmpty())}.getOrDefault(TvProfile.ANDROID))}
    var transport by remember(profile){mutableStateOf(if(profile.infraredCapable) prefs.getString("link_${profile.name}","Bluetooth") ?: "Bluetooth" else "Bluetooth")}
    val infrared=transport=="Infrared"
    val ir=remember {ctx.getSystemService(ConsumerIrManager::class.java)}
    val hasIR=remember(ir){runCatching { ir?.hasIrEmitter()==true && ir.carrierFrequencies?.any {TelevisionIr.CARRIER_HZ in it.minFrequency..it.maxFrequency} != false }.getOrDefault(false)}
    val canPress=!infrared || hasIR
    var selecting by rememberSaveable{mutableStateOf(false)};var typing by rememberSaveable{mutableStateOf(false)};var power by rememberSaveable{mutableStateOf(false)}
    var physicalVolume by remember{mutableStateOf(prefs.getBoolean("volume_keys",false))}
    var note by remember(profile,transport,connected){mutableStateOf("")}
    val scope=rememberCoroutineScope();val irLock=remember {Mutex()}
    fun send(key:TvKey){
        if(!canPress)return
        haptic()
        if(!infrared){
            if(connected){viewModel.tvKey(key,profile);note="${key.label} · Bluetooth input"}
            else note="Preview · ${key.label}"
        }else{
            val signal=TelevisionIr.waveform(profile,key) ?: return
            if(!irLock.tryLock())return
            scope.launch { try {
                val ok=withContext(Dispatchers.IO){runCatching { checkNotNull(ir).transmit(TelevisionIr.CARRIER_HZ, signal) }.isSuccess}
                note=if(ok) "${key.label} · IR transmitted" else "IR transmission failed. Check your phone's emitter."
            }finally{irLock.unlock()} }
        }
    }
    val host=LocalActivity.current as? MainActivity
    val volumeAction by rememberUpdatedState<(Boolean)->Unit> {up->send(if(up)TvKey.VOL_UP else TvKey.VOL_DOWN)}
    val routeVolume=physicalVolume && (if(infrared)hasIR else connected) && !selecting && !typing && !power
    DisposableEffect(host,routeVolume) {
        val handler: (Boolean)->Unit = { up->volumeAction(up) }
        if(routeVolume)host?.remoteVolumeKey=handler
        onDispose { if(host?.remoteVolumeKey===handler)host?.remoteVolumeKey=null }
    }
    Column(Modifier.fillMaxSize()) {
        StudioTopAppBar(title={Text("TV remote")},navigationIcon={IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Back")}},actions={IconButton(onClick={power=true},enabled=canPress){Icon(Icons.Outlined.PowerSettingsNew,"TV power")}})
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide=maxWidth>=620.dp
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=Edge,vertical=10.dp)) {
                Box(Modifier.fillMaxWidth().clip(HubShape).background(Brush.horizontalGradient(listOf(Graphite,Color(0xFF38554E))))) {
                    Blueprint(Modifier.matchParentSize());Image(painterResource(R.drawable.studio_remote),null,Modifier.align(Alignment.CenterEnd).padding(end=16.dp).size(95.dp,92.dp),contentScale=ContentScale.Fit)
                    Column(Modifier.padding(15.dp)) {CodeLabel("LIVING ROOM  /  TV",color=Signal,size=8.sp);Spacer(Modifier.height(3.dp));Text("Remote deck",style=MaterialTheme.typography.headlineMedium,color=Color.White)
                        Spacer(Modifier.height(7.dp));Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha=.14f)).clickable(role=Role.Button,onClickLabel="Choose TV profile"){selecting=true}.padding(horizontal=10.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Outlined.Tv,null,Modifier.size(13.dp),tint=Lilac);Spacer(Modifier.width(6.dp));Text(profile.label,style=MaterialTheme.typography.labelMedium,color=Color.White);Spacer(Modifier.width(4.dp));Icon(Icons.Outlined.ExpandMore,null,Modifier.size(13.dp),tint=Color.White)}
                    }
                }
                if(profile.infraredCapable){Spacer(Modifier.height(10.dp));FilterTabs(listOf("Bluetooth","Infrared"),transport,{transport=it;prefs.edit{putString("link_${profile.name}",it)}})}
                if(!infrared)NotConnectedBanner(!connected)
                Spacer(Modifier.height(7.dp))
                Text(when{infrared&&!hasIR->"No compatible infrared emitter on this phone. Choose Bluetooth to use a paired TV instead.";infrared->"Point your phone's IR emitter at the TV. No Bluetooth pairing required.";else->"Pair as a Bluetooth keyboard. Navigation and playback depend on the TV's supported HID keys."},style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(13.dp))
                val pad: @Composable ()->Unit = {
                    Column(Modifier.fillMaxWidth().clip(HubShape).background(Graphite).padding(14.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        Row(Modifier.fillMaxWidth()) {CodeLabel("NAVIGATION",color=Lilac,size=8.sp);Spacer(Modifier.weight(1f));CodeLabel(if(infrared)"IR · 38 kHz" else "BT / HID",color=Color(0xFFC8C3D1),size=8.sp)}
                        Spacer(Modifier.height(6.dp));DirectionDial(canPress,::send)
                        Spacer(Modifier.height(6.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                            listOf(Triple(TvKey.BACK,"Back",Icons.AutoMirrored.Outlined.ArrowBack),Triple(TvKey.HOME,"Home",Icons.Outlined.Home),Triple(TvKey.MENU,"Menu",Icons.Outlined.Apps)).forEach{(k,label,icon)->Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled=canPress,role=Role.Button){send(k)}.padding(horizontal=14.dp,vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally){Icon(icon,null,Modifier.size(20.dp),tint=Color.White.copy(alpha=if(canPress)1f else .4f));Text(label,style=MaterialTheme.typography.labelMedium,color=Color.LightGray)}}
                        }
                    }
                }
                val keys: @Composable ()->Unit = {
                    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                        TvRocker("Volume",canPress,{send(TvKey.VOL_DOWN)},{send(TvKey.VOL_UP)})
                        TvRocker("Channel",canPress,{send(TvKey.CH_DOWN)},{send(TvKey.CH_UP)})
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){KeyCard("Mute",Modifier.weight(1f),43.dp,enabled=canPress){send(TvKey.MUTE)}
                            if(infrared)KeyCard("Input",Modifier.weight(1f),43.dp,enabled=canPress,icon=Icons.Outlined.SettingsInputHdmi){send(TvKey.SOURCE)}
                            else KeyCard("Type on TV",Modifier.weight(1.4f),43.dp,icon=Icons.Outlined.Keyboard){typing=true}}
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                            listOf(TvKey.REWIND to Icons.Outlined.FastRewind,TvKey.PLAY to Icons.Outlined.PlayArrow,TvKey.PAUSE to Icons.Outlined.Pause,TvKey.FORWARD to Icons.Outlined.FastForward).forEach{(k,icon)->Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(enabled=canPress,role=Role.Button){send(k)},contentAlignment=Alignment.Center){Icon(icon,k.label,Modifier.size(19.dp),tint=MaterialTheme.colorScheme.onSurface.copy(alpha=if(canPress)1f else .38f))}}
                        }
                        if(note.isNotBlank())Text(note,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
                    }
                }
                if(wide)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(14.dp)){Box(Modifier.weight(1f)){pad()};Box(Modifier.weight(1f)){keys()}}
                else {pad();Spacer(Modifier.height(12.dp));keys()}
                Spacer(Modifier.height(15.dp));Panel{PreferenceToggle("Use phone volume buttons","Only on this remote, while a link is available",physicalVolume,{physicalVolume=it;prefs.edit{putBoolean("volume_keys",it)}})}
                if(!infrared){Spacer(Modifier.height(9.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    KeyCard("Touch surface",Modifier.weight(1f),42.dp){onOpenTouch()}
                    if(profile in listOf(TvProfile.ANDROID,TvProfile.GOOGLE,TvProfile.FIRE))KeyCard("Recent apps",Modifier.weight(1f),42.dp){haptic();viewModel.keyTap(HidKeys.TAB,HidModifiers.LEFT_ALT);note=if(connected)"App switcher · Bluetooth input" else "Preview · App switcher"}
                }}
                Spacer(Modifier.height(20.dp))
            }
        }
    }
    if(selecting)ModalBottomSheet(onDismissRequest={selecting=false},containerColor=MaterialTheme.colorScheme.background,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=Edge),verticalArrangement=Arrangement.spacedBy(7.dp)){
            CodeLabel("REMOTE SETUP",color=MaterialTheme.colorScheme.primary);SectionTitle("TV profile");TvProfile.entries.forEach{p->StudioRow(p.label,if(p.infraredCapable)"Bluetooth HID or a compatible IR emitter" else "Bluetooth keyboard & media input",Icons.Outlined.Tv,MintTile,{profile=p;prefs.edit{putString("profile",p.name)};selecting=false},trailing={if(p==profile)Icon(Icons.Outlined.Check,"Selected",Modifier.size(17.dp),tint=MaterialTheme.colorScheme.primary)})};Spacer(Modifier.height(19.dp))
        }
    }
    if(typing)ModalBottomSheet(onDismissRequest={typing=false},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=MaterialTheme.colorScheme.background){Column(Modifier.fillMaxWidth().padding(horizontal=Edge)){CodeLabel("KEYBOARD RELAY",color=MaterialTheme.colorScheme.primary);SectionTitle("Type on TV","Done"){typing=false};Text(if(connected)"Select a text field on the TV first." else "Offline preview. Pair a TV to send text.",style=MaterialTheme.typography.bodySmall);Spacer(Modifier.height(12.dp));PhoneKeyboardRelay(onType=viewModel::typeLive,onBackspace={viewModel.keyTap(HidKeys.BACKSPACE)},onEnter={viewModel.keyTap(HidKeys.ENTER)},placeholder="Text for your TV…",autoFocus=false);Spacer(Modifier.height(24.dp))}}
    if(power)AlertDialog(onDismissRequest={power=false},title={Text("Send power command?")},text={Text(if(infrared)"This toggles power on a compatible ${profile.label} TV in front of your phone." else "This sends a system power key to the paired host. Standby and wake support varies by model.")},confirmButton={TextButton(onClick={power=false;send(TvKey.POWER)}){Text("Send power")}},dismissButton={TextButton(onClick={power=false}){Text("Cancel")}})
}

@Composable private fun DirectionDial(enabled:Boolean,send:(TvKey)->Unit){
    Box(Modifier.size(182.dp).background(Brush.verticalGradient(listOf(Color(0xFF4C4859),Color(0xFF34333E))),CircleShape).border(.8.dp,Color.White.copy(alpha=.2f),CircleShape),contentAlignment=Alignment.Center){
        Box(Modifier.size(74.dp).clip(CircleShape).background(if(enabled)Lilac else Color.Gray).clickable(enabled=enabled,role=Role.Button){send(TvKey.OK)},contentAlignment=Alignment.Center){Text("OK",style=MaterialTheme.typography.titleLarge,color=Ink)}
        DialKey(TvKey.UP,Icons.Outlined.KeyboardArrowUp,0.dp,(-66).dp,enabled,send);DialKey(TvKey.DOWN,Icons.Outlined.KeyboardArrowDown,0.dp,66.dp,enabled,send);DialKey(TvKey.LEFT,Icons.AutoMirrored.Outlined.KeyboardArrowLeft,(-66).dp,0.dp,enabled,send);DialKey(TvKey.RIGHT,Icons.AutoMirrored.Outlined.KeyboardArrowRight,66.dp,0.dp,enabled,send)
    }
}
@Composable private fun DialKey(key:TvKey,icon:ImageVector,x:Dp,y:Dp,enabled:Boolean,send:(TvKey)->Unit){Box(Modifier.offset(x=x,y=y).size(46.dp).clip(CircleShape).clickable(enabled=enabled,role=Role.Button){send(key)},contentAlignment=Alignment.Center){Icon(icon,key.label,Modifier.size(25.dp),tint=Color.White.copy(alpha=if(enabled)1f else .4f))}}
@Composable private fun TvRocker(title:String,enabled:Boolean,less:()->Unit,more:()->Unit){
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).border(.8.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(12.dp)),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){IconButton(onClick=less,enabled=enabled){Icon(Icons.Outlined.Remove,"$title down")};Text(title,style=MaterialTheme.typography.titleSmall);IconButton(onClick=more,enabled=enabled){Icon(Icons.Outlined.Add,"$title up")}}
}

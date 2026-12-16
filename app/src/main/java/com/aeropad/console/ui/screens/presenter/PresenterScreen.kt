package com.aeropad.console.ui.screens.presenter

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.aeropad.console.R
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.model.HidKeys
import com.aeropad.console.model.HidModifiers
import com.aeropad.console.ui.components.KeyCard
import com.aeropad.console.ui.components.NotConnectedBanner
import com.aeropad.console.ui.components.rememberHaptic
import com.aeropad.console.ui.studio.*
import com.aeropad.console.ui.theme.Graphite
import com.aeropad.console.ui.theme.Ink
import com.aeropad.console.ui.theme.Signal
import com.aeropad.console.viewmodel.RemoteControlViewModel
import kotlinx.coroutines.delay
import java.util.Locale

/** Local elapsed time: backgrounding or rotating never invents a slide number or resets the clock. */
@Composable
fun PresenterScreen(onBack:()->Unit,viewModel:RemoteControlViewModel=studioViewModel()) {
    val connected by viewModel.isConnected.collectAsStateWithLifecycle()
    val vibrations by viewModel.vibrationsEnabled.collectAsStateWithLifecycle()
    val haptic=rememberHaptic(vibrations)
    var carried by rememberSaveable { mutableLongStateOf(0L) }
    var started by rememberSaveable { mutableLongStateOf(-1L) }
    var lastKey by rememberSaveable { mutableStateOf("") }
    fun stopTimer(){if(started>=0){carried+=(SystemClock.elapsedRealtime()-started).coerceAtLeast(0L);started=-1}}
    fun startTimer(){if(started<0)started=SystemClock.elapsedRealtime()}
    fun press(label:String,key:Byte,mods:Byte=0){haptic();viewModel.keyTap(key,mods);lastKey=label}
    Column(Modifier.fillMaxSize()) {
        StudioTopAppBar(title={Text("Presenter")},navigationIcon={IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Back")}})
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal=Edge)) {
            val wide=maxWidth>=590.dp && maxWidth>maxHeight
            val clock: @Composable ()->Unit = {
                NotConnectedBanner(!connected)
                Box(Modifier.fillMaxWidth().clip(HubShape).background(Graphite)) {
                    Blueprint(Modifier.matchParentSize())
                    Image(painterResource(R.drawable.studio_remote),null,Modifier.align(Alignment.CenterEnd).padding(end=8.dp).size(100.dp,108.dp),contentScale=ContentScale.Fit)
                    Column(Modifier.padding(15.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Outlined.Timer,null,Modifier.size(15.dp),tint=Signal);Spacer(Modifier.width(7.dp));CodeLabel("SESSION TIMER",color=Signal,size=9.sp)}
                        SessionClock(carried,started)
                        Row(horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.CenterVertically) {
                            Row(Modifier.clip(CircleShape).background(Signal).clickable(role=Role.Button){if(started<0)startTimer() else stopTimer()}.padding(horizontal=11.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically){Icon(if(started<0)Icons.Outlined.PlayArrow else Icons.Outlined.Pause,null,Modifier.size(15.dp),tint=Ink);Spacer(Modifier.width(4.dp));Text(if(started>=0)"Pause timer" else if(carried>0)"Resume timer" else "Start timer",style=MaterialTheme.typography.labelMedium,color=Ink)}
                            IconButton(onClick={started=-1;carried=0},enabled=started>=0||carried>0,modifier=Modifier.size(36.dp)){Icon(Icons.Outlined.RestartAlt,"Reset timer",Modifier.size(18.dp),tint=Color.White.copy(alpha=if(started>=0||carried>0)1f else .4f))}
                        }
                    }
                }
                Spacer(Modifier.height(9.dp));Text("The timer runs on this phone, independently of your host.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val controls: @Composable ()->Unit = {
                SectionTitle("Slide controls");Spacer(Modifier.height(9.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                    KeyCard("Previous",Modifier.weight(1f),70.dp,icon=Icons.AutoMirrored.Outlined.ArrowBack){press("Previous slide",HidKeys.PAGE_UP)}
                    KeyCard("Next",Modifier.weight(1f),70.dp,emphasized=true,icon=Icons.AutoMirrored.Outlined.ArrowForward){press("Next slide",HidKeys.PAGE_DOWN)}
                }
                Spacer(Modifier.height(16.dp));CodeLabel("SHOW CONTROLS",color=MaterialTheme.colorScheme.primary,size=9.sp);Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){KeyCard("From start",Modifier.weight(1f)){press("Start show · F5",HidKeys.F5);startTimer()};KeyCard("From here",Modifier.weight(1f)){press("From current slide · Shift + F5",HidKeys.F5,HidModifiers.LEFT_SHIFT);startTimer()}}
                Spacer(Modifier.height(7.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){KeyCard("Black screen",Modifier.weight(1f)){press("Black screen · B",HidKeys.B)};KeyCard("White screen",Modifier.weight(1f)){press("White screen · W",HidKeys.W)}}
                Spacer(Modifier.height(7.dp));KeyCard("End show",Modifier.fillMaxWidth()){press("End show · Esc",HidKeys.ESCAPE);stopTimer()}
                Spacer(Modifier.height(14.dp));Text(if(lastKey.isBlank())"Slideshow shortcuts depend on the host app." else (if(connected)"Last control: " else "Offline preview: ")+lastKey,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(wide) Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(16.dp)){
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical=10.dp)){clock()}
                Column(Modifier.weight(1.1f).verticalScroll(rememberScrollState()).padding(vertical=10.dp)){controls()}
            } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=10.dp)){clock();Spacer(Modifier.height(20.dp));controls();Spacer(Modifier.height(10.dp))}
        }
    }
}
@Composable private fun SessionClock(carried:Long,started:Long){
    val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
    var now by remember(started){mutableLongStateOf(SystemClock.elapsedRealtime())}
    LaunchedEffect(owner,started){if(started>=0)owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED){while(true){now=SystemClock.elapsedRealtime();delay(250)}}}
    val s=(carried+if(started>=0)(now-started).coerceAtLeast(0L) else 0L)/1000
    val text=if(s<3600)String.format(Locale.ROOT,"%02d:%02d",s/60,s%60) else String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60)
    Text(text,Modifier.padding(vertical=7.dp),fontFamily=FontFamily.Monospace,fontSize=36.sp,lineHeight=42.sp,color=Color.White,letterSpacing=(-1.5).sp)
}

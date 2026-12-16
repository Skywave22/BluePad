package com.aeropad.console.ui.screens.multimedia

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.BrightnessLow
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.automirrored.outlined.VolumeDown
import androidx.compose.material.icons.automirrored.outlined.VolumeMute
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeropad.console.R
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.model.HidConsumer
import com.aeropad.console.ui.components.KeyCard
import com.aeropad.console.ui.components.NotConnectedBanner
import com.aeropad.console.ui.components.rememberHaptic
import com.aeropad.console.ui.studio.Blueprint
import com.aeropad.console.ui.studio.CodeLabel
import com.aeropad.console.ui.studio.Edge
import com.aeropad.console.ui.studio.HubShape
import com.aeropad.console.ui.studio.SectionTitle
import com.aeropad.console.ui.studio.StudioTopAppBar
import com.aeropad.console.ui.theme.Graphite
import com.aeropad.console.ui.theme.Ink
import com.aeropad.console.ui.theme.Lilac
import com.aeropad.console.ui.theme.Signal
import com.aeropad.console.viewmodel.RemoteControlViewModel

@Composable
fun MultimediaScreen(onBack:()->Unit,viewModel:RemoteControlViewModel=studioViewModel()) {
    val connected by viewModel.isConnected.collectAsStateWithLifecycle();val vibrations by viewModel.vibrationsEnabled.collectAsStateWithLifecycle();val haptic=rememberHaptic(vibrations);var last by remember {mutableStateOf("No control pressed")}
    fun send(label:String,code:Int){haptic();viewModel.mediaTap(code);last=label}
    Column(Modifier.fillMaxSize()) {
        StudioTopAppBar(title={Text("Media remote")},navigationIcon={IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Back")}})
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=Edge)) {
            NotConnectedBanner(!connected);Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().clip(HubShape).background(Graphite)) {
                Blueprint(Modifier.matchParentSize());Column(Modifier.fillMaxWidth().padding(17.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){CodeLabel("AUDIO MODULE  /  04",color=Lilac,size=8.5.sp);Spacer(Modifier.height(10.dp));Text("Playback\ndeck.",style=MaterialTheme.typography.headlineLarge.copy(lineHeight=34.sp),color=Color.White)};Image(painterResource(R.drawable.art_media),"Blue record player",Modifier.size(128.dp,111.dp),contentScale=ContentScale.Fit)}
                    Spacer(Modifier.height(17.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                        DeckButton(Icons.Outlined.SkipPrevious,"Previous track",Modifier.weight(1f)){send("Previous track",HidConsumer.PREV_TRACK)}
                        Row(Modifier.weight(1.95f).height(48.dp).clip(RoundedCornerShape(12.dp)).background(Signal).clickable(role=Role.Button){send("Play / pause",HidConsumer.PLAY_PAUSE)},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){Icon(Icons.Outlined.PlayArrow,null,Modifier.size(19.dp),tint=Ink);Text("Play / pause",style=MaterialTheme.typography.labelMedium,color=Ink)}
                        DeckButton(Icons.Outlined.SkipNext,"Next track",Modifier.weight(1f)){send("Next track",HidConsumer.NEXT_TRACK)};DeckButton(Icons.Outlined.Stop,"Stop",Modifier.weight(.8f)){send("Stop",HidConsumer.STOP)}
                    }
                }
            }
            Spacer(Modifier.height(22.dp));SectionTitle("Volume");Spacer(Modifier.height(10.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                KeyCard("Lower",Modifier.weight(1f),63.dp,icon=Icons.AutoMirrored.Outlined.VolumeDown){send("Volume down",HidConsumer.VOLUME_DOWN)};KeyCard("Mute",Modifier.weight(1f),63.dp,icon=Icons.AutoMirrored.Outlined.VolumeMute){send("Toggle mute",HidConsumer.MUTE)};KeyCard("Raise",Modifier.weight(1f),63.dp,icon=Icons.AutoMirrored.Outlined.VolumeUp){send("Volume up",HidConsumer.VOLUME_UP)}
            }
            Spacer(Modifier.height(22.dp));SectionTitle("Display");Spacer(Modifier.height(10.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){KeyCard("Dimmer",Modifier.weight(1f),57.dp,icon=Icons.Outlined.BrightnessLow){send("Brightness down",HidConsumer.BRIGHTNESS_DOWN)};KeyCard("Brighter",Modifier.weight(1f),57.dp,icon=Icons.Outlined.BrightnessHigh){send("Brightness up",HidConsumer.BRIGHTNESS_UP)}};Spacer(Modifier.height(7.dp));Text("Brightness controls require a compatible host display.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp));Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(12.dp)).padding(13.dp)){CodeLabel(if(connected)"LAST CONTROL" else "OFFLINE INPUT PREVIEW",size=8.sp);Spacer(Modifier.height(4.dp));Text(last,style=MaterialTheme.typography.titleSmall)};Spacer(Modifier.height(20.dp))
        }
    }
}
@Composable private fun DeckButton(icon:ImageVector,label:String,modifier:Modifier,click:()->Unit){Box(modifier.height(48.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha=.11f)).clickable(role=Role.Button,onClick=click),contentAlignment=Alignment.Center){Icon(icon,label,Modifier.size(24.dp),tint=Color.White)}}

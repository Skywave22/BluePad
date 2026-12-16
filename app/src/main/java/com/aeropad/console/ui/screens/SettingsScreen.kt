package com.aeropad.console.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Mouse
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeropad.console.BuildConfig
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.model.ThemeMode
import com.aeropad.console.ui.navigation.Routes
import com.aeropad.console.ui.studio.AeroMark
import com.aeropad.console.ui.studio.BrandBar
import com.aeropad.console.ui.studio.CodeLabel
import com.aeropad.console.ui.studio.Edge
import com.aeropad.console.ui.studio.PageIntro
import com.aeropad.console.ui.studio.SectionTitle
import com.aeropad.console.ui.studio.StudioRow
import com.aeropad.console.ui.theme.LavenderTile
import com.aeropad.console.ui.theme.MintTile
import com.aeropad.console.ui.theme.PeachTile
import com.aeropad.console.ui.theme.SkyTile
import com.aeropad.console.viewmodel.ConnectionViewModel
import com.aeropad.console.viewmodel.SettingsViewModel

@Composable
fun Panel(content:@Composable ColumnScope.()->Unit) {
    val shape=RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface).border(.8.dp,MaterialTheme.colorScheme.outline,shape).padding(15.dp),content=content)
}

@Composable
fun PreferenceToggle(label:String,detail:String,on:Boolean,change:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().toggleable(value=on,role=Role.Switch,onValueChange=change).padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)){Text(label,style=MaterialTheme.typography.titleSmall);Text(detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        Spacer(Modifier.width(10.dp));Switch(checked=on,onCheckedChange=null)
    }
}

@Composable
fun SettingsScreen(onNavigate:(String)->Unit,onBack:()->Unit,vm:SettingsViewModel=studioViewModel(),connectionVm:ConnectionViewModel=studioViewModel()) {
    val settings by vm.app.collectAsStateWithLifecycle();val connection by connectionVm.connectionState.collectAsStateWithLifecycle()
    var about by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        com.aeropad.console.ui.studio.StudioTopAppBar(title={Text("Preferences")},navigationIcon={IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Back")}})
        LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=Edge,end=Edge,bottom=25.dp)) {
            item {Spacer(Modifier.height(14.dp))}
            item {Panel {
                CodeLabel("APPEARANCE",color=MaterialTheme.colorScheme.primary,size=9.sp);Spacer(Modifier.height(5.dp));Text("Console theme",style=MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(13.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                    listOf(Triple(ThemeMode.LIGHT,"Light",Icons.Outlined.LightMode),Triple(ThemeMode.DARK,"Dark",Icons.Outlined.DarkMode),Triple(ThemeMode.SYSTEM,"System",Icons.Outlined.SettingsBrightness)).forEach { (mode,label,icon)->
                        val active=mode==settings.theme;val shape=RoundedCornerShape(11.dp)
                        Column(Modifier.weight(1f).height(62.dp).clip(shape).background(if(active)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background).border(if(active)1.2.dp else .7.dp,if(active)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,shape).selectable(selected=active,role=Role.RadioButton,onClick={vm.setTheme(mode)}),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                            Icon(icon,null,Modifier.size(20.dp),tint=if(active)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant);Spacer(Modifier.height(4.dp));Text(label,style=MaterialTheme.typography.labelMedium,color=if(active)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            };Spacer(Modifier.height(22.dp)) }
            item {SectionTitle("Interaction");Spacer(Modifier.height(10.dp));Panel {
                PreferenceToggle("Touch feedback","Vibrate when a control is pressed",settings.touchVibrations,vm::setTouchVibrations);HorizontalDivider(color=MaterialTheme.colorScheme.outline)
                PreferenceToggle("Show touches","Color each finger on trackpads and keyboards",settings.showTouches,vm::setShowTouches);HorizontalDivider(color=MaterialTheme.colorScheme.outline)
                PreferenceToggle("Keep screen awake","Keep controls ready during a session",settings.keepScreenOn,vm::setKeepScreenOn);HorizontalDivider(color=MaterialTheme.colorScheme.outline)
                PreferenceToggle("Reduce motion","Keep transitions and controls still",settings.reduceMotion,vm::setReduceMotion)
            };Spacer(Modifier.height(22.dp))}
            item {SectionTitle("Control tuning");Spacer(Modifier.height(10.dp))}
            item {StudioRow("Trackpad","Sensitivity, scrolling and gestures",Icons.Outlined.Mouse,LavenderTile,{onNavigate("${Routes.ADVANCED}?section=mouse")});Spacer(Modifier.height(8.dp))}
            item {StudioRow("Keyboard","Text input and key timing",Icons.Outlined.Keyboard,MintTile,{onNavigate("${Routes.ADVANCED}?section=keyboard")});Spacer(Modifier.height(8.dp))}
            item {StudioRow("Gamepad","Mapping, dead zones and motion",Icons.Outlined.SportsEsports,PeachTile,{onNavigate("${Routes.ADVANCED}?section=gamepad")});Spacer(Modifier.height(22.dp))}
            item {SectionTitle("System");Spacer(Modifier.height(10.dp))}
            item {StudioRow("Paired devices","Manage hosts and device profiles",Icons.Outlined.Bluetooth,SkyTile,{onNavigate(Routes.DEVICES)});Spacer(Modifier.height(8.dp))}
            item {StudioRow("Advanced settings","Appearance, power and diagnostics",Icons.Outlined.Tune,LavenderTile,{onNavigate(Routes.ADVANCED)});Spacer(Modifier.height(8.dp))}
            item {StudioRow("Help & gestures","A guide to your wireless workspace",Icons.AutoMirrored.Outlined.HelpOutline,MintTile,{onNavigate(Routes.HELP)});Spacer(Modifier.height(8.dp))}
            item {StudioRow("About AeroPad","Console edition  ·  v${BuildConfig.VERSION_NAME}",Icons.Outlined.Info,PeachTile,{about=true})}
        }
    }
    if(about) AlertDialog(onDismissRequest={about=false},icon={AeroMark(42.dp)},title={Text("AeroPad Console")},text={Column {CodeLabel("VERSION ${BuildConfig.VERSION_NAME}",color=MaterialTheme.colorScheme.primary);Spacer(Modifier.height(12.dp));Text("A local console for your keyboard, mouse, gamepad and TV. Bluetooth HID connects compatible hosts; supported phones can also send infrared TV commands. No account or cloud connection is required.");Spacer(Modifier.height(14.dp));Text("Licensed under the MIT License. Space Grotesk is licensed under the SIL Open Font License.",style=MaterialTheme.typography.bodySmall)}},confirmButton={TextButton(onClick={about=false}){Text("Done")}})
}

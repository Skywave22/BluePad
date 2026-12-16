package com.aeropad.console.ui.screens.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Mouse
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aeropad.console.domain.LayoutEditorOps
import com.aeropad.console.model.widgets.WidgetType
import com.aeropad.console.ui.components.KeyCard
import com.aeropad.console.ui.studio.CodeLabel
import com.aeropad.console.ui.studio.Edge
import com.aeropad.console.ui.studio.StudioRow
import com.aeropad.console.ui.theme.LavenderTile
import com.aeropad.console.ui.theme.MintTile
import com.aeropad.console.ui.theme.PeachTile
import com.aeropad.console.ui.theme.SkyTile
import com.aeropad.console.viewmodel.LayoutEditorViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioEditorSheet(controls:Boolean,vm:LayoutEditorViewModel,onDismiss:()->Unit) {
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=Edge),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            CodeLabel("LAYOUT STUDIO",color=MaterialTheme.colorScheme.primary);Text(if(controls)"Add a control" else "Canvas tools",style=MaterialTheme.typography.headlineMedium);Spacer(Modifier.height(4.dp))
            if(controls) {
                val widgets=listOf(Triple(WidgetType.BUTTON,"Button","A key, mouse click, media action or macro"),Triple(WidgetType.TRACKPAD,"Trackpad","A relative pointer surface"),Triple(WidgetType.SCROLL_STRIP,"Scroll strip","A vertical scrolling area"),Triple(WidgetType.JOYSTICK,"Joystick","An analog control stick"),Triple(WidgetType.DPAD,"D-pad","Four-way directional navigation"),Triple(WidgetType.SLIDER,"Slider","A draggable value control"),Triple(WidgetType.GESTURE_ZONE,"Gesture zone","Bind a swipe in each direction"))
                val icons=listOf(Icons.Outlined.AddBox,Icons.Outlined.Mouse,Icons.Outlined.SwapVert,Icons.Outlined.Gamepad,Icons.Outlined.OpenWith,Icons.Outlined.Tune,Icons.Outlined.Gesture)
                val tones=listOf(LavenderTile,MintTile,PeachTile,SkyTile)
                widgets.forEachIndexed {i,(type,title,detail)->StudioRow(title,detail,icons[i],tones[i%4],{vm.addWidget(type);onDismiss()})}
            } else {
                Text("Templates",style=MaterialTheme.typography.titleMedium);Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){KeyCard("Gamepad",Modifier.weight(1f)){vm.applyTemplate("gamepad");onDismiss()};KeyCard("Trackpad + keys",Modifier.weight(1f)){vm.applyTemplate("pc_combo");onDismiss()}}
                Spacer(Modifier.height(5.dp));Text("Split into zones",style=MaterialTheme.typography.titleMedium);Text("Replace the canvas with a starting arrangement. Undo restores your previous arrangement.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                val arrangements=listOf(Triple("Trackpad + keys",LayoutEditorOps.ZoneSplit.TOP_BOTTOM_THIRDS,listOf(WidgetType.TRACKPAD,WidgetType.BUTTON)),Triple("Horizontal split",LayoutEditorOps.ZoneSplit.HORIZONTAL_2,listOf(WidgetType.TRACKPAD,WidgetType.DPAD)),Triple("Vertical split",LayoutEditorOps.ZoneSplit.VERTICAL_2,listOf(WidgetType.JOYSTICK,WidgetType.BUTTON)),Triple("Four-button grid",LayoutEditorOps.ZoneSplit.GRID_2X2,List(4){WidgetType.BUTTON}),Triple("Side column",LayoutEditorOps.ZoneSplit.QUARTER_MAIN,listOf(WidgetType.TRACKPAD,WidgetType.SLIDER,WidgetType.BUTTON)),Triple("Corner controls",LayoutEditorOps.ZoneSplit.CORNER_ZONES,List(4){WidgetType.BUTTON}+WidgetType.GESTURE_ZONE))
                arrangements.chunked(2).forEach {pair->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){pair.forEach{(label,split,types)->KeyCard(label,Modifier.weight(1f),height=45.dp){vm.applyZoneSplit(split,types);onDismiss()}}}}
            };Spacer(Modifier.height(18.dp))
        }
    }
}

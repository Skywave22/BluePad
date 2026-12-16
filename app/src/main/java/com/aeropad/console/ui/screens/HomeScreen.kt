package com.aeropad.console.ui.screens

import androidx.core.content.edit
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Devices
import com.aeropad.console.ui.theme.SkyTile
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.ui.navigation.Routes
import com.aeropad.console.ui.studio.BrandBar
import com.aeropad.console.ui.studio.CodeLabel
import com.aeropad.console.ui.studio.ControlTile
import com.aeropad.console.ui.studio.Edge
import com.aeropad.console.ui.studio.PageIntro
import com.aeropad.console.ui.studio.PairingHero
import com.aeropad.console.ui.studio.SectionTitle
import com.aeropad.console.ui.studio.SquareAction
import com.aeropad.console.ui.studio.StudioRow
import com.aeropad.console.ui.studio.studioControls
import com.aeropad.console.ui.theme.Ink
import com.aeropad.console.ui.theme.LavenderTile
import com.aeropad.console.ui.theme.MintTile
import com.aeropad.console.viewmodel.ConnectionViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onNavigate:(String)->Unit, vm:ConnectionViewModel=studioViewModel()) {
    val connection by vm.connectionState.collectAsStateWithLifecycle()
    val context=LocalContext.current
    val preferences=remember(context) { context.getSharedPreferences("studio_workspace",Context.MODE_PRIVATE) }
    var workspace by rememberSaveable { mutableStateOf(preferences.getString("active_workspace","Desk")?.takeIf { it in listOf("Desk","Living room","Play") } ?: "Desk") }
    val pinKey=if(workspace=="Desk") "quick_controls" else "pins_$workspace"
    val defaults=when(workspace){
        "Living room" -> listOf(Routes.ANDROID,Routes.MULTIMEDIA,Routes.KEYBOARD,Routes.TOUCH).joinToString(",")
        "Play" -> listOf(Routes.GAMEPAD,Routes.GAMEPAD_BUILDER,Routes.MY_LAYOUT,Routes.SHORTCUTS).joinToString(",")
        else -> studioControls.take(4).joinToString(",") { it.route }
    }
    var pinnedCsv by remember(pinKey) { mutableStateOf(preferences.getString(pinKey,defaults) ?: defaults) }
    val pinned=remember(pinnedCsv,defaults) { pinnedCsv.split(',').distinct().mapNotNull { route -> studioControls.find { it.route==route } }.take(4).ifEmpty { defaults.split(',').mapNotNull { route->studioControls.find { it.route==route } } } }
    var editing by rememberSaveable { mutableStateOf(false) }
    var cards by remember(workspace){mutableStateOf(preferences.getBoolean("cards_$workspace",false))}
    Column(Modifier.fillMaxSize()) {
        BrandBar(connection) { onNavigate(Routes.CONNECTION) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide=maxWidth>=570.dp && (maxWidth>maxHeight || maxWidth>=760.dp)
            val profile: @Composable ()->Unit = {
                PageIntro("YOUR WORKSPACE","Control center","01 / 04") { SquareAction(Icons.Outlined.Tune,"Customize quick controls",{editing=true}) }
                PairingHero(connection,onConnect={onNavigate(when(workspace){"Living room"->Routes.ANDROID;"Play"->Routes.GAMEPAD;else->Routes.CONNECTION})},workspace=workspace,selectWorkspace={selected->workspace=selected;preferences.edit{putString("active_workspace",selected)}})
            }
            val modules: @Composable ()->Unit = {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.weight(1f)){SectionTitle("Quick controls","View all"){onNavigate(Routes.CONTROLS)}}
                    Spacer(Modifier.width(9.dp));IconButton(onClick={cards=!cards;preferences.edit{putBoolean("cards_$workspace",cards)}},modifier=Modifier.size(36.dp)){Icon(if(cards)Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,if(cards)"Use list view" else "Use card view",Modifier.size(19.dp),tint=MaterialTheme.colorScheme.primary)}
                }
                Spacer(Modifier.height(7.dp))
                if(cards) Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    pinned.chunked(2).forEach {pair->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        pair.forEach { c->PinnedCard(c,Modifier.weight(1f)){onNavigate(c.route)} }
                        if(pair.size==1)Spacer(Modifier.weight(1f))
                    }}
                } else Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).border(.8.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(16.dp))) {
                    pinned.forEachIndexed { i,item ->
                        if(i>0) HorizontalDivider(Modifier.padding(horizontal=12.dp),color=MaterialTheme.colorScheme.outline,thickness=.6.dp)
                        ControlTile(item,studioControls.indexOf(item)+1){onNavigate(item.route)}
                    }
                }
            }
            val tools: @Composable ()->Unit = {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                    CompactTool("Layout console",Icons.Outlined.DashboardCustomize,LavenderTile,Modifier.weight(1f)){onNavigate(Routes.LAYOUTS)}
                    CompactTool("Macro builder",Icons.Outlined.Bolt,MintTile,Modifier.weight(1f)){onNavigate(Routes.MACROS)}
                }
            }
            if(wide) Row(Modifier.fillMaxSize().padding(horizontal=Edge),horizontalArrangement=Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom=14.dp)){profile()}
                Column(Modifier.weight(1.08f).verticalScroll(rememberScrollState()).padding(vertical=15.dp)){modules();Spacer(Modifier.height(12.dp));tools()}
            } else LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=Edge,end=Edge,bottom=20.dp)) {
                item { profile() }
                item { Spacer(Modifier.height(18.dp));modules() }
                item { Spacer(Modifier.height(18.dp));SectionTitle("Console tools");Spacer(Modifier.height(8.dp));tools() }
            }
        }
    }
    if(editing) {
        var draftCsv by rememberSaveable(pinKey){mutableStateOf(pinned.joinToString(","){it.route})}
        val draft=remember(draftCsv){draftCsv.split(',').filter(String::isNotBlank)}
        ModalBottomSheet(onDismissRequest={editing=false},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().padding(horizontal=Edge)) {
                CodeLabel("WORKSPACE SETTINGS",color=MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp));Text("Pin your controls",style=MaterialTheme.typography.headlineMedium)
                Text(if(draft.size==4) "Use the arrows to reorder. Unpin one to add another control." else "Pin up to four controls. Use the arrows to change their order.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.weight(1f,fill=false).heightIn(max=350.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    items(draft.mapNotNull{r->studioControls.find{it.route==r}}+studioControls.filterNot{it.route in draft},key={it.route}) { item ->
                        val checked=item.route in draft;val enabled=checked || draft.size<4
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).toggleable(value=checked,enabled=enabled,role=Role.Checkbox) { on -> draftCsv=(if(on) draft+item.route else draft-item.route).joinToString(",") }.padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.size(34.dp).background(item.tint,RoundedCornerShape(9.dp)),contentAlignment=Alignment.Center) { Icon(item.icon,null,Modifier.size(19.dp),tint=Ink) }
                            Spacer(Modifier.width(11.dp));Text(item.title,Modifier.weight(1f),style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.onSurface.copy(alpha=if(enabled)1f else .52f))
                            if(checked){val position=draft.indexOf(item.route)
                                fun move(by:Int){val to=position+by;if(to in draft.indices)draftCsv=draft.toMutableList().apply{add(to,removeAt(position))}.joinToString(",")}
                                IconButton(enabled=position>0,onClick={move(-1)},modifier=Modifier.size(36.dp)){Icon(Icons.Outlined.KeyboardArrowUp,"Move ${item.title} up",Modifier.size(18.dp))}
                                IconButton(enabled=position<draft.lastIndex,onClick={move(1)},modifier=Modifier.size(36.dp)){Icon(Icons.Outlined.KeyboardArrowDown,"Move ${item.title} down",Modifier.size(18.dp))}
                            }
                            Box(Modifier.size(21.dp).background(if(checked)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,RoundedCornerShape(6.dp)).border(1.dp,if(checked)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,RoundedCornerShape(6.dp)),contentAlignment=Alignment.Center) { if(checked)Icon(Icons.Outlined.Check,null,Modifier.size(15.dp),tint=MaterialTheme.colorScheme.onPrimary) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp));Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                    IconButton(onClick={draftCsv=defaults},enabled=draftCsv!=defaults){Icon(Icons.Outlined.RestartAlt,"Restore workspace defaults")}
                    Button(onClick={pinnedCsv=draftCsv;preferences.edit{putString(pinKey,pinnedCsv)};editing=false},enabled=draft.isNotEmpty(),modifier=Modifier.weight(1f).heightIn(min=46.dp),shape=RoundedCornerShape(12.dp)) { Text("Save quick controls  ·  ${draft.size}/4") }
                };Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable private fun PinnedCard(c:com.aeropad.console.ui.studio.StudioControl,modifier:Modifier,go:()->Unit){
    Box(modifier.heightIn(min=106.dp).clip(RoundedCornerShape(14.dp)).background(c.tint).clickable(role=Role.Button,onClick=go)){
        if(c.art!=null) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(c.art),null,Modifier.align(Alignment.TopEnd).padding(end=8.dp,top=5.dp).size(78.dp,46.dp),contentScale=androidx.compose.ui.layout.ContentScale.Fit)
        else Icon(c.icon,null,Modifier.align(Alignment.TopEnd).padding(10.dp).size(29.dp),tint=Ink)
        Column(Modifier.fillMaxWidth().padding(start=12.dp,end=8.dp,top=8.dp,bottom=10.dp)){
            CodeLabel(c.category.uppercase(),color=Ink.copy(alpha=.75f),size=androidx.compose.ui.unit.TextUnit(8f,androidx.compose.ui.unit.TextUnitType.Sp));Spacer(Modifier.height(32.dp));Text(c.title,style=MaterialTheme.typography.titleMedium,color=Ink);Text(c.detail,style=MaterialTheme.typography.bodySmall,color=Ink.copy(alpha=.8f))
        }
    }
}

@Composable
private fun CompactTool(title:String,icon:androidx.compose.ui.graphics.vector.ImageVector,tint:androidx.compose.ui.graphics.Color,modifier:Modifier,onClick:()->Unit) {
    Row(modifier.clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.surface).border(.8.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(13.dp)).clickable(role=Role.Button,onClick=onClick).padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).background(tint,RoundedCornerShape(8.dp)),contentAlignment=Alignment.Center){Icon(icon,null,Modifier.size(17.dp),tint=Ink)}
        Spacer(Modifier.width(8.dp));Text(title,style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.onSurface,maxLines=2)
    }
}

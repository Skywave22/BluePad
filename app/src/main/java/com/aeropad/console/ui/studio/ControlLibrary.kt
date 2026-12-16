package com.aeropad.console.ui.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowOutward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.ui.navigation.Routes
import com.aeropad.console.ui.theme.Ink
import com.aeropad.console.viewmodel.ConnectionViewModel

@Composable
fun StudioSearch(value:String,onChange:(String)->Unit,hint:String) {
    val focus=LocalFocusManager.current; val keyboard=LocalSoftwareKeyboardController.current
    val source=remember {MutableInteractionSource()};val focused by source.collectIsFocusedAsState()
    BasicTextField(value,{onChange(it.take(200))},Modifier.fillMaxWidth().semantics { contentDescription=hint },singleLine=true,interactionSource=source,
        textStyle=MaterialTheme.typography.bodyMedium.copy(color=MaterialTheme.colorScheme.onSurface),cursorBrush=SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={keyboard?.hide();focus.clearFocus()}),
        decorationBox={inner->
            Row(Modifier.fillMaxWidth().heightIn(min=47.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.surface).border(if(focused)1.5.dp else .9.dp,if(focused)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,RoundedCornerShape(13.dp)).padding(start=13.dp,end=5.dp),verticalAlignment=Alignment.CenterVertically){
                Icon(Icons.Outlined.Search,null,Modifier.size(20.dp),tint=if(focused)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(9.dp));Box(Modifier.weight(1f).padding(vertical=10.dp)){if(value.isEmpty())Text(hint,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant);inner()}
                if(value.isNotEmpty()) IconButton(onClick={onChange("")},modifier=Modifier.size(40.dp)){Icon(Icons.Outlined.Close,"Clear search",Modifier.size(17.dp))}
            }
        })
}

@Composable
fun FilterTabs(labels:List<String>,selected:String,onSelect:(String)->Unit,modifier:Modifier=Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()).selectableGroup(),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        labels.forEach { label -> val on=selected==label
            Box(Modifier.clip(CircleShape).background(if(on)MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surface).border(.8.dp,if(on)MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline,CircleShape).selectable(selected=on,role=Role.Tab,onClick={onSelect(label)}).padding(horizontal=13.dp,vertical=8.dp),contentAlignment=Alignment.Center) {
                Text(label,style=MaterialTheme.typography.labelMedium,color=if(on)MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlLauncherSheet(state:com.aeropad.console.model.HidConnectionState,recent:List<String>,onClearRecent:()->Unit,onDismiss:()->Unit,onSelect:(String)->Unit){
    var query by rememberSaveable{mutableStateOf("")}
    val found=remember(query){ConsoleDirectory.search(query)}
    val recentItems=if(query.isBlank())recent.mapNotNull {r->ConsoleDirectory.tools.find {it.route==r}} else emptyList()
    val remaining=found.filterNot {it in recentItems}
    val keyboard=LocalSoftwareKeyboardController.current
    fun launch(route:String){keyboard?.hide();onSelect(route)}
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=MaterialTheme.colorScheme.background){
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal=Edge)){
            Box(Modifier.fillMaxWidth().clip(HubShape).background(com.aeropad.console.ui.theme.Graphite)) {
                Blueprint(Modifier.matchParentSize());Row(Modifier.fillMaxWidth().padding(start=16.dp,end=4.dp,top=12.dp,bottom=12.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){CodeLabel("AEROPAD  /  LAUNCHER",color=com.aeropad.console.ui.theme.Signal,size=9.sp);Text("Find a feature",style=MaterialTheme.typography.headlineMedium,color=androidx.compose.ui.graphics.Color.White)};Image(painterResource(com.aeropad.console.R.drawable.art_mouse),null,Modifier.size(54.dp,46.dp),contentScale=ContentScale.Fit);IconButton(onClick=onDismiss){Icon(Icons.Outlined.Close,"Close launcher",tint=androidx.compose.ui.graphics.Color.White)}}
            }
            Spacer(Modifier.height(12.dp));StudioSearch(query,{query=it},"Search controls and tools");Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.fillMaxWidth().weight(1f,fill=false).heightIn(max=420.dp),contentPadding=PaddingValues(bottom=12.dp)){
                if(recentItems.isNotEmpty()){
                    item{Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){CodeLabel("RECENTLY USED",Modifier.weight(1f),size=9.sp);TextButton(onClick=onClearRecent){Text("Clear history")}}}
                    items(recentItems,key={"recent/"+it.route}){c->ControlTile(c,0){launch(c.route)}}
                }
                val grouped=remaining.groupBy {c->ConsoleDirectory.section(c.route)}
                grouped.forEach{(group,features)->
                    item(key="heading/$group"){CodeLabel(group.uppercase(),Modifier.padding(vertical=9.dp),color=MaterialTheme.colorScheme.primary,size=9.sp)}
                    items(features,key={it.route}){c->ControlTile(c,0){launch(c.route)}}
                }
                if(found.isEmpty())item{Column(Modifier.fillMaxWidth().padding(vertical=18.dp),horizontalAlignment=Alignment.CenterHorizontally){Text("No matching controls",style=MaterialTheme.typography.titleMedium);TextButton(onClick={query=""}){Text("Clear search")}}}
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(role=Role.Button){launch(if(state.isConnected)Routes.CONNECTION_HEALTH else Routes.CONNECTION)}.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                Icon(Icons.Outlined.Bluetooth,null,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(9.dp));Text((state as? com.aeropad.console.model.HidConnectionState.Connected)?.device?.name ?: "Device pairing",Modifier.weight(1f),style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis);Text(if(state.isConnected)"Link health" else "Open",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(5.dp));Icon(Icons.Outlined.ArrowOutward,null,Modifier.size(14.dp))
            };Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun ControlLibrary(onNavigate:(String)->Unit,vm:ConnectionViewModel=studioViewModel()) {
    val connection by vm.connectionState.collectAsStateWithLifecycle()
    var query by rememberSaveable {mutableStateOf("")}
    var selected by rememberSaveable {mutableStateOf<String?>(null)}
    val shelf=ConsoleDirectory.remoteShelves.firstOrNull{it.title==selected}
    val results=remember(query,shelf){
        if(query.isNotBlank())ConsoleDirectory.search(query).filter{shelf==null || it.route in shelf.routes}
        else shelf?.routes?.mapNotNull{ConsoleDirectory.destinations[it]}.orEmpty()
    }
    val focus=LocalFocusManager.current
    val keyboard=LocalSoftwareKeyboardController.current
    fun reset(){query="";selected=null;focus.clearFocus();keyboard?.hide()}
    androidx.activity.compose.BackHandler(enabled=query.isNotBlank() || shelf!=null){if(query.isNotEmpty()){query="";focus.clearFocus();keyboard?.hide()}else selected=null}
    Column(Modifier.fillMaxSize()) {
        BrandBar(connection){onNavigate(Routes.CONNECTION)}
        LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=Edge,end=Edge,bottom=22.dp)) {
            item {PageIntro("USE A REMOTE",shelf?.title ?: "Control library","") {if(shelf!=null) SquareAction(Icons.Outlined.Close,"Back to collections",::reset)}}
            item {StudioSearch(query,{query=it},"Find a control");Spacer(Modifier.height(17.dp))}
            if(query.isBlank() && shelf==null){
                item {SectionTitle("Browse by task");Spacer(Modifier.height(10.dp))}
                items(ConsoleDirectory.remoteShelves,key={it.title}){part->
                    val first=ConsoleDirectory.destinations.getValue(part.routes.first())
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).border(.8.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(16.dp)).clickable(role=Role.Button){selected=part.title}.padding(11.dp),verticalAlignment=Alignment.CenterVertically){
                        Box(Modifier.size(73.dp,64.dp).clip(RoundedCornerShape(11.dp)).background(part.tint),contentAlignment=Alignment.Center){if(first.art!=null)Image(painterResource(first.art),null,Modifier.fillMaxSize().padding(5.dp),contentScale=ContentScale.Fit)else Icon(part.icon,null,Modifier.size(28.dp),tint=Ink)}
                        Spacer(Modifier.width(13.dp));Column(Modifier.weight(1f)){CodeLabel("${part.routes.size} ${if(part.routes.size==1)"CONTROL" else "CONTROLS"}",color=MaterialTheme.colorScheme.primary,size=8.sp);Spacer(Modifier.height(2.dp));Text(part.title,style=MaterialTheme.typography.titleMedium);Text(part.caption,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                        Icon(Icons.Outlined.ChevronRight,null,Modifier.size(19.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                    };Spacer(Modifier.height(8.dp))
                }
                item{Spacer(Modifier.height(8.dp));StudioRow("Looking for builders?","Layouts, gamepad design and macros live in Console.",Icons.Outlined.Layers,com.aeropad.console.ui.theme.LavenderTile,{onNavigate(Routes.STUDIO)})}
            }else {
                item {CodeLabel(if(query.isBlank())shelf?.caption?.uppercase().orEmpty() else "${results.size} ${if(results.size==1)"RESULT" else "RESULTS"}",size=9.sp);Spacer(Modifier.height(8.dp))}
                items(results,key={it.route}){c->Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.surface).border(.7.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(13.dp))){ControlTile(c,0){onNavigate(c.route)}};Spacer(Modifier.height(7.dp))}
                if(results.isEmpty())item{Column(Modifier.fillMaxWidth().padding(vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Outlined.Search,null,Modifier.size(26.dp),tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.height(8.dp));Text("No matching features",style=MaterialTheme.typography.titleMedium);Text("Try a device name, action or tool.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant);TextButton(onClick={if(shelf!=null)selected=null else query=""}){Text(if(shelf!=null)"Search all features" else "Clear search")}}}
            }
        }
    }
}

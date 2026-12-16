package com.aeropad.console.ui.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Architecture
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeropad.console.data.layout.LayoutProfile
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.model.widgets.LayoutSpec
import com.aeropad.console.model.widgets.WidgetType
import com.aeropad.console.ui.navigation.Routes
import com.aeropad.console.ui.theme.Graphite
import com.aeropad.console.ui.theme.Ink
import com.aeropad.console.ui.theme.LavenderTile
import com.aeropad.console.ui.theme.Lilac
import com.aeropad.console.ui.theme.MintTile
import com.aeropad.console.ui.theme.PeachTile
import com.aeropad.console.ui.theme.Signal
import com.aeropad.console.ui.theme.SkyTile
import com.aeropad.console.viewmodel.ConnectionViewModel
import com.aeropad.console.viewmodel.LayoutsViewModel

@Composable
fun LayoutPreview(spec:LayoutSpec,modifier:Modifier=Modifier) {
    val base=listOf(LavenderTile,MintTile,PeachTile,SkyTile)[(spec.name.hashCode() and Int.MAX_VALUE)%4]
    Canvas(modifier.clip(RoundedCornerShape(10.dp)).background(base).padding(7.dp)) {
        if(spec.widgets.isEmpty()) { drawLine(Ink.copy(alpha=.3f),center-Offset(7.dp.toPx(),0f),center+Offset(7.dp.toPx(),0f),1.5.dp.toPx());drawLine(Ink.copy(alpha=.3f),center-Offset(0f,7.dp.toPx()),center+Offset(0f,7.dp.toPx()),1.5.dp.toPx()) }
        spec.widgets.forEachIndexed { index,w -> val f=w.frame;val at=Offset(f.x*size.width,f.y*size.height);val sz=Size((f.w*size.width-1f).coerceAtLeast(1f),(f.h*size.height-1f).coerceAtLeast(1f));val c=if(index%4==0)Ink.copy(alpha=.58f) else Ink.copy(alpha=.25f)
            if(w.type==WidgetType.JOYSTICK)drawOval(c,at,sz) else drawRoundRect(c,at,sz,CornerRadius(2.dp.toPx(),2.dp.toPx()))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayoutStudio(vm:LayoutsViewModel,onEdit:(Long)->Unit,onImport:()->Unit,initiallyCreate:Boolean=false,onBack:()->Unit,connectionVm:ConnectionViewModel=studioViewModel()) {
    val connection by connectionVm.connectionState.collectAsStateWithLifecycle();val profiles by vm.filteredProfiles.collectAsStateWithLifecycle();val all by vm.profiles.collectAsStateWithLifecycle();val query by vm.searchQuery.collectAsStateWithLifecycle()
    val go=LocalStudioNavigate.current;var selected by rememberSaveable { mutableStateOf("All") };var create by rememberSaveable { mutableStateOf(initiallyCreate) };var delete by remember { mutableStateOf<LayoutProfile?>(null) }
    val shown=remember(profiles,selected){profiles.filter { selected=="All" || if(selected=="My layouts")!it.isBuiltIn else it.isBuiltIn }.sortedWith(compareBy<LayoutProfile> { it.isBuiltIn }.thenBy { if(it.isBuiltIn) when(it.spec.name) {"Trackpad + Keys"->0;"Media Remote"->1;"Gamepad Template"->2;else->3} else 0 }.thenByDescending { it.id })}
    Column(Modifier.fillMaxSize()) {
        StudioTopAppBar(title={Text("Layout console")},navigationIcon={IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Back")}},actions={IconButton(onClick=onImport){Icon(Icons.Outlined.FileDownload,"Import layout")}})
        LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=Edge,end=Edge,bottom=24.dp)) {
            item {Spacer(Modifier.height(14.dp))}
            item {Box(Modifier.fillMaxWidth().height(108.dp).clip(HubShape).background(Graphite).clickable(role=Role.Button){create=true}) {
                Blueprint(Modifier.fillMaxSize());Column(Modifier.align(Alignment.CenterStart).padding(start=17.dp,end=60.dp)) {CodeLabel("LAYOUT BUILDER",color=Lilac,size=9.sp);Spacer(Modifier.height(6.dp));Text("Make it yours.",style=MaterialTheme.typography.headlineMedium,color=Color.White);Text("Start with a template or a blank canvas.",style=MaterialTheme.typography.bodySmall,color=Color(0xFFD8D1E2))}
                Box(Modifier.align(Alignment.CenterEnd).padding(end=15.dp).size(34.dp).background(Signal,CircleShape),contentAlignment=Alignment.Center) {Icon(Icons.Outlined.Add,"Create a layout",Modifier.size(21.dp),tint=Ink)}
            };Spacer(Modifier.height(20.dp));SectionTitle("Your collection");Spacer(Modifier.height(10.dp));StudioSearch(query,vm::setSearchQuery,"Search layouts");Spacer(Modifier.height(11.dp));FilterTabs(listOf("All","My layouts","Templates"),selected,{selected=it});Spacer(Modifier.height(15.dp)) }
            items(shown,key={it.id}) { profile -> var menu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface).border(.8.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(14.dp)).clickable(role=Role.Button){vm.openProfile(profile.id)}.padding(start=10.dp,top=10.dp,bottom=10.dp,end=3.dp),verticalAlignment=Alignment.CenterVertically) {
                    LayoutPreview(profile.spec,Modifier.size(64.dp,54.dp));Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)) {
                        CodeLabel(if(profile.isBuiltIn)"TEMPLATE" else "CUSTOM LAYOUT",color=MaterialTheme.colorScheme.primary,size=8.sp,tracking=.9.sp);Spacer(Modifier.height(2.dp));Text(profile.spec.name,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis);Text("${profile.spec.widgets.size} widgets" + if(profile.spec.category.isNotBlank())"  ·  ${profile.spec.category}" else "",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    Box { IconButton(onClick={menu=true}) { Icon(Icons.Outlined.MoreHoriz,"Options for ${profile.spec.name}") };DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                        DropdownMenuItem(text={Text("Edit layout")},leadingIcon={Icon(Icons.Outlined.DriveFileRenameOutline,null)},onClick={menu=false;onEdit(profile.id)})
                        DropdownMenuItem(text={Text("Duplicate")},leadingIcon={Icon(Icons.Outlined.ContentCopy,null)},onClick={menu=false;vm.duplicate(profile.id)})
                        DropdownMenuItem(text={Text("Export JSON")},leadingIcon={Icon(Icons.Outlined.FileUpload,null)},onClick={menu=false;vm.requestExport(profile.id)})
                        if(!profile.isBuiltIn)DropdownMenuItem(text={Text("Delete",color=MaterialTheme.colorScheme.error)},leadingIcon={Icon(Icons.Outlined.DeleteOutline,null)},onClick={menu=false;delete=profile})
                    } }
                };Spacer(Modifier.height(8.dp))
            }
            if(shown.isEmpty())item {Column(Modifier.fillMaxWidth().padding(vertical=22.dp),horizontalAlignment=Alignment.CenterHorizontally) {Icon(Icons.Outlined.Layers,null,Modifier.size(32.dp),tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.height(8.dp));Text(if(query.isNotBlank())"No matching layouts" else if(all.isEmpty())"Preparing your collection" else "Your canvas is waiting",style=MaterialTheme.typography.titleMedium);Text(if(query.isNotBlank())"Try a different search." else "Create a layout to make this space your own.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant);TextButton(onClick={if(query.isNotBlank())vm.setSearchQuery("") else create=true}){Text(if(query.isNotBlank())"Clear search" else "New layout")} }}
        }
    }
    if(create) {
        var name by rememberSaveable{mutableStateOf("")};var template by rememberSaveable{mutableStateOf("Blank canvas")};var saving by remember{mutableStateOf(false)}
        ModalBottomSheet(onDismissRequest={if(!saving)create=false},containerColor=MaterialTheme.colorScheme.background,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=Edge)) {
                CodeLabel("LAYOUT BUILDER",color=MaterialTheme.colorScheme.primary);Spacer(Modifier.height(5.dp));Text("New layout",style=MaterialTheme.typography.headlineMedium);Spacer(Modifier.height(14.dp))
                OutlinedTextField(name,{name=it.take(LayoutSpec.NAME_MAX)},Modifier.fillMaxWidth(),label={Text("Layout name")},placeholder={Text("My desktop controller")},supportingText={Text("${name.length} / ${LayoutSpec.NAME_MAX}")},singleLine=true,shape=RoundedCornerShape(12.dp));Spacer(Modifier.height(16.dp));CodeLabel("STARTING POINT",size=9.sp);Spacer(Modifier.height(7.dp))
                listOf("Blank canvas","Trackpad + keys","Gamepad","Media remote").forEach { n->val chosen=n==template
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if(chosen)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface).clickable(role=Role.RadioButton){template=n}.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {Text(n,Modifier.weight(1f),style=MaterialTheme.typography.titleSmall);if(chosen)Icon(Icons.Outlined.Check,null,Modifier.size(17.dp),tint=MaterialTheme.colorScheme.primary)};Spacer(Modifier.height(5.dp))
                }
                Spacer(Modifier.height(12.dp));Button(onClick={saving=true;vm.createNamed(name.trim(),when(template){"Trackpad + keys"->"pc_combo";"Gamepad"->"gamepad";"Media remote"->"media";else->"blank"}) {id->saving=false;if(id!=null){create=false;onEdit(id)} }},enabled=name.isNotBlank()&&!saving,modifier=Modifier.fillMaxWidth().height(46.dp),shape=RoundedCornerShape(12.dp)){ Text(if(saving)"Creating…" else "Create layout") };Spacer(Modifier.height(20.dp))
            }
        }
    }
    delete?.let {target->AlertDialog(onDismissRequest={delete=null},title={Text("Delete layout?")},text={Text("“${target.spec.name}” will be removed from your collection. This cannot be undone.")},confirmButton={TextButton(onClick={vm.delete(target.id);delete=null}){Text("Delete",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={delete=null}){Text("Keep layout")}})}
}

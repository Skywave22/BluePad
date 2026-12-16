package com.aeropad.console.ui.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeropad.console.di.StudioGraph
import com.aeropad.console.ui.navigation.Routes
import com.aeropad.console.ui.theme.*

/** Authoring is separate from using a remote. All buttons reuse the original
 * editor/player routes and existing on-device repositories. */
@Composable
fun CreatorHub(go:(String)->Unit){
    val connection by StudioGraph.hidEngine.state.collectAsStateWithLifecycle()
    val profiles by remember {StudioGraph.layoutRepository.observeProfiles()}.collectAsStateWithLifecycle(initialValue=emptyList())
    val personal=remember(profiles){profiles.filterNot{it.isBuiltIn}.take(3)}
    Column(Modifier.fillMaxSize()){
        BrandBar(connection){go(Routes.CONNECTION)}
        LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=Edge,end=Edge,bottom=24.dp)){
            item{PageIntro("BUILD & PERSONALIZE","Creator console","")}
            item{BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min=144.dp).clip(HubShape).background(Brush.horizontalGradient(listOf(Color(0xFF1E293D),Color(0xFF34435C))))){
                Blueprint(Modifier.matchParentSize(),Color(0xFFACBFFF))
                BlueprintModel(Modifier.align(Alignment.CenterEnd).padding(end=9.dp).width(maxWidth*.38f).height(105.dp).rotate(-7f))
                Column(Modifier.fillMaxWidth(.64f).padding(16.dp)){
                    CodeLabel("LAYOUT WORKSHOP",color=ConsoleOrange,size=8.5.sp)
                    Spacer(Modifier.height(7.dp));Text("Make a remote.",style=MaterialTheme.typography.headlineMedium,color=Color.White)
                    Text("Buttons, pads and gestures, arranged your way.",style=MaterialTheme.typography.bodySmall,color=Color(0xFFCFD9E8))
                    Spacer(Modifier.height(11.dp));Row(Modifier.clip(RoundedCornerShape(9.dp)).background(Color.White).clickable(role=Role.Button){go("${Routes.LAYOUTS}?new=true")}.padding(horizontal=11.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Outlined.Add,null,Modifier.size(15.dp),tint=Ink);Spacer(Modifier.width(4.dp));Text("New layout",style=MaterialTheme.typography.labelMedium,color=Ink)}
                }
            };Spacer(Modifier.height(20.dp));SectionTitle("Workbenches");Spacer(Modifier.height(9.dp))}
            item{StudioRow("Layout console","Templates, saved layouts and JSON exchange",Icons.Outlined.Layers,SkyTile,{go(Routes.LAYOUTS)});Spacer(Modifier.height(7.dp))}
            item{StudioRow("Gamepad Builder","Arrange sticks, triggers and game profiles",Icons.Outlined.SportsEsports,PeachTile,{go(Routes.GAMEPAD_BUILDER)});Spacer(Modifier.height(7.dp))}
            item{StudioRow("Macro builder","Create repeatable action sequences",Icons.Outlined.Bolt,MintTile,{go(Routes.MACROS)});Spacer(Modifier.height(19.dp))}
            item{SectionTitle("Use a creation");Spacer(Modifier.height(9.dp));StudioRow("My controller","Play a layout and add your own shortcut keys",Icons.Outlined.DashboardCustomize,LavenderTile,{go(Routes.MY_LAYOUT)})}
            if(personal.isNotEmpty()){
                item{Spacer(Modifier.height(20.dp));SectionTitle("Continue editing","Collection"){go(Routes.LAYOUTS)};Spacer(Modifier.height(7.dp))}
                items(personal,key={it.id}){p->Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role=Role.Button,onClickLabel="Edit ${p.spec.name}"){go("${Routes.LAYOUT_EDITOR}/${p.id}")}.padding(vertical=8.dp,horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){LayoutPreview(p.spec,Modifier.size(48.dp,39.dp));Spacer(Modifier.width(10.dp));Column(Modifier.weight(1f)){Text(p.spec.name,style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.Ellipsis);Text("${p.spec.widgets.size} widgets",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};Icon(Icons.Outlined.Edit,null,Modifier.size(16.dp),tint=MaterialTheme.colorScheme.primary)}}
            }
        }
    }
}
@Composable private fun BlueprintModel(modifier:Modifier){
    Canvas(modifier){
        val w=size.width;val h=size.height;val cr=CornerRadius(10.dp.toPx());drawRoundRect(Color(0xFF879AB9),cornerRadius=cr);drawRoundRect(Color(0xFFCBD8EB),size=Size(w,h*.95f),cornerRadius=cr)
        drawRoundRect(Color(0xFF597198),Offset(w*.07f,h*.09f),Size(w*.63f,h*.48f),CornerRadius(5.dp.toPx()));drawRoundRect(Color(0xFFABBCDA),Offset(w*.74f,h*.09f),Size(w*.18f,h*.48f),CornerRadius(5.dp.toPx()))
        repeat(3){ i->drawRoundRect(if(i==2) ConsoleOrange else Color(0xFFF2F5FC),Offset(w*(.07f+i*.295f),h*.64f),Size(w*.26f,h*.21f),CornerRadius(4.dp.toPx())) }
        val c=Offset(w*.41f,h*.34f);drawCircle(Color.White.copy(alpha=.45f),h*.09f,c,style=Stroke(1.dp.toPx()));drawCircle(Color.White,h*.022f,c)
    }
}

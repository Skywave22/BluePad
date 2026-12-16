package com.aeropad.console.ui.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ArrowOutward
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material3.IconButton
import com.aeropad.console.ui.theme.ConsoleBlue
import com.aeropad.console.ui.theme.ConsoleOrange
import com.aeropad.console.ui.navigation.Routes
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.LaptopMac
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.aeropad.console.R
import com.aeropad.console.model.HidConnectionState
import com.aeropad.console.ui.components.LocalReduceMotion
import com.aeropad.console.ui.theme.Graphite
import com.aeropad.console.ui.theme.Ink
import com.aeropad.console.ui.theme.Iris
import com.aeropad.console.ui.theme.Lilac
import com.aeropad.console.ui.theme.Signal
import com.aeropad.console.ui.theme.StudioSans

val LocalStudioNavigate = staticCompositionLocalOf<(String) -> Unit> { {} }
val LocalConsoleRoute = androidx.compose.runtime.compositionLocalOf<String?> { null }
val LocalOpenLauncher = androidx.compose.runtime.compositionLocalOf<(() -> Unit)?> { null }
val Edge = 20.dp
val HubShape = RoundedCornerShape(18.dp)

@Composable
fun CodeLabel(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, size: TextUnit = 10.sp, tracking: TextUnit = 1.sp) {
    Text(text, modifier = modifier, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium, fontSize = size,
        letterSpacing = tracking, lineHeight = size * 1.35f, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun AeroMark(size: Dp = 34.dp) {
    Canvas(Modifier.size(size).background(ConsoleBlue, RoundedCornerShape(size * .24f))) {
        val u = this.size.width / 40f
        fun poly(c: Color, vararg coords: Float) {
            drawPath(Path().apply { moveTo(coords[0]*u,coords[1]*u); for(i in 2 until coords.size step 2) lineTo(coords[i]*u,coords[i+1]*u); close() },c)
        }
        poly(Color.White,6f,29f,17.2f,9f,23.5f,9f,12.2f,29f)
        poly(Color.White,17.8f,25f,23.2f,15.2f,33.7f,29f,26.1f,29f,22.3f,23.9f,20.3f,27.4f)
        drawCircle(ConsoleOrange,2f*u,Offset(31f*u,11f*u))
    }
}

@Composable
fun BrandBar(state: HidConnectionState, onConnection: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().height(if(com.aeropad.console.ui.components.isLandscape()) 45.dp else 56.dp).padding(horizontal = Edge), verticalAlignment = Alignment.CenterVertically) {
            AeroMark(33.dp)
            Spacer(Modifier.width(9.dp))
            Text("AeroPad", fontFamily = StudioSans, fontWeight = FontWeight.Bold, fontSize = 25.sp,
                letterSpacing = (-1.5).sp, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.width(7.dp))
            CodeLabel("CONSOLE",Modifier.padding(top=3.dp),color=MaterialTheme.colorScheme.onSurfaceVariant,size=8.sp,tracking=1.5.sp)
            Spacer(Modifier.weight(1f))
            val launcher=LocalOpenLauncher.current
            if(launcher!=null) androidx.compose.material3.IconButton(onClick=launcher,modifier=Modifier.size(44.dp)) { Icon(Icons.Outlined.Search,"Open control launcher",Modifier.size(21.dp),tint=MaterialTheme.colorScheme.onSurface) }
            val go=LocalStudioNavigate.current
            IconButton(onClick={go(Routes.SETTINGS)},modifier=Modifier.size(43.dp)){Icon(Icons.Outlined.Settings,"Open preferences",Modifier.size(20.dp),tint=MaterialTheme.colorScheme.onSurface)}
            if(state.isConnected) IconButton(onClick=onConnection,modifier=Modifier.size(36.dp)){Icon(Icons.Outlined.Bluetooth,"Manage connected host",Modifier.size(18.dp),tint=MaterialTheme.colorScheme.primary)}
        }
        HorizontalDivider(color=MaterialTheme.colorScheme.outline,thickness=.7.dp)
    }
}

@Composable
fun PageIntro(kicker: String,title: String, index: String, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(top=19.dp,bottom=13.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(5.dp).background(MaterialTheme.colorScheme.primary,CircleShape))
            Spacer(Modifier.width(7.dp)); CodeLabel(kicker,color=MaterialTheme.colorScheme.primary,size=9.sp,tracking=1.2.sp)
        }
        Spacer(Modifier.height(5.dp))
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(title,Modifier.weight(1f),style=MaterialTheme.typography.headlineLarge,color=MaterialTheme.colorScheme.onBackground)
            action?.invoke()
        }
    }
}

@Composable
fun SquareAction(icon: ImageVector, label: String,onClick: () -> Unit,modifier: Modifier = Modifier,size: Dp=42.dp) {
    Box(modifier.size(size).clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.surface)
        .border(.8.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(11.dp)).clickable(role=Role.Button,onClick=onClick),contentAlignment=Alignment.Center) {
        Icon(icon,label,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun SectionTitle(title:String, action: String?=null, onAction: (() -> Unit)?=null) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.onBackground)
        if(action!=null && onAction!=null) Row(Modifier.clip(CircleShape).clickable(role=Role.Button,onClick=onAction).padding(start=8.dp,top=6.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(action,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(5.dp));Icon(Icons.AutoMirrored.Outlined.ArrowForward,null,Modifier.size(14.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Registration marks, quiet graph grid, and a tiny product-plate barcode. */
@Composable
fun Blueprint(modifier: Modifier=Modifier, accent: Color = Lilac) {
    Canvas(modifier) {
        val w=size.width;val h=size.height;val step=22.dp.toPx();val hair=.65.dp.toPx()
        var x=0f;while(x<=w){ drawLine(accent.copy(alpha=.073f), Offset(x,0f),Offset(x,h),hair); x+=step }
        var y=0f;while(y<=h){ drawLine(accent.copy(alpha=.073f),Offset(0f,y),Offset(w,y),hair); y+=step }
        listOf(Offset(w*.52f,h*.18f),Offset(w*.62f,h*.76f),Offset(w*.94f,h*.17f)).forEach { p ->
            drawLine(accent.copy(alpha=.45f),p-Offset(3.dp.toPx(),0f),p+Offset(3.dp.toPx(),0f),hair)
            drawLine(accent.copy(alpha=.45f),p-Offset(0f,3.dp.toPx()),p+Offset(0f,3.dp.toPx()),hair)
        }
    }
}

@Composable
fun PairingHero(state:HidConnectionState,onConnect:()->Unit,modifier:Modifier=Modifier,workspace:String="Desk",selectWorkspace:(String)->Unit) {
    val names=listOf("Desk","Living room","Play")
    val icons=listOf(Icons.Outlined.LaptopMac,Icons.Outlined.Tv,Icons.Outlined.SportsEsports)
    val index=names.indexOf(workspace).coerceAtLeast(0)
    val scale=androidx.compose.ui.platform.LocalDensity.current.fontScale
    val plate=listOf(Color(0xFF1F3FBE),Color(0xFF184B54),Color(0xFF453557))[index]
    Column(modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(173.dp+88.dp*(scale-1f).coerceAtLeast(0f)).clip(HubShape).background(plate)) {
            if(index==0) Image(painterResource(R.drawable.console_desk),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop,alignment=androidx.compose.ui.BiasAlignment(0f,.42f))
            else {
                Blueprint(Modifier.fillMaxSize(),Color.White)
                Image(painterResource(if(index==1)R.drawable.studio_remote else R.drawable.gamepad_hero),null,Modifier.align(Alignment.CenterEnd).offset(x=4.dp).width(maxWidth*.56f).height(154.dp),contentScale=ContentScale.Fit)
            }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xFF081636).copy(alpha=.38f),.42f to Color(0xFF081636).copy(alpha=.16f),.65f to Color.Transparent)))
            Column(Modifier.fillMaxHeight().padding(start=18.dp,top=14.dp,bottom=14.dp),verticalArrangement=Arrangement.SpaceBetween) {
                Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(6.dp).background(if(state.isConnected)Color(0xFFAAEDAF) else ConsoleOrange,CircleShape));Spacer(Modifier.width(7.dp));CodeLabel(if(state.isConnected)"CONNECTED"+((state as? HidConnectionState.Connected)?.device?.name?.let{" · ${it.take(16)}"}?:"") else "${names[index].uppercase()} WORKSPACE",color=Color.White,size=9.sp,tracking=1.1.sp)}
                Text(listOf("Desktop\nremote.","Living room\nremote.","Game\ncontroller.")[index],fontFamily=StudioSans,fontWeight=FontWeight.Bold,fontSize=32.sp,lineHeight=31.sp,letterSpacing=(-1.6).sp,color=Color.White)
                Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White).clickable(role=Role.Button,onClick=onConnect).padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){Text(when(index){1->"Open remote";2->"Open gamepad";else->if(state.isConnected)"Manage link" else "Pair device"},style=MaterialTheme.typography.labelMedium,color=Ink);Spacer(Modifier.width(7.dp));Icon(Icons.Outlined.ArrowOutward,null,Modifier.size(14.dp),tint=Ink)}
            }
        }
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).border(.8.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(12.dp)).padding(3.dp)){
            val cell=maxWidth/3;val h=if(scale>1.35f)50.dp else 35.dp
            val pos by androidx.compose.animation.core.animateDpAsState(cell*index,tween(if(LocalReduceMotion.current)0 else 165),label="workspace")
            Box(Modifier.offset{androidx.compose.ui.unit.IntOffset(pos.roundToPx(),0)}.width(cell).height(h).background(MaterialTheme.colorScheme.primaryContainer,RoundedCornerShape(9.dp)))
            Row(Modifier.fillMaxWidth().selectableGroup()) {names.forEachIndexed {i,n->val active=i==index;val tone=if(active)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                Row(Modifier.weight(1f).height(h).clip(RoundedCornerShape(9.dp)).selectable(active,role=Role.Tab,onClick={selectWorkspace(n)}),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){if(scale<=1.35f){Icon(icons[i],null,Modifier.size(15.dp),tint=tone);Spacer(Modifier.width(6.dp))};Text(n,style=MaterialTheme.typography.labelMedium,color=tone,maxLines=2)}
            }}
        }
    }
}

@Composable
fun ControlTile(item: StudioControl,index:Int,modifier:Modifier=Modifier,onClick:()->Unit) {
    val source=remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed && !LocalReduceMotion.current).986f else 1f,tween(100),label="module press")
    Row(modifier.fillMaxWidth().graphicsLayer{scaleX=scale;scaleY=scale}.clip(RoundedCornerShape(12.dp))
        .clickable(interactionSource=source,indication=androidx.compose.foundation.LocalIndication.current,role=Role.Button,onClick=onClick)
        .padding(horizontal=11.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(63.dp,46.dp).clip(RoundedCornerShape(9.dp)).background(item.tint),contentAlignment=Alignment.Center) {
            if(item.art!=null)Image(painterResource(item.art),null,Modifier.fillMaxSize().padding(4.dp),contentScale=ContentScale.Fit)
            else Icon(item.icon,null,Modifier.size(25.dp),tint=Ink)
        }
        Spacer(Modifier.width(13.dp));Column(Modifier.weight(1f)) {
            Text(item.title,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onSurface,maxLines=2)
            Text(item.detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(5.dp));Box(Modifier.size(24.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.65f),CircleShape),contentAlignment=Alignment.Center){Icon(Icons.AutoMirrored.Outlined.ArrowForward,null,Modifier.size(13.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)}
    }
}

@Composable
fun StudioRow(title:String,detail:String,icon:ImageVector,tint:Color,onClick:()->Unit,modifier:Modifier=Modifier, trailing:(@Composable ()->Unit)?=null) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(MaterialTheme.colorScheme.surface).border(.8.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(15.dp))
        .clickable(role=Role.Button,onClick=onClick).padding(horizontal=13.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(39.dp).background(tint,RoundedCornerShape(11.dp)),contentAlignment=Alignment.Center) { Icon(icon,null,Modifier.size(20.dp),tint=Ink) }
        Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)) {
            Text(title,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onSurface)
            Text(detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(4.dp));if(trailing!=null) trailing() else Icon(Icons.Outlined.ChevronRight,null,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioTopAppBar(title:@Composable ()->Unit, modifier:Modifier=Modifier, navigationIcon:@Composable ()->Unit={}, actions:@Composable RowScope.()->Unit={}, colors:TopAppBarColors?=null) {
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().heightIn(min=if(com.aeropad.console.ui.components.isLandscape())44.dp else 58.dp).padding(start=7.dp,end=8.dp,top=2.dp,bottom=2.dp),verticalAlignment=Alignment.CenterVertically) {
            navigationIcon();Spacer(Modifier.width(2.dp)); Column(Modifier.weight(1f)) {
                if(!com.aeropad.console.ui.components.isLandscape()) CodeLabel(ConsoleDirectory.section(LocalConsoleRoute.current).uppercase(),size=8.5.sp,tracking=1.25.sp,color=MaterialTheme.colorScheme.primary)
                ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(color=MaterialTheme.colorScheme.onBackground)) { title() }
            };Row(verticalAlignment=Alignment.CenterVertically,content=actions)
            LocalOpenLauncher.current?.let { open -> androidx.compose.material3.IconButton(onClick=open,modifier=Modifier.size(40.dp)){Icon(Icons.Outlined.SwapHoriz,"Switch control",Modifier.size(20.dp),tint=MaterialTheme.colorScheme.primary)} }
        };HorizontalDivider(thickness=.7.dp,color=MaterialTheme.colorScheme.outline)
    }
}

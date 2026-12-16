package com.aeropad.console.ui.screens.mouse

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Mouse
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.model.MouseButton
import com.aeropad.console.ui.components.KeyCard
import com.aeropad.console.ui.components.NotConnectedBanner
import com.aeropad.console.ui.components.isLandscape
import com.aeropad.console.ui.components.rememberHaptic
import com.aeropad.console.ui.gestures.detectTwoFingerGestures
import com.aeropad.console.ui.navigation.Routes
import com.aeropad.console.ui.studio.CodeLabel
import com.aeropad.console.ui.studio.Edge
import com.aeropad.console.ui.studio.FilterTabs
import com.aeropad.console.ui.studio.LocalStudioNavigate
import com.aeropad.console.ui.studio.StudioTopAppBar
import com.aeropad.console.ui.theme.Graphite
import com.aeropad.console.ui.theme.Lilac
import com.aeropad.console.ui.theme.Signal
import com.aeropad.console.viewmodel.RemoteControlViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.aeropad.console.viewmodel.SettingsViewModel

@Composable
fun MouseScreen(onBack:()->Unit,onOpenAirMouse:(()->Unit)?=null,viewModel:RemoteControlViewModel=studioViewModel(),settingsVm:SettingsViewModel=studioViewModel()) {
    val connected by viewModel.isConnected.collectAsStateWithLifecycle();val vibration by viewModel.vibrationsEnabled.collectAsStateWithLifecycle();val haptic=rememberHaptic(vibration)
    val precision by viewModel.precisionMode.collectAsStateWithLifecycle();val scrolling by viewModel.scrollMode.collectAsStateWithLifecycle();val locked by viewModel.dragLock.collectAsStateWithLifecycle();val settings by settingsVm.mouse.collectAsStateWithLifecycle()
    val go=LocalStudioNavigate.current;val compact=isLandscape();val mode=if(scrolling)"Scroll" else if(precision)"Precision" else "Pointer"
    val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner,viewModel){
        val release={ if(viewModel.dragLock.value)viewModel.toggleDragLock();viewModel.onTrackpadGestureEnd() }
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event -> if(event==androidx.lifecycle.Lifecycle.Event.ON_PAUSE) release() }
        owner.lifecycle.addObserver(observer)
        onDispose {owner.lifecycle.removeObserver(observer);release()}
    }
    Column(Modifier.fillMaxSize()) {
        StudioTopAppBar(title={Text("Trackpad")},navigationIcon={IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Back")}},actions={IconButton(onClick={go(Routes.FULL_KEYBOARD)}){Icon(Icons.Outlined.Keyboard,"Open full keyboard")};if(onOpenAirMouse!=null)IconButton(onClick=onOpenAirMouse){Icon(Icons.Outlined.Vibration,"Open air mouse")};IconButton(onClick={go("${Routes.ADVANCED}?section=mouse")}){Icon(Icons.Outlined.Tune,"Trackpad tuning")}})
        Column(Modifier.fillMaxSize().padding(horizontal=if(compact)12.dp else Edge)) {
            NotConnectedBanner(!connected)
            // C3 — multi-touch rides the opt-in extended HID descriptor;
            // surface a one-tap enable next to the trackpad instead of burying
            // it in Settings (host compatibility warning included).
            val appSettings by settingsVm.app.collectAsStateWithLifecycle()
            if(appSettings.extendedReports){
                Row(Modifier.fillMaxWidth().padding(bottom=4.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Outlined.Check,null,Modifier.size(13.dp),tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(6.dp));CodeLabel("EXTENDED REPORTS ON · MULTI-TOUCH READY",color=MaterialTheme.colorScheme.primary,size=8.sp,tracking=.8.sp)}
            } else {
                Row(Modifier.fillMaxWidth().padding(bottom=2.dp),verticalAlignment=Alignment.CenterVertically){
                    Text("Multi-touch is off.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick={settingsVm.setExtendedReports(true)},contentPadding=androidx.compose.foundation.layout.PaddingValues(horizontal=8.dp,vertical=0.dp)){Text("Enable Extended HID Reports",style=MaterialTheme.typography.labelSmall)}
                }
                Text("Adds two-contact touch and analog triggers; some older hosts do not support the extended layout.",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.75f),modifier=Modifier.padding(bottom=4.dp))
            }
            Row(Modifier.fillMaxWidth().padding(vertical=if(compact)2.dp else 7.dp),verticalAlignment=Alignment.CenterVertically) {
                FilterTabs(listOf("Pointer","Precision","Scroll"),mode,{viewModel.setScrollMode(it=="Scroll");viewModel.setPrecisionMode(it=="Precision")},Modifier.weight(1f));Spacer(Modifier.width(6.dp))
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(if(locked)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface).border(.8.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(9.dp)).clickable{haptic();viewModel.toggleDragLock()},contentAlignment=Alignment.Center){Icon(if(locked)Icons.Outlined.Lock else Icons.Outlined.LockOpen,if(locked)"Release drag lock" else "Enable drag lock",Modifier.size(17.dp),tint=MaterialTheme.colorScheme.primary)}
            }
            Spacer(Modifier.height(7.dp))
            Row(Modifier.fillMaxWidth().weight(1f),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                var point by remember {mutableStateOf<Offset?>(null)};var pressPos by remember{mutableStateOf(Offset.Zero)};var edgeScroll by remember{mutableStateOf(false)}
                // C2 — colored touch visualization: a fading finger trail while
                // dragging plus a burst ripple on every tap.
                val trail=remember{mutableStateListOf<Offset>()}
                val ripples=remember{mutableStateListOf<Offset>()}
                val fxScope=rememberCoroutineScope()
                fun spawnRipple(pos:Offset?){pos?:return;ripples.add(pos);fxScope.launch{delay(550);ripples.remove(pos)}}
                fun extendTrail(pos:Offset){trail.add(pos);if(trail.size>14)trail.removeAt(0)}
                val rail: @Composable () -> Unit = {
                    Box(Modifier.width(if(compact)35.dp else 40.dp).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer).semantics{contentDescription="Vertical scroll strip"}.pointerInput(viewModel){detectDragGestures{p,d->p.consume();viewModel.onScrollDelta(d.y)}},contentAlignment=Alignment.Center){Icon(Icons.Outlined.SwapVert,null,Modifier.size(19.dp),tint=MaterialTheme.colorScheme.primary)}
                }
                if(settings.leftHanded)rail()
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(17.dp)).background(Graphite).semantics{contentDescription="Trackpad: drag to move, tap to click, hold for secondary click"}
                    .pointerInput(viewModel){detectTwoFingerGestures({ haptic();viewModel.onTrackpadTwoFingerTap() },viewModel::onPan)}
                    .pointerInput(viewModel){detectTapGestures(onPress={p->point=p;pressPos=p;try{tryAwaitRelease()}finally{point=null}},onTap={haptic();spawnRipple(pressPos);viewModel.onTrackpadTap()},onDoubleTap={haptic();spawnRipple(pressPos);viewModel.onTrackpadDoubleTap()},onLongPress={haptic();spawnRipple(pressPos);viewModel.onTrackpadLongPress()})}
                    .pointerInput(viewModel,settings.leftHanded){detectDragGestures(onDragStart={p->point=p;trail.clear();extendTrail(p);edgeScroll=if(settings.leftHanded)p.x<size.width*.12f else p.x>size.width*.88f;viewModel.onTrackpadGestureStart()},onDragEnd={point=null;trail.clear();edgeScroll=false;viewModel.onTrackpadGestureEnd()},onDragCancel={point=null;trail.clear();viewModel.onTrackpadGestureEnd()}){change,delta->change.consume();point=change.position;extendTrail(change.position);if(edgeScroll)viewModel.onScrollDelta(delta.y) else viewModel.onTrackpadDelta(delta.x,delta.y,change.uptimeMillis)}}) {
                    Canvas(Modifier.fillMaxSize()) {val step=17.dp.toPx();var y=step;while(y<size.height){var x=step;while(x<size.width){drawCircle(Color(0xFF57545F),.85.dp.toPx(),Offset(x,y));x+=step};y+=step}}
                    CodeLabel("TOUCH SURFACE  /  01",Modifier.align(Alignment.TopStart).padding(13.dp),color=Lilac,size=8.sp,tracking=.9.sp)
                    if(point==null)Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Outlined.TouchApp,null,Modifier.size(if(compact)24.dp else 35.dp),tint=Lilac.copy(alpha=.8f));if(!compact){Spacer(Modifier.height(9.dp));Text(if(scrolling)"Pan in any direction" else "Drag to move",style=MaterialTheme.typography.titleMedium,color=Color.White)}}
                    CodeLabel(if(locked)"DRAG LOCKED" else mode.uppercase(),Modifier.align(Alignment.BottomStart).padding(13.dp),color=Color(0xFFB7AFC1),size=8.sp)
                    Canvas(Modifier.fillMaxSize()){
                        if(appSettings.showTouches){
                        trail.forEachIndexed{i,o->val a=.18f+.55f*(i+1)/trail.size;drawCircle(Signal.copy(alpha=a),radius=7.dp.toPx(),center=o)}
                        ripples.forEach{o->
                            drawCircle(Signal.copy(alpha=.85f),radius=12.dp.toPx(),center=o,style=Stroke(width=2.dp.toPx()))
                            drawCircle(Lilac.copy(alpha=.5f),radius=22.dp.toPx(),center=o,style=Stroke(width=1.5.dp.toPx()))
                            drawCircle(Lilac.copy(alpha=.25f),radius=34.dp.toPx(),center=o,style=Stroke(width=1.2.dp.toPx()))
                        }
                        }
                    }
                }
                if(!settings.leftHanded)rail()
                if(compact)Column(Modifier.width(100.dp).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(5.dp)){mouseButtons(settings.leftHanded).forEach{(label,button)->KeyCard(label,Modifier.weight(1f).fillMaxWidth(),height=20.dp,emphasized=button==MouseButton.LEFT){haptic();viewModel.clickButton(button)}}}
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().height(if(compact)28.dp else 38.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant).semantics{contentDescription="Horizontal scroll strip"}.pointerInput(viewModel){detectDragGestures{p,d->p.consume();viewModel.onPan(d.x,0f)}},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
                Icon(Icons.Outlined.SwapHoriz,null,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(7.dp));CodeLabel("HORIZONTAL SCROLL",size=8.sp,tracking=1.1.sp)
            }
            if(!compact){Spacer(Modifier.height(9.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){mouseButtons(settings.leftHanded).forEach{(label,button)->KeyCard(label,Modifier.weight(if(button==MouseButton.MIDDLE).8f else 1.2f),height=52.dp,emphasized=button==MouseButton.LEFT){haptic();viewModel.clickButton(button)}}};Spacer(Modifier.height(12.dp));Text("Two fingers scroll in any direction. Tap with two fingers for right-click.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
            Spacer(Modifier.height(if(compact)6.dp else 15.dp))
        }
    }
}
private fun mouseButtons(leftHanded:Boolean)=listOf("Left click" to MouseButton.LEFT,"Middle" to MouseButton.MIDDLE,"Right click" to MouseButton.RIGHT).let{if(leftHanded)it.reversed() else it}

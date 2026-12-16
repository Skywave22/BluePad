package com.aeropad.console.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowOutward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeropad.console.model.HapticIntensity
import com.aeropad.console.ui.navigation.Routes
import com.aeropad.console.ui.studio.CodeLabel
import com.aeropad.console.ui.studio.LocalStudioNavigate

val LocalHapticIntensity=staticCompositionLocalOf { HapticIntensity.MEDIUM }
val LocalTouchFeedback=staticCompositionLocalOf { true }
@Composable
fun rememberHaptic(hapticEnabled:Boolean):()->Unit {
    val view=LocalView.current;val strength=LocalHapticIntensity.current
    val enabled=hapticEnabled && LocalTouchFeedback.current
    return { if(enabled) view.performHapticFeedback(when(strength){HapticIntensity.LIGHT->HapticFeedbackConstants.CLOCK_TICK;HapticIntensity.MEDIUM->HapticFeedbackConstants.KEYBOARD_TAP;HapticIntensity.STRONG->HapticFeedbackConstants.LONG_PRESS}) }
}

@Composable
fun KeyCard(label:String,modifier:Modifier=Modifier,height:Dp=48.dp,emphasized:Boolean=false,enabled:Boolean=true,icon:ImageVector?=null,onClick:()->Unit) {
    val source=remember { MutableInteractionSource() };val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed&&!LocalReduceMotion.current).97f else 1f,tween(80),label="key travel")
    val shape=RoundedCornerShape(12.dp);val content=if(emphasized)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    // Colored touch feedback (C2): the cap lights up under the finger instead
    // of only scaling, so mouse buttons and board keys visibly answer a press.
    val bg=when{
        pressed&&emphasized->MaterialTheme.colorScheme.primary
        pressed->MaterialTheme.colorScheme.primaryContainer
        emphasized->MaterialTheme.colorScheme.primaryContainer
        else->MaterialTheme.colorScheme.surface
    }
    Box(modifier.graphicsLayer { scaleX=scale;scaleY=scale;alpha=if(enabled)1f else .42f }.heightIn(min=height).clip(shape).background(bg)
        .border(.9.dp,if(emphasized) MaterialTheme.colorScheme.primary.copy(alpha=.28f) else MaterialTheme.colorScheme.outline,shape)
        .clickable(interactionSource=source,indication=androidx.compose.foundation.LocalIndication.current,enabled=enabled,role=Role.Button,onClick=onClick),contentAlignment=Alignment.Center) {
        Row(Modifier.padding(horizontal=4.dp,vertical=3.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
            if(icon!=null){ Icon(icon,null,Modifier.size(19.dp),tint=content);Spacer(Modifier.width(5.dp)) }
            Text(label,style=MaterialTheme.typography.labelLarge,color=content,textAlign=TextAlign.Center,maxLines=2,overflow=TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun NotConnectedBanner(visible:Boolean) {
    if(!visible)return
    val navigate=LocalStudioNavigate.current
    Row(Modifier.fillMaxWidth().padding(top=6.dp,bottom=6.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha=.48f)).clickable(role=Role.Button,onClickLabel="Open device pairing") { navigate(Routes.CONNECTION) }.padding(horizontal=12.dp,vertical=if(isLandscape())5.dp else 8.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(5.dp).background(MaterialTheme.colorScheme.primary,CircleShape));Spacer(Modifier.width(8.dp));CodeLabel("OFFLINE PREVIEW",size=9.sp,tracking=.8.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f));Text("Pair device",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(4.dp));Icon(Icons.Outlined.ArrowOutward,null,Modifier.size(13.dp),tint=MaterialTheme.colorScheme.primary)
    }
}

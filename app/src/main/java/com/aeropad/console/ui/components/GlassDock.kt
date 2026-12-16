package com.aeropad.console.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeropad.console.ui.navigation.Routes
import com.aeropad.console.ui.theme.StudioSans

object DockMetrics {
    val height=67.dp
    val railWidth=74.dp
    @Composable fun useRail():Boolean = isLandscape() && androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp>=600 && androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp>=260
    @Composable fun height(): Dp = if(isLandscape()) 46.dp else height
    @Composable fun contentInset(): Dp = 8.dp
}
private data class Tab(val route:String,val text:String,val icon:ImageVector)
private val tabs=listOf(Tab(Routes.HOME,"Home",Icons.Outlined.GridView),Tab(Routes.CONTROLS,"Controls",Icons.Outlined.SportsEsports),Tab(Routes.LAYOUTS,"Layouts",Icons.Outlined.Layers),Tab(Routes.SETTINGS,"Settings",Icons.Outlined.Settings))
@Composable
fun GlassDock(currentRoute:String?,onNavigate:(String)->Unit,modifier:Modifier=Modifier) {
    val rail=DockMetrics.useRail()
    val compact=isLandscape() && !rail
    @Composable fun entry(tab:Tab, layout:Modifier) {
        val on=tab.route==currentRoute
        val tint=if(on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        Column(layout.clip(RoundedCornerShape(12.dp)).background(if(on)MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .selectable(selected=on,role=Role.Tab,onClick={onNavigate(tab.route)}).padding(horizontal=3.dp,vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
            Icon(if(on && tab.route==Routes.HOME)Icons.Filled.GridView else tab.icon,if(compact)tab.text else null,Modifier.size(21.dp),tint=tint)
            if(!compact){ Spacer(Modifier.height(2.dp));Text(tab.text,fontFamily=StudioSans,fontWeight=if(on)FontWeight.Bold else FontWeight.Medium,fontSize=10.sp,lineHeight=12.sp,color=tint,maxLines=1) }
        }
    }
    if(rail) {
        Column(modifier.width(DockMetrics.railWidth).fillMaxHeight().selectableGroup().background(MaterialTheme.colorScheme.surface).padding(horizontal=7.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(7.dp,Alignment.CenterVertically),horizontalAlignment=Alignment.CenterHorizontally) {
            tabs.forEach { tab->entry(tab,Modifier.fillMaxWidth().height(49.dp)) }
        }
    } else {
        Box(modifier.fillMaxWidth().height(DockMetrics.height()).background(MaterialTheme.colorScheme.surface)) {
            HorizontalDivider(thickness=.7.dp,color=MaterialTheme.colorScheme.outline)
            Row(Modifier.fillMaxWidth().fillMaxHeight().selectableGroup().padding(horizontal=14.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                tabs.forEach { tab->entry(tab,Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

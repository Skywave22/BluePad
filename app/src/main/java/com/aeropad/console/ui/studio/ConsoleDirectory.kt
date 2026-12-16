package com.aeropad.console.ui.studio

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.aeropad.console.ui.navigation.Routes
import com.aeropad.console.ui.theme.*
import java.util.Locale

/** A single, exhaustive home for each destination. Navigation IDs are unchanged
 * so saved pins, launcher shortcuts, host bindings and user data remain valid. */
data class ConsoleShelf(val title:String,val caption:String,val icon:ImageVector,val tint:Color,val routes:List<String>)
object ConsoleDirectory {
    val remoteShelves=listOf(
        ConsoleShelf("Pointer & touch","Move, click and scroll",Icons.Outlined.Mouse,SkyTile,listOf(Routes.MOUSE,Routes.PC_COMBO,Routes.AIR_MOUSE,Routes.TOUCH)),
        ConsoleShelf("Keyboard & numbers","Type, enter numbers and send chords",Icons.Outlined.Keyboard,MintTile,listOf(Routes.KEYBOARD,Routes.FULL_KEYBOARD,Routes.NUMPAD)),
        ConsoleShelf("TV & audio","Navigate your TV and control playback",Icons.Outlined.Tv,PeachTile,listOf(Routes.ANDROID,Routes.MULTIMEDIA)),
        ConsoleShelf("Gaming","Sticks, triggers and motion",Icons.Outlined.SportsEsports,LavenderTile,listOf(Routes.GAMEPAD)),
        ConsoleShelf("Productivity","Present, run shortcuts and reuse text",Icons.Outlined.Workspaces,SkyTile,listOf(Routes.PRESENTER,Routes.SHORTCUTS,Routes.TEXT))
    )
    val creatorRoutes=listOf(Routes.LAYOUTS,Routes.GAMEPAD_BUILDER,Routes.MACROS,Routes.MY_LAYOUT)
    val deviceRoutes=listOf(Routes.CONNECTION,Routes.DEVICES,Routes.CONNECTION_HEALTH,Routes.PERMISSIONS)
    val remoteRoutes=remoteShelves.flatMap{it.routes}.toSet()
    val destinations=studioControls.associateBy{it.route}
    val tools=studioControls+listOf(
        StudioControl(Routes.LAYOUTS,"Layout console","Create, import and edit saved layouts","Console",Icons.Outlined.DashboardCustomize,LavenderTile),
        StudioControl(Routes.STUDIO,"Creator console","Layouts, gamepads and automation","Console",Icons.Outlined.Layers,LavenderTile),
        StudioControl(Routes.DEVICES,"Devices","Paired hosts, nearby scan and host profiles","Devices",Icons.Outlined.Devices,SkyTile),
        StudioControl(Routes.CONNECTION,"Device pairing","Connect, reconnect or disconnect a host","Devices",Icons.Outlined.Bluetooth,SkyTile),
        StudioControl(Routes.CONNECTION_HEALTH,"Connection health","Link metrics, history and diagnostics","Devices",Icons.Outlined.MonitorHeart,MintTile),
        StudioControl(Routes.SETTINGS,"Preferences","Theme, appearance and interaction","Settings",Icons.Outlined.Settings,LavenderTile),
        StudioControl("${Routes.ADVANCED}?section=power","Connection & power","Fullscreen, extended reports and energy use","Settings",Icons.Outlined.BatteryChargingFull,MintTile),
        StudioControl("${Routes.ADVANCED}?section=automation","Privacy & automation","Secure screen and external integrations","Settings",Icons.Outlined.Security,PeachTile),
        StudioControl(Routes.HELP,"Help & gestures","Guides and troubleshooting","Settings",Icons.AutoMirrored.Outlined.HelpOutline,SkyTile)
    )
    fun section(route:String?):String {
        val path=route?.substringBefore('/')?.substringBefore('?')
        return when(path){
            Routes.HOME->"Workspace"; Routes.CONTROLS->"Control library";Routes.STUDIO,Routes.LAYOUT_EDITOR->"Creator console"
            in creatorRoutes->"Creator console";in deviceRoutes->"Device manager"
            Routes.ADVANCED,Routes.SETTINGS,Routes.HELP->"Preferences"
            else->remoteShelves.firstOrNull {path in it.routes}?.title ?: "AeroPad Console"
        }
    }
    fun search(query:String):List<StudioControl>{
        val q=query.trim().lowercase(Locale.ROOT);if(q.isEmpty())return tools
        val words=q.split(Regex("\\s+"));val remotes=findControls(q)
        return (remotes+tools.filter{item->val hay="${item.title} ${item.detail} ${item.category} ${section(item.route)}".lowercase(Locale.ROOT);words.all{it in hay}}).distinctBy{it.route}
    }
}

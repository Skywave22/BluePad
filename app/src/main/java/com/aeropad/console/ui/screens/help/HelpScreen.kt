package com.aeropad.console.ui.screens.help

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.aeropad.console.ui.studio.StudioTopAppBar as TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.sp

/** Help & troubleshooting: real answers for the common failure cases. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreen(onBack: () -> Unit) {
    var query by rememberSaveable {mutableStateOf("")}
    var expanded by rememberSaveable {mutableStateOf<String?>(null)}
    val faqs = listOf(
        "How do I switch controls quickly?" to "Tap the magnifying glass on a hub, or the switch arrows in a control's toolbar. Search by action, such as scroll or slides. Your four most recent controls are stored on this phone; Clear history removes them.",
        "How does the presenter timer work?" to "Start the timer on your phone, or use From start or From here. Pause and resume without losing elapsed time. End show pauses the timer. It measures your local session, not the host's slideshow state.",
        "How do I customize Home?" to "Tap the sliders beside Control center to pin, remove or reorder controls, then save. Use the view button beside View all to switch between a list and illustrated cards. Each workspace remembers its own choice.",
        "Can I calculate without a paired device?" to "Open Numpad → Calculator. Enter an expression and press =. Multiplication and division are evaluated first, and % divides the current number by 100. Use History to recall or clear the last eight results. Calculator keys never send remote inputs; Type result is an explicit action requiring a connected host.",
        "How do I safely customize a keyboard key?" to "Open Full keyboard, enable Edit keys and tap a key. Change its label, action, color or position. Save key applies everything once; Cancel keeps the original. When FN is active you edit the function binding instead of silently changing the base key.",
        "How do I end the Bluetooth service?" to "Choose End session on the AeroPad notification to release the HID registration and stop retries. Reconnect in Device pairing uses only a previous host that Android still lists as paired. Removing the shortcut does not unpair the host.",
        "How do I build a layout?" to "Open Layouts, tap Make it yours, and choose a starting point. Add or select a widget, drag to position it, then save. Tap the saved layout to use it.",
        "PC can't find my phone" to
            "From Home, tap Pair device. Allow Bluetooth, then tap Start pairing to make this phone visible for two minutes. Select it on your host device.",
        "Paired but not connected" to
            "Wake the host, open Paired devices and select it. If it still cannot connect, forget the pairing on both devices and pair again. Keep AeroPad open during setup.",
        "Keyboard or mouse doesn't respond" to
            "Check the status card says Connected. Test with Space in Keyboard first. Some TVs accept only keyboard input, not mouse.",
        "Status says HID not supported" to
            "Wireless input requires Android 10 or later and Bluetooth HID Device support. If your phone does not provide it, use another compatible phone. Local previews and layout editing still work.",
        "Connection drops when app is in background" to
            "AeroPad runs a foreground service to keep the link alive. Disable battery optimization for AeroPad in Android settings if drops continue.",
        "Mouse pointer too fast or too slow" to
            "Adjust Sensitivity and Movement smoothing in Settings → Trackpad. Pen mode gives extra-precise slow movement.",
        "Text typing misses characters" to
            "Very long text is typed key-by-key. Keep the phone near the PC to avoid Bluetooth packet loss, and avoid typing while moving the mouse.",
        "Which devices can I control?" to
            "Windows, macOS, Linux, Android TV, smart TVs and anything that accepts a Bluetooth keyboard/mouse. iOS supports Bluetooth keyboards; mouse support depends on iOS version and settings."
    )

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Help") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(12.dp));com.aeropad.console.ui.studio.StudioSearch(query,{query=it},"Find help with a control or connection")
            Spacer(Modifier.height(14.dp))
            val shown=faqs.filter { (q,a)->"$q $a".contains(query.trim(),ignoreCase=true) }
            com.aeropad.console.ui.studio.CodeLabel("${shown.size}  /  HELP TOPICS",size=9.sp);Spacer(Modifier.height(7.dp))
            shown.forEach { (question,answer)->
                val open=expanded==question;val shape=RoundedCornerShape(13.dp)
                Column(Modifier.fillMaxWidth().padding(bottom=7.dp).clip(shape).background(MaterialTheme.colorScheme.surface).border(.8.dp,MaterialTheme.colorScheme.outline,shape)) {
                    Row(Modifier.fillMaxWidth().clickable(role=Role.Button){expanded=if(open)null else question}.semantics {stateDescription=if(open)"Expanded" else "Collapsed"}.padding(13.dp),verticalAlignment=Alignment.CenterVertically){Text(question,Modifier.weight(1f),style=MaterialTheme.typography.titleSmall);Spacer(Modifier.width(6.dp));Icon(if(open)Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,null,Modifier.size(19.dp),tint=MaterialTheme.colorScheme.primary)}
                    if(open) Text(answer,modifier=Modifier.padding(start=13.dp,end=13.dp,bottom=14.dp),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if(shown.isEmpty()){Spacer(Modifier.height(12.dp));Text("No matching help topics",style=MaterialTheme.typography.titleMedium);androidx.compose.material3.TextButton(onClick={query=""}){Text("Clear search")}}
            Spacer(Modifier.height(16.dp))
        }
    }
}

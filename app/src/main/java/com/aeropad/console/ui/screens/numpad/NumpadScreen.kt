package com.aeropad.console.ui.screens.numpad

import androidx.core.content.edit
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeropad.console.di.studioViewModel
import com.aeropad.console.domain.Calculation
import com.aeropad.console.domain.DeskCalculator
import com.aeropad.console.model.HidKeys
import com.aeropad.console.ui.components.NotConnectedBanner
import com.aeropad.console.ui.components.rememberHaptic
import com.aeropad.console.ui.studio.Blueprint
import com.aeropad.console.ui.studio.CodeLabel
import com.aeropad.console.ui.studio.Edge
import com.aeropad.console.ui.studio.FilterTabs
import com.aeropad.console.ui.studio.HubShape
import com.aeropad.console.ui.studio.StudioTopAppBar
import com.aeropad.console.ui.theme.Graphite
import com.aeropad.console.ui.theme.Ink
import com.aeropad.console.ui.theme.Signal
import com.aeropad.console.viewmodel.RemoteControlViewModel
import kotlinx.serialization.json.Json
import kotlinx.coroutines.delay

private val remoteKeys=listOf(
    listOf("Num" to HidKeys.NUM_LOCK,"÷" to HidKeys.KP_DIVIDE,"×" to HidKeys.KP_MULTIPLY,"−" to HidKeys.KP_MINUS),
    listOf("7" to HidKeys.KP_7,"8" to HidKeys.KP_8,"9" to HidKeys.KP_9,"+" to HidKeys.KP_PLUS),
    listOf("4" to HidKeys.KP_4,"5" to HidKeys.KP_5,"6" to HidKeys.KP_6,"Bksp" to HidKeys.BACKSPACE),
    listOf("1" to HidKeys.KP_1,"2" to HidKeys.KP_2,"3" to HidKeys.KP_3,"Enter" to HidKeys.KP_ENTER),
    listOf("0" to HidKeys.KP_0,"." to HidKeys.KP_PERIOD,"Tab" to HidKeys.TAB,"Esc" to HidKeys.ESCAPE))
private val calcKeys=listOf(listOf("AC","±","%","÷"),listOf("7","8","9","×"),listOf("4","5","6","−"),listOf("1","2","3","+"),listOf("⌫","0",".","="))
private val padSaver=Saver<DeskCalculator,String>(save={Json.encodeToString(it)},restore={runCatching{Json.decodeFromString<DeskCalculator>(it)}.getOrNull()})

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NumpadScreen(onBack:()->Unit,viewModel:RemoteControlViewModel=studioViewModel()) {
    val connected by viewModel.isConnected.collectAsStateWithLifecycle()
    val vibrations by viewModel.vibrationsEnabled.collectAsStateWithLifecycle()
    val haptic=rememberHaptic(vibrations)
    val context=LocalContext.current
    val prefs=remember(context){context.getSharedPreferences("studio_calculator",Context.MODE_PRIVATE)}
    var local by rememberSaveable{mutableStateOf(false)}
    var pad by rememberSaveable(stateSaver=padSaver){mutableStateOf(DeskCalculator(tape=runCatching{
        Json.decodeFromString<List<Calculation>>(prefs.getString("tape","[]").orEmpty()).filter{it.value.length<=100 && it.value.toBigDecimalOrNull()!=null}.take(DeskCalculator.TAPE_LIMIT)
    }.getOrDefault(emptyList())))}
    var lastKey by rememberSaveable {mutableStateOf("—")}
    var history by rememberSaveable {mutableStateOf(false)}
    var clearHistory by rememberSaveable{mutableStateOf(false)}
    var note by remember {mutableStateOf("")}
    LaunchedEffect(note){if(note.isNotEmpty()){delay(2200);note=""}}
    fun update(next:DeskCalculator){if(pad.tape!=next.tape)prefs.edit{putString("tape",Json.encodeToString(next.tape))};pad=next}
    Column(Modifier.fillMaxSize()) {
        StudioTopAppBar(title={Text("Numpad")},navigationIcon={IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Back")}},actions={if(local)IconButton(onClick={history=true}){Icon(Icons.Outlined.History,"Calculation history")}})
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal=Edge)) {
            val wide=maxWidth>=560.dp && maxWidth>maxHeight
            val keyHeight=if(wide)48.dp else (maxHeight*.085f).coerceIn(45.dp,64.dp)
            val display: @Composable ()->Unit = {
                FilterTabs(listOf("Remote keypad","Calculator"),if(local)"Calculator" else "Remote keypad",{local=it=="Calculator";note=""})
                Spacer(Modifier.height(12.dp))
                if(!local)NotConnectedBanner(!connected)
                Box(Modifier.fillMaxWidth().clip(HubShape).background(Graphite)) {
                    Blueprint(Modifier.matchParentSize());Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Icon(if(local)Icons.Outlined.Calculate else Icons.Outlined.Dialpad,null,Modifier.size(16.dp),tint=Signal);Spacer(Modifier.width(7.dp));CodeLabel(if(local)"LOCAL CALCULATOR" else "KEYPAD MONITOR",color=Signal,size=9.sp);Spacer(Modifier.weight(1f));CodeLabel(if(local)"DEC" else "HID",color=Color(0xFFB9CDC5),size=8.sp)}
                        Spacer(Modifier.height(15.dp));Text(if(local)pad.expression.ifBlank{"Ready"} else if(connected)"Last pressed key" else "Offline input preview",Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),style=MaterialTheme.typography.bodySmall,color=Color(0xFFCAD8D0),maxLines=1)
                        val number=if(local)pad.display else lastKey
                        val scroll=rememberScrollState();LaunchedEffect(number){scroll.scrollTo(scroll.maxValue)}
                        Text(number,Modifier.fillMaxWidth().horizontalScroll(scroll).semantics{contentDescription=if(local)"Calculator value: $number" else "Last key: $number"},fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Medium,fontSize=if(number.length>16)26.sp else if(number.length>10)32.sp else 41.sp,lineHeight=48.sp,color=Color.White,maxLines=1,letterSpacing=(-1.7).sp)
                        if(local && pad.message.isNotEmpty())Text(pad.message,style=MaterialTheme.typography.bodySmall,color=Color(0xFFFFCFB5))
                    }
                }
                if(local){
                    Spacer(Modifier.height(8.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        OutlinedButton(onClick={val cm=context.getSystemService(ClipboardManager::class.java);if(cm!=null){cm.setPrimaryClip(ClipData.newPlainText("Calculation",pad.entry));note="Result copied."}},enabled=pad.finished,modifier=Modifier.weight(1f),shape=RoundedCornerShape(11.dp),contentPadding=PaddingValues(6.dp)){Icon(Icons.Outlined.ContentCopy,null,Modifier.size(15.dp));Spacer(Modifier.width(5.dp));Text("Copy result",style=MaterialTheme.typography.labelMedium)}
                        OutlinedButton(onClick={if(viewModel.isConnected.value){viewModel.typeText(pad.entry);note="Result sent to the input queue."}},enabled=connected && pad.finished,modifier=Modifier.weight(1f),shape=RoundedCornerShape(11.dp),contentPadding=PaddingValues(6.dp)){Icon(Icons.AutoMirrored.Outlined.Send,null,Modifier.size(15.dp));Spacer(Modifier.width(5.dp));Text("Type result",style=MaterialTheme.typography.labelMedium)}
                    }
                }
            }
            val keys: @Composable ()->Unit = {
                val rows=if(local)calcKeys else remoteKeys.map{row->row.map{it.first}}
                rows.forEachIndexed { r,row ->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        row.forEachIndexed { c,k ->
                            NumericKey(k,Modifier.weight(1f),keyHeight) {
                                haptic();note=""
                                if(local)update(pad.key(k)) else {lastKey=k;viewModel.keyTap(remoteKeys[r][c].second)}
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                }
                Text(if(note.isNotBlank())note else if(local)"Calculations stay on this phone. Use = to save a result to the tape." else "Sends standard keypad keys to a paired host. Num Lock is controlled by the host.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(wide)Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(14.dp)){
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical=12.dp)){display()};Column(Modifier.weight(1.16f).verticalScroll(rememberScrollState()).padding(vertical=12.dp)){keys()}
            }else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=14.dp)){display();Spacer(Modifier.height(14.dp));keys()}
        }
    }
    if(history)ModalBottomSheet(onDismissRequest={history=false},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=MaterialTheme.colorScheme.background){
        Column(Modifier.fillMaxWidth().padding(horizontal=Edge)){
            CodeLabel("NUMERIC MODULE  /  ON DEVICE",color=MaterialTheme.colorScheme.primary,size=9.sp);Spacer(Modifier.height(4.dp));Text("Calculation tape",style=MaterialTheme.typography.headlineMedium)
            Text("Your last eight results. Tap a line to reuse its value.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant);Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.weight(1f,fill=false).heightIn(max=320.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                items(pad.tape){line->Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(role=Role.Button){update(pad.recall(line));history=false;note="Result recalled."}.padding(12.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(line.formula,style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis);Text(line.value,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)}}}
                if(pad.tape.isEmpty())item{Text("No results yet. Complete a calculation with =.",Modifier.padding(vertical=16.dp),style=MaterialTheme.typography.bodyMedium)}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){TextButton(enabled=pad.tape.isNotEmpty(),onClick={clearHistory=true}){Text("Clear tape")};TextButton(onClick={history=false}){Text("Done")}};Spacer(Modifier.height(12.dp))
        }
    }
    if(clearHistory)AlertDialog(onDismissRequest={clearHistory=false},title={Text("Clear calculation tape?")},text={Text("Saved results will be removed from this phone. The current calculation will stay open.")},confirmButton={TextButton(onClick={update(pad.copy(tape=emptyList()));clearHistory=false}){Text("Clear tape")}},dismissButton={TextButton(onClick={clearHistory=false}){Text("Keep results")}})
}
@Composable private fun NumericKey(k:String,modifier:Modifier,h:Dp,onClick:()->Unit){
    val primary=k=="=" || k=="Enter";val operator=k in DeskCalculator.ops || k in listOf("±","%","AC","Num")
    val shape=RoundedCornerShape(12.dp)
    Box(modifier.heightIn(min=h).clip(shape).background(if(primary)MaterialTheme.colorScheme.primary else if(operator)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface).border(.8.dp,if(operator||primary)Color.Transparent else MaterialTheme.colorScheme.outline,shape).clickable(role=Role.Button,onClick=onClick).padding(5.dp),contentAlignment=Alignment.Center){Text(k,style=if(k.length==1)MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,color=if(primary)MaterialTheme.colorScheme.onPrimary else if(operator)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)}
}

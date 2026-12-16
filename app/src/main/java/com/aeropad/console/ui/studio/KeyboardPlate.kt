package com.aeropad.console.ui.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowOutward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeropad.console.R
import com.aeropad.console.ui.theme.Ink
import com.aeropad.console.ui.theme.MintTile

@Composable
fun KeyboardPlate(open:()->Unit) {
    Box(Modifier.fillMaxWidth().height(100.dp).clip(HubShape).background(MintTile).clickable(role=Role.Button,onClickLabel="Open full keyboard",onClick=open)) {
        Column(Modifier.align(Alignment.CenterStart).padding(start=16.dp)) {
            CodeLabel("KEY MODULE  /  02",color=Color(0xFF526953),size=8.sp);Spacer(Modifier.height(5.dp));Text("Full keyboard",style=MaterialTheme.typography.titleLarge,color=Ink)
            Spacer(Modifier.height(4.dp));Row(verticalAlignment=Alignment.CenterVertically){Text("Open QWERTY board",style=MaterialTheme.typography.labelMedium,color=Ink);Spacer(Modifier.width(4.dp));Icon(Icons.Outlined.ArrowOutward,null,Modifier.size(13.dp),tint=Ink)}
        }
        Image(painterResource(R.drawable.art_keys),null,Modifier.align(Alignment.CenterEnd).padding(end=14.dp).size(116.dp,76.dp),contentScale=ContentScale.Fit)
    }
}

package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.*
import kotlin.math.abs

import com.oyoplast.myoyobusinessapp.ui.theme.*

internal val Blue=OyoPrimary
internal val Bg=OyoBackground
internal val Pale=Color(0xFFEAF2FF)
internal val Ink=OyoTextPrimary
internal val Muted=OyoTextSecondary
internal val Border=Color(0xFFE4E9F1)
internal val Green=OyoSuccess
internal val Red=OyoDanger
internal val Shape=RoundedCornerShape(14.dp)

/** Small vector glyphs; no screenshots used as interactive UI. */
@Composable internal fun Glyph(kind:String,color:Color=Blue,modifier:Modifier=Modifier.size(23.dp),filled:Boolean=false){
    Canvas(modifier){
        val u=size.minDimension/24f;val w=1.65f*u
        fun p(x:Float,y:Float)=Offset(x*u,y*u)
        fun line(x:Float,y:Float,x2:Float,y2:Float)=drawLine(color,p(x,y),p(x2,y2),w,StrokeCap.Round)
        fun rect(x:Float,y:Float,a:Float,b:Float,r:Float=2f)=drawRoundRect(color,p(x,y),Size(a*u,b*u),CornerRadius(r*u),style=Stroke(w))
        fun circle(x:Float,y:Float,r:Float)=drawCircle(color,r*u,p(x,y),style=Stroke(w))
        fun poly(vararg xy:Float,close:Boolean=false){
            val path=Path();path.moveTo(xy[0]*u,xy[1]*u)
            for(i in 2 until xy.size step 2)path.lineTo(xy[i]*u,xy[i+1]*u)
            if(close)path.close()
            if(filled&&close)drawPath(path,color) else drawPath(path,color,style=Stroke(w,cap=StrokeCap.Round))
        }
        when(kind){
            "spark"->{poly(10f,2f,12.8f,9f,20f,12f,12.8f,14.5f,10f,22f,7.4f,14.5f,1f,12f,7.4f,9f,close=true);line(19f,1f,19f,7f);line(16f,4f,22f,4f)}
            "scan"->{for(x in listOf(3f,5f,9f,12f,16f,18f,21f))line(x,4f,x,18f);line(4f,21f,20f,21f)}
            "store"->{poly(2f,10f,5f,3f,19f,3f,22f,10f,close=true);poly(4f,11f,4f,21f,20f,21f,20f,11f);rect(9f,14f,6f,7f,0f);line(10f,3f,9f,10f);line(14f,3f,15f,10f)}
            "box"->{poly(3f,7f,12f,2f,21f,7f,21f,17f,12f,22f,3f,17f,close=true);poly(3f,7f,12f,12f,21f,7f);line(12f,12f,12f,22f);line(7.5f,4.5f,16.5f,9.5f)}
            "home"->poly(2f,11f,12f,2f,22f,11f,22f,22f,15f,22f,15f,15f,9f,15f,9f,22f,2f,22f,close=true)
            "person"->{circle(12f,7f,4f);drawArc(color,180f,180f,false,p(3f,13f),Size(18*u,14*u),style=Stroke(w));line(3f,20f,21f,20f)}
            "pie"->{drawArc(color,0f,270f,true,p(2f,2f),Size(20*u,20*u),style=Stroke(w));line(12f,12f,12f,1f);line(12f,12f,23f,12f)}
            "coins"->{for((x,y) in listOf(4f to 10f,13f to 3f)){drawOval(color,p(x,y),Size(9*u,5*u),style=Stroke(w));line(x,y+2,x,y+10);line(x+9,y+2,x+9,y+10);drawArc(color,0f,180f,false,p(x,y+7),Size(9*u,5*u),style=Stroke(w))}}
            "wallet"->{rect(2f,5f,20f,15f,3f);line(4f,5f,16f,2f);rect(15f,10f,7f,5f);drawCircle(color,0.9f*u,p(18f,12.5f))}
            "cart"->{poly(1f,3f,4f,3f,7f,16f,20f,16f,23f,6f,5f,6f);circle(9f,20f,1.5f);circle(19f,20f,1.5f)}
            "plus"->{rect(3f,3f,18f,18f,4f);line(12f,7f,12f,17f);line(7f,12f,17f,12f)}
            "bell"->{poly(4f,18f,7f,14f,7f,8f,9f,5f,15f,5f,17f,8f,17f,14f,20f,18f,close=true);drawArc(color,0f,180f,false,p(9f,18f),Size(6*u,5*u),style=Stroke(w))}
            "calendar"->{rect(3f,4f,18f,18f);line(3f,10f,21f,10f);line(8f,2f,8f,7f);line(16f,2f,16f,7f);for(x in listOf(8f,12f,16f))for(y in listOf(13f,17f))drawCircle(color,u,p(x,y))}
            "case"->{rect(2f,7f,20f,14f);rect(8f,3f,8f,4f);line(2f,13f,22f,13f);rect(10f,11f,4f,4f)}
            "hand"->{rect(8f,2f,12f,7f);poly(1f,14f,5f,12f,10f,15f,14f,15f,16f,12f,22f,12f,18f,18f,9f,21f,1f,18f)}
            "target"->{circle(11f,13f,9f);circle(11f,13f,5f);line(11f,13f,22f,2f);poly(17f,2f,22f,2f,22f,7f)}
            "chart"->{rect(3f,14f,4f,7f);rect(10f,8f,4f,13f);rect(17f,3f,4f,18f)}
            "cloud"->{poly(5f,18f,2f,15f,3f,10f,7f,8f,9f,4f,15f,4f,18f,9f,22f,11f,22f,16f,18f,18f);line(12f,20f,12f,10f);poly(8f,14f,12f,10f,16f,14f)}
            "gear"->{circle(12f,12f,8f);circle(12f,12f,3f);for((x,y) in listOf(12f to 1f,12f to 23f,1f to 12f,23f to 12f))line(12f+(x-12f)*.72f,12f+(y-12f)*.72f,x,y)}
            "edit"->{poly(3f,17f,17f,3f,21f,7f,7f,21f,3f,21f,close=true);line(14f,6f,18f,10f)}
            "food"->{line(5f,2f,5f,11f);line(9f,2f,9f,11f);line(7f,11f,7f,22f);poly(5f,11f,7f,13f,9f,11f);poly(17f,2f,14f,9f,14f,13f,18f,13f,18f,22f)}
            "car"->{rect(2f,9f,20f,10f);poly(5f,9f,8f,3f,16f,3f,19f,9f);line(5f,19f,5f,22f);line(19f,19f,19f,22f)}
            "receipt"->{poly(4f,2f,20f,2f,20f,22f,16f,19f,12f,22f,8f,19f,4f,22f,close=true);line(8f,7f,16f,7f);line(8f,11f,16f,11f);line(8f,15f,16f,15f)}
            "transfer"->{line(3f,7f,21f,7f);poly(16f,2f,21f,7f,16f,12f);line(21f,17f,3f,17f);poly(8f,12f,3f,17f,8f,22f)}
            "back"->poly(15f,4f,7f,12f,15f,20f)
            "warning"->{poly(12f,2f,23f,21f,1f,21f,close=true);line(12f,8f,12f,14f);drawCircle(color,u,p(12f,17f))}
            else->{circle(12f,12f,10f);line(12f,11f,12f,17f);drawCircle(color,u,p(12f,7f))}
        }
    }
}
@Composable internal fun Tile(icon:String,color:Color=Blue,dim:Int=36){
    Box(Modifier.size(dim.dp).clip(RoundedCornerShape(10.dp)).background(Pale),contentAlignment=Alignment.Center){Glyph(icon,color,Modifier.size((dim*0.62).dp))}
}
@Composable internal fun Panel(modifier:Modifier=Modifier,onClick:(()->Unit)?=null,content:@Composable ColumnScope.()->Unit){
    val m=modifier.clip(Shape).background(Color.White).border(1.dp,Border,Shape)
    Column(if(onClick==null)m.padding(11.dp) else m.clickable(role=Role.Button,onClick=onClick).padding(11.dp),
        verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
}
@Composable internal fun Heading(title:String){Text(title,fontSize=18.sp,fontWeight=FontWeight.Bold,color=Ink)}
@Composable internal fun MenuRow(title:String,icon:String,onClick:()->Unit,subtitle:String?=null){
    Row(Modifier.fillMaxWidth().semantics { contentDescription=title }.clickable(role=Role.Button,onClick=onClick).heightIn(min=48.dp).padding(vertical=5.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Tile(icon,dim=34);Column(Modifier.weight(1f)){Text(title,color=Ink,fontWeight=FontWeight.Medium,fontSize=14.sp)
            subtitle?.let{Text(it,color=Muted,fontSize=12.sp)}}
        Glyph("back",Muted,Modifier.size(16.dp))
    }
}

@Composable internal fun OyoMark(width:Int=50) {
    Canvas(Modifier.size(width.dp,(width*0.78f).dp).semantics { contentDescription="OYO" }) {
        val u=size.width/52f
        fun point(x:Float,y:Float)=Offset(x*u,y*u)
        val stroke=4.4f*u
        for(x in listOf(9f,43f))drawCircle(Blue,6.6f*u,point(x,12f),style=Stroke(stroke))
        fun segment(a:Float,b:Float,c:Float,d:Float)=drawLine(Blue,point(a,b),point(c,d),stroke,StrokeCap.Round)
        segment(19f,5.5f,26f,13f);segment(33f,5.5f,26f,13f);segment(26f,13f,26f,20f)
        val smile=Path().apply { moveTo(14*u,29*u);quadraticTo(26*u,37*u,38*u,29*u) }
        drawPath(smile,Blue,style=Stroke(4.0f*u,cap=StrokeCap.Round))
    }
}

@Composable internal fun OyoHeader(title:String,subtitle:String,alerts:Boolean,tag:String,
    actionIcon:String="bell",actionName:String="فتح الإشعارات",onAction:()->Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically){
        OyoMark()
        Box(Modifier.padding(horizontal=13.dp).width(1.dp).height(36.dp).background(Color(0xFFCED6E2)))
        Column(Modifier.weight(1f)){
            Text(title,fontSize=20.sp,lineHeight=26.sp,fontWeight=FontWeight.Bold,color=Ink)
            Text(subtitle,fontSize=13.sp,lineHeight=19.sp,color=Muted,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        Box(Modifier.size(46.dp).clip(Shape).background(Color.White).border(1.dp,Border,Shape)
            .testTag(tag).semantics { contentDescription=actionName }.clickable(role=Role.Button,onClick=onAction),contentAlignment=Alignment.Center){
            Glyph(actionIcon,Ink)
            if(alerts)Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(9.dp).background(Blue,RoundedCornerShape(50)))
        }
    }
}

internal data class OyoAction(val label:String,val icon:String,val id:String,val click:()->Unit)
@Composable internal fun QuickActions(actions:List<OyoAction>,prefix:String){
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        actions.forEach { a ->
            Column(Modifier.weight(1f).fillMaxHeight().heightIn(min=78.dp).clip(Shape).background(Color.White)
                .border(1.dp,Border,Shape).testTag("$prefix-action-"+a.id).semantics{contentDescription=a.label}
                .clickable(role=Role.Button,onClick=a.click).padding(horizontal=2.dp,vertical=10.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                Tile(a.icon,dim=36)
                Spacer(Modifier.height(6.dp))
                Text(a.label,fontSize=12.sp,lineHeight=16.sp,color=Ink,fontWeight=FontWeight.SemiBold,
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

internal data class OyoTab(val id:Int,val label:String,val icon:String)
@Composable internal fun OyoNavigation(items:List<OyoTab>,current:Int,prefix:String,select:(Int)->Unit){
    Surface(color=Color.White,shape=RoundedCornerShape(topStart=18.dp,topEnd=18.dp),shadowElevation=1.dp){
        Row(Modifier.fillMaxWidth().padding(horizontal=6.dp,vertical=7.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            items.forEach { item ->
                val active=item.id==current
                val tint=if(active)Blue else Muted
                Column(Modifier.weight(1f).clip(Shape).background(if(active)Pale else Color.Transparent)
                    .testTag("$prefix-tab-"+item.id).semantics { contentDescription=item.label;selected=active }
                    .clickable(role=Role.Tab){select(item.id)}.heightIn(min=56.dp).padding(vertical=5.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    Glyph(item.icon,tint,Modifier.size(23.dp),active&&item.icon=="home")
                    Text(item.label,color=tint,fontSize=12.sp,lineHeight=18.sp,fontWeight=if(active)FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}


@Composable internal fun AmountBanner(title:String,value:String,icon:String,onClick:(()->Unit)?=null,
    extras:(@Composable ColumnScope.()->Unit)?=null){
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Blue).padding(horizontal=16.dp,vertical=14.dp)){
        Row(Modifier.fillMaxWidth().then(if(onClick!=null) Modifier.clickable(role=Role.Button,onClick=onClick) else Modifier),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Box(Modifier.size(46.dp).clip(Shape).background(Color.White.copy(alpha=0.17f)),contentAlignment=Alignment.Center){
                Glyph(icon,Color.White,Modifier.size(27.dp))
            }
            Column(Modifier.weight(1f)){
                Text(title,fontSize=14.sp,lineHeight=20.sp,color=Color.White)
                Text(value,fontSize=25.sp,lineHeight=34.sp,color=Color.White,fontWeight=FontWeight.Bold)
            }
            if(onClick!=null)Glyph("back",Color.White,Modifier.size(18.dp))
        }
        if(extras!=null){
            HorizontalDivider(Modifier.padding(vertical=10.dp),color=Color.White.copy(alpha=0.32f))
            extras()
        }
    }
}

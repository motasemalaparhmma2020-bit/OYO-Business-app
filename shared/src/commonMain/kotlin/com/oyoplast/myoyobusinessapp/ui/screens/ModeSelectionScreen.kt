package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ModeSelectionScreen(onSelectBusiness:()->Unit,onSelectPersonal:()->Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally,
        verticalArrangement=Arrangement.spacedBy(12.dp)){
        OyoMark(96)
        Text("اختر حسابك",fontSize=24.sp,color=Ink,fontWeight=FontWeight.Bold)
        Text("يمكنك التبديل بين الحسابين من «حسابي»",color=Muted,fontSize=14.sp)
        Spacer(Modifier.height(6.dp))
        AccountChoice("personal","أويو للأفراد","الدخل والمصروفات والديون والادخار","person",onSelectPersonal)
        AccountChoice("business","أويو للأعمال","المبيعات والمخزون وحسابات المحل","store",onSelectBusiness)
    }
}

@Composable private fun AccountChoice(id:String,title:String,hint:String,icon:String,open:()->Unit){
    Panel(Modifier.fillMaxWidth().testTag("choose-"+id),open){
        Row(Modifier.fillMaxWidth().padding(6.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Tile(icon,dim=50)
            Column(Modifier.weight(1f)){
                Text(title,fontSize=18.sp,fontWeight=FontWeight.Bold,color=Ink)
                Text(hint,fontSize=13.sp,color=Muted)
            }
            Glyph("back",Blue,Modifier.size(18.dp))
        }
    }
}

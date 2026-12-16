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
    Column(Modifier.fillMaxWidth().padding(vertical=32.dp),horizontalAlignment=Alignment.CenterHorizontally,
        verticalArrangement=Arrangement.spacedBy(14.dp)){
        OyoMark(100)
        Spacer(Modifier.height(8.dp))
        Text("أهلًا بك في أويو",color=Ink,fontSize=26.sp,fontWeight=FontWeight.Bold)
        Text("اختر الحساب الذي تريد فتحه",color=Muted,fontSize=16.sp)
        Spacer(Modifier.height(10.dp))
        AccountChoice("business","أويو للأعمال","المبيعات والمخزون وحسابات المحل","store",onSelectBusiness)
        AccountChoice("personal","أويو للأفراد","الدخل والمصروفات والادخار","person",onSelectPersonal)
        Spacer(Modifier.height(8.dp))
        Text("يمكنك التبديل لاحقًا من «حسابي»",color=Muted,fontSize=14.sp)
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

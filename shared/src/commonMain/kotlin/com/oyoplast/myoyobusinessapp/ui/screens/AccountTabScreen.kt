package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.ShopProfile
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius

/**
 * "حسابي" tab: settings and account actions as separate fast tiles (proposed layout:
 * grid of 2 columns, 10dp gaps, tiles 22dp radius, 12dp inner padding).
 */
@Composable
internal fun AccountTabScreen(
    shopName: String,
    profile: ShopProfile,
    open: (Int) -> Unit,
    onStaff: () -> Unit,
    onJournal: () -> Unit,
    onBackup: () -> Unit,
    onReset: () -> Unit,
) {
    var showInfo by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Panel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
                    Glyph("store", OyoCss.primary, Modifier.size(24.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(shopName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, maxLines = 1)
                    Text(profile.addressLine.ifBlank { "أكمل بيانات النشاط والموقع" }, fontSize = 12.sp, color = OyoCss.mutedForeground, maxLines = 2)
                }
                Text("تعديل", Modifier.clip(OyoRadius.pillShape).background(OyoCss.primarySoft)
                    .clickable(role = Role.Button) { showInfo = true }.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OyoCss.primaryDeep)
            }
        }

        val tiles = listOf(
            Triple("بيانات النشاط والموقع", "store", "النشاط، المالك، المحل، العنوان"),
            Triple("الموظفون والصلاحيات", "people", "تفويض موظف ونقطة البيع"),
            Triple("قيد يومي (محاسبي)", "clipboard", "قيد مدين ودائن متوازن"),
            Triple("حساب أويو وGoogle/Drive", "cloud", "الربط والنسخ والمزامنة"),
            Triple("النسخ الاحتياطي", "backup", "نسخة مشفرة يومية"),
            Triple("الفروع والمزامنة", "building", "الفروع والدفاتر"),
            Triple("العملات", "coins", "الصناديق والعملات"),
            Triple("الأقسام والتصنيفات", "boxes", "تصنيفات الأصناف"),
            Triple("الإشعارات", "bell", "الجرس والإشعارات الفورية"),
            Triple("الأمان وصلاحيات الجهاز", "shield", "الصلاحيات والقفل"),
        )
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (label, icon, hint) ->
                    AccountTile(label, hint, icon, Modifier.weight(1f)) {
                        when (label) {
                            "بيانات النشاط والموقع" -> showInfo = true
                            "الموظفون والصلاحيات" -> onStaff()
                            "قيد يومي (محاسبي)" -> onJournal()
                            "حساب أويو وGoogle/Drive" -> open(24)
                            "النسخ الاحتياطي" -> onBackup()
                            "الفروع والمزامنة" -> open(25)
                            "العملات" -> open(16)
                            "الأقسام والتصنيفات" -> open(23)
                            "الإشعارات" -> open(10)
                            else -> open(24)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Text("منطقة الخطر", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OyoCss.destructive)
            Text("تصفير الدفتر يحذف كل الأصناف والعملاء والفواتير والسندات والقيود ولا يمكن التراجع.", fontSize = 12.sp, color = OyoCss.mutedForeground)
            BigButton(onClick = onReset, variant = OyoButtonVariant.Outline) {
                Text("تصفير بيانات الدفتر", color = OyoCss.destructive, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text("بيانات النشاط والموقع") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoLine("النشاط التجاري", profile.activity)
                    InfoLine("نوع النشاط", profile.activityTypeLabel)
                    InfoLine("اسم المحل", profile.shopName)
                    InfoLine("اسم المالك", profile.ownerName)
                    InfoLine("رقم المحل", profile.shopPhone)
                    HorizontalDivider(color = OyoCss.border)
                    InfoLine("الدولة", ShopProfile.COUNTRY_LABEL + " (مثبت)")
                    InfoLine("المحافظة", profile.governorate)
                    InfoLine("المديرية", profile.district)
                    InfoLine("العزلة", profile.azla)
                    InfoLine("المنطقة", profile.area)
                    InfoLine("السوق", profile.market)
                }
            },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("إغلاق") } },
        )
    }
}

@Composable
private fun AccountTile(label: String, hint: String, icon: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.oyoCard(OyoRadius.cardShape).clickable(role = Role.Button, onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(OyoCss.primarySoft), contentAlignment = Alignment.Center) {
            Glyph(icon, OyoCss.primary, Modifier.size(20.dp))
        }
        Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground, maxLines = 2)
        Text(hint, fontSize = 11.sp, color = OyoCss.mutedForeground, maxLines = 2)
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, color = OyoCss.mutedForeground)
        Text(value.ifBlank { "غير محدد" }, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
    }
}

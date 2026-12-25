@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.data.parsePersonalMoney
import com.oyoplast.myoyobusinessapp.data.personalDate
import com.oyoplast.myoyobusinessapp.model.FixedAsset
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlin.time.Clock

private fun assetMoney(text: String): Long? = parsePersonalMoney(text)?.let { it * 10L }

/** OYO-ASSET-01 (B10): the asset register, one month of depreciation and disposal. */
@Composable
internal fun AssetsScreen(repository: BusinessRepository, onBack: () -> Unit) {
    val now = remember { Clock.System.now().toEpochMilliseconds() }
    val month = personalDate(now).take(7)
    var creating by remember { mutableStateOf(false) }
    var disposing by remember { mutableStateOf<FixedAsset?>(null) }
    var message by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) { Glyph("back", OyoCss.foreground, Modifier.size(20.dp)) }
            Column(Modifier.weight(1f)) {
                Text("الأصول الثابتة", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("إهلاك شهري بالقسط الثابت", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            }
            TextButton(onClick = { creating = true }) { Text("إضافة أصل") }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (message.isNotBlank()) Panel(Modifier.fillMaxWidth()) { Text(message, fontSize = 13.sp, color = OyoCss.foreground) }
            if (repository.fixedAssets.isEmpty()) Panel(Modifier.fillMaxWidth()) {
                Text("لا توجد أصول مسجلة بعد.", fontSize = 13.sp, color = OyoCss.mutedForeground)
            }
            repository.fixedAssets.forEach { asset ->
                val accumulated = runCatching { repository.assetAccumulated(asset.id) }.getOrDefault(0L)
                val bookValue = asset.cost - accumulated
                Panel(Modifier.fillMaxWidth()) {
                    Text(asset.name + if (asset.disposedAt != null) " (مستبعد)" else "", fontSize = 15.sp,
                        fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    Text("التكلفة " + asset.cost.rials() + " · مجمع الإهلاك " + accumulated.rials() +
                        " · القيمة الدفترية " + bookValue.rials(), fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                    Text("إهلاك شهري " + asset.monthly.rials() + " · العمر " + asset.lifeMonths + " شهرًا",
                        fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                    if (asset.disposedAt == null) {
                        Row {
                            BigButton(onClick = {
                                message = if (repository.depreciateAsset(asset.id, month)) "تم تسجيل إهلاك " + month + " لـ " + asset.name
                                else "تعذر الإهلاك: الشهر مسجل مسبقًا أو اكتمل الإهلاك."
                            }, variant = OyoButtonVariant.Outline) { Text("إهلاك " + month, fontSize = 13.sp) }
                            TextButton(onClick = { disposing = asset; message = "" }) {
                                Text("استبعاد", color = OyoCss.destructive)
                            }
                        }
                    } else {
                        Text("استُبعد بتاريخ " + personalDate(asset.disposedAt) + " بمتحصلات " + asset.proceeds.rials(),
                            fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
    if (creating) AssetDialog(repository) { ok, text -> message = text; if (ok) creating = false }
    disposing?.let { asset -> DisposeDialog(repository, asset) { ok, text -> message = text; if (ok) disposing = null } }
}

@Composable
private fun AssetDialog(repository: BusinessRepository, onDone: (Boolean, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var life by remember { mutableStateOf("") }
    var salvage by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { onDone(false, "") }, title = { Text("أصل ثابت جديد") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(120) }, label = { Text("اسم الأصل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(cost, { cost = it.take(15) }, label = { Text("التكلفة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(life, { life = it.take(3) }, label = { Text("العمر بالأشهر") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(salvage, { salvage = it.take(15) }, label = { Text("القيمة التخريدية (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (error.isNotBlank()) Text(error, color = OyoCss.destructive, fontSize = 12.5.sp)
            }
        },
        confirmButton = { TextButton(onClick = {
            val costValue = assetMoney(cost)
            val salvageValue = assetMoney(salvage.ifBlank { "0" })
            val months = life.trim().toIntOrNull()
            if (name.isBlank() || costValue == null || salvageValue == null || months == null) { error = "تحقق من البيانات." }
            else {
                val record = FixedAsset("fa-" + name.hashCode().toUInt().toString(16) + "-" + costValue, name.trim(), costValue, 0L, months, salvageValue)
                if (repository.addFixedAsset(record, FundsAccount.CASH)) onDone(true, "تم تسجيل الأصل ودفع تكلفته من الصندوق.")
                else error = "تعذر التسجيل: تحقق من العمر والقيمة التخريدية ورصيد الصندوق."
            }
        }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = { onDone(false, "") }) { Text("إلغاء") } })
}

@Composable
private fun DisposeDialog(repository: BusinessRepository, asset: FixedAsset, onDone: (Boolean, String) -> Unit) {
    var proceeds by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { onDone(false, "") }, title = { Text("استبعاد " + asset.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("تُزال التكلفة ومجمع الإهلاك، وتدخل المتحصلات إلى الصندوق، والفرق خسارة على 502.")
                OutlinedTextField(proceeds, { proceeds = it.take(15) }, label = { Text("المتحصلات (0 إن كان إتلافًا)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                if (error.isNotBlank()) Text(error, color = OyoCss.destructive, fontSize = 12.5.sp)
            }
        },
        confirmButton = { TextButton(onClick = {
            val value = assetMoney(proceeds.ifBlank { "0" })
            if (value == null) error = "قيمة غير صالحة."
            else if (repository.disposeFixedAsset(asset.id, value, FundsAccount.CASH)) onDone(true, "تم استبعاد الأصل.")
            else error = "تعذر الاستبعاد: المتحصلات أكبر من القيمة الدفترية أو سبق الاستبعاد."
        }) { Text("تأكيد") } },
        dismissButton = { TextButton(onClick = { onDone(false, "") }) { Text("رجوع") } })
}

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
import com.oyoplast.myoyobusinessapp.model.Employee
import com.oyoplast.myoyobusinessapp.model.PayrollRun
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlin.time.Clock

/** Rials typed by the owner into three-decimal minor units the ledger uses. */
private fun payrollMoney(text: String): Long? = parsePersonalMoney(text)?.let { it * 10L }

/** OYO-PAY-01 (B9): employee records and the monthly accrual and payment of salaries. */
@Composable
internal fun PayrollScreen(repository: BusinessRepository, onBack: () -> Unit) {
    val now = remember { Clock.System.now().toEpochMilliseconds() }
    val month = personalDate(now).take(7)
    var editing by remember { mutableStateOf<Employee?>(null) }
    var creating by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val employees = repository.employees
    val runs = repository.payrollRuns.sortedByDescending { it.timestamp }

    Column(Modifier.fillMaxSize().background(OyoCss.background)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(OyoCss.card).oyoTap(onBack),
                contentAlignment = Alignment.Center) { Glyph("back", OyoCss.foreground, Modifier.size(20.dp)) }
            Column(Modifier.weight(1f)) {
                Text("الرواتب", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                Text("استحقاق شهري لكل موظف ثم صرفه من الصندوق", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (message.isNotBlank()) Panel(Modifier.fillMaxWidth()) {
                Text(message, fontSize = 13.sp, color = OyoCss.foreground)
            }
            Panel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("الموظفون", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                    TextButton(onClick = { creating = true }) { Text("إضافة موظف") }
                }
                if (employees.isEmpty()) Text("لا يوجد موظفون بعد.", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                employees.forEach { employee ->
                    val run = repository.payrollRuns.firstOrNull { it.employeeId == employee.id && it.month == month }
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(employee.name + if (employee.active) "" else " (متوقف)", fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                        Text("أساسي " + employee.baseSalary.rials() + " · بدلات " + employee.allowances.rials() +
                            " · استقطاع " + employee.deductions.rials(), fontSize = 12.sp, color = OyoCss.mutedForeground)
                        when {
                            run == null -> Row {
                                BigButton(onClick = {
                                    message = if (repository.accruePayroll(employee.id, month)) "تم استحقاق راتب " + month + " لـ " + employee.name
                                    else "تعذر الاستحقاق: الشهر مستحق مسبقًا أو بيانات الموظف غير مكتملة."
                                }, variant = OyoButtonVariant.Outline) { Text("استحقاق راتب " + month, fontSize = 13.sp) }
                                TextButton(onClick = { editing = employee; message = "" }) { Text("تعديل") }
                            }
                            run.paid -> Text("مدفوع · الصافي " + run.net.rials(), fontSize = 12.5.sp, color = OyoCss.primaryDeep)
                            else -> Row {
                                BigButton(onClick = {
                                    message = if (repository.payPayrollRun(run.id, FundsAccount.CASH)) "تم صرف صافي " + run.net.rials() + " من الصندوق"
                                    else "تعذر الصرف: الرصيد النقدي لا يكفي أو سبق الصرف."
                                }, variant = OyoButtonVariant.Primary) { Text("صرف الصافي " + run.net.rials(), fontSize = 13.sp) }
                            }
                        }
                    }
                }
            }
            Panel(Modifier.fillMaxWidth()) {
                Text("كشوف الرواتب", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = OyoCss.foreground)
                if (runs.isEmpty()) Text("لا كشوف بعد.", fontSize = 12.5.sp, color = OyoCss.mutedForeground)
                runs.take(12).forEach { run ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(run.employeeName + " · " + run.month + " · " + (if (run.paid) "مدفوع" else "مستحق"),
                            Modifier.weight(1f), fontSize = 13.sp, color = OyoCss.foreground)
                        Text(run.net.rials(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
    if (creating || editing != null) {
        EmployeeDialog(repository, editing) { saved, text ->
            message = text
            if (saved) { creating = false; editing = null }
        }
    }
}

@Composable
private fun EmployeeDialog(repository: BusinessRepository, employee: Employee?, onDone: (Boolean, String) -> Unit) {
    var name by remember { mutableStateOf(employee?.name.orEmpty()) }
    var phone by remember { mutableStateOf(employee?.phone.orEmpty()) }
    var base by remember { mutableStateOf(employee?.baseSalary?.let { (it / 1000).toString() }.orEmpty()) }
    var allowances by remember { mutableStateOf(employee?.allowances?.let { (it / 1000).toString() }.orEmpty()) }
    var deductions by remember { mutableStateOf(employee?.deductions?.let { (it / 1000).toString() }.orEmpty()) }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { onDone(false, "") },
        title = { Text(if (employee == null) "موظف جديد" else "تعديل موظف") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(120) }, label = { Text("الاسم") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it.take(30) }, label = { Text("الهاتف") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(base, { base = it.take(15) }, label = { Text("الراتب الأساسي") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(allowances, { allowances = it.take(15) }, label = { Text("البدلات") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(deductions, { deductions = it.take(15) }, label = { Text("الاستقطاعات") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (error.isNotBlank()) Text(error, color = OyoCss.destructive, fontSize = 12.5.sp)
            }
        },
        confirmButton = { TextButton(onClick = {
            val baseSalary = payrollMoney(base.ifBlank { "0" })
            val allow = payrollMoney(allowances.ifBlank { "0" })
            val deduct = payrollMoney(deductions.ifBlank { "0" })
            if (name.isBlank() || baseSalary == null || allow == null || deduct == null || baseSalary <= 0L) {
                error = "تحقق من الاسم والراتب الأساسي والمبالغ."
            } else {
                val record = Employee(employee?.id ?: ("emp-" + name.hashCode().toUInt().toString(16)), name.trim(), phone.trim(),
                    baseSalary, allow, deduct, employee?.active ?: true)
                val ok = if (employee == null) repository.addEmployee(record) else repository.updateEmployee(record)
                if (ok) onDone(true, if (employee == null) "تم إضافة الموظف." else "تم تحديث بيانات الموظف.")
                else error = "تعذر الحفظ: بيانات غير صالحة."
            }
        }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = { onDone(false, "") }) { Text("إلغاء") } })
}

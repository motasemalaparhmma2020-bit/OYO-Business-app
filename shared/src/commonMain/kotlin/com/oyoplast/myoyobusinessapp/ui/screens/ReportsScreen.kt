package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.model.toFormattedMoney
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary

@Composable
fun ReportsScreen(repository: BusinessRepository) {
    val accounts = repository.accountingEngine.getAccounts()
    val entries = repository.accountingEngine.getJournalEntries()
    val netProfit = repository.accountingEngine.calculateNetProfit()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F7FA))
            .padding(16.dp)
    ) {
        Text(
            text = "التقارير المحاسبية وميزان المراجعة (القيد المزدوج)",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1F2937)
        )
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("صافي الربح التقديري: ${netProfit.toFormattedMoney()}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF52C41A))
            Text("إجمالي القيود المرحلة: ${entries.size}", fontSize = 14.sp, color = Color(0xFF6B7280))
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text("أرصدة الحسابات وميزان المراجعة", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(modifier = Modifier.height(6.dp))

        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().height(220.dp)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(accounts) { acc ->
                    Row(
                        modifier = Modifier.fillMaxWidth().background(Color(0xFFF9FAFB), RoundedCornerShape(8.dp)).padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${acc.id} - ${acc.name}", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                        Text(acc.balance.toFormattedMoney(), fontWeight = FontWeight.Bold, color = OyoPrimary, fontSize = 14.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text("دفتر القيود اليومية (القيد المزدوج المحكم)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(modifier = Modifier.height(6.dp))

        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxSize().weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(entries) { entry ->
                    Column(
                        modifier = Modifier.fillMaxWidth().background(Color(0xFFF9FAFB), RoundedCornerShape(8.dp)).padding(12.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(entry.description, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("رقم القيد: ${entry.id}", fontSize = 12.sp, color = Color(0xFF6B7280))
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        entry.lines.forEach { line ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("  • ${line.accountName}", fontSize = 13.sp, color = Color(0xFF374151))
                                Text("مدين: ${line.debit.toFormattedMoney()} | دائن: ${line.credit.toFormattedMoney()}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}

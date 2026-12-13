package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.toFormattedMoney
import com.oyoplast.myoyobusinessapp.ui.theme.OyoPrimary

@Composable
fun DashboardScreen(repository: BusinessRepository, onOpenCash: (() -> Unit)? = null) {
    val totalSales = repository.invoices.filter { it.type == Invoice.InvoiceType.SALE }.sumOf { it.totalAmount }
    val totalPurchases = repository.invoices.filter { it.type == Invoice.InvoiceType.PURCHASE }.sumOf { it.totalAmount }
    val netProfit = repository.accountingEngine.calculateNetProfit()
    val totalAssets = repository.accountingEngine.getTotalAssets()
    val inventoryValue = repository.products.sumOf { it.inventoryValue }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F7FA))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "لوحة التحكم الرئيسية",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1F2937)
                )
                Text(
                    text = "العملة: الريال اليمني (ر.ي) • النظام يعمل محلياً",
                    fontSize = 12.sp,
                    color = Color(0xFF6B7280)
                )
            }


        }

        if (onOpenCash != null) {
            OutlinedButton(onClick = onOpenCash, modifier = Modifier.fillMaxWidth()) {
                Text("الصندوق والحركات النقدية")
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 240.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item { StatCard("إجمالي المبيعات", totalSales.toFormattedMoney(), OyoPrimary) }
            item { StatCard("إجمالي المشتريات", totalPurchases.toFormattedMoney(), Color(0xFFFA8C16)) }
            item { StatCard("صافي الربح", netProfit.toFormattedMoney(), Color(0xFF52C41A)) }
            item { StatCard("قيمة المخزون", inventoryValue.toFormattedMoney(), Color(0xFF722ED1)) }
            item { StatCard("إجمالي الأصول", totalAssets.toFormattedMoney(), Color(0xFF13C2C2)) }
            item { StatCard("عدد المنتجات", "${repository.products.size} منتج", Color(0xFFEB2F96)) }
        }
    }
}

@Composable
fun StatCard(title: String, value: String, accentColor: Color) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.Start
        ) {
            Text(title, fontSize = 14.sp, color = Color(0xFF6B7280))
            Spacer(modifier = Modifier.height(8.dp))
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = accentColor)
        }
    }
}

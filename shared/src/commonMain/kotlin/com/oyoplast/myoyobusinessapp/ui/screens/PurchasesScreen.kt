package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.OyoButton
import com.oyoplast.myoyobusinessapp.ui.OyoCard
import com.oyoplast.myoyobusinessapp.ui.OyoEmptyState
import com.oyoplast.myoyobusinessapp.ui.OyoHeader
import com.oyoplast.myoyobusinessapp.ui.OyoSpace
import com.oyoplast.myoyobusinessapp.ui.OyoTextField
import com.oyoplast.myoyobusinessapp.ui.OyoTopAppBar
import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.model.*

@Composable
fun PurchasesScreen(
    viewModel: PurchasesViewModel = PurchasesViewModel(),
    modifier: Modifier = Modifier
) {
    var filter by FilterType.All
    var searchTerm by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf<DraftPurchase?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    OyoHeader(
        title = "عمليات الشراء",
        showBackButton = false,
        actions = {
            OyoButton(
                onClick = {},
                text = "إضافة عملية",
                buttonType = OyoButton.ButtonType.Primary,
            )
        }
    ) {

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.Start,
            verticalScroll = rememberScrollState(),
            modifier = Modifier
                .padding(horizontal = OyoSpace.lg)
                .verticalPadding(OyoSpace.lg)
        ) {

            // Search and Filter Row
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = OyoSpace.lg),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OyoTextField(
                        label = "بحث بالرقم أو المورد",
                        value = searchTerm,
                        onValueChange = { searchTerm = it },
                        enabled = !isSaving,
                    )

                    OutlinedButton(
                        onClick = { filter = FilterType.All },
                        modifier = Modifier.padding(start = OyoSpace.xs),
                        style = OutlinedButtonStyleConfiguration(
                            copyDefaults = true,
                            contentColor = OyoTheme.colorScheme.onPrimary,
                        ),
                        text = "全部"
                    )
                }
            }

            // Filter chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Center,
            ) {
                FilterChip(
                    label = { Text("الكل") },
                    selected = filter == FilterType.All,
                    onSelected = { filter = FilterType.All },
                )
                FilterChip(
                    label = { Text("مشتريات") },
                    selected = filter == FilterType.Purchase,
                    onSelected = { filter = FilterType.Purchase },
                )
                FilterChip(
                    label = { Text("مرتجع") },
                    selected = filter == FilterType.Return,
                    onSelected = { filter = FilterType.Return },
                )
            }

            // Summary Card
            OyoSummaryCard(
                title = "إجمالي المشتريات",
                amount = "0.00",
                onClick = {},
            )

            // Purchases list (placeholder)
            if (draft == null) {
                OyoEmptyState(
                    icon = "🛒",
                    title = "لا توجد عمليات شراء",
                    description = "يمكنك إضافة عملية شراء من الأعلى",
                    action = "إضافة عملية شراء",
                    onAction = {},
                )
            } else {
                // Purchase form will go here
                PurchaseForm(draft = draft!!)
            }
        }
    }
}

// Filter types for the purchases screen
enum class FilterType {
    All,
    Purchase,
    Return
}

// Draft purchase data class
data class DraftPurchase(
    val id: String = java.util.UUID.randomUUID().toString(),
    val supplierName: String = "",
    val supplierPhone: String = "",
    val items: List<PurchaseItem> = emptyList(),
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val discount: Double = 0.0,
    val notes: String = ""
) {
    data class PurchaseItem(
        val productName: String,
        val quantity: Int,
        val unitPrice: Double,
        val total: Double
    )
)

// Purchase form composable
@Composable
fun PurchaseForm(
    draft: DraftPurchase,
    onSave: (DraftPurchase) -> Unit = {},
    onCancel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var quantity by remember { mutableStateOf(1) }
    
    OyoCard(modifier = Modifier.fillMaxWidth().padding(vertical = OyoSpace.xs)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.SpaceBetween,
            spacing = OyoSpace.md,
        ) {
            // Supplier info row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Center,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "المورد: ${draft.supplierName}",
                    style = OyoTokens.OyoType.body,
                    color = OyoTokens.OyoTextSecondary,
                )
            }

            // Product selection
            OyoTextField(
                label = "اسم الصنف أو الباركود",
                value = "",
                onValueChange = {},
                enabled = false,
                keyboardType = KeyboardType.Text,
            )

            // Quantity and price
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Center,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                OyoTextField(
                    label = "الكمية",
                    value = quantity.toString(),
                    onValueChange = { quantity = it.toIntOrElse(1) },
                )
                OyoTextField(
                    label = "السعر",
                    value = draft.totalAmount.toStringAsFixed(2),
                    enabled = false,
                )
            }

            // Item list area
            if (draft.items.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalArrangement = Arrangement.Start,
                    spacing = OyoSpace.xs,
                ) {
                    // Header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("الصنف", style = OyoTokens.OyoType.caption, color = OyoTokens.OyoTextSecondary)
                        Text("الكمية", style = OyoTokens.OyoType.caption, color = OyoTokens.OyoTextSecondary)
                        Text("السعر", style = OyoTokens.OyoType.caption, color = OyoTokens.OyoTextSecondary)
                        Text("الإجمالي", style = OyoTokens.OyoType.caption, color = OyoTokens.OyoTextSecondary)
                    }
                    
                    // Items
                    foreach (draft.items) { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(item.productName, style = OyoTokens.OyoType.body)
                            Text(item.quantity.toString(), style = OyoTokens.OyoType.body)
                            Text(item.unitPrice.toStringAsFixed(2), style = OyoTokens.OyoType.body)
                            Text(item.total.toStringAsFixed(2), style = OyoTokens.OyoType.body)
                        }
                    }
                    
                    // Total row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("الصافي", style = OyoTokens.OyoType.body, color = OyoTokens.OyoTextSecondary)
                        Text(draft.totalAmount.toStringAsFixed(2), style = OyoTokens.OyoType.heroAmount, color = OyoTokens.OyoPrimary)
                    }
                }
            }

            // Notes
            OyoTextField(
                label = "ملاحظات",
                value = draft.notes,
                onValueChange = {},
            )

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.Center,
            ) {
                OyoButton(
                    onClick = {},
                    text = "حفظ",
                    buttonType = OyoButton.ButtonType.Primary,
                )
                OyoButton(
                    onClick = onCancel,
                    text = "إلغاء",
                    buttonType = OyoButton.ButtonType.Outlined,
                )
            }
        }
    }
}
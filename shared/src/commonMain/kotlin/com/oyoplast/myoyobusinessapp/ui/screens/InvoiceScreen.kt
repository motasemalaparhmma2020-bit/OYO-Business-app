package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.OyoButton
import com.oyoplast.myoyobusinessapp.ui.OyoEmptyState
import com.oyoplast.myoyobusinessapp.ui.OyoCard
import com.oyoplast.myoyobusinessapp.ui.OyoHeader
import com.oyoplast.myoyobusinessapp.ui.OyoSpace
import com.oyoplast.myoyobusinessapp.ui.OyoTextField
import com.oyoplast.myoyobusinessapp.ui.OyoTopAppBar
import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.model.*

@Composable
fun InvoiceScreen(
    viewModel: InvoiceViewModel = InvoiceViewModel(),
    modifier: Modifier = Modifier
) {
    var filter by FilterType.All
    var searchTerm by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf<DraftInvoice?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    OyoHeader(
        title = "فاتورة جديدة",
        showBackButton = false,
        actions = {
            OyoButton(
                onClick = {},
                text = "حفظ",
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
                        label = "بحث بالرقم أو الطرف",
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
                    label = { Text("نقدي") },
                    selected = filter == FilterType.Cash,
                    onSelected = { filter = FilterType.Cash },
                )
                FilterChip(
                    label = { Text("آجل") },
                    selected = filter == FilterType.Credit,
                    onSelected = { filter = FilterType.Credit },
                )
                FilterChip(
                    label = { Text("مرتجع") },
                    selected = filter == FilterType.Return,
                    onSelected = { filter = FilterType.Return },
                )
            }

            // Summary Card - showing period total
            OyoSummaryCard(
                title = "إجمالي الفترة",
                amount = "0.00",
                onClick = {},
            )

            // Draft invoice form - shown when no draft exists
            if (draft == null) {
                // Empty state prompting to create invoice
                OyoEmptyState(
                    icon = "📄",
                    title = "لا توجد مسودة فاتورة",
                    description = "يمكنك إنشاء فاتورة جديدة من الأعلى",
                    action = "إنشاء فاتورة",
                    onAction = {},
                )
            } else {
                // Invoice form with data
                InvoiceForm(draft = draft!!)
            }
        }
    }
}

// Invoice item data class
data class InvoiceItem(
    val productId: Long,
    val productName: String,
    val quantity: Int,
    val unitPrice: Double,
    val total: Double
)

// Draft invoice data class
data class DraftInvoice(
    val id: String = java.util.UUID.randomUUID().toString(),
    val customerName: String = "",
    val customerPhone: String = "",
    val items: List<InvoiceItem> = emptyList(),
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val discount: Double = 0.0,
    val notes: String = ""
)

// Invoice form composable
@Composable
fun InvoiceForm(
    draft: DraftInvoice,
    onSave: (DraftInvoice) -> Unit = {},
    onCancel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var quantity by remember { mutableStateOf(1) }
    var selectedProduct by remember { mutableStateOf<Product?> (null) }
    
    // Product selection section
    OyoCard(modifier = Modifier.fillMaxWidth().padding(vertical = OyoSpace.xs)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.SpaceBetween,
            spacing = OyoSpace.md,
        ) {
            // Customer info row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Center,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "الطرف: ${draft.customerName}",
                    style = OyoTokens.OyoType.body,
                    color = OyoTokens.OyoTextSecondary,
                )
                // TODO: Add contact pill selection
            }

            // Product selection
            OyoTextField(
                label = "اسم الصنف أو الباركود",
                value = selectedProduct?.name ?: "",
                onValueChange = { /* TODO: search products */ },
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

// Filter types for the invoice screen
enum class FilterType {
    All,
    Cash,
    Credit,
    Return
}

// Invoice item data class
data class InvoiceItem(
    val productId: Long,
    val productName: String,
    val quantity: Int,
    val unitPrice: Double,
    val total: Double
)

// Draft invoice data class
data class DraftInvoice(
    val id: String = java.util.UUID.randomUUID().toString(),
    val customerName: String = "",
    val customerPhone: String = "",
    val items: List<InvoiceItem> = emptyList(),
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val discount: Double = 0.0,
    val notes: String = ""
)

// Draft invoice data class (simplified)
data class DraftInvoice(
    val id: String = "",
    val customerName: String = "",
    val items: List<InvoiceItem> = emptyList(),
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val discount: Double = 0.0,
    val notes: String = ""
) {
    data class InvoiceItem(
        val productName: String,
        val quantity: Int,
        val unitPrice: Double,
        val total: Double
    )
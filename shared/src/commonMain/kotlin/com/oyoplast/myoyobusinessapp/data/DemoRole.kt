package com.oyoplast.myoyobusinessapp.data

/** Local demonstration policy. Role selection is not authentication. */
enum class BusinessAction { PRODUCT, CONTACT, SALE, PURCHASE, RETURN, COUNT, WAREHOUSE, STOCK_TRANSFER,
    FUNDS, FUNDS_TRANSFER, RECEIPT, PAYMENT, CLOSE, BACKUP }

enum class DemoRole(val title: String, private val allowed: Set<BusinessAction>) {
    OWNER("المالك — تجربة", BusinessAction.entries.toSet()),
    CASHIER("الكاشير — تجربة", setOf(BusinessAction.SALE, BusinessAction.RECEIPT)),
    STOCKKEEPER("أمين المخزن — تجربة", setOf(BusinessAction.PRODUCT, BusinessAction.COUNT, BusinessAction.STOCK_TRANSFER)),
    ACCOUNTANT("المحاسب — تجربة", setOf(BusinessAction.CONTACT, BusinessAction.PURCHASE, BusinessAction.RETURN,
        BusinessAction.FUNDS, BusinessAction.FUNDS_TRANSFER, BusinessAction.RECEIPT, BusinessAction.PAYMENT)),
    OBSERVER("مراجع — قراءة فقط", emptySet());

    fun allows(action: BusinessAction): Boolean = action in allowed
}

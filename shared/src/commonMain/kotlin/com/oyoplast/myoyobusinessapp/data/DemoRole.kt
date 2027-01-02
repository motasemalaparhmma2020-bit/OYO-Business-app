package com.oyoplast.myoyobusinessapp.data

/** Local action policy. Connected workstations obtain their role from the server. */
enum class BusinessAction { PRODUCT, CONTACT, SALE, PURCHASE, RETURN, CANCEL, COUNT, WAREHOUSE, STOCK_TRANSFER,
    FUNDS, FUNDS_TRANSFER, RECEIPT, PAYMENT, CLOSE, BACKUP, CHART, TAX, PAYROLL, ASSET, BANK, BRANCH, QUOTE }

enum class DemoRole(val title: String, private val allowed: Set<BusinessAction>) {
    OWNER("المالك", BusinessAction.entries.toSet()),
    CASHIER("الكاشير", setOf(BusinessAction.SALE, BusinessAction.RECEIPT)),
    PURCHASER("مسؤول المشتريات", setOf(BusinessAction.PURCHASE)),
    STOCKKEEPER("أمين المخزن", setOf(BusinessAction.PRODUCT, BusinessAction.COUNT, BusinessAction.STOCK_TRANSFER)),
    ACCOUNTANT("المحاسب", setOf(BusinessAction.CONTACT, BusinessAction.PURCHASE, BusinessAction.RETURN,
        BusinessAction.CANCEL, BusinessAction.FUNDS, BusinessAction.FUNDS_TRANSFER, BusinessAction.RECEIPT,
        BusinessAction.PAYMENT, BusinessAction.CHART, BusinessAction.TAX, BusinessAction.PAYROLL, BusinessAction.ASSET, BusinessAction.BANK)),
    OBSERVER("مراجع — قراءة فقط", emptySet());

    fun allows(action: BusinessAction): Boolean = action in allowed
}

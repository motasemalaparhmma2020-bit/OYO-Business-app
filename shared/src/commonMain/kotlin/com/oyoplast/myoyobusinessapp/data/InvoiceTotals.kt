package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.model.Money

/**
 * OYO-TAX-02: one arithmetic for an invoice, so the amount a screen shows before saving is
 * exactly the amount that gets posted (inclusive and exclusive VAT, with or without a discount).
 *
 * [subtotal]  sum of the lines before the discount
 * [discount]  the discount applied (0 when none)
 * [net]       subtotal − discount, before tax
 * [tax]       VAT part (inside [total] when inclusive, on top of [net] when exclusive)
 * [total]     what the customer is billed / the supplier is paid
 * [netOfTax]  revenue (sale) or cost (purchase) excluding tax
 */
data class InvoiceTotals(
    val subtotal: Money,
    val discount: Money,
    val net: Money,
    val tax: Money,
    val total: Money,
    val netOfTax: Money
)

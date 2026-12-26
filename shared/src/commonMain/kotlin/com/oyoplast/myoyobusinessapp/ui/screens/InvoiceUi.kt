package com.oyoplast.myoyobusinessapp.ui.screens

// OYO-LEAN-02: النسختان الوحيدتان لتحويل المبالغ والكميات إلى نص — بقية الملفات تستدعيهما.

/** Whole rials with thousands separators, no currency suffix: 86000 → "86,000". */
internal fun moneyText(minor: Long): String = minor.rials().substringBefore(" ")

/** 3.0 → "3" · 1.5 → "1.5". */
internal fun quantityText(quantity: Double): String =
    if (quantity % 1.0 == 0.0) quantity.toLong().toString() else quantity.toString()

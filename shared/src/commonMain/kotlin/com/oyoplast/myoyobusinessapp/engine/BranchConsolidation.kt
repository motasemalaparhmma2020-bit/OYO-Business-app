package com.oyoplast.myoyobusinessapp.engine

import com.oyoplast.myoyobusinessapp.model.Money

/**
 * OYO-BRANCH-03 (B12 step 3): the balance between branches that cancels out on consolidation.
 *
 * Every inter-branch transfer posts the same amount to 126 (due from a branch) and 226 (due to a
 * branch). Group statements remove it from both sides, so moving money between branches never
 * changes the size of the group.
 */
fun LedgerReadView.interBranchElimination(): Money {
    val accounts = getAccounts().associateBy { it.id }
    val receivable = accounts[AccountingEngine.ACC_BRANCH_RECEIVABLE]?.balance ?: 0L
    val payable = accounts[AccountingEngine.ACC_BRANCH_PAYABLE]?.balance ?: 0L
    return minOf(receivable, payable).coerceAtLeast(0L)
}

package com.oyoplast.myoyobusinessapp.engine

import com.oyoplast.myoyobusinessapp.model.Account
import com.oyoplast.myoyobusinessapp.model.Money

/**
 * OYO-CHART-01: read-only hierarchy over the ledger accounts.
 *
 * Posting accounts keep their original codes (101..532) so every historical journal line
 * still resolves; hierarchy lives here as parent links, and group rows (G*) are display only.
 */
data class ChartAccount(
    val code: String,
    val name: String,
    val type: Account.AccountType,
    val parent: String?,
    val postable: Boolean,
)

object OyoChart {
    private val groups = listOf(
        ChartAccount("G1", "الأصول", Account.AccountType.ASSET, null, false),
        ChartAccount("G11", "النقدية وما يعادلها", Account.AccountType.ASSET, "G1", false),
        ChartAccount("G12", "المدينون والمخزون", Account.AccountType.ASSET, "G1", false),
        ChartAccount("G2", "الالتزامات", Account.AccountType.LIABILITY, null, false),
        ChartAccount("G21", "الالتزامات المتداولة", Account.AccountType.LIABILITY, "G2", false),
        ChartAccount("G3", "حقوق الملكية", Account.AccountType.EQUITY, null, false),
        ChartAccount("G4", "الإيرادات", Account.AccountType.REVENUE, null, false),
        ChartAccount("G5", "المصروفات", Account.AccountType.EXPENSE, null, false),
        ChartAccount("G51", "تكلفة المبيعات", Account.AccountType.EXPENSE, "G5", false),
        ChartAccount("G52", "المصروفات التشغيلية", Account.AccountType.EXPENSE, "G5", false),
    )

    /** Parent of every postable account. Codes are never renamed; only their place is described. */
    private val parents = mapOf(
        "101" to "G11", "104" to "G11", "105" to "G11", "106" to "G11", "107" to "G11",
        "103" to "G12", "102" to "G12", "124" to "G12", "125" to "G12", "126" to "G12", "149" to "G12", "150" to "G12",
        "201" to "G21", "214" to "G21", "215" to "G21", "226" to "G21", "218" to "G21", "219" to "G21",
        "301" to "G3", "302" to "G3", "303" to "G3",
        "401" to "G4", "402" to "G4", "403" to "G4", "405" to "G4",
        "501" to "G51",
        "502" to "G52", "521" to "G52", "522" to "G52", "523" to "G52", "524" to "G52",
        "525" to "G52", "526" to "G52", "527" to "G52", "528" to "G52", "529" to "G52",
        "530" to "G52", "531" to "G52",
        "503" to "G5",
    )

    /** Selectable expense categories (502 stays the default "other" bucket used by legacy entries). */
    val expenseCategories: List<ChartAccount> = listOf(
        ChartAccount("521", "إيجارات", Account.AccountType.EXPENSE, "G52", true),
        ChartAccount("522", "رواتب وأجور", Account.AccountType.EXPENSE, "G52", true),
        ChartAccount("523", "كهرباء وماء", Account.AccountType.EXPENSE, "G52", true),
        ChartAccount("524", "نقل ومواصلات", Account.AccountType.EXPENSE, "G52", true),
        ChartAccount("525", "اتصالات وإنترنت", Account.AccountType.EXPENSE, "G52", true),
        ChartAccount("526", "صيانة وإصلاحات", Account.AccountType.EXPENSE, "G52", true),
        ChartAccount("527", "قرطاسية ومطبوعات", Account.AccountType.EXPENSE, "G52", true),
        ChartAccount("528", "دعاية وإعلان", Account.AccountType.EXPENSE, "G52", true),
        ChartAccount("529", "إهلاك", Account.AccountType.EXPENSE, "G52", true),
        ChartAccount("530", "أتعاب ورسوم مهنية", Account.AccountType.EXPENSE, "G52", true),
        ChartAccount("531", "عمولات وخدمات بنكية", Account.AccountType.EXPENSE, "G52", true),
    )

    /** Every posting account from the engine plus the display groups. */
    fun all(custom: List<ChartAccount> = emptyList()): List<ChartAccount> =
        groups + AccountingEngine.defaultAccounts().map { account ->
            ChartAccount(account.id, account.name, account.type, parents[account.id], true)
        } + custom

    /** Ledger accounts for the engine: the built-in ones plus the accountant's own sub-accounts. */
    fun engineAccounts(custom: List<ChartAccount> = emptyList()): List<Account> =
        AccountingEngine.defaultAccounts() + custom.map { Account(it.code, it.name, it.type, 0L) }

    /** A custom code is valid only when it is new and sits under an existing group of the same type. */
    fun validCustom(custom: List<ChartAccount>, code: String, name: String, type: Account.AccountType, parent: String): Boolean {
        val key = code.trim()
        val title = name.trim()
        if (!Regex("[0-9]{3,6}").matches(key) || title.isEmpty() || title.length > 60) return false
        val existing = all(custom)
        if (existing.any { it.code == key }) return false
        val group = existing.firstOrNull { it.code == parent && !it.postable } ?: return false
        return group.type == type
    }

    /** Depth-first order (group then its children) with the indentation level of each row. */
    fun ordered(custom: List<ChartAccount> = emptyList()): List<Pair<ChartAccount, Int>> {
        val all = all(custom)
        val byParent = all.groupBy { it.parent }
        val out = ArrayList<Pair<ChartAccount, Int>>()
        fun walk(node: ChartAccount, depth: Int) {
            out += node to depth
            byParent[node.code].orEmpty().sortedBy { it.code }.forEach { walk(it, depth + 1) }
        }
        all.filter { it.parent == null }.forEach { walk(it, 0) }
        return out
    }

    /** Own balance for posting accounts, and the sum of all descendants for groups. */
    fun rollup(balances: Map<String, Money>, custom: List<ChartAccount> = emptyList()): Map<String, Money> {
        val all = all(custom)
        val byParent = all.groupBy { it.parent }
        val result = LinkedHashMap<String, Money>()
        fun walk(node: ChartAccount): Money {
            var total = if (node.postable) balances[node.code] ?: 0L else 0L
            byParent[node.code].orEmpty().forEach { child ->
                total = try { checkedAdd(total, walk(child)) } catch (_: ArithmeticException) { Long.MAX_VALUE }
            }
            result[node.code] = total
            return total
        }
        all.filter { it.parent == null }.forEach { walk(it) }
        return result
    }

    /** A category code is accepted only when it is one of the operating expense accounts. */
    fun expenseAccount(code: String?): String? {
        val key = code?.trim().orEmpty()
        return expenseCategories.firstOrNull { it.code == key }?.code
    }
}

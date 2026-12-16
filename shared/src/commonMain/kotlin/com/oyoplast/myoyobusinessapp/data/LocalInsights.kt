package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.engine.periodIncome
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.toFormattedMoney
import kotlin.time.Clock

/** Offline intent classification and deterministic accounting answers. No network calls, tool execution or mutations. */
object LocalInsights {
    private fun normalize(s: String) = s.trim().lowercase().map {
        when (it) {
            'أ','إ','آ' -> 'ا'
            in '٠'..'٩' -> '0' + (it - '٠')
            else -> it
        }
    }.joinToString("")

    fun personal(repo: PersonalRepository, query: String): String {
        val q = normalize(query)
        val intent = LocalIntent.predict(q)
        val month = repo.month
        val income = repo.monthAmount(month, PersonalKind.INCOME)
        val expense = repo.monthAmount(month, PersonalKind.EXPENSE)
        return when {
            q.isEmpty() -> "اسأل عن الدخل والمصروفات والادخار أو ابحث باسم الدائن"
            intent=="goal" || "ادخار" in q || "هدف" in q -> repo.goals.joinToString("\n") {
                it.name + " • " + repo.money(repo.walletBalance(it.walletId)) + " من " + repo.money(it.target)
            }.ifEmpty { "لم تسجل أهدافًا بعد" }
            intent=="income" || "دخل" in q || "مصروف" in q || "ميزاني" in q ->
                "شهر $month • الدخل ${repo.money(income)} • المصروف ${repo.money(expense)} • الصافي ${repo.money(income-expense)}" +
                    repo.currencyCash.links(repo.currencyCatalog,repo.currency.name).joinToString(""){a->
                        val moves=repo.currencyCash.movements.filter{it.code==a.code && personalDate(it.at).startsWith(month)}
                        val received=moves.filter{it.kind==CurrencyCashKind.INCOME}.fold(0L){n,m->com.oyoplast.myoyobusinessapp.engine.checkedAdd(n,m.amount)}
                        val spent=moves.filter{it.kind==CurrencyCashKind.EXPENSE}.fold(0L){n,m->com.oyoplast.myoyobusinessapp.engine.checkedAdd(n,m.amount)}
                        "\n"+a.code+" • الدخل "+repo.currencyCatalog.nativeMoney(a.code,received)+" • المصروف "+repo.currencyCatalog.nativeMoney(a.code,spent)
                    }
            intent=="wallet" || "رصيد" in q -> "إجمالي محافظ ${repo.currency.name} بما فيها الادخار ${repo.money(repo.totals.cash)}" +
                repo.currencyCash.links(repo.currencyCatalog,repo.currency.name).joinToString(""){"\n"+it.name+" • "+it.balance}
            else -> repo.debts.filter { intent=="debt" || "ديون" in q || q in normalize(it.name) || q in it.phone }
                .take(20).joinToString("\n") { it.name + (if (it.owed) " • عليّ " else " • لي ") + repo.money(repo.debtBalance(it.id)) }
                .ifEmpty { "لم أجد دينًا مطابقًا" }
        }
    }

    @OptIn(kotlin.time.ExperimentalTime::class)
    fun business(repo: BusinessRepository, query: String, now: Long = Clock.System.now().toEpochMilliseconds()): String {
        if (repo.demoRole != DemoRole.OWNER) return "متاح للمالك في الوضع المحلي"
        val q = normalize(query)
        val intent = LocalIntent.predict(q)
        return when {
            q.isEmpty() -> "اسأل عن الربح أو الصندوق أو ابحث باسم العميل أو رقمه أو الصنف"
            intent=="sales" || "مبيعات" in q -> {
                val today = "اليوم" in q
                val start = if (today) now - (now + 10800000L) % 86400000L else 0L
                val sales = repo.invoices.filter { it.timestamp in start..now &&
                    it.status == com.oyoplast.myoyobusinessapp.model.Invoice.InvoiceStatus.COMPLETED &&
                    it.type == com.oyoplast.myoyobusinessapp.model.Invoice.InvoiceType.SALE }
                val total = sales.fold(0L) { sum,invoice ->
                    com.oyoplast.myoyobusinessapp.engine.checkedAdd(sum,invoice.totalAmount)
                }
                (if (today) "مبيعات اليوم" else "مبيعات كل الفترات") + " قبل المرتجعات • " + total.toFormattedMoney()
            }
            "اليوم" in q && (intent=="profit" || "ربح" in q || "ايراد" in q || "ارباح" in q) -> {
                val start = now - (now + 10800000L) % 86400000L
                val r = repo.accountingEngine.periodIncome(start, now)
                "إيراد اليوم بتوقيت اليمن ${r.revenue.toFormattedMoney()} • الصافي ${r.netProfit.toFormattedMoney()}"
            }
            intent=="profit" || "ربح" in q || "ارباح" in q || "خسار" in q -> {
                val r = repo.accountingEngine.financialReport()
                "منذ آخر إقفال • الإيرادات ${r.revenue.toFormattedMoney()} • الصافي ${r.netProfit.toFormattedMoney()}"
            }
            intent=="wallet" || "صندوق" in q || "رصيد" in q -> repo.currencyLinks().joinToString("\n"){it.name+" • "+it.balance}
            else -> {
                val people = repo.contacts.filter { q in normalize(it.name) || q in it.phone }.take(20).map {
                    it.name + (if (it.type == Contact.ContactType.CUSTOMER) " • لنا " else " • علينا ") + it.balance.toFormattedMoney()
                }
                val stock = repo.products.filter { q in normalize(it.name) || it.barcode == q }.take(20).map {
                    it.name + " • " + it.stockQuantity + " " + it.unit
                }
                (people + stock).joinToString("\n").ifEmpty { "لم أجد طرفًا أو صنفًا مطابقًا" }
            }
        }
    }
}

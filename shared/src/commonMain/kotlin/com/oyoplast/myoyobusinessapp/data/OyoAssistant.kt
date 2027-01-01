package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.model.Money
import com.oyoplast.myoyobusinessapp.model.Product

import com.oyoplast.myoyobusinessapp.engine.financialReport
import com.oyoplast.myoyobusinessapp.engine.periodIncome
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.Invoice
import com.oyoplast.myoyobusinessapp.model.toFormattedMoney
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Five local agents over the device's own books. No network call, no data leaves the device. */
enum class AssistantAgent(val title: String, val icon: String, val hint: String) {
    SMART_INPUT("إدخال ذكي", "camera", "صوّر فاتورة أو سندًا أو استورد ملفًا لملء البيانات تلقائيًا"),
    ACCOUNTANT("المحاسب", "receipt", "كشف حساب طرف أو سند أو ربح اليوم"),
    INVENTORY("المخزون", "box", "أصناف ناقصة أو راكدة وقيمة المخزون"),
    SALES("المبيعات", "cart", "مبيعات اليوم والعملاء الآجلون والأكثر بيعًا"),
    ADVISOR("المستشار", "chart", "تحليل الربح والخطة الشهرية والنصائح"),
    SUPPORT("الدعم", "info", "كيف تستخدم أويو وحل المشكلات"),
}

data class AssistantContext(
    val business: BusinessRepository? = null,
    val personal: PersonalRepository? = null,
    val nowMillis: Long = 0L,
    val individual: Boolean = false,
)

data class AssistantReply(val text: String, val suggestions: List<String> = emptyList())

/** Deterministic Arabic-first intent routing; works offline and inside the Wasm web build. */
object OyoAssistant {
    private fun normalize(value: String) = value.trim().lowercase().map {
        when (it) {
            'أ', 'إ', 'آ' -> 'ا'
            'ى' -> 'ي'
            'ة' -> 'ه'
            in '٠'..'٩' -> '0' + (it - '٠')
            else -> it
        }
    }.joinToString("").filterNot { it in setOf('ً', 'ٌ', 'ٍ', 'َ', 'ُ', 'ِ', 'ّ', 'ْ') }

    private fun dayStart(now: Long) = now - (now + 10800000L) % 86400000L
    private fun counts(query: String, vararg words: String) = words.any { normalize(it) in query }

    /** Route explicit questions and cross-agent suggestions without leaving the active book. */
    fun route(current:AssistantAgent, raw:String, ctx:AssistantContext):AssistantAgent {
        val q=normalize(raw)
        return when {
            counts(q,"كيف","مشكله","مساعده","دعم","مزامنه","نسخ احتياطي","ابلاغ","صلاحيات")->AssistantAgent.SUPPORT
            counts(q,"حلل","تحليل","خطه","ميزانيه","ادخار","توفير")->AssistantAgent.ADVISOR
            counts(q,"صوّر","صور","كاميرا","استورد","استيراد","رفع ملف","ادخال ذكي","إدخال ذكي","التقط","قراءه بيانات","قراءة بيانات","نقل بيانات","ملف","excel","csv","pdf")->AssistantAgent.SMART_INPUT
            counts(q,"كشف حساب","سند","ارصده","رصيد","ربح","دين","ديون","مصروفاتي")->AssistantAgent.ACCOUNTANT
            !ctx.individual&&counts(q,"مخزون","اصناف","صنف","باركود","راكد")->AssistantAgent.INVENTORY
            !ctx.individual&&counts(q,"مبيعات","الاكثر بيعا","العملاء الاجلون")->AssistantAgent.SALES
            else->current
        }
    }

    fun suggestions(agent: AssistantAgent, ctx: AssistantContext): List<String> = when (agent) {
        AssistantAgent.SMART_INPUT -> listOf("تصوير فاتورة", "تصوير سند", "استيراد ملفات", "نقل البيانات")
        AssistantAgent.ACCOUNTANT -> if(ctx.individual)listOf("مصروفاتي","رصيدي","ديوني","الادخار") else listOf("ربح اليوم", "كشف حساب أحمد", "أرصدة الصناديق", "السندات رقم 1001")
        AssistantAgent.INVENTORY -> listOf("أصناف ناقصة", "أصناف راكدة", "قيمة المخزون", "صنف أكياس")
        AssistantAgent.SALES -> listOf("مبيعات اليوم", "العملاء الآجلون", "الأكثر بيعًا")
        AssistantAgent.ADVISOR -> if(ctx.individual)listOf("تحليل المصروفات","خطة شهرية","اقتراح ميزانية") else listOf("حلل الربح", "خطة شهرية", "نصائح لتوفير المصروف")
        AssistantAgent.SUPPORT -> listOf("كيف أنسخ بياناتي", "كيف تعمل المزامنة", "كيف أرسل سندًا", "الإبلاغ عن مشكلة")
    }

    fun greet(agent: AssistantAgent, ctx: AssistantContext): AssistantReply {
        if (agent == AssistantAgent.SMART_INPUT) {
            return AssistantReply(
                "الإدخال الذكي يملأ النماذج من مستنداتك ويتركها قابلة للتعديل قبل الاعتماد.\n" +
                    "• صوّر فاتورة أو سندًا من زر الكاميرا بالأسفل.\n" +
                    "• استورد Excel/CSV لقراءة الجداول مباشرة.\n" +
                    "المرحلة الحالية: إرفاق المستندات محليًا — استخراج الحقول (قراءة عربية) يُفعَّل تدريجيًا.",
                suggestions(agent, ctx),
            )
        }
        val who = when {
            ctx.individual && ctx.personal != null -> "الدفتر الشخصي"
            ctx.business != null -> "دفتر النشاط"
            ctx.personal != null -> "الدفتر الشخصي"
            else -> "دون دفتر مفتوح"
        }
        return AssistantReply(
            "أنا وكيل ${agent.title} في مساعد أويو، أعمل على $who داخل جهازك دون إنترنت. " + agent.hint + ".",
            suggestions(agent, ctx),
        )
    }

    @OptIn(ExperimentalTime::class)
    fun ask(agent: AssistantAgent, raw: String, ctx: AssistantContext): AssistantReply {
        val q = normalize(raw)
        if (q.isEmpty()) return greet(agent, ctx)
        val now = if (ctx.nowMillis > 0) ctx.nowMillis else Clock.System.now().toEpochMilliseconds()
        return try {
            when (agent) {
                AssistantAgent.SMART_INPUT -> smartInput(q, ctx)
                AssistantAgent.ACCOUNTANT -> accountant(q, ctx, now)
                AssistantAgent.INVENTORY -> inventory(q, ctx)
                AssistantAgent.SALES -> sales(q, ctx, now)
                AssistantAgent.ADVISOR -> advisor(q, ctx, now)
                AssistantAgent.SUPPORT -> support(q)
            }
        } catch (_: Exception) {
            AssistantReply("تعذر حساب الإجابة ضمن حدود القيم المالية. راجع البيانات أو جرّب سؤالًا آخر.",
                suggestions(agent, ctx))
        }
    }

    /** Smart entry: fills forms from a photographed voucher/invoice or an imported file, never replaces them. */
    private fun smartInput(q: String, ctx: AssistantContext): AssistantReply {
        if (counts(q, "استورد", "استيراد", "نقل بيانات", "ملف", "excel", "csv", "pdf", "اكسل")) {
            return AssistantReply(
                "استيراد الملفات: ارفع Excel أو CSV أو PDF من زر المرفقات بالأسفل. تُقرأ الجداول (Excel/CSV) مباشرة دون تحويلها لصور، وهذا أسرع وأدق من التصوير.\n" +
                    "المرحلة الحالية: إرفاق الملف محليًا للمعالجة — الاستخراج الفعلي للحقول يُفعَّل في المراحل القادمة دون استبدال النماذج الحالية.",
                listOf("تصوير فاتورة", "استيراد ملفات", "نقل البيانات"),
            )
        }
        if (counts(q, "سند", "قبض", "صرف")) {
            return AssistantReply(
                "تصوير السند: التقط صورة السند من زر الكاميرا، ثم راجع المبلغ والطرف والصندوق قبل الاعتماد. تبقى كل الحقول قابلة للتعديل.",
                listOf("تصوير سند", "تصوير فاتورة", "استيراد ملفات"),
            )
        }
        if (counts(q, "فاتوره", "فاتورة", "شراء", "مشتريات", "بيع")) {
            return AssistantReply(
                "تصوير الفاتورة: التقط صورة الفاتورة الورقية من زر الكاميرا. سيملأ الوكيل المورد/العميل والأصناف والكميات والأسعار والإجمالي لمراجعتها ثم الاعتماد.",
                listOf("تصوير فاتورة", "تصوير سند", "استيراد ملفات"),
            )
        }
        return AssistantReply(
            "الإدخال الذكي يملأ النماذج من مستنداتك ويتركها قابلة للتعديل قبل الاعتماد.\n" +
                "• صوّر فاتورة أو سندًا من زر الكاميرا بالأسفل.\n" +
                "• استورد Excel/CSV لقراءة الجداول مباشرة.\n" +
                "المرحلة الحالية: إرفاق المستندات محليًا — استخراج الحقول (قراءة عربية) يُفعَّل تدريجيًا.",
            listOf("تصوير فاتورة", "تصوير سند", "استيراد ملفات", "نقل البيانات"),
        )
    }

    private fun accountant(q: String, ctx: AssistantContext, now: Long): AssistantReply {
        val business = ctx.business
        val personal = ctx.personal
        if (ctx.individual && personal != null) personalAnswer(q, personal)?.let { return it }
        if (business != null) {
            val contact = business.contacts.find { normalize(it.name) in q || (it.phone.length >= 5 && it.phone in q) }
            if (contact != null) {
                val invoices = business.invoices.filter { it.contactId == contact.id }
                val vouchers = business.vouchers.filter { it.contactId == contact.id }
                val type = if (contact.type == Contact.ContactType.CUSTOMER) "عميل (له علينا أو علينا له)" else "مورد"
                val last = (invoices.map { it.id + " " + it.totalAmount.toFormattedMoney() } +
                    vouchers.map { it.id + " " + it.amount.toFormattedMoney() }).takeLast(5)
                return AssistantReply(
                    "كشف ${contact.name} ($type • ${contact.phone.ifBlank { "بلا رقم" }})\n" +
                        "الرصيد: ${contact.balance.toFormattedMoney()}\n" +
                        "فواتير: ${invoices.size} • سندات: ${vouchers.size}\n" +
                        (if (last.isEmpty()) "لا حركات بعد." else "آخر الحركات:\n" + last.joinToString("\n")),
                    listOf("مبيعات اليوم", "أرصدة الصناديق", "خطة شهرية"),
                )
            }
            val digits = q.filter { it.isDigit() }
            if (digits.isNotEmpty()) {
                val invoice = business.invoices.find { normalize(it.id).contains(digits) }
                if (invoice != null) return AssistantReply(
                    "الفاتورة ${invoice.id} • ${invoice.type.name} • ${invoice.status.name}\n" +
                        "الطرف: ${invoice.contactName ?: "عميل نقدي"}\n" +
                        "الإجمالي: ${invoice.totalAmount.toFormattedMoney()} • المدفوع: ${invoice.paidAmount.toFormattedMoney()} • الخصم: ${invoice.discount.toFormattedMoney()}\n" +
                        invoice.items.joinToString("\n") { "• ${it.productName} × ${it.quantity} = ${it.total.toFormattedMoney()}" },
                    listOf("أرصدة الصناديق", "ربح اليوم"),
                )
                val voucher = business.vouchers.find { normalize(it.id).contains(digits) }
                if (voucher != null) return AssistantReply(
                    "السند ${voucher.id} • ${voucher.type.name}\nالطرف: ${voucher.contactName ?: "غير محدد"}\nالمبلغ: ${voucher.amount.toFormattedMoney()}\n${voucher.notes}",
                    listOf("أرصدة الصناديق"),
                )
            }
            if (counts(q, "ربح", "خساره", "ارباح", "نتيجه")) {
                val start = if (counts(q, "اليوم")) dayStart(now) else 0L
                val revenue: Long
                val netProfit: Long
                if (start > 0) {
                    val report = business.accountingEngine.periodIncome(start, now)
                    revenue = report.revenue; netProfit = report.netProfit
                } else {
                    val report = business.accountingEngine.financialReport()
                    revenue = report.revenue; netProfit = report.netProfit
                }
                val label = if (start > 0) "اليوم" else "منذ آخر إقفال"
                val advice = if (netProfit < 0) "تنبيه: النتيجة خسارة. راجع المصروفات والمرتجعات." else "استمر — النتيجة موجبة."
                return AssistantReply(
                    "النتيجة $label\nالإيرادات: ${revenue.toFormattedMoney()}\nالصافي: ${netProfit.toFormattedMoney()}\n$advice",
                    listOf("مبيعات اليوم", "أصناف راكدة", "خطة شهرية"),
                )
            }
            if (counts(q, "صندوق", "صناديق", "رصيد", "ارصده", "محفظه", "محافظ", "بنك", "بنوك", "نقد", "نقود")) {
                val funds = BusinessRepository.FundsAccount.entries.joinToString("\n") {
                    it.title + ": " + business.fundsBalance(it).toFormattedMoney()
                }
                val currencies = business.currencyLinks().joinToString("\n") { it.name + ": " + it.balance }
                return AssistantReply("أرصدة الحسابات:\n$funds\n$currencies", listOf("ربح اليوم", "كشف حساب أحمد"))
            }
            if (counts(q, "متاخر", "مديون", "مستحق")) {
                val rows = business.contacts.filter { it.balance != 0L }
                    .sortedByDescending { kotlin.math.abs(it.balance) }.take(10)
                return AssistantReply(
                    if (rows.isEmpty()) "لا توجد أرصدة مستحقة على الأطراف."
                    else "الأرصدة المستحقة:\n" + rows.joinToString("\n") {
                        it.name + " • " + it.balance.toFormattedMoney() + (if (it.type == Contact.ContactType.CUSTOMER) " لنا" else " علينا")
                    },
                    listOf("مبيعات اليوم", "خطة شهرية"),
                )
            }
        }
        if (personal != null) personalAnswer(q, personal)?.let { return it }
        return AssistantReply("لم أجد طرفًا أو مستندًا مطابقًا. جرّب اسمًا أو رقم هاتف أو رقم سند.",
            suggestions(AssistantAgent.ACCOUNTANT, ctx))
    }

    private fun personalAnswer(q: String, personal: PersonalRepository): AssistantReply? {
        val debt = personal.debts.find { normalize(it.name) in q || (it.phone.length >= 5 && it.phone in q) }
        if (debt != null) return AssistantReply(
            "الدين ${debt.name} • ${if (debt.owed) "عليّ" else "لي"}\n" +
                "المتبقي: ${personal.money(personal.debtBalance(debt.id))}\n" +
                "الأصل: ${personal.money(personal.debtOriginal(debt.id))}\n" +
                (if (debt.dueDate.isBlank()) "بلا تاريخ استحقاق." else "الاستحقاق: ${debt.dueDate}"),
            listOf("مصروفاتي", "رصيدي", "الادخار"),
        )
        if (counts(q, "ربح", "خساره", "صافي", "دخل", "مصروف")) return AssistantReply(
            LocalInsights.personal(personal, "مصروفاتي"), listOf("الادخار", "ديوني", "خطة شهرية"))
        if (counts(q, "رصيد", "محفظه", "نقد")) return AssistantReply(
            "إجمالي النقد: ${personal.money(personal.totals.cash)}\n" +
                personal.wallets.joinToString("\n") { it.name + ": " + personal.money(personal.walletBalance(it.id)) },
            listOf("مصروفاتي", "الادخار"),
        )
        if (counts(q, "دين", "ديون")) return AssistantReply(
            "عليّ: ${personal.money(personal.totals.owed)} • لي: ${personal.money(personal.totals.receivable)}",
            listOf("مصروفاتي", "الادخار"),
        )
        if (counts(q, "ادخار", "هدف")) return AssistantReply(
            LocalInsights.personal(personal, "الادخار"), listOf("مصروفاتي", "رصيدي"))
        return null
    }

    private fun inventory(q: String, ctx: AssistantContext): AssistantReply {
        val business = ctx.business
            ?: return AssistantReply("المخزون متاح داخل حساب النشاط التجاري.", listOf("كيف أفتح حساب النشاط"))
        if (counts(q, "قيمه", "تكلفه")) return AssistantReply(
            "قيمة المخزون بالتكلفة: ${business.products.sumOf { it.inventoryValue }.toFormattedMoney()}\n" +
                "عدد الأصناف: ${business.products.size}",
            listOf("أصناف ناقصة", "أصناف راكدة"),
        )
        val movedRecently = business.invoices.flatMap { it.items }.map { it.productId }.toSet()
        if (counts(q, "راكد", "راكده", "بطيء", "بطيئه")) {
            val stagnant = business.products.filter { it.id !in movedRecently }
            return AssistantReply(
                if (stagnant.isEmpty()) "كل الأصناف تحرّكت في الفواتير الأخيرة."
                else "أصناف راكدة (بلا حركة في الفواتير):\n" + stagnant.take(15).joinToString("\n") {
                    "• " + it.name + " • " + it.stockQuantity + " " + it.unit + " • " + it.sellPrice.toFormattedMoney()
                },
                listOf("أصناف ناقصة", "قيمة المخزون"),
            )
        }
        if (counts(q, "ناقص", "ناقصه", "نفد", "منتهي", "منتهيه", "قليل", "حد التنبيه")) {
            val low = business.products.filter { it.stockQuantity <= it.minimumStock || it.stockQuantity <= 0.0 }
            return AssistantReply(
                if (low.isEmpty()) "لا توجد أصناف عند حد التنبيه أو نافدة."
                else "أصناف تحتاج شراء:\n" + low.take(15).joinToString("\n") {
                    "• " + it.name + " • المتاح " + it.stockQuantity + " " + it.unit + " • حد التنبيه " + it.minimumStock
                },
                listOf("أصناف راكدة", "قيمة المخزون"),
            )
        }
        val product = business.products.find { normalize(it.name) in q || (it.barcode.isNotBlank() && it.barcode in q) }
        if (product != null) return AssistantReply(
            "${product.name} • ${product.category}\nالمتاح: ${product.stockQuantity} ${product.unit}\n" +
                "الشراء: ${product.buyPrice.toFormattedMoney()} • التجزئة: ${product.sellPrice.toFormattedMoney()}\n" +
                "الجملة: ${product.wholesalePrice.toFormattedMoney()} • نصف الجملة: ${product.semiWholesalePrice.toFormattedMoney()}\n" +
                "الباركود: ${product.barcode.ifBlank { "بلا باركود" }} • حد التنبيه: ${product.minimumStock}",
            listOf("أصناف ناقصة", "قيمة المخزون"),
        )
        return AssistantReply("اسألني عن صنف بالاسم أو الباركود، أو عن الناقص والراكد وقيمة المخزون.",
            suggestions(AssistantAgent.INVENTORY, ctx))
    }

    private fun sales(q: String, ctx: AssistantContext, now: Long): AssistantReply {
        val business = ctx.business
            ?: return AssistantReply("المبيعات متاحة داخل حساب النشاط التجاري.", listOf("كيف أفتح حساب النشاط"))
        // Best sellers first: "الأكثر بيعًا" contains "بيع" and would otherwise be
        // swallowed by the today branch.
        if (counts(q, "افضل", "اكثر", "الاعلي")) {
            val counts = mutableMapOf<String, Double>()
            for (invoice in business.invoices.filter {
                it.type == Invoice.InvoiceType.SALE && it.status == Invoice.InvoiceStatus.COMPLETED
            }) {
                for (item in invoice.items) counts[item.productName] = (counts[item.productName] ?: 0.0) + item.quantity
            }
            val top = counts.entries.sortedByDescending { it.value }.take(10)
            return AssistantReply(
                if (top.isEmpty()) "لا توجد مبيعات بعد."
                else "الأكثر بيعًا:\n" + top.joinToString("\n") { "• " + it.key + " • " + it.value },
                listOf("مبيعات اليوم", "أصناف راكدة"),
            )
        }
        if (counts(q, "اليوم", "مبيعات", "بيع")) {
            val start = dayStart(now)
            val today = business.invoices.filter { it.timestamp in start..now && it.status == Invoice.InvoiceStatus.COMPLETED }
            val sales = today.filter { it.type == Invoice.InvoiceType.SALE }
            val returns = today.filter { it.type == Invoice.InvoiceType.SALE_RETURN }
            val total = sales.fold(0L) { sum, invoice -> sum + invoice.totalAmount }
            val ret = returns.fold(0L) { sum, invoice -> sum + invoice.totalAmount }
            return AssistantReply(
                "مبيعات اليوم: ${sales.size} فاتورة • ${total.toFormattedMoney()}\n" +
                    "المرتجعات: ${returns.size} • ${ret.toFormattedMoney()}\n" +
                    "الصافي: ${(total - ret).toFormattedMoney()}",
                listOf("العملاء الآجلون", "الأكثر بيعًا", "ربح اليوم"),
            )
        }
        if (counts(q, "اجل", "عملاء", "مديونين")) {
            val rows = business.contacts.filter { it.type == Contact.ContactType.CUSTOMER && it.balance > 0 }
                .sortedByDescending { it.balance }
            return AssistantReply(
                if (rows.isEmpty()) "لا توجد مبيعات آجلة مفتوحة."
                else "عملاء عليهم أرصدة:\n" + rows.take(15).joinToString("\n") { "• " + it.name + " • " + it.balance.toFormattedMoney() },
                listOf("مبيعات اليوم", "خطة شهرية"),
            )
        }
        return AssistantReply("اسألني عن مبيعات اليوم أو العملاء الآجلين أو الأكثر بيعًا.",
            suggestions(AssistantAgent.SALES, ctx))
    }

    private fun advisor(q: String, ctx: AssistantContext, now: Long): AssistantReply {
        val business = ctx.business
        val personal = ctx.personal
        if (counts(q, "خطه", "خطة", "شهري", "اسبوعي", "سنوي")) {
            val base = business?.accountingEngine?.financialReport()?.netProfit
                ?: personal?.let { it.monthAmount(it.month, PersonalKind.INCOME) - it.monthAmount(it.month, PersonalKind.EXPENSE) }
                ?: 0L
            return AssistantReply(
                "خطة مقترحة (بناءً على الصافي الحالي):\n" +
                    "• أسبوعيًا: راجع المصروفات وسدّد أقرب استحقاق دين.\n" +
                    "• شهريًا: خصص 50% تشغيلًا، 30% التزامات، 20% ادخارًا — واحتفظ بأي فائض احتياطيًا.\n" +
                    "• سنويًا: راجع الأصناف الراكدة والأسعار وحوّل الادخار إلى هدف محدد.\n" +
                    "الصافي الحالي: ${if (business != null) base.toFormattedMoney() else personal?.money(base) ?: "0"}",
                listOf("حلل الربح", "أصناف راكدة", "اقتراح ميزانية"),
            )
        }
        if (counts(q, "ميزانيه", "اقترح", "توفير", "مصروف")) {
            val lines = mutableListOf<String>()
            if (personal != null) {
                val income = personal.monthAmount(personal.month, PersonalKind.INCOME)
                val expense = personal.monthAmount(personal.month, PersonalKind.EXPENSE)
                lines += "الدخل: ${personal.money(income)} • المصروف: ${personal.money(expense)}"
                if (income > 0) lines += "نسبة المصروف: ${(expense * 100 / income)}% من الدخل."
                val over = personal.budgets.filter { b -> personal.monthAmount(b.month, PersonalKind.EXPENSE, b.category) > b.limit }
                if (over.isNotEmpty()) lines += "تجاوزت: " + over.joinToString("، ") { it.category }
                personal.debts.filter { it.dueDate.isNotBlank() && it.dueDate < personal.today && personal.debtBalance(it.id) > 0 }
                    .take(5).forEach { lines += "دين متأخر: ${it.name} ${personal.money(personal.debtBalance(it.id))} استحقاق ${it.dueDate}" }
            }
            if (business != null) {
                val report = business.accountingEngine.financialReport()
                lines += "الإيرادات: ${report.revenue.toFormattedMoney()} • الصافي: ${report.netProfit.toFormattedMoney()}"
                if (report.revenue > 0) lines += "هامش الصافي: ${(report.netProfit * 100 / report.revenue)}%."
            }
            if (lines.isEmpty()) lines += "افتح دفتر النشاط أو الدفتر الشخصي لأحسب لك تحليلًا."
            return AssistantReply(lines.joinToString("\n"), listOf("خطة شهرية", "أصناف ناقصة"))
        }
        if (counts(q, "ربح", "حلل", "تحليل", "خساره")) {
            if (business != null) {
                val report = business.accountingEngine.financialReport()
                val verdict = when {
                    report.netProfit < 0 -> "النتيجة خسارة الآن: أوقف المصروفات غير الضرورية وراجع المرتجعات والأسعار."
                    report.revenue > 0 && report.netProfit * 100 / report.revenue < 10 -> "الهامش منخفض (أقل من 10%): ارفع الأسعار قليلًا أو قلّل تكلفة الشراء."
                    else -> "الأداء جيد: استمر وراجع المخزون الراكد لتحسين السيولة."
                }
                return AssistantReply(
                    "الإيرادات: ${report.revenue.toFormattedMoney()}\nالصافي: ${report.netProfit.toFormattedMoney()}\n$verdict",
                    listOf("خطة شهرية", "الأكثر بيعًا", "أصناف راكدة"),
                )
            }
            if (personal != null) return AssistantReply(
                "الصافي هذا الشهر: " + personal.money(personal.monthAmount(personal.month, PersonalKind.INCOME) -
                    personal.monthAmount(personal.month, PersonalKind.EXPENSE)) +
                    "\nحافظ على نسبة ادخار لا تقل عن 10% من الدخل.",
                listOf("خطة شهرية", "الادخار"),
            )
        }
        return AssistantReply("أطلب تحليل ربح أو خطة شهرية أو اقتراح ميزانية.",
            suggestions(AssistantAgent.ADVISOR, ctx))
    }

    private fun support(q: String): AssistantReply {
        if (counts(q, "فرع", "فروع", "تحويل بين")) return AssistantReply(
            "الفروع: المزيد ← الخدمات ← الفروع. اضغط «إضافة فرع» واكتب اسمه. للتحويل بين فرعين اضغط «تحويل بين فرعين» واختر المُرسِل والمُستقبِل والمبلغ (يُسجَّل على 126/226 ويُلغى تلقائيًا في القوائم الموحّدة). عند تعدد المخازن يظهر صف «المخزن» في شاشة البيع لاختيار مخزن البيع.",
            listOf("كيف أضيف صنفًا", "كيف أبيع صنفًا", "كيف أعمل مرتجعًا"))
        if (counts(q, "قيد", "فواتير", "فاتوره", "بيع", "شراء", "اشتري")) return AssistantReply(
            "البيع: تبويب نقطة البيع ← أضف الأصناف للسلة ← اختر (نقدي/آجل) وطريقة الدفع ← اختر مركز التكلفة أو المخزن إن أردت ← «إتمام البيع». الشراء: المخزون ← «شراء» ← اختر المورد والأصناف والكمية والسعر والمدفوع ← حفظ. الفاتورة الآجلة تزيد رصيد العميل/المورد تلقائيًا، والنقدية تخصم من الصندوق المختار.",
            listOf("كيف أعمل مرتجعًا", "كيف ألغي فاتورة", "كيف أضيف صنفًا"))
        if (counts(q, "مرتجع", "ارجاع", "استرجاع")) return AssistantReply(
            "المرتجعات: التقارير ← «الفواتير والمرتجعات» ← ابحث عن الفاتورة ← «إرجاع المتبقي» (كامل) أو «مرتجع جزئي» بكمية محددة. المرتجع يعيد البضاعة لنفس مخزن الفاتورة، ويردّ النقدية إن كانت مدفوعة، أو يخفض دين العميل إن كان آجلًا. للفاتورة المسدَّدة يُردّ المبلغ من الخزينة التي استلمته.",
            listOf("كيف ألغي فاتورة", "كيف أبيع صنفًا", "كيف أضيف صنفًا"))
        if (counts(q, "الغاء", "الغي", "ملغا", "ملغاة")) return AssistantReply(
            "الإلغاء: التقارير ← الفواتير والمرتجعات ← زر «إلغاء الفاتورة» واكتب السبب. يُعكس القيد بالكامل ويعود المخزون والرصيد كما قبل الفاتورة، وتبقى الفاتورة في السجل بحالة «ملغاة». لا يمكن الإلغاء إذا كان لها مرتجع أو سند سداد أو الفترة مقفلة.",
            listOf("كيف أبيع صنفًا", "كيف أعمل مرتجعًا"))
        if (counts(q, "اصل", "اصول", "اهلاك", " depreciation")) return AssistantReply(
            "الأصول الثابتة: المزيد ← الأصول الثابتة ← «إضافة أصل» (الاسم، التكلفة، العمر بالأشهر، القيمة التخريدية) — التكلفة تُدفع من الصندوق. شهريًا اضغط «إهلاك الشهر» لكل أصل، وعند البيع/التلف اضغط «استبعاد» وأدخل المتحصلات (0 إن كان إتلافًا).",
            listOf("كيف أضيف مصروفًا", "كيف أقرأ التقارير"))
        if (counts(q, "شيك", "شيكات", "بنك", "تسويه", "كشف البنك")) return AssistantReply(
            "الشيكات والتسوية: المزيد ← التسوية البنكية. سجّل الشيك (وارد/صادر) برقمه وتاريخه ومبلغه — لا يتحرك المال عند التسجيل. عند التحصيل اضغط «تحصيل»، وللارتجاع «ارتجاع» بسببه. في الأعلى أدخل رصيد كشف البنك ليقارنها بالدفاتر ويعرض الشيكات المعلقة والفرق.",
            listOf("كيف أقرأ التقارير", "كيف أضيف مصروفًا"))
        if (counts(q, "عرض", "عروض", "امر شراء", "اوامر")) return AssistantReply(
            "عروض الأسعار وأوامر الشراء: المزيد ← «عروض الأسعار وأوامر الشراء» ← «جديد»: اختر النوع (عرض سعر للعميل / أمر شراء للمورد) والطرف والصنف والكمية. لا يحرّك مخزونًا ولا مالًا. عند القبول اضغط «قبول وتوليد فاتورة» فيُنشأ القيد مرة واحدة.",
            listOf("كيف أبيع صنفًا", "كيف أضيف صنفًا"))
        if (counts(q, "راتب", "رواتب", "موظف", "موظفين")) return AssistantReply(
            "الرواتب: المزيد ← الرواتب. أضف الموظف (الاسم، الراتب الأساسي، البدلات، الاستقطاعات). في بداية كل شهر اضغط «استحقاق» لتسجيل المستحق (مصروف 522 مقابل التزام 219)، وعند الدفع اضغط «صرف» (ينقص من الصندوق المختار). لا يُقبل استحقاق الشهر نفسه مرتين.",
            listOf("كيف أقرأ التقارير", "كيف أضيف مصروفًا"))
        if (counts(q, "ضريبه", "قيمه مضافه", "vat")) return AssistantReply(
            "الضريبة: المزيد ← الضريبة. أدخل النسبة % واختر «الأسعار شاملة الضريبة» أو «غير شاملة». تُحسب تلقائيًا على كل بيع وشراء جديد، ومرتجعٌ ما يردّ الضريبة بنسبته. الرصيد المستحق يظهر في نفس الشاشة (214 مستحقة − 124 مدخلات).",
            listOf("كيف أبيع صنفًا", "كيف أقرأ التقارير"))
        if (counts(q, "دليل", "شجره", "حسابات", "حساب")) return AssistantReply(
            "دليل الحسابات: المزيد ← دليل الحسابات. تظهر الأصول والالتزامات وحقوق الملكية والإيرادات والمصروفات بأرصدتها. يمكنك «إضافة حساب» فرعي تحت المجموعة المناسبة، أو إعادة تسمية/حذف حساب أضفته أنت (الحسابات الأساسية محمية).",
            listOf("كيف أقرأ التقارير", "كيف أضيف مصروفًا"))
        if (counts(q, "تقرير", "تقارير", "تدفق", "تدفقات", "اعمار", "ديون")) return AssistantReply(
            "التقارير: المزيد ← التقارير التحليلية: اختر الفترة (اليوم/آخر 7/الشهر/الربع/السنة) لعرض قائمة الدخل والمركز المالي والمبيعات حسب الصنف والعميل والمشتريات حسب المورد والمصروفات حسب البند وتنبيهات المخزون. وتجد «التدفقات النقدية» و«أعمار الديون» في نفس التبويب. زر طباعة / PDF وتصدير CSV متاحان.",
            listOf("كيف أعمل مرتجعًا", "كيف أقرأ الأرباح"))
        if (counts(q, "صنف", "اصناف", "منتج", "اضافه")) return AssistantReply(
            "إضافة صنف: تبويب المخزون ← زر الإضافة ← اكتب الاسم وسعر الشراء والبيع والكمية ووحدة القياس والباركود إن وجد، وأضف صورة المنتج (تُقصّ تلقائيًا مربع 800×800). يمكنك تحديد «الحد الأدنى» للتنبيه عند النقص، ثم حفظ.",
            listOf("كيف أبيع صنفًا", "قيمة المخزون", "أصناف ناقصة"))
        if (counts(q, "نسخ", "احتياط", "استعاده")) return AssistantReply(
            "النسخ الاحتياطي: حسابي ← النسخ الاحتياطي والاستعادة. اختر كلمة مرور 12 حرفًا على الأقل، ثم «تجهيز نسخة مشفرة» و«حفظ ملف النسخة». الاستعادة تُقبل في دفتر فارغ فقط. احفظ كلمة المرور خارج الجهاز.",
            listOf("كيف تعمل المزامنة", "مشكلة في المتجر"),
        )
        if (counts(q, "مزامنه", "مزامنة", "انترنت", "اتصال")) return AssistantReply(
            "المزامنة تعمل تلقائيًا دون أي زر تفعيل. اربط هوية Google من حسابي ← حساب أويو مرة واحدة، وبعدها يبدأ الربط والمزامنة تلقائيًا. البيانات تبقى محليًا عند انقطاع الإنترنت وتُعاد المحاولة عند الاتصال. إذا ظهر تعارض فلن تُستبدل البيانات.",
            listOf("كيف أنسخ بياناتي", "مشكلة في المتجر"),
        )
        if(counts(q,"ابلاغ","بلاغ")||(counts(q,"مشكله","خلل")&&!counts(q,"متجر","طلب"))) return AssistantReply(
            "صف المشكلة من زر «الإبلاغ عن مشكلة» أعلى المحادثة. يمكنك مشاركة البلاغ مع جهة الدعم التي تختارها. لا تُرسل كلمات المرور أو البيانات الحساسة.",
            listOf("الإبلاغ عن مشكلة","كيف تعمل المزامنة"))
        if(counts(q,"سند","ارسال","مستفيد")) return AssistantReply(
            "من الخدمات أو زر الإضافة اختر إرسال سند قبض أو صرف أو فاتورة. ابحث برقم هاتف المستلم أو اختره من المفضلة، ثم راجع البيانات وأكد الإرسال. تظهر الموافقة والرفض في الإشعارات.",
            listOf("كيف تعمل المزامنة","الإبلاغ عن مشكلة"))
        if (counts(q, "قفل", "كاشير", "دخول", "صلاحيات", "موظف")) return AssistantReply(
            "للتسليم لموظف: حسابي ← صلاحيات الجهاز ← «ربط جهاز المحل بالمالك». بعد الربط يمكنك القفل والفتح، والأدوار (كاشير/أمين مخزن/محاسب/مراجع) تحدّ ما يمكنه فعله. الأدوار ليست مصادقة قوية — احمِ الجهاز برمز قفل النظام.",
            listOf("كيف تعمل المزامنة", "كيف أنسخ بياناتي"),
        )
        if (counts(q, "متجر", "طلب", "طلب شراء")) return AssistantReply(
            "المتجر: العميل يدخل رقم هاتف المحل على صفحة المتجر، يتصفح المنتجات ويرسل طلبًا. في التطبيق: المخزون ← «متجر المحل» لنشر المنتجات، و«طلبات المتجر» لقبول الطلب أو رفضه، ثم اعتماد الفاتورة والتسليم من دورة البيع.",
            listOf("كيف تعمل المزامنة", "الإبلاغ عن مشكلة"),
        )
        if (counts(q, "نقاط البيع", "بيع", "فاتوره")) return AssistantReply(
            "نقاط البيع: تبويب «البيع» ← أضف الصنف إلى السلة ← «متابعة البيع» ← «متابعة للدفع» ← اختر طريقة الدفع (مدفوع/آجل/جزئي) وحساب الاستلام ← «تأكيد البيع». الفاتورة تُحفظ في السجل وتُخصم من المخزون.",
            listOf("كيف أنسخ بياناتي", "كيف تعمل المزامنة"),
        )
        return AssistantReply(
            "يمكنني شرح: النسخ الاحتياطي، المزامنة، قفل جهاز الكاشير، المتجر وطلباته، ونقاط البيع. اسأل بأي صياغة.",
            suggestions(AssistantAgent.SUPPORT, AssistantContext()),
        )
    }
}


/** OYO-ACT-01: a spoken sale order, ready to preview before anything is posted. */
data class SaleDraft(val productId: String, val productName: String, val quantity: Double, val price: Money, val cash: Boolean, val party: String?) {
    val total: Money get() = (quantity * price).toLong()
}

/** Recognises «سجّل بيع صنف شاي 3 × 200 لعميل أحمد نقدًا». Returns null when the sentence is not an order. */
fun draftSale(q: String, products: List<Product>): SaleDraft? {
    val normal = q.map { ch ->
        val i = "٠١٢٣٤٥٦٧٨٩".indexOf(ch)
        if (i >= 0) ('0' + i) else ch
    }.joinToString("")
    if (!normal.contains("بيع")) return null
    if (!(normal.contains("سجل") || normal.contains("سجّل") || normal.contains("انشئ") || normal.contains("أنشئ"))) return null
    val numbers = Regex("\\d+(\\.\\d+)?").findAll(normal).mapNotNull { it.value.toDoubleOrNull() }.toList()
    if (numbers.size < 2) return null
    val product = products.filter { it.name.isNotBlank() && normal.contains(it.name) }.maxByOrNull { it.name.length } ?: return null
    val party = Regex("لعميل\\s+(\\S+)|للعميل\\s+(\\S+)|لـ\\s*(\\S+)").find(normal)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
    val cash = normal.contains("نقد") || normal.contains("كاش")
    return SaleDraft(product.id, product.name, numbers[0], numbers[1].toLong(), cash, party)
}

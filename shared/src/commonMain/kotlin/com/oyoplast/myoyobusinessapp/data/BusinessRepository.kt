package com.oyoplast.myoyobusinessapp.data

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.engine.checkedSubtract
import com.oyoplast.myoyobusinessapp.engine.auditBusiness
import com.oyoplast.myoyobusinessapp.engine.AuditSeverity
import com.oyoplast.myoyobusinessapp.engine.ChartAccount
import com.oyoplast.myoyobusinessapp.engine.OyoChart
import com.oyoplast.myoyobusinessapp.engine.SettlementAllocation
import com.oyoplast.myoyobusinessapp.engine.SettlementLine
import kotlin.time.Clock
import kotlin.math.roundToLong
import kotlin.math.abs
import com.oyoplast.myoyobusinessapp.model.*

@OptIn(kotlin.time.ExperimentalTime::class)
class BusinessRepository(private val storage: BusinessStore? = null,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() }) {
    internal val hasDurableStore get() = storage != null

    internal fun postConnectInvoice(doc: ConnectPosting, party: Contact): Boolean {
        if (demoRole != DemoRole.OWNER || !hasDurableStore || !doc.invoice || doc.personal ||
            doc.contact(this) != party || invoices.any { it.id == doc.id }) return false
        val items = doc.items(this) ?: return false
        return if (doc.kind == "sale") transact(BusinessAction.SALE) {
            processSaleInternal(party.id, party.name, items, 0, 0, FundsAccount.CASH, doc.id)
        } else transact(BusinessAction.PURCHASE) {
            processPurchaseInternal(party.id, party.name, items, 0, FundsAccount.CASH, doc.id)
        }
    }

    /** OYO-STAFF-02: the owner approves a cashier sale. The remote sale id becomes the invoice
     *  id, so the same sale can never post twice even when approval is retried. */
    fun postStaffSale(staffSaleId: String, contactId: String?, contactName: String?,
                      items: List<InvoiceItem>, paidAmount: Money, discount: Money,
                      funds: FundsAccount = FundsAccount.CASH): Boolean {
        val key = staffSaleId.trim()
        if (key.isEmpty() || key.length > 60 || key.any { it.isWhitespace() }) return false
        if (invoices.any { it.id == "INV-STAFF-" + key }) return true
        return transact(BusinessAction.SALE) {
            processSaleInternal(contactId, contactName, items, paidAmount, discount, funds, "INV-STAFF-" + key)
        }
    }

    private val ledgerState = androidx.compose.runtime.mutableStateOf(AccountingEngine())
    private val customAccountRows = androidx.compose.runtime.mutableStateListOf<ChartAccount>()
    val customAccounts: List<ChartAccount> get() = customAccountRows.toList()
    private val taxRateState = androidx.compose.runtime.mutableStateOf(0L)
    private val taxInclusiveState = androidx.compose.runtime.mutableStateOf(false)
    val taxRateBp: Long get() = taxRateState.value
    val taxInclusive: Boolean get() = taxInclusiveState.value
    private var ledger: AccountingEngine
        get() = ledgerState.value
        set(value) { ledgerState.value = value }
    val accountingEngine: com.oyoplast.myoyobusinessapp.engine.LedgerReadView get() = ledger

    private val productRows = mutableStateListOf<Product>()
    private val contactRows = mutableStateListOf<Contact>()
    private val invoiceRows = mutableStateListOf<Invoice>()
    private val voucherRows = mutableStateListOf<Voucher>()
    private val warehouseRows = mutableStateListOf<Warehouse>()
    private val transferRows = mutableStateListOf<StockTransfer>()
    private val storeOrderRows = mutableStateListOf<StoreOrder>()
    private val employeeRows = mutableStateListOf<Employee>()
    private val payrollRows = mutableStateListOf<PayrollRun>()
    private val assetRows = mutableStateListOf<FixedAsset>()
    private val chequeRows = mutableStateListOf<Cheque>()
    private val branchRows = mutableStateListOf<Branch>()
    private val quoteRows = mutableStateListOf<Quote>()
    private val costCenterRows = mutableStateListOf<CostCenter>()
    private val actorRows = mutableStateListOf<ActorMark>()
    private val chatRows = mutableStateListOf<ChatSession>()
    val warehouses: List<Warehouse> get() = listOf(Warehouse("MAIN", "المخزن الرئيسي")) + warehouseRows.toList()
    val stockTransfers: List<StockTransfer> get() = transferRows.toList()
    val products: List<Product> get() = productRows.toList()
    val contacts: List<Contact> get() = contactRows.toList()
    val invoices: List<Invoice> get() = invoiceRows.toList()
    val vouchers: List<Voucher> get() = voucherRows.toList()
    val storeOrders: List<StoreOrder> get() = storeOrderRows.toList()
    val employees: List<Employee> get() = employeeRows.toList()
    val payrollRuns: List<PayrollRun> get() = payrollRows.toList()
    val fixedAssets: List<FixedAsset> get() = assetRows.toList()
    val cheques: List<Cheque> get() = chequeRows.toList()
    val branches: List<Branch> get() = listOf(Branch("MAIN", "الفرع الرئيسي")) + branchRows.toList()
    val quotes: List<Quote> get() = quoteRows.toList()
    val costCenters: List<CostCenter> get() = costCenterRows.toList()

    /** OYO-AUDIT-02 (B15 step 2): the role that posted an entry, or empty for older entries. */
    fun actorOf(entryId: String): String = actorRows.firstOrNull { it.entryId == entryId }?.actor.orEmpty()

    /** OYO-CHAT-01: assistant conversations, newest first. Kept 30 days, then dropped. */
    val chats: List<ChatSession> get() = chatRows.sortedByDescending { it.updatedAt }

    fun saveChat(session: ChatSession): Boolean = transact(BusinessAction.SALE) {
        if (session.id.isBlank() || session.messages.isEmpty()) return@transact false
        val index = chatRows.indexOfFirst { it.id == session.id }
        if (index >= 0) chatRows[index] = session else chatRows.add(session)
        true
    }

    fun deleteChat(id: String): Boolean = transact(BusinessAction.SALE) {
        val index = chatRows.indexOfFirst { it.id == id }
        if (index < 0) return@transact false
        chatRows.removeAt(index)
        true
    }

    /** Drops conversations whose last activity is older than the cutoff (30 days by the caller). */
    fun pruneChats(cutoff: Long): Boolean = transact(BusinessAction.SALE) {
        val removed = chatRows.removeAll { it.updatedAt < cutoff }
        removed
    }

    var closedThrough by androidx.compose.runtime.mutableStateOf(-1L)
        private set

    /** OYO-AUDIT-02: every entry posted from now on records the role that posted it. Entries
     *  restored from a backup keep the mark they were saved with. */
    private fun postAs(entry: JournalEntry): Boolean {
        val ok = ledger.postEntry(entry)
        if (ok) actorRows.add(ActorMark(entry.id, demoRole.name))
        return ok
    }

    private fun postAsAll(entries: List<JournalEntry>): Boolean {
        val ok = ledger.postEntries(entries)
        if (ok) entries.forEach { actorRows.add(ActorMark(it.id, demoRole.name)) }
        return ok
    }

    /** Bumped on every publish. Screens key their derived work on it instead of on list sizes,
     *  because a cancellation or an acceptance changes a row without changing any count. */
    var revision by mutableStateOf(0L)
        private set

    var demoRole by androidx.compose.runtime.mutableStateOf(DemoRole.OWNER)
        private set

    private var fx by androidx.compose.runtime.mutableStateOf(CurrencyCatalog())
    private var cashFx by androidx.compose.runtime.mutableStateOf(CurrencyCashBook())
    private var invoiceFxRows by androidx.compose.runtime.mutableStateOf<List<InvoiceFx>>(emptyList())
    internal fun invoiceCurrency(id:String)=invoiceFxRows.firstOrNull{it.id==id}
    internal fun invoiceDebt(id:String):NativeDebt? {
        val t=invoiceCurrency(id)?:return null
        val d=invoices.find{it.id==id}?:return null
        return nativeDebt(d,t,cashFx.movements)
    }
    internal fun nativeDebts(party:String)=invoices.filter{it.contactId==party}.mapNotNull{invoiceDebt(it.id)}.filter{it.native>0}
    internal fun baseContactBalance(id:String):Long {
        val amount=contacts.find{it.id==id}?.balance?:0L
        return amount-nativeDebts(id).fold(0L){n,d->checkedAdd(n,d.carrying)}
    }
    internal fun settleNativeInvoice(id:String,invoiceId:String,amount:Long,rate:Long,note:String):Boolean {
        if(!hasDurableStore)return false
        val d=invoiceDebt(invoiceId)?:return false
        val receipt=d.invoice.type==Invoice.InvoiceType.SALE
        return transact(if(receipt)BusinessAction.RECEIPT else BusinessAction.PAYMENT) {
            val debt=invoiceDebt(invoiceId)?:return@transact false
            val applied=debt.release(amount)?:return@transact false
            val party=contacts.find{it.id==debt.invoice.contactId}?:return@transact false
            val target=fx.rate("YER")!!
            val settlement=CurrencySettlement(party.id,applied,target.revision,target.scaled,invoiceId)
            val next=cashFx.append(fx,"YER",id,debt.terms.code,if(receipt)CurrencyCashKind.RECEIPT else CurrencyCashKind.PAYMENT,amount,nowMillis(),note,true,settlement,rate)?:return@transact false
            if(party.balance<applied || !postAs(next.movements.last().businessJournal()))return@transact false
            contactRows[contacts.indexOf(party)]=party.copy(balance=party.balance-applied);cashFx=next;true
        }
    }
    internal fun processCurrencyInvoice(sale:Boolean,partyId:String?,items:List<InvoiceItem>,paid:Long,discount:Long,code:String,rate:Long,funds:FundsAccount=FundsAccount.CASH):Boolean {
        if(!hasDurableStore)return false
        if(code=="YER"){
            if(rate!=FX_RATE_SCALE)return false
            val party=contacts.find{it.id==partyId}
            return if(sale)processSale(partyId,party?.name,items,paid,discount,funds)
                else if(party==null||discount!=0L)false else processPurchase(party.id,party.name,items,paid,funds)
        }
        return transact(if(sale)BusinessAction.SALE else BusinessAction.PURCHASE) {
            val id=(if(sale)"INV-" else "PUR-")+(1000+invoices.size+1)
            val plan=invoicePlan(id,fx,code,rate,items,discount,paid)?:return@transact false
            val party=contacts.find{it.id==partyId}
            if(sale)processSaleInternal(partyId,party?.name,plan.items,plan.paid,plan.discount,funds,id,plan)
            else if(party==null||discount!=0L)false else processPurchaseInternal(party.id,party.name,plan.items,plan.paid,funds,id,plan)
        }
    }
    internal val currencyCash get() = cashFx
    internal val currencyCatalog get() = fx
    internal fun currencyLinks()=FundsAccount.entries.map {
        CurrencyAccountLink("YER",it.title,formatFx(fundsBalance(it),2)+" ر.ي")
    } + cashFx.links(fx,"YER")
    internal fun postCurrencyCash(id:String,code:String,kind:CurrencyCashKind,amount:Long,note:String):Boolean {
        if(!hasDurableStore)return false
        return transact(BusinessAction.FUNDS) {
            val next=cashFx.append(fx,"YER",id,code,kind,amount,nowMillis(),note,true)?:return@transact false
            if(!postAs(next.movements.last().businessJournal()))return@transact false
            cashFx=next
            true
        }
    }
    /** Local foreign-currency debt settlement. No remote payment or double posting. */
    internal fun postCurrencyVoucher(id:String,partyId:String,receipt:Boolean,code:String,amount:Long,rate:Long,note:String):Boolean {
        if(!hasDurableStore || code=="YER")return false
        return transact(if(receipt)BusinessAction.RECEIPT else BusinessAction.PAYMENT) {
            val party=contacts.find{it.id==partyId && it.type==if(receipt)Contact.ContactType.CUSTOMER else Contact.ContactType.SUPPLIER}?:return@transact false
            val next=cashFx.settle(fx,"YER",id,code,receipt,amount,rate,partyId,nowMillis(),note,true)?:return@transact false
            val move=next.movements.last()
            val applied=move.settlement!!.baseAmount
            if(applied>baseContactBalance(party.id) || !postAs(move.businessJournal()))return@transact false
            contactRows[contacts.indexOf(party)]=party.copy(balance=party.balance-applied)
            cashFx=next
            true
        }
    }
    internal fun addCurrency(definition:CurrencyDefinition):Boolean {
        if(!hasDurableStore || demoRole!=DemoRole.OWNER)return false
        return transact(BusinessAction.BACKUP) {
            val updated=fx.add(definition)?:return@transact false
            fx=updated;true
        }
    }
    internal fun updateCurrencyRate(code:String,scaled:Long):Boolean {
        if(!hasDurableStore || demoRole!=DemoRole.OWNER)return false
        return transact(BusinessAction.BACKUP) {
            val updated=fx.setRate(code,scaled,nowMillis())?:return@transact false
            fx=updated;true
        }
    }
    private var linked = false
    internal fun selectDemoRole(role: DemoRole) { check(!linked); demoRole = role }
    internal fun applyVerifiedRole(role: DemoRole) { linked = true; demoRole = role }
    fun canPerform(action: BusinessAction): Boolean = demoRole.allows(action)

    private var persisted: String? = storage?.load()

    init {
        persisted?.let { raw ->
            val opened = BusinessSnapshotCodec.open(raw)
            install(opened.second)
            if (opened.first != raw) storage?.compareAndSet(raw, opened.first)
            persisted = opened.first
        }
    }

    private fun snapshot() = BusinessSnapshot(products.toList(), contacts.toList(), invoices.toList(),
        vouchers.toList(), ledger.getJournalEntries(), closedThrough, warehouseRows.toList(), transferRows.toList(),
        fx,cashFx,invoiceFxRows,storeOrders.toList(),customAccountRows.toList(),taxRateState.value,taxInclusiveState.value,
        employeeRows.toList(),payrollRows.toList(),assetRows.toList(),chequeRows.toList(),branchRows.toList(),quoteRows.toList(),costCenterRows.toList(),actorRows.toList(),chatRows.toList())

    private fun install(state: BusinessSnapshot) {
        require(state.fx.valid())
        val cashBalances=state.currencyCash.validate(state.fx,"YER",true)
        validateCurrencyJournal(state)
        require(state.accounts.map { it.code }.distinct().size == state.accounts.size) { "Duplicate account code" }
        require(state.accounts.all { it.postable }) { "Saved custom account must be postable" }
        require(state.accounts.all { OyoChart.validCustom(state.accounts.filter { c -> c.code != it.code }, it.code, it.name, it.type, it.parent.orEmpty()) }) { "Invalid custom account" }
        val restored = AccountingEngine(OyoChart.engineAccounts(state.accounts))
        require(state.journal.isEmpty() || restored.postEntries(state.journal)) { "Invalid saved journal" }
        val accounts = restored.getAccounts().associateBy { it.id }
        fun balance(id: String) = accounts.getValue(id).balance
        for(code in listOf("SAR","USD")) require(balance(foreignCashAccount(code))==(cashBalances[code]?.carrying?:0L)) {
            "Foreign cash does not reconcile"
        }
        require(state.products.map { it.id }.distinct().size == state.products.size)
        require(state.contacts.map { it.id }.distinct().size == state.contacts.size)
        require(state.invoices.map { it.id }.distinct().size == state.invoices.size)
        require(state.vouchers.map { it.id }.distinct().size == state.vouchers.size)
        require(state.employees.map { it.id }.distinct().size == state.employees.size)
        require(state.payrollRuns.map { it.id }.distinct().size == state.payrollRuns.size)
        require(state.assets.map { it.id }.distinct().size == state.assets.size)
        require(state.cheques.map { it.id }.distinct().size == state.cheques.size)
        require(state.assets.all { it.cost > 0L && it.lifeMonths > 0 && it.salvage >= 0L && it.salvage < it.cost })
        require(state.employees.all { it.baseSalary >= 0L && it.allowances >= 0L && it.deductions >= 0L })
        validateStoreOrders(state)
        require(state.closedThrough >= -1L)
        require(state.invoices.all { invoice -> invoice.items.all { it.postedCost == null || it.postedCost >= 0L } })
        require(state.products.all { it.inventoryValue >= 0 && units(it.stockQuantity) != null && validProductProfile(it) })
        require(state.contacts.all { it.balance >= 0 })
        require(state.quotes.map { it.id }.distinct().size == state.quotes.size) { "Duplicate quote" }
        require(state.costCenters.map { it.id }.distinct().size == state.costCenters.size) { "Duplicate cost centre" }
        require(state.chats.map { it.id }.distinct().size == state.chats.size) { "Duplicate chat" }
        require(state.branches.map { it.id }.distinct().size == state.branches.size && state.branches.none { it.id.isBlank() || it.id == "MAIN" || it.name.isBlank() }) { "Invalid branch" }
        validateWarehouseState(state)
        require(state.products.fold(0L) { acc, p -> checkedAdd(acc, p.inventoryValue) } ==
            balance(AccountingEngine.ACC_INVENTORY)) { "Inventory does not reconcile" }
        for ((type, account) in listOf(Contact.ContactType.CUSTOMER to AccountingEngine.ACC_CUSTOMERS,
            Contact.ContactType.SUPPLIER to AccountingEngine.ACC_SUPPLIERS)) {
            require(state.contacts.filter { it.type == type }.fold(0L) { acc, c -> checkedAdd(acc, c.balance) } ==
                balance(account)) { "Contact balances do not reconcile" }
        }
        publish(state, restored)
    }

    private fun publish(state: BusinessSnapshot, restored: AccountingEngine) {
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            revision++
            productRows.clear(); productRows.addAll(state.products)
            contactRows.clear(); contactRows.addAll(state.contacts)
            invoiceRows.clear(); invoiceRows.addAll(state.invoices)
            voucherRows.clear(); voucherRows.addAll(state.vouchers)
            ledger = restored
            closedThrough = state.closedThrough
            warehouseRows.clear(); warehouseRows.addAll(state.warehouses)
            transferRows.clear(); transferRows.addAll(state.stockTransfers)
            customAccountRows.clear(); customAccountRows.addAll(state.accounts)
            taxRateState.value = state.taxRateBp
            taxInclusiveState.value = state.taxInclusive
            fx = state.fx
            cashFx = state.currencyCash
            invoiceFxRows=state.fxInvoices
            storeOrderRows.clear(); storeOrderRows.addAll(state.storeOrders)
            employeeRows.clear(); employeeRows.addAll(state.employees)
            payrollRows.clear(); payrollRows.addAll(state.payrollRuns)
            assetRows.clear(); assetRows.addAll(state.assets)
            chequeRows.clear(); chequeRows.addAll(state.cheques)
            branchRows.clear(); branchRows.addAll(state.branches)
            quoteRows.clear(); quoteRows.addAll(state.quotes)
            costCenterRows.clear(); costCenterRows.addAll(state.costCenters)
            actorRows.clear(); actorRows.addAll(state.journalActors)
            chatRows.clear(); chatRows.addAll(state.chats)
        }
    }

    /** Documents are append-only. The one exception is marking a completed document cancelled:
     *  every other field must stay byte-identical and the cancellation carries a time and a reason. */
    private fun sameDocument(before: Invoice, after: Invoice): Boolean {
        if (before == after) return true
        if (before.status != Invoice.InvoiceStatus.COMPLETED || after.status != Invoice.InvoiceStatus.CANCELLED) return false
        if (after.cancelledAt == null || after.cancelReason.isBlank()) return false
        return after.copy(status = before.status, cancelReason = before.cancelReason,
            cancelledAt = before.cancelledAt) == before
    }

    private fun sameDocuments(before: List<Invoice>, after: List<Invoice>): Boolean {
        if (after.size < before.size) return false
        for (index in before.indices) if (!sameDocument(before[index], after[index])) return false
        return true
    }

    // The staged repository cannot change visible data. Publish only after durable save.
    // Local posts and remote updates share the same durable compare-and-set boundary.
    private fun transact(permission: BusinessAction, action: BusinessRepository.() -> Boolean): Boolean {
        if (!canPerform(permission)) return false
        val store = storage
        val before = snapshot()
        val staged = BusinessRepository(nowMillis = nowMillis)
        return try {
            staged.install(before)
            if (!staged.action()) return false
            val state = staged.snapshot()
            if (state.fxInvoices.take(before.fxInvoices.size)!=before.fxInvoices || !state.currencyCash.extends(before.currencyCash) || !state.fx.extends(before.fx) || state.closedThrough < before.closedThrough ||
                state.journal.take(before.journal.size) != before.journal ||
                !sameDocuments(before.invoices, state.invoices) ||
                state.vouchers.take(before.vouchers.size) != before.vouchers ||
                !validStoreOrderEvolution(before.storeOrders, state.storeOrders) ||
                state.journal.drop(before.journal.size).any { it.timestamp <= before.closedThrough } ||
                state.stockTransfers.take(before.stockTransfers.size) != before.stockTransfers ||
                state.stockTransfers.drop(before.stockTransfers.size).any { it.timestamp <= before.closedThrough }) return false
            staged.install(state) // Reconcile subledgers before publishing or saving.
            if (store != null) {
                val next = BusinessSnapshotCodec.appendSegment(persisted, before, state)
                    ?: BusinessSnapshotCodec.encode(state)
                if (!store.compareAndSet(persisted, next)) return false
                persisted = next
            }
            publish(state, staged.ledger)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Plaintext, versioned business data only. Do not send to logs or external services. */
    fun exportBusinessBackup(): String {
        check(canPerform(BusinessAction.BACKUP)) { "Backup is restricted in this role" }
        return BusinessSnapshotCodec.encode(snapshot())
    }

    /**
     * Restore is intentionally limited to an empty durable repository.
     * Existing data cannot be replaced; stale writers and invalid snapshots are rejected.
     * A full replacement/merge workflow requires explicit confirmation and separate backups.
     */
    fun restoreBusinessBackupIntoEmpty(payload: String): Boolean {
        if (!emptyForSync) return false
        return applyIncoming(unboxArchive(payload,"business"))
    }

    internal val emptyForSync get() = products.isEmpty() && contacts.isEmpty() && invoices.isEmpty() &&
        vouchers.isEmpty() && storeOrders.isEmpty() && ledger.getJournalEntries().isEmpty() && closedThrough < 0L &&
        warehouseRows.isEmpty() && transferRows.isEmpty() && fx==CurrencyCatalog() && cashFx.movements.isEmpty()

    internal fun acceptSync(expected: String, payload: String, initial: Boolean): Boolean {
        if (!canPerform(BusinessAction.BACKUP) || expected != exportBusinessBackup() ||
            (initial && !emptyForSync)) return false
        return applyIncoming(payload)
    }

    private fun applyIncoming(payload: String): Boolean {
        if (!canPerform(BusinessAction.BACKUP)) return false
        val store = storage ?: return false
        val staged = BusinessRepository(nowMillis = nowMillis)
        return try {
            val state = BusinessSnapshotCodec.decode(payload)
            val old = snapshot()
            if (state.fxInvoices.take(old.fxInvoices.size)!=old.fxInvoices || !state.currencyCash.extends(old.currencyCash) || !state.fx.extends(old.fx) || state.closedThrough < old.closedThrough ||
                state.journal.take(old.journal.size) != old.journal ||
                state.vouchers.take(old.vouchers.size) != old.vouchers ||
                !sameDocuments(old.invoices, state.invoices) ||
                !validStoreOrderEvolution(old.storeOrders, state.storeOrders) ||
                state.stockTransfers.take(old.stockTransfers.size) != old.stockTransfers) return false
            staged.install(state)
            validateBackupVouchers(state)
            require(staged.auditBusiness().none { it.severity == AuditSeverity.ERROR })
            val encoded = BusinessSnapshotCodec.encode(state)
            if (!store.compareAndSet(persisted, encoded)) return false
            persisted = encoded
            publish(state, staged.ledger)
            true
        } catch (_: Exception) {
            false
        }
    }

    // Reconcile imported documents before writing. Older on-device databases remain readable.
    private fun validateBackupVouchers(state: BusinessSnapshot) {
        val entries = state.journal.filter { it.id.startsWith("JE-VCH-") }.associateBy { it.id }
        require(entries.size == state.vouchers.size)
        val contacts = state.contacts.associateBy { it.id }
        val funds = FundsAccount.entries.map { it.accountId }.toSet()
        for (voucher in state.vouchers) {
            require(voucher.id.isNotBlank() && voucher.amount > 0L)
            val entry = entries.getValue("JE-VCH-" + voucher.id)
            require(entry.timestamp == voucher.timestamp)
            val receipt = voucher.type == Voucher.VoucherType.RECEIPT
            val party = contacts.getValue(requireNotNull(voucher.contactId))
            require(party.type == if (receipt) Contact.ContactType.CUSTOMER else Contact.ContactType.SUPPLIER)
            // OYO-ADV-01: the cash line is the whole voucher; the other side is the party account
            // for what was owed plus, when the voucher was larger, the matching advance account.
            val cashLines = entry.lines.filter { it.accountId in funds }
            require(cashLines.size == 1)
            require((if (receipt) cashLines.single().debit else cashLines.single().credit) == voucher.amount)
            val partyAccount = if (receipt) AccountingEngine.ACC_CUSTOMERS else AccountingEngine.ACC_SUPPLIERS
            val advanceAccount = if (receipt) AccountingEngine.ACC_ADVANCE_CUSTOMER else AccountingEngine.ACC_ADVANCE_SUPPLIER
            fun side(account: String) = entry.lines.filter { it.accountId == account }
                .sumOf { if (receipt) it.credit else it.debit }
            require(entry.lines.all { it.accountId in funds || it.accountId == partyAccount || it.accountId == advanceAccount })
            require(side(partyAccount) + side(advanceAccount) == voucher.amount)
        }
    }

    // Quantities are validated to 3 decimal places. All book values are Long.
    // Bound intermediate multiplication; reject oversized transactions instead of wrapping.
    private fun units(quantity: Double): Long? {
        if (!quantity.isFinite() || quantity < 0 || quantity > 1_000_000_000.0) return null
        val scaled = quantity * 1000
        val rounded = scaled.roundToLong()
        return if (abs(scaled - rounded) <= 0.0001) rounded else null
    }

    private fun prorate(value: Long, part: Long, whole: Long): Long? {
        if (value < 0 || part < 0 || whole <= 0) return null
        if (part == whole) return value
        if (part != 0L && value > Long.MAX_VALUE / part) return null
        return value * part / whole
    }

    private fun openingEntry(id: String, account: String, amount: Long, debit: Boolean, at: Long = nowMillis()): Boolean {
        if (amount == 0L) return true
        val lines = if (debit) listOf(
            JournalLine(account, "", amount, 0L),
            JournalLine(AccountingEngine.ACC_CAPITAL, "", 0L, amount)
        ) else listOf(
            JournalLine(AccountingEngine.ACC_CAPITAL, "", amount, 0L),
            JournalLine(account, "", 0L, amount)
        )
        return postAs(JournalEntry(id, at, "رصيد افتتاحي", lines))
    }

    fun addProduct(product: Product, opening: OpeningStock? = null): Boolean =
        transact(BusinessAction.PRODUCT) { addProductInternal(product, opening) }

    private fun validProductProfile(product: Product): Boolean {
        if (product.id.isBlank() || product.id.length > 100 ||
            product.name.isBlank() || product.name.length > 160 ||
            product.barcode.length > 100 || product.category.length > 100 ||
            product.unit.isBlank() || product.unit.length > 40 ||
            product.description.length > 1000 ||
            product.imageUrls.size > 6 || product.imageUrls.any { it.isBlank() || it.length > 2048 } ||
            product.packageUnit.isBlank() || product.packageUnit.length > 40 ||
            product.cartonUnit.isBlank() || product.cartonUnit.length > 40 ||
            product.unitsPerPackage !in 1..1_000_000 ||
            product.unitsPerCarton !in product.unitsPerPackage..1_000_000 ||
            product.buyPrice < 0L || product.wholesalePrice < 0L ||
            product.semiWholesalePrice < 0L || product.sellPrice < 0L ||
            (product.wholesalePrice > 0L && product.semiWholesalePrice > 0L && product.semiWholesalePrice < product.wholesalePrice) ||
            (product.semiWholesalePrice > 0L && product.sellPrice > 0L && product.sellPrice < product.semiWholesalePrice) ||
            (product.wholesalePrice > 0L && product.sellPrice > 0L && product.sellPrice < product.wholesalePrice) ||
            units(product.minimumStock) == null) return false
        return true
    }

    private fun cleanProductProfile(product: Product): Product = product.copy(
        id = product.id.trim(),
        name = product.name.trim(),
        barcode = product.barcode.trim(),
        category = product.category.trim().ifBlank { "عام" },
        unit = product.unit.trim(),
        description = product.description.trim(),
        imageUrls = product.imageUrls.map { it.trim() }.distinct(),
        packageUnit = product.packageUnit.trim(),
        cartonUnit = product.cartonUnit.trim()
    )

    private fun addProductInternal(product: Product, opening: OpeningStock? = null): Boolean {
        val clean = cleanProductProfile(product)
        if (!validProductProfile(clean) ||
            products.any { it.id == clean.id || (clean.barcode.isNotBlank() && it.barcode == clean.barcode) }) return false
        val typedQuantity = opening?.quantity ?: clean.stockQuantity
        if (!typedQuantity.isFinite() || typedQuantity < 0.0) return false
        val quantity = units(typedQuantity) ?: return false
        // OYO-ITEM-01: one sub-unit = unitsPerCarton base units; stock is always stored in base units.
        val factor = if (opening?.unitIsSub == true) clean.unitsPerCarton.toLong() else 1L
        if (factor < 1L || quantity > Long.MAX_VALUE / factor) return false
        val baseQuantity = quantity * factor
        val value = prorate(opening?.unitCost ?: clean.buyPrice, quantity, 1000L) ?: return false
        if (baseQuantity > 0L && value == 0L) return false
        val at = opening?.date?.takeIf { it >= 0L } ?: nowMillis()
        if (at <= closedThrough) return false
        if (!openingEntry("OPEN-P-" + clean.id, AccountingEngine.ACC_INVENTORY, value, true, at)) return false
        val baseCost = if (opening != null && baseQuantity > 0L) prorate(value, 1000L, baseQuantity) ?: return false
            else clean.buyPrice
        productRows.add(clean.copy(buyPrice = baseCost, stockQuantity = baseQuantity / 1000.0, inventoryValue = value,
            expiryDate = opening?.expiryDate ?: clean.expiryDate))
        val target = opening?.warehouseId ?: "MAIN"
        if (target != "MAIN" && baseQuantity > 0L) {
            if (warehouseRows.none { it.id == target }) return false
            transferRows.add(StockTransfer("OPEN-T-" + clean.id, clean.id, "MAIN", target, baseQuantity, at, "رصيد افتتاحي"))
        }
        return true
    }

    // Metadata edits never alter cost, stock quantity, or historical invoice lines.
    fun editProduct(id: String, name: String, barcode: String, sellPrice: Money, category: String): Boolean =
        products.find { it.id == id }?.let {
            editProduct(it.copy(name = name, barcode = barcode, sellPrice = sellPrice,
                wholesalePrice = minOf(it.wholesalePrice, sellPrice),
                semiWholesalePrice = minOf(it.semiWholesalePrice, sellPrice), category = category))
        } ?: false

    fun editProduct(product: Product): Boolean =
        transact(BusinessAction.PRODUCT) {
            val index = products.indexOfFirst { it.id == product.id }
            val clean = cleanProductProfile(product)
            if (index < 0 || !validProductProfile(clean) ||
                products.any { it.id != clean.id && clean.barcode.isNotBlank() && it.barcode == clean.barcode }) false
            else {
                val old = products[index]
                // OYO-ITEM-01: units and their factors are frozen once stock or invoices exist.
                val unitsChanged = old.unit != clean.unit || old.cartonUnit != clean.cartonUnit ||
                    old.unitsPerCarton != clean.unitsPerCarton || old.unitsPerPackage != clean.unitsPerPackage
                val hasHistory = (units(old.stockQuantity) ?: 0L) != 0L || invoices.any { inv -> inv.items.any { it.productId == old.id } }
                if (unitsChanged && hasHistory) false else {
                    productRows[index] = clean.copy(
                        buyPrice = old.buyPrice,
                        stockQuantity = old.stockQuantity,
                        inventoryValue = old.inventoryValue
                    )
                    true
                }
            }
        }
    /**
     * Deletes a product that has no invoice history. Remaining stock is written off first so the
     * inventory account stays balanced; products already sold or purchased must be kept for the ledger
     * and are rejected here.
     */
    fun deleteProduct(id: String): Boolean = transact(BusinessAction.PRODUCT) {
        val index = products.indexOfFirst { it.id == id }
        if (index < 0) return@transact false
        if (invoices.any { invoice -> invoice.items.any { it.productId == id } }) return@transact false
        val product = products[index]
        val total = units(product.stockQuantity) ?: return@transact false
        if (total > 0L) {
            if (product.inventoryValue <= 0L) return@transact false
            val ok = postAs(JournalEntry("DEL-" + product.id, nowMillis(),
                "إتلاف مخزون عند حذف الصنف: " + product.id + " — " + product.name,
                listOf(JournalLine(AccountingEngine.ACC_EXPENSES, "", product.inventoryValue, 0L),
                    JournalLine(AccountingEngine.ACC_INVENTORY, "", 0L, product.inventoryValue))))
            if (!ok) return@transact false
        }
        productRows.removeAt(index)
        true
    }

    private fun normalizeStorePhone(raw: String): String {
        val digits = raw.trim().mapNotNull { it.digitToIntOrNull()?.digitToChar() }.joinToString("")
        return if (digits.length == 12 && digits.startsWith("967")) digits.drop(3) else digits
    }

    private fun orderPayload(order: StoreOrder) = order.copy(status = StoreOrder.Status.PENDING, invoiceId = null)

    private fun validStoreOrderEvolution(before: List<StoreOrder>, after: List<StoreOrder>): Boolean {
        if (after.size < before.size) return false
        for (index in before.indices) {
            val old = before[index]
            val next = after[index]
            if (old == next) continue
            val allowed = (old.status == StoreOrder.Status.PENDING && next.status in setOf(
                StoreOrder.Status.COMPLETED, StoreOrder.Status.REJECTED, StoreOrder.Status.CANCELLED)) ||
                (old.status == StoreOrder.Status.COMPLETED && next.status == StoreOrder.Status.DELIVERED)
            if (!allowed || orderPayload(old) != orderPayload(next)) return false
        }
        return true
    }

    private fun validateStoreOrders(state: BusinessSnapshot) {
        require(state.storeOrders.map { it.id }.distinct().size == state.storeOrders.size)
        val invoices = state.invoices.associateBy { it.id }
        val contacts = state.contacts.associateBy { it.id }
        for (order in state.storeOrders) {
            require(order.id.isNotBlank() && order.id.length <= 140)
            require(order.customerName.isNotBlank() && order.customerName.length <= 160)
            require(normalizeStorePhone(order.customerPhone).length == 9)
            require(order.note.length <= 500 && order.timestamp >= 0L)
            require(order.lines.isNotEmpty() && order.lines.map { it.productId }.distinct().size == order.lines.size)
            var total = 0L
            for (line in order.lines) {
                require(line.productId.isNotBlank() && line.productName.isNotBlank())
                require(line.quantity in 1..999 && line.unitPrice > 0L &&
                    line.unitPrice <= Long.MAX_VALUE / line.quantity &&
                    line.total == line.unitPrice * line.quantity)
                total = checkedAdd(total, line.total)
            }
            require(total == order.totalAmount)
            when (order.status) {
                StoreOrder.Status.PENDING -> {
                    require(order.invoiceId == null)
                }
                StoreOrder.Status.REJECTED, StoreOrder.Status.CANCELLED -> require(order.invoiceId == null)
                StoreOrder.Status.COMPLETED, StoreOrder.Status.DELIVERED -> {
                    val invoice = invoices.getValue(requireNotNull(order.invoiceId))
                    require(invoice.type == Invoice.InvoiceType.SALE &&
                        invoice.status == Invoice.InvoiceStatus.COMPLETED &&
                        invoice.totalAmount == order.totalAmount && invoice.paidAmount == 0L &&
                        invoice.discount == 0L && invoice.items.size == order.lines.size)
                    require(invoice.items.zip(order.lines).all { (item, line) ->
                        item.productId == line.productId && item.productName == line.productName &&
                            item.quantity == line.quantity.toDouble() && item.unitPrice == line.unitPrice &&
                            item.total == line.total
                    })
                    val contact = contacts.getValue(requireNotNull(invoice.contactId))
                    require(contact.type == Contact.ContactType.CUSTOMER &&
                        normalizeStorePhone(contact.phone) == order.customerPhone)
                }
            }
        }
    }

    fun submitStoreOrder(customerName: String, customerPhone: String, quantities: Map<String, Int>,
                         note: String = ""): Boolean = transact(BusinessAction.SALE) {
        val name = customerName.trim()
        val phone = normalizeStorePhone(customerPhone)
        if (name.isBlank() || name.length > 160 || phone.length != 9 ||
            note.length > 500 || quantities.isEmpty()) return@transact false
        val lines = mutableListOf<StoreOrderLine>()
        var total = 0L
        for (productId in quantities.keys.sorted()) {
            val quantity = quantities.getValue(productId)
            val product = products.find { it.id == productId && it.published } ?: return@transact false
            if (quantity !in 1..999 || quantity > product.stockQuantity ||
                product.sellPrice <= 0L || product.sellPrice > Long.MAX_VALUE / quantity) return@transact false
            val lineTotal = product.sellPrice * quantity
            total = try { checkedAdd(total, lineTotal) } catch (_: ArithmeticException) { return@transact false }
            lines.add(StoreOrderLine(product.id, product.name, quantity, product.sellPrice, lineTotal))
        }
        if (storeOrders.any { it.status == StoreOrder.Status.PENDING && it.customerPhone == phone &&
                it.lines.map { line -> line.productId to line.quantity } ==
                lines.map { line -> line.productId to line.quantity } }) return@transact false
        var suffix = storeOrders.size + 1
        var id = "ORDER-" + nowMillis() + "-" + suffix
        while (storeOrders.any { it.id == id }) { suffix += 1; id = "ORDER-" + nowMillis() + "-" + suffix }
        storeOrderRows.add(StoreOrder(id, name, phone, lines, total, nowMillis(), note.trim()))
        true
    }

    internal data class RemoteStoreLine(val productId: String, val quantity: Int, val unitPrice: Long)

    private fun storeField(value: String, maximum: Int): String = value
        .map { if (it == '\t' || it == '\n' || it == '\r' || it == '|' || it.code < 32) ' ' else it }
        .joinToString("").trim().take(maximum)

    /** Public catalog contains no local images or private accounting fields. */
    internal fun storeCatalogEnvelope(): String = buildString {
        append("SC1")
        for (product in products.filter { it.published && it.stockQuantity >= 1.0 &&
                Regex("[A-Za-z0-9._-]{1,100}").matches(it.id) && it.sellPrice > 0L }) {
            val name = storeField(product.name, 160)
            val category = storeField(product.category.ifBlank { "عام" }, 100)
            if (name.isBlank() || category.isBlank()) continue
            append('\n').append("P\t").append(product.id).append('\t').append(name).append('\t')
                .append(storeField(product.description, 1000)).append('\t').append(category).append('\t')
                .append(product.sellPrice).append('\t').append(product.stockQuantity.toLong().coerceAtMost(1_000_000_000L))
                .append('\t').append(product.imageUrls.firstOrNull { Regex("https://[^\\s|]{1,990}").matches(it) }.orEmpty())
        }
    }

    /** Imports into the review queue only. Stock and accounting post after explicit owner approval. */
    internal fun receiveStoreOrder(id: String, customerName: String, customerPhone: String,
                                   note: String, remote: List<RemoteStoreLine>): Boolean {
        val name = customerName.trim()
        val phone = normalizeStorePhone(customerPhone)
        if (!Regex("[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}").matches(id) ||
            name.isBlank() || name.length > 160 || phone.length != 9 || note.length > 500 ||
            remote.isEmpty() || remote.size > 100 || remote.map { it.productId }.distinct().size != remote.size) return false
        val lines = mutableListOf<StoreOrderLine>()
        var total = 0L
        for (item in remote) {
            val product = products.find { it.id == item.productId && it.published } ?: return false
            if (item.quantity !in 1..999 || item.quantity > product.stockQuantity ||
                item.unitPrice <= 0L || item.unitPrice > Long.MAX_VALUE / item.quantity) return false
            val lineTotal = item.unitPrice * item.quantity
            total = try { checkedAdd(total, lineTotal) } catch (_: ArithmeticException) { return false }
            lines.add(StoreOrderLine(product.id, product.name, item.quantity, item.unitPrice, lineTotal))
        }
        val incoming = StoreOrder(id, name, phone, lines, total, nowMillis(), note.trim())
        val old = storeOrders.find { it.id == id }
        if (old != null) return orderPayload(old).copy(timestamp = 0L) == incoming.copy(timestamp = 0L)
        return transact(BusinessAction.SALE) { storeOrderRows.add(incoming); true }
    }

    internal fun applyRemoteStoreStatus(orderId: String, remoteStatus: String): Boolean {
        val index = storeOrders.indexOfFirst { it.id == orderId }
        if (index < 0) return false
        val order = storeOrders[index]
        if (remoteStatus == "pending") return true
        if (remoteStatus == "cancelled") {
            if (order.status == StoreOrder.Status.CANCELLED) return true
            if (order.status != StoreOrder.Status.PENDING) return false
            return transact(BusinessAction.SALE) {
                storeOrderRows[index] = order.copy(status = StoreOrder.Status.CANCELLED); true
            }
        }
        return when(remoteStatus) {
            "accepted" -> order.status in setOf(StoreOrder.Status.COMPLETED, StoreOrder.Status.DELIVERED)
            "rejected" -> order.status == StoreOrder.Status.REJECTED
            "delivered" -> order.status == StoreOrder.Status.DELIVERED
            else -> false
        }
    }

    internal fun storeStatusEnvelope(): String = buildString {
        append("SS1")
        for (order in storeOrders) {
            val status = when(order.status) {
                StoreOrder.Status.PENDING, StoreOrder.Status.CANCELLED -> null
                StoreOrder.Status.COMPLETED -> "accepted"
                StoreOrder.Status.DELIVERED -> "delivered"
                StoreOrder.Status.REJECTED -> "rejected"
            }
            if(status != null && Regex("[0-9a-f-]{36}").matches(order.id))
                append('\n').append(order.id).append('\t').append(status)
        }
    }

    fun rejectStoreOrder(orderId: String): Boolean = transact(BusinessAction.SALE) {
        val index = storeOrders.indexOfFirst { it.id == orderId }
        if (index < 0 || storeOrders[index].status != StoreOrder.Status.PENDING) return@transact false
        storeOrderRows[index] = storeOrders[index].copy(status = StoreOrder.Status.REJECTED)
        true
    }

    fun approveStoreOrder(orderId: String): Boolean = transact(BusinessAction.SALE) {
        val orderIndex = storeOrders.indexOfFirst { it.id == orderId }
        if (orderIndex < 0) return@transact false
        val order = storeOrders[orderIndex]
        if (order.status != StoreOrder.Status.PENDING) return@transact false
        val phone = normalizeStorePhone(order.customerPhone)
        var customer = contacts.find {
            it.type == Contact.ContactType.CUSTOMER && normalizeStorePhone(it.phone) == phone
        }
        if (customer == null) {
            var contactId = "CUS-" + phone
            var suffix = 1
            while (contacts.any { it.id == contactId }) { suffix += 1; contactId = "CUS-" + phone + "-" + suffix }
            customer = Contact(contactId, order.customerName, phone, Contact.ContactType.CUSTOMER, 0L)
            contactRows.add(customer)
        }
        val items = order.lines.map {
            InvoiceItem(it.productId, it.productName, it.quantity.toDouble(), it.unitPrice, it.total)
        }
        val invoiceId = "STORE-" + order.id
        if (!processSaleInternal(customer.id, customer.name, items, 0L, 0L, FundsAccount.CASH, invoiceId))
            return@transact false
        storeOrderRows[orderIndex] = order.copy(status = StoreOrder.Status.COMPLETED, invoiceId = invoiceId)
        true
    }

    fun deliverStoreOrder(orderId: String): Boolean = transact(BusinessAction.SALE) {
        val index = storeOrders.indexOfFirst { it.id == orderId }
        if(index < 0 || storeOrders[index].status != StoreOrder.Status.COMPLETED) return@transact false
        storeOrderRows[index] = storeOrders[index].copy(status = StoreOrder.Status.DELIVERED)
        true
    }

    fun addContact(contact: Contact): Boolean = transact(BusinessAction.CONTACT) { addContactInternal(contact) }

    /** OYO-CRM-01 (B6): rename or re-phone a party. Balance, type and history are never touched. */
    fun updateContact(id: String, name: String, phone: String): Boolean =
        transact(BusinessAction.CONTACT) {
            val index = contactRows.indexOfFirst { it.id == id }
            val cleanName = name.trim()
            val cleanPhone = phone.trim()
            when {
                index < 0 -> false
                cleanName.isEmpty() || cleanName.length > 120 || cleanPhone.length > 30 -> false
                cleanPhone.isNotEmpty() && contactRows.any { it.id != id && it.phone == cleanPhone } -> false
                else -> {
                    contactRows[index] = contactRows[index].copy(name = cleanName, phone = cleanPhone)
                    true
                }
            }
        }

    /** A user-added account counts as an expense category only when it lives under G52. */
    private fun customExpenseAccount(code: String?): String? {
        val key = code?.trim().orEmpty()
        if (key.isEmpty()) return null
        return customAccountRows.firstOrNull {
            it.code == key && it.type == Account.AccountType.EXPENSE && it.parent == "G52"
        }?.code
    }

    /** OYO-TAX-01: one VAT rate per shop (basis points, 0..5000); prices may already include it. */
    fun setTax(rateBp: Long, inclusive: Boolean): Boolean =
        transact(BusinessAction.TAX) {
            if (rateBp < 0L || rateBp > 5000L) false
            else {
                taxRateState.value = rateBp
                taxInclusiveState.value = inclusive
                true
            }
        }

    /** OYO-CHART-02: accountant-defined sub-account under an existing group. */
    fun addAccount(code: String, name: String, type: Account.AccountType, parent: String): Boolean =
        transact(BusinessAction.CHART) {
            if (!OyoChart.validCustom(customAccountRows, code, name, type, parent)) false
            else {
                customAccountRows.add(ChartAccount(code.trim(), name.trim(), type, parent, true))
                true
            }
        }

    fun renameAccount(code: String, name: String): Boolean =
        transact(BusinessAction.CHART) {
            val index = customAccountRows.indexOfFirst { it.code == code }
            val title = name.trim()
            if (index < 0 || title.isEmpty() || title.length > 60) false
            else {
                customAccountRows[index] = customAccountRows[index].copy(name = title)
                true
            }
        }

    /** A used account is never removable; its history would lose its name. */
    fun removeAccount(code: String): Boolean =
        transact(BusinessAction.CHART) {
            val index = customAccountRows.indexOfFirst { it.code == code }
            if (index < 0 || ledger.getJournalEntries().any { e -> e.lines.any { it.accountId == code } }) false
            else {
                customAccountRows.removeAt(index)
                true
            }
        }
    /**
     * Manual accountant journal entry: one debit account and one credit account, equal amounts.
     * OYO-CUR-01: [currency] is the currency the user typed the amount in. Lines are always posted
     * in the book currency (YER) at the current rate from [fx]; the entry keeps the original
     * currency and amount for display and for the PDF.
     */
    fun postManualEntry(timestamp: Long, description: String, debitAccount: String, creditAccount: String, amount: Money, currency: String = "YER"): Boolean {
        if (description.isBlank() || amount <= 0L || debitAccount == creditAccount) return false
        val foreign = currency != "YER"
        val rate: Long = if (foreign) (fx.rate(currency)?.scaled ?: 0L) else FX_RATE_SCALE
        if (rate <= 0L || amount > Long.MAX_VALUE / rate) return false
        val base = (amount * rate + FX_RATE_SCALE / 2) / FX_RATE_SCALE
        if (base <= 0L) return false
        return transact(BusinessAction.FUNDS) {
            val accounts = accountingEngine.getAccounts()
            val debit = accounts.firstOrNull { it.id == debitAccount } ?: return@transact false
            val credit = accounts.firstOrNull { it.id == creditAccount } ?: return@transact false
            val serial = ledger.getJournalEntries().count { it.id.startsWith("JV-") } + 1
            postAs(JournalEntry("JV-$timestamp-$serial", timestamp, description.trim().take(120), listOf(
                JournalLine(debit.id, debit.name, base, 0L),
                JournalLine(credit.id, credit.name, 0L, base),
            ), currency = if (foreign) currency else "YER", originalAmount = if (foreign) amount else 0L))
        }
    }


    private fun addContactInternal(contact: Contact): Boolean {
        if (contact.id.isBlank() || contact.name.isBlank() || contact.balance < 0L || contacts.any { it.id == contact.id }) return false
        val customer = contact.type == Contact.ContactType.CUSTOMER
        val account = if (customer) AccountingEngine.ACC_CUSTOMERS else AccountingEngine.ACC_SUPPLIERS
        if (!openingEntry("OPEN-C-" + contact.id, account, contact.balance, customer)) return false
        contactRows.add(contact)
        return true
    }

    /**
     * OYO-TAX-02: VAT part of [net] (already after discount). Inclusive: the tax is inside the
     * amount; exclusive: it is added on top. Mirrors the old inline arithmetic exactly.
     */
    private fun taxBreakdown(net: Long, discount: Long, subtotal: Long, rateBp: Long = taxRateBp, inclusive: Boolean = taxInclusive): InvoiceTotals? {
        if (net < 0L || discount < 0L || subtotal < 0L) return null
        val tax = if (rateBp <= 0L) 0L else if (inclusive) prorate(net, rateBp, 10_000L + rateBp) ?: return null
            else prorate(net, rateBp, 10_000L) ?: return null
        val total = if (rateBp <= 0L || inclusive) net else net + tax
        val netOfTax = if (inclusive) total - tax else net
        if (total < 0L || netOfTax < 0L) return null
        return InvoiceTotals(subtotal, discount, net, tax, total, netOfTax)
    }

    /** What a sale will post, before it is saved. Null when the lines or the discount are invalid. */
    fun previewSaleTotals(items: List<InvoiceItem>, discount: Money): InvoiceTotals? {
        val subtotal = validTotal(items) ?: return null
        if (discount < 0L || discount >= subtotal) return null
        return taxBreakdown(subtotal - discount, discount, subtotal)
    }

    /** What a purchase will post, before it is saved. Null when the lines are invalid. */
    fun previewPurchaseTotals(items: List<InvoiceItem>): InvoiceTotals? {
        val subtotal = validTotal(items) ?: return null
        return taxBreakdown(subtotal, 0L, subtotal)
    }

    private fun validTotal(items: List<InvoiceItem>, netLines:Boolean=false): Long? {
        if (items.isEmpty() || items.map { it.productId }.distinct().size != items.size) return null
        var total = 0L
        for (item in items) {
            if (!item.quantity.isFinite() || item.quantity <= 0.0 || item.unitPrice <= 0L || item.total <= 0L) return null
            val quantity = units(item.quantity) ?: return null
            val computed = prorate(item.unitPrice, quantity, 1000L) ?: return null
            if (computed != item.total && !(netLines && quantity%1000L==0L &&
                item.total/(quantity/1000L)==item.unitPrice)) return null
            try { total = checkedAdd(total, item.total) } catch (_: ArithmeticException) { return null }
        }
        return total
    }

    fun processSale(contactId: String?, contactName: String?, items: List<InvoiceItem>, paidAmount: Money, discount: Money, funds: FundsAccount = FundsAccount.CASH, atMillis: Long? = null, notes: String = "", dueDate: Long? = null, branchId: String = "MAIN", costCenterId: String? = null, warehouseId: String = "MAIN"): Boolean = transact(BusinessAction.SALE) { processSaleInternal(contactId, contactName, items, paidAmount, discount, funds, atMillis = atMillis, notes = notes, dueDate = dueDate, branchId = branchId, costCenterId = costCenterId, warehouseId = warehouseId) }

    private fun processSaleInternal(contactId: String?, contactName: String?, items: List<InvoiceItem>, paidAmount: Money, discount: Money, funds: FundsAccount, externalId: String? = null, fxPlan:FxInvoicePlan?=null, atMillis: Long? = null, notes: String = "", dueDate: Long? = null, branchId: String = "MAIN", costCenterId: String? = null, warehouseId: String = "MAIN"): Boolean {
        if (branchId != "MAIN" && branchRows.none { it.id == branchId }) return false
        if (costCenterId != null && costCenterRows.none { it.id == costCenterId }) return false
        if (warehouseId != "MAIN" && warehouseRows.none { it.id == warehouseId }) return false
        val totalWithoutDiscount = fxPlan?.let{checkedAdd(it.total,it.discount)} ?: validTotal(items,externalId!=null) ?: return false
        if (discount < 0L || discount >= totalWithoutDiscount) return false
        val afterDiscount = totalWithoutDiscount - discount
        // OYO-TAX-02: same helper the screens call, so the shown total is the posted total.
        val breakdown = if (fxPlan == null) taxBreakdown(afterDiscount, discount, totalWithoutDiscount) ?: return false
            else InvoiceTotals(totalWithoutDiscount, discount, afterDiscount, 0L, afterDiscount, afterDiscount)
        val tax = breakdown.tax
        val total = breakdown.total
        val netSales = breakdown.netOfTax
        if (total < 0L || netSales < 0L) return false
        if (paidAmount < 0L || paidAmount > total) return false
        val customer = contactId?.let { id -> contacts.find { it.id == id && it.type == Contact.ContactType.CUSTOMER } }
        if ((contactId != null && customer == null) || (paidAmount < total && customer == null)) return false
        val saleAdvance = if (total - paidAmount > 0L && customer != null && fxPlan == null && externalId == null)
            advanceFor(customer.id, total - paidAmount) else 0L
        val newBalance = try { customer?.let { checkedAdd(it.balance, total - paidAmount - saleAdvance) } } catch (_: ArithmeticException) { return false }
        val invoiceId = externalId ?: "INV-${1000 + invoices.size + 1}"
        val timestamp = atMillis ?: nowMillis()

        for (item in items) {
            val p = products.find { it.id == item.productId }
            if (p == null || p.buyPrice < 0L) return false
        }

        var totalCost: Money = 0L
        val historicalCosts = mutableMapOf<String, Money>()
        val changedProducts = mutableMapOf<Int, Product>()
        for (item in items) {
            val index = products.indexOfFirst { it.id == item.productId }
            val p = products[index]
            val available = units(p.stockQuantity) ?: return false
            val sold = units(item.quantity) ?: return false
            if (sold <= 0L || sold > warehouseUnits(p.id, warehouseId)) return false
            val cost = prorate(p.inventoryValue, sold, available) ?: return false
            try { totalCost = checkedAdd(totalCost, cost) } catch (_: ArithmeticException) { return false }
            historicalCosts[item.productId] = cost
            changedProducts[index] = p.copy(stockQuantity = (available - sold) / 1000.0, inventoryValue = p.inventoryValue - cost)
        }

        val lines = mutableListOf<JournalLine>()
        if (paidAmount > 0L) {
            lines.add(JournalLine(funds.accountId, funds.title, paidAmount, 0L))
        }
        val remaining = total - paidAmount
        if (remaining - saleAdvance > 0L && contactId != null) {
            lines.add(JournalLine(AccountingEngine.ACC_CUSTOMERS, "العملاء والمدينون", remaining - saleAdvance, 0L))
        }
        // OYO-ADV-01 (B8): a customer advance already held settles the receivable before credit.
        if (saleAdvance > 0L) {
            lines.add(JournalLine(AccountingEngine.ACC_ADVANCE_CUSTOMER, "دفعات مقدمة من العملاء", saleAdvance, 0L))
        }
        // OYO-DISC-01: sales are credited gross and the discount is shown on its own contra account.
        lines.add(JournalLine(AccountingEngine.ACC_SALES, "إيرادات المبيعات", 0L, netSales + discount))
        if (discount > 0L) lines.add(JournalLine(AccountingEngine.ACC_DISCOUNT_ALLOWED, "خصم مسموح به", discount, 0L))
        if (tax > 0L) lines.add(JournalLine(AccountingEngine.ACC_TAX_PAYABLE, "ضريبة القيمة المضافة المستحقة", 0L, tax))

        val cogsLines = listOf(
            JournalLine(AccountingEngine.ACC_PURCHASES, "تكلفة البضاعة المباعة", totalCost, 0L),
            JournalLine(AccountingEngine.ACC_INVENTORY, "المخزون والبضائع", 0L, totalCost)
        )

        val doc=Invoice(invoiceId,Invoice.InvoiceType.SALE,contactId,contactName?:"عميل نقدي",
            items.map{it.copy(postedCost=historicalCosts.getValue(it.productId))},total,paidAmount,discount,timestamp,Invoice.InvoiceStatus.COMPLETED,tax,notes.trim().take(500),dueDate,branchId = branchId, costCenterId = costCenterId, warehouseId = warehouseId)
        val nextCash=if(fxPlan!=null&&paidAmount>0)cashFx.append(fx,"YER",cashFx.nextId(),fxPlan.terms.code,CurrencyCashKind.SALE_INVOICE,
            fxPlan.terms.paid,timestamp,"",true,voucherRate=fxPlan.terms.rate,invoiceId=invoiceId)?:return false else cashFx
        val entry=if(fxPlan==null)JournalEntry("JE-$invoiceId",timestamp,"فاتورة مبيعات رقم $invoiceId",lines)
            else invoiceFxJournal(doc,fxPlan.terms,if(paidAmount>0)nextCash.movements.last()else null)
        val batch=if(totalCost>0L)listOf(entry,JournalEntry("JE-COGS-$invoiceId",timestamp,"إثبات تكلفة مبيعات $invoiceId",cogsLines))else listOf(entry)
        val success=postAsAll(batch)
        if(success){
            if(customer!=null&&newBalance!=null)contactRows[contacts.indexOf(customer)]=customer.copy(balance=newBalance)
            for((index,product) in changedProducts)productRows[index]=product
            invoiceRows.add(doc)
            if(fxPlan!=null){invoiceFxRows=invoiceFxRows+fxPlan.terms;cashFx=nextCash}
            return true
        }
        return false
    }

    fun processPurchase(supplierId: String, supplierName: String, items: List<InvoiceItem>, paidAmount: Money, funds: FundsAccount = FundsAccount.CASH, notes: String = "", dueDate: Long? = null, branchId: String = "MAIN", costCenterId: String? = null, warehouseId: String = "MAIN"): Boolean = transact(BusinessAction.PURCHASE) { processPurchaseInternal(supplierId, supplierName, items, paidAmount, funds, notes = notes, dueDate = dueDate, branchId = branchId, costCenterId = costCenterId, warehouseId = warehouseId) }

    private fun processPurchaseInternal(supplierId: String, supplierName: String, items: List<InvoiceItem>, paidAmount: Money, funds: FundsAccount, externalId: String? = null, fxPlan:FxInvoicePlan?=null, notes: String = "", dueDate: Long? = null, branchId: String = "MAIN", costCenterId: String? = null, warehouseId: String = "MAIN"): Boolean {
        if (branchId != "MAIN" && branchRows.none { it.id == branchId }) return false
        if (costCenterId != null && costCenterRows.none { it.id == costCenterId }) return false
        if (warehouseId != "MAIN" && warehouseRows.none { it.id == warehouseId }) return false
        val base = fxPlan?.total ?: validTotal(items,externalId!=null) ?: return false
        // OYO-TAX-02: same helper the screens call, so the shown total is the posted total.
        val breakdown = if (fxPlan == null) taxBreakdown(base, 0L, base) ?: return false
            else InvoiceTotals(base, 0L, base, 0L, base, base)
        val tax = breakdown.tax
        val total = breakdown.total
        val netCost = breakdown.netOfTax
        if (total < 0L || netCost < 0L) return false
        if (paidAmount < 0L || paidAmount > total) return false
        if (fxPlan==null && paidAmount > 0L && paidAmount > fundsBalance(funds)) return false
        val supplier = contacts.find { it.id == supplierId && it.type == Contact.ContactType.SUPPLIER } ?: return false
        val purchaseAdvance = if (total - paidAmount > 0L && fxPlan == null) advanceFor(supplier.id, total - paidAmount, supplier = true) else 0L
        val newBalance = try { checkedAdd(supplier.balance, total - paidAmount - purchaseAdvance) } catch (_: ArithmeticException) { return false }
        val changedProducts = mutableMapOf<Int, Product>()
        for (item in items) {
            val index = products.indexOfFirst { it.id == item.productId }
            if (index < 0) return false
            val product = products[index]
            val oldQuantity = units(product.stockQuantity) ?: return false
            val received = units(item.quantity) ?: return false
            val newQuantity = oldQuantity + received
            if (newQuantity <= 0L || newQuantity > 1_000_000_000_000L) return false
            val itemCost = if (netCost == base) item.total else (prorate(item.total, netCost, base) ?: return false)
            val value = try { checkedAdd(product.inventoryValue, itemCost) } catch (_: ArithmeticException) { return false }
            val average = prorate(value, 1000L, newQuantity) ?: return false
            changedProducts[index] = product.copy(
                stockQuantity = newQuantity / 1000.0,
                buyPrice = average,
                inventoryValue = value
            )
        }
        val invoiceId = externalId ?: "PUR-${1000 + invoices.size + 1}"
        val timestamp = nowMillis()

        val lines = mutableListOf<JournalLine>()
        lines.add(JournalLine(AccountingEngine.ACC_INVENTORY, "المخزون والبضائع", netCost, 0L))
        if (tax > 0L) lines.add(JournalLine(AccountingEngine.ACC_TAX_INPUT, "ضريبة مدخلات", tax, 0L))

        if (paidAmount > 0L) {
            lines.add(JournalLine(funds.accountId, funds.title, 0L, paidAmount))
        }
        val remaining = total - paidAmount
        if (remaining - purchaseAdvance > 0L) {
            lines.add(JournalLine(AccountingEngine.ACC_SUPPLIERS, "الموردون والدائنون", 0L, remaining - purchaseAdvance))
        }
        if (purchaseAdvance > 0L) {
            lines.add(JournalLine(AccountingEngine.ACC_ADVANCE_SUPPLIER, "دفعات مقدمة لدى الموردين", 0L, purchaseAdvance))
        }

        val doc=Invoice(invoiceId,Invoice.InvoiceType.PURCHASE,supplierId,supplierName,
            items.map{it.copy(postedCost=it.total)},total,paidAmount,0L,timestamp,Invoice.InvoiceStatus.COMPLETED,tax,notes.trim().take(500),dueDate,branchId = branchId, costCenterId = costCenterId, warehouseId = warehouseId)
        val nextCash=if(fxPlan!=null&&paidAmount>0)cashFx.append(fx,"YER",cashFx.nextId(),fxPlan.terms.code,CurrencyCashKind.PURCHASE_INVOICE,
            fxPlan.terms.paid,timestamp,"",true,voucherRate=fxPlan.terms.rate,invoiceId=invoiceId)?:return false else cashFx
        val entry=if(fxPlan==null)JournalEntry("JE-$invoiceId",timestamp,"فاتورة مشريات رقم $invoiceId",lines)
            else invoiceFxJournal(doc,fxPlan.terms,if(paidAmount>0)nextCash.movements.last()else null)
        val success=postAs(entry)
        if(success){
            contactRows[contacts.indexOf(supplier)]=supplier.copy(balance=newBalance)
            for((index,product) in changedProducts)productRows[index]=product
            invoiceRows.add(doc)
            if(fxPlan!=null){invoiceFxRows=invoiceFxRows+fxPlan.terms;cashFx=nextCash}
            return true
        }
        return false
    }

    /** Close all currently posted nominal balances at the requested cutoff.
     * No future-dated activity may exist beyond that cutoff. The close is
     * append-only and does not change physical stock, debts, or cash.
     */
    fun closeFinancialPeriod(cutoffMillis: Long): Boolean = transact(BusinessAction.CLOSE) {
        if (cutoffMillis < 0L || cutoffMillis <= closedThrough || cutoffMillis > nowMillis()) return@transact false
        if (ledger.getJournalEntries().any { it.timestamp > cutoffMillis } ||
            stockTransfers.any { it.timestamp > cutoffMillis }) return@transact false
        if (auditBusiness().any { it.severity == AuditSeverity.ERROR }) return@transact false
        val nominal = ledger.getAccounts().filter {
            it.type == Account.AccountType.REVENUE || it.type == Account.AccountType.EXPENSE
        }
        val lines = mutableListOf<JournalLine>()
        var debit = 0L
        var credit = 0L
        for (account in nominal) {
            if (account.balance == 0L) continue
            val magnitude = if (account.balance < 0L)
                com.oyoplast.myoyobusinessapp.engine.checkedSubtract(0L, account.balance) else account.balance
            val debitSide = (account.type == Account.AccountType.REVENUE) == (account.balance > 0L)
            val line = if (debitSide) JournalLine(account.id, "", magnitude, 0L)
                else JournalLine(account.id, "", 0L, magnitude)
            lines.add(line)
            debit = checkedAdd(debit, line.debit)
            credit = checkedAdd(credit, line.credit)
        }
        if (debit > credit) lines.add(JournalLine(AccountingEngine.ACC_RETAINED_EARNINGS, "", 0L, debit - credit))
        if (credit > debit) lines.add(JournalLine(AccountingEngine.ACC_RETAINED_EARNINGS, "", credit - debit, 0L))
        if (lines.isEmpty()) return@transact false
        if (!postAs(JournalEntry("CLOSE-" + cutoffMillis, cutoffMillis,
                "إقفال حسابات الإيرادات والمصروفات", lines))) return@transact false
        closedThrough = cutoffMillis
        true
    }

    /** Monotonic posting lock, not a year-end transfer of profit to retained earnings. */
    fun lockPeriodThrough(cutoffMillis: Long): Boolean = transact(BusinessAction.CLOSE) {
        if (cutoffMillis < 0L || cutoffMillis <= closedThrough ||
            cutoffMillis >= nowMillis()) false
        else { closedThrough = cutoffMillis; true }
    }

    private fun linkedReturns(invoiceId: String): List<Invoice> = invoices.filter {
        (it.type == Invoice.InvoiceType.SALE_RETURN || it.type == Invoice.InvoiceType.PURCHASE_RETURN) &&
            (it.id == "RET-" + invoiceId || it.id.startsWith("RET-P-" + invoiceId + "-"))
    }

    fun remainingReturnQuantity(invoiceId: String, productId: String): Double {
        val original = invoices.find { it.id == invoiceId } ?: return 0.0
        val item = original.items.find { it.productId == productId } ?: return 0.0
        val originalUnits = units(item.quantity) ?: return 0.0
        val returned = linkedReturns(invoiceId).flatMap { it.items }.filter { it.productId == productId }
            .fold(0L) { sum, line -> checkedAdd(sum, units(line.quantity) ?: error("Invalid return quantity")) }
        return (originalUnits - returned).coerceAtLeast(0L) / 1000.0
    }

    fun isFullyReturned(invoiceId: String): Boolean {
        val invoice = invoices.find { it.id == invoiceId } ?: return false
        return invoice.items.isNotEmpty() && invoice.items.all { remainingReturnQuantity(invoiceId, it.productId) == 0.0 }
    }

    fun returnInvoice(invoiceId: String): Boolean = transact(BusinessAction.RETURN) {
        val original = invoices.find { it.id == invoiceId } ?: return@transact false
        val remaining = original.items.associate { it.productId to remainingReturnQuantity(invoiceId, it.productId) }
            .filterValues { it > 0.0 }
        returnInvoiceInternal(invoiceId, remaining, "RET-" + invoiceId)
    }

    /** OYO-ADV-01 (B8): money a party has paid beyond every document they hold.
     * Derived, never stored: receipts minus what the party was ever billed. */
    private fun advanceFor(contactId: String, upTo: Long, supplier: Boolean = false): Long {
        val receipt = if (supplier) Voucher.VoucherType.PAYMENT else Voucher.VoucherType.RECEIPT
        val primary = if (supplier) Invoice.InvoiceType.PURCHASE else Invoice.InvoiceType.SALE
        val mirrored = if (supplier) Invoice.InvoiceType.PURCHASE_RETURN else Invoice.InvoiceType.SALE_RETURN
        var received = 0L
        for (voucher in vouchers) {
            if (voucher.contactId != contactId || voucher.type != receipt) continue
            received = try { checkedAdd(received, voucher.amount) } catch (_: ArithmeticException) { return 0L }
        }
        var billed = 0L
        for (invoice in invoices) {
            if (invoice.contactId != contactId || invoice.status != Invoice.InvoiceStatus.COMPLETED) continue
            val debt = (invoice.totalAmount - invoice.paidAmount).coerceAtLeast(0L)
            billed = try {
                when (invoice.type) {
                    primary -> checkedAdd(billed, debt)
                    mirrored -> checkedSubtract(billed, debt)
                    else -> billed
                }
            } catch (_: ArithmeticException) { return 0L }
        }
        val available = received - billed
        return if (available <= 0L) 0L else minOf(available, upTo)
    }

    /** OYO-ALLOC-01: the till a voucher moved, read back from its journal entry.
     * Ambiguous or missing entries return null so the amount is never promised for refund. */
    private fun voucherFundsAccount(voucher: Voucher, entries: Map<String, JournalEntry>): String? {
        val entry = entries["JE-VCH-" + voucher.id] ?: return null
        val receipt = voucher.type == Voucher.VoucherType.RECEIPT
        val accounts = FundsAccount.entries.map { it.accountId }.toSet()
        val hits = entry.lines.filter { line ->
            line.accountId in accounts && (if (receipt) line.debit else line.credit) == voucher.amount
        }.map { it.accountId }.distinct()
        return hits.singleOrNull()
    }

    /** Receipts and payments allocated to one document, oldest money first. */
    private fun settlementLines(invoice: Invoice): List<SettlementLine> {
        val journal = ledger.getJournalEntries()
        val entries = journal.filter { it.id.startsWith("JE-VCH-") }.associateBy { it.id }
        return SettlementAllocation.byInvoice(invoices, vouchers, invoice.type == Invoice.InvoiceType.SALE,
            { voucherFundsAccount(it, entries) }, journal)[invoice.id].orEmpty()
    }

    /** How much of a returned share goes back out of funds, per till, oldest money first.
     * Cumulative so repeated partial returns cannot refund more than the money received.
     * Returns the credit note refund map, or null when the refund source is not traceable. */
    private fun refundShares(
        invoice: Invoice, settlements: List<SettlementLine>, invoiceFunds: String?,
        priorNet: Long, cumulativeNet: Long,
    ): Map<String, Long>? {
        val total = invoice.totalAmount
        if (total <= 0L || priorNet < 0L || cumulativeNet < priorNet || cumulativeNet > total) return null
        val segments = mutableListOf<Pair<String, Long>>()
        if (invoice.paidAmount > 0L) {
            val account = invoiceFunds ?: return null
            segments.add(account to invoice.paidAmount)
        }
        settlements.forEach { segments.add(it.fundsAccountId to it.amount) }
        var received = 0L
        for ((account, amount) in segments) {
            if (account.isBlank() || amount <= 0L || received > Long.MAX_VALUE - amount) return null
            received += amount
        }
        if (received > total) return null
        val now = prorate(received, cumulativeNet, total) ?: return null
        val was = prorate(received, priorNet, total) ?: return null
        if (now < was || now > received) return null
        if (now == was) return emptyMap()
        if (segments.isEmpty()) return null
        val out = LinkedHashMap<String, Long>()
        var before = 0L
        for ((account, amount) in segments) {
            // Refund the oldest money first: each till gives back only what falls inside it.
            val share = (now - before).coerceIn(0L, amount) - (was - before).coerceIn(0L, amount)
            before += amount
            if (share < 0L) return null
            if (share > 0L) out[account] = (out[account] ?: 0L) + share
        }
        return out.takeIf { it.values.fold(0L) { sum, value -> checkedAdd(sum, value) } == now - was }
    }

    /** Partial returns use cumulative allocation so the last return absorbs rounding.
     * A retry must carry the same request ID; invoice and ledger are saved together.
     */
    fun returnInvoicePart(requestId: String, invoiceId: String, quantities: Map<String, Double>): Boolean = transact(BusinessAction.RETURN) {
        if (requestId.isBlank() || requestId.length > 18 || requestId.any { it !in '0'..'9' }) return@transact false
        returnInvoiceInternal(invoiceId, quantities, "RET-P-" + invoiceId + "-" + requestId)
    }

    /** OYO-LIFECYCLE-01 (B6): cancel a document nothing has been settled or returned against.
     *  The original entry is mirrored, stock and party balance return, and the document stays in
     *  history as CANCELLED with its reason; a retry cannot post the reversal twice. */
    fun cancelInvoice(invoiceId: String, reason: String): Boolean = transact(BusinessAction.CANCEL) {
        val clean = reason.trim()
        if (clean.isEmpty() || clean.length > 200) return@transact false
        val original = invoices.find { it.id == invoiceId } ?: return@transact false
        if (original.type != Invoice.InvoiceType.SALE && original.type != Invoice.InvoiceType.PURCHASE) return@transact false
        val full = original.items.associate { it.productId to it.quantity }
        if (full.isEmpty() || full.size != original.items.size) return@transact false
        returnInvoiceInternal(invoiceId, full, "CANCEL-" + invoiceId, clean)
    }

    private fun returnInvoiceInternal(invoiceId: String, quantities: Map<String, Double>, id: String,
                                      cancelReason: String? = null): Boolean {
        val original = invoices.find { it.id == invoiceId } ?: return false
        if(invoiceCurrency(invoiceId)!=null)return false
        if (original.type != Invoice.InvoiceType.SALE && original.type != Invoice.InvoiceType.PURCHASE) return false
        if (original.status != Invoice.InvoiceStatus.COMPLETED || isFullyReturned(invoiceId) ||
            invoices.any { it.id == id } || quantities.isEmpty() || original.timestamp <= closedThrough) return false
        if (quantities.keys.any { key -> original.items.none { it.productId == key } }) return false
        val sale = original.type == Invoice.InvoiceType.SALE
        val journal = ledger.getJournalEntries()
        val originalEntryIndex = journal.indexOfFirst { it.id == "JE-" + invoiceId }
        if (originalEntryIndex < 0) return false
        val originalEntry = journal[originalEntryIndex]
        val originalCost = journal.find { it.id == "JE-COGS-" + invoiceId }?.lines
            ?.filter { it.accountId == AccountingEngine.ACC_PURCHASES }
            ?.fold(0L) { sum, line -> checkedAdd(sum, line.debit) } ?: 0L
        val prior = linkedReturns(invoiceId)
        if (cancelReason != null && (prior.isNotEmpty() || settlementLines(original).isNotEmpty())) return false
        val originalGross = validTotal(original.items,original.id.startsWith("OC:")) ?: return false
        val priorGross = prior.flatMap { it.items }.fold(0L) { sum, item -> checkedAdd(sum, item.total) }
        val priorNet = prior.fold(0L) { sum, inv -> checkedAdd(sum, inv.totalAmount) }
        val originalDebt = original.totalAmount - original.paidAmount
        val contact = original.contactId?.let { cid -> contacts.find { it.id == cid } ?: return false }
        // OYO-ALLOC-01: local receipts are allocated to documents (FIFO), so a settled invoice can
        // be returned and refunded into the till that actually received the money. Foreign-currency
        // settlements still move only the party balance, so those books stay ambiguous and refused.
        if (originalDebt > 0L) {
            val laterIds = journal.drop(originalEntryIndex + 1).map { it.id }.toSet()
            if (cashFx.movements.any { it.settlement?.partyId == original.contactId && "FXCASH-" + it.id in laterIds }) return false
        }
        val changed = mutableMapOf<Int, Product>()
        val returnedItems = mutableListOf<InvoiceItem>()
        var gross = 0L
        var returnedCost = 0L
        for (item in original.items) {
            val requested = quantities[item.productId] ?: continue
            val quantity = units(requested) ?: return false
            val full = units(item.quantity) ?: return false
            val previous = prior.flatMap { it.items }.filter { it.productId == item.productId }
            val already = previous.fold(0L) { sum, line -> checkedAdd(sum, units(line.quantity) ?: return false) }
            if (quantity <= 0L || already > full || quantity > full - already) return false
            val cumulative = already + quantity
            val priorLineGross = previous.fold(0L) { sum, line -> checkedAdd(sum, line.total) }
            val lineGross = (prorate(item.total, cumulative, full) ?: return false) - priorLineGross
            val historical = if (!sale) item.total else item.postedCost
                ?: if (original.items.size == 1) originalCost else return false
            val priorCost = previous.fold(0L) { sum, line -> checkedAdd(sum, line.postedCost ?: return false) }
            val cost = (prorate(historical, cumulative, full) ?: return false) - priorCost
            if (lineGross < 0L || cost < 0L) return false
            val index = products.indexOfFirst { it.id == item.productId }
            if (index < 0 || changed.containsKey(index)) return false
            val product = products[index]
            val current = units(product.stockQuantity) ?: return false
            val nextQuantity: Long
            val nextValue: Long
            if (sale) {
                nextQuantity = current + quantity
                if (nextQuantity > 1_000_000_000_000L) return false
                nextValue = checkedAdd(product.inventoryValue, cost)
            } else {
                if (quantity > warehouseUnits(product.id, "MAIN") || prorate(product.inventoryValue, quantity, current) != cost) return false
                nextQuantity = current - quantity
                nextValue = product.inventoryValue - cost
            }
            val average = if (nextQuantity == 0L) product.buyPrice
                else prorate(nextValue, 1000L, nextQuantity) ?: return false
            changed[index] = product.copy(stockQuantity = nextQuantity / 1000.0,
                inventoryValue = nextValue, buyPrice = average)
            returnedItems.add(item.copy(quantity = quantity / 1000.0, total = lineGross, postedCost = cost))
            gross = checkedAdd(gross, lineGross)
            returnedCost = checkedAdd(returnedCost, cost)
        }
        if (returnedItems.isEmpty()) return false
        val cumulativeGross = checkedAdd(priorGross, gross)
        if (cumulativeGross > originalGross) return false
        val cumulativeNet = prorate(original.totalAmount, cumulativeGross, originalGross) ?: return false
        val net = cumulativeNet - priorNet
        val priorTax = try { prior.fold(0L) { sum, inv -> checkedAdd(sum, inv.taxAmount) } } catch (_: ArithmeticException) { return false }
        val cumulativeTax = if (original.taxAmount > 0L)
            prorate(original.taxAmount, cumulativeGross, originalGross) ?: return false else 0L
        val tax = cumulativeTax - priorTax
        val amount = net - tax
        if (tax < 0L || amount <= 0L || gross < amount) return false
        val priorDiscount = try { prior.fold(0L) { sum, inv -> checkedAdd(sum, inv.discount) } } catch (_: ArithmeticException) { return false }
        val cumulativeDiscount = if (original.discount > 0L)
            prorate(original.discount, cumulativeGross, originalGross) ?: return false else 0L
        val discountPart = cumulativeDiscount - priorDiscount
        if (discountPart < 0L || discountPart > gross) return false
        val invoiceFunds = if (original.paidAmount > 0L) FundsAccount.entries.singleOrNull { a ->
            originalEntry.lines.any { it.accountId == a.accountId &&
                (if (sale) it.debit else it.credit) == original.paidAmount }
        }?.accountId else null
        val refunds = refundShares(original, settlementLines(original), invoiceFunds, priorNet, cumulativeNet)
            ?: return false
        val paid = refunds.values.fold(0L) { sum, value -> checkedAdd(sum, value) }
        val debt = net - paid
        if (paid < 0L || debt < 0L) return false
        if (debt > 0L && (contact == null || contact.balance < debt)) return false
        if (sale) for ((account, value) in refunds) {
            val funds = FundsAccount.entries.firstOrNull { it.accountId == account } ?: return false
            if (fundsBalance(funds) < value) return false
        }
        if (sale && checkedAdd(prior.flatMap { it.items }.fold(0L) { sum, line -> checkedAdd(sum, line.postedCost ?: return false) }, returnedCost) > originalCost) return false
        val lines = mutableListOf<JournalLine>()
        if (sale) {
            lines.add(JournalLine(AccountingEngine.ACC_SALES, "", amount + discountPart, 0L))
            if (discountPart > 0L) lines.add(JournalLine(AccountingEngine.ACC_DISCOUNT_ALLOWED, "", 0L, discountPart))
            if (tax > 0L) lines.add(JournalLine(AccountingEngine.ACC_TAX_PAYABLE, "", tax, 0L))
            refunds.forEach { (account, value) -> lines.add(JournalLine(account, "", 0L, value)) }
            if (debt > 0L) lines.add(JournalLine(AccountingEngine.ACC_CUSTOMERS, "", 0L, debt))
        } else {
            lines.add(JournalLine(AccountingEngine.ACC_INVENTORY, "", 0L, amount))
            if (tax > 0L) lines.add(JournalLine(AccountingEngine.ACC_TAX_INPUT, "", 0L, tax))
            refunds.forEach { (account, value) -> lines.add(JournalLine(account, "", value, 0L)) }
            if (debt > 0L) lines.add(JournalLine(AccountingEngine.ACC_SUPPLIERS, "", debt, 0L))
        }
        if (!sale && returnedCost != amount) return false
        val timestamp = nowMillis()
        val description = if (cancelReason != null) "إلغاء الفاتورة " + invoiceId + " — " + cancelReason
            else "مرتجع الفاتورة " + invoiceId
        val entries = mutableListOf(JournalEntry("JE-" + id, timestamp, description, lines))
        if (sale && returnedCost > 0L) entries.add(JournalEntry("JE-" + id + "-COGS", timestamp, description,
            listOf(JournalLine(AccountingEngine.ACC_INVENTORY, "", returnedCost, 0L),
                JournalLine(AccountingEngine.ACC_PURCHASES, "", 0L, returnedCost))))
        if (!postAsAll(entries)) return false
        changed.forEach { (index, product) -> productRows[index] = product }
        if (contact != null && debt > 0L) contactRows[contacts.indexOf(contact)] = contact.copy(balance = contact.balance - debt)
        if (cancelReason != null) {
            invoiceRows[invoiceRows.indexOf(original)] = original.copy(status = Invoice.InvoiceStatus.CANCELLED,
                cancelReason = cancelReason, cancelledAt = timestamp)
        } else {
            invoiceRows.add(original.copy(id = id, type = if (sale) Invoice.InvoiceType.SALE_RETURN
                else Invoice.InvoiceType.PURCHASE_RETURN, items = returnedItems.toList(), totalAmount = net,
                paidAmount = paid, discount = discountPart, timestamp = timestamp, taxAmount = tax))
        }
        return true
    }

    /** Single-location stock count; reconcile at carrying cost, never rewrite an invoice. */
    fun adjustStockCount(requestId: String, productId: String, expectedQuantity: Double,
                         countedQuantity: Double, reason: String): Boolean = transact(BusinessAction.COUNT) {
        if (requestId.isBlank() || requestId.length > 100 || reason.isBlank() || reason.length > 240) return@transact false
        val index = products.indexOfFirst { it.id == productId }
        if (index < 0) return@transact false
        val product = products[index]
        val total = units(product.stockQuantity) ?: return@transact false
        val old = warehouseUnits(product.id, "MAIN")
        val expected = units(expectedQuantity) ?: return@transact false
        val counted = units(countedQuantity) ?: return@transact false
        if (old != expected || old == counted) return@transact false
        val increase = counted > old
        val difference = if (increase) counted - old else old - counted
        val newTotal = if (increase) total + difference else total - difference
        if (newTotal > 1_000_000_000_000L) return@transact false
        val value = (if (total == 0L) prorate(product.buyPrice, difference, 1000L)
            else prorate(product.inventoryValue, difference, total)) ?: return@transact false
        if (value <= 0L) return@transact false
        val newValue = if (increase) checkedAdd(product.inventoryValue, value) else product.inventoryValue - value
        val average = if (newTotal == 0L) product.buyPrice else prorate(newValue, 1000L, newTotal) ?: return@transact false
        val debit = if (increase) AccountingEngine.ACC_INVENTORY else AccountingEngine.ACC_EXPENSES
        val credit = if (increase) AccountingEngine.ACC_OTHER_INCOME else AccountingEngine.ACC_INVENTORY
        val description = "تسوية جرد: " + product.id + " — " + product.name +
            " (" + expectedQuantity + " إلى " + countedQuantity + ") — " + reason.trim()
        if (!postAs(JournalEntry("COUNT-" + requestId, nowMillis(),
                description, listOf(JournalLine(debit, "", value, 0L), JournalLine(credit, "", 0L, value))))) return@transact false
        productRows[index] = product.copy(stockQuantity = newTotal / 1000.0, inventoryValue = newValue, buyPrice = average)
        true
    }

    // Inventory value and average cost stay consolidated for one legal entity.
    // Secondary warehouses are quantities allocated from the existing product total.
    private fun allocations(movements: List<StockTransfer>): Map<Pair<String, String>, Long> {
        val result = mutableMapOf<Pair<String, String>, Long>()
        for (movement in movements) {
            if (movement.fromId != "MAIN") {
                val key = movement.productId to movement.fromId
                val old = result[key] ?: 0L
                require(old >= movement.quantityMilli) { "Negative warehouse stock" }
                result[key] = old - movement.quantityMilli
            }
            if (movement.toId != "MAIN") {
                val key = movement.productId to movement.toId
                result[key] = checkedAdd(result[key] ?: 0L, movement.quantityMilli)
            }
        }
        return result
    }

    private fun validateWarehouseState(state: BusinessSnapshot) {
        val ids = state.warehouses.map { it.id }
        require(ids.distinct().size == ids.size && ids.none { it.isBlank() || it == "MAIN" })
        require(state.warehouses.all { it.name.isNotBlank() })
        val valid = ids.toSet() + "MAIN"
        val productsById = state.products.associateBy { it.id }
        require(state.stockTransfers.map { it.id }.distinct().size == state.stockTransfers.size)
        require(state.stockTransfers.all { it.id.isNotBlank() && it.productId in productsById &&
            it.fromId in valid && it.toId in valid && it.fromId != it.toId &&
            it.quantityMilli in 1L..1_000_000_000_000L && it.reason.isNotBlank() && it.timestamp >= 0L })
        val allocated = allocations(state.stockTransfers)
        for (product in state.products) {
            val reserved = allocated.filterKeys { it.first == product.id }.values.fold(0L, ::checkedAdd)
            require(reserved <= (units(product.stockQuantity) ?: error("Invalid stock"))) { "Warehouse stock exceeds total" }
        }
    }

    /** OYO-WH-01: what a warehouse holds = transfers into it + its own invoices' movements.
     *  MAIN is whatever the book still has after the other warehouses' shares. */
    private fun warehouseUnits(productId: String, warehouseId: String): Long {
        val product = products.find { it.id == productId } ?: return 0L
        val total = units(product.stockQuantity) ?: 0L
        val allocated = allocations(transferRows)
        fun held(id: String): Long {
            var sum = allocated[productId to id] ?: 0L
            for (invoice in invoiceRows) {
                if (invoice.status != Invoice.InvoiceStatus.COMPLETED || invoice.warehouseId != id) continue
                for (item in invoice.items) if (item.productId == productId) {
                    val qty = units(item.quantity) ?: 0L
                    sum += when (invoice.type) {
                        Invoice.InvoiceType.PURCHASE, Invoice.InvoiceType.SALE_RETURN -> qty
                        Invoice.InvoiceType.SALE, Invoice.InvoiceType.PURCHASE_RETURN -> -qty
                    }
                }
            }
            return sum
        }
        if (warehouseId == "MAIN") {
            var others = 0L
            for (w in warehouseRows) others += held(w.id).coerceAtLeast(0L)
            return total - others
        }
        return held(warehouseId)
    }

    fun warehouseQuantity(productId: String, warehouseId: String): Double =
        warehouseUnits(productId, warehouseId) / 1000.0

    fun addWarehouse(id: String, name: String): Boolean = transact(BusinessAction.WAREHOUSE) {
        if (id.isBlank() || id.length > 80 || name.isBlank() || name.length > 120 ||
            warehouses.any { it.id == id || it.name.equals(name.trim(), ignoreCase = true) }) false
        else { warehouseRows.add(Warehouse(id, name.trim())); true }
    }

    /** Transfer completed physical movement; no sale, revenue, expense, or new GL entry. */
    fun transferStock(requestId: String, productId: String, fromId: String, toId: String,
                      quantity: Double, reason: String): Boolean = transact(BusinessAction.STOCK_TRANSFER) {
        val qty = units(quantity) ?: return@transact false
        if (requestId.isBlank() || requestId.length > 100 || qty <= 0L ||
            reason.isBlank() || reason.length > 240 || fromId == toId ||
            warehouses.none { it.id == fromId } || warehouses.none { it.id == toId } ||
            products.none { it.id == productId } || transferRows.any { it.id == requestId } ||
            qty > warehouseUnits(productId, fromId)) return@transact false
        val time = nowMillis()
        if (time <= closedThrough || time < 0L) return@transact false
        transferRows.add(StockTransfer(requestId, productId, fromId, toId, qty, time, reason.trim()))
        true
    }

    enum class FundsAccount(val accountId: String, val title: String) {
        CASH(AccountingEngine.ACC_CASH, "الصندوق الرئيسي"),
        WALLET(AccountingEngine.ACC_WALLET, "المحفظة الإلكترونية"),
        BANK(AccountingEngine.ACC_BANK, "الحساب البنكي")
    }

    fun fundsBalance(account: FundsAccount): Money =
        accountingEngine.getAccounts().single { it.id == account.accountId }.balance

    val cashBalance: Money get() = fundsBalance(FundsAccount.CASH)

    fun fundsJournal(account: FundsAccount): List<JournalEntry> =
        accountingEngine.getJournalEntries().filter { entry ->
            entry.lines.any { it.accountId == account.accountId }
        }

    fun cashJournal(): List<JournalEntry> = fundsJournal(FundsAccount.CASH)

    enum class CashKind { CAPITAL_DEPOSIT, OTHER_INCOME, EXPENSE, OWNER_WITHDRAWAL }

    fun postCash(requestId: String, kind: CashKind, amount: Money, note: String, category: String? = null): Boolean =
        postFunds(requestId, FundsAccount.CASH, kind, amount, note, category)

    // This records a financial movement; it never calls a bank or wallet provider.
    // OYO-CHART-01: an expense may name one operating category; unknown codes fall back to 502.
    fun postFunds(requestId: String, account: FundsAccount, kind: CashKind, amount: Money, note: String,
                  category: String? = null): Boolean =
        transact(BusinessAction.FUNDS) {
            if (!validFundsRequest(requestId, amount, note)) false
            else {
                val outgoing = kind == CashKind.EXPENSE || kind == CashKind.OWNER_WITHDRAWAL
                if (outgoing && amount > fundsBalance(account)) false
                else {
                    val counterpart = when (kind) {
                        CashKind.CAPITAL_DEPOSIT -> AccountingEngine.ACC_CAPITAL
                        CashKind.OWNER_WITHDRAWAL -> AccountingEngine.ACC_DRAWINGS
                        CashKind.OTHER_INCOME -> AccountingEngine.ACC_OTHER_INCOME
                        CashKind.EXPENSE -> OyoChart.expenseAccount(category)
                            ?: customExpenseAccount(category) ?: AccountingEngine.ACC_EXPENSES
                    }
                    val categoryName = if (kind == CashKind.EXPENSE)
                        OyoChart.expenseCategories.firstOrNull { it.code == counterpart }?.name
                            ?: customAccountRows.firstOrNull { it.code == counterpart }?.name else null
                    val title = when (kind) {
                        CashKind.CAPITAL_DEPOSIT -> "إيداع رأس مال"
                        CashKind.OTHER_INCOME -> "إيراد آخر"
                        CashKind.EXPENSE -> "مصروف تشغيلي"
                        CashKind.OWNER_WITHDRAWAL -> "مسحوبات المالك"
                    }
                    val debit = if (outgoing) counterpart else account.accountId
                    val credit = if (outgoing) account.accountId else counterpart
                    postFundsEntry("CASH-" + requestId, title + (categoryName?.let { " ($it)" } ?: "") + " — " + note.trim(),
                        debit, credit, amount)
                }
            }
        }

    // One balanced entry, one durable commit. No revenue or expense is recognized.
    fun transferFunds(requestId: String, from: FundsAccount, to: FundsAccount,
                      amount: Money, note: String): Boolean = transact(BusinessAction.FUNDS_TRANSFER) {
        if (!validFundsRequest(requestId, amount, note) || from == to || amount > fundsBalance(from)) false
        else postFundsEntry("TRF-" + requestId,
            "تحويل داخلي: " + from.title + " إلى " + to.title + " — " + note.trim(),
            to.accountId, from.accountId, amount)
    }

    private fun validFundsRequest(requestId: String, amount: Money, note: String): Boolean =
        requestId.isNotBlank() && requestId.length <= 100 && amount > 0L &&
            note.isNotBlank() && note.length <= 240

    private fun postFundsEntry(id: String, description: String, debit: String, credit: String, amount: Money): Boolean {
        val posted = postAs(JournalEntry(id, nowMillis(),
            description, listOf(JournalLine(debit, "", amount, 0L), JournalLine(credit, "", 0L, amount))))
        if (posted) {
            val refreshed = AccountingEngine(ledger.getAccounts().map { it.copy(balance = 0L) })
            check(refreshed.postEntries(ledger.getJournalEntries()))
            ledger = refreshed
        }
        return posted
    }

    internal fun reverseConnect(original:String, reversal:String, amountYER:Long):Boolean {
        if(!original.startsWith("OC:") || demoRole!=DemoRole.OWNER || amountYER !in 1L..1_000_000_000_000L)return false
        return transact(BusinessAction.BACKUP) {
            val old=vouchers.singleOrNull { it.id==original } ?: return@transact false
            val index=contacts.indexOfFirst { it.id==old.contactId }
            val entries=ledger.getJournalEntries()
            val id="REV-$original"
            if(index<0 || old.amount!=amountYER*100 || entries.any { it.id==id })return@transact false
            val entry=entries.singleOrNull { it.id=="JE-VCH-$original" } ?: return@transact false
            val fund=FundsAccount.entries.singleOrNull { f -> entry.lines.any { it.accountId==f.accountId } } ?: return@transact false
            if(old.type==Voucher.VoucherType.RECEIPT && fundsBalance(fund)<old.amount)return@transact false
            val reverse=JournalEntry(id,nowMillis(),"عكس $original • $reversal",entry.lines.map { it.copy(debit=it.credit,credit=it.debit) },currency=entry.currency,originalAmount=entry.originalAmount)
            if(!postAs(reverse))return@transact false
            val party=contacts[index]
            contactRows[index]=party.copy(balance=checkedAdd(party.balance,old.amount))
            true
        }
    }

    /** OYO-PAY-01 (B9): staff records. Salary terms are money, never derived from history. */
    fun addEmployee(employee: Employee): Boolean = transact(BusinessAction.PAYROLL) {
        val name = employee.name.trim()
        if (employee.id.isBlank() || employee.id.length > 60 || name.isEmpty() || name.length > 120) return@transact false
        if (employee.phone.length > 30 || employee.baseSalary <= 0L || employee.allowances < 0L || employee.deductions < 0L) return@transact false
        if (employees.any { it.id == employee.id }) return@transact false
        if (employee.baseSalary > 1_000_000_000_000L || employee.allowances > 1_000_000_000_000L || employee.deductions > employee.baseSalary + employee.allowances) return@transact false
        employeeRows.add(employee.copy(name = name))
        true
    }

    fun updateEmployee(employee: Employee): Boolean = transact(BusinessAction.PAYROLL) {
        val index = employees.indexOfFirst { it.id == employee.id }
        if (index < 0) return@transact false
        val name = employee.name.trim()
        if (name.isEmpty() || name.length > 120 || employee.phone.length > 30) return@transact false
        if (employee.baseSalary <= 0L || employee.allowances < 0L || employee.deductions < 0L) return@transact false
        if (employee.deductions > employee.baseSalary + employee.allowances) return@transact false
        employeeRows[index] = employee.copy(name = name)
        true
    }

    /** Accrues one month for one employee: expense the gross, hold net and deductions as liabilities.
     *  The id is the month plus the employee, so the same month can never be accrued twice. */
    fun accruePayroll(employeeId: String, month: String): Boolean = transact(BusinessAction.PAYROLL) {
        val employee = employees.find { it.id == employeeId && it.active } ?: return@transact false
        if (!validPayrollMonth(month)) return@transact false
        val id = "PAY-" + month + "-" + employee.id
        if (payrollRuns.any { it.id == id }) return@transact false
        val gross = try { checkedAdd(employee.baseSalary, employee.allowances) } catch (_: ArithmeticException) { return@transact false }
        val deductions = employee.deductions
        if (gross <= 0L || deductions > gross) return@transact false
        val net = gross - deductions
        val lines = mutableListOf(JournalLine(AccountingEngine.ACC_SALARIES, "رواتب وأجور", gross, 0L))
        if (net > 0L) lines.add(JournalLine(AccountingEngine.ACC_SALARIES_PAYABLE, "رواتب مستحقة", 0L, net))
        if (deductions > 0L) lines.add(JournalLine(AccountingEngine.ACC_DEDUCTIONS_PAYABLE, "استقطاعات مستحقة", 0L, deductions))
        val timestamp = nowMillis()
        if (!postAs(JournalEntry("JE-" + id, timestamp, "استحقاق راتب " + employee.name + " لشهر " + month, lines))) return@transact false
        payrollRows.add(PayrollRun(id, employee.id, employee.name, month, gross, deductions, net, timestamp))
        true
    }

    /** Pays an accrued month out of one fund. Paying twice is refused by the run flag. */
    fun payPayrollRun(runId: String, funds: FundsAccount = FundsAccount.CASH): Boolean = transact(BusinessAction.PAYROLL) {
        val run = payrollRuns.find { it.id == runId } ?: return@transact false
        if (run.paid || run.net <= 0L) return@transact false
        if (fundsBalance(funds) < run.net) return@transact false
        val timestamp = nowMillis()
        if (!postAs(JournalEntry("JE-PAYF-" + run.id, timestamp, "صرف راتب " + run.employeeName + " لشهر " + run.month,
                listOf(JournalLine(AccountingEngine.ACC_SALARIES_PAYABLE, "رواتب مستحقة", run.net, 0L),
                    JournalLine(funds.accountId, funds.title, 0L, run.net))))) return@transact false
        payrollRows[payrollRows.indexOf(run)] = run.copy(paid = true, paidAt = timestamp)
        true
    }

    /** OYO-ASSET-01 (B10): buy an asset at cost out of one fund: Dr 150 / Cr fund, then register it. */
    fun addFixedAsset(asset: FixedAsset, funds: FundsAccount = FundsAccount.CASH): Boolean = transact(BusinessAction.ASSET) {
        val name = asset.name.trim()
        if (asset.id.isBlank() || asset.id.length > 60 || name.isEmpty() || name.length > 120) return@transact false
        if (asset.cost <= 0L || asset.lifeMonths <= 0 || asset.lifeMonths > 600) return@transact false
        if (asset.salvage < 0L || asset.salvage >= asset.cost || asset.monthly <= 0L) return@transact false
        if (fixedAssets.any { it.id == asset.id }) return@transact false
        if (fundsBalance(funds) < asset.cost) return@transact false
        val clean = asset.copy(name = name, purchaseDate = if (asset.purchaseDate <= 0L) nowMillis() else asset.purchaseDate)
        if (!postAs(JournalEntry("JE-ASSET-" + clean.id, clean.purchaseDate, "شراء أصل " + name,
                listOf(JournalLine(AccountingEngine.ACC_FIXED_ASSETS, "أصول ثابتة", asset.cost, 0L),
                    JournalLine(funds.accountId, funds.title, 0L, asset.cost))))) return@transact false
        assetRows.add(clean)
        true
    }

    /** OYO-STORE-01 (B14 step 1): size. Browsers cap localStorage near 5M UTF-16 units; the encoded
     *  book is what gets written on every action, so the owner needs to know how close it is. */
    fun snapshotSize(): Int = BusinessSnapshotCodec.encode(snapshot()).length

    fun assetAccumulated(assetId: String): Long = accumulatedDepreciation(assetId)

    private var depreciationIndexSize = -1
    private var depreciationIndex: Map<String, Long> = emptyMap()

    /** Accumulated depreciation of every asset in one pass. The journal is append-only, so the
     *  index is rebuilt only when its length changes; screens asking per asset stay linear. */
    private fun accumulatedDepreciation(assetId: String): Long {
        val entries = ledger.getJournalEntries()
        if (entries.size != depreciationIndexSize) {
            val totals = HashMap<String, Long>()
            for (entry in entries) {
                if (!entry.id.startsWith("JE-DEP-")) continue
                val asset = assetRows.firstOrNull { entry.id.endsWith("-" + it.id) }?.id ?: continue
                for (line in entry.lines) if (line.accountId == AccountingEngine.ACC_ACCUM_DEPRECIATION)
                    totals[asset] = checkedAdd(totals[asset] ?: 0L, line.credit)
            }
            depreciationIndex = totals
            depreciationIndexSize = entries.size
        }
        return depreciationIndex[assetId] ?: 0L
    }

    /** OYO-ASSET-01 (B10): one straight-line month, capped at the depreciable amount and never twice. */
    fun depreciateAsset(assetId: String, month: String): Boolean = transact(BusinessAction.ASSET) {
        val asset = fixedAssets.find { it.id == assetId && it.disposedAt == null } ?: return@transact false
        if (!validPayrollMonth(month)) return@transact false
        val entryId = "JE-DEP-" + month + "-" + asset.id
        if (ledger.getJournalEntries().any { it.id == entryId }) return@transact false
        val remaining = asset.depreciable - accumulatedDepreciation(asset.id)
        if (remaining <= 0L) return@transact false
        val amount = minOf(asset.monthly, remaining)
        if (!postAs(JournalEntry(entryId, nowMillis(), "إهلاك " + asset.name + " لشهر " + month,
                listOf(JournalLine(AccountingEngine.ACC_DEPRECIATION, "إهلاك", amount, 0L),
                    JournalLine(AccountingEngine.ACC_ACCUM_DEPRECIATION, "مجمع إهلاك الأصول", 0L, amount)))))
            return@transact false
        true
    }

    /** OYO-ASSET-01 (B10): scrap or sell an asset up to its book value. Cost and accumulated
     *  depreciation leave the books, proceeds go to a fund, and any shortfall is a loss (502). */
    fun disposeFixedAsset(assetId: String, proceeds: Money, funds: FundsAccount = FundsAccount.CASH): Boolean = transact(BusinessAction.ASSET) {
        val index = fixedAssets.indexOfFirst { it.id == assetId && it.disposedAt == null }
        if (index < 0 || proceeds < 0L) return@transact false
        val asset = fixedAssets[index]
        val accumulated = accumulatedDepreciation(asset.id)
        val bookValue = asset.cost - accumulated
        if (bookValue < 0L || proceeds > bookValue) return@transact false
        val lines = mutableListOf<JournalLine>()
        lines.add(JournalLine(AccountingEngine.ACC_ACCUM_DEPRECIATION, "مجمع إهلاك الأصول", accumulated, 0L))
        if (proceeds > 0L) lines.add(JournalLine(funds.accountId, funds.title, proceeds, 0L))
        lines.add(JournalLine(AccountingEngine.ACC_FIXED_ASSETS, "أصول ثابتة", 0L, asset.cost))
        val loss = bookValue - proceeds
        if (loss > 0L) lines.add(JournalLine(AccountingEngine.ACC_EXPENSES, "مصروفات عامة", loss, 0L))
        val timestamp = nowMillis()
        if (!postAs(JournalEntry("JE-DISP-" + asset.id, timestamp, "استبعاد أصل " + asset.name, lines))) return@transact false
        assetRows[index] = asset.copy(disposedAt = timestamp, proceeds = proceeds)
        true
    }

    /** OYO-BANK-01 (B11): register a cheque without moving money. */
    fun registerCheque(cheque: Cheque): Boolean = transact(BusinessAction.BANK) {
        val number = cheque.number.trim()
        if (cheque.id.isBlank() || cheque.id.length > 60 || number.isEmpty() || number.length > 40) return@transact false
        if (cheque.amount <= 0L || cheques.any { it.id == cheque.id }) return@transact false
        val funds = FundsAccount.entries.firstOrNull { it.accountId == cheque.bankAccount } ?: return@transact false
        if (funds == FundsAccount.CASH) return@transact false      // a cheque clears through a bank or wallet
        val contact = cheque.contactId?.let { id -> contacts.find { it.id == id } } ?: return@transact false
        if (cheque.incoming && contact.type != Contact.ContactType.CUSTOMER) return@transact false
        if (!cheque.incoming && contact.type != Contact.ContactType.SUPPLIER) return@transact false
        chequeRows.add(cheque.copy(number = number))
        true
    }

    /** OYO-BANK-01 (B11): the bank cleared the cheque, so the money finally moves. */
    fun clearCheque(chequeId: String): Boolean = transact(BusinessAction.BANK) {
        val index = chequeRows.indexOfFirst { it.id == chequeId && it.open }
        if (index < 0) return@transact false
        val cheque = chequeRows[index]
        val funds = FundsAccount.entries.firstOrNull { it.accountId == cheque.bankAccount } ?: return@transact false
        val contact = cheque.contactId?.let { id -> contacts.find { it.id == id } } ?: return@transact false
        val lines = mutableListOf<JournalLine>()
        if (cheque.incoming) {
            if (contact.balance < cheque.amount) return@transact false
            lines.add(JournalLine(funds.accountId, funds.title, cheque.amount, 0L))
            lines.add(JournalLine(AccountingEngine.ACC_CUSTOMERS, "", 0L, cheque.amount))
        } else {
            if (fundsBalance(funds) < cheque.amount) return@transact false
            lines.add(JournalLine(AccountingEngine.ACC_SUPPLIERS, "", cheque.amount, 0L))
            lines.add(JournalLine(funds.accountId, funds.title, 0L, cheque.amount))
        }
        val timestamp = nowMillis()
        if (!postAs(JournalEntry("JE-CHQ-" + cheque.id, timestamp,
                (if (cheque.incoming) "تحصيل شيك " else "صرف شيك ") + cheque.number, lines))) return@transact false
        contactRows[contacts.indexOf(contact)] = contact.copy(balance = contact.balance - cheque.amount)
        chequeRows[index] = cheque.copy(clearedAt = timestamp)
        true
    }

    /** OYO-BANK-01 (B11): a bounced cheque was never money, so it only closes the record. */
    fun returnCheque(chequeId: String, reason: String): Boolean = transact(BusinessAction.BANK) {
        val index = chequeRows.indexOfFirst { it.id == chequeId && it.open }
        if (index < 0) return@transact false
        val clean = reason.trim()
        if (clean.isEmpty() || clean.length > 200) return@transact false
        chequeRows[index] = chequeRows[index].copy(returnedAt = nowMillis(), returnReason = clean)
        true
    }

    /** OYO-BANK-01 (B11): compares the book balance with a statement, explained by open cheques. */
    fun reconcileBank(bankAccount: String, statementBalance: Money): BankReconciliation? {
        val funds = FundsAccount.entries.firstOrNull { it.accountId == bankAccount } ?: return null
        if (funds == FundsAccount.CASH || statementBalance < 0L) return null
        val open = cheques.filter { it.open && it.bankAccount == bankAccount }
        val outgoing = open.filter { !it.incoming }.fold(0L) { sum, c -> checkedAdd(sum, c.amount) }
        val incoming = open.filter { it.incoming }.fold(0L) { sum, c -> checkedAdd(sum, c.amount) }
        return BankReconciliation(bankAccount, fundsBalance(funds), statementBalance, outgoing, incoming)
    }

    private fun validPayrollMonth(month: String): Boolean =
        month.length == 7 && month[4] == '-' && month.take(4).all { it.isDigit() } &&
            month.drop(5).all { it.isDigit() } && (month.substring(5).toIntOrNull() ?: 0) in 1..12

    /** OYO-BRANCH-02 (B12 step 3): record money moved from one branch to another.
     *  One entry: the receiving branch owes the sending branch (Dr 126 / Cr 226). Both sides
     *  are eliminated against each other in the consolidated report, so the group is unaffected. */
    fun transferBetweenBranches(fromBranchId: String, toBranchId: String, amount: Money, note: String): Boolean =
        transact(BusinessAction.BRANCH) {
            val from = branches.firstOrNull { it.id == fromBranchId } ?: return@transact false
            val to = branches.firstOrNull { it.id == toBranchId } ?: return@transact false
            if (from.id == to.id || amount <= 0L) return@transact false
            val clean = note.trim().take(200)
            val timestamp = nowMillis()
            var id = "IBT-" + timestamp
            var next = 1
            while (ledger.getJournalEntries().any { it.id == "JE-" + id }) id = "IBT-" + timestamp + "-" + (next++)
            val entry = JournalEntry("JE-" + id, timestamp,
                "تحويل بين الفروع: " + from.name + " ← " + to.name + (if (clean.isEmpty()) "" else " — " + clean),
                listOf(
                    JournalLine(AccountingEngine.ACC_BRANCH_RECEIVABLE, "تسوية بين الفروع — مستحق لفرع", amount, 0L),
                    JournalLine(AccountingEngine.ACC_BRANCH_PAYABLE, "تسوية بين الفروع — مستحق على فرع", 0L, amount)
                ))
            if (!postAs(entry)) return@transact false
            true
        }

    /** OYO-COST-01 (B13): register a cost centre / activity. Names are unique, ids are CC1, CC2... */
    fun addCostCenter(name: String): Boolean = transact(BusinessAction.CHART) {
        val clean = name.trim()
        if (clean.isEmpty() || clean.length > 60 || costCenterRows.any { it.name == clean }) return@transact false
        var next = costCenterRows.size + 1
        while (costCenterRows.any { it.id == "CC" + next }) next++
        costCenterRows.add(CostCenter("CC" + next, clean))
        true
    }

    /** OYO-QUOTE-01 (B13): record an offer or a purchase order. No stock, no ledger, no money yet. */
    fun createQuote(purchase: Boolean, contactId: String?, contactName: String?, items: List<InvoiceItem>,
                    notes: String = "", branchId: String = "MAIN"): Boolean = transact(BusinessAction.QUOTE) {
        if (items.isEmpty() || items.any { it.quantity <= 0.0 || it.unitPrice < 0L }) return@transact false
        if (branchId != "MAIN" && branchRows.none { it.id == branchId }) return@transact false
        val total = try { items.fold(0L) { sum, it -> checkedAdd(sum, it.total) } } catch (_: ArithmeticException) { return@transact false }
        if (total <= 0L) return@transact false
        var next = 1000 + quoteRows.size + 1
        while (quoteRows.any { it.id == "QT-" + next }) next++
        quoteRows.add(Quote("QT-" + next, purchase, contactId, contactName, items, total, notes.trim().take(500),
            nowMillis(), branchId))
        true
    }

    /** OYO-QUOTE-02 (B13): accept a quote: post its invoice once and close the offer. */
    fun convertQuote(quoteId: String, paidAmount: Money = 0L, funds: FundsAccount = FundsAccount.CASH): Boolean =
        transact(BusinessAction.QUOTE) {
            val index = quoteRows.indexOfFirst { it.id == quoteId && it.acceptedAt == null && it.cancelledReason.isEmpty() }
            if (index < 0) return@transact false
            val quote = quoteRows[index]
            val ok = if (quote.purchase) {
                val party = quote.contactId ?: return@transact false
                processPurchaseInternal(party, quote.contactName ?: "", quote.items, paidAmount, funds,
                    notes = quote.notes, branchId = quote.branchId)
            } else processSaleInternal(quote.contactId, quote.contactName, quote.items, paidAmount, 0L, funds,
                notes = quote.notes, branchId = quote.branchId)
            if (!ok) return@transact false
            quoteRows[index] = quote.copy(acceptedAt = nowMillis())
            true
        }

    fun cancelQuote(quoteId: String, reason: String): Boolean = transact(BusinessAction.QUOTE) {
        val index = quoteRows.indexOfFirst { it.id == quoteId && it.acceptedAt == null && it.cancelledReason.isEmpty() }
        val clean = reason.trim()
        if (index < 0 || clean.isEmpty()) return@transact false
        quoteRows[index] = quoteRows[index].copy(cancelledReason = clean.take(200))
        true
    }

    /** OYO-BRANCH-01 (B12 step 2): register an extra branch. MAIN is built in and never stored. */
    fun addBranch(name: String, accountType: String = "business"): Boolean = transact(BusinessAction.BRANCH) {
        val clean = name.trim()
        val type = if (accountType == "individual") "individual" else "business"
        if (clean.isEmpty() || clean.length > 60 || branches.any { it.name == clean }) return@transact false
        var next = branchRows.size + 1
        while (branchRows.any { it.id == "B" + next }) next++
        branchRows.add(Branch("B" + next, clean, type, true))
        true
    }

    fun deleteBranch(id: String): Boolean = transact(BusinessAction.BRANCH) {
        if (id == "MAIN") return@transact false
        if (branchRows.none { it.id == id }) return@transact false
        if (invoices.any { it.branchId == id } || vouchers.any { it.branchId == id }) return@transact false
        branchRows.removeAll { it.id == id }
        true
    }

    fun addVoucher(voucher: Voucher, funds: FundsAccount = FundsAccount.CASH, allowAdvance: Boolean = true): Boolean = transact(if (voucher.type == Voucher.VoucherType.RECEIPT) BusinessAction.RECEIPT else BusinessAction.PAYMENT) { addVoucherInternal(voucher, funds, allowAdvance) }

    private fun addVoucherInternal(voucher: Voucher, funds: FundsAccount, allowAdvance: Boolean = true): Boolean {
        if (voucher.branchId != "MAIN" && branchRows.none { it.id == voucher.branchId }) return false
        if (voucher.id.isBlank() || vouchers.any { it.id == voucher.id } || voucher.amount <= 0L) return false
        val expectedType = if (voucher.type == Voucher.VoucherType.RECEIPT) Contact.ContactType.CUSTOMER else Contact.ContactType.SUPPLIER
        val contact = contacts.find { it.id == voucher.contactId && it.type == expectedType } ?: return false
        if (voucher.type == Voucher.VoucherType.PAYMENT && voucher.amount > fundsBalance(funds)) return false
        // OYO-ADV-01 (B8): only what the party actually owes clears the balance; the rest is an
        // advance on their account (215 from customers, 125 to suppliers) and is used by later documents.
        val owed = baseContactBalance(contact.id).coerceAtLeast(0L)
        val applied = minOf(voucher.amount, owed)
        val advance = voucher.amount - applied
        // Channel receipts settle documents only, and a party that still carries a foreign-currency
        // debt must clear that first: base cash may not silently become an advance in either case.
        if (advance > 0L && (!allowAdvance || nativeDebts(contact.id).isNotEmpty())) return false
        val timestamp = nowMillis()
        val entryId = "VCH-${voucher.id}"
        val lines = mutableListOf<JournalLine>()

        if (voucher.type == Voucher.VoucherType.RECEIPT) {
            lines.add(JournalLine(funds.accountId, funds.title, voucher.amount, 0L))
            if (voucher.contactId != null && applied > 0L) {
                lines.add(JournalLine(AccountingEngine.ACC_CUSTOMERS, "العملاء والمدينون", 0L, applied))
            }
            if (advance > 0L) {
                lines.add(JournalLine(AccountingEngine.ACC_ADVANCE_CUSTOMER, "دفعات مقدمة من العملاء", 0L, advance))
            }
        } else {
            if (voucher.contactId != null && applied > 0L) {
                lines.add(JournalLine(AccountingEngine.ACC_SUPPLIERS, "الموردون والدائنون", applied, 0L))
            }
            if (advance > 0L) {
                lines.add(JournalLine(AccountingEngine.ACC_ADVANCE_SUPPLIER, "دفعات مقدمة لدى الموردين", advance, 0L))
            }
            lines.add(JournalLine(funds.accountId, funds.title, 0L, voucher.amount))
        }

        val entry = JournalEntry(
            id = "JE-$entryId",
            timestamp = timestamp,
            description = voucher.notes.ifBlank { if (voucher.type == Voucher.VoucherType.RECEIPT) "سند قبض" else "سند صرف" },
            lines = lines
        )

        val success = postAs(entry)
        if (success) {
            contactRows[contacts.indexOf(contact)] = contact.copy(balance = contact.balance - applied)
            voucherRows.add(voucher.copy(timestamp = timestamp))
            return true
        }
        return false
    }
}






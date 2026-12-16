package com.oyoplast.myoyobusinessapp.data

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import kotlin.coroutines.cancellation.CancellationException
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.engine.checkedSubtract
import kotlin.time.Clock
import kotlin.time.Instant

enum class PersonalKind(val title: String) {
    INCOME("دخل"), EXPENSE("مصروف"), BORROW("استلام سلفة"), LEND("إقراض"),
    REPAY("سداد دين"), RECEIVE("تحصيل دين"), TRANSFER("تحويل"),
    OPEN_OWED("دين سابق عليّ"), OPEN_RECEIVABLE("دين سابق لي")
}
data class PersonalEntry(val id: String, val kind: PersonalKind, val amount: Long, val note: String,
    val timestamp: Long, val walletId: String = "MAIN", val category: String = "أخرى",
    val debtId: String = "", val toWalletId: String = "")
data class PersonalTotals(val cash: Long = 0, val income: Long = 0, val expense: Long = 0,
    val owed: Long = 0, val receivable: Long = 0)
data class PersonalWallet(val id: String, val name: String)
data class PersonalDebt(val id: String, val name: String, val phone: String, val owed: Boolean,
    val dueDate: String, val description: String, val installment: Long = 0)
data class PersonalBudget(val month: String, val category: String, val limit: Long)
data class PersonalGoal(val id: String, val name: String, val target: Long, val walletId: String)
enum class PersonalOccupation(val title: String) {
    STUDENT("طالب"), WORKER("عامل"), EMPLOYEE("موظف"), SELF_EMPLOYED("عمل حر"), MERCHANT("تاجر"), OTHER("أخرى")
}
internal fun localYemenPhone(value: String): String? {
    val normalized = value.trim().map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
        .filterNot { it == ' ' || it == '-' }
    val local = when {
        normalized.startsWith("+967") -> normalized.drop(4)
        normalized.startsWith("00967") -> normalized.drop(5)
        normalized.length == 12 && normalized.startsWith("967") -> normalized.drop(3)
        else -> normalized
    }
    return local.takeIf { it.length <= 9 && it.all { c -> c in '0'..'9' } }
}
data class PersonalIdentity(val first: String, val second: String, val third: String, val family: String,
    val occupation: PersonalOccupation) {
    val name get() = listOf(first, second, third, family).joinToString(" ")
    internal fun valid() = listOf(first, second, third, family).all {
        it.isNotBlank() && it == it.trim() && it.length <= 29 && it.any(Char::isLetter)
    }
}
data class PersonalProfile(val name: String = "", val phone: String = "", val notifications: Boolean = true,
    val identity: PersonalIdentity? = null)
data class PersonalInstallment(val dueDate: String, val amount: Long)
interface PersonalAsyncStore {
    suspend fun compareAndSet(expected: String?, next: String): Boolean
}
data class PersonalStoreSession(val store: PersonalAsyncStore, val payload: String?)

private data class PersonalState(
    val entries: List<PersonalEntry> = emptyList(),
    val wallets: List<PersonalWallet> = listOf(PersonalWallet("MAIN", "النقدية")),
    val debts: List<PersonalDebt> = emptyList(),
    val budgets: List<PersonalBudget> = emptyList(),
    val goals: List<PersonalGoal> = emptyList(),
    val profile: PersonalProfile = PersonalProfile(),
    val currency: PersonalCurrency? = null,
    val opening: Long = 0,
    val fx: CurrencyCatalog = CurrencyCatalog(),
    val currencyCash: CurrencyCashBook = CurrencyCashBook()
)
private data class PersonalBalances(val totals: PersonalTotals, val wallets: Map<String, Long>,
    val debts: Map<String, Long>)

@OptIn(kotlin.time.ExperimentalTime::class)
fun personalDate(timestamp: Long): String = Instant.fromEpochMilliseconds(checkedAdd(timestamp, 10800000L))
    .toString().substringBefore('T')

private fun validMonth(value: String): Boolean = value.length == 7 &&
    value.take(4).all { it in '0'..'9' } && value.takeLast(2).all { it in '0'..'9' } && value[4] == '-' &&
    (value.take(4).toIntOrNull() ?: 0) in 1900..9999 && (value.takeLast(2).toIntOrNull() ?: 0) in 1..12
private fun validDate(value: String): Boolean {
    if (value.length != 10 || value.takeLast(2).any { it !in '0'..'9' } || value[7] != '-' || !validMonth(value.take(7))) return false
    val y = value.take(4).toInt()
    val m = value.substring(5,7).toInt()
    val days = when(m) { 2 -> if (y%4 == 0 && (y%100 != 0 || y%400 == 0)) 29 else 28
        4,6,9,11 -> 30; else -> 31 }
    return (value.takeLast(2).toIntOrNull() ?: 0) in 1..days
}

/** One versioned snapshot; legacy amounts stay in whole rials, v3 uses hundredths.
 * Schema 1 remains readable. Existing unallocated debts remain visibly separate.
 */
@OptIn(kotlin.time.ExperimentalTime::class)
class PersonalRepository(private val store: BusinessStore? = null,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() }) {
    private var asyncStore: PersonalAsyncStore? = null
    private var persisted = store?.load()
    private val state = mutableStateOf(persisted?.let { decode(it) } ?: PersonalState())
    val entries get() = state.value.entries.toList()
    val wallets get() = state.value.wallets.toList()
    val debts get() = state.value.debts.toList()
    val budgets get() = state.value.budgets.toList()
    val goals get() = state.value.goals.toList()
    val profile get() = state.value.profile
    val needsSetup get() = state.value == PersonalState() && persisted == null
    val currency get() = state.value.currency ?: PersonalCurrency.YER
    val openingBalance get() = state.value.opening
    internal val currencyCatalog get() = state.value.fx
    internal val currencyCash get() = state.value.currencyCash
    internal fun currencyLinks() = wallets.map { CurrencyAccountLink(currency.name,it.name,money(walletBalance(it.id))) } +
        currencyCash.links(currencyCatalog,currency.name)
    internal fun postCurrencyCash(id:String,code:String,kind:CurrencyCashKind,amount:Long,note:String):Boolean {
        if(!durable || needsSetup)return false
        val next=currencyCash.append(currencyCatalog,currency.name,id,code,kind,amount,nowMillis(),note,false)?:return false
        return commit(state.value.copy(currencyCash=next))
    }
    internal fun addCurrency(definition:CurrencyDefinition):Boolean {
        if(!durable || needsSetup)return false
        val updated=currencyCatalog.add(definition)?:return false
        return commit(state.value.copy(fx=updated))
    }
    internal fun updateCurrencyRate(code:String,scaled:Long):Boolean {
        if(!durable || needsSetup)return false
        val updated=currencyCatalog.setRate(code,scaled,nowMillis())?:return false
        return commit(state.value.copy(fx=updated))
    }
    internal val unitScale get() = if (state.value.currency == null) 1L else 100L
    internal fun parseAmount(text: String) = parsePersonalMoney(text, unitScale == 100L)
    internal fun displayAmount(value: Long, grouped: Boolean = true): String {
        val digits = value.toString().removePrefix("-")
        val parts = if (unitScale == 1L) digits else digits.padStart(3, '0')
        val whole = if (unitScale == 1L) parts else parts.dropLast(2)
        val cents = if (unitScale == 100L && parts.takeLast(2) != "00") "." + parts.takeLast(2) else ""
        val integer = if (grouped) whole.reversed().chunked(3).joinToString(",").reversed() else whole
        return (if (value < 0) "−" else "") + integer + cents
    }
    internal fun money(value: Long) = displayAmount(value) + " " + currency.symbol

    internal fun setup(name: String, code: PersonalCurrency, opening: Long): Boolean {
        if (!needsSetup || !durable || name.isBlank() || name.trim().length > 60 ||
            opening !in 0..99_999_999_999_999L) return false
        return commit(PersonalState(profile = PersonalProfile(name.trim()), currency = code, opening = opening))
    }

    internal fun setup(identity: PersonalIdentity, localPhone: String, code: PersonalCurrency, opening: Long): Boolean {
        val phone = localYemenPhone(localPhone)?.takeIf { it.length == 9 } ?: return false
        if (!needsSetup || !durable || !identity.valid() || opening !in 0..99_999_999_999_999L) return false
        return commit(PersonalState(profile = PersonalProfile(identity.name, "+967" + phone, identity = identity),
            currency = code, opening = opening))
    }
    internal fun saveIdentity(identity: PersonalIdentity, localPhone: String): Boolean {
        val phone = localYemenPhone(localPhone)?.takeIf { it.length == 9 } ?: return false
        if (!identity.valid()) return false
        return commit(state.value.copy(profile = PersonalProfile(identity.name, "+967" + phone, profile.notifications, identity)))
    }
    // Replay once per immutable snapshot, not once for every visible wallet or debt.
    private val balances = derivedStateOf { calculate(state.value) }
    private val debtOpenings = derivedStateOf {
        state.value.entries.filter { !it.id.startsWith("RV:") && it.debtId.isNotEmpty() &&
            it.kind in setOf(PersonalKind.BORROW, PersonalKind.LEND, PersonalKind.OPEN_OWED, PersonalKind.OPEN_RECEIVABLE) }
            .associate { it.debtId to it.amount }
    }
    private val debtDefinitions = derivedStateOf { state.value.debts.associateBy { it.id } }
    private val monthlyEntries = derivedStateOf { state.value.entries.groupBy { personalDate(it.timestamp).take(7) } }
    val totals get() = balances.value.totals
    val durable get() = store != null || asyncStore != null
    private val savingState = mutableStateOf(false)
    val saving get() = savingState.value

    companion object {
        fun openAsync(session: PersonalStoreSession): PersonalRepository {
            val repo = PersonalRepository()
            val decoded = session.payload?.let { repo.decode(it) } ?: PersonalState()
            repo.calculate(decoded)
            repo.persisted = session.payload
            repo.state.value = decoded
            repo.asyncStore = session.store
            return repo
        }
    }

    /** Stage, commit, then publish. No optimistic success on an asynchronous write. */
    suspend fun perform(operation: PersonalRepository.() -> Boolean): Boolean {
        if (savingState.value) return false
        savingState.value = true
        try {
            val durableStore = asyncStore ?: return operation(this)
            val expected = persisted
            var stagedPayload = expected
            val stagedStore = object : BusinessStore {
                override fun load(): String? = stagedPayload
                override fun compareAndSet(expected: String?, next: String): Boolean {
                    if (stagedPayload != expected) return false
                    stagedPayload = next
                    return true
                }
            }
            val staged = PersonalRepository(stagedStore, nowMillis)
            if (!operation(staged)) return false
            val next = stagedPayload ?: return false
            if (!durableStore.compareAndSet(expected, next)) return false
            persisted = next
            state.value = staged.state.value
            return true
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { return false }
        finally { savingState.value = false }
    }
    val today get() = personalDate(nowMillis())
    val month get() = today.take(7)
    init { calculate(state.value) }

    fun walletBalance(id: String): Long = balances.value.wallets[id] ?: 0
    fun debtBalance(id: String): Long = balances.value.debts[id] ?: 0
    fun legacyDebt(owed: Boolean): Long = debtBalance(if (owed) "LEGACY-OWED" else "LEGACY-RECEIVABLE")
    fun debtOriginal(id: String): Long = if (id.isEmpty()) state.value.entries.filter { it.debtId.isEmpty() &&
        it.kind in setOf(PersonalKind.BORROW, PersonalKind.LEND) }.fold(0L) { sum,e -> checkedAdd(sum,e.amount) }
        else debtOpenings.value[id] ?: 0L
    fun monthAmount(month: String, kind: PersonalKind, category: String? = null): Long =
        monthlyEntries.value[month].orEmpty().filter { it.kind == kind &&
            (category == null || it.category == category) }.fold(0L) { sum,e -> checkedAdd(sum,e.amount) }
    /** Monthly installments anchored to first due date; partial payments reduce next installment. */
    fun nextInstallment(id: String): PersonalInstallment? {
        val debt = debtDefinitions.value[id] ?: return null
        val remaining = debtBalance(id)
        if (remaining <= 0 || debt.dueDate.isBlank()) return null
        val original = debtOriginal(id)
        val installment = debt.installment.takeIf { it > 0 } ?: original
        val paid = original - remaining
        val periods = paid / installment
        val anchor = debt.dueDate
        val absolute = anchor.take(4).toLong() * 12 + anchor.substring(5,7).toLong() - 1
        if (periods > 9999L * 12 + 11 - absolute) return null
        val next = absolute + periods
        val year = (next / 12).toInt(); val month = (next % 12 + 1).toInt()
        val days = when (month) { 2 -> if(year%4==0 && (year%100!=0 || year%400==0)) 29 else 28; 4,6,9,11 -> 30; else -> 31 }
        val day = minOf(anchor.takeLast(2).toInt(), days)
        val date = year.toString().padStart(4,'0') + "-" + month.toString().padStart(2,'0') + "-" + day.toString().padStart(2,'0')
        return PersonalInstallment(date, minOf(remaining, installment - paid % installment))
    }
    fun alerts(): List<String> {
        if (!profile.notifications) return emptyList()
        return debts.mapNotNull { debt -> nextInstallment(debt.id)?.let { next ->
            if (next.dueDate <= today) "استحقاق " + debt.name + " — " + money(next.amount) else null } } +
            budgets.filter { it.month == month && monthAmount(month, PersonalKind.EXPENSE,it.category) >= it.limit }
                .map { "بلغت حد ميزانية " + it.category }
    }
    fun nextId(): String {
        val max = (entries.map { it.id } + wallets.map { it.id } + debts.map { it.id } + goals.map { it.id })
            .mapNotNull { it.toLongOrNull() }.maxOrNull() ?: 9999L
        return if (max == Long.MAX_VALUE) "" else (max.coerceAtLeast(9999L)+1).toString()
    }
    private fun commit(next: PersonalState): Boolean = try {
        if (asyncStore != null) false else {
        calculate(next)
        val encoded = encode(next)
        if (store != null && !store.compareAndSet(persisted, encoded)) false
        else { persisted = encoded; state.value = next; true }
        }
    } catch (_: Exception) { false }
    private fun validId(id: String) = id.isNotBlank() && id.length <= 80
    private fun newEntry(id:String, kind:PersonalKind, amount:Long, note:String, walletId:String,
        category:String="أخرى", debtId:String="", to:String="") =
        PersonalEntry(id,kind,amount,note.trim(),nowMillis(),walletId,category.trim().ifBlank { "أخرى" },debtId,to)

    // Retained for legacy callers. New debt operations use named accounts.
    fun post(id:String,kind:PersonalKind,amount:Long,note:String,walletId:String="MAIN",category:String="أخرى"):Boolean {
        if (kind == PersonalKind.TRANSFER || kind == PersonalKind.OPEN_OWED || kind == PersonalKind.OPEN_RECEIVABLE) return false
        return commit(state.value.copy(entries=entries+newEntry(id,kind,amount,note,walletId,category)))
    }
    fun addDebt(id:String,name:String,phone:String,owed:Boolean,amount:Long,due:String,note:String,
        installment:Long, cashMovement:Boolean, walletId:String="MAIN"):Boolean {
        if (!validId(id) || id.startsWith("LEGACY-") || debts.any { it.id == id }) return false
        val kind = if (owed) { if(cashMovement) PersonalKind.BORROW else PersonalKind.OPEN_OWED }
            else { if(cashMovement) PersonalKind.LEND else PersonalKind.OPEN_RECEIVABLE }
        return commit(state.value.copy(debts=debts+PersonalDebt(id,name.trim(),phone.trim(),owed,due,note.trim(),installment),
            entries=entries+newEntry(id,kind,amount,note,walletId,debtId=id)))
    }
    internal fun settleCurrencyDebt(id:String,debtId:String,code:String,amount:Long,rate:Long,note:String):Boolean {
        if(!durable || needsSetup)return false
        val debt=debts.find{it.id==debtId}?:return false
        val next=currencyCash.settle(currencyCatalog,currency.name,id,code,!debt.owed,amount,rate,debtId,nowMillis(),note,false)?:return false
        val nativeEquivalent=next.movements.last().settlement!!.baseAmount
        val divisor=100L/unitScale
        if(nativeEquivalent%divisor!=0L || nativeEquivalent/divisor>debtBalance(debtId))return false
        return commit(state.value.copy(currencyCash=next))
    }
    fun settleDebt(id:String,debtId:String,amount:Long,walletId:String="MAIN",note:String=""):Boolean {
        val debt = debts.find { it.id == debtId } ?: return false
        return commit(state.value.copy(entries=entries+newEntry(id,if(debt.owed) PersonalKind.REPAY else PersonalKind.RECEIVE,
            amount,note,walletId,debtId=debtId)))
    }
    internal fun reverseConnect(original:String,reversal:String,amount:Long):Boolean {
        if (currency != PersonalCurrency.YER || amount !in 1..Long.MAX_VALUE/unitScale) return false
        return reverseScaled(original, reversal, amount * unitScale)
    }
    private fun reverseScaled(original:String,reversal:String,amount:Long):Boolean {
        val old=entries.singleOrNull { it.id==original } ?: return false
        if(!original.startsWith("OC:") || old.amount!=amount || old.debtId.isBlank())return false
        val kind=when(old.kind){
            PersonalKind.REPAY->PersonalKind.BORROW
            PersonalKind.RECEIVE->PersonalKind.LEND
            else->return false
        }
        val entry=newEntry("RV:"+original.drop(3),kind,amount,"عكس $original • $reversal",old.walletId,debtId=old.debtId)
        return commit(state.value.copy(entries=entries+entry))
    }
    fun setBudget(month:String,category:String,limit:Long):Boolean {
        val name=category.trim()
        return commit(state.value.copy(budgets=budgets.filterNot { it.month==month && it.category==name }+
            PersonalBudget(month,name,limit)))
    }
    fun addWallet(id:String,name:String):Boolean = commit(state.value.copy(wallets=wallets+PersonalWallet(id,name.trim())))
    fun transfer(id:String,from:String,to:String,amount:Long,note:String=""):Boolean =
        commit(state.value.copy(entries=entries+newEntry(id,PersonalKind.TRANSFER,amount,note,from,to=to)))
    fun addGoal(id:String,name:String,target:Long):Boolean {
        val wallet="GOAL-"+id
        return commit(state.value.copy(goals=goals+PersonalGoal(id,name.trim(),target,wallet),
            wallets=wallets+PersonalWallet(wallet,"ادخار: "+name.trim())))
    }
    fun saveProfile(name:String,phone:String,notifications:Boolean):Boolean =
        if (profile.identity != null && (name.trim() != profile.name || phone.trim() != profile.phone)) false
        else commit(state.value.copy(profile=profile.copy(name=name.trim(),phone=phone.trim(),notifications=notifications)))
    fun exportBackup():String = encode(state.value)
    internal val emptyForSync get() = state.value == PersonalState()
    // Merge independent new entries only. Preserve conflicts over IDs, settings or balances.
    internal fun mergeEntries(expected:String, ancestor:String, incoming:String):Boolean {
        if(exportBackup()!=expected)return false
        return try {
            val root=decode(ancestor)
            val mine=state.value
            val theirs=decode(incoming)
            if(listOf(mine,theirs).any { it.copy(entries=root.entries)!=root ||
                    it.entries.take(root.entries.size)!=root.entries }) return false
            val merged=theirs.entries.associateBy { it.id }.toMutableMap()
            for(e in mine.entries.drop(root.entries.size)){
                if(e.id in merged && merged[e.id]!=e)return false
                merged[e.id]=e
            }
            commit(theirs.copy(entries=merged.values.toList()))
        } catch(_:Exception){false}
    }
    internal fun acceptSync(expected:String, payload:String, initial:Boolean):Boolean {
        if (store == null || exportBackup()!=expected || (initial && !emptyForSync)) return false
        return try {
            val next=decode(payload)
            if (!emptyForSync && (next.currency != state.value.currency || next.opening != openingBalance)) return false
            if(!next.currencyCash.extends(state.value.currencyCash) || !next.fx.extends(state.value.fx) || next.entries.take(state.value.entries.size)!=state.value.entries) return false
            commit(next)
        } catch (_:Exception) { false }
    }
    fun restoreEmpty(payload:String):Boolean {
        if (store == null || state.value != PersonalState()) return false
        return try { commit(decode(unboxArchive(payload,"personal"))) } catch (_:Exception) { false }
    }

    private fun calculate(s:PersonalState):PersonalBalances {
        require(s.entries.size<=100000 && s.wallets.size<=1000 && s.debts.size<=10000 && s.budgets.size<=10000 && s.goals.size<=1000)
        require(s.wallets.any { it.id=="MAIN" } && s.wallets.map{it.id}.distinct().size==s.wallets.size)
        require(s.wallets.all{validId(it.id)&&it.name.isNotBlank()&&it.name.length<=120})
        require(s.debts.map{it.id}.distinct().size==s.debts.size && s.debts.all{
            validId(it.id)&&!it.id.startsWith("LEGACY-")&&it.name.isNotBlank()&&it.name.length<=120&&
            it.phone.length<=40&&it.description.length<=240&&it.installment>=0&&(it.dueDate.isBlank()||validDate(it.dueDate))})
        require(s.budgets.map{it.month to it.category}.distinct().size==s.budgets.size &&
            s.budgets.all{validMonth(it.month)&&it.category.isNotBlank()&&it.category.length<=80&&it.limit>0})
        require(s.goals.map{it.id}.distinct().size==s.goals.size && s.goals.map{it.walletId}.distinct().size==s.goals.size &&
            s.goals.all{validId(it.id)&&it.name.isNotBlank()&&it.name.length<=100&&it.target>0&&
                it.walletId=="GOAL-"+it.id&&s.wallets.any{w->w.id==it.walletId}})
        require(s.fx.valid())
        s.currencyCash.validate(s.fx,(s.currency?:PersonalCurrency.YER).name,false)
        require(s.profile.name.length<=120&&s.profile.phone.length<=40)
        s.profile.identity?.let {
            require(it.valid() && s.profile.name == it.name && Regex("[+]967[0-9]{9}").matches(s.profile.phone))
        }
        val wallets=s.wallets.associate{it.id to 0L}.toMutableMap()
        require(s.opening in 0..99_999_999_999_999L)
        wallets["MAIN"] = s.opening
        val debts=(s.debts.map{it.id} + listOf("LEGACY-OWED","LEGACY-RECEIVABLE")).associateWith{0L}.toMutableMap()
        val definitions=s.debts.associateBy{it.id}
        val seen=mutableSetOf<String>()
        val originals=s.entries.filter { it.id.startsWith("OC:") }.associateBy { it.id }
        val opened=mutableSetOf<String>()
        var income=0L;var expense=0L
        fun cash(id:String,amount:Long){val next=checkedAdd(wallets.getValue(id),amount);require(next>=0);wallets[id]=next}
        for(e in s.entries){
            require(validId(e.id)&&seen.add(e.id)&&e.amount>0&&e.note.length<=240&&e.category.length<=80&&e.timestamp>=0)
            require(validDate(personalDate(e.timestamp))) { "Unsupported transaction date" }
            require(e.walletId in wallets)
            val a=e.amount
            when(e.kind){
                PersonalKind.INCOME -> {require(e.debtId.isEmpty());cash(e.walletId,a);income=checkedAdd(income,a)}
                PersonalKind.EXPENSE -> {require(e.debtId.isEmpty());cash(e.walletId,-a);expense=checkedAdd(expense,a)}
                PersonalKind.TRANSFER -> {require(e.debtId.isEmpty()&&e.walletId!=e.toWalletId);cash(e.walletId,-a);cash(e.toWalletId,a)}
                else -> {
                    val owed=e.kind in setOf(PersonalKind.BORROW,PersonalKind.REPAY,PersonalKind.OPEN_OWED)
                    val opening=e.kind in setOf(PersonalKind.BORROW,PersonalKind.LEND,PersonalKind.OPEN_OWED,PersonalKind.OPEN_RECEIVABLE)
                    val id=e.debtId.ifBlank{if(owed)"LEGACY-OWED" else "LEGACY-RECEIVABLE"}
                    if(e.debtId.isNotEmpty()){
                        require(definitions.getValue(id).owed==owed)
                        if(e.id.startsWith("RV:")){
                            val old=originals.getValue("OC:"+e.id.drop(3))
                            require(old.id in seen && old.amount==e.amount && old.debtId==id && old.walletId==e.walletId)
                            require((e.kind==PersonalKind.BORROW&&old.kind==PersonalKind.REPAY) ||
                                (e.kind==PersonalKind.LEND&&old.kind==PersonalKind.RECEIVE))
                        }else if(opening)require(opened.add(id)) else require(id in opened)
                    } else require(e.kind!=PersonalKind.OPEN_OWED&&e.kind!=PersonalKind.OPEN_RECEIVABLE)
                    val next=checkedAdd(debts.getValue(id),if(opening)a else -a);require(next>=0);debts[id]=next
                    when(e.kind){
                        PersonalKind.BORROW,PersonalKind.RECEIVE -> cash(e.walletId,a)
                        PersonalKind.LEND,PersonalKind.REPAY -> cash(e.walletId,-a)
                        else -> Unit
                    }
                }
            }
        }
        require(opened==definitions.keys)
        for(m in s.currencyCash.movements) m.settlement?.let { v ->
            val debt=definitions.getValue(v.partyId)
            require(debt.owed==(m.kind==CurrencyCashKind.PAYMENT))
            val divisor=if(s.currency==null)100L else 1L
            require(v.baseAmount%divisor==0L)
            val left=checkedSubtract(debts.getValue(v.partyId),v.baseAmount/divisor)
            require(left>=0);debts[v.partyId]=left
        }
        val owed=s.debts.filter{it.owed}.fold(debts.getValue("LEGACY-OWED")){sum,d->checkedAdd(sum,debts.getValue(d.id))}
        val receivable=s.debts.filterNot{it.owed}.fold(debts.getValue("LEGACY-RECEIVABLE")){sum,d->checkedAdd(sum,debts.getValue(d.id))}
        return PersonalBalances(PersonalTotals(wallets.values.fold(0L,::checkedAdd),income,expense,owed,receivable),wallets,debts)
    }

    private fun encode(s:PersonalState):String=buildString{
        fun f(value:Any){val v=value.toString();append(v.length).append(':').append(v)}
        f(if(s.currencyCash.movements.isNotEmpty()) "OYO-PERSONAL-6" else if (s.fx != CurrencyCatalog()) "OYO-PERSONAL-5" else if (s.profile.identity != null) "OYO-PERSONAL-4" else if (s.currency == null) "OYO-PERSONAL-2" else "OYO-PERSONAL-3");f(s.entries.size)
        s.entries.forEach{e->f(e.id);f(e.kind.name);f(e.amount);f(e.note);f(e.timestamp);f(e.walletId);f(e.category);f(e.debtId);f(e.toWalletId)}
        f(s.wallets.size);s.wallets.forEach{f(it.id);f(it.name)}
        f(s.debts.size);s.debts.forEach{f(it.id);f(it.name);f(it.phone);f(it.owed);f(it.dueDate);f(it.description);f(it.installment)}
        f(s.budgets.size);s.budgets.forEach{f(it.month);f(it.category);f(it.limit)}
        f(s.goals.size);s.goals.forEach{f(it.id);f(it.name);f(it.target);f(it.walletId)}
        f(s.profile.name);f(s.profile.phone);f(s.profile.notifications)
        if(s.fx != CurrencyCatalog() || s.currencyCash.movements.isNotEmpty()) {
            f(s.currency?.name.orEmpty()); f(s.opening)
            f(s.profile.identity!=null)
            s.profile.identity?.let { i -> f(i.first);f(i.second);f(i.third);f(i.family);f(i.occupation.name) }
            f(CurrencyCatalogCodec.encode(s.fx))
            if(s.currencyCash.movements.isNotEmpty())f(CurrencyCashCodec.encode(s.currencyCash))
        } else if (s.profile.identity != null) {
            f(s.currency?.name.orEmpty()); f(s.opening)
            val i=s.profile.identity
            f(i.first); f(i.second); f(i.third); f(i.family); f(i.occupation.name)
        } else if (s.currency != null) { f(s.currency.name); f(s.opening) }
    }
    private fun decode(payload:String):PersonalState{
        var offset=0
        fun f():String{
            val colon=payload.indexOf(':',offset);require(colon>=offset&&colon-offset in 1..10)
            val len=payload.substring(offset,colon).toInt();require(len>=0&&len<=payload.length-colon-1)
            offset=colon+1;return payload.substring(offset,offset+len).also{offset+=len}
        }
        fun count(max:Int):Int=f().toInt().also{require(it in 0..max&&it<=payload.length-offset)}
        val version=f();require(version=="OYO-PERSONAL-1"||version=="OYO-PERSONAL-2"||version=="OYO-PERSONAL-3"||version=="OYO-PERSONAL-4"||version=="OYO-PERSONAL-5"||version=="OYO-PERSONAL-6")
        val entries=List(count(100000)){
            val e=PersonalEntry(f(),PersonalKind.valueOf(f()),f().toLong(),f(),f().toLong())
            if(version=="OYO-PERSONAL-1")e else e.copy(walletId=f(),category=f(),debtId=f(),toWalletId=f())
        }
        val s=if(version=="OYO-PERSONAL-1")PersonalState(entries=entries) else {
            val wallets=List(count(1000)){PersonalWallet(f(),f())}
            val debts=List(count(10000)){PersonalDebt(f(),f(),f(),f().toBooleanStrict(),f(),f(),f().toLong())}
            val budgets=List(count(10000)){PersonalBudget(f(),f(),f().toLong())}
            val goals=List(count(1000)){PersonalGoal(f(),f(),f().toLong(),f())}
            PersonalState(entries,wallets,debts,budgets,goals,PersonalProfile(f(),f(),f().toBooleanStrict()))
        }
        val decoded = if (version == "OYO-PERSONAL-3")
            s.copy(currency = PersonalCurrency.valueOf(f()), opening = f().toLong())
        else if (version == "OYO-PERSONAL-4") {
            val currency = f().takeIf { it.isNotEmpty() }?.let { PersonalCurrency.valueOf(it) }
            val opening = f().toLong()
            val identity = PersonalIdentity(f(), f(), f(), f(), PersonalOccupation.valueOf(f()))
            s.copy(currency=currency, opening=opening, profile=s.profile.copy(identity=identity))
        } else if(version=="OYO-PERSONAL-5"||version=="OYO-PERSONAL-6") {
            val currency=f().takeIf{it.isNotEmpty()}?.let{PersonalCurrency.valueOf(it)}
            val opening=f().toLong()
            val identity=if(f().toBooleanStrict()) PersonalIdentity(f(),f(),f(),f(),PersonalOccupation.valueOf(f())) else null
            s.copy(currency=currency,opening=opening,profile=s.profile.copy(identity=identity),fx=CurrencyCatalogCodec.decode(f()),
                currencyCash=if(version=="OYO-PERSONAL-6")CurrencyCashCodec.decode(f()) else CurrencyCashBook())
        } else s
        require(offset==payload.length);return decoded
    }
}


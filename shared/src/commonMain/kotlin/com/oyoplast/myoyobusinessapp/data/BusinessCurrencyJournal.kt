package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.engine.AccountingEngine
import com.oyoplast.myoyobusinessapp.model.JournalEntry
import com.oyoplast.myoyobusinessapp.model.JournalLine

internal fun foreignCashAccount(code:String):String=when(code) {
    "SAR"->AccountingEngine.ACC_CASH_SAR
    "USD"->AccountingEngine.ACC_CASH_USD
    else->error("Unsupported business cash currency")
}
private val cashAccounts=setOf(AccountingEngine.ACC_CASH_SAR,AccountingEngine.ACC_CASH_USD)
private val differenceAccounts=setOf(AccountingEngine.ACC_FX_GAIN,AccountingEngine.ACC_FX_LOSS)
private val accountNames=AccountingEngine.defaultAccounts().associate{it.id to it.name}
internal fun CurrencyCashMovement.businessJournal():JournalEntry {
    val cash=foreignCashAccount(code)
    val counterpart=when(kind) {
        CurrencyCashKind.OPENING,CurrencyCashKind.CAPITAL,CurrencyCashKind.WITHDRAWAL->AccountingEngine.ACC_CAPITAL
        CurrencyCashKind.INCOME->AccountingEngine.ACC_OTHER_INCOME
        CurrencyCashKind.EXPENSE->AccountingEngine.ACC_EXPENSES
        CurrencyCashKind.RECEIPT->AccountingEngine.ACC_CUSTOMERS
        CurrencyCashKind.PAYMENT->AccountingEngine.ACC_SUPPLIERS
    }
    val lines=mutableListOf<JournalLine>()
    fun debit(id:String,n:Long){if(n>0)lines.add(JournalLine(id,accountNames.getValue(id),n,0))}
    fun credit(id:String,n:Long){if(n>0)lines.add(JournalLine(id,accountNames.getValue(id),0,n))}
    if(kind.incoming){debit(cash,yerValue);credit(counterpart,yerValue)}
    else {
        debit(counterpart,yerValue)
        credit(cash,carrying)
        if(yerValue>carrying)credit(AccountingEngine.ACC_FX_GAIN,yerValue-carrying)
        else if(carrying>yerValue)debit(AccountingEngine.ACC_FX_LOSS,carrying-yerValue)
    }
    return JournalEntry("FXCASH-"+id,at,kind.title+" "+code+" — "+note,lines)
}
internal fun validateCurrencyJournal(state:BusinessSnapshot) {
    val parties=state.contacts.associateBy{it.id}
    state.currencyCash.movements.forEach { m -> m.settlement?.let { v ->
        require(v.baseAmount==m.yerValue)
        val party=parties.getValue(v.partyId)
        require(party.type==if(m.kind==CurrencyCashKind.RECEIPT)com.oyoplast.myoyobusinessapp.model.Contact.ContactType.CUSTOMER else com.oyoplast.myoyobusinessapp.model.Contact.ContactType.SUPPLIER)
    } }
    val expected=state.currencyCash.movements.map{it.businessJournal()}
    val actual=state.journal.filter{e->e.id.startsWith("FXCASH-") || e.lines.any{it.accountId in cashAccounts}}
    require(actual==expected) {"Foreign cash journal mismatch"}
    require(state.journal.filterNot{it.id.startsWith("FXCASH-")||it.id.startsWith("CLOSE-")}
        .none{e->e.lines.any{it.accountId in differenceAccounts}}) {"Unexpected currency difference journal"}
}


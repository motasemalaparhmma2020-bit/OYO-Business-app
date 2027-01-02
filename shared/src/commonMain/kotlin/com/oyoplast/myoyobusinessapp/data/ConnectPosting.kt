package com.oyoplast.myoyobusinessapp.data

import com.oyoplast.myoyobusinessapp.model.*

internal data class ConnectLine(val name: String, val quantity: Long, val price: Long, val free:Long=0, val discount:Long=0)

/** Parsed only from an authenticated server accounting feed or a legacy redemption response. Amounts on the wire are whole YER. */
internal class ConnectPosting private constructor(
    val account: String, val document: String, val phone: String, val personal: Boolean,
    val peerPhone: String, val peerName: String, val kind: String, val amount: Long,
    val acceptedAt: Long, val method: String, val reference: String, val lines: List<ConnectLine>
) {
    private val prefix = "OC:$account:"
    val id = prefix + document
    val invoice get() = kind == "sale" || kind == "buy"
    val label get() = when(kind) {
        "pay" -> "صرف"
        "receive" -> "قبض"
        "sale" -> "بيع آجل"
        else -> "شراء آجل"
    }
    val note get() = "OYO Connect • $document • $method $reference"
    private val owed get() = kind == "pay" || kind == "buy"

    companion object {
        private val uuid = Regex("[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}")
        private val number = Regex("[+][1-9][0-9]{7,14}")
        fun parse(text: String): ConnectPosting? = runCatching {
            require(text.length in 1..40000)
            val f = text.split('\t')
            val width=if(f[0]=="OYO2")5 else 3
            require(f[0] in listOf("OYO1","OYO2") && uuid.matches(f[1]) && uuid.matches(f[2]))
            require(number.matches(f[3]) && number.matches(f[5]) && f[3]!=f[5])
            require(f[4] in listOf("personal","shop","supplier") && f[6].isNotBlank() && f[6].length<=70)
            require(f[7] in listOf("sale","buy","pay","receive") && f[9]=="YER")
            val amount = f[8].toLong()
            require(amount in 1L..1_000_000_000_000L && f[10].toLong()>0)
            val count = f[13].toInt()
            require(count in 0..100 && f.size==14+width*count)
            require((count>0)==(f[7]=="sale" || f[7]=="buy"))
            if (count>0) require(f[11]=="credit" && f[12].isEmpty())
            else if (f[11]=="cash") require(f[12].isEmpty())
            else require(f[11] in listOf("jaib","bank","remittance") && Regex("[A-Z0-9-]{5,60}").matches(f[12]))
            var total = 0L
            val lines = List(count) { i ->
                val j = 14 + i*width
                val qty = f[j+1].toLong()
                val price = f[j+2].toLong()
                val free=if(width==5)f[j+3].toLong() else 0L
                val discount=if(width==5)f[j+4].toLong() else 0L
                require(f[j].isNotBlank() && f[j].length<=100 && qty>0 && price>0 && qty<=1_000_000_000_000L/price)
                require(free in 0..1_000_000_000L && discount in 0 until qty*price)
                total += qty*price-discount
                ConnectLine(f[j].trim(),qty,price,free,discount)
            }
            require(count==0 || total==amount)
            ConnectPosting(f[1],f[2],f[3],f[4]=="personal",f[5],f[6],f[7],amount,f[10].toLong(),f[11],f[12],lines)
        }.getOrNull()
    }

    internal fun matches(value: String, target: String): Boolean {
        val raw = value.filterNot { it in " ()-" }.map {
            if (it in '٠'..'٩') '0'+(it-'٠') else it
        }.joinToString("")
        return raw==target || raw=="00"+target.drop(1) ||
            (target.startsWith("+967") && raw.length==9 && raw==target.drop(4))
    }
    private fun compatible(ids: List<String>) = ids.none {
        it==id || (it.startsWith("OC:") && !it.startsWith(prefix))
    }
    fun contact(repo: BusinessRepository): Contact? = repo.contacts.singleOrNull {
        matches(it.phone,peerPhone) && it.type==(if (owed) Contact.ContactType.SUPPLIER else Contact.ContactType.CUSTOMER)
    }
    /** Exact trimmed name first; a single case-insensitive hit is accepted as the same product. */
    private fun findProduct(products: List<Product>, name: String): Product? {
        val trimmed = name.trim()
        val exact = products.filter { it.name.trim() == trimmed }
        if (exact.size == 1) return exact[0]
        if (exact.size > 1) return null
        return products.filter { it.name.trim().equals(trimmed, ignoreCase = true) }.singleOrNull()
    }
    fun items(repo: BusinessRepository): List<InvoiceItem>? {
        val products = repo.products
        val matched = lines.map { line ->
            val p = findProduct(products, line.name) ?: return null
            val units=line.quantity+line.free
            val net=(line.price*line.quantity-line.discount)*100
            InvoiceItem(p.id,p.name,units.toDouble(),net/units,net)
        }
        return matched.takeIf { it.distinctBy { row -> row.productId }.size==it.size }
    }
    /**
     * OYO-SYNC-04: a buyer's book may not know the sender yet. An approved `buy` invoice carries
     * the supplier name/phone and its line names/prices, so the missing supplier contact and the
     * missing products (at their invoice cost) are created once before posting. The seller side
     * (`sale`), vouchers, ambiguous rows and non-owner books never invent anything: they return null.
     */
    fun prepareInvoice(repo: BusinessRepository): String? {
        val wanted = if (owed) Contact.ContactType.SUPPLIER else Contact.ContactType.CUSTOMER
        val known = repo.contacts.filter { matches(it.phone, peerPhone) && it.type == wanted }
        if (known.size == 1) return known[0].id
        if (known.size > 1 || kind != "buy" || personal || !repo.hasDurableStore || repo.demoRole != DemoRole.OWNER) return null
        var contactIndex = repo.contacts.size + 1000
        while (repo.contacts.any { it.id == "C-$contactIndex" }) contactIndex++
        val contactId = "C-$contactIndex"
        val name = peerName.trim().ifBlank { peerPhone }.take(120)
        if (!repo.addContact(Contact(contactId, name, peerPhone, wanted, 0L))) return null
        for (line in lines) {
            if (findProduct(repo.products, line.name) != null) continue
            var productIndex = repo.products.size + 1000
            while (repo.products.any { it.id == "p-$productIndex" }) productIndex++
            val cost = line.price * 100
            if (!repo.addProduct(Product("p-$productIndex", line.name, "", cost, cost, 0.0, "عام", "حبة"))) return null
        }
        return repo.contacts.firstOrNull { it.id == contactId }?.id
    }
    fun postBusiness(repo: BusinessRepository, funds: BusinessRepository.FundsAccount, contactId: String): Boolean {
        if (personal || !repo.hasDurableStore || repo.demoRole!=DemoRole.OWNER ||
            !compatible(repo.invoices.map { it.id } + repo.vouchers.map { it.id })) return false
        val party = contact(repo)?.takeIf { it.id==contactId } ?: return false
        if (invoice) return repo.postConnectInvoice(this, party)
        val type = if (owed) Voucher.VoucherType.PAYMENT else Voucher.VoucherType.RECEIPT
        return repo.addVoucher(Voucher(id,type,party.id,party.name,amount*100,acceptedAt,note),funds,allowAdvance=false)
    }
    fun debts(repo: PersonalRepository) = repo.debts.filter {
        repo.currency == PersonalCurrency.YER && matches(it.phone,peerPhone) && it.owed==owed && repo.debtBalance(it.id)>=amount*repo.unitScale
    }
    fun postPersonal(repo: PersonalRepository, debt: String, wallet: String): Boolean {
        if (repo.currency != PersonalCurrency.YER || !personal || !repo.durable || !compatible(repo.entries.map { it.id }) ||
            (repo.profile.phone.isNotBlank() && !matches(repo.profile.phone,phone))) return false
        if (invoice) return repo.addDebt(id,peerName,peerPhone,owed,amount*repo.unitScale,"",note,0,false)
        if (debts(repo).none { it.id==debt } || repo.wallets.none { it.id==wallet }) return false
        return repo.settleDebt(id,debt,amount*repo.unitScale,wallet,note)
    }
}

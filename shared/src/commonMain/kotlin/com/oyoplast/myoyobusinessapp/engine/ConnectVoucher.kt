package com.oyoplast.myoyobusinessapp.engine

/** Shared voucher protocol. Caller must supply an authenticated actor and trusted time.
 * Persist each successful transition using a server-side atomic version check.
 * This module does not authenticate, send notifications or post to either real ledger.
 */
enum class ConnectVoucherKind { RECEIPT, PAYMENT;
    fun opposite() = if (this == RECEIPT) PAYMENT else RECEIPT
}
enum class ConnectVoucherStatus { PENDING, APPROVED, REJECTED, REVISION_REQUESTED, CANCELLED }
enum class ConnectVoucherAction { APPROVE, REJECT, REQUEST_REVISION, RESUBMIT, CANCEL }
data class ConnectVoucherTerms(val kind: ConnectVoucherKind, val amount: Long, val currency: String, val note: String) {
    init {
        require(amount > 0 && currency in setOf("YER", "SAR", "USD"))
        require(note.length <= 500)
    }
}
data class ConnectVoucherEvent(val version: Long, val actor: String, val atMillis: Long,
    val status: ConnectVoucherStatus, val reason: String, val terms: ConnectVoucherTerms)
data class ConnectPostingIntent(val operationId: String, val accountId: String,
    val counterpartyId: String, val kind: ConnectVoucherKind, val amount: Long, val currency: String)

class ConnectVoucher private constructor(
    val id: String, val sender: String, val recipient: String, val terms: ConnectVoucherTerms,
    val status: ConnectVoucherStatus, val version: Long, private val history: List<ConnectVoucherEvent>
) {
    companion object {
        fun propose(id: String, sender: String, recipient: String, terms: ConnectVoucherTerms, atMillis: Long): ConnectVoucher {
            require(listOf(id, sender, recipient).all { it.isNotBlank() && it.length <= 128 })
            require(sender != recipient && atMillis >= 0)
            return ConnectVoucher(id, sender, recipient, terms, ConnectVoucherStatus.PENDING, 1,
                listOf(ConnectVoucherEvent(1, sender, atMillis, ConnectVoucherStatus.PENDING, "", terms)))
        }
    }
    fun events(actor: String): List<ConnectVoucherEvent> {
        require(actor == sender || actor == recipient)
        return history.toList()
    }
    fun transition(actor: String, expectedVersion: Long, action: ConnectVoucherAction,
        atMillis: Long, reason: String = "", revisedTerms: ConnectVoucherTerms? = null): ConnectVoucher {
        require(actor == sender || actor == recipient)
        require(expectedVersion == version && version < Long.MAX_VALUE && atMillis >= history.last().atMillis)
        require(reason.length <= 500 && (action == ConnectVoucherAction.RESUBMIT || revisedTerms == null))
        val nextStatus = when (action) {
            ConnectVoucherAction.APPROVE -> {
                require(actor == recipient && status == ConnectVoucherStatus.PENDING)
                ConnectVoucherStatus.APPROVED
            }
            ConnectVoucherAction.REJECT, ConnectVoucherAction.REQUEST_REVISION -> {
                require(actor == recipient && status == ConnectVoucherStatus.PENDING && reason.isNotBlank())
                if (action == ConnectVoucherAction.REJECT) ConnectVoucherStatus.REJECTED else ConnectVoucherStatus.REVISION_REQUESTED
            }
            ConnectVoucherAction.RESUBMIT -> {
                require(actor == sender && status in setOf(ConnectVoucherStatus.REJECTED, ConnectVoucherStatus.REVISION_REQUESTED))
                require(revisedTerms != null)
                ConnectVoucherStatus.PENDING
            }
            ConnectVoucherAction.CANCEL -> {
                require(actor == sender && status in setOf(ConnectVoucherStatus.PENDING, ConnectVoucherStatus.REJECTED, ConnectVoucherStatus.REVISION_REQUESTED))
                ConnectVoucherStatus.CANCELLED
            }
        }
        val nextTerms = revisedTerms ?: terms
        val nextVersion = version + 1
        return ConnectVoucher(id, sender, recipient, nextTerms, nextStatus, nextVersion,
            history + ConnectVoucherEvent(nextVersion, actor, atMillis, nextStatus, reason.trim(), nextTerms))
    }
    /** Deterministic posting intent, not proof of posting or money transfer. The ledger must
     * deduplicate by the tuple (operationId, accountId) and choose the authorized local fund.
     */
    fun postingIntent(actor: String): ConnectPostingIntent? {
        require(actor == sender || actor == recipient)
        if (status != ConnectVoucherStatus.APPROVED) return null
        return ConnectPostingIntent(id, actor, if (actor == sender) recipient else sender,
            if (actor == sender) terms.kind else terms.kind.opposite(), terms.amount, terms.currency)
    }
}

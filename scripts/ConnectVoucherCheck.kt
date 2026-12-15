import com.oyoplast.myoyobusinessapp.engine.*

fun main() {
    val t = ConnectVoucherTerms(ConnectVoucherKind.RECEIPT, 25000, "YER", "debt")
    val v = ConnectVoucher.propose("operation-1", "A", "B", t, 1)
    check(v.postingIntent("A") == null && v.postingIntent("B") == null)
    fun denied(block: () -> Unit) { check(runCatching(block).exceptionOrNull() is IllegalArgumentException) }
    denied { v.transition("X", 1, ConnectVoucherAction.APPROVE, 2) }
    denied { v.transition("A", 1, ConnectVoucherAction.APPROVE, 2) }
    denied { v.transition("B", 0, ConnectVoucherAction.APPROVE, 2) }
    denied { v.transition("B", 1, ConnectVoucherAction.REJECT, 2) }
    denied { v.events("X") }
    val rejected = v.transition("B", 1, ConnectVoucherAction.REJECT, 2, "wrong amount")
    check(rejected.status == ConnectVoucherStatus.REJECTED && rejected.postingIntent("A") == null)
    val again = rejected.transition("A", 2, ConnectVoucherAction.RESUBMIT, 3, revisedTerms = t.copy(amount = 24000))
    denied { again.transition("B", 1, ConnectVoucherAction.APPROVE, 4) }
    val approved = again.transition("B", 3, ConnectVoucherAction.APPROVE, 4)
    val a = checkNotNull(approved.postingIntent("A")); val b = checkNotNull(approved.postingIntent("B"))
    check(a.kind == ConnectVoucherKind.RECEIPT && b.kind == ConnectVoucherKind.PAYMENT)
    check(a.amount == 24000L && b.amount == a.amount && a.operationId == b.operationId)
    check(a == approved.postingIntent("A") && approved.events("A").size == 4)
    check(approved.events("A").first().terms.amount == 25000L)
    denied { approved.transition("A", 4, ConnectVoucherAction.CANCEL, 5) }
    val p = ConnectVoucher.propose("operation-2", "A", "B", t.copy(kind = ConnectVoucherKind.PAYMENT), 1)
    check(p.transition("B", 1, ConnectVoucherAction.APPROVE, 2).postingIntent("B")?.kind == ConnectVoucherKind.RECEIPT)
    val revision = p.transition("B", 1, ConnectVoucherAction.REQUEST_REVISION, 2, "note")
    check(revision.transition("A", 2, ConnectVoucherAction.CANCEL, 3).status == ConnectVoucherStatus.CANCELLED)
    denied { t.copy(amount = 0) }; denied { t.copy(currency = "INVALID") }
    denied { ConnectVoucher.propose("same", "A", "A", t, 1) }
    println("PASS: voucher protocol scenarios")
}

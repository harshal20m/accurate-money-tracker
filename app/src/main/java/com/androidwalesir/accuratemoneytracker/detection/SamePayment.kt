package com.androidwalesir.accuratemoneytracker.detection

import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectedTransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.DetectionStatus
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionSource
import kotlin.math.abs

/**
 * Decides whether a new message reports a payment that another message already did. One UPI payment can
 * bring the bank's SMS, the bank app's alert, the payment app's alert and the shop's "payment received".
 *
 * Each sender reports a payment once, so every item takes at most one message per sender: two real
 * payments of the same amount, each with an SMS and an app alert, still end up as two items.
 */
internal object SamePayment {

    sealed interface Match {
        data class Same(val item: DetectedTransactionEntity) : Match
        /** Looks alike, but could be a second payment: show it, labelled. */
        data object Maybe : Match
        data object None : Match
    }

    /** With the same account digits in both messages. */
    private const val WINDOW_MS = 2 * 60 * 60 * 1000L
    /** When one of them names no account (most payment apps don't). */
    private const val BLIND_WINDOW_MS = 30 * 60 * 1000L
    private const val CARD_WINDOW_MS = 10 * 60 * 1000L

    /** [near] has the same amount, currency and direction; [reports] the messages already merged into each. */
    fun find(new: DetectedTransactionEntity, near: List<DetectedTransactionEntity>, reports: Map<Long?, List<DetectedTransactionEntity>>): Match {
        fun all(item: DetectedTransactionEntity) = listOf(item) + reports[item.id].orEmpty()
        fun gap(item: DetectedTransactionEntity) = abs(item.receivedAt - new.receivedAt)

        if (new.refNo != null) near.firstOrNull { item -> all(item).any { it.refNo == new.refNo } }?.let { return Match.Same(it) }
        val close = near.filter { item ->
            // Two different reference numbers are two payments, whatever else matches.
            gap(item) <= WINDOW_MS && (new.refNo == null || all(item).all { it.refNo == null })
        }
        close.filter { item ->
            val known = all(item).firstNotNullOfOrNull { it.last4 }
            all(item).none { channel(it) == channel(new) } &&
                all(item).all { sameBank(it, new) } &&
                if (known == null || new.last4 == null) gap(item) <= BLIND_WINDOW_MS else sameDigits(known, new.last4)
        }.minByOrNull(::gap)?.let { return Match.Same(it) }

        val alike = close.any { item ->
            val digitsFit = all(item).all { it.last4 == null || new.last4 == null || sameDigits(it.last4, new.last4) }
            // One message may name the debit card and the other the account behind it.
            val cardAndAccount = gap(item) <= CARD_WINDOW_MS && all(item).none { channel(it) == channel(new) } && all(item).all { sameBank(it, new) }
            item.status != DetectionStatus.REJECTED && item.status != DetectionStatus.REMOVED && (digitsFit || cardAndAccount)
        }
        return if (alike) Match.Maybe else Match.None
    }

    /** "123" and "0123" are the same account: banks show three to six of the last digits. */
    fun sameDigits(a: String, b: String) = a.endsWith(b) || b.endsWith(a)

    /** Who sent it: an app, a bank's SMS (whatever the header, "VM-HDFCBK" or "AD-HDFCBN"), or another SMS sender. */
    private fun channel(d: DetectedTransactionEntity): String {
        val from = d.sender.orEmpty()
        if (isApp(d)) return from
        return BankRules.forSender(from)?.id ?: from.uppercase().split('-').maxByOrNull { it.length }.orEmpty()
    }

    private fun isApp(d: DetectedTransactionEntity) = d.source == TransactionSource.NOTIFICATION && PACKAGE.matches(d.sender.orEmpty())

    /** False only when both are known banks and they differ. */
    private fun sameBank(a: DetectedTransactionEntity, b: DetectedTransactionEntity): Boolean {
        val x = BankRules.forSender(a.sender)?.id ?: return true
        val y = BankRules.forSender(b.sender)?.id ?: return true
        return x == y
    }

    private val PACKAGE = Regex("[a-zA-Z][\\w]*(\\.[a-zA-Z][\\w]*)+")
}

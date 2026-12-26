package com.androidwalesir.accuratemoneytracker.ui.feature.addtx

import com.androidwalesir.accuratemoneytracker.domain.Split
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A new entry that was started but not saved. It lives in the saved state, so closing the sheet, or Android
 * closing the app while the user looks something up elsewhere, doesn't lose it.
 */
@Serializable
data class AddDraft(
    val type: TransactionType,
    val expr: String,
    val accountId: Long,
    val toAccountId: Long?,
    val toAmountText: String,
    val rateText: String,
    val categoryId: Long?,
    val categoryPreset: Boolean,
    val day: Int,
    /** The calendar day the sheet was opened for; [day] differs when the user picked another date. */
    val openedFor: Int,
    val note: String,
    val merchant: String,
    val paymentMode: String?,
    val tagsText: String,
    val projectId: Long?,
    val showMore: Boolean,
    val split: Split? = null,
) {
    fun toJson(): String = Json.encodeToString(serializer(), this)

    /** The draft, opened again for [req]: a newly tapped day, account, type or project wins over the old one. */
    fun toForm(req: AddRequest, day: LocalDate): AddTxForm {
        val newType = req.type ?: type
        return AddTxForm(
            visible = true, ready = true, plainNew = true, restored = true, openedFor = day,
            type = newType, expr = expr, accountId = req.accountId ?: accountId, toAccountId = toAccountId,
            toAmountText = toAmountText, rateText = rateText,
            categoryId = categoryId.takeIf { newType == type }, categoryPreset = categoryPreset,
            date = if (DayKey.of(day) == openedFor) DayKey.toDate(this.day) else day,
            note = note, merchant = merchant, paymentMode = paymentMode, tagsText = tagsText,
            projectId = req.projectId.takeIf { it != 0L } ?: projectId, showMore = showMore, split = split.takeIf { newType == TransactionType.EXPENSE },
        )
    }

    companion object {
        /** Null when there is nothing worth keeping: only defaults were filled in. */
        fun of(f: AddTxForm): AddDraft? {
            if (!f.plainNew) return null
            // A favourite waiting for its amount is one tap away again.
            if (f.favourite != null && f.expr.isBlank()) return null
            if (listOf(f.expr, f.note, f.merchant, f.tagsText, f.toAmountText).all { it.isBlank() }) return null
            return AddDraft(
                f.type, f.expr, f.accountId, f.toAccountId, f.toAmountText, f.rateText, f.categoryId, f.categoryPreset,
                DayKey.of(f.date), DayKey.of(f.openedFor), f.note, f.merchant, f.paymentMode, f.tagsText, f.projectId, f.showMore, f.split,
            )
        }

        fun fromJson(s: String): AddDraft? = runCatching { Json.decodeFromString(serializer(), s) }.getOrNull()
    }
}

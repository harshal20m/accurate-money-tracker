package com.androidwalesir.accuratemoneytracker.core.money

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Evaluates the add-sheet keypad input: numbers joined by + − ×, where × binds tighter.
 * Example: "100+2×25" = 150. Results are rounded half-even to the currency's minor units.
 * Returns null for incomplete or invalid input (e.g. trailing operator) and for negative totals.
 */
object KeypadExpression {
    const val PLUS = '+'
    const val MINUS = '−'
    const val TIMES = '×'
    private val OPS = setOf(PLUS, MINUS, TIMES, '-', '*', 'x')

    fun evaluate(expr: String, currency: CurrencyCode): Money? {
        val tokens = tokenize(expr) ?: return null
        if (tokens.isEmpty()) return null
        // tokens alternate: number, op, number, ...
        val terms = mutableListOf<BigDecimal>()
        val signs = mutableListOf<Int>()
        var current = tokens[0] as BigDecimal
        var sign = 1
        var i = 1
        while (i < tokens.size) {
            val op = tokens[i] as Char
            val next = tokens[i + 1] as BigDecimal
            if (op == TIMES) {
                current = current.multiply(next)
            } else {
                terms += current; signs += sign
                current = next
                sign = if (op == PLUS) 1 else -1
            }
            i += 2
        }
        terms += current; signs += sign
        val total = terms.indices.fold(BigDecimal.ZERO) { acc, k ->
            if (signs[k] > 0) acc.add(terms[k]) else acc.subtract(terms[k])
        }
        if (total.signum() < 0) return null
        return runCatching { Money.ofMajor(total.setScale(currency.minorUnits, RoundingMode.HALF_EVEN), currency) }.getOrNull()
    }

    /** True if the expression contains an operator (UI shows "=" preview then). */
    fun hasOperator(expr: String) = expr.any { it in OPS }

    private fun tokenize(expr: String): List<Any>? {
        val out = mutableListOf<Any>()
        val num = StringBuilder()
        for (c in expr) {
            when {
                c.isDigit() || c == '.' -> num.append(c)
                c in OPS -> {
                    if (num.isEmpty()) return null
                    out += num.toString().toBigDecimalOrNull() ?: return null
                    num.clear()
                    out += when (c) { '-' -> MINUS; '*', 'x' -> TIMES; else -> c }
                }
                c.isWhitespace() -> Unit
                else -> return null
            }
        }
        if (num.isEmpty()) return if (out.isEmpty()) emptyList() else null
        out += num.toString().toBigDecimalOrNull() ?: return null
        return out
    }
}

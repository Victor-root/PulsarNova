package com.supernova.launcher.search

import kotlin.math.abs
import kotlin.math.pow

// On-device evaluator behind the search microresults: arithmetic expressions
// ("5*8+2") and unit conversions (UnitConverter). Anything that
// doesn't parse returns null so the search surface shows nothing rather than
// a junk row. Pure Kotlin, no Android types, fully unit-testable.
object Calculator {

    data class Result(val display: String)

    // `decimalMark` is the one the phone's language writes numbers with.
    fun evaluate(raw: String, decimalMark: Char = '.'): Result? =
        evaluated(raw)?.let { Result(decimalPoint.replace(it.display, decimalMark.toString())) }

    private val decimalPoint = Regex("""(?<=\d)\.(?=\d)""")

    private fun evaluated(raw: String): Result? {
        val text = normalizeNumbers(raw.trim().lowercase())?.ifEmpty { null } ?: return null
        return UnitConverter.convert(text)?.let(::Result) ?: evaluateExpression(text)
    }

    // ------------------------------------------------------------- numbers

    private val numberRun = Regex("""\d[\d.,]*""")

    // Every number rewritten with a plain '.' decimal point and no grouping,
    // or null for one that can't be read. Commas used to be dropped as
    // thousands separators, so "1,5+1" - one and a half, as much of the
    // world writes it - came out as 16.
    private fun normalizeNumbers(text: String): String? {
        if (',' !in text) return text
        var invalid = false
        val normalized = numberRun.replace(text) { match ->
            normalizeRun(match.value) ?: run {
                invalid = true
                match.value
            }
        }
        return if (invalid) null else normalized
    }

    // A comma groups digits in "1,000" and "12,345,678", and in India's
    // "1,00,000" (pairs after the first thousand); with a point as well it
    // groups in "1,234.5". It is the decimal point in "1,5" or "3,14" - one
    // comma not followed by exactly three digits - and in "1.234,5", where
    // it comes after the points.
    private fun normalizeRun(run: String): String? {
        if (',' !in run) return run
        val lastComma = run.lastIndexOf(',')
        val lastPoint = run.lastIndexOf('.')
        if (lastPoint >= 0) {
            return if (lastPoint > lastComma) run.replace(",", "") else run.replace(".", "").replace(',', '.')
        }
        val groups = run.split(',')
        if (groups.size == 2 && groups[1].length != 3) {
            return if (groups[1].isEmpty()) null else "${groups[0]}.${groups[1]}"
        }
        val tail = groups.drop(1)
        if (tail.last().length != 3 || tail.any { it.length !in 2..3 }) return null
        return groups.joinToString("")
    }

    // ----------------------------------------------------------- expression

    private sealed class Token {
        class Num(val value: Double) : Token()
        class Op(val symbol: Char) : Token()
        object Open : Token()
        object Close : Token()
    }

    private fun evaluateExpression(text: String): Result? {
        val tokens = tokenize(text) ?: return null
        // A bare number is a query, not a calculation.
        if (tokens.none { it is Token.Op }) return null
        val value = evalRpn(toRpn(tokens) ?: return null) ?: return null
        if (!value.isFinite()) return null
        return Result("= ${formatNumber(value)}")
    }

    private fun tokenize(text: String): List<Token>? {
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == ' ' -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    while (i < text.length && (text[i].isDigit() || text[i] == '.')) i++
                    val value = text.substring(start, i).toDoubleOrNull() ?: return null
                    tokens.add(Token.Num(value))
                }
                c == '(' -> { tokens.add(Token.Open); i++ }
                c == ')' -> { tokens.add(Token.Close); i++ }
                c in "+*/%^" || c == '×' || c == '÷' -> {
                    tokens.add(Token.Op(when (c) { '×' -> '*'; '÷' -> '/'; else -> c }))
                    i++
                }
                c == '-' -> {
                    // Unary minus folds into the following number.
                    val prev = tokens.lastOrNull()
                    val unary = prev == null || prev is Token.Op || prev is Token.Open
                    if (unary) {
                        i++
                        val start = i
                        while (i < text.length && (text[i].isDigit() || text[i] == '.')) i++
                        if (start == i) return null
                        val value = text.substring(start, i).toDoubleOrNull() ?: return null
                        tokens.add(Token.Num(-value))
                    } else {
                        tokens.add(Token.Op('-'))
                        i++
                    }
                }
                else -> return null
            }
        }
        return tokens.takeIf { it.isNotEmpty() }
    }

    private fun precedence(op: Char): Int = when (op) {
        '^' -> 3
        '*', '/', '%' -> 2
        else -> 1
    }

    private fun toRpn(tokens: List<Token>): List<Token>? {
        val output = mutableListOf<Token>()
        val stack = ArrayDeque<Token>()
        for (token in tokens) {
            when (token) {
                is Token.Num -> output.add(token)
                is Token.Op -> {
                    while (stack.isNotEmpty()) {
                        val top = stack.last() as? Token.Op ?: break
                        val leftAssoc = token.symbol != '^'
                        val outranked = precedence(top.symbol) > precedence(token.symbol) ||
                            (leftAssoc && precedence(top.symbol) == precedence(token.symbol))
                        if (!outranked) break
                        output.add(stack.removeLast())
                    }
                    stack.addLast(token)
                }
                is Token.Open -> stack.addLast(token)
                is Token.Close -> {
                    while (stack.isNotEmpty() && stack.last() !is Token.Open) {
                        output.add(stack.removeLast())
                    }
                    if (stack.isEmpty()) return null
                    stack.removeLast()
                }
            }
        }
        while (stack.isNotEmpty()) {
            val top = stack.removeLast()
            if (top is Token.Open) return null
            output.add(top)
        }
        return output
    }

    private fun evalRpn(rpn: List<Token>): Double? {
        val stack = ArrayDeque<Double>()
        for (token in rpn) {
            when (token) {
                is Token.Num -> stack.addLast(token.value)
                is Token.Op -> {
                    if (stack.size < 2) return null
                    val b = stack.removeLast()
                    val a = stack.removeLast()
                    stack.addLast(
                        when (token.symbol) {
                            '+' -> a + b
                            '-' -> a - b
                            '*' -> a * b
                            '/' -> a / b
                            '%' -> a % b
                            '^' -> a.pow(b)
                            else -> return null
                        }
                    )
                }
                else -> return null
            }
        }
        return stack.singleOrNull()
    }

    private fun formatNumber(value: Double): String {
        if (value == 0.0) return "0"
        if (abs(value) >= 1e15 || abs(value) < 1e-9) return value.toString()
        val whole = value.toLong()
        if (whole.toDouble() == value) return whole.toString()
        // Up to 6 decimals, trailing zeros trimmed.
        return String.format(java.util.Locale.ROOT, "%.6f", value).trimEnd('0').trimEnd('.')
    }
}

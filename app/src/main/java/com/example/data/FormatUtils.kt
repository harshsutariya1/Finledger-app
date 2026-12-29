package com.example.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

fun formatMoney(amount: Double, currencySymbol: String = "₹", showSign: Boolean = false): String {
    val safeAmount = if (amount.isFinite()) amount else 0.0
    val symbols = DecimalFormatSymbols(Locale.US)
    val absVal = abs(safeAmount)
    val formatted = if (currencySymbol == "₹") {
        formatIndianNumber(absVal)
    } else {
        DecimalFormat("#,##0.00", symbols).format(absVal)
    }
    return when {
        safeAmount < -0.001 -> "-$currencySymbol$formatted"
        showSign && safeAmount > 0.001 -> "+$currencySymbol$formatted"
        else -> "$currencySymbol$formatted"
    }
}

fun formatMoneyCompact(amount: Double, currencySymbol: String = "₹"): String {
    val safeAmount = if (amount.isFinite()) amount else 0.0
    val absVal = abs(safeAmount)
    val whole = absVal == absVal.toLong().toDouble()
    val str = if (whole) {
        if (currencySymbol == "₹") formatIndianInteger(absVal.toLong())
        else DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US)).format(absVal.toLong())
    } else {
        if (currencySymbol == "₹") formatIndianNumber(absVal)
        else DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US)).format(absVal)
    }
    return if (safeAmount < -0.001) "-$currencySymbol$str" else "$currencySymbol$str"
}

private fun formatIndianInteger(value: Long): String {
    val s = value.toString()
    if (s.length <= 3) return s
    val last3 = s.takeLast(3)
    var rest = s.dropLast(3)
    val groups = mutableListOf<String>()
    while (rest.length > 2) {
        groups.add(0, rest.takeLast(2))
        rest = rest.dropLast(2)
    }
    if (rest.isNotEmpty()) groups.add(0, rest)
    return groups.joinToString(",") + "," + last3
}

private fun formatIndianNumber(value: Double): String {
    val twoDec = String.format(Locale.US, "%.2f", value)
    val parts = twoDec.split(".")
    val intPart = parts[0].toLongOrNull() ?: 0L
    val fracPart = parts.getOrNull(1) ?: "00"
    return "${formatIndianInteger(intPart)}.$fracPart"
}

fun formatDateFull(epochMs: Long): String =
    SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(epochMs))

fun formatDateShort(epochMs: Long): String =
    SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(epochMs))

fun formatTime12h(epochMs: Long): String =
    SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(epochMs)).uppercase(Locale.getDefault())

fun formatMonthYear(epochMs: Long): String =
    SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(epochMs))

fun formatDayMonthShort(epochMs: Long): String =
    SimpleDateFormat("dd/MM", Locale.getDefault()).format(Date(epochMs))

/**
 * Evaluates simple + - * / expressions entered in the transaction calculator.
 */
fun evaluateSimpleExpression(raw: String): Double? {
    val expr = raw.replace("×", "*").replace("÷", "/").replace(" ", "")
    if (expr.isEmpty()) return null
    return try {
        var pos = 0
        fun peek(): Char = if (pos < expr.length) expr[pos] else '\u0000'
        fun eat(expected: Char): Boolean {
            if (peek() == expected) {
                pos++
                return true
            }
            return false
        }
        fun parseFactor(): Double {
            if (eat('+')) return parseFactor()
            if (eat('-')) return -parseFactor()
            val start = pos
            while (peek().isDigit() || peek() == '.') pos++
            if (start == pos) throw IllegalArgumentException("Unexpected char")
            return expr.substring(start, pos).toDouble()
        }
        fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                x = when {
                    eat('*') -> x * parseFactor()
                    eat('/') -> {
                        val d = parseFactor()
                        if (abs(d) < 1e-9) throw ArithmeticException("Division by zero")
                        x / d
                    }
                    else -> return x
                }
            }
        }
        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+') -> x + parseTerm()
                    eat('-') -> x - parseTerm()
                    else -> return x
                }
            }
        }
        val result = parseExpression()
        if (pos != expr.length || result.isNaN() || result.isInfinite()) null else result
    } catch (_: Exception) {
        null
    }
}

/**
 * Allows only local content/resource URIs for receipt attachments,
 * preventing unexpected remote fetches or arbitrary internal file reads.
 */
fun isSafeLocalAttachmentUri(raw: String?): Boolean {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.length > 500) return false
    val scheme = runCatching { Uri.parse(trimmed).scheme?.lowercase(Locale.US) }.getOrNull()
    return scheme == "content" || scheme == "android.resource"
}

private fun csvEscape(raw: String): String {
    val singleLine = raw.replace("\r", " ").replace("\n", " ")
    val neutralized = when (singleLine.firstOrNull()) {
        '=', '+', '-', '@', '\t', '\r' -> "'$singleLine"
        else -> singleLine
    }
    return neutralized.replace("\"", "\"\"")
}

fun shareCsvExport(
    context: Context,
    transactions: List<TransactionRecord>,
    periodLabel: String,
    currencySymbol: String
) {
    val header = "Date,Time,Type,Category,Account,To Account,Amount ($currencySymbol),Note\n"
    val body = transactions.joinToString("\n") { tx ->
        val date = formatDateFull(tx.timestampEpochMs)
        val time = formatTime12h(tx.timestampEpochMs)
        val cat = csvEscape(tx.category)
        val acc = csvEscape(tx.accountName)
        val toAcc = csvEscape(tx.toAccountName.orEmpty())
        val note = csvEscape(tx.note.orEmpty())
        val safeAmt = if (tx.amount.isFinite()) tx.amount else 0.0
        "$date,$time,${tx.type},\"$cat\",\"$acc\",\"$toAcc\",$safeAmt,\"$note\""
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_SUBJECT, "FinLedger Export - $periodLabel")
        putExtra(Intent.EXTRA_TEXT, header + body)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Export transactions"))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app available to share CSV export.", Toast.LENGTH_SHORT).show()
    }
}

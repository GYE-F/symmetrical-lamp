package com.moneytrack.app

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

fun formatMoney(fen: Long): String =
    String.format(Locale.US, "¥%,.2f", BigDecimal.valueOf(fen, 2))

fun formatYuanInput(fen: Long): String =
    BigDecimal.valueOf(fen, 2).stripTrailingZeros().toPlainString()

fun parsePositiveYuanToFen(input: String): Long? {
    val value = parseYuan(input) ?: return null
    if (value <= BigDecimal.ZERO) return null
    return value.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()
}

fun parseSignedYuanToFen(input: String): Long? {
    val value = parseYuan(input) ?: return null
    return value.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()
}

private fun parseYuan(input: String): BigDecimal? {
    val cleaned = input.trim()
        .replace(",", "")
        .replace("，", "")
        .replace("¥", "")
        .replace("￥", "")
        .replace("元", "")
        .replace(" ", "")
    if (cleaned.isEmpty()) return null
    return cleaned.toBigDecimalOrNull()
}

fun currentMonth(): String = YearMonth.now().toString()

fun shiftMonth(month: String, delta: Long): String = try {
    YearMonth.parse(month).plusMonths(delta).toString()
} catch (_: Exception) {
    currentMonth()
}

fun monthLabel(month: String): String = try {
    val ym = YearMonth.parse(month)
    "${ym.year}年${ym.monthValue}月"
} catch (_: Exception) {
    month
}

fun dateToUtcMillis(date: String): Long? = try {
    LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
} catch (_: Exception) {
    null
}

fun utcMillisToDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()

fun accountBalance(account: AccountEntity, transactions: List<TransactionEntity>): Long {
    var balance = account.initialBalanceFen
    for (t in transactions) {
        when (t.type) {
            TxType.INCOME -> if (t.account == account.name) balance += t.amount
            TxType.EXPENSE -> if (t.account == account.name) balance -= t.amount
            TxType.TRANSFER -> {
                if (t.account == account.name) balance -= t.amount
                if (t.toAccount == account.name) balance += t.amount
            }
        }
    }
    return balance
}

fun netWorth(accounts: List<AccountEntity>, transactions: List<TransactionEntity>): Long {
    val initial = accounts.sumOf { it.initialBalanceFen }
    val flow = transactions.sumOf { t ->
        when (t.type) {
            TxType.INCOME -> t.amount
            TxType.EXPENSE -> -t.amount
            else -> 0L
        }
    }
    return initial + flow
}

fun List<TransactionEntity>.forMonth(month: String): List<TransactionEntity> =
    filter { it.date.startsWith(month) }

fun List<TransactionEntity>.incomeTotal(): Long =
    filter { it.type == TxType.INCOME }.sumOf { it.amount }

fun List<TransactionEntity>.expenseTotal(): Long =
    filter { it.type == TxType.EXPENSE }.sumOf { it.amount }

fun monthExpense(transactions: List<TransactionEntity>, month: String): Long =
    transactions.forMonth(month).filter { it.type == TxType.EXPENSE }.sumOf { it.amount }

fun monthCategoryExpense(
    transactions: List<TransactionEntity>,
    month: String
): Map<String, Long> =
    transactions.forMonth(month)
        .filter { it.type == TxType.EXPENSE }
        .groupBy { it.category }
        .mapValues { (_, list) -> list.sumOf { it.amount } }

fun savingsRatePercent(income: Long, expense: Long): Float? {
    if (income <= 0) return null
    return (income - expense).toFloat() / income.toFloat() * 100f
}

fun percentChange(current: Long, previous: Long): Float? {
    if (previous <= 0) return null
    return (current - previous).toFloat() / previous.toFloat() * 100f
}

fun formatDateTime(epochMillis: Long): String =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMillis))

fun PendingTransactionEntity.toDraftTransaction(): TransactionEntity = TransactionEntity(
    id = 0,
    title = counterparty.ifBlank { title },
    amount = amount,
    type = type,
    category = category,
    account = account,
    date = date,
    note = note,
    uid = UUID.randomUUID().toString(),
    dedupeKey = dedupeKey,
    counterparty = counterparty
)

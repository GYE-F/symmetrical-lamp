package com.moneytrack.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UtilsTest {
    @Test
    fun parsesYuanToFen() {
        assertEquals(1234L, parsePositiveYuanToFen("12.34"))
        assertEquals(123450L, parsePositiveYuanToFen("1,234.5"))
        assertEquals(1990L, parsePositiveYuanToFen("¥19.90"))
        assertNull(parsePositiveYuanToFen("0"))
        assertNull(parsePositiveYuanToFen("-5"))
        assertNull(parsePositiveYuanToFen("abc"))
    }

    @Test
    fun parsesSignedYuanToFen() {
        assertEquals(-1234L, parseSignedYuanToFen("-12.34"))
        assertEquals(0L, parseSignedYuanToFen("0"))
        assertEquals(1234L, parseSignedYuanToFen("+12.34"))
    }

    @Test
    fun shiftsMonthAcrossYearBoundary() {
        assertEquals("2027-01", shiftMonth("2026-12", 1))
        assertEquals("2025-12", shiftMonth("2026-01", -1))
        assertEquals(currentMonth(), shiftMonth("bad", 0))
    }

    @Test
    fun accountBalanceHandlesIncomeExpenseAndTransfer() {
        val accounts = listOf(
            AccountEntity("现金", AccountTypes.CASH, 10000L),
            AccountEntity("微信", AccountTypes.EWALLET, 0L)
        )
        val transactions = listOf(
            TransactionEntity(
                title = "工资", amount = 200000L, type = TxType.INCOME,
                category = "工资", account = "现金", date = "2026-12-01", uid = "u1"
            ),
            TransactionEntity(
                title = "午饭", amount = 3000L, type = TxType.EXPENSE,
                category = "餐饮", account = "现金", date = "2026-12-02", uid = "u2"
            ),
            TransactionEntity(
                title = "转账", amount = 5000L, type = TxType.TRANSFER,
                category = "转账", account = "现金", toAccount = "微信",
                date = "2026-12-03", uid = "u3"
            )
        )
        assertEquals(202000L, accountBalance(accounts[0], transactions))
        assertEquals(5000L, accountBalance(accounts[1], transactions))
        assertEquals(207000L, netWorth(accounts, transactions))
    }

    @Test
    fun calculatesSavingsRateAndMonthChange() {
        assertEquals(60f, savingsRatePercent(10000L, 4000L)!!, 0.01f)
        assertEquals(-20f, savingsRatePercent(10000L, 12000L)!!, 0.01f)
        assertNull(savingsRatePercent(0L, 1000L))
        assertEquals(20f, percentChange(120L, 100L)!!, 0.01f)
        assertEquals(-25f, percentChange(75L, 100L)!!, 0.01f)
        assertNull(percentChange(100L, 0L))
    }

    @Test
    fun aggregatesMonthlyExpenseByCategory() {
        val transactions = listOf(
            TransactionEntity(
                title = "咖啡", amount = 1000L, type = TxType.EXPENSE,
                category = "餐饮", account = "微信", date = "2026-12-01", uid = "a"
            ),
            TransactionEntity(
                title = "地铁", amount = 500L, type = TxType.EXPENSE,
                category = "交通", account = "微信", date = "2026-12-02", uid = "b"
            ),
            TransactionEntity(
                title = "工资", amount = 5000L, type = TxType.INCOME,
                category = "工资", account = "微信", date = "2026-12-03", uid = "c"
            ),
            TransactionEntity(
                title = "上月咖啡", amount = 900L, type = TxType.EXPENSE,
                category = "餐饮", account = "微信", date = "2026-11-20", uid = "d"
            )
        )
        assertEquals(1500L, monthExpense(transactions, "2026-12"))
        assertEquals(mapOf("餐饮" to 1000L, "交通" to 500L), monthCategoryExpense(transactions, "2026-12"))
    }

    @Test
    fun pendingDraftUsesCounterpartyAsTitle() {
        val pending = PendingTransactionEntity(
            title = "微信支付",
            counterparty = "瑞幸咖啡",
            amount = 1990L,
            type = TxType.EXPENSE,
            account = "微信",
            category = "餐饮",
            occurredAt = 1_798_000_000_000L,
            date = "2026-12-29",
            sourcePackage = "com.tencent.mm",
            sourceName = "微信",
            dedupeKey = "auto:test"
        )
        val draft = pending.toDraftTransaction()
        assertEquals("瑞幸咖啡", draft.title)
        assertEquals("瑞幸咖啡", draft.counterparty)
        assertEquals("auto:test", draft.dedupeKey)
        assertEquals("微信", draft.account)
    }

    @Test
    fun dateConversionRoundTrips() {
        val millis = dateToUtcMillis("2026-12-29")
        assertEquals("2026-12-29", utcMillisToDate(millis!!))
        assertNull(dateToUtcMillis("not-a-date"))
    }
}

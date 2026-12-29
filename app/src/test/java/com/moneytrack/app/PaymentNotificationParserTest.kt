package com.moneytrack.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentNotificationParserTest {
    @Test
    fun parsesWeChatExpense() {
        val parsed = PaymentNotificationParser.parse("微信支付", "已支付¥19.90")
        assertNotNull(parsed)
        assertEquals(1990L, parsed!!.amountFen)
        assertEquals(TxType.EXPENSE, parsed.type)
        assertEquals("", parsed.counterparty)
    }

    @Test
    fun parsesWeChatExpenseWithCounterparty() {
        val parsed = PaymentNotificationParser.parse("微信支付", "向瑞幸咖啡付款¥19.90")
        assertNotNull(parsed)
        assertEquals(1990L, parsed!!.amountFen)
        assertEquals(TxType.EXPENSE, parsed.type)
        assertEquals("瑞幸咖啡", parsed.counterparty)
    }

    @Test
    fun parsesAlipayExpenseWithPayee() {
        val parsed = PaymentNotificationParser.parse(
            "支付宝",
            "你有一笔19.90元的支出，收款方：瑞幸咖啡"
        )
        assertNotNull(parsed)
        assertEquals(1990L, parsed!!.amountFen)
        assertEquals(TxType.EXPENSE, parsed.type)
        assertEquals("瑞幸咖啡", parsed.counterparty)
    }

    @Test
    fun parsesIncomeNotification() {
        val parsed = PaymentNotificationParser.parse("微信支付", "收款到账¥100.00")
        assertNotNull(parsed)
        assertEquals(10000L, parsed!!.amountFen)
        assertEquals(TxType.INCOME, parsed.type)
    }

    @Test
    fun prefersPaymentAmountOverBalance() {
        val parsed = PaymentNotificationParser.parse("微信支付", "余额¥100.00，已支付¥19.90")
        assertNotNull(parsed)
        assertEquals(1990L, parsed!!.amountFen)
    }

    @Test
    fun usesNonGenericTitleAsCounterparty() {
        val parsed = PaymentNotificationParser.parse("瑞幸咖啡", "已支付¥19.90")
        assertNotNull(parsed)
        assertEquals("瑞幸咖啡", parsed!!.counterparty)
    }

    @Test
    fun ignoresNotificationsWithoutPaymentAmount() {
        assertNull(PaymentNotificationParser.parse("微信支付", "你已绑定银行卡"))
        assertNull(PaymentNotificationParser.parse("支付宝", "到账时间 2026-12-29 12:00"))
    }

    @Test
    fun parsesIncomeArrival() {
        val parsed = PaymentNotificationParser.parse("支付宝", "你有一笔100.00元的收入")
        assertNotNull(parsed)
        assertEquals(10000L, parsed!!.amountFen)
        assertEquals(TxType.INCOME, parsed.type)
    }
}

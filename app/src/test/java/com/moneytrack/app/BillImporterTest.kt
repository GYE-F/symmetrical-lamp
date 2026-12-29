package com.moneytrack.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BillImporterTest {
    private val sampleCsv = """
        微信支付账单明细
        交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注
        2026-12-29 12:00:00,商户消费,瑞幸咖啡,拿铁,支出,¥19.90,微信,支付成功,4200000001,M001,
        2026-12-29 13:00:00,转账,张三,红包,收入,100.00,微信,已收钱,4200000002,M002,
        2026-12-29 14:00:00,其他,零钱通,转入零钱通,不计收支,50.00,微信,支付成功,4200000003,M003,
        2026-12-29 15:00:00,商户消费,便利店,矿泉水,支出,3.00,微信,支付成功,4200000001,M001,
    """.trimIndent()

    @Test
    fun parsesBillAndSkipsNeutralRows() {
        val result = BillImporter.parseText(sampleCsv)
        assertEquals(3, result.items.size)
        assertEquals(1, result.neutralSkipped)
        assertEquals(0, result.invalidRows)
        assertEquals(setOf("微信"), result.accounts)

        val first = result.items[0]
        assertEquals("瑞幸咖啡 拿铁", first.title)
        assertEquals(1990L, first.amount)
        assertEquals("2026-12-29", first.date)
        assertEquals(TxType.EXPENSE, first.type)
        assertEquals("餐饮", first.category)
        assertEquals("bill:id:4200000001", first.dedupeKey)

        val income = result.items[1]
        assertEquals(TxType.INCOME, income.type)
        assertEquals(10000L, income.amount)
        assertEquals("红包", income.category)
        assertEquals("bill:id:4200000002", income.dedupeKey)

        assertEquals(result.items[0].dedupeKey, result.items[2].dedupeKey)
    }

    @Test
    fun usesOccurrenceSuffixWhenTransactionIdMissing() {
        val csv = """
            交易时间,交易对方,商品,收/支,金额(元),支付方式
            2026-12-29 10:00:00,咖啡店,咖啡,支出,10.00,微信
            2026-12-29 10:00:00,咖啡店,咖啡,支出,10.00,微信
        """.trimIndent()
        val result = BillImporter.parseText(csv)
        assertEquals(2, result.items.size)
        assertNotEquals(result.items[0].dedupeKey, result.items[1].dedupeKey)
        assertTrue(result.items[0].dedupeKey!!.startsWith("bill:hash:"))
    }

    @Test
    fun decodesUtf8BomAndGbk() {
        val original = "交易时间,金额\n"
        val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            original.toByteArray(Charsets.UTF_8)
        assertEquals(original, BillImporter.decodeText(utf8Bom))
        val gbk = original.toByteArray(charset("GB18030"))
        assertEquals(original, BillImporter.decodeText(gbk))
    }
}

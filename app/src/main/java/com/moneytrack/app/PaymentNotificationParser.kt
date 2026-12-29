package com.moneytrack.app

import java.math.BigDecimal
import java.math.RoundingMode

data class ParsedPayment(
    val amountFen: Long,
    val type: String,
    val counterparty: String
)

object PaymentNotificationParser {
    private val incomeKeywords = listOf(
        "收款到账", "已收钱", "收款成功", "已收款", "收入", "转入", "向你转账"
    )
    private val expenseKeywords = listOf(
        "已支付", "支付成功", "付款成功", "支出", "消费", "扣款", "付款", "支付", "转出"
    )
    private val genericTitles = listOf(
        "微信支付", "微信", "收款助手", "支付宝", "支付宝支付", "交易提醒",
        "支付通知", "服务通知", "微信支付通知", "支付宝通知"
    )
    private val amountKeywordPattern = Regex(
        "(?:已支付|支付成功|付款成功|支出|消费|扣款|付款|支付(?!单号|方式|时间|密码|账户|宝)|" +
            "收款到账|已收钱|收款成功|已收款|收入|转入|转出|到账(?!时间|日期|单号)|收款(?!方))" +
            "\\s*[¥￥]?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)"
    )
    private val currencyAmountPattern = Regex("[¥￥]\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)")
    private val yuanAmountPattern = Regex("([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*元")
    private val plainIncomePattern = Regex("收款(?!方)")
    private val arrivalPattern = Regex("到账(?!时间|日期|单号)")
    private val counterpartyPatterns = listOf(
        Regex("(?:收款方|商户名称|商户(?!单号)|交易对方|对方名称|对方)[:：]?\\s*([^，,。；;\\s]{1,24})"),
        Regex("(?:向|付款给|支付给|转账给)\\s*([^，,。；;\\s]{1,24}?)\\s*(?:付款|支付|转账)"),
        Regex("在\\s*([^，,。；;\\s]{1,24}?)\\s*(?:消费|付款|支付)"),
        Regex("(?:来自|收到)\\s*([^，,。；;\\s]{1,24}?)\\s*(?:的|转账|红包)"),
        Regex("([^，,。；;\\s]{1,24})\\s*向你(?:转账|付款|支付)")
    )

    fun parse(title: String, body: String): ParsedPayment? {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        if (cleanBody.isBlank()) return null

        val type = detectType(cleanBody) ?: return null
        val amountFen = parseAmount(cleanBody) ?: return null
        val counterparty = extractCounterparty(cleanTitle, cleanBody)
        return ParsedPayment(amountFen, type, counterparty)
    }

    private fun detectType(body: String): String? {
        val income = incomeKeywords.any { body.contains(it) } ||
            plainIncomePattern.containsMatchIn(body) ||
            arrivalPattern.containsMatchIn(body)
        if (income) return TxType.INCOME
        if (expenseKeywords.any { body.contains(it) }) return TxType.EXPENSE
        return null
    }

    private fun parseAmount(body: String): Long? {
        val raw = amountKeywordPattern.find(body)?.groupValues?.getOrNull(1)
            ?: currencyAmountPattern.find(body)?.groupValues?.getOrNull(1)
            ?: yuanAmountPattern.find(body)?.groupValues?.getOrNull(1)
            ?: return null
        val value = raw.replace(",", "").toBigDecimalOrNull() ?: return null
        if (value <= BigDecimal.ZERO) return null
        return value.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()
    }

    private fun extractCounterparty(title: String, body: String): String {
        for (pattern in counterpartyPatterns) {
            val value = pattern.find(body)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (value.isNotBlank()) return cleanName(value)
        }
        if (title.isNotBlank() && genericTitles.none { title.contains(it) }) {
            return cleanName(title)
        }
        return ""
    }

    private fun cleanName(value: String): String = value
        .trim()
        .trim('：', ':', '，', ',', '。', '.', '；', ';', '“', '”', '"')
        .take(24)
}

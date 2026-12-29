package com.moneytrack.app

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId

object AutoRecordSources {
    val names = mapOf(
        "com.tencent.mm" to "微信",
        "com.eg.android.AlipayGphone" to "支付宝"
    )
}

class AutoRecordService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val packageName = sbn.packageName ?: return
        val sourceName = AutoRecordSources.names[packageName] ?: return
        if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val bodyParts = buildList {
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()?.let { add(it) }
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()?.let { add(it) }
            extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()?.let { add(it) }
            extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()?.trim()?.let { add(it) }
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.joinToString(" ") { it.toString().trim() }
                ?.trim()
                ?.let { add(it) }
        }.filter { it.isNotBlank() }.distinct()
        val body = bodyParts.joinToString(" ")
        if (body.isBlank()) return

        val occurredAt = sbn.postTime
        val notificationKey = sbn.key ?: "${sbn.id}:${sbn.tag}"
        val rawText = listOf(title, body).filter { it.isNotBlank() }.joinToString(" | ").take(1000)

        scope.launch {
            val dao = MoneyDb.get(applicationContext).dao()
            if (dao.getSetting(SettingsKeys.AUTO_RECORD_ENABLED)?.value == "false") return@launch
            val parsed = PaymentNotificationParser.parse(title, body) ?: return@launch
            val income = parsed.type == TxType.INCOME
            val defaultTitle = when (sourceName) {
                "微信" -> if (income) "微信收款" else "微信支付"
                else -> if (income) "支付宝收款" else "支付宝支出"
            }
            val dedupeKey = "auto:$packageName:" + sha256(
                "$notificationKey|$title|$body|${parsed.amountFen}|${parsed.type}|${parsed.counterparty}"
            )
            val date = Instant.ofEpochMilli(occurredAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toString()
            val pending = PendingTransactionEntity(
                title = defaultTitle,
                counterparty = parsed.counterparty,
                amount = parsed.amountFen,
                type = parsed.type,
                account = sourceName,
                category = Categorizer.category("${parsed.counterparty} $body", income),
                occurredAt = occurredAt,
                date = date,
                note = "自动识别自${sourceName}通知",
                sourcePackage = packageName,
                sourceName = sourceName,
                rawText = rawText,
                dedupeKey = dedupeKey,
                status = PendingStatus.PENDING
            )
            dao.insertAccount(AccountEntity(sourceName, AccountTypes.infer(sourceName)))
            dao.insertPending(pending)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

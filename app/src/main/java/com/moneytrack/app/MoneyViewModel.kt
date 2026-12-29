package com.moneytrack.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

class MoneyViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = MoneyDb.get(application).dao()

    val transactions: StateFlow<List<TransactionEntity>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val accounts: StateFlow<List<AccountEntity>> =
        dao.observeAccounts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val budgets: StateFlow<List<BudgetEntity>> =
        dao.observeBudgets().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pending: StateFlow<List<PendingTransactionEntity>> =
        dao.observePending().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<Map<String, String>> =
        dao.observeSettings().map { list -> list.associate { it.key to it.value } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    private fun showMessage(text: String) {
        _message.value = text
    }

    fun saveTransaction(item: TransactionEntity) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (item.account.isNotBlank()) {
                        dao.insertAccount(AccountEntity(item.account, AccountTypes.infer(item.account)))
                    }
                    if (!item.toAccount.isNullOrBlank()) {
                        dao.insertAccount(AccountEntity(item.toAccount, AccountTypes.infer(item.toAccount)))
                    }
                    if (item.id == 0L) {
                        val id = dao.insert(item)
                        if (id == -1L) throw IllegalStateException("记录重复或无法保存")
                    } else {
                        dao.update(item)
                    }
                }
            } catch (e: Exception) {
                showMessage("保存失败：${e.message ?: "未知错误"}")
            }
        }
    }

    fun confirmPending(pending: PendingTransactionEntity, edited: TransactionEntity? = null) {
        viewModelScope.launch {
            try {
                val insertedId = withContext(Dispatchers.IO) {
                    val item = edited?.copy(
                        id = 0,
                        uid = edited.uid.ifBlank { java.util.UUID.randomUUID().toString() },
                        dedupeKey = pending.dedupeKey,
                        counterparty = edited.counterparty.ifBlank { pending.counterparty }
                    ) ?: pending.toDraftTransaction()
                    dao.insertAccount(AccountEntity(item.account, AccountTypes.infer(item.account)))
                    val id = dao.insert(item)
                    dao.updatePending(pending.copy(status = PendingStatus.CONFIRMED))
                    id
                }
                if (insertedId == -1L) showMessage("这笔记录已经在账本里了")
                else showMessage("已确认入账")
            } catch (e: Exception) {
                showMessage("确认失败：${e.message ?: "未知错误"}")
            }
        }
    }

    fun ignorePending(pending: PendingTransactionEntity) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    dao.updatePending(pending.copy(status = PendingStatus.IGNORED))
                }
                showMessage("已忽略这条待确认记录")
            } catch (e: Exception) {
                showMessage("忽略失败：${e.message ?: "未知错误"}")
            }
        }
    }

    fun setAutoRecordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                dao.putSetting(Setting(SettingsKeys.AUTO_RECORD_ENABLED, enabled.toString()))
            }
        }
    }

    fun deleteTransaction(item: TransactionEntity) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { dao.delete(item) }
            } catch (e: Exception) {
                showMessage("删除失败：${e.message ?: "未知错误"}")
            }
        }
    }

    fun restoreTransaction(item: TransactionEntity) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val id = dao.insert(item)
                    if (id == -1L) showMessage("撤销失败：记录已存在")
                }
            } catch (e: Exception) {
                showMessage("撤销失败：${e.message ?: "未知错误"}")
            }
        }
    }

    fun importBill(uri: Uri) {
        viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                val parsed = withContext(Dispatchers.IO) { BillImporter.parse(app, uri) }
                if (parsed.items.isEmpty()) {
                    showMessage(parsed.message ?: "没有识别到可导入的交易")
                    return@launch
                }
                val inserted = withContext(Dispatchers.IO) {
                    val newAccounts = parsed.accounts.map {
                        AccountEntity(it, AccountTypes.infer(it))
                    }
                    if (newAccounts.isNotEmpty()) dao.insertAccounts(newAccounts)
                    val ids = dao.insertAll(parsed.items)
                    ids.count { it > 0 }
                }
                val skipped = parsed.items.size - inserted
                val parts = mutableListOf("导入完成：新增 $inserted 笔")
                if (skipped > 0) parts += "重复跳过 $skipped 笔"
                if (parsed.neutralSkipped > 0) parts += "忽略不计收支 ${parsed.neutralSkipped} 行"
                if (parsed.invalidRows > 0) parts += "无法识别 ${parsed.invalidRows} 行"
                showMessage(parts.joinToString("，"))
            } catch (e: Exception) {
                showMessage("导入失败：${e.message ?: "未知错误"}")
            }
        }
    }

    fun setGoalFen(fen: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                dao.putSetting(Setting(SettingsKeys.GOAL_FEN, fen.toString()))
            }
        }
    }

    fun setTotalBudgetFen(fen: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                dao.putSetting(Setting(SettingsKeys.TOTAL_BUDGET_FEN, fen.toString()))
            }
        }
    }

    fun upsertBudget(category: String, amountFen: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                dao.upsertBudget(BudgetEntity(category, amountFen))
            }
        }
    }

    fun deleteBudget(category: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { dao.deleteBudget(category) }
        }
    }

    fun addAccount(account: AccountEntity) {
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) { dao.insertAccount(account) }
            if (id == -1L) showMessage("账户「${account.name}」已存在")
        }
    }

    fun updateAccount(account: AccountEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { dao.updateAccount(account) }
        }
    }

    fun deleteAccount(name: String) {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) { dao.countAccountTransactions(name) }
            if (count > 0) {
                showMessage("账户「$name」还有 $count 笔交易，不能删除")
                return@launch
            }
            withContext(Dispatchers.IO) { dao.deleteAccount(name) }
            showMessage("账户「$name」已删除")
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                val payload = withContext(Dispatchers.IO) {
                    val txns = dao.getAllTransactions()
                    val accounts = dao.getAllAccounts()
                    val budgets = dao.getAllBudgets()
                    val settings = dao.getAllSettings()
                    val pending = dao.getAllPending()

                    val root = JSONObject().apply {
                        put("version", 3)
                        put("exportedAt", System.currentTimeMillis())
                        put("settings", JSONObject().apply {
                            settings.forEach { put(it.key, it.value) }
                        })
                        put("accounts", JSONArray().apply {
                            accounts.forEach { account ->
                                put(JSONObject().apply {
                                    put("name", account.name)
                                    put("type", account.type)
                                    put("initialBalanceFen", account.initialBalanceFen)
                                })
                            }
                        })
                        put("budgets", JSONArray().apply {
                            budgets.forEach { budget ->
                                put(JSONObject().apply {
                                    put("category", budget.category)
                                    put("amountFen", budget.amountFen)
                                })
                            }
                        })
                        put("transactions", JSONArray().apply {
                            txns.forEach { t ->
                                put(JSONObject().apply {
                                    put("uid", t.uid)
                                    put("title", t.title)
                                    put("amountFen", t.amount)
                                    put("type", t.type)
                                    put("category", t.category)
                                    put("account", t.account)
                                    put("toAccount", t.toAccount.orEmpty())
                                    put("date", t.date)
                                    put("note", t.note)
                                    put("fingerprint", t.fingerprint)
                                    put("dedupeKey", t.dedupeKey.orEmpty())
                                    put("counterparty", t.counterparty)
                                })
                            }
                        })
                        put("pending", JSONArray().apply {
                            pending.forEach { p ->
                                put(JSONObject().apply {
                                    put("title", p.title)
                                    put("counterparty", p.counterparty)
                                    put("amountFen", p.amount)
                                    put("type", p.type)
                                    put("account", p.account)
                                    put("category", p.category)
                                    put("occurredAt", p.occurredAt)
                                    put("date", p.date)
                                    put("note", p.note)
                                    put("sourcePackage", p.sourcePackage)
                                    put("sourceName", p.sourceName)
                                    put("rawText", p.rawText)
                                    put("dedupeKey", p.dedupeKey)
                                    put("status", p.status)
                                    put("createdAt", p.createdAt)
                                })
                            }
                        })
                    }
                    root.toString(2)
                }
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(payload) }
                        ?: throw IllegalStateException("无法写入备份文件")
                }
                showMessage("备份已导出：${dao.getAllTransactions().size} 笔交易，${dao.getAllPending().size} 条待确认")
            } catch (e: Exception) {
                showMessage("导出失败：${e.message ?: "未知错误"}")
            }
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                val text = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
                if (text.isNullOrBlank()) {
                    showMessage("备份文件为空")
                    return@launch
                }
                val result = withContext(Dispatchers.IO) { restoreFromText(text.trim()) }
                showMessage(
                    "恢复完成：新增 ${result.transactions} 笔交易，" +
                        "${result.accounts} 个账户，${result.pending} 条待确认"
                )
            } catch (e: Exception) {
                showMessage("恢复失败：${e.message ?: "文件格式不正确"}")
            }
        }
    }

    private data class RestoreResult(
        val transactions: Int,
        val accounts: Int,
        val pending: Int
    )

    private suspend fun restoreFromText(text: String): RestoreResult {
        if (text.startsWith("[")) {
            val array = JSONArray(text)
            val restored = restoreTransactions(array)
            return RestoreResult(restored.first, restored.second, 0)
        }

        val root = JSONObject(text)
        root.optJSONObject("settings")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                dao.putSetting(Setting(key, obj.optString(key)))
            }
        }

        var newAccounts = 0
        root.optJSONArray("accounts")?.let { array ->
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val name = o.optString("name").trim()
                if (name.isEmpty()) continue
                val id = dao.insertAccount(
                    AccountEntity(
                        name = name,
                        type = o.optString("type").ifBlank { AccountTypes.infer(name) },
                        initialBalanceFen = o.optLong("initialBalanceFen", 0)
                    )
                )
                if (id > 0) newAccounts++
            }
        }

        root.optJSONArray("budgets")?.let { array ->
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val category = o.optString("category").trim()
                val amount = o.optLong("amountFen", 0)
                if (category.isNotEmpty() && amount > 0) {
                    dao.upsertBudget(BudgetEntity(category, amount))
                }
            }
        }

        var restoredTransactions = 0
        root.optJSONArray("transactions")?.let { array ->
            val restored = restoreTransactions(array)
            restoredTransactions = restored.first
            newAccounts += restored.second
        }

        var restoredPending = 0
        root.optJSONArray("pending")?.let { array ->
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val title = o.optString("title").trim()
                val account = o.optString("account").trim()
                val date = o.optString("date").trim()
                val dedupeKey = o.optString("dedupeKey").trim()
                val amount = o.optLong("amountFen", 0)
                if (title.isEmpty() || account.isEmpty() || date.isEmpty() || dedupeKey.isEmpty() || amount <= 0) continue
                val status = o.optString("status").takeIf {
                    it == PendingStatus.PENDING || it == PendingStatus.CONFIRMED || it == PendingStatus.IGNORED
                } ?: PendingStatus.PENDING
                val id = dao.insertPending(
                    PendingTransactionEntity(
                        title = title,
                        counterparty = o.optString("counterparty"),
                        amount = amount,
                        type = o.optString("type").ifBlank { TxType.EXPENSE },
                        account = account,
                        category = o.optString("category").ifBlank { "其他" },
                        occurredAt = o.optLong("occurredAt", System.currentTimeMillis()),
                        date = date,
                        note = o.optString("note"),
                        sourcePackage = o.optString("sourcePackage").ifBlank { "unknown" },
                        sourceName = o.optString("sourceName").ifBlank { "自动记录" },
                        rawText = o.optString("rawText"),
                        dedupeKey = dedupeKey,
                        status = status,
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                if (id > 0) restoredPending++
            }
        }
        return RestoreResult(restoredTransactions, newAccounts, restoredPending)
    }

    private suspend fun restoreTransactions(array: JSONArray): Pair<Int, Int> {
        val items = mutableListOf<TransactionEntity>()
        val accounts = mutableSetOf<String>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val title = o.optString("title").trim()
            val account = o.optString("account").trim()
            val date = o.optString("date").trim()
            val amount = o.optLong("amountFen", 0)
            if (title.isEmpty() || account.isEmpty() || date.isEmpty() || amount <= 0) continue
            val type = o.optString("type").ifBlank { TxType.EXPENSE }
            val uid = o.optString("uid").ifBlank {
                val fp = o.optString("fingerprint")
                if (fp.isNotBlank()) "legacy:$fp:$i" else "legacy:${sha256("$title|$amount|$type|$date|$account")}:$i"
            }
            val toAccount = o.optString("toAccount").ifBlank { null }
            val dedupeKey = o.optString("dedupeKey").ifBlank { null }
            items += TransactionEntity(
                title = title,
                amount = amount,
                type = type,
                category = o.optString("category").ifBlank { "其他" },
                account = account,
                toAccount = toAccount,
                date = date,
                note = o.optString("note"),
                fingerprint = o.optString("fingerprint"),
                uid = uid,
                dedupeKey = dedupeKey,
                counterparty = o.optString("counterparty")
            )
            accounts += account
            if (!toAccount.isNullOrBlank()) accounts += toAccount
        }
        var newAccounts = 0
        if (accounts.isNotEmpty()) {
            val accountIds = dao.insertAccounts(accounts.map { AccountEntity(it, AccountTypes.infer(it)) })
            newAccounts = accountIds.count { it > 0 }
        }
        val ids = dao.insertAll(items)
        val inserted = ids.count { it > 0 }
        return inserted to newAccounts
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

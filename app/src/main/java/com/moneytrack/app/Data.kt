package com.moneytrack.app

import android.content.Context
import android.net.Uri
import android.os.Parcelable
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.parcelize.Parcelize
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

object SettingsKeys {
    const val GOAL_FEN = "goal_fen"
    const val TOTAL_BUDGET_FEN = "total_budget_fen"
    const val AUTO_RECORD_ENABLED = "auto_record_enabled"
}

object PendingStatus {
    const val PENDING = "PENDING"
    const val CONFIRMED = "CONFIRMED"
    const val IGNORED = "IGNORED"
}

object TxType {
    const val INCOME = "INCOME"
    const val EXPENSE = "EXPENSE"
    const val TRANSFER = "TRANSFER"

    fun label(type: String): String = when (type) {
        INCOME -> "收入"
        TRANSFER -> "转账"
        else -> "支出"
    }
}

object AccountTypes {
    const val CASH = "现金"
    const val EWALLET = "电子钱包"
    const val BANK = "银行卡"
    const val CREDIT = "信用卡"
    const val OTHER = "其他"

    val all = listOf(CASH, EWALLET, BANK, CREDIT, OTHER)

    fun infer(name: String): String = when {
        name.contains("微信") || name.contains("支付宝") -> EWALLET
        name.contains("信用卡") -> CREDIT
        name.contains("现金") -> CASH
        name.contains("银行") || name.contains("卡") -> BANK
        else -> OTHER
    }
}

val DEFAULT_CATEGORIES = listOf(
    "餐饮", "交通", "购物", "娱乐", "学习", "医疗", "生活", "通讯", "住房", "其他",
    "工资", "奖金", "退款", "红包", "其他收入"
)

val DEFAULT_ACCOUNTS = listOf("现金", "微信", "支付宝", "银行卡")

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["date"]),
        Index(value = ["account"]),
        Index(value = ["uid"], unique = true),
        Index(value = ["dedupeKey"], unique = true)
    ]
)
@Parcelize
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amount: Long, // 分，始终为正数
    val type: String, // INCOME / EXPENSE / TRANSFER
    val category: String,
    val account: String, // 转账时为转出账户
    val date: String, // yyyy-MM-dd
    val note: String = "",
    val fingerprint: String = "",
    val toAccount: String? = null,
    @ColumnInfo(defaultValue = "''") val uid: String = UUID.randomUUID().toString(),
    val dedupeKey: String? = null,
    @ColumnInfo(defaultValue = "''") val counterparty: String = ""
) : Parcelable

@Entity(tableName = "settings")
data class Setting(@PrimaryKey val key: String, val value: String)

@Entity(tableName = "accounts")
@Parcelize
data class AccountEntity(
    @PrimaryKey val name: String,
    val type: String = AccountTypes.OTHER,
    val initialBalanceFen: Long = 0
) : Parcelable

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val category: String,
    val amountFen: Long
)

@Entity(
    tableName = "pending_transactions",
    indices = [
        Index(value = ["dedupeKey"], unique = true),
        Index(value = ["status"]),
        Index(value = ["occurredAt"])
    ]
)
@Parcelize
data class PendingTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val counterparty: String = "",
    val amount: Long,
    val type: String,
    val account: String,
    val category: String,
    val occurredAt: Long,
    val date: String,
    val note: String = "",
    val sourcePackage: String,
    val sourceName: String,
    val rawText: String = "",
    val dedupeKey: String,
    val status: String = PendingStatus.PENDING,
    val createdAt: Long = System.currentTimeMillis()
) : Parcelable

@Dao
interface MoneyDao {
    @Query("SELECT * FROM transactions ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY date DESC, id DESC")
    suspend fun getAllTransactions(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<TransactionEntity>): List<Long>

    @Update
    suspend fun update(item: TransactionEntity)

    @Delete
    suspend fun delete(item: TransactionEntity)

    @Query("SELECT * FROM settings WHERE `key`=:key LIMIT 1")
    suspend fun getSetting(key: String): Setting?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSetting(setting: Setting)

    @Query("SELECT * FROM settings")
    fun observeSettings(): Flow<List<Setting>>

    @Query("SELECT * FROM settings")
    suspend fun getAllSettings(): List<Setting>

    @Query("SELECT * FROM accounts ORDER BY name")
    fun observeAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY name")
    suspend fun getAllAccounts(): List<AccountEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAccount(account: AccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAccounts(accounts: List<AccountEntity>): List<Long>

    @Update
    suspend fun updateAccount(account: AccountEntity)

    @Query("DELETE FROM accounts WHERE name=:name")
    suspend fun deleteAccount(name: String)

    @Query("SELECT COUNT(*) FROM transactions WHERE account=:name OR toAccount=:name")
    suspend fun countAccountTransactions(name: String): Int

    @Query("SELECT * FROM budgets ORDER BY category")
    fun observeBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY category")
    suspend fun getAllBudgets(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE category=:category")
    suspend fun deleteBudget(category: String)

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun countTransactions(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPending(pending: PendingTransactionEntity): Long

    @Update
    suspend fun updatePending(pending: PendingTransactionEntity)

    @Query("SELECT * FROM pending_transactions ORDER BY occurredAt DESC, id DESC")
    fun observePending(): Flow<List<PendingTransactionEntity>>

    @Query("SELECT * FROM pending_transactions WHERE status='PENDING' ORDER BY occurredAt DESC, id DESC")
    fun observePendingOnly(): Flow<List<PendingTransactionEntity>>

    @Query("SELECT * FROM pending_transactions ORDER BY occurredAt DESC, id DESC")
    suspend fun getAllPending(): List<PendingTransactionEntity>

    @Query("SELECT COUNT(*) FROM pending_transactions WHERE status='PENDING'")
    fun observePendingCount(): Flow<Int>
}

@Database(
    entities = [
        TransactionEntity::class,
        Setting::class,
        AccountEntity::class,
        BudgetEntity::class,
        PendingTransactionEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class MoneyDb : RoomDatabase() {
    abstract fun dao(): MoneyDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS index_transactions_fingerprint")
                db.execSQL("ALTER TABLE transactions ADD COLUMN toAccount TEXT")
                db.execSQL("ALTER TABLE transactions ADD COLUMN uid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE transactions ADD COLUMN dedupeKey TEXT")
                db.execSQL("UPDATE transactions SET uid = lower(hex(randomblob(16))) WHERE uid = ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_date ON transactions(date)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_account ON transactions(account)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_transactions_uid ON transactions(uid)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_transactions_dedupeKey ON transactions(dedupeKey)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS accounts (" +
                        "name TEXT NOT NULL PRIMARY KEY, " +
                        "type TEXT NOT NULL, " +
                        "initialBalanceFen INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS budgets (" +
                        "category TEXT NOT NULL PRIMARY KEY, " +
                        "amountFen INTEGER NOT NULL)"
                )

                DEFAULT_ACCOUNTS.forEach { name ->
                    val type = when (name) {
                        "微信", "支付宝" -> AccountTypes.EWALLET
                        "现金" -> AccountTypes.CASH
                        "银行卡" -> AccountTypes.BANK
                        else -> AccountTypes.OTHER
                    }
                    db.execSQL(
                        "INSERT OR IGNORE INTO accounts(name,type,initialBalanceFen) VALUES (?,?,0)",
                        arrayOf(name, type)
                    )
                }
                db.execSQL(
                    "INSERT OR IGNORE INTO accounts(name,type,initialBalanceFen) " +
                        "SELECT DISTINCT account, '其他', 0 FROM transactions WHERE account != ''"
                )
                db.execSQL("UPDATE accounts SET type='电子钱包' WHERE name IN ('微信','支付宝')")
                db.execSQL("UPDATE accounts SET type='现金' WHERE name='现金'")
                db.execSQL("UPDATE accounts SET type='银行卡' WHERE name='银行卡'")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN counterparty TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS pending_transactions (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "title TEXT NOT NULL, " +
                        "counterparty TEXT NOT NULL, " +
                        "amount INTEGER NOT NULL, " +
                        "type TEXT NOT NULL, " +
                        "account TEXT NOT NULL, " +
                        "category TEXT NOT NULL, " +
                        "occurredAt INTEGER NOT NULL, " +
                        "date TEXT NOT NULL, " +
                        "note TEXT NOT NULL, " +
                        "sourcePackage TEXT NOT NULL, " +
                        "sourceName TEXT NOT NULL, " +
                        "rawText TEXT NOT NULL, " +
                        "dedupeKey TEXT NOT NULL, " +
                        "status TEXT NOT NULL, " +
                        "createdAt INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_pending_transactions_dedupeKey " +
                        "ON pending_transactions(dedupeKey)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_pending_transactions_status " +
                        "ON pending_transactions(status)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_pending_transactions_occurredAt " +
                        "ON pending_transactions(occurredAt)"
                )
            }
        }

        private val DEFAULT_ACCOUNTS_CALLBACK = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                DEFAULT_ACCOUNTS.forEach { name ->
                    db.execSQL(
                        "INSERT OR IGNORE INTO accounts(name,type,initialBalanceFen) VALUES (?,?,0)",
                        arrayOf(name, AccountTypes.infer(name))
                    )
                }
            }
        }

        @Volatile
        private var INSTANCE: MoneyDb? = null

        fun get(context: Context): MoneyDb = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                MoneyDb::class.java,
                "moneytrack.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).addCallback(DEFAULT_ACCOUNTS_CALLBACK).build().also { INSTANCE = it }
        }
    }
}

object Categorizer {
    private val rules = listOf(
        "餐饮" to listOf("餐", "饭", "粉", "面", "奶茶", "咖啡", "食堂", "外卖", "早餐", "午餐", "晚餐", "美团", "饿了么"),
        "交通" to listOf("地铁", "公交", "打车", "滴滴", "加油", "停车", "火车", "高铁", "机票", "共享单车"),
        "购物" to listOf("淘宝", "天猫", "京东", "拼多多", "超市", "便利店", "商店", "商场"),
        "娱乐" to listOf("电影", "游戏", "会员", "音乐", "视频", "KTV", "演出"),
        "学习" to listOf("书", "课程", "文具", "考试", "培训", "学费"),
        "医疗" to listOf("医院", "药店", "诊所", "挂号", "体检"),
        "生活" to listOf("水电", "物业", "日用品", "燃气"),
        "通讯" to listOf("话费", "流量", "宽带", "中国移动", "联通", "电信")
    )

    fun category(text: String, income: Boolean): String {
        if (income) return when {
            listOf("工资", "薪资").any { text.contains(it) } -> "工资"
            listOf("奖金", "绩效", "年终").any { text.contains(it) } -> "奖金"
            text.contains("退款") -> "退款"
            text.contains("红包") -> "红包"
            else -> "其他收入"
        }
        return rules.firstOrNull { (_, words) -> words.any { text.contains(it, true) } }?.first ?: "其他"
    }
}

data class ParsedImport(
    val items: List<TransactionEntity>,
    val neutralSkipped: Int,
    val invalidRows: Int,
    val accounts: Set<String>,
    val message: String? = null
)

object BillImporter {
    fun parse(context: Context, uri: Uri): ParsedImport {
        val input = context.contentResolver.openInputStream(uri)
            ?: return ParsedImport(emptyList(), 0, 0, emptySet(), "无法读取文件")
        val bytes = input.use { it.readBytes() }
        if (bytes.isEmpty()) {
            return ParsedImport(emptyList(), 0, 0, emptySet(), "文件是空的")
        }

        return parseText(decodeText(bytes))
    }

    internal fun parseText(text: String): ParsedImport {
        val lines = text.split(Regex("\r\n|\n|\r"))
        val headerKeywords = listOf("金额", "交易时间", "交易对方", "商品", "收/支", "支付方式", "日期")
        val headerIndex = lines.indexOfFirst { line ->
            headerKeywords.count { line.contains(it) } >= 2
        }
        if (headerIndex < 0) {
            return ParsedImport(emptyList(), 0, 0, emptySet(), "没有找到账单表头")
        }

        val headers = splitCsv(lines[headerIndex]).map { it.trim().trim('"', '\uFEFF') }
        fun columnIndex(vararg names: String): Int =
            headers.indexOfFirst { header -> names.any { header.contains(it) } }

        val amountI = columnIndex("金额")
        val dateI = columnIndex("交易时间", "日期", "时间", "付款时间", "交易创建时间")
        val typeI = columnIndex("收/支", "收支")
        val titleI = columnIndex("商品", "交易对方", "商品说明", "商品名称", "备注")
        val merchantI = columnIndex("交易对方")
        val productI = columnIndex("商品", "商品说明", "商品名称")
        val accountI = columnIndex("支付方式", "收/付款方式", "账户")
        val statusI = columnIndex("当前状态", "交易状态", "资金状态")
        val txIdI = columnIndex("交易单号", "交易号", "交易订单号", "商户单号", "订单号")

        if (amountI < 0 || dateI < 0) {
            return ParsedImport(emptyList(), 0, 0, emptySet(), "账单缺少金额或日期列")
        }

        val items = mutableListOf<TransactionEntity>()
        val accounts = mutableSetOf<String>()
        var neutralSkipped = 0
        var invalidRows = 0
        val occurrences = mutableMapOf<String, Int>()

        for (rawLine in lines.drop(headerIndex + 1)) {
            if (rawLine.isBlank()) continue
            val cols = splitCsv(rawLine)
            if (cols.all { it.isBlank() }) continue

            val rawType = if (typeI in cols.indices) cols[typeI].trim() else "支出"
            val type = normalizeType(rawType)
            if (type == null) {
                neutralSkipped++
                continue
            }
            val status = if (statusI in cols.indices) cols[statusI].trim() else ""
            if (status.contains("关闭") || status.contains("失败")) {
                neutralSkipped++
                continue
            }

            val amountFen = parseAmountFen(cols.getOrNull(amountI)) ?: run {
                invalidRows++
                null
            } ?: continue
            val rawDate = cols.getOrNull(dateI)?.trim().orEmpty()
            val date = normalizeDate(rawDate) ?: run {
                invalidRows++
                null
            } ?: continue

            val merchant = cols.getOrNull(merchantI)?.trim().orEmpty()
            val product = cols.getOrNull(productI)?.trim().orEmpty()
            val title = when {
                merchant.isNotBlank() && product.isNotBlank() &&
                    !merchant.contains(product) && !product.contains(merchant) -> "$merchant $product"
                product.isNotBlank() -> product
                merchant.isNotBlank() -> merchant
                else -> cols.getOrNull(titleI)?.trim().orEmpty().ifBlank { "导入交易" }
            }
            val account = cols.getOrNull(accountI)?.trim().orEmpty().ifBlank { "导入账单" }
            val income = type == TxType.INCOME
            val category = Categorizer.category("$title $account", income)
            val txId = cols.getOrNull(txIdI)?.trim().orEmpty()
            val contentKey = "$date|$amountFen|$title|$type|$account|$rawDate"
            val dedupeKey = if (txId.isNotBlank()) {
                "bill:id:$txId"
            } else {
                val occurrence = (occurrences[contentKey] ?: 0) + 1
                occurrences[contentKey] = occurrence
                "bill:hash:${sha256(contentKey)}:$occurrence"
            }

            accounts += account
            items += TransactionEntity(
                title = title,
                amount = amountFen,
                type = type,
                category = category,
                account = account,
                date = date,
                fingerprint = sha256(contentKey),
                uid = UUID.randomUUID().toString(),
                dedupeKey = dedupeKey
            )
        }

        val message = when {
            items.isEmpty() && neutralSkipped > 0 -> "没有可导入的交易（忽略了 $neutralSkipped 条不计收支）"
            items.isEmpty() -> "没有识别到可导入的交易"
            else -> null
        }
        return ParsedImport(items, neutralSkipped, invalidRows, accounts, message)
    }

    internal fun decodeText(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, Charsets.UTF_16LE).removePrefix("\uFEFF")
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, Charsets.UTF_16BE).removePrefix("\uFEFF")
            }
        }
        val bom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        val start = if (bom) 3 else 0
        val utf8 = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            utf8.decode(ByteBuffer.wrap(bytes, start, bytes.size - start)).toString()
        } catch (_: Exception) {
            String(bytes, start, bytes.size - start, Charset.forName("GB18030"))
        }
    }

    private fun normalizeType(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return TxType.EXPENSE
        if (value.contains("不计收支") || value.contains("中性") || value == "/" || value == "-") return null
        return when {
            value.contains("收入") || value.contains("转入") -> TxType.INCOME
            value.contains("支出") || value.contains("转出") -> TxType.EXPENSE
            else -> TxType.EXPENSE
        }
    }

    private fun parseAmountFen(raw: String?): Long? {
        if (raw == null) return null
        var value = raw.trim()
            .replace(",", "")
            .replace("，", "")
            .replace("¥", "")
            .replace("￥", "")
            .replace("元", "")
            .replace(" ", "")
        if (value.isEmpty()) return null
        if (value.startsWith("-") || value.startsWith("−")) value = value.substring(1)
        if (value.startsWith("+")) value = value.substring(1)
        val amount = value.toBigDecimalOrNull() ?: return null
        if (amount <= BigDecimal.ZERO) return null
        return amount.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()
    }

    private fun normalizeDate(raw: String): String? {
        if (raw.isBlank()) return null
        val datePart = raw.trim()
            .replace("年", "-")
            .replace("月", "-")
            .replace("日", "")
            .replace("/", "-")
            .replace(".", "-")
            .substringBefore(" ")
            .substringBefore("T")
        return try {
            LocalDate.parse(datePart, DateTimeFormatter.ofPattern("yyyy-M-d", Locale.US)).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun splitCsv(line: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') {
                if (quoted && i + 1 < line.length && line[i + 1] == '"') {
                    current.append('"')
                    i++
                } else {
                    quoted = !quoted
                }
            } else if (c == ',' && !quoted) {
                out += current.toString()
                current.clear()
            } else {
                current.append(c)
            }
            i++
        }
        out += current.toString()
        return out
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

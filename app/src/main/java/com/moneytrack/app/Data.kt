package com.moneytrack.app

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Locale

@Entity(tableName = "transactions", indices = [Index(value = ["fingerprint"], unique = true)])
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amount: Long, // fen, always positive
    val type: String, // INCOME / EXPENSE
    val category: String,
    val account: String,
    val date: String, // yyyy-MM-dd
    val note: String = "",
    val fingerprint: String = ""
)

@Entity(tableName = "settings")
data class Setting(@PrimaryKey val key: String, val value: String)

@Dao
interface MoneyDao {
    @Query("SELECT * FROM transactions ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: TransactionEntity): Long
    @Update suspend fun update(item: TransactionEntity)
    @Delete suspend fun delete(item: TransactionEntity)
    @Query("SELECT * FROM transactions WHERE date LIKE :month || '%' ORDER BY date DESC, id DESC")
    fun observeMonth(month: String): Flow<List<TransactionEntity>>
    @Query("SELECT * FROM settings WHERE `key`=:key LIMIT 1")
    suspend fun getSetting(key: String): Setting?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSetting(setting: Setting)
    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()
}

@Database(entities = [TransactionEntity::class, Setting::class], version = 1, exportSchema = false)
abstract class MoneyDb : RoomDatabase() {
    abstract fun dao(): MoneyDao
    companion object {
        @Volatile private var INSTANCE: MoneyDb? = null
        fun get(context: Context) = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, MoneyDb::class.java, "moneytrack.db").build().also { INSTANCE = it }
        }
    }
}

object Categorizer {
    private val rules = mapOf(
        "餐饮" to listOf("餐", "饭", "粉", "面", "奶茶", "咖啡", "食堂", "外卖", "早餐", "午餐", "晚餐"),
        "交通" to listOf("地铁", "公交", "打车", "滴滴", "加油", "停车", "火车", "高铁"),
        "购物" to listOf("淘宝", "天猫", "京东", "拼多多", "超市", "便利店", "商店"),
        "娱乐" to listOf("电影", "游戏", "会员", "音乐", "视频", "KTV"),
        "学习" to listOf("书", "课程", "文具", "考试", "培训"),
        "医疗" to listOf("医院", "药店", "诊所", "挂号"),
        "生活" to listOf("水电", "话费", "物业", "日用品")
    )
    fun category(text: String, income: Boolean): String {
        if (income) return when {
            listOf("工资", "薪资").any { text.contains(it) } -> "工资"
            text.contains("退款") -> "退款"
            text.contains("红包") -> "红包"
            else -> "其他收入"
        }
        return rules.entries.firstOrNull { (_, words) -> words.any { text.contains(it, true) } }?.key ?: "其他"
    }
}

object BillImporter {
    // Generic CSV importer. Export CSV from WeChat/Alipay and map common Chinese headers.
    fun parse(context: Context, uri: android.net.Uri): List<TransactionEntity> {
        val input = context.contentResolver.openInputStream(uri) ?: return emptyList()
        val lines = BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readLines() }
        if (lines.size < 2) return emptyList()
        val headerIndex = lines.indexOfFirst { line -> listOf("金额", "商品", "交易对方", "收/支").any { line.contains(it) } }
        if (headerIndex < 0 || headerIndex >= lines.lastIndex) return emptyList()
        val headers = splitCsv(lines[headerIndex]).map { it.trim().trim('"', '\uFEFF') }
        fun index(vararg names: String) = headers.indexOfFirst { h -> names.any { h.contains(it) } }
        val amountI = index("金额", "金额(元)")
        val dateI = index("时间", "日期")
        val titleI = index("商品", "交易对方", "商品说明", "备注")
        val typeI = index("收/支", "收支")
        val accountI = index("支付方式", "收/付款方式", "账户")
        val result = mutableListOf<TransactionEntity>()
        for (line in lines.drop(headerIndex + 1)) {
            val cols = splitCsv(line)
            if (amountI !in cols.indices || dateI !in cols.indices) continue
            val rawAmount = cols[amountI].replace(",", "").replace("¥", "").replace("￥", "").trim()
            val amountYuan = rawAmount.toDoubleOrNull() ?: continue
            if (amountYuan <= 0) continue
            val rawType = if (typeI in cols.indices) cols[typeI] else "支出"
            val income = rawType.contains("收入") || rawType.contains("转入")
            val title = if (titleI in cols.indices) cols[titleI].ifBlank { "导入交易" } else "导入交易"
            val dateRaw = cols[dateI].trim()
            val date = normalizeDate(dateRaw) ?: continue
            val account = if (accountI in cols.indices) cols[accountI].ifBlank { "导入账单" } else "导入账单"
            val category = Categorizer.category("$title $account", income)
            val fp = "$date|${amountYuan}|$title|$rawType".hashCode().toString()
            result += TransactionEntity(title = title, amount = (amountYuan * 100).toLong(),
                type = if (income) "INCOME" else "EXPENSE", category = category,
                account = account, date = date, fingerprint = fp)
        }
        return result
    }
    private fun splitCsv(line: String): List<String> {
        val out = mutableListOf<String>(); val cur = StringBuilder(); var quoted = false; var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') {
                if (quoted && i + 1 < line.length && line[i + 1] == '"') { cur.append('"'); i++ }
                else quoted = !quoted
            } else if (c == ',' && !quoted) { out += cur.toString(); cur.clear() } else cur.append(c)
            i++
        }
        out += cur.toString()
        return out
    }
    private fun normalizeDate(raw: String): String? {
        val cleaned = raw.substringBefore(" ")
        val patterns = listOf("yyyy-MM-dd", "yyyy/MM/dd", "yyyy年MM月dd日")
        for (p in patterns) try {
            val d = SimpleDateFormat(p, Locale.CHINA).apply { isLenient = false }.parse(cleaned)
            if (d != null) return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d)
        } catch (_: Exception) {}
        return null
    }
}

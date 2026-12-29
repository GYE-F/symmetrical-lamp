package com.moneytrack.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun OverviewScreen(
    modifier: Modifier,
    transactions: List<TransactionEntity>,
    accounts: List<AccountEntity>,
    month: String,
    onMonthChange: (String) -> Unit,
    totalBudgetFen: Long,
    onOpenBudget: () -> Unit
) {
    val monthTransactions = transactions.forMonth(month)
    val net = netWorth(accounts, transactions)
    val totalIncome = transactions.incomeTotal()
    val totalExpense = transactions.expenseTotal()
    val monthIncome = monthTransactions.incomeTotal()
    val monthExpense = monthTransactions.expenseTotal()
    val categories = monthCategoryExpense(transactions, month)
        .toList()
        .sortedByDescending { it.second }
    val recent = monthTransactions.take(5)
    val previousMonth = shiftMonth(month, -1)
    val previousTransactions = transactions.forMonth(previousMonth)
    val previousIncome = previousTransactions.incomeTotal()
    val previousExpense = previousTransactions.expenseTotal()
    val savings = savingsRatePercent(monthIncome, monthExpense)
    val incomeChange = percentChange(monthIncome, previousIncome)
    val expenseChange = percentChange(monthExpense, previousExpense)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Panel),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("当前总余额", color = Muted, fontSize = 13.sp)
                    Text(
                        formatMoney(net),
                        color = Gold,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Metric("累计收入", totalIncome, IncomeGreen)
                        Metric("累计支出", totalExpense, ExpenseRed)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("月度报告", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                MonthSelector(month = month, onMonthChange = onMonthChange)
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallMetric("本月收入", monthIncome, IncomeGreen, Modifier.weight(1f))
                SmallMetric("本月支出", monthExpense, ExpenseRed, Modifier.weight(1f))
            }
        }

        item {
            MonthlyInsightCard(
                savingsRate = savings,
                incomeChange = incomeChange,
                expenseChange = expenseChange,
                previousMonth = previousMonth
            )
        }

        if (totalBudgetFen > 0) {
            item {
                BudgetSummaryCard(
                    budgetFen = totalBudgetFen,
                    spentFen = monthExpense,
                    onOpenBudget = onOpenBudget
                )
            }
        }

        item { SectionTitle("支出分类") }
        if (categories.isEmpty()) {
            item { EmptyHint("本月暂无支出记录") }
        } else {
            items(categories, key = { it.first }) { (category, value) ->
                val ratio = if (monthExpense == 0L) 0f else value.toFloat() / monthExpense
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(category, color = Color.White)
                        Text(
                            "${formatMoney(value)}  ${(ratio * 100).toInt()}%",
                            color = Gold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = Gold,
                        trackColor = Panel
                    )
                }
            }
        }

        item { SectionTitle("最近交易") }
        if (recent.isEmpty()) {
            item { EmptyHint("本月暂无交易") }
        } else {
            items(recent, key = { it.id }) { t ->
                OverviewTransactionRow(t)
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: Long, color: Color) {
    Column {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(
            formatMoney(value),
            color = color,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SmallMetric(
    label: String,
    value: Long,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(label, color = Muted, fontSize = 12.sp)
            Text(
                formatMoney(value),
                color = color,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        }
    }
}

@Composable
private fun BudgetSummaryCard(
    budgetFen: Long,
    spentFen: Long,
    onOpenBudget: () -> Unit
) {
    val ratio = if (budgetFen > 0) spentFen.toFloat() / budgetFen else 0f
    val over = spentFen > budgetFen
    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("本月预算", color = Gold, fontWeight = FontWeight.Bold)
                TextButton(onClick = onOpenBudget) { Text("管理", color = Muted) }
            }
            Text(
                if (over) "已超支 ${formatMoney(spentFen - budgetFen)}" else "剩余 ${formatMoney(budgetFen - spentFen)}",
                color = if (over) ExpenseRed else IncomeGreen,
                fontWeight = FontWeight.SemiBold
            )
            LinearProgressIndicator(
                progress = { ratio.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = if (over) ExpenseRed else Gold,
                trackColor = PanelLight
            )
            Text(
                "已用 ${formatMoney(spentFen)} / 总预算 ${formatMoney(budgetFen)}",
                color = Muted,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun OverviewTransactionRow(t: TransactionEntity) {
    val amountColor = when (t.type) {
        TxType.INCOME -> IncomeGreen
        TxType.EXPENSE -> ExpenseRed
        else -> Gold
    }
    val sign = if (t.type == TxType.INCOME) "+" else if (t.type == TxType.EXPENSE) "-" else ""
    val extra = if (t.counterparty.isNotBlank() && t.counterparty != t.title) {
        " · 对方：${t.counterparty}"
    } else {
        ""
    }
    val subtitle = if (t.type == TxType.TRANSFER) {
        "${t.date} · ${t.account} → ${t.toAccount.orEmpty()}"
    } else {
        "${t.date} · ${t.category} · ${t.account}$extra"
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(t.title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, fontSize = 11.sp)
        }
        Text(
            "$sign${formatMoney(t.amount)}",
            color = amountColor,
            fontWeight = FontWeight.Bold
        )
    }
}


@Composable
private fun MonthlyInsightCard(
    savingsRate: Float?,
    incomeChange: Float?,
    expenseChange: Float?,
    previousMonth: String
) {
    val savingsColor = when {
        savingsRate == null -> Muted
        savingsRate >= 0f -> IncomeGreen
        else -> ExpenseRed
    }
    val incomeColor = when {
        incomeChange == null -> Muted
        incomeChange >= 0f -> IncomeGreen
        else -> ExpenseRed
    }
    val expenseColor = when {
        expenseChange == null -> Muted
        expenseChange <= 0f -> IncomeGreen
        else -> ExpenseRed
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("本月洞察", color = Gold, fontWeight = FontWeight.Bold)
            InsightRow(
                label = "储蓄率",
                value = savingsRate?.let { String.format(Locale.US, "%.0f%%", it) } ?: "—",
                color = savingsColor
            )
            InsightRow(
                label = "收入较上月",
                value = incomeChange?.let { formatPercentChange(it) } ?: "上月无收入",
                color = incomeColor
            )
            InsightRow(
                label = "支出较上月",
                value = expenseChange?.let { formatPercentChange(it) } ?: "上月无支出",
                color = expenseColor
            )
            Text(
                "对比月份：${monthLabel(previousMonth)}",
                color = Muted,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun InsightRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.White)
        Text(value, color = color, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatPercentChange(value: Float): String {
    if (kotlin.math.abs(value) < 0.5f) return "持平"
    return String.format(Locale.US, "%+.0f%%", value)
}

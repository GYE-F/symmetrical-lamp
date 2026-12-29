package com.moneytrack.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun TransactionsScreen(
    modifier: Modifier,
    transactions: List<TransactionEntity>,
    accounts: List<AccountEntity>,
    month: String,
    onMonthChange: (String) -> Unit,
    onEdit: (TransactionEntity) -> Unit,
    onDelete: (TransactionEntity) -> Unit,
    onRestore: (TransactionEntity) -> Unit,
    snackbarHostState: SnackbarHostState
) {
    var query by rememberSaveable { mutableStateOf("") }
    var typeFilter by rememberSaveable { mutableStateOf("ALL") }
    var accountFilter by rememberSaveable { mutableStateOf("全部账户") }
    var categoryFilter by rememberSaveable { mutableStateOf("全部分类") }
    var allTime by rememberSaveable { mutableStateOf(false) }
    var useDateRange by rememberSaveable { mutableStateOf(false) }
    var startDate by rememberSaveable { mutableStateOf("") }
    var endDate by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val accountOptions = remember(accounts) {
        listOf("全部账户") + accounts.map { it.name }.distinct()
    }
    val activeAccountFilter = if (accountFilter in accountOptions) accountFilter else "全部账户"
    val categoryOptions = remember(transactions) {
        listOf("全部分类") +
            transactions.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val activeCategoryFilter = if (categoryFilter in categoryOptions) categoryFilter else "全部分类"
    val invalidDateRange = useDateRange && startDate.isNotBlank() && endDate.isNotBlank() && startDate > endDate
    val filtered = transactions.filter { t ->
        val typeOk = typeFilter == "ALL" || t.type == typeFilter
        val accountOk = activeAccountFilter == "全部账户" ||
            t.account == activeAccountFilter || t.toAccount == activeAccountFilter
        val categoryOk = activeCategoryFilter == "全部分类" || t.category == activeCategoryFilter
        val dateOk = when {
            useDateRange -> !invalidDateRange &&
                (startDate.isBlank() || t.date >= startDate) &&
                (endDate.isBlank() || t.date <= endDate)
            allTime -> true
            else -> t.date.startsWith(month)
        }
        val queryOk = query.isBlank() || listOf(
            t.title, t.note, t.category, t.account, t.toAccount.orEmpty()
        ).any { it.contains(query, ignoreCase = true) }
        typeOk && accountOk && categoryOk && dateOk && queryOk
    }
    val shownIncome = filtered.incomeTotal()
    val shownExpense = filtered.expenseTotal()

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("搜索标题、备注、分类、账户") },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Close, "清空搜索", tint = Muted)
                    }
                }
            }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "ALL" to "全部",
                TxType.EXPENSE to "支出",
                TxType.INCOME to "收入",
                TxType.TRANSFER to "转账"
            ).forEach { (code, label) ->
                FilterChip(
                    selected = typeFilter == code,
                    onClick = { typeFilter = code },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Gold,
                        selectedLabelColor = Black
                    )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DropdownField(
                label = "账户",
                value = activeAccountFilter,
                options = accountOptions,
                onSelect = { accountFilter = it },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = allTime,
                enabled = !useDateRange,
                onClick = { allTime = !allTime },
                label = { Text("全部时间") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Gold,
                    selectedLabelColor = Black
                )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DropdownField(
                label = "分类",
                value = activeCategoryFilter,
                options = categoryOptions,
                onSelect = { categoryFilter = it },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = useDateRange,
                onClick = {
                    if (!useDateRange) {
                        if (startDate.isBlank()) startDate = "$month-01"
                        if (endDate.isBlank()) endDate = LocalDate.now().toString()
                        allTime = false
                    }
                    useDateRange = !useDateRange
                },
                label = { Text("自定义日期") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Gold,
                    selectedLabelColor = Black
                )
            )
        }

        if (useDateRange) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DateField(
                    label = "开始日期",
                    date = startDate,
                    onDateChange = { startDate = it },
                    modifier = Modifier.weight(1f)
                )
                DateField(
                    label = "结束日期",
                    date = endDate,
                    onDateChange = { endDate = it },
                    modifier = Modifier.weight(1f)
                )
            }
            if (invalidDateRange) {
                Text(
                    "开始日期晚于结束日期，请调整",
                    color = ExpenseRed,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        } else if (!allTime) {
            MonthSelector(
                month = month,
                onMonthChange = onMonthChange,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
            )
        }

        Text(
            "共 ${filtered.size} 笔 · 收入 ${formatMoney(shownIncome)} · 支出 ${formatMoney(shownExpense)}",
            color = Muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
        )

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (filtered.isEmpty()) {
                item { EmptyHint("没有符合条件的交易") }
            } else {
                items(filtered, key = { it.id }) { t ->
                    TransactionCard(
                        t = t,
                        onClick = { onEdit(t) },
                        onDelete = {
                            onDelete(t)
                            scope.launch {
                                val result = snackbarHostState.showSnackbar(
                                    message = "已删除「${t.title}」",
                                    actionLabel = "撤销",
                                    duration = SnackbarDuration.Short
                                )
                                if (result == SnackbarResult.ActionPerformed) onRestore(t)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TransactionCard(
    t: TransactionEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val amountColor = when (t.type) {
        TxType.INCOME -> IncomeGreen
        TxType.EXPENSE -> ExpenseRed
        else -> Gold
    }
    val sign = when (t.type) {
        TxType.INCOME -> "+"
        TxType.EXPENSE -> "-"
        else -> ""
    }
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
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    t.title,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Text(subtitle, color = Muted, fontSize = 11.sp)
                if (t.note.isNotBlank()) {
                    Text(t.note, color = Muted, fontSize = 11.sp)
                }
            }
            Text(
                "$sign${formatMoney(t.amount)}",
                color = amountColor,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, "删除", tint = Muted)
            }
        }
    }
}

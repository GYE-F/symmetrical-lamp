package com.moneytrack.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun BudgetScreen(
    modifier: Modifier,
    transactions: List<TransactionEntity>,
    budgets: List<BudgetEntity>,
    totalBudgetFen: Long,
    month: String,
    onMonthChange: (String) -> Unit,
    onSaveTotalBudget: (Long) -> Unit,
    onUpsertBudget: (String, Long) -> Unit,
    onDeleteBudget: (String) -> Unit
) {
    val categorySpending = monthCategoryExpense(transactions, month)
    val monthSpent = monthExpense(transactions, month)
    val budgetMap = budgets.associate { it.category to it.amountFen }
    val budgetedCategories = budgets.map { it.category }.toSet()
    val unbudgeted = categorySpending
        .filterKeys { it !in budgetedCategories }
        .toList()
        .sortedByDescending { it.second }
        .filter { it.second > 0 }

    var showTotalDialog by rememberSaveable { mutableStateOf(false) }
    var showBudgetDialog by rememberSaveable { mutableStateOf(false) }
    var budgetDialogCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var budgetDialogPreset by rememberSaveable { mutableStateOf("") }

    val categoryOptions = remember(transactions, budgets, month) {
        (DEFAULT_CATEGORIES.filter {
            it !in listOf("工资", "奖金", "退款", "红包", "其他收入")
        } + categorySpending.keys + budgets.map { it.category }).distinct()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MonthSelector(
                month = month,
                onMonthChange = onMonthChange,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Panel),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("本月总预算", color = Gold, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { showTotalDialog = true }) {
                            Text(if (totalBudgetFen > 0) "修改" else "设置", color = Muted)
                        }
                    }
                    if (totalBudgetFen > 0) {
                        val over = monthSpent > totalBudgetFen
                        val ratio = monthSpent.toFloat() / totalBudgetFen
                        Text(
                            if (over) "已超支 ${formatMoney(monthSpent - totalBudgetFen)}" else "剩余 ${formatMoney(totalBudgetFen - monthSpent)}",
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
                            "已用 ${formatMoney(monthSpent)} / ${formatMoney(totalBudgetFen)}",
                            color = Muted,
                            fontSize = 12.sp
                        )
                    } else {
                        Text("还没有设置本月总预算", color = Muted, fontSize = 13.sp)
                        Button(
                            onClick = { showTotalDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Black)
                        ) {
                            Text("设置总预算")
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionTitle("分类预算")
                TextButton(onClick = {
                    budgetDialogCategory = null
                    budgetDialogPreset = categoryOptions.firstOrNull().orEmpty()
                    showBudgetDialog = true
                }) {
                    Icon(Icons.Default.Add, null, tint = Gold)
                    Text("添加", color = Gold)
                }
            }
        }

        if (budgets.isEmpty()) {
            item { EmptyHint("还没有分类预算，点右上角添加") }
        } else {
            items(budgets.sortedBy { it.category }, key = { it.category }) { budget ->
                val spent = categorySpending[budget.category] ?: 0L
                BudgetRow(
                    category = budget.category,
                    spentFen = spent,
                    budgetFen = budget.amountFen,
                    onEdit = {
                        budgetDialogCategory = budget.category
                        budgetDialogPreset = budget.category
                        showBudgetDialog = true
                    },
                    onDelete = { onDeleteBudget(budget.category) }
                )
            }
        }

        if (unbudgeted.isNotEmpty()) {
            item { SectionTitle("未设预算的分类") }
            items(unbudgeted, key = { it.first }) { (category, spent) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(category, color = Color.White)
                        Text("本月支出 ${formatMoney(spent)}", color = Muted, fontSize = 12.sp)
                    }
                    TextButton(onClick = {
                        budgetDialogCategory = null
                        budgetDialogPreset = category
                        showBudgetDialog = true
                    }) {
                        Text("设预算", color = Gold)
                    }
                }
            }
        }
    }

    if (showTotalDialog) {
        TotalBudgetDialog(
            currentFen = totalBudgetFen,
            onDismiss = { showTotalDialog = false },
            onSave = {
                showTotalDialog = false
                onSaveTotalBudget(it)
            }
        )
    }

    if (showBudgetDialog) {
        BudgetDialog(
            editingCategory = budgetDialogCategory,
            presetCategory = budgetDialogPreset,
            currentAmountFen = budgetDialogCategory?.let { budgetMap[it] },
            categoryOptions = categoryOptions,
            onDismiss = { showBudgetDialog = false },
            onSave = { category, amount ->
                showBudgetDialog = false
                onUpsertBudget(category, amount)
            }
        )
    }
}

@Composable
private fun BudgetRow(
    category: String,
    spentFen: Long,
    budgetFen: Long,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val ratio = if (budgetFen > 0) spentFen.toFloat() / budgetFen else 0f
    val over = spentFen > budgetFen
    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(category, color = Color.White, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (over) "超支 ${formatMoney(spentFen - budgetFen)}" else "剩余 ${formatMoney(budgetFen - spentFen)}",
                        color = if (over) ExpenseRed else IncomeGreen,
                        fontSize = 12.sp
                    )
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, "编辑预算", tint = Muted)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.DeleteOutline, "删除预算", tint = Muted)
                    }
                }
            }
            LinearProgressIndicator(
                progress = { ratio.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(7.dp),
                color = if (over) ExpenseRed else Gold,
                trackColor = PanelLight
            )
            Text(
                "已用 ${formatMoney(spentFen)} / ${formatMoney(budgetFen)}",
                color = Muted,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun TotalBudgetDialog(
    currentFen: Long,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit
) {
    var amount by rememberSaveable { mutableStateOf(if (currentFen > 0) formatYuanInput(currentFen) else "") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("本月总预算", color = Gold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = {
                        amount = it
                        error = null
                    },
                    label = { Text("金额（元）") },
                    singleLine = true,
                    isError = error != null
                )
                error?.let { Text(it, color = ExpenseRed, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val fen = parsePositiveYuanToFen(amount)
                if (fen == null) error = "请输入大于 0 的金额" else onSave(fen)
            }) { Text("保存", color = Gold) }
        },
        dismissButton = {
            Row {
                if (currentFen > 0) {
                    TextButton(onClick = { onSave(0L) }) { Text("清除", color = Muted) }
                }
                TextButton(onClick = onDismiss) { Text("取消", color = Muted) }
            }
        }
    )
}

@Composable
private fun BudgetDialog(
    editingCategory: String?,
    presetCategory: String,
    currentAmountFen: Long?,
    categoryOptions: List<String>,
    onDismiss: () -> Unit,
    onSave: (String, Long) -> Unit
) {
    var category by rememberSaveable { mutableStateOf(editingCategory ?: presetCategory) }
    var amount by rememberSaveable {
        mutableStateOf(if (currentAmountFen != null) formatYuanInput(currentAmountFen) else "")
    }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text(if (editingCategory == null) "添加分类预算" else "编辑分类预算", color = Gold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (editingCategory == null) {
                    DropdownField(
                        label = "分类",
                        value = category,
                        options = categoryOptions,
                        onSelect = { category = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(editingCategory, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = {
                        amount = it
                        error = null
                    },
                    label = { Text("预算金额（元）") },
                    singleLine = true,
                    isError = error != null
                )
                error?.let { Text(it, color = ExpenseRed, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val finalCategory = editingCategory ?: category
                val fen = parsePositiveYuanToFen(amount)
                when {
                    finalCategory.isBlank() -> error = "请选择分类"
                    fen == null -> error = "请输入大于 0 的金额"
                    else -> onSave(finalCategory, fen)
                }
            }) { Text("保存", color = Gold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Muted) }
        }
    )
}

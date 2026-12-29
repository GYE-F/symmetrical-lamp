package com.moneytrack.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDialog(
    existing: TransactionEntity?,
    defaultType: String,
    accounts: List<AccountEntity>,
    categories: List<String>,
    onDismiss: () -> Unit,
    onSave: (TransactionEntity) -> Unit
) {
    val accountNames = remember(accounts, existing) {
        (accounts.map { it.name } + DEFAULT_ACCOUNTS + listOfNotNull(existing?.account, existing?.toAccount))
            .filter { it.isNotBlank() }
            .distinct()
    }
    val defaultAccount = accountNames.firstOrNull() ?: "现金"
    var type by rememberSaveable { mutableStateOf(existing?.type ?: defaultType) }
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var counterparty by rememberSaveable { mutableStateOf(existing?.counterparty.orEmpty()) }
    var amountText by rememberSaveable {
        mutableStateOf(existing?.let { formatYuanInput(it.amount) } ?: "")
    }
    var category by rememberSaveable { mutableStateOf(existing?.category ?: "餐饮") }
    var account by rememberSaveable { mutableStateOf(existing?.account ?: defaultAccount) }
    var toAccount by rememberSaveable {
        mutableStateOf(
            existing?.toAccount
                ?: accountNames.firstOrNull { it != (existing?.account ?: defaultAccount) }
                ?: defaultAccount
        )
    }
    var date by rememberSaveable { mutableStateOf(existing?.date ?: LocalDate.now().toString()) }
    var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = {
            Text(if (existing == null) "新增交易" else "编辑交易", color = Gold)
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        TxType.EXPENSE to "支出",
                        TxType.INCOME to "收入",
                        TxType.TRANSFER to "转账"
                    ).forEach { (code, label) ->
                        FilterChip(
                            selected = type == code,
                            onClick = {
                                type = code
                                error = null
                            },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Gold,
                                selectedLabelColor = Black
                            )
                        )
                    }
                }

                if (type != TxType.TRANSFER) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            error = null
                        },
                        label = { Text("交易名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = counterparty,
                        onValueChange = { counterparty = it },
                        label = { Text("对方名称（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        error = null
                    },
                    label = { Text("金额（元）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth()
                )

                if (type == TxType.TRANSFER) {
                    DropdownField(
                        label = "转出账户",
                        value = account,
                        options = accountNames,
                        onSelect = { account = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownField(
                        label = "转入账户",
                        value = toAccount,
                        options = accountNames,
                        onSelect = { toAccount = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {
                            category = it
                            error = null
                        },
                        label = { Text("分类") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.take(14).forEach { c ->
                            FilterChip(
                                selected = category == c,
                                onClick = { category = c },
                                label = { Text(c, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Gold,
                                    selectedLabelColor = Black
                                )
                            )
                        }
                    }
                    DropdownField(
                        label = "账户",
                        value = account,
                        options = accountNames,
                        onSelect = { account = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Box(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = date,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("日期") },
                        trailingIcon = {
                            Icon(Icons.Default.CalendarMonth, null, tint = Gold)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        Modifier
                            .matchParentSize()
                            .clickable { showDatePicker = true }
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                error?.let { Text(it, color = ExpenseRed, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val fen = parsePositiveYuanToFen(amountText)
                val dateOk = runCatching { LocalDate.parse(date) }.isSuccess
                when {
                    fen == null -> error = "请输入大于 0 的金额"
                    !dateOk -> error = "日期格式不正确"
                    type == TxType.TRANSFER && account == toAccount -> error = "转出和转入账户不能相同"
                    type != TxType.TRANSFER && title.isBlank() -> error = "请输入交易名称"
                    else -> {
                        val finalTitle = when {
                            type == TxType.TRANSFER -> "转账"
                            title.isBlank() -> "交易"
                            else -> title.trim()
                        }
                        val finalCategory = when {
                            type == TxType.TRANSFER -> "转账"
                            category.isBlank() -> "其他"
                            else -> category.trim()
                        }
                        onSave(
                            TransactionEntity(
                                id = existing?.id ?: 0,
                                title = finalTitle,
                                amount = fen!!,
                                type = type,
                                category = finalCategory,
                                account = account,
                                toAccount = if (type == TxType.TRANSFER) toAccount else null,
                                date = date,
                                note = note.trim(),
                                fingerprint = existing?.fingerprint ?: "",
                                uid = existing?.uid ?: UUID.randomUUID().toString(),
                                dedupeKey = existing?.dedupeKey,
                                counterparty = if (type == TxType.TRANSFER) "" else counterparty.trim()
                            )
                        )
                    }
                }
            }) {
                Text("保存", color = Gold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = Muted)
            }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateToUtcMillis(date)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { date = utcMillisToDate(it) }
                    showDatePicker = false
                }) {
                    Text("确定", color = Gold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("取消", color = Muted)
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

package com.moneytrack.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    accounts: List<AccountEntity>,
    transactions: List<TransactionEntity>,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onAddAccount: (AccountEntity) -> Unit,
    onUpdateAccount: (AccountEntity) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onTransfer: () -> Unit
) {
    BackHandler(onBack = onBack)
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var editingAccount by rememberSaveable { mutableStateOf<AccountEntity?>(null) }
    var deletingAccount by rememberSaveable { mutableStateOf<AccountEntity?>(null) }

    Scaffold(
        containerColor = Black,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("账户", color = Gold, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Gold)
                    }
                },
                actions = {
                    IconButton(onClick = onTransfer) {
                        Icon(Icons.Default.SwapHoriz, "转账", tint = Gold)
                    }
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Default.Add, "添加账户", tint = Gold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Black,
                    titleContentColor = Gold
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Panel),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text("净资产", color = Muted, fontSize = 13.sp)
                        Text(
                            formatMoney(netWorth(accounts, transactions)),
                            color = Gold,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("共 ${accounts.size} 个账户", color = Muted, fontSize = 12.sp)
                    }
                }
            }

            if (accounts.isEmpty()) {
                item { EmptyHint("还没有账户，点右上角添加") }
            } else {
                items(accounts, key = { it.name }) { account ->
                    AccountCard(
                        account = account,
                        balanceFen = accountBalance(account, transactions),
                        onEdit = { editingAccount = account },
                        onDelete = { deletingAccount = account }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AccountDialog(
            existing = null,
            onDismiss = { showAddDialog = false },
            onSave = {
                showAddDialog = false
                onAddAccount(it)
            }
        )
    }

    editingAccount?.let { account ->
        AccountDialog(
            existing = account,
            onDismiss = { editingAccount = null },
            onSave = {
                editingAccount = null
                onUpdateAccount(it)
            }
        )
    }

    deletingAccount?.let { account ->
        AlertDialog(
            onDismissRequest = { deletingAccount = null },
            containerColor = Panel,
            title = { Text("删除账户", color = Gold) },
            text = { Text("确定删除账户「${account.name}」？只有没有交易记录的账户才能删除。") },
            confirmButton = {
                TextButton(onClick = {
                    val name = account.name
                    deletingAccount = null
                    onDeleteAccount(name)
                }) { Text("删除", color = ExpenseRed) }
            },
            dismissButton = {
                TextButton(onClick = { deletingAccount = null }) { Text("取消", color = Muted) }
            }
        )
    }
}

@Composable
private fun AccountCard(
    account: AccountEntity,
    balanceFen: Long,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(account.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(
                    "${account.type} · 初始 ${formatMoney(account.initialBalanceFen)}",
                    color = Muted,
                    fontSize = 12.sp
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    formatMoney(balanceFen),
                    color = if (balanceFen < 0) ExpenseRed else Gold,
                    fontWeight = FontWeight.Bold
                )
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, "编辑账户", tint = Muted)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.DeleteOutline, "删除账户", tint = Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountDialog(
    existing: AccountEntity?,
    onDismiss: () -> Unit,
    onSave: (AccountEntity) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: AccountTypes.CASH) }
    var initial by rememberSaveable {
        mutableStateOf(existing?.let { formatYuanInput(it.initialBalanceFen) } ?: "0")
    }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text(if (existing == null) "添加账户" else "编辑账户", color = Gold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text("账户名称") },
                    singleLine = true,
                    enabled = existing == null,
                    isError = error != null
                )
                DropdownField(
                    label = "账户类型",
                    value = type,
                    options = AccountTypes.all,
                    onSelect = { type = it },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = initial,
                    onValueChange = {
                        initial = it
                        error = null
                    },
                    label = { Text("初始余额（元，可填负数）") },
                    singleLine = true,
                    isError = error != null
                )
                error?.let { Text(it, color = ExpenseRed, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = name.trim()
                val fen = parseSignedYuanToFen(initial)
                when {
                    trimmed.isEmpty() -> error = "请输入账户名称"
                    fen == null -> error = "请输入有效金额"
                    else -> onSave(AccountEntity(trimmed, type, fen))
                }
            }) { Text("保存", color = Gold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Muted) }
        }
    )
}

package com.moneytrack.app

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val viewModel: MoneyViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            MoneyTrackTheme {
                MoneyTrackApp(viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyTrackApp(viewModel: MoneyViewModel) {
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val budgets by viewModel.budgets.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    val goalFen = settings[SettingsKeys.GOAL_FEN]?.toLongOrNull() ?: 100_000L
    val totalBudgetFen = settings[SettingsKeys.TOTAL_BUDGET_FEN]?.toLongOrNull() ?: 0L
    val net = netWorth(accounts, transactions)
    val categories = remember(transactions) {
        (DEFAULT_CATEGORIES + transactions.map { it.category }).distinct()
    }
    val pendingCount = pending.count { it.status == PendingStatus.PENDING }
    val autoRecordEnabled = settings[SettingsKeys.AUTO_RECORD_ENABLED] != "false"

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        viewModel.clearMessage()
    }

    var tab by rememberSaveable { mutableStateOf(0) }
    var month by rememberSaveable { mutableStateOf(currentMonth()) }
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    var showPending by rememberSaveable { mutableStateOf(false) }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<TransactionEntity?>(null) }
    var editingPending by rememberSaveable { mutableStateOf<PendingTransactionEntity?>(null) }
    var defaultType by rememberSaveable { mutableStateOf(TxType.EXPENSE) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importBill(uri)
    }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.restoreBackup(uri)
    }

    if (showPending) {
        PendingScreen(
            pending = pending,
            autoRecordEnabled = autoRecordEnabled,
            snackbarHostState = snackbarHostState,
            onBack = { showPending = false },
            onToggleAutoRecord = viewModel::setAutoRecordEnabled,
            onConfirm = { viewModel.confirmPending(it) },
            onEdit = { item ->
                editingPending = item
                editing = item.toDraftTransaction()
                defaultType = item.type
                showAdd = true
            },
            onIgnore = { viewModel.ignorePending(it) }
        )
    } else if (showAccounts) {
        AccountsScreen(
            accounts = accounts,
            transactions = transactions,
            snackbarHostState = snackbarHostState,
            onBack = { showAccounts = false },
            onAddAccount = viewModel::addAccount,
            onUpdateAccount = viewModel::updateAccount,
            onDeleteAccount = viewModel::deleteAccount,
            onTransfer = {
                showAccounts = false
                editing = null
                editingPending = null
                defaultType = TxType.TRANSFER
                showAdd = true
            }
        )
    } else {
        Scaffold(
            containerColor = Black,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "MONEYTRACK",
                                color = Gold,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 2.sp
                            )
                            Text("个人财务管理", color = Muted, fontSize = 11.sp)
                        }
                    },
                    actions = {
                        IconButton(onClick = { showPending = true }) {
                            BadgedBox(
                                badge = {
                                    if (pendingCount > 0) {
                                        Badge(containerColor = Gold, contentColor = Black) {
                                            Text(
                                                if (pendingCount > 99) "99+" else pendingCount.toString()
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Notifications, "待确认", tint = Gold)
                            }
                        }
                        IconButton(onClick = { importLauncher.launch(importMimeTypes()) }) {
                            Icon(Icons.Default.FileUpload, "导入账单", tint = Gold)
                        }
                        IconButton(onClick = { showAccounts = true }) {
                            Icon(Icons.Default.AccountBalanceWallet, "账户管理", tint = Gold)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Black)
                )
            },
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    val items = listOf(
                        Triple("总览", Icons.Default.Dashboard, 0),
                        Triple("明细", Icons.AutoMirrored.Filled.ReceiptLong, 1),
                        Triple("预算", Icons.Default.DonutLarge, 2),
                        Triple("目标", Icons.Default.Savings, 3),
                        Triple("备份", Icons.Default.Backup, 4)
                    )
                    items.forEach { (label, icon, index) ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(icon, label) },
                            label = { Text(label, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Gold,
                                selectedTextColor = Gold,
                                indicatorColor = Color(0xFF383020),
                                unselectedTextColor = Muted,
                                unselectedIconColor = Muted
                            )
                        )
                    }
                }
            },
            floatingActionButton = {
                if (tab == 0 || tab == 1) {
                    FloatingActionButton(
                        onClick = {
                            editing = null
                            editingPending = null
                            defaultType = TxType.EXPENSE
                            showAdd = true
                        },
                        containerColor = Gold,
                        contentColor = Black
                    ) {
                        Icon(Icons.Default.Add, "新增")
                    }
                }
            }
        ) { padding ->
            when (tab) {
                0 -> OverviewScreen(
                    modifier = Modifier.padding(padding),
                    transactions = transactions,
                    accounts = accounts,
                    month = month,
                    onMonthChange = { month = it },
                    totalBudgetFen = totalBudgetFen,
                    onOpenBudget = { tab = 2 }
                )

                1 -> TransactionsScreen(
                    modifier = Modifier.padding(padding),
                    transactions = transactions,
                    accounts = accounts,
                    month = month,
                    onMonthChange = { month = it },
                    onEdit = {
                        editing = it
                        editingPending = null
                        defaultType = it.type
                        showAdd = true
                    },
                    onDelete = viewModel::deleteTransaction,
                    onRestore = viewModel::restoreTransaction,
                    snackbarHostState = snackbarHostState
                )

                2 -> BudgetScreen(
                    modifier = Modifier.padding(padding),
                    transactions = transactions,
                    budgets = budgets,
                    totalBudgetFen = totalBudgetFen,
                    month = month,
                    onMonthChange = { month = it },
                    onSaveTotalBudget = viewModel::setTotalBudgetFen,
                    onUpsertBudget = viewModel::upsertBudget,
                    onDeleteBudget = viewModel::deleteBudget
                )

                3 -> SavingsScreen(
                    modifier = Modifier.padding(padding),
                    goalFen = goalFen,
                    netWorthFen = net,
                    onSaveGoal = viewModel::setGoalFen
                )

                else -> BackupScreen(
                    modifier = Modifier.padding(padding),
                    transactionCount = transactions.size,
                    accountCount = accounts.size,
                    budgetCount = budgets.size,
                    onBackup = { backupLauncher.launch("MoneyTrack-backup.json") },
                    onRestore = { restoreLauncher.launch(arrayOf("application/json", "text/*")) }
                )
            }
        }
    }

    if (showAdd) {
        TransactionDialog(
            existing = editing,
            defaultType = defaultType,
            accounts = accounts,
            categories = categories,
            onDismiss = {
                showAdd = false
                editing = null
                editingPending = null
            },
            onSave = { item ->
                val pendingItem = editingPending
                if (pendingItem != null) {
                    viewModel.confirmPending(pendingItem, item)
                } else {
                    viewModel.saveTransaction(item)
                }
                showAdd = false
                editing = null
                editingPending = null
            }
        )
    }
}

private fun importMimeTypes(): Array<String> = arrayOf(
    "text/csv",
    "text/comma-separated-values",
    "text/plain",
    "application/csv",
    "application/vnd.ms-excel",
    "application/octet-stream"
)

package com.moneytrack.app

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PendingScreen(
    pending: List<PendingTransactionEntity>,
    autoRecordEnabled: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onToggleAutoRecord: (Boolean) -> Unit,
    onConfirm: (PendingTransactionEntity) -> Unit,
    onEdit: (PendingTransactionEntity) -> Unit,
    onIgnore: (PendingTransactionEntity) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasAccess by remember {
        mutableStateOf(
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        )
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAccess = NotificationManagerCompat.getEnabledListenerPackages(context)
                    .contains(context.packageName)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val pendingItems = pending.filter { it.status == PendingStatus.PENDING }
    val duplicateIds = remember(pending) {
        val items = pending.filter { it.status == PendingStatus.PENDING }
        items.filter { item ->
            pending.any { other ->
                other.id != item.id &&
                    other.sourcePackage != item.sourcePackage &&
                    other.amount == item.amount &&
                    other.type == item.type &&
                    other.status != PendingStatus.IGNORED &&
                    abs(other.occurredAt - item.occurredAt) <= 120_000L
            }
        }.map { it.id }.toSet()
    }

    Scaffold(
        containerColor = Black,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("待确认", color = Gold, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Gold)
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
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("自动记录", color = Gold, fontWeight = FontWeight.Bold)
                                Text(
                                    when {
                                        !hasAccess -> "通知使用权未开启，自动记录不会工作"
                                        !autoRecordEnabled -> "已暂停，不会生成新的待确认记录"
                                        else -> "已开启，仅监听微信和支付宝的支付通知"
                                    },
                                    color = Muted,
                                    fontSize = 12.sp
                                )
                            }
                            Switch(
                                checked = autoRecordEnabled,
                                onCheckedChange = onToggleAutoRecord
                            )
                        }
                        if (!hasAccess) {
                            Text(
                                "需要先在系统设置中开启 MoneyTrack 的通知使用权。开启后只会保存微信、支付宝中包含支付金额和收/支信息的通知，其他通知不会保存。",
                                color = Muted,
                                fontSize = 12.sp
                            )
                            Button(
                                onClick = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Gold,
                                    contentColor = Black
                                )
                            ) {
                                Text("去开启通知使用权")
                            }
                        } else {
                            TextButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    )
                                }
                            ) {
                                Text("管理通知使用权", color = Muted)
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "待确认 ${pendingItems.size} 笔",
                    color = Gold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }

            if (pendingItems.isEmpty()) {
                item { EmptyHint("暂无待确认记录。微信或支付宝支付后会在这里出现。") }
            } else {
                items(pendingItems, key = { it.id }) { item ->
                    PendingCard(
                        pending = item,
                        duplicateHint = duplicateIds.contains(item.id),
                        onConfirm = { onConfirm(item) },
                        onEdit = { onEdit(item) },
                        onIgnore = { onIgnore(item) }
                    )
                }
            }

            item {
                Text(
                    "确认或忽略后会从待确认列表移除。记录会保留在本机用于防重；自动记录只在本机处理，不会上传。",
                    color = Muted,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun PendingCard(
    pending: PendingTransactionEntity,
    duplicateHint: Boolean,
    onConfirm: () -> Unit,
    onEdit: () -> Unit,
    onIgnore: () -> Unit
) {
    val income = pending.type == TxType.INCOME
    val amountColor = if (income) IncomeGreen else ExpenseRed
    val sign = if (income) "+" else "-"
    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        pending.title,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                    Text(
                        "对方：${pending.counterparty.ifBlank { "未识别" }}",
                        color = if (pending.counterparty.isBlank()) Muted else Color.White,
                        fontSize = 13.sp
                    )
                }
                Text(
                    "$sign${formatMoney(pending.amount)}",
                    color = amountColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }
            Text(
                "${pending.category} · ${pending.account} · ${pending.sourceName} · ${formatDateTime(pending.occurredAt)}",
                color = Muted,
                fontSize = 12.sp
            )
            if (duplicateHint) {
                Text(
                    "可能重复：2 分钟内另一个来源有相同金额的记录，请核对后再确认",
                    color = Gold,
                    fontSize = 12.sp
                )
            }
            if (pending.rawText.isNotBlank()) {
                Text(
                    "原始通知：${pending.rawText}",
                    color = Muted,
                    fontSize = 10.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Gold,
                        contentColor = Black
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("确认入账")
                }
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("编辑")
                }
                TextButton(onClick = onIgnore) {
                    Text("忽略", color = Muted)
                }
            }
        }
    }
}

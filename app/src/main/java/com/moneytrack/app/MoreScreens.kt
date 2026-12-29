package com.moneytrack.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SavingsScreen(
    modifier: Modifier,
    goalFen: Long,
    netWorthFen: Long,
    onSaveGoal: (Long) -> Unit
) {
    var goalText by rememberSaveable(goalFen) { mutableStateOf(formatYuanInput(goalFen)) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val safeGoal = goalFen.coerceAtLeast(0)
    val progress = if (safeGoal <= 0) 0f else (netWorthFen.coerceAtLeast(0).toFloat() / safeGoal).coerceIn(0f, 1f)

    Column(
        modifier = modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("储蓄目标", color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Card(
            colors = CardDefaults.cardColors(containerColor = Panel),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("当前净资产", color = Muted, fontSize = 13.sp)
                Text(
                    formatMoney(netWorthFen),
                    color = Gold,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        OutlinedTextField(
            value = goalText,
            onValueChange = {
                goalText = it
                error = null
            },
            label = { Text("目标金额（元）") },
            singleLine = true,
            isError = error != null,
            modifier = Modifier.fillMaxWidth()
        )
        error?.let { Text(it, color = ExpenseRed, fontSize = 12.sp) }
        Button(
            onClick = {
                val fen = parsePositiveYuanToFen(goalText)
                if (fen == null) error = "请输入大于 0 的金额" else onSaveGoal(fen)
            },
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Black),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Savings, null)
            Spacer(Modifier.width(8.dp))
            Text("保存目标")
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(10.dp),
            color = Gold,
            trackColor = Panel
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("完成 ${(progress * 100).toInt()}%", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("目标 ${formatMoney(safeGoal)}", color = Muted, fontSize = 13.sp)
        }
        Text(
            "目标金额保存在本机，重启后不会丢失。进度按所有账户的净资产估算。",
            color = Muted,
            fontSize = 12.sp
        )
    }
}

@Composable
fun BackupScreen(
    modifier: Modifier,
    transactionCount: Int,
    accountCount: Int,
    budgetCount: Int,
    onBackup: () -> Unit,
    onRestore: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("数据备份", color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Card(
            colors = CardDefaults.cardColors(containerColor = Panel),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("当前数据", color = Gold, fontWeight = FontWeight.Bold)
                Text("交易 $transactionCount 笔 · 账户 $accountCount 个 · 预算 $budgetCount 项", color = Color.White)
                Text(
                    "备份包含交易、账户、预算和设置，保存在你选择的位置。恢复时会合并数据，并按唯一记录跳过重复交易。",
                    color = Muted,
                    fontSize = 12.sp
                )
            }
        }
        Button(
            onClick = onBackup,
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Black),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Backup, null)
            Spacer(Modifier.width(8.dp))
            Text("导出 JSON 备份")
        }
        OutlinedButton(
            onClick = onRestore,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Restore, null)
            Spacer(Modifier.width(8.dp))
            Text("恢复 JSON 备份")
        }
        Text(
            "恢复旧版备份（只有交易数组）也会自动兼容。建议定期备份，并把备份文件保存在安全位置。",
            color = Muted,
            fontSize = 12.sp
        )
    }
}

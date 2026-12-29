package com.moneytrack.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

private val Black = Color(0xFF101010)
private val Panel = Color(0xFF1B1B1B)
private val Gold = Color(0xFFD6B46A)
private val Muted = Color(0xFFAAA39A)

class MainActivity : ComponentActivity() {
    private val dao by lazy { MoneyDb.get(this).dao() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MoneyTrackApp() }
    }
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable fun MoneyTrackApp() {
        val all by dao.observeAll().collectAsStateWithLifecycle(emptyList())
        var tab by remember { mutableStateOf(0) }
        var showAdd by remember { mutableStateOf(false) }
        var editing by remember { mutableStateOf<TransactionEntity?>(null) }
        var month by remember { mutableStateOf(SimpleDateFormat("yyyy-MM", Locale.US).format(Date())) }
        var goal by remember { mutableStateOf("1000") }
        var startBalance by remember { mutableStateOf("0") }
        val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) lifecycleScope.launch {
                BillImporter.parse(this@MainActivity, uri).forEach { dao.insert(it) }
            }
        }
        val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) lifecycleScope.launch {
                val arr = JSONArray()
                all.forEach { t -> arr.put(JSONObject().apply {
                    put("title", t.title); put("amountFen", t.amount); put("type", t.type)
                    put("category", t.category); put("account", t.account); put("date", t.date)
                    put("note", t.note); put("fingerprint", t.fingerprint)
                }) }
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(arr.toString(2)) }
            }
        }
        val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) lifecycleScope.launch {
                val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return@launch
                try {
                    val arr = JSONArray(text)
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        dao.insert(TransactionEntity(title=o.optString("title"), amount=o.optLong("amountFen"),
                            type=o.optString("type"), category=o.optString("category"), account=o.optString("account"),
                            date=o.optString("date"), note=o.optString("note"), fingerprint=o.optString("fingerprint")))
                    }
                } catch (_: Exception) {}
            }
        }
        val income = all.filter { it.type == "INCOME" }.sumOf { it.amount }
        val expense = all.filter { it.type == "EXPENSE" }.sumOf { it.amount }
        val balance = startBalance.toDoubleOrNull()?.times(100)?.toLong()?.plus(income-expense) ?: income-expense
        val filtered = all.filter { it.date.startsWith(month) }
        val monthIncome = filtered.filter { it.type=="INCOME" }.sumOf { it.amount }
        val monthExpense = filtered.filter { it.type=="EXPENSE" }.sumOf { it.amount }
        MaterialTheme(colorScheme = darkColorScheme(primary=Gold, background=Black, surface=Panel, onPrimary=Black, onBackground=Color.White, onSurface=Color.White)) {
            Scaffold(containerColor=Black, topBar={
                TopAppBar(title={ Column { Text("MONEYTRACK", color=Gold, fontWeight=FontWeight.Black, letterSpacing=2.sp); Text("个人财务管理", color=Muted, fontSize=11.sp) } },
                    actions={ IconButton(onClick={ importer.launch(arrayOf("text/*","application/vnd.ms-excel","application/octet-stream")) }) { Icon(Icons.Default.FileUpload, "导入账单", tint=Gold) } },
                    colors=TopAppBarDefaults.topAppBarColors(containerColor=Black))
            }, bottomBar={
                NavigationBar(containerColor=Panel) {
                    listOf("总览","明细","目标","备份").forEachIndexed { i,s ->
                        NavigationBarItem(selected=tab==i,onClick={tab=i},icon={Icon(when(i){0->Icons.Default.Dashboard;1->Icons.Default.ReceiptLong;2->Icons.Default.Savings;else->Icons.Default.Backup},s)},label={Text(s)},colors=NavigationBarItemDefaults.colors(selectedIconColor=Gold,selectedTextColor=Gold,indicatorColor=Color(0xFF383020),unselectedTextColor=Muted,unselectedIconColor=Muted))
                    }
                }
            }, floatingActionButton={ if(tab==0 || tab==1) FloatingActionButton(onClick={editing=null;showAdd=true},containerColor=Gold,contentColor=Black){Icon(Icons.Default.Add,"新增")} }) { pad ->
                when(tab) {
                    0 -> Overview(Modifier.padding(pad), balance, income, expense, month, {month=it}, monthIncome, monthExpense, filtered, onAdd={showAdd=true})
                    1 -> TransactionList(Modifier.padding(pad), filtered, onEdit={editing=it;showAdd=true}, onDelete={lifecycleScope.launch{dao.delete(it)}})
                    2 -> SavingsScreen(Modifier.padding(pad), balance, goal, {goal=it})
                    else -> BackupScreen(Modifier.padding(pad), {backup.launch("MoneyTrack-backup.json")}, {restore.launch(arrayOf("application/json","text/*"))})
                }
            }
        }
        if(showAdd) TransactionDialog(editing, onDismiss={showAdd=false}, onSave={item ->
            lifecycleScope.launch { if(editing==null) dao.insert(item) else dao.update(item.copy(id=editing!!.id)) }
            showAdd=false
        })
    }
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable fun Overview(modifier:Modifier,balance:Long,income:Long,expense:Long,month:String,onMonth:(String)->Unit,mi:Long,me:Long,items:List<TransactionEntity>,onAdd:()->Unit) {
        Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("当前总余额",color=Muted,fontSize=13.sp)
                    Text("¥ ${money(balance)}",color=Gold,fontSize=34.sp,fontWeight=FontWeight.Bold)
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                        Metric("累计收入",income,Color(0xFF72C79A)); Metric("累计支出",expense,Color(0xFFE28A7A))
                    }
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()) {
                Text("月度报告",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Bold)
                OutlinedTextField(value=month,onValueChange=onMonth,label={Text("月份 YYYY-MM")},singleLine=true,modifier=Modifier.width(145.dp))
            }
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                SmallMetric("本月收入",mi,Color(0xFF72C79A),Modifier.weight(1f))
                SmallMetric("本月支出",me,Color(0xFFE28A7A),Modifier.weight(1f))
            }
            Text("支出分类",color=Gold,fontWeight=FontWeight.Bold)
            val cats=items.filter{it.type=="EXPENSE"}.groupBy{it.category}.mapValues{it.value.sumOf{t->t.amount}}
            if(cats.isEmpty()) Text("本月暂无支出记录",color=Muted)
            cats.forEach { (cat,value) ->
                val ratio=if(me==0L) 0f else value.toFloat()/me
                Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(cat,color=Color.White);Text("¥ ${money(value)}  ${(ratio*100).toInt()}%",color=Gold)}
                    LinearProgressIndicator(progress={ratio},modifier=Modifier.fillMaxWidth().height(6.dp),color=Gold,trackColor=Panel)
                }
            }
            Text("最近交易",color=Gold,fontWeight=FontWeight.Bold)
            items.take(4).forEach { TransactionRow(it,{}, {}) }
        }
    }
    @Composable fun TransactionList(modifier:Modifier,items:List<TransactionEntity>,onEdit:(TransactionEntity)->Unit,onDelete:(TransactionEntity)->Unit) {
        LazyColumn(modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            item { Text("交易明细",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold) }
            items(items) { t ->
                Card(colors=CardDefaults.cardColors(containerColor=Panel)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(t.title,color=Color.White,fontWeight=FontWeight.SemiBold); Text("${t.date} · ${t.category} · ${t.account}",color=Muted,fontSize=11.sp) }
                        Text("${if(t.type=="INCOME") "+" else "-"}¥${money(t.amount)}",color=if(t.type=="INCOME") Color(0xFF72C79A) else Color(0xFFE28A7A),fontWeight=FontWeight.Bold)
                        IconButton(onClick={onEdit(t)}){Icon(Icons.Default.Edit,"编辑",tint=Gold)}
                        IconButton(onClick={onDelete(t)}){Icon(Icons.Default.Delete,"删除",tint=Muted)}
                    }
                }
            }
        }
    }
    @Composable fun SavingsScreen(modifier:Modifier,balance:Long,goal:String,onGoal:(String)->Unit) {
        Column(modifier.fillMaxSize().padding(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            Text("储蓄目标",color=Gold,fontSize=24.sp,fontWeight=FontWeight.Bold)
            OutlinedTextField(value=goal,onValueChange=onGoal,label={Text("目标金额（元）")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
            val target=(goal.toDoubleOrNull()?:0.0)*100
            val progress=if(target<=0) 0f else (balance.coerceAtLeast(0)/target).toFloat().coerceIn(0f,1f)
            Text("当前余额 ¥${money(balance.coerceAtLeast(0))}",color=Color.White)
            LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth().height(10.dp),color=Gold,trackColor=Panel)
            Text("完成 ${(progress*100).toInt()}%",color=Gold,fontSize=20.sp)
            Text("目标金额基于总余额估算；建议将储蓄资金与日常可用余额分开管理。",color=Muted)
        }
    }
    @Composable fun BackupScreen(modifier:Modifier,backup:()->Unit,restore:()->Unit) {
        Column(modifier.fillMaxSize().padding(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            Text("数据备份",color=Gold,fontSize=24.sp,fontWeight=FontWeight.Bold)
            Text("备份文件保存在你选择的位置。恢复时会合并记录，并通过交易指纹尽量避免重复导入。",color=Muted)
            Button(onClick=backup,colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Black),modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Backup,null);Spacer(Modifier.width(8.dp));Text("导出 JSON 备份")}
            OutlinedButton(onClick=restore,modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Restore,null);Spacer(Modifier.width(8.dp));Text("恢复 JSON 备份")}
            Text("建议每月备份一次，并将备份文件存放在安全位置。",color=Muted)
        }
    }
    @Composable fun TransactionDialog(existing:TransactionEntity?,onDismiss:()->Unit,onSave:(TransactionEntity)->Unit) {
        var title by remember(existing){mutableStateOf(existing?.title?:"")}
        var amount by remember(existing){mutableStateOf(existing?.let{money(it.amount)}?:"")}
        var type by remember(existing){mutableStateOf(existing?.type?:"EXPENSE")}
        var category by remember(existing){mutableStateOf(existing?.category?:"餐饮")}
        var account by remember(existing){mutableStateOf(existing?.account?:"微信")}
        var date by remember(existing){mutableStateOf(existing?.date?:SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date()))}
        var note by remember(existing){mutableStateOf(existing?.note?:"")}
        AlertDialog(onDismissRequest=onDismiss,title={Text(if(existing==null)"新增交易" else "编辑交易",color=Gold)},containerColor=Panel,
            text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(type=="EXPENSE",{type="EXPENSE"},"支出");FilterChip(type=="INCOME",{type="INCOME"},"收入")}
                OutlinedTextField(value=title,onValueChange={title=it},label={Text("交易名称")},singleLine=true)
                OutlinedTextField(value=amount,onValueChange={amount=it},label={Text("金额（元）")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
                OutlinedTextField(value=category,onValueChange={category=it},label={Text("分类")},singleLine=true)
                OutlinedTextField(value=account,onValueChange={account=it},label={Text("账户：微信/支付宝/现金")},singleLine=true)
                OutlinedTextField(value=date,onValueChange={date=it},label={Text("日期 YYYY-MM-DD")},singleLine=true)
                OutlinedTextField(value=note,onValueChange={note=it},label={Text("备注")},singleLine=true)
            }},confirmButton={TextButton(onClick={
                val fen=((amount.toDoubleOrNull()?:0.0)*100).toLong()
                if(fen>0 && date.length==10) onSave(TransactionEntity(title=title.ifBlank{"交易"},amount=fen,type=type,category=category.ifBlank{"其他"},account=account.ifBlank{"手动"},date=date,note=note,fingerprint="${date}|$fen|${title}|${type}".hashCode().toString()))
            }){Text("保存",color=Gold)}},dismissButton={TextButton(onClick=onDismiss){Text("取消",color=Muted)}})
    }
}

@Composable private fun Metric(label:String,value:Long,color:Color){Column{Text(label,color=Muted,fontSize=12.sp);Text("¥${money(value)}",color=color,fontSize=18.sp,fontWeight=FontWeight.Bold)}}
@Composable private fun SmallMetric(label:String,value:Long,color:Color,modifier:Modifier){Card(modifier,colors=CardDefaults.cardColors(containerColor=Panel)){Column(Modifier.padding(14.dp)){Text(label,color=Muted,fontSize=12.sp);Text("¥${money(value)}",color=color,fontWeight=FontWeight.Bold,fontSize=20.sp)}}}
@Composable private fun TransactionRow(t:TransactionEntity,onEdit:()->Unit,onDelete:()->Unit){Row(Modifier.fillMaxWidth().padding(vertical=5.dp),horizontalArrangement=Arrangement.SpaceBetween){Column{Text(t.title,color=Color.White);Text("${t.date} · ${t.category}",color=Muted,fontSize=11.sp)};Text("${if(t.type=="INCOME") "+" else "-"}¥${money(t.amount)}",color=Gold)}}
@Composable private fun FilterChip(selected:Boolean,onClick:()->Unit,label:String){ androidx.compose.material3.FilterChip(selected=selected,onClick=onClick,label={Text(label)},colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Gold,selectedLabelColor=Black)) }
private fun money(fen:Long)=String.format(Locale.US,"%.2f",fen/100.0)

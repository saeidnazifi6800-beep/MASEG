@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package com.example.smsguard

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import android.provider.Telephony
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone

// =====================================================================
//  صفحهٔ اصلی (۴ تب)
// =====================================================================
@Composable
fun HomeScreen(
    tab: Int, onTab: (Int) -> Unit,
    isDefault: Boolean, onMakeDefault: () -> Unit,
    convos: List<Convo>, onOpen: (Convo) -> Unit, onDeleteConvo: (Convo) -> Unit, onNew: () -> Unit,
    scheduled: List<Sched>, nameOf: (String) -> String, onCancelScheduled: (Sched) -> Unit,
    blocked: List<Blocked>, onClearBlocked: () -> Unit,
    rules: List<Rule>, onRules: (List<Rule>) -> Unit
) {
    Scaffold(
        topBar = { CenterAlignedTopAppBar(title = { Text("پیامک‌بان", fontWeight = FontWeight.Bold) }) },
        bottomBar = {
            NavigationBar {
                val tabs = listOf(
                    "گفتگوها" to Icons.Filled.Email,
                    "زمان‌بندی" to Icons.Filled.DateRange,
                    "مسدود (${blocked.size})".fa() to Icons.Filled.Warning,
                    "قوانین" to Icons.Filled.Settings
                )
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { onTab(i) },
                        icon = { Icon(icon, null) }, label = { Text(label, maxLines = 1) }
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab == 0) FloatingActionButton(
                onClick = onNew,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) { Icon(Icons.Filled.Create, "پیام جدید") }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!isDefault) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "برای فیلتر و ارسال پیامک، پیامک‌بان باید برنامهٔ پیش‌فرض پیامک باشد.",
                            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = onMakeDefault) { Text("فعال‌سازی") }
                    }
                }
            }
            when (tab) {
                0 -> ConversationsTab(convos, onOpen, onDeleteConvo)
                1 -> ScheduledTab(scheduled, nameOf, onCancelScheduled)
                2 -> BlockedTab(blocked, onClearBlocked)
                else -> RulesTab(rules, onRules)
            }
        }
    }
}

@Composable
fun ConversationsTab(convos: List<Convo>, onOpen: (Convo) -> Unit, onDelete: (Convo) -> Unit) {
    var q by remember { mutableStateOf("") }
    var del by remember { mutableStateOf<Convo?>(null) }
    val shown = remember(convos, q) {
        val n = Filter.norm(q)
        if (n.isEmpty()) convos
        else convos.filter {
            Filter.norm(it.title).contains(n) || Filter.norm(it.last).contains(n) || Filter.norm(it.address).contains(n)
        }
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = q, onValueChange = { q = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("جستجو در پیامک‌ها") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            singleLine = true, shape = RoundedCornerShape(28.dp)
        )
        if (shown.isEmpty()) {
            EmptyState(
                if (q.isEmpty()) "پیامکی وجود ندارد" else "نتیجه‌ای پیدا نشد",
                if (q.isEmpty()) "اگر پیامک‌ها دیده نمی‌شوند، اجازهٔ خواندن پیامک را بدهید." else null
            )
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(shown) { c ->
                    Row(
                        Modifier.fillMaxWidth()
                            .combinedClickable(onClick = { onOpen(c) }, onLongClick = { del = c })
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(c.title)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                c.title.fa(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (c.unread > 0) FontWeight.Bold else FontWeight.Medium
                            )
                            Text(
                                (if (c.outgoing) "شما: " else "") + c.last.replace("\n", " "),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                Jalali.listTime(c.date), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (c.unread > 0) {
                                Spacer(Modifier.height(4.dp))
                                Badge(containerColor = Saffron, contentColor = Color.Black) {
                                    Text(c.unread.toString().fa())
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    del?.let { c ->
        AlertDialog(
            onDismissRequest = { del = null },
            title = { Text("حذف گفتگو") },
            text = { Text("همهٔ پیامک‌های «${c.title.fa()}» پاک می‌شود.") },
            confirmButton = { TextButton(onClick = { onDelete(c); del = null }) { Text("حذف", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { del = null }) { Text("انصراف") } }
        )
    }
}

// =====================================================================
//  تب زمان‌بندی
// =====================================================================
@Composable
fun ScheduledTab(list: List<Sched>, nameOf: (String) -> String, onCancel: (Sched) -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        if (!Scheduler.canExact(ctx)) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "بدون اجازهٔ «آلارم و یادآور» ممکن است ارسال چند دقیقه دیر انجام شود.",
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        try {
                            ctx.startActivity(
                                Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))
                            )
                        } catch (e: Exception) { }
                    }) { Text("اجازه") }
                }
            }
        }
        if (list.isEmpty()) {
            EmptyState("پیامک زمان‌بندی‌شده‌ای نیست", "در صفحهٔ پیام جدید یا داخل یک گفتگو، آیکن تقویم را بزنید.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(list) { s ->
                    val names = s.recipients.map(nameOf)
                    val who = if (names.size <= 2) names.joinToString("، ")
                    else names.take(2).joinToString("، ") + " و ${names.size - 2} نفر دیگر"
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(who.fa(), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(2.dp))
                                Text(s.body, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    Jalali.dateTime(s.at), style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(onClick = { onCancel(s) }) {
                                Icon(Icons.Filled.Delete, "لغو ارسال", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

// =====================================================================
//  تب مسدودشده‌ها و قوانین
// =====================================================================
@Composable
fun BlockedTab(list: List<Blocked>, onClear: () -> Unit) {
    if (list.isEmpty()) {
        EmptyState("پیامک مسدودشده‌ای وجود ندارد", "پیامک‌هایی که با قوانین فیلتر شوند اینجا نگه داشته می‌شوند.")
        return
    }
    Column(Modifier.fillMaxSize()) {
        TextButton(onClick = onClear, modifier = Modifier.padding(horizontal = 8.dp)) { Text("پاک‌کردن لیست") }
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp)) {
            items(list) { b ->
                Column(Modifier.padding(vertical = 10.dp)) {
                    Text(
                        "${b.sender}  •  ${Jalali.dateTime(b.time)}".fa(),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(b.body)
                }
                HorizontalDivider()
            }
        }
    }
}

private fun hintFor(t: RuleType) = when (t) {
    RuleType.PREFIX -> "فرستنده‌هایی که شمارهٔ آن‌ها با این عدد شروع شود. مثال: 3000"
    RuleType.SENDER -> "فرستندهٔ دقیق (شماره یا نام). مثال: 3000123"
    RuleType.KEYWORD -> "هر پیامی که این عبارت در متنش باشد. مثال: لغو 11"
    RuleType.ALLOW -> "پیام‌های حاوی این عبارت مسدود نمی‌شوند (اگر لینک یا عبارت مسدودکننده نداشته باشند). مثال: رمز یکبار مصرف"
    RuleType.ALLOW_SENDER -> "پیام این فرستنده/پیش‌شماره هرگز مسدود نمی‌شود."
}

@Composable
fun RulesTab(rules: List<Rule>, onChange: (List<Rule>) -> Unit) {
    var type by remember { mutableStateOf(RuleType.PREFIX) }
    var value by remember { mutableStateOf("") }
    Column(Modifier.padding(16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RuleType.values().forEach {
                FilterChip(selected = type == it, onClick = { type = it }, label = { Text(it.label, maxLines = 1) })
            }
        }
        Text(
            hintFor(type), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)
        )
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = value, onValueChange = { value = it }, modifier = Modifier.weight(1f),
                singleLine = true, label = { Text("مقدار") }, shape = RoundedCornerShape(14.dp)
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                val v = value.trim()
                if (v.isNotEmpty() && rules.none { it.type == type && Filter.norm(it.value) == Filter.norm(v) })
                    onChange(rules + Rule(type, v))
                value = ""
            }) { Text("افزودن") }
        }
        LazyColumn {
            items(rules) { r ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text(r.value.fa(), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            r.type.label, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { onChange(rules - r) }) { Text("حذف") }
                }
                HorizontalDivider()
            }
        }
    }
}

// =====================================================================
//  صفحهٔ گفتگو (نمایش، کپی، ویرایش، فوروارد، حذف، ارسال)
// =====================================================================
@Composable
fun ChatScreen(
    threadId: Long, address: String, title: String, tick: Int, initialText: String,
    onBack: () -> Unit, onForward: (String) -> Unit, onSchedule: (String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    var msgs by remember { mutableStateOf<List<Msg>>(emptyList()) }
    var text by remember { mutableStateOf(initialText) }
    var selected by remember { mutableStateOf<Msg?>(null) }
    var editing by remember { mutableStateOf<Msg?>(null) }
    var editText by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<Msg?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(tick, threadId) {
        val list = withContext(Dispatchers.IO) { Repo.messages(ctx, threadId, address) }
        msgs = list
        if (list.any { !it.read && it.type == Telephony.Sms.MESSAGE_TYPE_INBOX }) {
            withContext(Dispatchers.IO) { Repo.markRead(ctx, threadId, address) }
        }
   

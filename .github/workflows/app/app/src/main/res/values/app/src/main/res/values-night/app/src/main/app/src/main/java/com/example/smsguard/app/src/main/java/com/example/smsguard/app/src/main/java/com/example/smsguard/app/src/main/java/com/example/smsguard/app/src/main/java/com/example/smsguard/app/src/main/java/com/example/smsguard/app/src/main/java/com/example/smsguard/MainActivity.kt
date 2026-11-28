package com.example.smsguard

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LaunchRequest(val address: String?, val body: String?)

sealed interface Screen {
    data object Home : Screen
    data class Chat(val threadId: Long, val address: String, val initial: String = "") : Screen
    data class New(val recipients: List<String>, val body: String, val forwarding: Boolean = false) : Screen
}

class MainActivity : ComponentActivity() {
    private var launchReq by mutableStateOf<LaunchRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        launchReq = parse(intent)
        setContent {
            SmsTheme { App(launchReq) { launchReq = null } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launchReq = parse(intent)
    }

    private fun parse(i: Intent?): LaunchRequest? {
        val a = i?.getStringExtra("address")?.takeIf { it.isNotBlank() }
        val b = i?.getStringExtra("body")?.takeIf { it.isNotBlank() }
        return if (a == null && b == null) null else LaunchRequest(a, b)
    }
}

private fun isDefault(ctx: Context) = Telephony.Sms.getDefaultSmsPackage(ctx) == ctx.packageName

@Composable
fun App(launchReq: LaunchRequest?, consumeLaunch: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { Store(ctx) }

    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    var def by remember { mutableStateOf(isDefault(ctx)) }
    var rules by remember { mutableStateOf(store.rules()) }
    var blocked by remember { mutableStateOf(store.blocked()) }
    var scheduled by remember { mutableStateOf(store.scheduled()) }
    var convos by remember { mutableStateOf<List<Convo>>(emptyList()) }
    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }

    fun bump() {
        rules = store.rules(); blocked = store.blocked(); scheduled = store.scheduled()
        def = isDefault(ctx)
        tick++
    }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { bump() }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { bump() }
    fun requestPerms() {
        val p = mutableListOf(
            Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS,
            Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_CONTACTS
        )
        if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.POST_NOTIFICATIONS
        permLauncher.launch(p.toTypedArray())
    }
    LaunchedEffect(Unit) { requestPerms() }

    val hasContacts = Repo.has(ctx, Manifest.permission.READ_CONTACTS)
    LaunchedEffect(hasContacts) {
        contacts = if (hasContacts) withContext(Dispatchers.IO) { Repo.contacts(ctx) } else emptyList()
    }
    val nameMap by remember { derivedStateOf { contacts.associate { Repo.key(it.number) to it.name } } }
    fun nameOf(n: String): String = nameMap[Repo.key(n)] ?: n

    DisposableEffect(Unit) {
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { tick++ }
        }
        try { ctx.contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, obs) } catch (e: Exception) { }
        onDispose { ctx.contentResolver.unregisterContentObserver(obs) }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) bump() }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    LaunchedEffect(tick) { convos = withContext(Dispatchers.IO) { Repo.conversations(ctx) } }

    fun openChat(address: String, initial: String = "") {
        scope.launch {
            val tid = withContext(Dispatchers.IO) { Repo.threadFor(ctx, address) }
            screen = Screen.Chat(tid, address, initial)
        }
    }

    LaunchedEffect(launchReq) {
        val l = launchReq ?: return@LaunchedEffect
        val addrs = (l.address ?: "").split(Regex("[,;]")).map { it.trim() }.filter { it.isNotEmpty() }
        when {
            addrs.size == 1 && l.body == null -> openChat(addrs[0])
            addrs.isNotEmpty() || l.body != null -> screen = Screen.New(addrs, l.body ?: "")
        }
        consumeLaunch()
    }

    BackHandler(enabled = screen !is Screen.Home) { screen = Screen.Home }

    when (val s = screen) {
        is Screen.Home -> HomeScreen(
            tab = tab, onTab = { tab = it; bump() },
            isDefault = def,
            onMakeDefault = {
                val i = if (Build.VERSION.SDK_INT >= 29)
                    ctx.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_SMS)
                else Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                    .putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, ctx.packageName)
                roleLauncher.launch(i)
            },
            convos = convos,
            onOpen = { c -> screen = Screen.Chat(c.threadId, c.address) },
            onDeleteConvo = { c ->
                scope.launch {
                    withContext(Dispatchers.IO) { Repo.deleteThread(ctx, c.threadId, c.address) }
                    bump()
                }
            },
            onNew = { screen = Screen.New(emptyList(), "") },
            scheduled = scheduled, nameOf = ::nameOf,
            onCancelScheduled = { sc -> Scheduler.cancel(ctx, sc.id); store.removeScheduled(sc.id); bump() },
            blocked = blocked, onClearBlocked = { store.clearBlocked(); bump() },
            rules = rules, onRules = { rules = it; store.saveRules(it) }
        )

        is Screen.Chat -> key(s) {
            ChatScreen(
                threadId = s.threadId, address = s.address, title = nameOf(s.address),
                tick = tick, initialText = s.initial,
                onBack = { screen = Screen.Home },
                onForward = { body -> screen = Screen.New(emptyList(), body, forwarding = true) },
                onSchedule = { body -> screen = Screen.New(listOf(s.address), body) }
            )
        }

        is Screen.New -> key(s) {
            ComposeScreen(
                initialRecipients = s.recipients, initialBody = s.body, forwarding = s.forwarding,
                contacts = contacts, hasContacts = hasContacts, onRequestContacts = { requestPerms() },
                nameOf = ::nameOf,
                onBack = { screen = Screen.Home },
                onSent = { list -> if (list.size == 1) openChat(list[0]) else { screen = Screen.Home; bump() } },
                onScheduled = { tab = 1; screen = Screen.Home; bump() }
            )
        }
    }
}

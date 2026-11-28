package com.example.smsguard

import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Telephony
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.net.URLDecoder

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (msgs.isNullOrEmpty()) return
        val sender = msgs[0].originatingAddress ?: ""
        val body = msgs.joinToString("") { it.messageBody ?: "" }
        val app = ctx.applicationContext

        val pending = goAsync()
        Thread {
            try {
                val store = Store(app)
                if (Filter.isSpam(sender, body, store.rules())) {
                    store.addBlocked(sender, body)
                } else {
                    val v = ContentValues().apply {
                        put(Telephony.Sms.ADDRESS, sender)
                        put(Telephony.Sms.BODY, body)
                        put(Telephony.Sms.DATE, System.currentTimeMillis())
                        put(Telephony.Sms.READ, 0)
                        put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
                    }
                    try { app.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, v) } catch (e: Exception) { }
                    notify(app, sender, body)
                }
            } finally { pending.finish() }
        }.start()
    }

    @SuppressLint("MissingPermission")
    private fun notify(ctx: Context, sender: String, body: String) {
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 26) {
            ctx.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel("sms", "پیامک‌ها", NotificationManager.IMPORTANCE_HIGH))
        }
        val open = PendingIntent.getActivity(
            ctx, sender.hashCode(),
            Intent(ctx, MainActivity::class.java).putExtra("address", sender)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val title = Repo.contactName(ctx, sender) ?: sender
        val n = NotificationCompat.Builder(ctx, "sms")
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true).build()
        nm.notify(sender.hashCode(), n)
    }
}

class SendStatusReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val uri = intent.data ?: return
        if (resultCode == Activity.RESULT_OK) {
            if (Repo.typeOf(ctx, uri) == Telephony.Sms.MESSAGE_TYPE_OUTBOX)
                Repo.setType(ctx, uri, Telephony.Sms.MESSAGE_TYPE_SENT)
        } else {
            Repo.setType(ctx, uri, Telephony.Sms.MESSAGE_TYPE_FAILED)
        }
    }
}

class ScheduledReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra("id", -1L)
        val app = ctx.applicationContext
        val pending = goAsync()
        Thread {
            try {
                val store = Store(app)
                val s = store.scheduled().firstOrNull { it.id == id }
                if (s != null) {
                    Repo.sendMany(app, s.recipients, s.body)
                    store.removeScheduled(id)
                }
            } finally { pending.finish() }
        }.start()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) Scheduler.rescheduleAll(ctx.applicationContext)
    }
}

class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {}
}

class RespondService : Service() {
    override fun onBind(i: Intent?): IBinder? = null
}

class ComposeSmsActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val data: Uri? = intent?.data
        val ssp = data?.schemeSpecificPart ?: ""
        val addr = ssp.substringBefore('?').trim()
        var body: String? = intent?.getStringExtra("sms_body") ?: intent?.getStringExtra(Intent.EXTRA_TEXT)
        if (body == null && ssp.contains("body=")) {
            body = try {
                URLDecoder.decode(ssp.substringAfter("body=").substringBefore('&'), "UTF-8")
            } catch (e: Exception) { null }
        }
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra("address", addr).putExtra("body", body)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        finish()
    }
}

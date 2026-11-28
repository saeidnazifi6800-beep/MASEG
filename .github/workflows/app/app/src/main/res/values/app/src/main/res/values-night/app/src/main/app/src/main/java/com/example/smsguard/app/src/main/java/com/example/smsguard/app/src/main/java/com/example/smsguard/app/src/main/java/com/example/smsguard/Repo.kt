package com.example.smsguard

import android.Manifest
import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager

data class Msg(val id: Long, val address: String, val body: String, val date: Long, val type: Int, val read: Boolean)

data class Convo(
    val threadId: Long, val address: String, val name: String?,
    val last: String, val date: Long, val unread: Int, val outgoing: Boolean
) {
    val title: String get() = name ?: address
}

data class Contact(val name: String, val number: String)

object Repo {
    private val SMS: Uri = Telephony.Sms.CONTENT_URI

    fun has(ctx: Context, perm: String) =
        ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED

    fun cleanNumber(s: String): String {
        val n = Filter.norm(s)
        val sb = StringBuilder()
        for (c in n) if (c.isDigit() || (c == '+' && sb.isEmpty())) sb.append(c)
        return sb.toString()
    }

    fun key(number: String): String = cleanNumber(number).filter { it.isDigit() }.takeLast(10)

    fun contactName(ctx: Context, number: String): String? {
        if (number.isBlank() || !has(ctx, Manifest.permission.READ_CONTACTS)) return null
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            ctx.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (e: Exception) { null }
    }

    fun conversations(ctx: Context): List<Convo> {
        if (!has(ctx, Manifest.permission.READ_SMS)) return emptyList()
        class Acc(val last: Msg, val tid: Long) { var unread = 0 }
        val map = LinkedHashMap<Long, Acc>()
        try {
            ctx.contentResolver.query(
                SMS, arrayOf("_id", "thread_id", "address", "body", "date", "type", "read"),
                null, null, "date DESC"
            )?.use { c ->
                var n = 0
                while (c.moveToNext() && n++ < 5000) {
                    val tid = c.getLong(1)
                    val m = Msg(c.getLong(0), c.getString(2) ?: "", c.getString(3) ?: "",
                        c.getLong(4), c.getInt(5), c.getInt(6) == 1)
                    val a = map.getOrPut(tid) { Acc(m, tid) }
                    if (m.type == Telephony.Sms.MESSAGE_TYPE_INBOX && !m.read) a.unread++
                }
            }
        } catch (e: Exception) { return emptyList() }
        val names = HashMap<String, String?>()
        return map.values.map { a ->
            val addr = a.last.address
            val name = if (names.containsKey(addr)) names[addr] else contactName(ctx, addr).also { names[addr] = it }
            Convo(a.tid, addr, name, a.last.body, a.last.date, a.unread,
                a.last.type != Telephony.Sms.MESSAGE_TYPE_INBOX)
        }
    }

    fun threadFor(ctx: Context, address: String): Long =
        try { Telephony.Threads.getOrCreateThreadId(ctx, address) } catch (e: Exception) { 0L }

    fun messages(ctx: Context, threadId: Long, address: String): List<Msg> {
        val sel: String
        val args: Array<String>
        if (threadId > 0) { sel = "thread_id = ?"; args = arrayOf(threadId.toString()) }
        else { sel = "address = ?"; args = arrayOf(address) }
        val out = ArrayList<Msg>()
        try {
            ctx.contentResolver.query(
                SMS, arrayOf("_id", "address", "body", "date", "type", "read"),
                sel, args, "date ASC"
            )?.use { c ->
                while (c.moveToNext()) out += Msg(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "",
                    c.getLong(3), c.getInt(4), c.getInt(5) == 1)
            }
        } catch (e: Exception) { }
        return out
    }

    fun markRead(ctx: Context, threadId: Long, address: String) {
        try {
            val v = ContentValues().apply { put(Telephony.Sms.READ, 1) }
            if (threadId > 0) ctx.contentResolver.update(SMS, v, "thread_id = ? AND read = 0", arrayOf(threadId.toString()))
            else ctx.contentResolver.update(SMS, v, "address = ? AND read = 0", arrayOf(address))
        } catch (e: Exception) { }
    }

    fun deleteMsg(ctx: Context, id: Long): Boolean =
        try { ctx.contentResolver.delete(ContentUris.withAppendedId(SMS, id), null, null) > 0 } catch (e: Exception) { false }

    fun updateBody(ctx: Context, id: Long, body: String): Boolean =
        try {
            val v = ContentValues().apply { put(Telephony.Sms.BODY, body) }
            ctx.contentResolver.update(ContentUris.withAppendedId(SMS, id), v, null, null) > 0
        } catch (e: Exception) { false }

    fun deleteThread(ctx: Context, threadId: Long, address: String) {
        try {
            if (threadId > 0) ctx.contentResolver.delete(SMS, "thread_id = ?", arrayOf(threadId.toString()))
            else ctx.contentResolver.delete(SMS, "address = ?", arrayOf(address))
        } catch (e: Exception) { }
    }

    fun contacts(ctx: Context): List<Contact> {
        if (!has(ctx, Manifest.permission.READ_CONTACTS)) return emptyList()
        val out = ArrayList<Contact>()
        val seen = HashSet<String>()
        try {
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0) ?: continue
                    val number = c.getString(1) ?: continue
                    if (seen.add(name + "|" + key(number))) out += Contact(name, number)
                }
            }
        } catch (e: Exception) { }
        return out
    }

    fun setType(ctx: Context, uri: Uri, type: Int) {
        try {
            ctx.contentResolver.update(uri, ContentValues().apply { put(Telephony.Sms.TYPE, type) }, null, null)
        } catch (e: Exception) { }
    }

    fun typeOf(ctx: Context, uri: Uri): Int? =
        try {
            ctx.contentResolver.query(uri, arrayOf(Telephony.Sms.TYPE), null, null, null)
                ?.use { if (it.moveToFirst()) it.getInt(0) else null }
        } catch (e: Exception) { null }

    @Suppress("DEPRECATION")
    fun send(ctx: Context, address: String, text: String): Boolean {
        val to = cleanNumber(address)
        if (to.isEmpty() || text.isBlank()) return false
        if (!has(ctx, Manifest.permission.SEND_SMS)) return false

        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, to)
            put(Telephony.Sms.BODY, text)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
        }
        val uri: Uri? = try { ctx.contentResolver.insert(SMS, values) } catch (e: Exception) { null }

        return try {
            val sm: SmsManager = if (Build.VERSION.SDK_INT >= 31)
                ctx.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
            val parts = sm.divideMessage(text)
            val req = (uri?.lastPathSegment?.toLongOrNull() ?: System.currentTimeMillis()).toInt()
            val pi = PendingIntent.getBroadcast(
                ctx, req, Intent(ctx, SendStatusReceiver::class.java).setData(uri),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val sent = ArrayList<PendingIntent>()
            repeat(parts.size) { sent.add(pi) }
            sm.sendMultipartTextMessage(to, null, parts, sent, null)
            true
        } catch (e: Exception) {
            uri?.let { setType(ctx, it, Telephony.Sms.MESSAGE_TYPE_FAILED) }
            false
        }
    }

    fun sendMany(ctx: Context, recipients: List<String>, text: String): Int {
        var ok = 0
        recipients.forEachIndexed { i, r ->
            if (send(ctx, r, text)) ok++
            if (i < recipients.lastIndex) try { Thread.sleep(250) } catch (e: InterruptedException) { }
        }
        return ok
    }
}

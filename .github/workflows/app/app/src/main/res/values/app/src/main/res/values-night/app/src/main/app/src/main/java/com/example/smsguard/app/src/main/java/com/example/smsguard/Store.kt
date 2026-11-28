package com.example.smsguard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Blocked(val sender: String, val body: String, val time: Long)
data class Sched(val id: Long, val recipients: List<String>, val body: String, val at: Long)

class Store(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("smsguard", Context.MODE_PRIVATE)

    companion object { private val LOCK = Any() }

    fun rules(): List<Rule> {
        val raw = sp.getString("rules", null) ?: return seed()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                try {
                    val o = arr.getJSONObject(i)
                    Rule(RuleType.valueOf(o.getString("t")), o.getString("v"))
                } catch (e: Exception) { null }
            }
        } catch (e: Exception) { seed() }
    }

    private fun seed(): List<Rule> {
        val d = listOf(
            Rule(RuleType.PREFIX, "3000"), Rule(RuleType.PREFIX, "2000"),
            Rule(RuleType.PREFIX, "5000"), Rule(RuleType.PREFIX, "9000"),
            Rule(RuleType.KEYWORD, "لغو 11"), Rule(RuleType.KEYWORD, "کد تخفیف"),
            Rule(RuleType.ALLOW, "رمز یکبار مصرف"), Rule(RuleType.ALLOW, "رمز پویا"),
            Rule(RuleType.ALLOW, "کد تایید"), Rule(RuleType.ALLOW, "کد تأیید")
        )
        saveRules(d); return d
    }

    fun saveRules(list: List<Rule>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("t", it.type.name).put("v", it.value)) }
        sp.edit().putString("rules", arr.toString()).apply()
    }

    fun blocked(): List<Blocked> = synchronized(LOCK) {
        try {
            val arr = JSONArray(sp.getString("blocked", "[]"))
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Blocked(o.getString("s"), o.getString("b"), o.getLong("d"))
            }
        } catch (e: Exception) { emptyList() }
    }

    fun addBlocked(sender: String, body: String) = synchronized(LOCK) {
        val arr = try { JSONArray(sp.getString("blocked", "[]")) } catch (e: Exception) { JSONArray() }
        val out = JSONArray()
        out.put(JSONObject().put("s", sender).put("b", body).put("d", System.currentTimeMillis()))
        for (i in 0 until minOf(arr.length(), 199)) out.put(arr.get(i))
        sp.edit().putString("blocked", out.toString()).apply()
    }

    fun clearBlocked() = synchronized(LOCK) { sp.edit().remove("blocked").apply() }

    fun scheduled(): List<Sched> = synchronized(LOCK) {
        try {
            val arr = JSONArray(sp.getString("sched", "[]"))
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                val r = o.getJSONArray("r")
                Sched(o.getLong("id"), (0 until r.length()).map { i -> r.getString(i) }, o.getString("b"), o.getLong("at"))
            }.sortedBy { it.at }
        } catch (e: Exception) { emptyList() }
    }

    private fun saveSched(list: List<Sched>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("b", it.body).put("at", it.at)
                    .put("r", JSONArray(it.recipients))
            )
        }
        sp.edit().putString("sched", arr.toString()).apply()
    }

    fun addScheduled(s: Sched) = synchronized(LOCK) { saveSched(scheduled() + s) }

    fun removeScheduled(id: Long) = synchronized(LOCK) { saveSched(scheduled().filter { it.id != id }) }
}

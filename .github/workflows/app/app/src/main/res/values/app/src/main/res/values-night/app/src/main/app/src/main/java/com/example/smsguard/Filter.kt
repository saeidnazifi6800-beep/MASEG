package com.example.smsguard

enum class RuleType(val label: String) {
    PREFIX("پیش‌شماره"),
    SENDER("سرشماره/نام"),
    KEYWORD("متن"),
    ALLOW("لیست سفید (متن)"),
    ALLOW_SENDER("لیست سفید (فرستنده)")
}

data class Rule(val type: RuleType, val value: String)

object Filter {
    private const val FA = "۰۱۲۳۴۵۶۷۸۹"
    private const val AR = "٠١٢٣٤٥٦٧٨٩"
    private val junk = Regex("[\\u200c\\u200d\\u200e\\u200f\\u0640\\u064b-\\u0652]")
    private val spaces = Regex("\\s+")
    private val link = Regex("https?://|www\\.|[a-z0-9-]+\\.(ir|com|net|org|me|ly|co|info|xyz)\\b")

    fun norm(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            val f = FA.indexOf(ch)
            val a = AR.indexOf(ch)
            sb.append(
                when {
                    f >= 0 -> '0' + f
                    a >= 0 -> '0' + a
                    ch == '\u064A' || ch == '\u0649' -> '\u06CC'
                    ch == '\u0643' -> '\u06A9'
                    else -> ch
                }
            )
        }
        return sb.toString().replace(junk, "").replace(spaces, " ").lowercase().trim()
    }

    private fun squash(s: String) = s.replace(" ", "")

    private fun senderIds(sender: String): List<String> {
        val s = squash(norm(sender))
        val local = s.removePrefix("+98").removePrefix("0098")
        val ids = ArrayList<String>()
        ids += s
        ids += local
        if (local.isNotEmpty() && local.all { it.isDigit() } && !local.startsWith("0")) ids += "0$local"
        return ids.distinct()
    }

    private fun textHas(b: String, bs: String, value: String): Boolean {
        val v = norm(value)
        return v.isNotEmpty() && (b.contains(v) || bs.contains(squash(v)))
    }

    fun isSpam(sender: String, body: String, rules: List<Rule>): Boolean {
        val ids = senderIds(sender)
        val b = norm(body)
        val bs = squash(b)

        // فرستندهٔ مجاز همیشه برنده است
        if (rules.any { r ->
                r.type == RuleType.ALLOW_SENDER && squash(norm(r.value)).let { v ->
                    v.isNotEmpty() && ids.any { it == v || it.startsWith(v) }
                }
            }) return false

        // لیست سفید متنی؛ پیام دارای لینک یا عبارت مسدودکننده از آن مستثنی است
        val adLike = link.containsMatchIn(b) || rules.any { it.type == RuleType.KEYWORD && textHas(b, bs, it.value) }
        if (!adLike && rules.any { it.type == RuleType.ALLOW && textHas(b, bs, it.value) }) return false

        return rules.any { r ->
            val v = norm(r.value)
            val vs = squash(v)
            if (v.isEmpty()) false
            else when (r.type) {
                RuleType.PREFIX -> ids.any { it.startsWith(vs) }
                RuleType.SENDER -> ids.any { it == vs }
                RuleType.KEYWORD -> b.contains(v) || bs.contains(vs)
                RuleType.ALLOW, RuleType.ALLOW_SENDER -> false
            }
        }
    }
}

package com.example.smsguard

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

val Saffron = Color(0xFFE0A030)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1D5C6B), onPrimary = Color.White,
    primaryContainer = Color(0xFFD3EAF0), onPrimaryContainer = Color(0xFF0A2A33),
    secondary = Color(0xFF8A5A00), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE6B8), onSecondaryContainer = Color(0xFF2B1A00),
    background = Color(0xFFF6F8F9), onBackground = Color(0xFF191C1D),
    surface = Color(0xFFF6F8F9), onSurface = Color(0xFF191C1D),
    surfaceVariant = Color(0xFFE3EAEC), onSurfaceVariant = Color(0xFF40484B)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FCFE0), onPrimary = Color(0xFF00363F),
    primaryContainer = Color(0xFF1B4C59), onPrimaryContainer = Color(0xFFD3EAF0),
    secondary = Color(0xFFFFC95C), onSecondary = Color(0xFF462B00),
    secondaryContainer = Color(0xFF654200), onSecondaryContainer = Color(0xFFFFE6B8),
    background = Color(0xFF101415), onBackground = Color(0xFFE1E3E4),
    surface = Color(0xFF101415), onSurface = Color(0xFFE1E3E4),
    surfaceVariant = Color(0xFF263033), onSurfaceVariant = Color(0xFFBFC8CB)
)

@Composable
fun SmsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
        }
    }
}

fun toast(ctx: Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()

fun String.fa(): String {
    val digits = "۰۱۲۳۴۵۶۷۸۹"
    val sb = StringBuilder(length)
    for (c in this) sb.append(if (c in '0'..'9') digits[c - '0'] else c)
    return sb.toString()
}

fun smsInfo(t: String): Pair<Int, Int> {
    val uni = t.any { it.code > 127 }
    val single = if (uni) 70 else 160
    val multi = if (uni) 67 else 153
    val n = t.length
    val parts = if (n <= single) 1 else (n + multi - 1) / multi
    return n to maxOf(parts, 1)
}

object Jalali {
    private val months = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )

    private fun g2j(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gdm[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) { jm = 1 + days / 31; jd = 1 + days % 31 }
        else { jm = 7 + (days - 186) / 30; jd = 1 + (days - 186) % 30 }
        return Triple(jy, jm, jd)
    }

    private fun parts(ms: Long): Triple<Int, Int, Int> {
        val c = Calendar.getInstance().apply { timeInMillis = ms }
        return g2j(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun date(ms: Long): String {
        val (y, m, d) = parts(ms)
        return String.format(Locale.US, "%04d/%02d/%02d", y, m, d).fa()
    }

    fun time(ms: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(ms)).fa()

    fun dateTime(ms: Long): String = date(ms) + "  " + time(ms)

    fun sameDay(a: Long, b: Long): Boolean {
        val x = Calendar.getInstance().apply { timeInMillis = a }
        val y = Calendar.getInstance().apply { timeInMillis = b }
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
    }

    fun listTime(ms: Long): String {
        val now = System.currentTimeMillis()
        if (sameDay(ms, now)) return time(ms)
        if (sameDay(ms, now - 86_400_000L)) return "دیروز"
        val (_, m, d) = parts(ms)
        return String.format(Locale.US, "%02d/%02d", m, d).fa()
    }

    fun dayLabel(ms: Long): String {
        val now = System.currentTimeMillis()
        if (sameDay(ms, now)) return "امروز"
        if (sameDay(ms, now - 86_400_000L)) return "دیروز"
        val (y, m, d) = parts(ms)
        val cur = parts(now).first
        return if (y == cur) "$d ${months[m - 1]}".fa() else "$d ${months[m - 1]} $y".fa()
    }
}

private val avatarColors = listOf(
    Color(0xFF1D5C6B), Color(0xFF7A4E9C), Color(0xFFB4533C),
    Color(0xFF3F7D4E), Color(0xFF9A6B14), Color(0xFF3B5BA5), Color(0xFF8C3F5C)
)

@Composable
fun Avatar(label: String, size: Dp = 46.dp) {
    val bg = avatarColors[abs(label.hashCode()) % avatarColors.size]
    val letter = label.firstOrNull { it.isLetter() }?.uppercase()
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        if (letter == null) Icon(Icons.Filled.Person, null, tint = Color.White, modifier = Modifier.size(size * 0.55f))
        else Text(letter, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp)
    }
}

@Composable
fun EmptyState(title: String, hint: String? = null, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(48.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (hint != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                hint, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

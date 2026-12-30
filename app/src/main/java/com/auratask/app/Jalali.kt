package com.auratask.app

import java.util.Calendar
import java.util.TimeZone

object Jalali {
    data class JDate(val year: Int, val month: Int, val day: Int)
    data class JalCal(val leap: Int, val gy: Int, val march: Int)

    private val breaks = intArrayOf(
        -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210,
        1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178,
    )

    val monthNames = arrayOf(
        "",
        "فروردین", "اردیبهشت", "خرداد",
        "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر",
        "دی", "بهمن", "اسفند",
    )

    val weekDaysFa = arrayOf(
        "", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنج‌شنبه", "جمعه", "شنبه",
    )

    private fun div(a: Int, b: Int): Int = (a / b)
    private fun mod(a: Int, b: Int): Int = a - (a / b) * b

    fun jalCal(jy: Int): JalCal {
        val bl = breaks.size
        val gy = jy + 621
        var leapJ = -14
        var jp = breaks[0]
        var jm: Int
        var jump = 0
        for (i in 1 until bl) {
            jm = breaks[i]
            jump = jm - jp
            if (jy < jm) break
            leapJ = leapJ + div(jump, 33) * 8 + div(mod(jump, 33), 4)
            jp = jm
        }
        var n = jy - jp
        leapJ = leapJ + div(n, 33) * 8 + div(mod(n, 33) + 3, 4)
        if (mod(jump, 33) == 4 && jump - n == 4) leapJ += 1
        val leapG = div(gy, 4) - div((div(gy, 100) + 1) * 3, 4) - 150
        val march = 20 + leapJ - leapG
        if (jump - n < 6) n = n - jump + div(jump + 4, 33) * 33
        var leap = mod(mod(n + 1, 33) - 1, 4)
        if (leap == -1) leap = 4
        return JalCal(leap, gy, march)
    }

    fun g2d(gy: Int, gm: Int, gd: Int): Int {
        var d = div((gy + div(gm - 8, 6) + 100100) * 1461, 4) +
            div(153 * mod(gm + 9, 12) + 2, 5) + gd - 34840408
        d = d - div(div(gy + 100100 + div(gm - 8, 6), 100) * 3, 4) + 752
        return d
    }

    fun d2g(jdn: Int): Triple<Int, Int, Int> {
        var j = 4 * jdn + 139361631
        j = j + div(div(4 * jdn + 183187720, 146097) * 3, 4) * 4 - 3908
        val i = div(mod(j, 1461), 4) * 5 + 308
        val gd = div(mod(i, 153), 5) + 1
        val gm = mod(div(i, 153), 12) + 1
        val gy = div(j, 1461) - 100100 + div(8 - gm, 6)
        return Triple(gy, gm, gd)
    }

    fun j2d(jy: Int, jm: Int, jd: Int): Int {
        val r = jalCal(jy)
        return g2d(r.gy, 3, r.march) + (jm - 1) * 31 - div(jm, 7) * (jm - 7) + jd - 1
    }

    fun d2j(jdn: Int): JDate {
        val gy = d2g(jdn).first
        var jy = gy - 621
        val r = jalCal(jy)
        val jdn1f = g2d(gy, 3, r.march)
        var k = jdn - jdn1f
        val jm: Int
        val jd: Int
        if (k >= 0) {
            if (k <= 185) {
                jm = 1 + div(k, 31)
                jd = mod(k, 31) + 1
                return JDate(jy, jm, jd)
            } else {
                k -= 186
            }
        } else {
            jy -= 1
            k += 179
            if (r.leap == 1) k += 1
        }
        jm = 7 + div(k, 30)
        jd = mod(k, 30) + 1
        return JDate(jy, jm, jd)
    }

    fun fromGregorian(gy: Int, gm: Int, gd: Int): JDate = d2j(g2d(gy, gm, gd))

    fun toGregorian(jy: Int, jm: Int, jd: Int): Triple<Int, Int, Int> = d2g(j2d(jy, jm, jd))

    fun fromMillis(millis: Long, tz: TimeZone = TimeZone.getDefault()): JDate {
        val c = Calendar.getInstance(tz).apply { timeInMillis = millis }
        return fromGregorian(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun formatFullFa(millis: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val c = Calendar.getInstance(tz).apply { timeInMillis = millis }
        val jd = fromGregorian(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        val wd = weekDaysFa[c.get(Calendar.DAY_OF_WEEK)]
        return "$wd، ${faNum(jd.day)} ${monthNames[jd.month]}"
    }
}

private val faDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

fun faNum(value: Any): String {
    val s = value.toString()
    val sb = StringBuilder(s.length)
    for (ch in s) {
        if (ch in '0'..'9') sb.append(faDigits[ch - '0']) else sb.append(ch)
    }
    return sb.toString()
}

fun num(value: Any, isPersian: Boolean): String = if (isPersian) faNum(value) else value.toString()

fun startOfDay(millis: Long, tz: TimeZone = TimeZone.getDefault()): Long {
    val c = Calendar.getInstance(tz).apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return c.timeInMillis
}

fun addDays(millis: Long, days: Int, tz: TimeZone = TimeZone.getDefault()): Long {
    val c = Calendar.getInstance(tz).apply {
        timeInMillis = millis
        add(Calendar.DAY_OF_MONTH, days)
    }
    return c.timeInMillis
}

fun isSameDay(a: Long, b: Long, tz: TimeZone = TimeZone.getDefault()): Boolean =
    startOfDay(a, tz) == startOfDay(b, tz)

fun formatTime(millis: Long, isPersian: Boolean, tz: TimeZone = TimeZone.getDefault()): String {
    val c = Calendar.getInstance(tz).apply { timeInMillis = millis }
    val hh = c.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
    val mm = c.get(Calendar.MINUTE).toString().padStart(2, '0')
    return num("$hh:$mm", isPersian)
}

fun formatDue(millis: Long, isPersian: Boolean, now: Long = System.currentTimeMillis(), tz: TimeZone = TimeZone.getDefault()): String {
    if (millis <= 0L) return ""
    val time = formatTime(millis, isPersian, tz)
    val datePart = when {
        isSameDay(millis, now, tz) -> if (isPersian) "امروز" else "Today"
        isSameDay(millis, addDays(now, 1, tz), tz) -> if (isPersian) "فردا" else "Tomorrow"
        isSameDay(millis, addDays(now, -1, tz), tz) -> if (isPersian) "دیروز" else "Yesterday"
        isPersian -> {
            val jd = Jalali.fromMillis(millis, tz)
            "${faNum(jd.day)} ${Jalali.monthNames[jd.month]}"
        }
        else -> {
            val c = Calendar.getInstance(tz).apply { timeInMillis = millis }
            val months = arrayOf("", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
            "${months[c.get(Calendar.MONTH) + 1]} ${c.get(Calendar.DAY_OF_MONTH)}"
        }
    }
    return "$datePart • $time"
}

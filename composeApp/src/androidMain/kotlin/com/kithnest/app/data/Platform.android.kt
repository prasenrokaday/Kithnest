package com.kithnest.app.data

import java.time.LocalDate
import java.time.MonthDay
import java.time.temporal.ChronoUnit

actual fun todayIso(): String = LocalDate.now().toString()

actual fun nowMillis(): Long = System.currentTimeMillis()

actual fun daysUntilNext(storedDate: String): Int {
    if (!DateText.isValid(storedDate)) return Int.MAX_VALUE
    val month = storedDate.takeLast(5).take(2).toInt()
    val day = storedDate.takeLast(2).toInt()
    val today = LocalDate.now()
    val md = runCatching { MonthDay.of(month, day) }.getOrElse { return Int.MAX_VALUE }
    // 29 Feb falls on 28 Feb in non-leap years.
    var next = md.atYear(today.year)
    if (next.isBefore(today)) next = md.atYear(today.year + 1)
    return ChronoUnit.DAYS.between(today, next).toInt()
}

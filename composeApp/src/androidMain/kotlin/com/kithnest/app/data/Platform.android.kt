package com.kithnest.app.data

import androidx.compose.ui.graphics.asImageBitmap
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

actual fun daysSince(isoDate: String): Int =
    runCatching { ChronoUnit.DAYS.between(LocalDate.parse(isoDate), LocalDate.now()).toInt() }.getOrDefault(0)

actual fun daysSinceMillis(epochMillis: Long): Int =
    ((System.currentTimeMillis() - epochMillis) / 86_400_000L).toInt()

actual fun decodeImage(bytes: ByteArray): androidx.compose.ui.graphics.ImageBitmap? =
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()

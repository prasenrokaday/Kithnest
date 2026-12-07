package com.kithnest.app.data

/** Today's date as "YYYY-MM-DD". */
expect fun todayIso(): String

/** Days from today until the next time this month/day comes round (0 = today). */
expect fun daysUntilNext(storedDate: String): Int

expect fun nowMillis(): Long

/** Whole days from a "YYYY-MM-DD" date until today. */
expect fun daysSince(isoDate: String): Int

expect fun daysSinceMillis(epochMillis: Long): Int

/** Turns stored JPEG bytes into something Compose can draw. */
expect fun decodeImage(bytes: ByteArray): androidx.compose.ui.graphics.ImageBitmap?

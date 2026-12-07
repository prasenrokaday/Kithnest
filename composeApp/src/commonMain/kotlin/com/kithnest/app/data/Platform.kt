package com.kithnest.app.data

/** Today's date as "YYYY-MM-DD". */
expect fun todayIso(): String

/** Days from today until the next time this month/day comes round (0 = today). */
expect fun daysUntilNext(storedDate: String): Int

expect fun nowMillis(): Long

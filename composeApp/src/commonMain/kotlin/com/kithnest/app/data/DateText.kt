package com.kithnest.app.data

/**
 * Dates are stored as text: "YYYY-MM-DD", or "--MM-DD" when the year is unknown
 * (people often tell you their birthday but not the year).
 */
object DateText {
    private val full = Regex("""^\d{4}-\d{2}-\d{2}$""")
    private val noYear = Regex("""^--\d{2}-\d{2}$""")
    private val shortInput = Regex("""^\d{1,2}-\d{1,2}$""")

    /** Accepts "1998-04-21", "04-21" or "4-21" and turns them into stored form. */
    fun normalize(input: String): String {
        val s = input.trim()
        return when {
            full.matches(s) || noYear.matches(s) -> s
            shortInput.matches(s) -> {
                val (m, d) = s.split("-")
                "--${m.padStart(2, '0')}-${d.padStart(2, '0')}"
            }
            else -> s
        }
    }

    fun isValid(stored: String): Boolean {
        if (!full.matches(stored) && !noYear.matches(stored)) return false
        val m = stored.takeLast(5).take(2).toInt()
        val d = stored.takeLast(2).toInt()
        return m in 1..12 && d in 1..31
    }

    private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    /** "1998-04-21" -> "21 Apr 1998", "--04-21" -> "21 Apr". */
    fun pretty(stored: String): String {
        if (!isValid(stored)) return stored
        val m = stored.takeLast(5).take(2).toInt()
        val d = stored.takeLast(2).toInt()
        val year = if (stored.startsWith("--")) "" else " " + stored.take(4)
        return "$d ${months[m - 1]}$year"
    }
}

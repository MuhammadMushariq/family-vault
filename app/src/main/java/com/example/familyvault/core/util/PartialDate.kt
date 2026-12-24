package com.example.familyvault.core.util

import java.time.LocalDate
import java.time.YearMonth

/**
 * Families often know only the year someone was born. We store "1942", "1942-08" or "1942-08-14".
 * Users can type "1942", "08/1942" or "14/08/1942" (also with - or . separators), or "1942-08-14".
 */
object PartialDate {
    private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    sealed interface Parsed {
        data class Ok(val value: String?) : Parsed // null = left blank
        data class Invalid(val message: String) : Parsed
    }

    fun parse(input: String): Parsed {
        val text = input.trim()
        if (text.isEmpty()) return Parsed.Ok(null)
        val parts = text.split('/', '-', '.', ' ').filter { it.isNotBlank() }
        if (parts.any { p -> p.any { !it.isDigit() } }) return invalid()
        val nums = parts.map { it.toInt() }
        val (year, month, day) = when {
            parts.size == 1 && parts[0].length == 4 -> Triple(nums[0], null, null)
            parts.size == 2 && parts[1].length == 4 -> Triple(nums[1], nums[0], null)          // MM/YYYY
            parts.size == 2 && parts[0].length == 4 -> Triple(nums[0], nums[1], null)          // YYYY-MM
            parts.size == 3 && parts[0].length == 4 -> Triple(nums[0], nums[1], nums[2])      // YYYY-MM-DD
            parts.size == 3 && parts[2].length == 4 -> Triple(nums[2], nums[1], nums[0])      // DD/MM/YYYY
            else -> return invalid()
        }
        if (year < 1000) return invalid()
        if (year > LocalDate.now().year) return Parsed.Invalid("This date is in the future.")
        if (month != null && month !in 1..12) return Parsed.Invalid("The month should be between 1 and 12.")
        if (day != null) {
            val valid = runCatching { LocalDate.of(year, month!!, day) }.getOrNull()
                ?: return Parsed.Invalid("That day doesn't exist in that month.")
            if (valid.isAfter(LocalDate.now())) return Parsed.Invalid("This date is in the future.")
        }
        val value = buildString {
            append("%04d".format(year))
            if (month != null) append("-%02d".format(month))
            if (day != null) append("-%02d".format(day))
        }
        return Parsed.Ok(value)
    }

    private fun invalid() = Parsed.Invalid("Type a year like 1942, or a date like 14/08/1942.")

    /** "1942" -> "1942", "1942-08" -> "Aug 1942", "1942-08-14" -> "14 Aug 1942". */
    fun display(value: String?): String? {
        if (value.isNullOrBlank()) return null
        val p = value.split('-')
        return when (p.size) {
            1 -> p[0]
            2 -> "${months.getOrNull(p[1].toInt() - 1) ?: p[1]} ${p[0]}"
            else -> "${p[2].toInt()} ${months.getOrNull(p[1].toInt() - 1) ?: p[1]} ${p[0]}"
        }
    }

    /** Turns a stored value back into what the user would type, for editing. */
    fun toInput(value: String?): String {
        if (value.isNullOrBlank()) return ""
        val p = value.split('-')
        return when (p.size) {
            1 -> p[0]
            2 -> "${p[1]}/${p[0]}"
            else -> "${p[2]}/${p[1]}/${p[0]}"
        }
    }

    fun year(value: String?): Int? = value?.take(4)?.toIntOrNull()

    /** "1935 – 2018", "Born 1942 (Age 82)", "In memory" or null. */
    fun lifeSpan(birth: String?, death: String?, deceased: Boolean): String? {
        val b = year(birth)
        val d = year(death)
        return when {
            deceased && b != null && d != null -> "$b – $d"
            deceased && b != null -> "Born $b"
            deceased && d != null -> "Passed $d"
            b != null -> {
                val age = ageFrom(birth!!)
                if (age != null) "Born $b (Age $age)" else "Born $b"
            }
            else -> null
        }
    }

    private fun ageFrom(birth: String): Int? {
        val p = birth.split('-').map { it.toInt() }
        val today = LocalDate.now()
        return when (p.size) {
            3 -> java.time.Period.between(LocalDate.of(p[0], p[1], p[2]), today).years
            2 -> java.time.Period.between(YearMonth.of(p[0], p[1]).atDay(1), today).years
            else -> today.year - p[0] // approximate when only the year is known
        }.takeIf { it in 0..130 }
    }
}

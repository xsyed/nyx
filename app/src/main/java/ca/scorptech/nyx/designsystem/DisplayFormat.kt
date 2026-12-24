package ca.scorptech.nyx.designsystem

import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

internal class DisplayFormat(private val locale: Locale) {
    private val month = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    private val day = DateTimeFormatter.ofPattern("MMM d", locale)
    private val weekday = DateTimeFormatter.ofPattern("EEEE · MMM d", locale)

    fun month(key: String) = YearMonth.parse(key).format(month)
    fun day(key: String) = LocalDate.parse(key).format(day)
    fun heading(key: String) = LocalDate.parse(key).format(weekday)

    fun money(amount: Long, cents: Boolean = false): String {
        val currency = NumberFormat.getCurrencyInstance(locale)
        if (!cents && amount % 100 == 0L) currency.minimumFractionDigits = 0
        return currency.format(BigDecimal.valueOf(amount, 2))
    }
}

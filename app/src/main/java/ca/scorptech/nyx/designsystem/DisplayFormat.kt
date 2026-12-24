package ca.scorptech.nyx.designsystem

import ca.scorptech.nyx.month.Budgets
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.text.FieldPosition
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale

internal class DisplayFormat(private val locale: Locale) {
    private val month = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    private val day = DateTimeFormatter.ofPattern("MMM d", locale)
    private val weekday = DateTimeFormatter.ofPattern("EEEE · MMM d", locale)

    fun month(key: String) = YearMonth.parse(key).format(month)
    fun monthName(key: String) = YearMonth.parse(key).month.getDisplayName(java.time.format.TextStyle.FULL, locale)
    fun day(key: String) = LocalDate.parse(key).format(day)
    fun heading(key: String) = LocalDate.parse(key).format(weekday)

    private val currency = try {
        Currency.getInstance(locale)?.takeUnless { it.currencyCode == "XXX" }
    } catch (_: IllegalArgumentException) {
        null
    }

    fun remaining(value: Long) = if (value < 0) money(-value) + " over" else money(value) + " left"

    fun budgetUsage(budget: Budgets): String {
        if (budget.allocated <= 0) return "No category budgets"
        val percent = NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 1 }
        return percent.format(budget.covered.toDouble() / budget.allocated) + " used"
    }

    // Divide signed hundredths before formatting to truncate toward zero, even for large totals.
    private fun showFraction(amount: Long) = amount != 0L && amount in -99L..99L

    fun money(amount: Long): String =
        if (showFraction(amount)) exactMoney(amount) else whole.format(amount / 100)

    fun exactMoney(amount: Long): String = fractional.format(BigDecimal.valueOf(amount, 2))

    // DisplayFormat belongs to the screen. Reuse its locale formatters as rows enter the viewport.
    private fun moneyFormat(digits: Int): NumberFormat {
        val format = if (currency == null) NumberFormat.getNumberInstance(locale)
            else NumberFormat.getCurrencyInstance(locale)
        return format.apply {
            maximumFractionDigits = digits
            minimumFractionDigits = digits
        }
    }

    private val whole = moneyFormat(0)
    private val fractional = moneyFormat(2)

    fun formattedMoney(amount: Long): FormattedMoney {
        if (!showFraction(amount)) return FormattedMoney(money(amount), null)
        val fraction = FieldPosition(NumberFormat.FRACTION_FIELD)
        val text = fractional.format(BigDecimal.valueOf(amount, 2), StringBuffer(), fraction).toString()
        val range = if (fraction.endIndex > fraction.beginIndex && fraction.beginIndex > 0) {
            (fraction.beginIndex - 1) until fraction.endIndex
        } else null
        return FormattedMoney(text, range)
    }
}

internal data class FormattedMoney(val text: String, val fraction: IntRange?)

internal class AmountFormat(private val locale: Locale) {
    private val separator = DecimalFormatSymbols.getInstance(locale).decimalSeparator

    fun input(amount: Long): String = NumberFormat.getNumberInstance(locale).apply {
        isGroupingUsed = false
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(BigDecimal.valueOf(amount, 2))

    // Editor input is ungrouped. Never let a permissive number parser consume just a prefix.
    fun parse(raw: String): Long? {
        var value = 0L
        var fractionDigits = -1
        for ((index, character) in raw.withIndex()) {
            if (character == separator && index > 0 && fractionDigits == -1) {
                fractionDigits = 0
                continue
            }
            val digit = character.digitToIntOrNull() ?: return null
            if (fractionDigits >= 0 && ++fractionDigits > 2) return null
            value = value * 10 + digit
            if (value > MAX_AMOUNT) return null
        }
        val hundredths = when (fractionDigits) {
            -1 -> value * 100
            0 -> return null
            1 -> value * 10
            else -> value
        }
        return hundredths.takeIf { it in 1L..MAX_AMOUNT }
    }

    private companion object {
        const val MAX_AMOUNT = 9_999_999_999L
    }
}

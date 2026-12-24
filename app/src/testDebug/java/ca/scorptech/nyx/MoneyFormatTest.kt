package ca.scorptech.nyx

import ca.scorptech.nyx.designsystem.AmountFormat
import ca.scorptech.nyx.designsystem.DisplayFormat
import ca.scorptech.nyx.feature.editor.EditorState
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class MoneyFormatTest {
    @Test
    fun plainLabelsMatchHeadlineAcrossLocalesAndAmounts() {
        for (locale in listOf(Locale.US, Locale.JAPAN, Locale.GERMANY, Locale.ENGLISH)) {
            val format = DisplayFormat(locale)
            for (amount in listOf(Long.MIN_VALUE, -5010L, 0L, 1L, 5000L, Long.MAX_VALUE)) {
                assertEquals(format.formattedMoney(amount).text, format.money(amount))
            }
        }
    }

    @Test
    fun truncateTowardZeroExceptBelowOneUnit() {
        val us = DisplayFormat(Locale.US)
        for ((amount, label) in mapOf(
            Long.MIN_VALUE to "-$92,233,720,368,547,758", -123499L to "-$1,234",
            -199L to "-$1", -100L to "-$1", -99L to "-$0.99", -1L to "-$0.01",
            0L to "$0", 1L to "$0.01", 10L to "$0.10", 99L to "$0.99",
            100L to "$1", 199L to "$1", 123499L to "$1,234",
            Long.MAX_VALUE to "$92,233,720,368,547,758",
        )) {
            assertEquals(label, us.money(amount))
            val headline = us.formattedMoney(amount)
            assertEquals(label, headline.text)
            assertEquals(label.contains('.'), headline.fraction != null)
        }
        val german = DisplayFormat(Locale.GERMANY)
        assertEquals("-1.234 €", german.money(-123499).replace('\u00a0', ' '))
        assertTrue(DisplayFormat(Locale.JAPAN).money(50).endsWith("0.50"))
        assertEquals("50", DisplayFormat(Locale.ENGLISH).money(5099))
    }

    @Test
    fun localeSwitchPreservesHundredths() {
        val source = checkNotNull(javaClass.getResourceAsStream("/" + Fixture.ASSET))
            .bufferedReader().use { it.readText() }
        val month = Fixture.load(null, source).month
        val editor = EditorState()
        val previous = Locale.getDefault(Locale.Category.FORMAT)
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.US)
            editor.open(month, 12001L)
            editor.editAmount("50.20")
            fun amount() = checkNotNull(editor.draft.value?.edited).amount

            assertEquals("$50.20", DisplayFormat(Locale.US).exactMoney(amount()))
            Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY)
            val format = DisplayFormat(Locale.getDefault(Locale.Category.FORMAT))
            assertEquals("50,20 €", format.exactMoney(amount()).replace('\u00a0', ' '))
            val german = format.formattedMoney(20)
            assertEquals("0,20 €", german.text.replace('\u00a0', ' '))
            assertEquals(",20", german.text.substring(checkNotNull(german.fraction)))
            Locale.setDefault(Locale.Category.FORMAT, Locale.JAPAN)
            val japan = DisplayFormat(Locale.getDefault(Locale.Category.FORMAT))
            assertTrue(japan.exactMoney(amount()).endsWith("50.20"))
            assertTrue(japan.money(5000).endsWith("50"))
            assertNull(japan.formattedMoney(5000).fraction)
            assertEquals("50.20", DisplayFormat(Locale.ENGLISH).exactMoney(amount()))
            assertEquals("50.20", editor.draft.value?.rawAmount)
            assertEquals(Locale.US, editor.draft.value?.amountLocale)
            editor.editAmount("50,20")
            assertNull(editor.draft.value?.edited)
            editor.editAmount("50.2")
            assertEquals(5020L, amount())

            editor.clear()
            Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY)
            editor.open(month, 12001L)
            assertEquals("45,20", editor.draft.value?.rawAmount)
            Locale.setDefault(Locale.Category.FORMAT, Locale.US)
            editor.editAmount("50,20")
            assertEquals("$50.20", DisplayFormat(Locale.US).exactMoney(amount()))
            assertEquals(5020L, amount())
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, previous)
        }
    }

    @Test
    fun signedTotalsKeepGroupingAndExactPrecision() {
        val us = DisplayFormat(Locale.US)
        assertEquals("-$1,234.56", us.exactMoney(-123456))
        assertEquals("-$92,233,720,368,547,758.08", us.exactMoney(Long.MIN_VALUE))
        assertEquals("-1.234,56 €", DisplayFormat(Locale.GERMANY).exactMoney(-123456).replace('\u00a0', ' '))
    }

    @Test
    fun editorRequiresExactPositiveLocalMagnitude() {
        val us = AmountFormat(Locale.US)
        assertEquals(1L, us.parse("0.01"))
        assertEquals(100L, us.parse("1"))
        assertEquals(9_999_999_999L, us.parse("99999999.99"))
        assertEquals(5020L, AmountFormat(Locale.GERMANY).parse("50,2"))
        assertNull(AmountFormat(Locale.GERMANY).parse("50.20"))
        listOf(
            "", "0", "0.00", "-1", "+1", " 1", "1 ", "1.", ".1", "1.2.3", "1.000",
            "1,000", "50,20", "1e3", "$1", "1x", "100000000", "99999999999999999999999",
        ).forEach { assertNull(it, us.parse(it)) }
    }
}

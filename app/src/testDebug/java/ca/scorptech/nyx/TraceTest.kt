package ca.scorptech.nyx

import androidx.compose.ui.geometry.Offset
import ca.scorptech.nyx.feature.balance.tracePoints
import ca.scorptech.nyx.month.Day
import org.junit.Assert.assertEquals
import org.junit.Test

class TraceTest {
    @Test
    fun traceGeometryPreservesExtrema() {
        fun plot(vararg values: Long) = tracePoints(
            values.mapIndexed { i, value -> Day("2026-12-0${i + 1}", value) },
            width = 220f, height = 120f, pad = 10f,
        )
        assertEquals(listOf(Offset(110f, 60f)), plot(45500))
        assertEquals(listOf(Offset(10f, 60f), Offset(110f, 60f), Offset(210f, 60f)), plot(-8, -8, -8))
        val crossing = plot(-100, 300, 0, -100, 100)
        assertEquals(listOf(10f, 60f, 110f, 160f, 210f), crossing.map { it.x })
        assertEquals(listOf(110f, 10f, 85f, 110f, 60f), crossing.map { it.y })
    }
}

package ca.scorptech.nyx

import ca.scorptech.nyx.feature.insights.*
import ca.scorptech.nyx.month.*
import org.junit.Assert.*
import org.junit.Test

class InsightsTest {
    @Test
    fun selectionSurvivesZeroSpend() {
        val travel = Category(25, "Travel")
        val housing = Category(19, "Housing")
        val state = InsightsState()
        val december = Spending(130500, listOf(Bucket(travel, 20500), Bucket(housing, 110000)))
        state.accept(december)
        assertEquals(housing, december.focus(state.choice)?.category)
        val tie = Spending(300, listOf(Bucket(travel, 100), Bucket(housing, 100), Bucket(housing.copy(id = 3), 100)))
        state.accept(tie)
        assertEquals(3L, tie.focus(state.choice)?.key)
        state.choose(travel.id)
        val art = state.world(travel.id)
        val november = Spending(500, listOf(Bucket(housing, 500)), listOf(housing, travel.copy(name = "Trips")))
        state.accept(november)
        val selected = requireNotNull(november.focus(state.choice))
        assertEquals("Trips", selected.label)
        assertEquals(art, state.world(selected.key))
        assertNotEquals(art.study, state.world(housing.id).study)
        assertEquals("0%", november.share(selected.amount))
        val gap = Spending(0, emptyList(), december.categories)
        state.accept(gap)
        assertEquals(Bucket(travel, 0), gap.focus(state.choice))
        assertNull(gap.share(0))
        assertNull(gap.focus(null))
        val deleted = tie.copy(buckets = tie.buckets.drop(1), categories = tie.categories.drop(1), total = 200)
        state.accept(deleted)
        assertNull(state.choice)
        assertEquals(3L, deleted.focus(state.choice)?.key)
        state.accept(december)
        assertEquals(housing, december.focus(state.choice)?.category)
        val unknown = Spending(100, listOf(Bucket(null, 100)))
        assertEquals("Uncategorized", unknown.focus(null)?.label)
        state.choose(travel.id)
        state.clear()
        assertNull(state.choice)
    }
}

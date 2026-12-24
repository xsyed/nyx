package ca.scorptech.nyx

import ca.scorptech.nyx.feature.insights.*
import ca.scorptech.nyx.month.*
import org.junit.Assert.*
import org.junit.Test

class InsightsTest {
    @Test
    fun preparedPickerBelongsToOneSnapshotAndClearsWithSession() {
        val state = InsightsState()
        val housing = Category(19, "Housing")
        val spending = Spending(300, listOf(Bucket(housing, 300)))
        state.accept(spending)
        val prepared = state.pickerFor(spending).options(false)
        assertSame(prepared, state.pickerFor(spending).options(false))
        assertEquals(listOf(19L, 0L), state.pickerFor(spending).options(true).map { it.key })
        assertEquals(listOf(19L), prepared.map { it.key })

        val updated = Spending(0, emptyList(), listOf(housing))
        state.registerArtwork(updated)
        val current = state.pickerFor(updated).options(false)
        assertEquals(0L, current.single().amount)
        assertNotSame(prepared, state.pickerFor(spending).options(false))
        state.clear()
        assertNotSame(current, state.pickerFor(updated).options(false))
    }

    @Test
    fun rankedPickerIncludesCustomCategoriesAndKeepsZeroChoices() {
        val custom = Category(876, "Workshop")
        val zero = Category(50, "Zero")
        val a = Category(3, "Art")
        val b = Category(2, "Art")
        val spending = Spending(115, listOf(Bucket(a, 20), Bucket(null, 25), Bucket(custom, 50), Bucket(b, 20)),
            listOf(zero, a, custom, b))
        val rows = spending.rankedOptions(false)
        assertEquals(listOf(876L, 0L, 2L, 3L, 50L), rows.map { it.key })
        assertEquals(0, rows.focusIndex(null))
        assertEquals(4, rows.focusIndex(zero.id))
        val empty = Spending(0, emptyList(), listOf(custom))
        assertEquals(listOf(876L), empty.rankedOptions(false).map { it.key })
        assertEquals(0L, empty.focus(0L)?.key)
        assertNull(empty.focus(null))
    }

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
        assertEquals(0L, selected.amount)
        val gap = Spending(0, emptyList(), december.categories)
        state.accept(gap)
        assertEquals(Bucket(travel, 0), gap.focus(state.choice))
        assertTrue(gap.rankedOptions(false).all { it.amount == 0L })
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

    @Test
    fun spendingUsesAssignedRowsOnly() {
        val source = checkNotNull(javaClass.getResourceAsStream("/" + Fixture.ASSET))
            .bufferedReader().use { it.readText() }
        val month = Fixture.load("split", source).month
        val flight = month.spendingEntries(25L).single()
        assertEquals("Flight to Lisbon", flight.description)
        val later = flight.copy(id = 50, date = "2027-01-01")
        val earlier = flight.copy(id = 51, date = "2026-11-30")
        val unknown = flight.copy(id = 52, category = null)
        val mixed = month.copy(entries = listOf(
            earlier, flight, later, unknown,
            flight.copy(id = 53, direction = "income"),
            flight.copy(id = 54, direction = "unassigned"),
            flight.copy(id = 55, assignedPeriod = "2027-01"),
            unknown.copy(id = 56, direction = "income"),
            flight.copy(id = 57, category = Category(99, "Travel")),
        ))
        assertEquals(listOf(later, flight, earlier), mixed.spendingEntries(25))
        assertEquals(listOf(unknown), mixed.spendingEntries(0))
        assertTrue(mixed.spendingEntries(19).isEmpty())
        assertEquals(listOf("Housing", "Food", "Transport", "Travel"),
            month.spending.buckets.sortedWith(spendingRank).take(4).map { it.label })
        assertEquals(Bucket(null, 0), Spending(0, emptyList()).focus(0L))
    }
}

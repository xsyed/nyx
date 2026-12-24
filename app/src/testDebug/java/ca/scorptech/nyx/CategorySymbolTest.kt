package ca.scorptech.nyx

import ca.scorptech.nyx.designsystem.CategorySymbol
import ca.scorptech.nyx.designsystem.categorySymbol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategorySymbolTest {
    @Test fun familiarAndCustomCategoriesUseBundledIcons() {
        val expected = mapOf(
            "Housing" to CategorySymbol.Housing,
            "Travel" to CategorySymbol.Travel,
            "Food" to CategorySymbol.Food,
            "Transport" to CategorySymbol.Transport,
            "Dining out" to CategorySymbol.Dining,
            "Personal care" to CategorySymbol.PersonalCare,
            "Other" to CategorySymbol.Other,
            "Unassigned" to CategorySymbol.Unassigned,
            "Salary" to CategorySymbol.Income,
            "Emergency savings" to CategorySymbol.Savings,
            "Art supplies" to CategorySymbol.Hobbies,
            "🛒 GROCERIES & supermarkets" to CategorySymbol.Groceries,
            "  Cafés / Tea " to CategorySymbol.Coffee,
            "Home Wi-Fi" to CategorySymbol.Internet,
            "self_care" to CategorySymbol.PersonalCare,
            "Public transportation" to CategorySymbol.Transport,
        )
        for ((label, symbol) in expected) assertEquals(label, symbol, categorySymbol(label))
    }

    @Test fun specificMatchesWinOverBroadKeywords() {
        assertEquals(CategorySymbol.Insurance, categorySymbol("Car insurance"))
        assertEquals(CategorySymbol.Pets, categorySymbol("Pet food"))
        assertEquals(CategorySymbol.Repairs, categorySymbol("Home repairs"))
        assertEquals(CategorySymbol.Dining, categorySymbol("Uber Eats / Food"))
        assertEquals(CategorySymbol.Heating, categorySymbol("Natural Gas"))
        assertEquals(CategorySymbol.Fuel, categorySymbol("Car gas"))
    }

    @Test fun unmatchedAndPartialWordsLeaveTheFallbackIntact() {
        // Avoid matching "rent", "car", "bar" and "art" inside unrelated names.
        for (label in listOf("Current", "Carpets", "Barn", "Quarterly", "Nebula", "Uncategorized", " ")) {
            assertNull(label, categorySymbol(label))
        }
    }
}

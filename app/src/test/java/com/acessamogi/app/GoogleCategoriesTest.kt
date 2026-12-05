package com.acessamogi.app

import com.acessamogi.app.data.places.GoogleCategories
import com.acessamogi.app.model.*
import org.junit.Assert.*
import org.junit.Test

class GoogleCategoriesTest {
    private fun place(types: Set<String>, category: String="shopping", google: Boolean=true)=Establishment(
        "fixture","Local","$category","Categoria","","","",0,0,false,emptyMap(),MapPosition(0,0),"","","","",
        remote=true,googlePlaceId=if(google) "fixture" else null,googleTypes=types)

    @Test fun pharmacyTakesPriorityOverGenericStoreRegardlessOfTypeOrder() {
        assertEquals("pharmacy",GoogleCategories.category(listOf("store","health","pharmacy")))
        assertEquals("pharmacy",GoogleCategories.category(listOf("pharmacy","store")))
    }
    @Test fun bankTakesPriorityOverStore() {
        assertEquals("bank",GoogleCategories.category(listOf("store","bank","finance")))
    }
    @Test fun atmBelongsToBankCategory() {
        assertEquals("bank",GoogleCategories.category(listOf("atm","finance")))
        assertTrue(GoogleCategories.matches("bank",setOf("atm")))
    }
    @Test fun categoryQueriesHaveSpecificSupportedGoogleTypes() {
        assertEquals(listOf("pharmacy"),GoogleCategories.types["pharmacy"])
        assertEquals(listOf("bank","atm"),GoogleCategories.types["bank"])
        assertNull(GoogleCategories.types["all"])
    }
    @Test fun localFilterKeepsSecondaryPharmacyTypeEvenWithDifferentDisplayCategory() {
        assertTrue(GoogleCategories.matches("pharmacy",place(setOf("store","pharmacy"))))
    }
    @Test fun localFilterKeepsBankAndAtmSecondaryTypes() {
        assertTrue(GoogleCategories.matches("bank",place(setOf("store","bank"))))
        assertTrue(GoogleCategories.matches("bank",place(setOf("atm"))))
    }
    @Test fun unrelatedTypesDoNotMatchBankOrPharmacy() {
        val restaurant=place(setOf("restaurant","food"))
        assertFalse(GoogleCategories.matches("bank",restaurant))
        assertFalse(GoogleCategories.matches("pharmacy",restaurant))
    }
    @Test fun allPreservesUnknownTypesAndPlacesWithoutTypes() {
        assertTrue(GoogleCategories.matches("all",place(setOf("point_of_interest"))))
        assertTrue(GoogleCategories.matches("all",place(emptySet())))
        assertEquals("all",GoogleCategories.category(listOf("point_of_interest")))
    }
    @Test fun remainingCategoriesRetainTheirOriginalMapping() {
        mapOf("restaurant" to "food","cafe" to "food","hospital" to "health","doctor" to "health",
            "supermarket" to "shopping","shopping_mall" to "shopping","store" to "shopping",
            "school" to "education","university" to "education","local_government_office" to "government")
            .forEach { (type,category) -> assertEquals(category,GoogleCategories.category(listOf(type))) }
    }
    @Test fun legacyFixturesStillFilterByTheirOwnCategory() {
        assertTrue(GoogleCategories.matches("shopping",place(emptySet(),google=false)))
        assertFalse(GoogleCategories.matches("bank",place(emptySet(),google=false)))
    }
}

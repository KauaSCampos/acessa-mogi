package com.acessamogi.app

import com.acessamogi.app.ui.main.MainTab
import com.acessamogi.app.ui.main.MainViewModel
import org.junit.Assert.*
import org.junit.Test

class EstablishmentNavigationTest {
    @get:org.junit.Rule val mainDispatcher = MainDispatcherRule()
    @Test fun returningToSearchPreservesQueryCategoryAndAccessibilityFilters() {
        val model = MainViewModel()
        model.selectTab(MainTab.SEARCH)
        model.updateQuery("centro")
        model.toggleSearchCategory("shopping")
        model.toggleFilters()
        model.toggleFilter("ramp")
        val before = model.uiState
        model.openEstablishment("1")
        assertEquals("1", model.detailPlace?.id)
        model.closeEstablishment()
        assertEquals(before, model.uiState)
    }

    @Test fun returningToMapPreservesCategoryAndSelectedMarker() {
        val model = MainViewModel()
        model.selectMapCategory("bank")
        model.selectPin("4")
        val before = model.uiState
        model.openEstablishment("4")
        assertEquals("Banco do Brasil", model.detailPlace?.name)
        model.closeEstablishment()
        assertEquals(before, model.uiState)
    }

    @Test fun changingEstablishmentNeverReusesAnotherPlacesReviews() {
        val model = MainViewModel()
        model.openEstablishment("1")
        assertEquals(listOf("r1", "r2"), model.detailReviews.map { it.id })
        model.openEstablishment("2")
        assertEquals("Hospital das Clínicas", model.detailPlace?.name)
        assertEquals(listOf("r3"), model.detailReviews.map { it.id })
        model.openEstablishment("3")
        assertTrue(model.detailReviews.isEmpty())
        model.closeEstablishment()
        assertNull(model.detailPlace)
        assertTrue(model.detailReviews.isEmpty())
    }

    @Test fun invalidIdDoesNotOpenOrReplaceDetails() {
        val model = MainViewModel()
        model.openEstablishment("missing")
        assertNull(model.detailPlace)
        model.openEstablishment("4")
        model.openEstablishment("missing")
        assertEquals("4", model.detailPlace?.id)
    }

    @Test fun switchingTabsClearsDetailsAndKeepsAllTabsAvailable() {
        val model = MainViewModel()
        MainTab.entries.forEach { tab ->
            model.openEstablishment("1")
            val next = if (model.uiState.tab == tab) MainTab.entries.first { it != tab } else tab
            model.selectTab(next)
            assertEquals(next, model.uiState.tab)
            assertNull(model.detailPlace)
        }
    }
}

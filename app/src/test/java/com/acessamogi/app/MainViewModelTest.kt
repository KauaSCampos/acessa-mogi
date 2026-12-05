package com.acessamogi.app

import com.acessamogi.app.model.ScoreBand
import com.acessamogi.app.ui.main.MainTab
import com.acessamogi.app.ui.main.MainViewModel
import org.junit.Assert.*
import org.junit.Test

class MainViewModelTest {
    @get:org.junit.Rule val mainDispatcher = MainDispatcherRule()
    @Test fun mapCategoryFiltersBothMarkersAndCards() {
        val model = MainViewModel()
        assertEquals(5, model.visibleMapPlaces.size)
        model.selectMapCategory("food")
        assertEquals(listOf("3"), model.visibleMapPlaces.map { it.id })
        model.selectMapCategory("all")
        assertEquals(5, model.visibleMapPlaces.size)
    }

    @Test fun searchMatchesNameAndNeighborhoodIgnoringCase() {
        val model = MainViewModel()
        model.selectTab(MainTab.SEARCH)
        model.updateQuery("BANCO")
        assertEquals(listOf("4"), model.searchResults.map { it.id })
        model.updateQuery("centro")
        assertEquals(listOf("1", "4"), model.searchResults.map { it.id })
        model.updateQuery("local inexistente")
        assertTrue(model.searchResults.isEmpty())
    }

    @Test fun categoryCombinesWithQueryButDoesNotInventTextSearchByCategory() {
        val model = MainViewModel()
        model.selectTab(MainTab.SEARCH)
        model.updateQuery("centro")
        model.toggleSearchCategory("shopping")
        assertEquals(listOf("1"), model.searchResults.map { it.id })
        model.toggleSearchCategory("shopping")
        assertEquals(2, model.searchResults.size)
        model.updateQuery("compras")
        assertTrue(model.searchResults.isEmpty())
    }

    @Test fun accessibilityFiltersRequireAllSelectedFeatures() {
        val model = MainViewModel()
        model.selectTab(MainTab.SEARCH)
        model.updateQuery("centro")
        val original = model.searchResults
        model.toggleFilters()
        model.toggleFilter("libras")
        model.toggleFilter("ramp")
        assertEquals(setOf("libras", "ramp"), model.uiState.selectedFilters)
        assertEquals(original.filter { it.features["libras"] == true && it.features["ramp"] == true }, model.searchResults)
        model.toggleFilter("libras")
        assertEquals(setOf("ramp"), model.uiState.selectedFilters)
        assertEquals(original.filter { it.features["ramp"] == true }, model.searchResults)
    }

    @Test fun switchingTabsResetsScreenStateAsInAppTsx() {
        val model = MainViewModel()
        model.selectMapCategory("bank")
        model.selectPin("4")
        model.selectTab(MainTab.SEARCH)
        model.updateQuery("Banco")
        model.toggleSearchCategory("bank")
        model.toggleFilters()
        model.toggleFilter("ramp")
        model.selectTab(MainTab.MAP)
        assertEquals("all", model.uiState.mapCategory)
        assertNull(model.uiState.selectedPlaceId)
        model.selectTab(MainTab.SEARCH)
        assertEquals("", model.uiState.query)
        assertEquals("all", model.uiState.searchCategory)
        assertFalse(model.uiState.showFilters)
        assertTrue(model.uiState.selectedFilters.isEmpty())
    }

    @Test fun reselectingCurrentTabKeepsItsState() {
        val model = MainViewModel()
        model.selectTab(MainTab.SEARCH)
        model.updateQuery("Mogi")
        model.selectTab(MainTab.SEARCH)
        assertEquals("Mogi", model.uiState.query)
    }

    @Test fun allScoreBandBoundariesMatchMockData() {
        listOf(0 to ScoreBand.NONE, 39 to ScoreBand.NONE, 40 to ScoreBand.LOW,
            59 to ScoreBand.LOW, 60 to ScoreBand.MEDIUM, 79 to ScoreBand.MEDIUM,
            80 to ScoreBand.HIGH, 100 to ScoreBand.HIGH).forEach { (score, band) ->
            assertEquals(band, ScoreBand.forScore(score))
        }
    }

    @Test fun originalProfileTotalsAndContributionsRemainIndependent() {
        val model = MainViewModel()
        assertEquals("João Oliveira", model.profile.name)
        assertEquals(740, model.profile.totalPoints)
        assertEquals(23, model.profile.totalContributions)
        assertEquals(18, model.profile.totalPhotos)
        assertEquals(19, model.profile.verifiedRatings)
        assertEquals(3, model.profile.achievements.size)
        assertEquals(220, model.contributions.sumOf { it.points })
        assertEquals(6, model.contributions.size)
    }
}

package com.acessamogi.app

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.acessamogi.app.ui.main.MainContent
import com.acessamogi.app.ui.main.MainTab
import com.acessamogi.app.ui.main.MainViewModel
import com.acessamogi.app.ui.theme.AcessaMogiTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class EstablishmentDetailNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun searchCanBeEditedWhileFiltersAreOpenAndApplied() {
        val model = MainViewModel()
        model.selectTab(MainTab.SEARCH)
        compose.setContent { AcessaMogiTheme { MainContent(model) {} } }

        val field = compose.onNodeWithContentDescription("Campo de busca")
        field.performTextInput("Banco")
        compose.onNodeWithText("Banco do Brasil").assertIsDisplayed()
        compose.onNodeWithContentDescription("Filtros de acessibilidade").performClick()
        field.performTextReplacement("Centro")
        compose.onNodeWithText("Banco do Brasil").performScrollTo().assertIsDisplayed()

        val ramp = compose.onNodeWithText("Rampa de acesso")
        ramp.performScrollTo().performClick().assertIsSelected()
        field.performTextReplacement("Banco")
        compose.onNodeWithText("Banco do Brasil").performScrollTo().assertIsDisplayed()
        ramp.performScrollTo().performClick().assertIsNotSelected()
        field.assertTextContains("Banco")
        compose.onNodeWithText("Banco do Brasil").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Fachada de Banco do Brasil").assertExists()
    }

    @Test fun searchCardOpensDetailsAndAndroidBackRestoresSearch() {
        val model = MainViewModel()
        model.selectTab(MainTab.SEARCH)
        model.updateQuery("Banco")
        model.toggleFilter("ramp")
        var dispatcher: OnBackPressedDispatcher? = null
        compose.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            AcessaMogiTheme { MainContent(model) {} }
        }
        compose.onNodeWithText("Banco do Brasil").performClick()
        compose.onNodeWithContentDescription("Fachada de Banco do Brasil").assertExists()
        compose.onNodeWithText("Mapa").assertDoesNotExist()
        compose.onNodeWithText("Avaliações da comunidade").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Pedro Costa").assertExists()
        compose.onNodeWithText("Maria Silva").assertDoesNotExist()
        compose.runOnIdle {
            assertNotNull(dispatcher)
            dispatcher!!.onBackPressed()
        }
        compose.onNodeWithContentDescription("Campo de busca").assertTextEquals("Banco")
        compose.onNodeWithText("Mapa").assertExists()
        compose.runOnIdle { assertEquals(setOf("ramp"), model.uiState.selectedFilters) }
    }

    @Test fun mapCardAndToolbarBackPreserveSelectedPlace() {
        val model = MainViewModel()
        model.selectMapCategory("shopping")
        model.selectPin("1")
        val before = model.uiState
        val pending = mutableListOf<String>()
        compose.setContent { AcessaMogiTheme { MainContent(model, onPending = pending::add) } }
        compose.onNodeWithText("Shopping Mogi").performClick()
        compose.onNodeWithText("Avaliar Acessibilidade").performScrollTo().performClick()
        compose.onNodeWithText("Avaliando").assertExists()
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithContentDescription("Adicionar fotos").performClick()
        compose.onNodeWithContentDescription("Adicionar nova foto").assertExists()
        compose.runOnIdle { assertTrue(pending.isEmpty()) }
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.onNodeWithText("Mapa").assertExists()
        compose.runOnIdle { assertEquals(before, model.uiState) }
    }
}

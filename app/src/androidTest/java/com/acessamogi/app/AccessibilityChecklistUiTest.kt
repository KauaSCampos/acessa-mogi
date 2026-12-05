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

class AccessibilityChecklistUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun criterionTogglesScoreAndCompletionAvailability() {
        val model = MainViewModel().apply { openEstablishment("1"); openChecklist() }
        compose.setContent { AcessaMogiTheme { MainContent(model) {} } }
        compose.onNodeWithText("Shopping Mogi").assertExists()
        compose.onNodeWithText("0 de 12 itens marcados").assertExists()
        compose.onNodeWithContentDescription("Concluir avaliação temporária").assertIsNotEnabled()
        compose.onNodeWithText("Rampa de acesso").performClick().assertIsOn()
        compose.onNodeWithText("1 de 12 itens marcados").assertExists()
        compose.onNodeWithText("Enviar Avaliação (8%)").assertExists()
        compose.onNodeWithContentDescription("Concluir avaliação temporária").assertIsEnabled()
        compose.onNodeWithText("Rampa de acesso").performClick().assertIsOff()
        compose.onNodeWithContentDescription("Concluir avaliação temporária").assertIsNotEnabled()
        compose.onNodeWithText("Tecnologia Assistiva").performScrollTo().performClick()
        compose.onNodeWithText("Loop de indução magnética").performScrollTo().performClick().assertIsOn()
        compose.runOnIdle { assertEquals(setOf("induction-loop"), model.checklist?.selectedCriteria) }
    }

    @Test fun androidBackCancelsDraftThenRestoresDetailsAndSearchFilters() {
        val model = MainViewModel().apply {
            selectTab(MainTab.SEARCH); updateQuery("Banco"); toggleFilter("ramp")
            openEstablishment("4")
        }
        var dispatcher: OnBackPressedDispatcher? = null
        compose.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            AcessaMogiTheme { MainContent(model) {} }
        }
        compose.onNodeWithText("Avaliar Acessibilidade").performScrollTo().performClick()
        compose.onNodeWithText("Banco do Brasil").assertExists()
        compose.onNodeWithText("Rampa de acesso").performClick()
        compose.runOnIdle { dispatcher!!.onBackPressed() }
        compose.onNodeWithContentDescription("Fachada de Banco do Brasil").assertExists()
        compose.runOnIdle {
            assertNull(model.checklist)
            assertTrue(model.temporaryAssessments.isEmpty())
            dispatcher!!.onBackPressed()
        }
        compose.onNodeWithContentDescription("Campo de busca").assertTextEquals("Banco")
        compose.runOnIdle { assertEquals(setOf("ramp"), model.uiState.selectedFilters) }
    }

    @Test fun localConfirmationIsHonestAndReturnsAfterPrototypeDelay() {
        val model = MainViewModel().apply { openEstablishment("2"); openChecklist() }
        compose.setContent { AcessaMogiTheme { MainContent(model) {} } }
        compose.onNodeWithText("Rampa de acesso").performClick()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Concluir avaliação temporária").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Avaliação temporária concluída!").assertExists()
        compose.onNodeWithText("Recompensa prevista: +50 pontos ⭐\nNenhum ponto creditado.").assertExists()
        compose.onNodeWithText("Avaliação enviada!").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals("2", model.temporaryAssessments.single().establishmentId)
            assertEquals(0, model.temporaryAssessments.single().creditedPoints)
            assertEquals(740, model.profile.totalPoints)
        }
        compose.mainClock.advanceTimeBy(2300)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithContentDescription("Fachada de Hospital das Clínicas").assertExists()
        compose.runOnIdle { assertNull(model.checklist) }
    }
}

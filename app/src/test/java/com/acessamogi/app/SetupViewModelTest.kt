package com.acessamogi.app

import com.acessamogi.app.model.AccessibilityNeed
import com.acessamogi.app.ui.setup.SetupStage
import com.acessamogi.app.ui.setup.SetupViewModel
import org.junit.Assert.*
import org.junit.Test

class SetupViewModelTest {
    @Test fun accountBindingKeepsRotationDraftButClearsItOnLogoutAndAccountSwitch() {
        val vm=SetupViewModel(); vm.bindAccount("account-a"); vm.skipOnboarding(); vm.updateName("Privado A")
        vm.bindAccount("account-a"); assertEquals("Privado A",vm.uiState.name)
        vm.bindAccount(null); assertEquals("",vm.uiState.name); assertEquals(SetupStage.ONBOARDING,vm.uiState.stage)
        vm.bindAccount("account-b"); assertTrue(vm.uiState.needs.isEmpty()); assertEquals("",vm.uiState.name)
    }
    @Test
    fun onboardingVisitsAllThreeSlidesBeforeProfile() {
        val model = SetupViewModel()
        assertEquals(SetupStage.ONBOARDING, model.uiState.stage)
        assertEquals(0, model.uiState.slide)
        model.advanceOnboarding()
        assertEquals(1, model.uiState.slide)
        model.advanceOnboarding()
        assertEquals(2, model.uiState.slide)
        assertEquals(SetupStage.ONBOARDING, model.uiState.stage)
        model.advanceOnboarding()
        assertEquals(SetupStage.NAME, model.uiState.stage)
    }

    @Test
    fun skipFromEitherNonFinalSlideOpensName() {
        repeat(2) { slide ->
            val model = SetupViewModel()
            repeat(slide) { model.advanceOnboarding() }
            model.skipOnboarding()
            assertEquals(SetupStage.NAME, model.uiState.stage)
        }
    }

    @Test
    fun emptyOrWhitespaceNameCannotContinue() {
        val model = SetupViewModel()
        model.skipOnboarding()
        for (name in listOf("", "   ", "\t\n")) {
            model.updateName(name)
            assertFalse(model.uiState.canContinue)
            model.continueProfile()
            assertEquals(SetupStage.NAME, model.uiState.stage)
        }
    }

    @Test
    fun validNameAllowsProfileCompletionWithoutNeeds() {
        val model = SetupViewModel()
        model.skipOnboarding()
        model.updateName("Pessoa de teste")
        assertTrue(model.uiState.canContinue)
        model.continueProfile()
        assertEquals(SetupStage.NEEDS, model.uiState.stage)
        assertTrue(model.uiState.needs.isEmpty())
        model.continueProfile()
        assertEquals(SetupStage.COMPLETE, model.uiState.stage)
    }

    @Test
    fun needsAllowMultipleSelectionsAndIndividualRemoval() {
        val model = SetupViewModel()
        model.skipOnboarding()
        model.updateName("Pessoa de teste")
        model.continueProfile()
        AccessibilityNeed.entries.forEach(model::toggleNeed)
        assertEquals(AccessibilityNeed.entries.toSet(), model.uiState.needs)
        model.toggleNeed(AccessibilityNeed.VISUAL)
        assertEquals(setOf(AccessibilityNeed.MOTOR, AccessibilityNeed.AUDITORY), model.uiState.needs)
        model.continueProfile()
        assertEquals(SetupStage.COMPLETE, model.uiState.stage)
        assertEquals(2, model.uiState.needs.size)
    }

    @Test
    fun aNewSessionStartsAtOnboardingWithoutPersonalData() {
        val model = SetupViewModel()
        assertEquals(SetupStage.ONBOARDING, model.uiState.stage)
        assertEquals("", model.uiState.name)
        assertTrue(model.uiState.needs.isEmpty())
    }
}

package com.acessamogi.app.ui.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.acessamogi.app.model.AccessibilityNeed

enum class SetupStage { ONBOARDING, NAME, NEEDS, COMPLETE }

data class SetupUiState(
    val stage: SetupStage = SetupStage.ONBOARDING,
    val slide: Int = 0,
    val name: String = "",
    val needs: Set<AccessibilityNeed> = emptySet(),
) {
    val canContinue: Boolean get() = stage != SetupStage.NAME || name.isNotBlank()
}

// Session-only state, as in App.tsx. Never logged or written to disk/SavedStateHandle.
class SetupViewModel : ViewModel() {
    private var boundAccount: String? = null
    private var suggested=false
    fun bindAccount(id: String?) {
        if(boundAccount!=id) { boundAccount=id; suggested=false; uiState=SetupUiState() }
    }
    fun suggestName(name: String?) {
        if(!suggested && !name.isNullOrBlank()) {
            suggested=true
            if(uiState.name.isBlank()) uiState=uiState.copy(name=name)
        }
    }
    var uiState by mutableStateOf(SetupUiState())
        private set

    fun advanceOnboarding() {
        if (uiState.stage != SetupStage.ONBOARDING) return
        uiState = if (uiState.slide < 2) uiState.copy(slide = uiState.slide + 1)
        else uiState.copy(stage = SetupStage.NAME)
    }

    fun skipOnboarding() {
        if (uiState.stage == SetupStage.ONBOARDING) uiState = uiState.copy(stage = SetupStage.NAME)
    }

    fun updateName(name: String) {
        if (uiState.stage == SetupStage.NAME) uiState = uiState.copy(name = name)
    }

    fun toggleNeed(need: AccessibilityNeed) {
        if (uiState.stage != SetupStage.NEEDS) return
        val needs = uiState.needs
        uiState = uiState.copy(needs = if (need in needs) needs - need else needs + need)
    }

    fun continueProfile() {
        uiState = when (uiState.stage) {
            SetupStage.NAME -> if (uiState.canContinue) uiState.copy(stage = SetupStage.NEEDS) else uiState
            SetupStage.NEEDS -> uiState.copy(stage = SetupStage.COMPLETE)
            else -> uiState
        }
    }
}

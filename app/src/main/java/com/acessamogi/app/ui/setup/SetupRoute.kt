package com.acessamogi.app.ui.setup

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.acessamogi.app.ui.theme.AcessaMogiTheme
import com.acessamogi.app.ui.theme.MogiColors
import com.acessamogi.app.ui.main.MainRoute

@Composable
fun SetupRoute(viewModel: SetupViewModel) {
    SetupContent(
        viewModel.uiState, viewModel::advanceOnboarding, viewModel::skipOnboarding,
        viewModel::updateName, viewModel::toggleNeed, viewModel::continueProfile,
    )
}

@Composable
internal fun SetupContent(
    state: SetupUiState,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onNameChange: (String) -> Unit,
    onToggleNeed: (com.acessamogi.app.model.AccessibilityNeed) -> Unit,
    onContinue: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Color.White).safeDrawingPadding().imePadding()) {
        // NAME and NEEDS share a screen; their inner transition lives in ProfileSetupScreen.
        val destination = when (state.stage) {
            SetupStage.ONBOARDING -> 0
            SetupStage.NAME, SetupStage.NEEDS -> 1
            SetupStage.COMPLETE -> 2
        }
        AnimatedContent(
            targetState = destination,
            transitionSpec = {
                if (initialState == 0 && targetState == 1) {
                    slideInHorizontally(tween(300)) { it } togetherWith fadeOut(tween(200))
                } else {
                    fadeIn(tween(250)) togetherWith fadeOut(tween(250))
                }
            },
            label = "Navegação inicial",
        ) { target ->
            when (target) {
                0 -> OnboardingScreen(state.slide, onNext, onSkip)
                1 -> ProfileSetupScreen(state, onNameChange, onToggleNeed, onContinue)
                else -> MainRoute()
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 760)
@Composable
private fun OnboardingPreview() {
    AcessaMogiTheme { OnboardingScreen(0, {}, {}) }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 760)
@Composable
private fun ProfileNeedsPreview() {
    AcessaMogiTheme { ProfileSetupScreen(SetupUiState(stage = SetupStage.NEEDS), {}, {}, {}) }
}

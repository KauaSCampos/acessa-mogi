package com.acessamogi.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.acessamogi.app.data.MockRepository
import com.acessamogi.app.ui.main.ProfileScreen
import com.acessamogi.app.ui.theme.AcessaMogiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProfileScrollUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun settingsAndActionsStayReachableAfterScrollingBothWays() {
        val actions = mutableListOf<String>()
        compose.setContent {
            AcessaMogiTheme { ProfileScreen(MockRepository.profile, actions::add) }
        }

        val headerSettings = compose.onNodeWithContentDescription("Configurações")
        val settingsBounds = headerSettings.getUnclippedBoundsInRoot()
        val body = compose.onNode(hasScrollAction())
        body.performTouchInput { swipeUp(durationMillis = 700) }
        body.performTouchInput { swipeDown(durationMillis = 100) }
        body.performTouchInput { swipeUp(durationMillis = 100) }

        val buttons = listOf("Ver todas" to "Conquistas", "Editar perfil" to "Editar perfil",
            "Notificações" to "Notificações", "Privacidade e dados" to "Privacidade e dados",
            "Configurações" to "Configurações", "Ajuda e suporte" to "Ajuda e suporte",
            "Sair da conta" to "Sair da conta")
        buttons.forEach { (label, _) ->
            compose.onNodeWithText(label).performScrollTo().assertIsDisplayed().performClick()
        }
        assertEquals(settingsBounds, headerSettings.getUnclippedBoundsInRoot())
        headerSettings.assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(buttons.map { it.second } + "Configurações", actions) }
    }
}

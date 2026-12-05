package com.acessamogi.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import com.acessamogi.app.data.MockRepository
import com.acessamogi.app.ui.main.NearbyCard
import com.acessamogi.app.ui.theme.AcessaMogiTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class NearbyCardLayoutTest {
    @get:Rule val compose=createComposeRule()

    private fun verify(fontScale: Float) {
        var clicks=0
        compose.setContent {
            val density=LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density,fontScale)) {
                AcessaMogiTheme {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        val base=MockRepository.establishments.first().copy(remote=true,photoUrl="")
                        NearbyCard(base.copy(name="Curto",distance=""),false,Modifier.testTag("short")) { clicks++ }
                        NearbyCard(base.copy(name="Farmácia com um nome extremamente longo que precisa ser truncado em duas linhas",
                            distance="12,3 km em linha reta",scoreKnown=false,ratingsKnown=false),true,Modifier.testTag("long")) { clicks++ }
                    }
                }
            }
        }
        val short=compose.onNodeWithTag("short").getUnclippedBoundsInRoot()
        val long=compose.onNodeWithTag("long").getUnclippedBoundsInRoot()
        assertEquals((short.right-short.left).value,(long.right-long.left).value,1f)
        assertEquals((short.bottom-short.top).value,(long.bottom-long.top).value,1f)
        assertEquals(short.top.value,long.top.value,1f)
        compose.onNodeWithTag("short").performClick()
        compose.onNodeWithTag("long").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(2,clicks) }
        compose.onNodeWithText("12,3 km em linha reta",useUnmergedTree=true).assertExists()
    }

    @Test fun shortAndLongNamesHaveEqualCardBounds()=verify(1f)
    @Test fun increasedFontScaleKeepsEqualCardBounds()=verify(1.5f)
}

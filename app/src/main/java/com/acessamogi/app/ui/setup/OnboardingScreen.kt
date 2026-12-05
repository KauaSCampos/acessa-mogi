package com.acessamogi.app.ui.setup

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.acessamogi.app.R
import com.acessamogi.app.ui.theme.MogiColors

private data class OnboardingSlide(
    val title: String,
    val description: String,
    val accent: Color,
    val background: Color,
    @param:DrawableRes val icon: Int,
)

// Text and illustration geometry from OnboardingScreen.tsx.
private val slides = listOf(
    OnboardingSlide(
        "Encontre lugares acessíveis",
        "Descubra estabelecimentos próximos em Mogi das Cruzes avaliados pela comunidade quanto à acessibilidade.",
        MogiColors.Blue, MogiColors.PaleBlue, R.drawable.ic_mogi_pin,
    ),
    OnboardingSlide(
        "Avalie e contribua",
        "Use nosso checklist colaborativo para registrar rampa, elevador, banheiro adaptado, Libras e muito mais.",
        MogiColors.Yellow, MogiColors.PaleYellow, R.drawable.ic_mogi_star,
    ),
    OnboardingSlide(
        "Comunidade inclusiva",
        "Juntos tornamos Mogi das Cruzes uma cidade mais acessível. Cada avaliação faz a diferença.",
        MogiColors.Green, MogiColors.PaleGreen, R.drawable.ic_mogi_users,
    ),
)

@Composable
internal fun OnboardingScreen(slideIndex: Int, onNext: () -> Unit, onSkip: () -> Unit) {
    val slide = slides[slideIndex]
    val last = slideIndex == slides.lastIndex
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White)) {
        // Keep the original proportions; allow scrolling on short screens / large fonts.
        val compact = maxHeight < 600.dp || LocalDensity.current.fontScale > 1.3f
        val scrollState = rememberScrollState()
        Column(if (compact) Modifier.fillMaxSize().verticalScroll(scrollState) else Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = slideIndex,
                modifier = if (compact) Modifier.height(260.dp) else Modifier.weight(1f),
                transitionSpec = {
                    (fadeIn(tween(280)) + slideInHorizontally(tween(280)) { 40 }) togetherWith
                        (fadeOut(tween(280)) + slideOutHorizontally(tween(280)) { -40 })
                },
                label = "Ilustração do onboarding",
            ) { index ->
                val current = slides[index]
                Column(
                    Modifier.fillMaxSize().background(current.background).padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(200.dp).background(current.accent.copy(alpha = 0.15f), CircleShape))
                        Box(Modifier.size(150.dp).background(current.accent.copy(alpha = 0.25f), CircleShape))
                        Box(Modifier.size(100.dp).background(current.accent, CircleShape), contentAlignment = Alignment.Center) {
                            MogiIcon(current.icon, Color.White, 52.dp)
                        }
                    }
                    Row(Modifier.padding(top = 32.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(5) { index ->
                            Box(Modifier.size(8.dp).background(current.accent.copy(alpha = 0.15f + index * 0.1f), CircleShape))
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 32.dp, bottom = 24.dp)) {
                AnimatedContent(
                    targetState = slideIndex,
                    transitionSpec = {
                        (fadeIn(tween(250)) + slideInVertically(tween(250)) { 16 }) togetherWith
                            (fadeOut(tween(250)) + slideOutVertically(tween(250)) { -16 })
                    },
                    label = "Texto do onboarding",
                ) { index ->
                    Column {
                        Text(slides[index].title, style = MaterialTheme.typography.headlineSmall, color = MogiColors.Text)
                        Spacer(Modifier.height(12.dp))
                        Text(slides[index].description, style = MaterialTheme.typography.bodyLarge, color = MogiColors.SecondaryText)
                    }
                }
                Row(
                    Modifier.padding(vertical = 24.dp).semantics { contentDescription = "Etapa ${slideIndex + 1} de 3" },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(3) { index ->
                        val width by animateDpAsState(if (index == slideIndex) 24.dp else 8.dp, label = "Indicador")
                        Box(Modifier.height(8.dp).width(width).background(if (index == slideIndex) slide.accent else MogiColors.Border, CircleShape))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!last) MogiButton(
                        "Pular", onSkip, Modifier.weight(1f), color = MogiColors.Muted,
                        textColor = MogiColors.SecondaryText, height = 52.dp, showArrow = false,
                        fontWeight = FontWeight.Medium,
                    )
                    MogiButton(
                        if (last) "Começar" else "Próximo", onNext,
                        Modifier.weight(if (last) 1f else 1.6f), color = slide.accent,
                        height = 52.dp, showArrow = !last,
                    )
                }
            }
        }
    }
}

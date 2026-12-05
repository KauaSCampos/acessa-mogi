package com.acessamogi.app.ui.setup

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acessamogi.app.R
import com.acessamogi.app.model.AccessibilityNeed
import com.acessamogi.app.ui.theme.MogiColors

private data class NeedOption(
    val need: AccessibilityNeed,
    val label: String,
    val description: String,
    val color: Color,
    val background: Color,
    @param:DrawableRes val icon: Int,
)

// Labels and colors from DISABILITY_TYPES in mockData.ts.
private val options = listOf(
    NeedOption(AccessibilityNeed.MOTOR, "Deficiência Motora", "Cadeira de rodas, muletas ou mobilidade reduzida", MogiColors.Blue, MogiColors.PaleBlue, R.drawable.ic_mogi_accessibility),
    NeedOption(AccessibilityNeed.VISUAL, "Deficiência Visual", "Baixa visão ou cegueira total", MogiColors.Green, MogiColors.PaleGreen, R.drawable.ic_mogi_eye),
    NeedOption(AccessibilityNeed.AUDITORY, "Deficiência Auditiva", "Perda auditiva parcial, total ou usuário de Libras", MogiColors.Yellow, MogiColors.PaleYellow, R.drawable.ic_mogi_ear),
)

@Composable
internal fun ProfileSetupScreen(
    state: SetupUiState,
    onNameChange: (String) -> Unit,
    onToggleNeed: (AccessibilityNeed) -> Unit,
    onContinue: () -> Unit,
) {
    val nameStep = state.stage == SetupStage.NAME
    val focusManager = LocalFocusManager.current
    Column(Modifier.fillMaxSize().background(Color.White)) {
        Column(
            Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(MogiColors.Blue, MogiColors.DeepBlue)))
                .padding(horizontal = 24.dp).padding(top = 16.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).background(Color.White.copy(alpha = 0.2f), CircleShape), contentAlignment = Alignment.Center) {
                    Text("♿", fontSize = 20.sp)
                }
                Text("AcessaMogi", style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
            Spacer(Modifier.height(16.dp))
            Text(if (nameStep) "Olá! Vamos nos conhecer" else "Seu perfil de acessibilidade", style = MaterialTheme.typography.titleLarge, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text(
                if (nameStep) "Essas informações personalizam sua experiência" else "Selecione todas as opções que se aplicam a você",
                style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f),
            )
            Row(Modifier.padding(top = 16.dp).semantics { contentDescription = if (nameStep) "Etapa 1 de 2" else "Etapa 2 de 2" }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).height(4.dp).background(Color.White, CircleShape))
                Box(Modifier.weight(1f).height(4.dp).background(Color.White.copy(alpha = if (nameStep) 0.3f else 1f), CircleShape))
            }
        }
        AnimatedContent(
            targetState = nameStep,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                (fadeIn(tween(250)) + slideInHorizontally(tween(250)) { 30 }) togetherWith fadeOut(tween(250))
            },
            label = "Etapa do perfil",
        ) { isName ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
                if (isName) {
                    NameField(state.name, onNameChange)
                    Row(
                        Modifier.padding(top = 24.dp).fillMaxWidth().background(MogiColors.PaleBlue, RoundedCornerShape(16.dp)).padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("🔒", fontSize = 20.sp)
                        Text(
                            "Suas informações de acessibilidade são privadas e usadas apenas para personalizar sua experiência no app.",
                            style = MaterialTheme.typography.bodySmall, color = MogiColors.DeepBlue,
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        options.forEach { option ->
                            NeedCard(option, option.need in state.needs) { onToggleNeed(option.need) }
                        }
                    }
                    Text(
                        "Você pode alterar isso depois no seu perfil",
                        Modifier.fillMaxWidth().padding(top = 16.dp),
                        style = MaterialTheme.typography.bodySmall, color = MogiColors.SecondaryText, textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(MogiColors.Border))
            MogiButton(
                if (nameStep) "Próximo" else "Concluir cadastro",
                onClick = { focusManager.clearFocus(); onContinue() },
                modifier = Modifier.padding(horizontal = 24.dp).padding(top = 16.dp, bottom = 24.dp).fillMaxWidth(),
                enabled = state.canContinue,
            )
        }
    }
}

@Composable
private fun NameField(name: String, onNameChange: (String) -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { requester.requestFocus() }
    Text("COMO DEVEMOS TE CHAMAR?", style = MaterialTheme.typography.labelMedium, color = MogiColors.SecondaryText)
    Spacer(Modifier.height(8.dp))
    BasicTextField(
        value = name,
        onValueChange = onNameChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MogiColors.Text),
        interactionSource = interactions,
        cursorBrush = androidx.compose.ui.graphics.SolidColor(MogiColors.Blue),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { defaultKeyboardAction(ImeAction.Done) }),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).focusRequester(requester)
            .background(if (focused) Color.White else MogiColors.Muted, RoundedCornerShape(12.dp))
            .border(2.dp, if (focused) MogiColors.Blue else Color.Transparent, RoundedCornerShape(12.dp))
            .semantics { contentDescription = "Seu nome" },
        decorationBox = { innerTextField ->
            Box(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (name.isEmpty()) Text("Seu nome", style = MaterialTheme.typography.bodyLarge, color = MogiColors.DisabledText)
                innerTextField()
            }
        },
    )
}

@Composable
private fun NeedCard(option: NeedOption, selected: Boolean, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 80.dp).clip(shape)
            .background(if (selected) option.background else MogiColors.Background)
            .border(2.dp, if (selected) option.color else MogiColors.Border, shape)
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(52.dp).background(if (selected) option.color else MogiColors.Border, CircleShape), contentAlignment = Alignment.Center) {
            MogiIcon(option.icon, if (selected) Color.White else MogiColors.SecondaryText, 26.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(option.label, style = MaterialTheme.typography.titleMedium, color = MogiColors.Text)
            Spacer(Modifier.height(2.dp))
            Text(option.description, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.2.sp), color = MogiColors.SecondaryText)
        }
        Box(
            Modifier.size(28.dp).background(if (selected) option.color else Color.White, CircleShape)
                .border(2.dp, if (selected) option.color else MogiColors.Unselected, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) MogiIcon(R.drawable.ic_mogi_check, Color.White, 16.dp)
        }
    }
}

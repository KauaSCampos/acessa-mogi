package com.acessamogi.app.ui.main

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acessamogi.app.model.*
import com.acessamogi.app.ui.theme.MogiColors
import com.acessamogi.app.ui.theme.Roboto
import kotlinx.coroutines.delay

@Composable
internal fun ChecklistScreen(
    place: Establishment, state: ChecklistUiState,
    onCriterion: (String) -> Unit, onSection: (String) -> Unit, onNote: (String) -> Unit,
    onComplete: () -> Unit, onBack: () -> Unit, onConfirmationFinished: (String) -> Unit,
    attachments: @Composable () -> Unit = {},
) {
    val completed = state.completedAssessment
    if (completed != null) {
        LaunchedEffect(completed.id) {
            delay(2200)
            onConfirmationFinished(completed.id)
        }
        ChecklistConfirmation(completed)
        return
    }
    val band = ScoreBand.forScore(state.score)
    Column(Modifier.fillMaxSize().background(MogiColors.Background)) {
        Column(Modifier.fillMaxWidth().shadow(2.dp).background(Color.White).padding(16.dp)) {
            Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RoundAction("ChevronLeft", "Voltar", color = MogiColors.Text, iconSize = 22.dp, onClick = onBack)
                Column(Modifier.weight(1f)) {
                    Label("Avaliando", 11, MogiColors.SecondaryText, FontWeight.Medium)
                    Label(place.name, 16, weight = FontWeight.Bold)
                }
            }
            Row(Modifier.fillMaxWidth().background(hex(band.background), RoundedCornerShape(16.dp)).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.size(64.dp).background(Color.White, CircleShape).border(3.dp, hex(band.indicatorColor), CircleShape),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    AnimatedContent(state.score, transitionSpec = {
                        (scaleIn(tween(200), initialScale = 1.3f) + fadeIn(tween(200))) togetherWith fadeOut(tween(100))
                    }, label = "Nota do checklist") { score ->
                        Label(score.toString(), 20, hex(ScoreBand.forScore(score).indicatorColor), FontWeight.ExtraBold)
                    }
                    Label("/ 100", 8, hex(band.indicatorColor), FontWeight.Medium)
                }
                Column(Modifier.weight(1f)) {
                    Label(band.label, 14, hex(band.textColor), FontWeight.Bold)
                    ChecklistProgress(state.score / 100f, hex(band.indicatorColor), Modifier.fillMaxWidth().padding(top = 6.dp))
                    Label("${state.selectedCriteria.size} de 12 itens marcados", 12, MogiColors.SecondaryText, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AccessibilityChecklist.sections.forEach { section ->
                ChecklistSectionCard(section, state, onCriterion, onSection)
            }
            Column(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(16.dp))
                .border(1.5.dp, hex("#E8E8E8"), RoundedCornerShape(16.dp)).padding(16.dp)) {
                Label("OBSERVAÇÕES ADICIONAIS", 13, MogiColors.SecondaryText, FontWeight.SemiBold, Modifier.padding(bottom = 8.dp))
                BasicTextField(state.note, onNote,
                    Modifier.fillMaxWidth().background(MogiColors.Background, RoundedCornerShape(12.dp))
                        .border(1.5.dp, MogiColors.Border, RoundedCornerShape(12.dp))
                        .semantics { contentDescription = "Observações adicionais" }.padding(12.dp),
                    textStyle = TextStyle(fontFamily = Roboto, fontSize = 14.sp, color = MogiColors.Text, lineHeight = 20.sp),
                    minLines = 3, decorationBox = { inner ->
                        Box {
                            if (state.note.isEmpty()) Label("Descreva sua experiência de acessibilidade neste local...", 14, MogiColors.DisabledText)
                            inner()
                        }
                    })
            }
            attachments()
        }
        Column(Modifier.fillMaxWidth().background(Color.White)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(MogiColors.Border))
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 16.dp)) {
                // Explicit qualification is required until real submission and gamification exist.
                Label(if(state.remote) when {
                    state.loading -> "Carregando avaliação existente…"
                    state.sending -> "Enviando avaliação…"
                    state.locked -> "Confirmação pendente. Tente novamente com as mesmas respostas ou recarregue a avaliação."
                    state.revision!=null -> "Revisão da avaliação enviada. A atualização não concede novos pontos."
                    else -> "Prévia da nota. O servidor calcula os 12 critérios e concede 50 pontos uma única vez por local."
                } else "Avaliação temporária nesta sessão. Sem envio ao servidor. Recompensa prevista: 50 pontos, ainda não creditados.",
                    11, MogiColors.SecondaryText, modifier = Modifier.padding(bottom = 8.dp))
                Row(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (state.canComplete) MogiColors.Blue else MogiColors.Border)
                    .clickable(enabled = state.canComplete, role = Role.Button, onClick = onComplete)
                    .semantics { contentDescription = if(state.remote) "Enviar avaliação ao servidor" else "Concluir avaliação temporária" },
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    val color = if (state.canComplete) Color.White else MogiColors.DisabledText
                    MainIcon("Send", color, 18.dp)
                    Label("Enviar Avaliação${if (state.selectedCriteria.isNotEmpty()) " (${state.score}%)" else ""}", 16, color, FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ChecklistProgress(progress: Float, color: Color, modifier: Modifier = Modifier, animated: Boolean = true) {
    val fraction by animateFloatAsState(progress, tween(if (animated) 400 else 0), label = "Progresso do checklist")
    Box(modifier.height(6.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.08f))
        .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) }) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(color, CircleShape))
    }
}

@Composable
private fun ChecklistSectionCard(section: ChecklistSection, state: ChecklistUiState,
                                 onCriterion: (String) -> Unit, onSection: (String) -> Unit) {
    val expanded = section.id in state.expandedSections
    val count = section.items.count { it.id in state.selectedCriteria }
    val color = hex(section.color)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White)
        .border(1.5.dp, hex("#E8E8E8"), RoundedCornerShape(16.dp))) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onSection(section.id) }
            .semantics { stateDescription = if (expanded) "Expandido" else "Recolhido" }
            .padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).background(color.copy(alpha = 24 / 255f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                MainIcon(section.icon, color, 19.dp)
            }
            Column(Modifier.weight(1f)) {
                Label(section.title, 14, weight = FontWeight.SemiBold)
                Label("$count/${section.items.size} confirmados", 11, MogiColors.DisabledText)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ChecklistProgress(count.toFloat() / section.items.size, color, Modifier.width(28.dp), animated = false)
                MainIcon(if (expanded) "ChevronUp" else "ChevronDown", MogiColors.DisabledText, 18.dp)
            }
        }
        AnimatedVisibility(expanded,
            enter = expandVertically(tween(220)) + fadeIn(tween(220)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(220))) {
            Column {
                Box(Modifier.fillMaxWidth().height(1.dp).background(MogiColors.Muted))
                section.items.forEachIndexed { index, item ->
                    val checked = item.id in state.selectedCriteria
                    val checkboxColor by animateColorAsState(if (checked) color else Color.White, tween(150), label = "Seleção do critério")
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .background(if (checked) color.copy(alpha = 8 / 255f) else Color.Transparent)
                        .toggleable(checked, role = Role.Checkbox, onValueChange = { onCriterion(item.id) })
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(26.dp).background(checkboxColor, RoundedCornerShape(8.dp))
                            .border(2.dp, if (checked) color else MogiColors.Unselected, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                            if (checked) MainIcon("Check", Color.White, 14.dp, stroke = 3f)
                        }
                        Label(item.label, modifier = Modifier.weight(1f))
                    }
                    if (index < section.items.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(hex("#F5F5F5")))
                }
            }
        }
    }
}

@Composable
private fun ChecklistConfirmation(assessment: AccessibilityAssessment) {
    val band = ScoreBand.forScore(assessment.score)
    var visible by remember(assessment.id) { mutableStateOf(false) }
    LaunchedEffect(assessment.id) { visible = true }
    Box(Modifier.fillMaxSize().background(Color.White).verticalScroll(rememberScrollState()).padding(24.dp), contentAlignment = Alignment.Center) {
        AnimatedVisibility(visible, enter = scaleIn(spring(dampingRatio = 0.58f, stiffness = 300f))) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(bottom = 20.dp).size(96.dp).background(MogiColors.PaleGreen, CircleShape), contentAlignment = Alignment.Center) {
                    MainIcon("Check", MogiColors.Green, 52.dp, stroke = 3f)
                }
                val remote=assessment.status==AssessmentStatus.SAVED_REMOTE
                Label(if(remote) "Avaliação enviada!" else "Avaliação temporária concluída!", 22, weight = FontWeight.Bold, align = TextAlign.Center)
                Label(if(remote) "Avaliação salva no servidor. Obrigado por contribuir com a acessibilidade!" else "Resultado mantido apenas nesta sessão. Não foi enviado ao servidor e será perdido ao encerrar a sessão.",
                    15, MogiColors.SecondaryText, modifier = Modifier.padding(top = 8.dp, bottom = 12.dp), align = TextAlign.Center)
                Row(Modifier.background(hex(band.background), RoundedCornerShape(16.dp))
                    .border(2.dp, hex(band.indicatorColor), RoundedCornerShape(16.dp)).padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Label("${assessment.score}%", 18, hex(band.indicatorColor), FontWeight.ExtraBold)
                    Label(band.label, 14, hex(band.textColor), FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                }
                Label(if(remote) when(assessment.serverReward) {
                    null -> "Consulte os pontos no histórico após atualizar."
                    0 -> "Revisão salva. Nenhum ponto adicional."
                    else -> "Recompensa registrada: +${assessment.creditedPoints} pontos ⭐"
                } else "Recompensa prevista: +50 pontos ⭐\nNenhum ponto creditado.", 13, MogiColors.Green, FontWeight.SemiBold,
                    Modifier.padding(top = 12.dp), TextAlign.Center)
            }
        }
    }
}

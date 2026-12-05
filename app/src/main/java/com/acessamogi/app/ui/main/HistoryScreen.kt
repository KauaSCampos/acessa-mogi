package com.acessamogi.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.acessamogi.app.model.*
import com.acessamogi.app.ui.theme.MogiColors

@Composable
internal fun HistoryScreen(profile: MockProfile, contributions: List<Contribution>) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    if (showAll) {
        AlertDialog(onDismissRequest = { showAll = false }, title = { Text("Minhas contribuições") }, text = {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (contributions.isEmpty()) item { Label("Você ainda não tem contribuições.", 13, MogiColors.SecondaryText) }
                items(contributions.size, key = { contributions[it].id }) { index -> ContributionCard(contributions[index]) }
            }
        }, confirmButton = { TextButton(onClick = { showAll = false }) { Text("Fechar") } })
    }
    Column(Modifier.fillMaxSize().background(MogiColors.Background)) {
        Column(Modifier.fillMaxWidth().shadow(2.dp).background(Color.White).padding(horizontal = 20.dp).padding(top = 20.dp, bottom = 16.dp)) {
            Label("Minhas contribuições", 20, weight = FontWeight.Bold)
            Label("Histórico de avaliações e fotos enviadas", 13, MogiColors.SecondaryText, modifier = Modifier.padding(top = 2.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 24.dp)) {
            Statistics(profile, history = true)
            Label("Conquistas", 15, weight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                profile.achievements.forEach { AchievementCard(it, Modifier.widthIn(min = 90.dp), history = true) }
                profile.goldProgress?.let { (current,target) ->
                Column(Modifier.widthIn(min = 90.dp).background(MogiColors.Muted, RoundedCornerShape(16.dp))
                    .drawBehind { drawRoundRect(MogiColors.Unselected, cornerRadius = CornerRadius(16.dp.toPx()), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))) }
                    .padding(horizontal = 16.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Label("🏆", 28, Color.Black.copy(alpha = 0.4f))
                    Label("Avaliador Ouro", 11, MogiColors.DisabledText, FontWeight.Medium, Modifier.padding(top = 8.dp), TextAlign.Center)
                    Label("$current/$target avaliações", 10, MogiColors.Unselected, modifier = Modifier.padding(top = 8.dp))
                }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 40.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Label("Atividade recente", 15, weight = FontWeight.Bold)
                Label("Ver tudo", 13, MogiColors.Blue, FontWeight.Medium,
                    Modifier.clickable(role = Role.Button) { showAll = true }.padding(vertical = 4.dp))
            }
            if(contributions.isEmpty()) Label("Você ainda não tem contribuições.",13,MogiColors.SecondaryText)
            Column(Modifier.drawBehind { drawLine(hex("#E8E8E8"), Offset(19.dp.toPx(), 0f), Offset(19.dp.toPx(), size.height), 2.dp.toPx()) },
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                contributions.forEach { ContributionCard(it) }
            }
        }
    }
}

@Composable
internal fun Statistics(profile: MockProfile, history: Boolean) {
    val values = listOf(profile.totalContributions, profile.totalPhotos, profile.totalPoints)
    val titles = listOf("Avaliações", "Fotos", "Pontos")
    val colors = listOf(MogiColors.Blue, MogiColors.Green, MogiColors.Yellow)
    val backgrounds = listOf(MogiColors.PaleBlue, MogiColors.PaleGreen, MogiColors.PaleYellow)
    val emoji = listOf("📋", "📸", "⭐")
    val subtitles = listOf("${profile.verifiedRatings} verificadas", "compartilhadas", "acumulados")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(3) { index ->
            Column(Modifier.weight(1f).background(if (history) backgrounds[index] else Color.White, RoundedCornerShape(16.dp))
                .padding(vertical = if (history) 16.dp else 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (history) Label(emoji[index], 20, modifier = Modifier.padding(bottom = 2.dp))
                Label(values[index].toString(), if (history) 22 else 24, colors[index], FontWeight.ExtraBold)
                Label(titles[index], if (history) 11 else 12, if (history) MogiColors.SecondaryText else MogiColors.Text,
                    if (history) FontWeight.Normal else FontWeight.SemiBold, Modifier.padding(top = 2.dp), TextAlign.Center)
                if (!history) Label(subtitles[index], 10, MogiColors.DisabledText, modifier = Modifier.padding(top = 1.dp), align = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun AchievementCard(badge: Achievement, modifier: Modifier = Modifier, history: Boolean = false) {
    Column(modifier.background(Color.White, RoundedCornerShape(16.dp))
        .border(1.5.dp, if (history) hex(badge.color).copy(alpha = 0.19f) else hex("#E8E8E8"), RoundedCornerShape(16.dp))
        .padding(horizontal = if (history) 16.dp else 4.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Label(badge.emoji, if (history) 28 else 26)
        Label(badge.label, 11, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp), align = TextAlign.Center)
    }
}

@Composable
private fun ContributionCard(contribution: Contribution) {
    val color = when (contribution.type) { ContributionType.CHECKLIST -> MogiColors.Blue; ContributionType.PHOTO -> MogiColors.Green; ContributionType.REVIEW -> MogiColors.Yellow }
    val bg = when (contribution.type) { ContributionType.CHECKLIST -> MogiColors.PaleBlue; ContributionType.PHOTO -> MogiColors.PaleGreen; ContributionType.REVIEW -> MogiColors.PaleYellow }
    val icon = when (contribution.type) { ContributionType.CHECKLIST -> "CheckSquare"; ContributionType.PHOTO -> "Camera"; ContributionType.REVIEW -> "MessageSquare" }
    val title = when (contribution.type) { ContributionType.CHECKLIST -> "CHECKLIST ENVIADO"; ContributionType.PHOTO -> "FOTOS ADICIONADAS"; ContributionType.REVIEW -> "AVALIAÇÃO ESCRITA" }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(40.dp).background(bg, CircleShape).border(2.dp, color, CircleShape), contentAlignment = Alignment.Center) { MainIcon(icon, color, 18.dp) }
        Column(Modifier.weight(1f).padding(top = 2.dp).background(Color.White, RoundedCornerShape(16.dp))
            .border(1.5.dp, hex("#E8E8E8"), RoundedCornerShape(16.dp)).padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Label(title, 12, color, FontWeight.SemiBold)
                    Label(contribution.establishmentName, 14, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 1.dp))
                    Label(contribution.date, 12, MogiColors.DisabledText, modifier = Modifier.padding(top = 1.dp))
                }
                contribution.score?.let { ScoreCircle(it) }
                contribution.photosCount?.let { Label("+$it foto${if (it == 1) "" else "s"}", 12, MogiColors.Green, FontWeight.SemiBold) }
            }
            contribution.comment?.let {
                Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(1.dp).background(MogiColors.Muted))
                Label("\"$it\"", 13, MogiColors.SecondaryText, modifier = Modifier.padding(top = 8.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Label("+${contribution.points} pts", 12, MogiColors.Green, FontWeight.SemiBold)
                if (contribution.verified) VerifiedBadge()
            }
        }
    }
}

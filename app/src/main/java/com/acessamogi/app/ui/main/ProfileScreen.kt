package com.acessamogi.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.acessamogi.app.R
import com.acessamogi.app.model.AccessibilityNeed
import com.acessamogi.app.model.MockProfile
import com.acessamogi.app.ui.setup.MogiIcon
import com.acessamogi.app.ui.theme.MogiColors
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileScreen(profile: MockProfile, onPending: (String) -> Unit) {
    val scrollState = rememberScrollState()
    val headerOverlap = 20.dp
    Column(Modifier.fillMaxSize().background(MogiColors.Background), verticalArrangement = Arrangement.spacedBy(-headerOverlap)) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(MogiColors.Blue, MogiColors.DeepBlue)))
            .padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(bottom = 20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Label("Meu Perfil", 18, Color.White, FontWeight.Bold)
                RoundAction("Settings", "Configurações", 36.dp, Color.White.copy(alpha = 0.2f), Color.White, 18.dp) { onPending("Configurações") }
            }
            Box(Modifier.size(84.dp).background(Color.White, CircleShape).border(4.dp, Color.White.copy(alpha = 0.4f), CircleShape), contentAlignment = Alignment.Center) {
                Label(profile.initials, 28, MogiColors.Blue, FontWeight.Bold)
            }
            Label(profile.name, 20, Color.White, FontWeight.Bold, Modifier.padding(top = 12.dp))
            Label(profile.username, 13, Color.White.copy(alpha = 0.75f), modifier = Modifier.padding(top = 2.dp))
            Label("Membro desde ${profile.memberSince}", 12, Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(top = 4.dp))
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                profile.needs.forEach { need ->
                    val label = when (need) { AccessibilityNeed.MOTOR -> "Deficiência Motora"; AccessibilityNeed.VISUAL -> "Deficiência Visual"; AccessibilityNeed.AUDITORY -> "Deficiência Auditiva" }
                    val icon = when (need) { AccessibilityNeed.MOTOR -> R.drawable.ic_mogi_accessibility; AccessibilityNeed.VISUAL -> R.drawable.ic_mogi_eye; AccessibilityNeed.AUDITORY -> R.drawable.ic_mogi_ear }
                    Row(Modifier.background(Color.White.copy(alpha = 0.2f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MogiIcon(icon, Color.White, 13.dp); Label(label, 12, Color.White, FontWeight.Medium)
                    }
                }
            }
        }
        Column(Modifier.weight(1f).zIndex(1f).drawWithContent {
            // Allow the initial statistics card to overlap. As it scrolls away, clip at the header edge.
            clipRect(top = minOf(scrollState.value.toFloat(), headerOverlap.roundToPx().toFloat())) {
                this@drawWithContent.drawContent()
            }
        }.verticalScroll(scrollState).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Box(Modifier.fillMaxWidth().shadow(4.dp, RoundedCornerShape(16.dp)).background(Color.White, RoundedCornerShape(16.dp)).padding(16.dp)) { Statistics(profile, history = false) }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Label("Conquistas", 15, weight = FontWeight.Bold)
                Label("Ver todas", 13, MogiColors.Blue, FontWeight.Medium,
                    Modifier.clickable(role = Role.Button) { onPending("Conquistas") }.padding(vertical = 4.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                profile.achievements.take(3).forEach { AchievementCard(it, Modifier.weight(1f)) }
                if (profile.achievements.isEmpty()) Label("Nenhuma conquista desbloqueada.", 13, MogiColors.SecondaryText)
            }
            val precision = profile.accuracyPercent ?: if(profile.totalContributions==0) 0 else (profile.verifiedRatings.toDouble() / profile.totalContributions * 100).roundToInt()
            Column(Modifier.padding(top = 16.dp).fillMaxWidth().background(MogiColors.PaleGreen, RoundedCornerShape(16.dp))
                .border(1.dp, hex("#A8D5B5"), RoundedCornerShape(16.dp)).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Label("Taxa de precisão das avaliações", 13, hex("#1B5E20"), FontWeight.SemiBold, Modifier.weight(1f))
                    Label("$precision%", 16, MogiColors.Green, FontWeight.ExtraBold)
                }
                Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.1f))) {
                    Box(Modifier.fillMaxWidth(precision / 100f).fillMaxHeight().background(MogiColors.Green, CircleShape))
                }
                Label("${profile.verifiedRatings} de ${profile.totalContributions} avaliações verificadas pela comunidade", 11, hex("#388E3C"), modifier = Modifier.padding(top = 6.dp))
            }
            SettingsGroup("CONTA", listOf("Edit3" to "Editar perfil", "Bell" to "Notificações", "Shield" to "Privacidade e dados"), MogiColors.Blue, onPending)
            SettingsGroup("APLICATIVO", listOf("Settings" to "Configurações", "HelpCircle" to "Ajuda e suporte"), MogiColors.SecondaryText, onPending)
            Row(Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).background(hex("#FCE8E6"))
                .border(1.5.dp, hex("#F5BEBC"), RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onPending("Sair da conta") },
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                MainIcon("LogOut", MogiColors.Red, 18.dp); Label("Sair da conta", 14, MogiColors.Red, FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String, items: List<Pair<String, String>>, color: Color, onPending: (String) -> Unit) {
    Label(title, 12, MogiColors.DisabledText, FontWeight.SemiBold, Modifier.padding(top = 16.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.5.dp, hex("#E8E8E8"), RoundedCornerShape(16.dp))) {
        items.forEachIndexed { index, (icon, label) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button) { onPending(label) }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(34.dp).background(color.copy(alpha = 0.08f), CircleShape), contentAlignment = Alignment.Center) { MainIcon(icon, color, 17.dp) }
                Label(label, modifier = Modifier.weight(1f))
                MainIcon("ChevronRight", MogiColors.Unselected, 16.dp)
            }
            if (index != items.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(MogiColors.Muted))
        }
    }
}

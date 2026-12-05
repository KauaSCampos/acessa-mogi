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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.acessamogi.app.model.*
import com.acessamogi.app.ui.theme.MogiColors
import kotlin.math.roundToInt

private val featureLabels = mapOf(
    "ramp" to ("Rampa" to "♿"), "elevator" to ("Elevador" to "🛗"),
    "accessibleBathroom" to ("Banheiro PCD" to "🚻"), "accessibleParking" to ("Estacionamento" to "🅿️"),
    "tactileFloor" to ("Piso tátil" to "👣"), "wideEntrance" to ("Entrada larga" to "🚪"),
    "braille" to ("Braille" to "⠿"), "libras" to ("Libras" to "🤟"),
    "audioDescription" to ("Áudio-desc." to "🔊"), "inductionLoop" to ("Loop Indução" to "📡"),
    "visualAlert" to ("Alerta visual" to "🔔"), "noStairs" to ("Sem degraus" to "✅"),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EstablishmentDetailScreen(place: Establishment, reviews: List<CommunityReview>,
                                       onBack: () -> Unit, onPending: (String) -> Unit, onChecklist: () -> Unit,
                                       onPhotos: () -> Unit, gallery: @Composable () -> Unit = {}) {
    val band = place.scoreBand
    Column(Modifier.fillMaxSize().background(MogiColors.Background), verticalArrangement = Arrangement.spacedBy((-24).dp)) {
        Box(Modifier.fillMaxWidth().height(200.dp)) {
            if(place.googlePlaceId!=null) GooglePlacePhoto(place.googlePlaceId,place.name,Modifier.fillMaxSize(),24.dp)
            else PlacePhoto(place, "Fachada de ${place.name}", Modifier.fillMaxSize(), rounded = false)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.3f), Color.Transparent, Color.Transparent))))
            Box(Modifier.align(Alignment.TopStart).padding(16.dp).shadow(4.dp, CircleShape)) {
                RoundAction("ChevronLeft", "Voltar", background = Color.White.copy(alpha = 0.9f), color = MogiColors.Text, iconSize = 22.dp, onClick = onBack)
            }
            Box(Modifier.align(Alignment.TopEnd).padding(16.dp).shadow(4.dp, CircleShape)) {
                RoundAction("Share2", "Compartilhar", background = Color.White.copy(alpha = 0.9f), color = MogiColors.Text, iconSize = 18.dp) { onPending("Compartilhar") }
            }
        }
        // The hero stays visible while the detail body scrolls, as in the reference.
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Column(Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(16.dp)).background(Color.White, RoundedCornerShape(16.dp)).padding(20.dp)) {
                if(place.googlePlaceId!=null) {
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.painterResource(com.google.android.libraries.places.R.drawable.googlemaps_logo_withdarkoutline),
                        "Google Maps",Modifier.height(20.dp))
                    Label("Informações públicas: Google Maps • Acessibilidade: Acessa Mogi",11,MogiColors.SecondaryText)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Label(place.categoryLabel, 12, MogiColors.SecondaryText, FontWeight.Medium, Modifier.background(MogiColors.Muted, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
                            if (place.isVerified) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                MainIcon("BadgeCheck", MogiColors.Green, 13.dp)
                                Label("Verificado", 11, MogiColors.Green, FontWeight.SemiBold)
                            }
                        }
                        Label(place.name, 20, weight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                        Label(listOf(place.neighborhood,place.distance).filter { it.isNotBlank() }.joinToString(" • "), 13, MogiColors.SecondaryText, modifier = Modifier.padding(top = 4.dp))
                    }
                    Column(Modifier.size(60.dp).background(hex(band.background), CircleShape).border(3.dp, hex(band.indicatorColor), CircleShape), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Label(if(place.scoreKnown) place.score.toString() else "—", 18, hex(band.indicatorColor), FontWeight.ExtraBold)
                        Label("/ 100", 9, hex(band.indicatorColor), FontWeight.Medium)
                    }
                }
                FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Label(if(place.scoreKnown) band.label else place.unratedLabel, 12, hex(band.textColor), FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        MainIcon("Star", MogiColors.Yellow, 12.dp, filled = true)
                        Label(if(place.ratingsKnown) "${place.totalRatings} avaliações" else "Quantidade não informada", 12, MogiColors.SecondaryText)
                    }
                }
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(MogiColors.Muted)) {
                    Box(Modifier.fillMaxWidth(place.score / 100f).fillMaxHeight().background(hex(band.indicatorColor), CircleShape))
                }
            }
            Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, hex("#E8E8E8"), RoundedCornerShape(16.dp))) {
                DetailInfoRow("MapPin", place.address, place.neighborhood,
                    onClick = if (place.remote && place.address.isNotBlank()) ({ onPending("Como chegar") }) else null)
                Box(Modifier.fillMaxWidth().height(1.dp).background(MogiColors.Muted))
                DetailInfoRow("Clock", place.hours.ifBlank { "Horário não informado" })
                Box(Modifier.fillMaxWidth().height(1.dp).background(MogiColors.Muted))
                DetailInfoRow("Phone", place.phone.ifBlank { "Telefone não informado" })
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).background(MogiColors.Blue)
                    .clickable(role = Role.Button, onClick = onChecklist).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    MainIcon("CheckSquare", Color.White, 18.dp)
                    Label("Avaliar Acessibilidade", 14, Color.White, FontWeight.SemiBold)
                }
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(MogiColors.PaleBlue).border(1.5.dp, MogiColors.Blue, RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button, onClick = onPhotos).semantics { contentDescription = "Adicionar fotos" }, contentAlignment = Alignment.Center) {
                    MainIcon("Camera", MogiColors.Blue)
                }
            }
            gallery()
            Label("Recursos de Acessibilidade", 15, weight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
            FeatureGroup(place, true)
            FeatureGroup(place, false)
            if (reviews.isNotEmpty()) {
                Label("Avaliações da comunidade", 15, weight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { reviews.forEach { ReviewCard(it) } }
            }
        }
    }
}

@Composable
private fun DetailInfoRow(icon: String, text: String, sub: String? = null, onClick: (() -> Unit)? = null) {
    val action = if (onClick == null) Modifier else Modifier.fillMaxWidth()
        .clickable(role = Role.Button, onClickLabel = "Como chegar", onClick = onClick)
    Row(action.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(MogiColors.PaleBlue, CircleShape), contentAlignment = Alignment.Center) { MainIcon(icon, MogiColors.Blue, 17.dp) }
        Column { Label(text); sub?.let { Label(it, 12, MogiColors.SecondaryText) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeatureGroup(place: Establishment, present: Boolean) {
    val features = place.features.filterValues { it == present }.keys.mapNotNull { featureLabels[it] }.let { if (present) it else it.take(4) }
    if (features.isEmpty()) return
    Column(Modifier.padding(bottom = if (present) 12.dp else 0.dp)) {
        Label(if (present) "DISPONÍVEL" else "NÃO DISPONÍVEL", 12, if (present) MogiColors.Green else MogiColors.Red, FontWeight.SemiBold, Modifier.padding(bottom = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            features.forEach { (label, emoji) ->
                Row(Modifier.background(hex(if (present) "#E6F4EA" else "#FCE8E6"), CircleShape)
                    .border(1.dp, hex(if (present) "#A8D5B5" else "#F5BEBC"), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Label(emoji, 13, Color.Black.copy(alpha = if (present) 1f else 0.5f))
                    Label(label, 12, hex(if (present) "#1B5E20" else "#C5221F"), FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun ReviewCard(review: CommunityReview) {
    val (label, color, background) = when (review.disability) {
        AccessibilityNeed.MOTOR -> Triple("Motora", MogiColors.Blue, MogiColors.PaleBlue)
        AccessibilityNeed.VISUAL -> Triple("Visual", MogiColors.Green, MogiColors.PaleGreen)
        AccessibilityNeed.AUDITORY -> Triple("Auditiva", MogiColors.Yellow, MogiColors.PaleYellow)
        null -> Triple("", MogiColors.SecondaryText, MogiColors.Background)
    }
    Row(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(16.dp)).border(1.dp, hex("#E8E8E8"), RoundedCornerShape(16.dp)).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).background(MogiColors.PaleBlue, CircleShape), contentAlignment = Alignment.Center) { Label(review.userInitials, 14, MogiColors.Blue, FontWeight.Bold) }
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Label(review.userName, 13, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Label(review.date, 11, MogiColors.DisabledText)
            }
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if(review.disability!=null) Label(label, 11, color, FontWeight.SemiBold, Modifier.background(background, RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 1.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(5) { MainIcon("Star", MogiColors.Yellow, 11.dp, filled = it < (review.score / 20f).roundToInt()) }
                }
            }
            Label(review.comment, 13, MogiColors.SecondaryText, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

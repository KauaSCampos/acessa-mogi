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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.acessamogi.app.model.Establishment
import com.acessamogi.app.model.PlaceCategory
import com.acessamogi.app.model.ScoreBand
import com.acessamogi.app.model.scoreBand
import com.acessamogi.app.model.unratedLabel
import com.acessamogi.app.ui.theme.MogiColors

@Composable
internal fun MapHomeScreen(state: MainUiState, categories: List<PlaceCategory>, places: List<Establishment>,
                           onCategory: (String) -> Unit, onPin: (String) -> Unit, onPending: (String) -> Unit, onEstablishment: (String) -> Unit, realMode: Boolean = false, vm: MainViewModel? = null) {
    // Keep the fixed header/map on portrait phones; allow the whole page to scroll on short windows.
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val compact = maxHeight < 600.dp || state.showFilters || !vm?.visibleSuggestions.isNullOrEmpty()
    val pageScroll = rememberScrollState()
    Column(Modifier.fillMaxSize().background(MogiColors.Background)
        .then(if (compact) Modifier.verticalScroll(pageScroll) else Modifier)) {
        Column(Modifier.fillMaxWidth().shadow(2.dp).background(Color.White).padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Label("♿", 20)
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Label("AcessaMogi", 12, MogiColors.SecondaryText)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MainIcon("MapPin", MogiColors.Text, 12.dp)
                        Label("Mogi das Cruzes, SP", 14, weight = FontWeight.SemiBold)
                    }
                }
                RoundAction("Bell", "Notificações") { onPending("Notificações") }
            }
            Row(Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(MogiColors.Muted)
                .then(if(realMode) Modifier else Modifier.clickable(role = Role.Button) { onPending("Busca pela barra do mapa") }).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MainIcon("Search", size = 18.dp)
                if(realMode && vm!=null) androidx.compose.foundation.text.BasicTextField(state.query,vm::updateQuery,
                    modifier=Modifier.weight(1f),singleLine=true, decorationBox={ inner ->
                        Box { if(state.query.isEmpty()) Label("Buscar estabelecimentos...",15,MogiColors.DisabledText); inner() }
                    }) else Label("Buscar estabelecimentos...", 15, MogiColors.DisabledText, modifier = Modifier.weight(1f))
                RoundAction("SlidersHorizontal", "Filtros de acessibilidade", 40.dp, MogiColors.Blue, Color.White, 15.dp) {
                    vm?.toggleFilters()
                }
            }
            if (state.showFilters && vm != null) {
                Column(Modifier.padding(top = 12.dp)) { AccessibilityFilterChips(state.selectedFilters, vm::toggleFilter) }
            }
            if(realMode && vm!=null) vm.visibleSuggestions.forEach { suggestion ->
                androidx.compose.material3.TextButton(onClick={vm.chooseSuggestion(suggestion.id)}) { Label(suggestion.label,13) }
            }
            Row(Modifier.padding(top = 12.dp, bottom = 4.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { cat ->
                    Chip(cat.label, state.mapCategory == cat.id, { onCategory(cat.id) }, hex(cat.color), hex(cat.background))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(310.dp).background(hex("#E8EAE6"))) {
            if(realMode && vm!=null) RealCityMap(vm) else CityMap(places.filter { it.mapPositionKnown }, state.selectedPlaceId, onPin, !realMode)
            Row(Modifier.align(Alignment.BottomStart).padding(14.dp).shadow(2.dp, RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                (listOf(MogiColors.Green to "Alta", MogiColors.Yellow to "Média", MogiColors.Red to "Baixa") +
                    if(realMode) listOf(MogiColors.Blue to "Sem nota") else emptyList()).forEach { (color, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(10.dp).background(color, CircleShape)); Label(label, 10, MogiColors.SecondaryText)
                    }
                }
            }
            if(!realMode) Box(Modifier.align(Alignment.BottomEnd).padding(14.dp).shadow(5.dp, CircleShape)) {
                RoundAction("Navigation", "Minha localização", 48.dp, Color.White, MogiColors.Blue, 22.dp) { onPending("Minha localização") }
            }
        }
        Column(Modifier.fillMaxWidth().then(if (compact) Modifier else Modifier.weight(1f).verticalScroll(rememberScrollState()))
            .shadow(3.dp, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(Color.White, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))) {
            Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp, 4.dp).background(MogiColors.Border, CircleShape))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Label("Perto de você", 15, weight = FontWeight.Bold)
                Label("${places.size} locais", 13, MogiColors.Blue, FontWeight.Medium)
            }
            if(realMode && places.isEmpty()) Label(when(vm?.nearbyState) {
                NearbyLoadState.LOADING -> "Buscando estabelecimentos próximos..."
                NearbyLoadState.ERROR -> vm.nearbyMessage ?: "Não foi possível consultar os estabelecimentos."
                NearbyLoadState.EMPTY -> "Nenhum estabelecimento encontrado nesta área e categoria."
                NearbyLoadState.RESULTS -> "Nenhum estabelecimento corresponde a esta seleção."
                else -> "Aguardando a localização ou a área do mapa."
            },13,if(vm?.nearbyState==NearbyLoadState.ERROR) MogiColors.Red else MogiColors.SecondaryText,
                modifier=Modifier.padding(horizontal=20.dp).padding(bottom=16.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                places.forEach { place -> NearbyCard(place, state.selectedPlaceId == place.id) { onEstablishment(place.id) } }
            }
        }
    }
    }
}

@Composable
internal fun NearbyCard(place: Establishment, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val band = place.scoreBand
    Column(modifier.width(190.dp).clip(RoundedCornerShape(16.dp)).background(if (selected) MogiColors.PaleBlue else MogiColors.Background)
        .border(1.5.dp, if (selected) MogiColors.Blue else hex("#E8E8E8"), RoundedCornerShape(16.dp))
        .clickable(role = Role.Button, onClick = onClick).padding(12.dp)) {
        PlacePhoto(place, place.name, Modifier.fillMaxWidth().height(90.dp))
        Row(Modifier.padding(top = 8.dp, bottom = 6.dp).background(hex(band.background), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(7.dp).background(hex(band.indicatorColor), CircleShape))
            Label(if(place.scoreKnown) "${place.score}% — ${band.label.replace(" acessibilidade", "")}" else place.unratedLabel, 11, hex(band.textColor), FontWeight.SemiBold, maxLines = 1)
        }
        Label(place.name, 13, weight = FontWeight.Bold, maxLines = 2, minLines = 2)
        Label(place.categoryLabel, 11, MogiColors.SecondaryText, modifier = Modifier.padding(top = 2.dp), maxLines = 1)
        // Separate, reserved line: the distance must not compete with a long category.
        Label(place.distance, 11, MogiColors.SecondaryText, maxLines = 2, minLines = 2)
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MainIcon("Star", MogiColors.Yellow, 11.dp, filled = true)
            Label(if(place.ratingsKnown) "${place.totalRatings} avaliações" else "Quantidade não informada", 11, MogiColors.SecondaryText, maxLines = 1)
        }
    }
}

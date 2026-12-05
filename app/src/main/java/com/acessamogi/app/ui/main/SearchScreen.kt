package com.acessamogi.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acessamogi.app.model.SearchPresentation
import com.acessamogi.app.model.Establishment
import com.acessamogi.app.model.PlaceCategory
import com.acessamogi.app.ui.theme.MogiColors
import com.acessamogi.app.ui.theme.Roboto

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchScreen(state: MainUiState, categories: List<PlaceCategory>, results: List<Establishment>,
                          onQuery: (String) -> Unit, onCategory: (String) -> Unit,
                          onToggleFilters: () -> Unit, onFilter: (String) -> Unit, onEstablishment: (String) -> Unit,
                          recentSearches: List<String> = emptyList(), realMode: Boolean = false, vm: MainViewModel? = null) {
    Column(Modifier.fillMaxSize().background(MogiColors.Background)) {
        Column(Modifier.fillMaxWidth().shadow(if (state.showFilters) 0.dp else 2.dp).background(Color.White)
            .padding(horizontal = 16.dp).padding(top = 16.dp, bottom = if (state.showFilters) 0.dp else 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min = 48.dp).background(MogiColors.Muted, CircleShape)
                    .border(2.dp, if (state.query.isNotEmpty()) MogiColors.Blue else Color.Transparent, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MainIcon("Search", size = 18.dp)
                    BasicTextField(state.query, onQuery, Modifier.weight(1f).semantics { contentDescription = "Campo de busca" }, singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Roboto, fontSize = 15.sp, color = MogiColors.Text),
                        decorationBox = { inner ->
                            Box { if (state.query.isEmpty()) Label("Buscar local ou bairro...", 15, MogiColors.DisabledText); inner() }
                        })
                    if (state.query.isNotEmpty()) Box(Modifier.size(24.dp).clickable(role = Role.Button) { onQuery("") }
                        .semantics { contentDescription = "Limpar busca" }, contentAlignment = Alignment.Center) { MainIcon("X", size = 16.dp) }
                }
                Box {
                    val active = state.selectedFilters.isNotEmpty()
                    Box(Modifier.size(48.dp).clip(CircleShape).background(if (active) MogiColors.PaleBlue else MogiColors.Muted)
                        .border(2.dp, if (active) MogiColors.Blue else Color.Transparent, CircleShape)
                        .clickable(role = Role.Button, onClick = onToggleFilters)
                        .semantics { contentDescription = "Filtros de acessibilidade" }, contentAlignment = Alignment.Center) {
                        MainIcon("SlidersHorizontal", if (active) MogiColors.Blue else MogiColors.SecondaryText)
                    }
                    if (active) Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(18.dp).background(MogiColors.Blue, CircleShape), contentAlignment = Alignment.Center) {
                        Label(state.selectedFilters.size.toString(), 10, Color.White, FontWeight.Bold)
                    }
                }
            }
            if(realMode) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.google.android.libraries.places.R.drawable.googlemaps_logo_withdarkoutline),
                    "Google Maps",Modifier.height(20.dp))
            }
            if (state.searchCategory != "all") {
                val category = categories.find { it.id == state.searchCategory }
                if (category != null) Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Todos", false, { onCategory("all") })
                    Chip(category.label, true, { onCategory(category.id) }, hex(category.color), hex(category.background))
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (state.showFilters) {
                Column(Modifier.fillMaxWidth().shadow(2.dp).background(Color.White).padding(horizontal = 16.dp)) {
                    AccessibilityFilterChips(state.selectedFilters, onFilter)
                    Spacer(Modifier.height(12.dp))
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                val showResults = state.query.isNotBlank() || state.searchCategory != "all" ||
                    state.selectedFilters.isNotEmpty() || state.browsingArea
                if (state.query.isBlank() && state.searchCategory == "all") {
                    Label("Categorias", 15, weight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        categories.drop(1).chunked(4).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { cat ->
                                    val active = state.searchCategory == cat.id
                                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (active) hex(cat.background) else Color.White)
                                        .border(1.5.dp, if (active) hex(cat.color) else hex("#E8E8E8"), RoundedCornerShape(16.dp))
                                        .clickable(role = Role.Checkbox) { onCategory(cat.id) }.semantics { selected = active }
                                        .padding(horizontal = 4.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(Modifier.size(44.dp).background(hex(cat.background), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                            MainIcon(cat.icon, hex(cat.color), 22.dp, stroke = 1.8f)
                                        }
                                        Label(cat.label, 10, if (active) hex(cat.color) else MogiColors.SecondaryText, FontWeight.Medium,
                                            Modifier.padding(top = 8.dp), androidx.compose.ui.text.style.TextAlign.Center)
                                    }
                                }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    if (recentSearches.isNotEmpty()) Label("Buscas recentes", 15, weight = FontWeight.Bold, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
                    recentSearches.forEach { query ->
                        Column {
                            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onQuery(query) }.padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(36.dp).background(MogiColors.Muted, CircleShape), contentAlignment = Alignment.Center) { MainIcon("Search", MogiColors.DisabledText, 16.dp) }
                                Label(query, modifier = Modifier.weight(1f)); MainIcon("ChevronRight", MogiColors.DisabledText, 16.dp)
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(MogiColors.Muted))
                        }
                    }
                }
                if (showResults) {
                    val suggestions = vm?.visibleSuggestions.orEmpty()
                    suggestions.filter { suggestion -> results.none { it.id == suggestion.id } }.forEach { suggestion ->
                        androidx.compose.material3.TextButton(onClick = { vm?.chooseSuggestion(suggestion.id) }) { Label(suggestion.label, 13) }
                    }
                    val plural = if (results.size == 1) "" else "s"
                    val summary = when {
                        state.query.isBlank() && vm?.nearbyState == NearbyLoadState.LOADING -> "Buscando estabelecimentos próximos…"
                        results.isEmpty() && suggestions.isNotEmpty() -> "Selecione um local ou bairro acima."
                        results.isEmpty() && state.selectedFilters.isNotEmpty() -> "Nenhum local encontrado com os recursos confirmados."
                        else -> "${results.size} resultado$plural encontrado$plural"
                    }
                    Label(summary, 13, MogiColors.SecondaryText, modifier = Modifier.padding(top = 16.dp, bottom = 12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        results.forEach { place -> ResultCard(place) { onEstablishment(place.id) } }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccessibilityFilterChips(selected: Set<String>, onFilter: (String) -> Unit) {
    Label("FILTRAR POR RECURSO", 12, MogiColors.SecondaryText, FontWeight.SemiBold, Modifier.padding(bottom = 8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchPresentation.accessibilityFilters.forEach { (id, label) ->
            Chip(label, id in selected, { onFilter(id) }, height = 32.dp, textSize = 12)
        }
    }
    Spacer(Modifier.height(12.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultCard(place: Establishment, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White)
        .border(1.5.dp, hex("#E8E8E8"), RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PlacePhoto(place, place.name, Modifier.size(64.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Label(place.name, 14, weight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if(place.scoreKnown) ScoreCircle(place.score, 36.dp, border = false) else Label("—", 16, MogiColors.SecondaryText)
            }
            Label("${place.categoryLabel} • ${place.neighborhood}", 12, MogiColors.SecondaryText, modifier = Modifier.padding(top = 2.dp))
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MainIcon("MapPin", MogiColors.DisabledText, 11.dp); Label(place.distance, 11, MogiColors.DisabledText)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MainIcon("Star", MogiColors.Yellow, 11.dp, filled = true); Label(if(place.ratingsKnown) place.totalRatings.toString() else "—", 11, MogiColors.DisabledText)
                }
                if (place.isVerified) VerifiedBadge()
            }
        }
    }
}

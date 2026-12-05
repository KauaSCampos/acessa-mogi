package com.acessamogi.app.ui.main

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.acessamogi.app.ui.theme.AcessaMogiTheme
import com.acessamogi.app.ui.theme.MogiColors

@Composable
fun MainRoute() {
    val context = LocalContext.current
    val owner = context as ComponentActivity
    val viewModel = remember(owner) { ViewModelProvider(owner)[MainViewModel::class.java] }
    val onPending: (String) -> Unit = { feature ->
        Toast.makeText(context, "$feature: implementação pendente.", Toast.LENGTH_SHORT).show()
    }
    MainContent(viewModel, onPending = onPending)
}

@Composable
internal fun MainContent(
    viewModel: MainViewModel,
    photoActions: PhotoActions = rememberPhotoActions(viewModel),
    assessmentPhotoActions: AssessmentPhotoActions? = null,
    onPending: (String) -> Unit,
) {
    PlacePhotosHost(viewModel) { MainBody(viewModel, photoActions, assessmentPhotoActions, onPending) }
}

@Composable
private fun MainBody(viewModel: MainViewModel, photoActions: PhotoActions, assessmentPhotoActions: AssessmentPhotoActions?,
                     onPending: (String) -> Unit) {
    val state = viewModel.uiState
    if(viewModel.isReal && (state.tab==MainTab.MAP || state.tab==MainTab.SEARCH)) UserDistanceLocation(viewModel)
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val screenStates = rememberSaveableStateHolder()
    val detail = viewModel.detailPlace
    BackHandler(enabled = detail != null) { viewModel.navigateBack() }
    val photos = viewModel.photoFlow.state
    if (detail != null && photos != null) {
        PhotoRoute(viewModel, detail, photos, photoActions)
        return
    }
    val checklist = viewModel.checklist
    if (detail != null && checklist != null) {
        ChecklistScreen(detail, checklist, viewModel::toggleCriterion, viewModel::toggleChecklistSection,
            viewModel::updateAssessmentNote, viewModel::completeChecklistLocally,
            viewModel::closeChecklist, viewModel::finishChecklistConfirmation) {
            if (assessmentPhotoActions != null) AssessmentAttachments(viewModel, checklist, assessmentPhotoActions)
        }
        return
    }
    if (detail != null) {
        screenStates.SaveableStateProvider("detail:${detail.id}") {
            EstablishmentDetailScreen(detail, viewModel.detailReviews, viewModel::closeEstablishment,
                onPending, viewModel::openChecklist, viewModel::openPhotos) {
                if (viewModel.isReal) EstablishmentGallery(viewModel, detail)
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().background(MogiColors.Background)) {
        if(viewModel.placesRepository!=null && (state.tab==MainTab.MAP || state.tab==MainTab.SEARCH)) {
            viewModel.placesMessage?.let { Label(it,12,modifier=Modifier.padding(horizontal=16.dp)) }
        }
        AnimatedContent(state.tab, Modifier.weight(1f),
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) }, label = "Abas principais") { tab ->
            screenStates.SaveableStateProvider(tab.name) {
            when (tab) {
                MainTab.MAP -> MapHomeScreen(state, viewModel.categories, viewModel.visibleMapPlaces, viewModel::selectMapCategory, viewModel::selectPin, onPending, viewModel::openEstablishment, viewModel.isReal, viewModel)
                MainTab.SEARCH -> SearchScreen(state, viewModel.categories, viewModel.searchResults, viewModel::updateQuery,
                    viewModel::toggleSearchCategory, viewModel::toggleFilters, viewModel::toggleFilter, viewModel::openEstablishment, viewModel.recentSearches, viewModel.placesRepository!=null, viewModel)
                MainTab.HISTORY -> HistoryScreen(viewModel.profile, viewModel.contributions)
                MainTab.PROFILE -> ProfileScreen(viewModel.profile, onPending)
            }
            }
        }
        BottomNavBar(state.tab) { tab ->
            focus.clearFocus(); keyboard?.hide()
            viewModel.selectTab(tab)
        }
    }
}

@Composable
private fun BottomNavBar(active: MainTab, onChange: (MainTab) -> Unit) {
    Column(Modifier.fillMaxWidth().shadow(3.dp).background(Color.White)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(MogiColors.Border))
        Row(Modifier.fillMaxWidth().height(62.dp).selectableGroup()) {
            MainTab.entries.forEach { tab ->
                val selected = active == tab
                val color = if (selected) MogiColors.Blue else MogiColors.SecondaryText
                val icon = when (tab) { MainTab.MAP -> "Map"; MainTab.SEARCH -> "Search"; MainTab.HISTORY -> "History"; MainTab.PROFILE -> "User" }
                Box(Modifier.weight(1f).fillMaxHeight().selectable(selected, role = Role.Tab, onClick = { onChange(tab) }), contentAlignment = Alignment.Center) {
                    if (selected) Box(Modifier.align(Alignment.TopCenter).padding(top = 6.dp).size(56.dp, 32.dp).background(MogiColors.PaleBlue, CircleShape))
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MainIcon(icon, color, 22.dp, stroke = if (selected) 2.2f else 1.8f)
                        Label(tab.label, 11, color, if (selected) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 760)
@Composable
private fun MainPreview() {
    val viewModel = remember { MainViewModel() }
    AcessaMogiTheme { MainContent(viewModel, PhotoActions({}, {}, {})) {} }
}

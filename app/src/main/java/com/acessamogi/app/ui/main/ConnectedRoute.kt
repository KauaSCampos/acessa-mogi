package com.acessamogi.app.ui.main

import androidx.activity.ComponentActivity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import com.acessamogi.app.AcessaMogiApplication
import com.acessamogi.app.BuildConfig
import com.acessamogi.app.data.places.GooglePlacesRepository
import com.acessamogi.app.auth.*
import com.acessamogi.app.data.*
import com.acessamogi.app.model.AccessibilityNeed
import com.acessamogi.app.ui.setup.*
import com.acessamogi.app.ui.theme.MogiColors
import com.acessamogi.app.navigation.StartupDestination
import com.acessamogi.app.ui.auth.AuthEntryScreen
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith

private class ConnectedMainViewModelFactory(
    private val app: AcessaMogiApplication,
    private val repository: AppRepository,
    private val auth: AuthRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        val preferences = app.getSharedPreferences("history_place_display_names", android.content.Context.MODE_PRIVATE)
        val historyNames = HistoryPlaceNames(preferences.all.mapNotNull { (id, name) ->
            (name as? String)?.let { id to it }
        }.toMap()) { id, name -> preferences.edit().putString(id, name).apply() }
        return MainViewModel(repository, auth,
            GooglePlacesRepository(app, BuildConfig.GOOGLE_MAPS_API_KEY),
            extras.createSavedStateHandle(),
            historyNames,
        ) { directoryId, images -> AndroidTemporaryPhotoStorage(app, directoryId, images) } as T
    }
}

@Composable
fun ConnectedRoute() {
    val owner=LocalContext.current as ComponentActivity
    val app=owner.application as AcessaMogiApplication
    val onboarding=remember(app) { app.onboarding }
    val presentation by onboarding.state.collectAsState()
    val setup=remember(owner) { ViewModelProvider(owner)[SetupViewModel::class.java] }
    val authFlow=remember(owner) { try { app.authFlow } catch (_: Exception) { null } }
    val vm=remember(owner) {
        val repo=try { app.dataRepository } catch (_: Exception) { null }
        val auth=try { app.authRepository } catch (_: Exception) { null }
        if (repo == null || auth == null) null else
            ViewModelProvider(owner, ConnectedMainViewModelFactory(app, repo, auth))["real-main", MainViewModel::class.java]
    }
    // After process recreation, register only when the account draft can receive a pending result.
    val photoActions = if (vm?.canReceivePhotoResults == true) rememberPhotoActions(vm) else null
    val assessmentPhotoActions = if (vm?.canReceivePhotoResults == true) rememberAssessmentPhotoActions(vm) else null
    setup.bindAccount(if(vm?.dataProblem==DataProblem.SESSION) null else (vm?.authState as? AuthState.SignedIn)?.userId)
    LaunchedEffect(vm?.authState) { vm?.authState?.let(onboarding::authenticated) }
    Column(Modifier.fillMaxSize().background(MogiColors.Background).safeDrawingPadding().imePadding()) {
        if(vm==null || authFlow==null) {
            Text("Configure e habilite a autenticação e os dados de teste em local.properties. Nenhum dado demonstrativo será usado neste modo.",Modifier.padding(24.dp))
            return@Column
        }
        val destination=vm.startupDestination
        if(destination==StartupDestination.SESSION_LOADING || destination==StartupDestination.LOGIN) {
            if(destination==StartupDestination.SESSION_LOADING) CircularProgressIndicator(Modifier.padding(24.dp))
            else AnimatedContent(
                targetState=!presentation.complete && onboarding.shouldPresent(vm.authState),
                transitionSpec={slideInHorizontally(tween(300)) { it } togetherWith fadeOut(tween(200))},
                label="Apresentação antes da autenticação",
            ) { showPresentation ->
                if(showPresentation) Column(Modifier.fillMaxSize()) {
                    if(presentation.saveFailed) Text("Não foi possível salvar a conclusão. Tente continuar novamente.",Modifier.padding(16.dp),color=MogiColors.Red)
                    OnboardingScreen(presentation.slide,onboarding::next,onboarding::skip)
                } else AuthEntryScreen(authFlow,app.googleAuth,vm.authProblem,vm.authBusy)
            }
            return@Column
        }
        RemoteStatus(vm)
        if(destination==StartupDestination.DATA_LOADING || destination==StartupDestination.DATA_ERROR) {
            if(destination==StartupDestination.DATA_LOADING) CircularProgressIndicator(Modifier.padding(24.dp))
            return@Column
        }
        if(destination==StartupDestination.PROFILE_SETUP) {
            // Presentation belongs before authentication; profile starts at NAME in connected mode.
            setup.skipOnboarding()
            setup.suggestName((vm.authState as? AuthState.SignedIn)?.profileName)
            val state=setup.uiState
            ProfileSetupScreen(state,{if(!vm.savingProfile) setup.updateName(it)},{if(!vm.savingProfile) setup.toggleNeed(it)}) {
                if(state.stage==SetupStage.NAME) setup.continueProfile()
                else if(!vm.savingProfile) vm.saveProfile(ProfileEdit(state.name,vm.profile.username,state.needs))
            }
        } else if (photoActions != null) {
            var panel by rememberSaveable { mutableStateOf<String?>(null) }
            Box(Modifier.weight(1f)) {
                MainContent(vm, photoActions, assessmentPhotoActions) { feature ->
                    when(feature) {
                        "Editar perfil" -> vm.editingProfile=true
                        "Compartilhar", "Como chegar" -> {
                            val place = vm.detailPlace
                            if (place != null) {
                                val directions = feature == "Como chegar"
                                val url = Uri.parse(if (directions) "https://www.google.com/maps/dir/" else "https://www.google.com/maps/search/")
                                    .buildUpon().appendQueryParameter("api", "1")
                                    .appendQueryParameter(if (directions) "destination" else "query", place.address.ifBlank { place.name })
                                place.googlePlaceId?.let {
                                    url.appendQueryParameter(if (directions) "destination_place_id" else "query_place_id", it)
                                }
                                val link = url.build()
                                val intent = if (directions) Intent(Intent.ACTION_VIEW, link) else Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).setType("text/plain")
                                        .putExtra(Intent.EXTRA_TEXT, "${place.name}\n$link"), feature)
                                try { owner.startActivity(intent) }
                                catch (_: ActivityNotFoundException) { vm.notice = "Nenhum aplicativo disponível para esta ação." }
                            }
                        }
                        "Busca pela barra do mapa" -> vm.selectTab(MainTab.SEARCH)
                        else -> panel = feature
                    }
                }
            }
            panel?.let { title ->
                ProfileOptions(title, vm, { panel = null }, { panel = it }) {
                    try {
                        owner.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, owner.packageName))
                    } catch (_: ActivityNotFoundException) {
                        vm.notice = "O Android não disponibilizou os ajustes de notificação."
                    }
                }
            }
        }
        if(vm.editingProfile) ProfileEditor(vm)
    }
}

@Composable
internal fun RemoteStatus(vm: MainViewModel) {
    val problem=vm.dataProblem
    if(vm.loadingData || vm.savingProfile || vm.authBusy || vm.checklist?.loading==true || vm.checklist?.sending==true) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(problem!=null) {
        Text(when(problem) {
            DataProblem.NETWORK -> "Sem conexão. Os dados exibidos podem estar desatualizados."
            DataProblem.UNKNOWN_DELIVERY -> "Não foi possível confirmar a operação. Tente novamente com os mesmos dados; não há confirmação de novos pontos."
            DataProblem.SESSION -> "Sessão expirada. Entre novamente."
            DataProblem.CONFLICT -> "A avaliação ou perfil foi alterado. Recarregue antes de editar novamente."
            DataProblem.PERMISSION -> "Operação não autorizada."
            DataProblem.INVALID -> "Dados inválidos. Confira o nome de usuário e as respostas."
            DataProblem.SERVER -> "Serviço temporariamente indisponível."
            DataProblem.QUOTA -> "Limite de requisições atingido. Aguarde antes de tentar novamente."
            DataProblem.CONTRACT -> "Não foi possível carregar os dados com segurança."
        },Modifier.padding(horizontal=16.dp,vertical=8.dp),color=MogiColors.Red)
        TextButton(onClick=vm::retryData,enabled=!vm.loadingData && !vm.savingProfile && vm.checklist?.sending!=true) { Text("Recarregar / tentar novamente") }
    }
    vm.notice?.let { text ->
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp)) {
            Text(text,Modifier.weight(1f)); TextButton(onClick={vm.notice=null}) { Text("Fechar") }
        }
    }
}

@Composable
private fun ProfileEditor(vm: MainViewModel) {
    var name by rememberSaveable { mutableStateOf(vm.profile.name) }
    var username by rememberSaveable { mutableStateOf(vm.profile.username) }
    var needNames by rememberSaveable { mutableStateOf(ArrayList(vm.profile.needs.map { it.name })) }
    AlertDialog(onDismissRequest={if(!vm.savingProfile) vm.editingProfile=false},title={Text("Editar perfil")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name,{name=it},label={Text("Nome")},enabled=!vm.savingProfile)
            OutlinedTextField(username,{username=it},label={Text("Nome de usuário (@)")},enabled=!vm.savingProfile)
            AccessibilityNeed.entries.forEach { need ->
                val label=when(need) { AccessibilityNeed.MOTOR -> "Deficiência Motora"; AccessibilityNeed.VISUAL -> "Deficiência Visual"; AccessibilityNeed.AUDITORY -> "Deficiência Auditiva" }
                Row { Checkbox(need.name in needNames,{ checked ->
                    needNames = ArrayList(if (checked) needNames + need.name else needNames - need.name)
                },enabled=!vm.savingProfile,
                    modifier=Modifier.semantics { contentDescription=label })
                    Text(label,Modifier.padding(top=12.dp)) }
            }
            if(vm.savingProfile) LinearProgressIndicator()
            if(vm.dataProblem!=null) Text(when (vm.dataProblem) {
                DataProblem.CONFLICT -> "Este nome de usuário já está em uso."
                DataProblem.INVALID -> "Use @ seguido de 3 a 40 letras, números, pontos ou sublinhados."
                else -> "Não foi possível confirmar a atualização. Tente salvar novamente."
            },color=MogiColors.Red)
        }
    },confirmButton={TextButton(onClick={
        val needs = AccessibilityNeed.entries.filter { it.name in needNames }.toSet()
        val handle = username.trim().let { if (it.isBlank() || it.startsWith("@")) it else "@$it" }
        vm.saveProfile(ProfileEdit(name,handle,needs))
    },enabled=!vm.savingProfile && name.isNotBlank()) { Text("Salvar") }},
        dismissButton={TextButton(onClick={vm.editingProfile=false},enabled=!vm.savingProfile) { Text("Cancelar") }})
}

@Composable
private fun ProfileOptions(title: String, vm: MainViewModel, close: () -> Unit,
                           open: (String) -> Unit, notificationSettings: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (title) {
                    "Conquistas" -> {
                        if (vm.profile.achievementProgress.isEmpty()) Text("Nenhuma conquista cadastrada.")
                        vm.profile.achievementProgress.forEach { progress ->
                            Text("${progress.badge.emoji} ${progress.badge.label}")
                            Text(when {
                                progress.unlocked -> "Desbloqueada"
                                progress.assessments != null -> "${progress.assessments.first} de ${progress.assessments.second} avaliações"
                                else -> "Bloqueada"
                            }, color = MogiColors.SecondaryText)
                        }
                    }
                    "Configurações" -> {
                        TextButton(onClick = { close(); vm.editingProfile = true }) { Text("Preferências de acessibilidade") }
                        TextButton(onClick = { open("Notificações") }) { Text("Notificações") }
                        TextButton(onClick = { open("Privacidade e dados") }) { Text("Privacidade e dados") }
                    }
                    "Notificações" -> Text("As permissões de notificação são gerenciadas pelo Android.")
                    "Privacidade e dados" -> {
                        (vm.authState as? AuthState.SignedIn)?.email?.let { Text("E-mail da conta\n$it") }
                        Text("Seu perfil e suas preferências de acessibilidade são vinculados à sua conta. Os anexos da avaliação ficam disponíveis para você. Fotos enviadas pelo botão do estabelecimento podem ser vistas na galeria.")
                    }
                    "Ajuda e suporte" -> {
                        Text("Use o Mapa ou a Busca para abrir um estabelecimento. Em Avaliar Acessibilidade, marque os recursos que encontrou e, se quiser, inclua observações e fotos.")
                        Text("Abra o Histórico para consultar suas avaliações, fotos publicadas e pontos.")
                    }
                    "Sair da conta" -> Text("Deseja encerrar sua sessão neste aparelho?")
                }
            }
        },
        confirmButton = {
            when (title) {
                "Sair da conta" -> TextButton(onClick = { close(); vm.logout() }) { Text("Sair") }
                "Notificações" -> TextButton(onClick = notificationSettings) { Text("Abrir ajustes do Android") }
                "Privacidade e dados" -> TextButton(onClick = { close(); vm.editingProfile = true }) { Text("Editar perfil") }
                else -> TextButton(onClick = close) { Text("Fechar") }
            }
        },
        dismissButton = {
            if (title in setOf("Sair da conta", "Notificações", "Privacidade e dados")) {
                TextButton(onClick = close) { Text(if (title == "Sair da conta") "Cancelar" else "Fechar") }
            }
        },
    )
}

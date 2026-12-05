package com.acessamogi.app.ui.main

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.core.os.bundleOf
import android.os.Bundle
import com.acessamogi.app.data.MockRepository
import com.acessamogi.app.data.TemporaryPhotoStorage
import com.acessamogi.app.data.*
import com.acessamogi.app.auth.*
import com.acessamogi.app.navigation.StartupPolicy
import com.acessamogi.app.model.*
import java.util.UUID
import com.acessamogi.app.data.places.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext

enum class MainTab(val label: String) { MAP("Mapa"), SEARCH("Buscar"), HISTORY("Histórico"), PROFILE("Perfil") }
enum class NearbyLoadState { IDLE, LOADING, RESULTS, EMPTY, ERROR }
data class MainUiState(
    val detailPlaceId: String? = null,
    val tab: MainTab = MainTab.MAP,
    val mapCategory: String = "all",
    val selectedPlaceId: String? = null,
    val query: String = "",
    val searchCategory: String = "all",
    val selectedFilters: Set<String> = emptySet(),
    val showFilters: Boolean = false,
    val browsingArea: Boolean = false,
) : java.io.Serializable

private const val PHOTO_DRAFT_STATE = "photoDraft"

internal data class SavedPhotoDraft(
    val owner: String,
    val navigation: MainUiState,
    val place: Establishment,
    val draft: PhotoFlowState,
    val directoryId: String?,
) : java.io.Serializable

class MainViewModel(
    private val repository: AppRepository? = null,
    private val auth: AuthRepository? = null,
    val placesRepository: PlacesRepository? = null,
    private val savedState: SavedStateHandle? = null,
    private val historyPlaceNames: HistoryPlaceNames = HistoryPlaceNames(),
    private val restorePhotoStorage: ((String, List<LocalPhotoImage>) -> AndroidTemporaryPhotoStorage)? = null,
) : ViewModel() {
    internal val mapLocation = MapLocationCoordinator()
    var userLocation by mutableStateOf<GeoPoint?>(null)
        private set
    internal var distancePermissionGranted by mutableStateOf(false)
        private set
    fun setDistancePermission(granted: Boolean) {
        distancePermissionGranted=granted
        if(!granted) userLocation=null
    }
    fun updateUserLocation(point: GeoPoint?) {
        // A missing/newly unavailable fix does not invalidate the last real position.
        // Only an explicit permission loss clears it (setDistancePermission).
        if(distancePermissionGranted && PlaceDistance.valid(point)) userLocation=point
    }
    var nearbyState by mutableStateOf(NearbyLoadState.IDLE)
        private set
    var nearbyMessage by mutableStateOf<String?>(null)
        private set
    internal var mapVisit by mutableStateOf(0)
        private set
    var discovered by mutableStateOf<List<Establishment>>(emptyList())
        private set
    var suggestions by mutableStateOf<List<PlaceSuggestion>>(emptyList())
        private set
    var placesMessage by mutableStateOf<String?>(null)
        private set
    var center by mutableStateOf(GeoPoint.MOGI)
        private set
    private var searchJob: Job? = null
    private var nearbyJob: Job? = null
    private var lastArea: String? = null
    private var pendingArea: String? = null
    private var lastRequestAt = 0L
    private var selectionGeneration = 0
    private var recentQueries by mutableStateOf<List<String>>(emptyList())
    private var suggestionFeatures by mutableStateOf<Map<String, Map<String, Boolean>>>(emptyMap())
    private val areaTypes = setOf("neighborhood", "sublocality", "sublocality_level_1", "sublocality_level_2",
        "sublocality_level_3", "sublocality_level_4", "sublocality_level_5", "locality")
    private fun PlaceSuggestion.isAreaSearch() = uiState.tab == MainTab.SEARCH && types.any { it in areaTypes }

    val visibleSuggestions get() = suggestions.filter {
        it.isAreaSearch() || SearchPresentation.matchesFeatures(uiState.selectedFilters, suggestionFeatures[it.id].orEmpty())
    }

    fun moveMap(point: GeoPoint) {
        center=point
        val category = if (uiState.tab == MainTab.SEARCH) uiState.searchCategory else uiState.mapCategory
        val key="${(point.latitude*500).toInt()}:${(point.longitude*500).toInt()}:$category"
        if(key==lastArea || (key==pendingArea && nearbyJob?.isActive==true)) return
        nearbyJob?.cancel()
        pendingArea=key
        nearbyState=NearbyLoadState.LOADING
        nearbyMessage=null
        nearbyJob=photoWorkScope.launch {
            delay(800)
            delay((5000-(System.currentTimeMillis()-lastRequestAt)).coerceAtLeast(0))
            if(placesRepository?.configured!=true) {
                nearbyState=NearbyLoadState.ERROR
                nearbyMessage="API do Google não configurada."
                placesMessage=nearbyMessage
                return@launch
            }
            lastRequestAt=System.currentTimeMillis()
            try {
                val result=placesRepository.nearby(point,category)
                result.forEach(historyPlaceNames::remember)
                lastArea=key
                discovered=(result + discovered.filter { it.id==uiState.detailPlaceId || it.id==uiState.selectedPlaceId }).distinctBy { it.id }
                placesMessage=if(result.isEmpty()) "Nenhum estabelecimento encontrado." else null
                nearbyState=if(result.isEmpty()) NearbyLoadState.EMPTY else NearbyLoadState.RESULTS
                nearbyMessage=placesMessage
                val owner=accountId
                if(owner!=null && result.isNotEmpty()) {
                    try {
                        val ids = result.mapNotNull { it.googlePlaceId }
                        val summaries=repository!!.googleSummaries(owner,ids)
                        if(accountId==owner) discovered=discovered.map { place ->
                            val stats=summaries[place.googlePlaceId]
                            if(stats==null) place.copy(ratingsKnown=true) else place.copy(internalId=stats.internalId,score=stats.score ?: 0,
                                scoreKnown=stats.score!=null,totalRatings=stats.ratings,ratingsKnown=true)
                        }
                        val features = repository.googleFeatures(owner, ids)
                        if (accountId == owner) discovered = discovered.map { place ->
                            if (place.googlePlaceId in ids) place.copy(features = features[place.googlePlaceId].orEmpty()) else place
                        }
                    } catch(e: Exception) { if(e is CancellationException) throw e; dataProblem=problem(e) }
                }
            } catch(e: Exception) {
                if(e is CancellationException) throw e
                lastArea=null
                discovered=emptyList()
                nearbyState=NearbyLoadState.ERROR
                nearbyMessage=placesError(e)
                placesMessage=nearbyMessage
            }
        }
    }
    private fun placesError(e: Exception): String = when(e) {
        is java.io.IOException -> "Sem internet. Tente novamente."
        is com.google.android.gms.common.api.ApiException -> when(e.statusCode) {
            7 -> "Sem internet. Tente novamente."
            8, 9010 -> "Serviço Google indisponível ou limite de consultas atingido."
            else -> "Falha no Google Places. Confira chave, restrições e cota (código ${e.statusCode})."
        }
        else -> "Não foi possível consultar o Google Places."
    }
    fun chooseSuggestion(id: String) {
        if (uiState.selectedFilters.isNotEmpty() && visibleSuggestions.none { it.id == id }) return
        val generation=++selectionGeneration
        searchJob?.cancel()
        photoWorkScope.launch {
            try {
                val details=placesRepository?.details(id) ?: return@launch
                if(generation!=selectionGeneration) return@launch
                val areaCenter = details.latitude?.let { lat -> details.longitude?.let { GeoPoint(lat, it) } }
                    ?.takeIf { details.googleTypes.any { it in areaTypes } }
                val features = suggestionFeatures[id].orEmpty()
                if (areaCenter == null && !SearchPresentation.matchesFeatures(uiState.selectedFilters, features)) return@launch
                val query = uiState.query.trim()
                if (query.isNotEmpty()) recentQueries = (listOf(query) + recentQueries).distinct().take(5)
                suggestions=emptyList()
                placesMessage = null
                if (areaCenter != null) {
                    uiState = uiState.copy(query = "", selectedPlaceId = null, browsingArea = true)
                    moveMap(areaCenter)
                    return@launch
                }
                val place = details.copy(features = suggestionFeatures[id]
                    ?: discovered.firstOrNull { it.id == id }?.features.orEmpty())
                discovered=(listOf(place)+discovered).distinctBy { it.id }
                place.latitude?.let { lat -> place.longitude?.let { center=GeoPoint(lat,it) } }
                selectPin(place.id)
                if(uiState.tab==MainTab.SEARCH) openEstablishment(place.id)
            } catch(e: Exception) { if(e is CancellationException) throw e; placesMessage=placesError(e) }
        }
    }
    val isReal: Boolean get() = repository != null
    val startupDestination get() = StartupPolicy.destination(authState,snapshot!=null,loadingData,needsProfileSetup,dataProblem)
    var authState by mutableStateOf<AuthState>(AuthState.Initializing)
        private set
    var snapshot by mutableStateOf<AppSnapshot?>(null)
        private set
    var needsProfileSetup by mutableStateOf<Boolean?>(null)
        private set
    var dataProblem by mutableStateOf<DataProblem?>(null)
        private set
    var loadingData by mutableStateOf(false)
        private set
    var savingProfile by mutableStateOf(false)
        private set
    var editingProfile by mutableStateOf(false)
    var notice by mutableStateOf<String?>(null)
    var authBusy by mutableStateOf(false)
        private set
    var authProblem by mutableStateOf<AuthFailure?>(null)
        private set
    private var accountScope: CoroutineScope? = null
    private var accountId by mutableStateOf<String?>(null)
    internal val canReceivePhotoResults get() = accountId != null
    private var epoch = 0
    private var loadGeneration = 0
    private var checklistGeneration = 0
    private var pendingCommand: AssessmentCommand? = null
    private var remoteReviews by mutableStateOf<List<CommunityReview>>(emptyList())
    var uiState by mutableStateOf(MainUiState())
        private set
    internal val photoWorkScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    internal val placePhotos by lazy {
        placesRepository?.photoSource?.let { source -> PlacePhotos(photoWorkScope,source) { key ->
            val owner=accountId
            if(owner==null) null else {
                val place=establishments.find { (it.googlePlaceId ?: it.id)==key }
                var cover: PlacePhotoImage? = null
                val decode: suspend (ByteArray) -> Boolean = { bytes ->
                    cover = source.community(bytes)
                    cover != null
                }
                if (place?.internalId != null) repository?.communityCoverById(owner, place.internalId, decode)
                else if (place?.googlePlaceId != null) repository?.communityCover(owner, place.googlePlaceId, decode)
                else if (place != null) repository?.communityCoverById(owner, place.id, decode)
                cover.takeIf { accountId == owner }
            }
        } }
    }
    private fun observeAuth() {
        if(isReal) {
            require(auth!=null)
            photoWorkScope.launch {
                auth.state.collect { state ->
                    authState = state
                    // Supabase suspends the Android session in the background and reloads it on return.
                    // Initializing carries no account change, including while a native picker is open.
                    if (state == AuthState.Initializing) return@collect
                    val id = (state as? AuthState.SignedIn)?.userId
                    if(id != accountId) {
                        placePhotos?.clear()
                        mapVisit++
                        nearbyState=NearbyLoadState.IDLE; nearbyMessage=null
                        searchJob?.cancel(); nearbyJob?.cancel(); selectionGeneration++; discovered=emptyList(); suggestions=emptyList(); lastArea=null
                        recentQueries = emptyList(); suggestionFeatures = emptyMap(); placesMessage = null
                        accountScope?.cancel(); epoch++; loadGeneration++; checklistGeneration++
                        clearAssessmentPhotos()
                        accountId=id; snapshot=null; needsProfileSetup=null; remoteReviews=emptyList(); checklist=null; pendingCommand=null
                        uiState=MainUiState(); editingProfile=false; savingProfile=false; loadingData=false; dataProblem=null; notice=null
                        temporaryAssessments=emptyList(); photoFlow.clear(); photoPlace=null
                        accountScope=if(id==null) null else CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
                        if(id!=null) {
                            restorePhotoDraft(id)
                            refreshData()
                        } else pendingPhotoDraft = null
                    }
                }
            }
        }
    }
    private var pendingPhotoDraft = savedState?.get<Bundle>(PHOTO_DRAFT_STATE)
    private var photoStorage: TemporaryPhotoStorage? = null
    private var photoPlace by mutableStateOf<Establishment?>(null)
    val photoFlow = PhotoFlowController(
        releaseImage = { photoStorage?.release(it) },
        releaseCapture = { photoStorage?.releaseCapture(it) },
    )
    fun photoStorage(factory: () -> TemporaryPhotoStorage): TemporaryPhotoStorage =
        photoStorage ?: factory().also { photoStorage = it }

    private fun restorePhotoDraft(owner: String) {
        val bundle = pendingPhotoDraft
        pendingPhotoDraft = null
        @Suppress("DEPRECATION")
        val saved = runCatching { bundle?.getSerializable("draft") as? SavedPhotoDraft }.getOrNull() ?: return
        if (saved.owner != owner || saved.place.id != saved.draft.establishmentId) return
        if (placesRepository != null) discovered = listOf(saved.place)
        uiState = saved.navigation
        photoPlace = saved.place
        val directoryId = saved.directoryId
        if (directoryId != null) {
            val images = saved.draft.photos.map { it.image } + saved.draft.pendingImages
            photoStorage = runCatching { restorePhotoStorage?.invoke(directoryId, images) }.getOrNull()
        }
        photoFlow.restore(saved.draft)
        if (directoryId != null && photoStorage == null) {
            saved.draft.request?.let { photoFlow.cancelRequest(it) }
            photoFlow.showError("Não foi possível recuperar o armazenamento das fotos. Tente novamente.")
        }
    }

    fun openPhotos() {
        val place = detailPlace ?: return
        if (checklist?.sending == true) return
        closeChecklist()
        photoPlace = place
        photoFlow.open(place.id)
    }
    fun closePhotos() {
        if(photoFlow.state?.let { it.uploadStarted && it.busy }==true) return
        photoFlow.close()
    }
    suspend fun galleryPhotos(place: Establishment): List<PublishedPhoto> {
        val owner = accountId ?: return emptyList()
        val repo = repository ?: return emptyList()
        val photos = repo.publishedPhotos(owner, place.internalId ?: place.id,
            place.googlePlaceId.takeIf { place.internalId == null })
        return photos.takeIf { accountId == owner }.orEmpty()
    }

    suspend fun galleryPhoto(photo: PublishedPhoto): PlacePhotoImage? {
        val owner = accountId ?: return null
        val source = placesRepository?.photoSource ?: return null
        val bytes = repository?.publishedPhotoBytes(owner, photo.id) ?: return null
        return source.community(bytes).takeIf { accountId == owner }
    }

    fun sendPhotos(snapshot: PhotoFlowState, storage: TemporaryPhotoStorage) {
        val owner=accountId
        val repo=repository
        if(owner==null || repo==null || accountScope==null) {
            photoFlow.failConfirmation(snapshot.sessionId,"Entre na conta conectada para enviar fotografias."); return
        }
        if(!photoFlow.markUploadStarted(snapshot.sessionId)) return
        accountScope!!.launch {
            try {
                val reviews=kotlinx.coroutines.withTimeout(120000) {
                    val place=detailPlace?.takeIf { it.id==snapshot.establishmentId } ?: throw DataException(DataProblem.INVALID)
                    val internal=place.internalId ?: if(place.googlePlaceId!=null) repo.resolveGooglePlace(owner,place.googlePlaceId)
                        else place.id
                    if(internal==null) throw DataException(DataProblem.CONTRACT)
                    val files=snapshot.photos.map { photo -> PhotoUpload(photo.id,photo.category,photo.caption,photo.image.mimeType) {
                        kotlinx.coroutines.withContext(Dispatchers.IO) { storage.bytes(photo.image) }
                    } }
                    repo.submitPhotos(owner,internal,snapshot.sessionId,files)
                }
                if(accountId==owner) {
                    photoFlow.confirmRemote(snapshot.sessionId,reviews)
                    if (reviews.any { it.status == PhotoSendState.PUBLISHED }) placePhotos?.invalidate(snapshot.establishmentId)
                    refreshData()
                }
            } catch(e: kotlinx.coroutines.TimeoutCancellationException) {
                if(accountId==owner) photoFlow.failConfirmation(snapshot.sessionId,"Envio não confirmado no prazo. Tente novamente; o mesmo lote será reutilizado.")
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) {
                if(accountId==owner) photoFlow.failConfirmation(snapshot.sessionId,"Publicação não confirmada. Verifique a conexão e tente novamente com o mesmo envio.")
            }
        }
    }
    override fun onCleared() {
        clearAssessmentPhotos()
        photoWorkScope.cancel()
        accountScope?.cancel()
        photoFlow.clear()
        photoStorage?.clear()
        super.onCleared()
    }

    var checklist by mutableStateOf<ChecklistUiState?>(null)
        private set
    private var assessmentStorage: TemporaryPhotoStorage? = null
    private var attachmentCapture: PhotoCaptureTarget? = null

    internal fun assessmentPhotoStorage(factory: () -> TemporaryPhotoStorage): TemporaryPhotoStorage =
        assessmentStorage ?: factory().also { assessmentStorage = it }

    internal fun beginAssessmentCapture(storage: TemporaryPhotoStorage): PhotoCaptureTarget =
        storage.createCapture().also { attachmentCapture = it }

    internal fun finishAssessmentCapture(success: Boolean) {
        val target = attachmentCapture ?: return
        attachmentCapture = null
        val storage = assessmentStorage ?: return
        if (success) importAssessmentPhotos(listOf(target.uri), target) else storage.releaseCapture(target)
    }

    internal fun importAssessmentPhotos(uris: List<String>, capture: PhotoCaptureTarget? = null) {
        val storage = assessmentStorage ?: return
        val current = checklist
        if (current == null || current.locked || current.loading || current.importingAttachments || uris.isEmpty()) {
            capture?.let(storage::releaseCapture)
            return
        }
        val generation = checklistGeneration
        checklist = current.copy(importingAttachments = true)
        photoWorkScope.launch {
            val images = current.newAttachments.toMutableList()
            val hashes = (current.savedAttachments + images.map(::attachmentDigest)).toMutableSet()
            val capacity = MAX_ASSESSMENT_ATTACHMENTS - hashes.size
            var failed = false
            var limited = false
            var duplicates = false
            try {
                for (uri in uris.distinct()) {
                    if (images.size - current.newAttachments.size >= capacity) {
                        limited = true
                        break
                    }
                    val image = try { withContext(IO) { storage.importImage(uri) } }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { failed = true; continue }
                    if (generation != checklistGeneration) { storage.release(image); break }
                    if (hashes.add(attachmentDigest(image))) images += image
                    else { storage.release(image); duplicates = true }
                }
            } finally {
                capture?.let(storage::releaseCapture)
                if (generation == checklistGeneration) {
                    checklist = checklist?.copy(newAttachments = images, importingAttachments = false)
                    notice = when {
                        failed -> "Uma ou mais fotos não puderam ser lidas. Use JPEG, PNG ou WebP de até 10 MB."
                        limited -> "A avaliação aceita até $MAX_ASSESSMENT_ATTACHMENTS fotos."
                        duplicates -> "Fotos repetidas já estão na avaliação."
                        else -> notice
                    }
                }
            }
        }
    }

    internal fun removeAssessmentPhoto(image: LocalPhotoImage) {
        val current = checklist ?: return
        if (current.locked || current.importingAttachments || image !in current.newAttachments) return
        assessmentStorage?.release(image)
        checklist = current.copy(newAttachments = current.newAttachments - image)
    }

    internal suspend fun loadAssessmentPhoto(assessmentId: String, digest: String): ByteArray? {
        val owner = accountId ?: return null
        return repository?.assessmentAttachment(owner, assessmentId, digest)
    }

    private fun attachmentDigest(image: LocalPhotoImage): String =
        java.io.File(image.reference).nameWithoutExtension

    private fun clearAssessmentPhotos() {
        attachmentCapture = null
        assessmentStorage?.clear()
        assessmentStorage = null
    }
    var temporaryAssessments by mutableStateOf<List<AccessibilityAssessment>>(emptyList())
        private set

    fun openChecklist() {
        if(authBusy) return
        val place = detailPlace ?: return
        if(place.googlePlaceId!=null && place.internalId==null) { notice="Avaliação indisponível: associação segura no servidor ainda não disponível. Recarregue os detalhes."; return }
        val ownerId=accountId
        photoFlow.close()
        if(!isReal) { checklist = ChecklistUiState(place.id); return }
        if(checklist?.sending==true) return
        clearAssessmentPhotos()
        val generation=++checklistGeneration
        pendingCommand=null
        checklist = ChecklistUiState(place.id,remote=true,loading=true)
        accountScope?.launch {
            try {
                val saved=repository!!.assessment(ownerId ?: throw DataException(DataProblem.SESSION),place.internalId ?: place.id)
                val attachments = saved?.let { repository.assessmentAttachments(ownerId, it.id) }.orEmpty()
                if(generation==checklistGeneration) {
                    checklist=ChecklistUiState(place.id,selectedCriteria=saved?.selected.orEmpty(),note=saved?.note.orEmpty(),
                        remote=true,assessmentId=saved?.id ?: UUID.randomUUID().toString(),revision=saved?.revision,
                        savedAttachments=attachments)
                    dataProblem=null
                }
            } catch(e: Exception) {
                if(e is CancellationException) throw e
                if(generation==checklistGeneration) { checklist=checklist?.copy(loading=true); dataProblem=problem(e) }
            }
        }
    }

    fun toggleCriterion(id: String) {
        val current = checklist ?: return
        if (current.completedAssessment != null || current.loading || current.sending || current.locked || id !in AccessibilityChecklist.criterionIds) return
        val selected = current.selectedCriteria
        checklist = current.copy(selectedCriteria = if (id in selected) selected - id else selected + id)
    }

    fun toggleChecklistSection(id: String) {
        val current = checklist ?: return
        if (current.completedAssessment != null || AccessibilityChecklist.sections.none { it.id == id }) return
        val expanded = current.expandedSections
        checklist = current.copy(expandedSections = if (id in expanded) expanded - id else expanded + id)
    }

    fun updateAssessmentNote(note: String) {
        val current = checklist ?: return
        if (current.completedAssessment == null && !current.loading && !current.sending && !current.locked) checklist = current.copy(note = note)
    }

    fun completeChecklistLocally() {
        if(isReal) { submitRemoteChecklist(); return }
        val current = checklist ?: return
        if (!current.canComplete || current.establishmentId != detailPlace?.id) return
        val assessment = AccessibilityAssessment(UUID.randomUUID().toString(), current.establishmentId,
            current.selectedCriteria.toSet(), current.note, System.currentTimeMillis())
        temporaryAssessments = temporaryAssessments + assessment
        checklist = current.copy(completedAssessment = assessment)
    }

    // Back discards an unfinished draft, matching the prototype's unmount behavior.
    fun closeChecklist() {
        if (checklist?.sending == true) return
        checklistGeneration++
        clearAssessmentPhotos()
        checklist = null
        pendingCommand = null
    }

    fun finishChecklistConfirmation(assessmentId: String) {
        if (checklist?.completedAssessment?.id == assessmentId) closeChecklist()
    }

    fun navigateBack() {
        if (photoFlow.state != null) closePhotos() else if (checklist != null) closeChecklist() else closeEstablishment()
    }

    val categories get() = if(isReal) snapshot?.categories.orEmpty() else MockRepository.categories
    val establishments get() = if(placesRepository!=null) discovered.map { place ->
        val destination=if(place.latitude!=null && place.longitude!=null) GeoPoint(place.latitude,place.longitude) else null
        place.copy(distance=PlaceDistance.format(PlaceDistance.meters(userLocation,destination)))
    } else if(isReal) snapshot?.establishments.orEmpty() else MockRepository.establishments
    val profile get() = if(isReal) snapshot?.account?.profile ?: EMPTY_PROFILE else MockRepository.profile
    val contributions get() = if(isReal) snapshot?.account?.contributions.orEmpty().map(historyPlaceNames::display)
        else MockRepository.contributions
    val recentSearches get() = if(isReal) recentQueries else MockRepository.recentSearches
    val visibleMapPlaces: List<Establishment>
        get() = establishments.filter { GoogleCategories.matches(uiState.mapCategory,it) &&
            SearchPresentation.matchesFeatures(uiState.selectedFilters, it.features) }
    val searchResults: List<Establishment>
        get() {
            val query = uiState.query.trim().searchKey()
            return establishments.filter {
                (query.isEmpty() || listOf(it.name, it.neighborhood, it.address, it.categoryLabel).any { field -> field.searchKey().contains(query) }) &&
                    GoogleCategories.matches(uiState.searchCategory,it) &&
                    SearchPresentation.matchesFeatures(uiState.selectedFilters, it.features)
            }
        }

    private fun String.searchKey(): String =
        java.text.Normalizer.normalize(lowercase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")

    val detailPlace: Establishment?
        get() = establishments.find { it.id == uiState.detailPlaceId }
            ?: photoPlace?.takeIf { it.id == uiState.detailPlaceId && it.id == photoFlow.state?.establishmentId }
    val detailReviews get() = if(isReal) remoteReviews else MockRepository.reviews.filter { it.establishmentId == uiState.detailPlaceId }

    fun openEstablishment(id: String) {
        if(checklist?.sending==true) return
        val selectedPlace = establishments.find { it.id == id }
        if (selectedPlace != null) {
            historyPlaceNames.remember(selectedPlace)
            photoFlow.close()
            closeChecklist()
            uiState = uiState.copy(detailPlaceId = id)
            if(isReal) {
                remoteReviews=emptyList()
                val ownerId=accountId ?: return
                val currentEpoch=epoch
                accountScope?.launch {
                    try { val place=detailPlace ?: return@launch
                        val internal=if(place.googlePlaceId!=null) repository!!.resolveGooglePlace(ownerId,place.googlePlaceId) else id
                        if(uiState.detailPlaceId!=id || epoch!=currentEpoch) return@launch
                        if(internal==null) { placesMessage="Ainda não avaliado"; return@launch }
                        discovered=discovered.map { if(it.id==id) it.copy(internalId=internal) else it }
                        if(place.googlePlaceId!=null) {
                            val stats=repository!!.googleAccessibility(ownerId,place.googlePlaceId)
                            if(uiState.detailPlaceId==id && epoch==currentEpoch) discovered=discovered.map { if(it.id==id) it.copy(score=stats.first ?: 0,scoreKnown=stats.first!=null,totalRatings=stats.second,ratingsKnown=true) else it }
                        }
                        val reviews=repository!!.reviews(ownerId,internal); if(uiState.detailPlaceId==id && epoch==currentEpoch) remoteReviews=reviews }
                    catch(e: Exception) { if(e is CancellationException) throw e; if(epoch==currentEpoch) dataProblem=problem(e) }
                }
            }
        }
    }
    fun closeEstablishment() { if(checklist?.sending==true) return; photoFlow.close(); closeChecklist(); uiState = uiState.copy(detailPlaceId = null) }

    fun selectTab(tab: MainTab) {
        if(checklist?.sending==true) return
        // App.tsx unmounts the previous tab. Tapping the current tab keeps its state.
        if (tab != uiState.tab) {
            if(tab==MainTab.MAP) mapVisit++
            searchJob?.cancel(); suggestions=emptyList(); selectionGeneration++
            photoFlow.close(); closeChecklist(); uiState = MainUiState(tab = tab)
            suggestionFeatures = emptyMap()
            placesMessage = null
            if (tab == MainTab.SEARCH && placesRepository != null) moveMap(center)
        }
    }
    fun selectMapCategory(id: String) {
        uiState = uiState.copy(mapCategory = id)
        if (placesRepository != null) {
            if (uiState.query.isNotBlank()) updateQuery(uiState.query)
            moveMap(center)
        }
    }
    fun selectPin(id: String) { uiState = uiState.copy(selectedPlaceId = id) }
    fun updateQuery(query: String) {
        uiState = uiState.copy(query = query, browsingArea = false)
        if(placesRepository==null) return
        selectionGeneration++
        searchJob?.cancel(); suggestions=emptyList(); suggestionFeatures=emptyMap(); placesMessage=null
        searchJob=photoWorkScope.launch {
            if(query.trim().length<3) return@launch
            delay(400)
            if(!placesRepository.configured) { placesMessage="API do Google não configurada."; return@launch }
            try {
                suggestions=placesRepository.suggest(query,center,if(uiState.tab==MainTab.MAP) uiState.mapCategory else uiState.searchCategory)
                if (uiState.selectedFilters.isNotEmpty()) loadSuggestionFeatures()
            }
            catch(e: Exception) { if(e is CancellationException) throw e; placesMessage=placesError(e) }
        }
    }
    fun toggleSearchCategory(id: String) {
        uiState = uiState.copy(searchCategory = if (uiState.searchCategory == id) "all" else id)
        if(placesRepository!=null) {
            if (uiState.query.isNotBlank()) updateQuery(uiState.query)
            else moveMap(center)
        }
    }
    fun toggleFilters() { uiState = uiState.copy(showFilters = !uiState.showFilters) }
    fun toggleFilter(id: String) {
        val selected = uiState.selectedFilters
        uiState = uiState.copy(selectedFilters = if (id in selected) selected - id else selected + id)
        if (uiState.selectedFilters.isNotEmpty() && suggestions.isNotEmpty()) {
            accountScope?.launch {
                try { loadSuggestionFeatures() }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { dataProblem = problem(e) }
            }
        }
    }

    private suspend fun loadSuggestionFeatures() {
        val id = accountId ?: return
        val current = suggestions
        val generation = selectionGeneration
        val candidates = current.filterNot { it.isAreaSearch() }.map { it.id }
        if (candidates.isEmpty()) return
        val features = repository?.googleFeatures(id, candidates.take(20)).orEmpty()
        if (accountId == id && selectionGeneration == generation && suggestions === current) suggestionFeatures = features
    }

    fun refreshData() {
        val id=accountId ?: return
        val token=++loadGeneration
        loadingData=true
        accountScope?.launch {
            try { val data=repository!!.load(id); if(token==loadGeneration) {
                snapshot=data; if(needsProfileSetup==null) needsProfileSetup=data.account.profile.name.isBlank(); dataProblem=null
            } }
            catch(e: Exception) { if(e is CancellationException) throw e; if(token==loadGeneration) dataProblem=problem(e) }
            finally { if(token==loadGeneration) loadingData=false }
        }
    }

    fun login(email: String, password: String) {
        if(authBusy) return
        authBusy=true; authProblem=null
        photoWorkScope.launch {
            try {
                val result=auth?.signIn(email,password)
                authProblem=(result as? AuthResult.Failure)?.reason
                if(result==AuthResult.Success) { dataProblem=null; refreshData() }
            } finally { authBusy=false }
        }
    }
    fun logout() {
        if(authBusy) return
        authBusy=true; authProblem=null
        photoWorkScope.launch {
            try {
                authProblem=(auth?.signOut() as? AuthResult.Failure)?.reason
                if(authProblem!=null) notice="Não foi possível confirmar a saída. Tente novamente."
            }
            finally { authBusy=false }
        }
    }

    fun retryData() {
        when {
            checklist?.loading==true || dataProblem==DataProblem.CONFLICT && checklist!=null -> openChecklist()
            pendingCommand!=null -> submitRemoteChecklist()
            else -> { refreshData(); uiState.detailPlaceId?.let(::openEstablishment) }
        }
    }

    fun saveProfile(edit: ProfileEdit) {
        if(authBusy) return
        val id=accountId ?: return
        val currentEpoch=epoch
        if(savingProfile) return
        loadGeneration++; loadingData=false
        savingProfile=true
        accountScope?.launch {
            try {
                repository!!.saveProfile(id,edit)
                val data=repository.load(id)
                if(epoch==currentEpoch) { snapshot=data; needsProfileSetup=false; editingProfile=false; dataProblem=null }
            } catch(e: Exception) {
                if(e is CancellationException) throw e
                if(epoch!=currentEpoch) return@launch
                dataProblem=problem(e)
                // A response may be lost after the transaction commits.
                if(dataProblem!=DataProblem.SESSION) {
                    try { val actual=repository!!.load(id); if(epoch==currentEpoch) snapshot=actual }
                    catch(read: Exception) { if(read is CancellationException) throw read }
                }
            } finally { if(epoch==currentEpoch) savingProfile=false }
        }
    }

    private fun submitRemoteChecklist() {
        if(authBusy) return
        val current=checklist ?: return
        val id=accountId ?: return
        if(!current.canComplete || current.establishmentId!=detailPlace?.id) return
        loadGeneration++; loadingData=false
        val command=pendingCommand ?: run {
            val storage = assessmentStorage
            val attachments = current.newAttachments.map { image ->
                AssessmentAttachmentUpload(attachmentDigest(image), image.mimeType) {
                    withContext(IO) { checkNotNull(storage).bytes(image) }
                }
            }
            AssessmentCommand(current.assessmentId ?: return, detailPlace?.internalId ?: current.establishmentId,
                current.selectedCriteria.toSet(), current.note, current.revision, attachments).also { pendingCommand=it }
        }
        val generation=checklistGeneration
        checklist=current.copy(sending=true,locked=true)
        accountScope?.launch {
            try {
                val saved=repository!!.submit(id,command)
                var reward: Int?=if(command.expectedRevision!=null) 0 else null
                try {
                    val fresh=repository.load(id)
                    if(generation!=checklistGeneration) return@launch
                    snapshot=fresh; dataProblem=null
                    if(command.expectedRevision==null) reward=fresh.account.contributions.find { it.assessmentId==saved.id }?.points
                } catch(read: Exception) { if(read is CancellationException) throw read; if(generation==checklistGeneration) dataProblem=problem(read) }
                if(generation==checklistGeneration) {
                    openEstablishmentAfterSubmit()
                    checklist=checklist?.copy(sending=false,completedAssessment=AccessibilityAssessment(saved.id,current.establishmentId,
                        saved.selected,saved.note,saved.createdAt,AssessmentStatus.SAVED_REMOTE,saved.score,reward))
                    pendingCommand=null
                }
            } catch(e: Exception) {
                if(e is CancellationException) throw e
                if(generation==checklistGeneration) { checklist=checklist?.copy(sending=false); dataProblem=problem(e) }
            }
        }
    }

    private fun openEstablishmentAfterSubmit() {
        val place=detailPlace ?: return
        val google=place.googlePlaceId ?: return
        val owner=accountId ?: return
        accountScope?.launch {
            try {
                val stats=repository!!.googleAccessibility(owner,google)
                discovered=discovered.map { if(it.id==place.id) it.copy(score=stats.first ?: 0,scoreKnown=stats.first!=null,totalRatings=stats.second,ratingsKnown=true) else it }
                remoteReviews=repository.reviews(owner,place.internalId ?: return@launch)
            } catch(e: Exception) { if(e is CancellationException) throw e; dataProblem=problem(e) }
        }
    }
    private fun problem(error: Exception): DataProblem {
        val result=(error as? DataException)?.problem ?: DataProblem.CONTRACT
        if (result == DataProblem.SESSION && authState == AuthState.Initializing && photoFlow.state != null) {
            return DataProblem.NETWORK
        }
        if(result==DataProblem.SESSION) {
            loadGeneration++; checklistGeneration++; loadingData=false
            snapshot=null; checklist=null; pendingCommand=null; remoteReviews=emptyList(); editingProfile=false
            clearAssessmentPhotos()
            recentQueries = emptyList(); suggestionFeatures = emptyMap()
            uiState=MainUiState(); temporaryAssessments=emptyList(); photoFlow.clear(); photoPlace=null
        }
        return result
    }
    init {
        savedState?.setSavedStateProvider(PHOTO_DRAFT_STATE) {
            val owner = accountId
            val place = detailPlace
            val draft = photoFlow.state
            if (owner != null && place != null && draft != null) {
                bundleOf("draft" to SavedPhotoDraft(owner, uiState, place, draft,
                    (photoStorage as? AndroidTemporaryPhotoStorage)?.directoryId))
            } else pendingPhotoDraft ?: Bundle()
        }
        observeAuth()
    }
    companion object {
        private val EMPTY_PROFILE=MockProfile("","","",emptyList(),0,0,0,"",0,emptyList(),goldProgress=null)
    }
}

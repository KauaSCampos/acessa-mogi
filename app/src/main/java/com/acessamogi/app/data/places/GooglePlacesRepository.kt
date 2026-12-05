package com.acessamogi.app.data.places

import android.content.Context
import com.acessamogi.app.model.*
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.*
import com.google.android.libraries.places.api.net.*
import kotlinx.coroutines.tasks.await

data class GeoPoint(val latitude: Double, val longitude: Double) {
    companion object { val MOGI = GeoPoint(-23.5227, -46.1883) }
}
data class PlaceSuggestion(val id: String, val label: String, val types: List<String> = emptyList())
interface PlacesRepository {
    val configured: Boolean
    val photoSource: PlacePhotoSource? get() = null
    suspend fun nearby(center: GeoPoint, category: String): List<Establishment>
    suspend fun suggest(query: String, center: GeoPoint, category: String): List<PlaceSuggestion>
    suspend fun details(id: String): Establishment
}
object GoogleCategories {
    val labels=mapOf("all" to "Local", "food" to "Alimentação", "health" to "Saúde", "shopping" to "Compras",
        "bank" to "Banco", "pharmacy" to "Farmácia", "education" to "Educação", "government" to "Serviços")
    val types = mapOf("food" to listOf("restaurant", "cafe"), "health" to listOf("hospital", "doctor"),
        "shopping" to listOf("supermarket", "shopping_mall", "store"), "bank" to listOf("bank", "atm"),
        "pharmacy" to listOf("pharmacy"), "education" to listOf("school", "university"),
        "government" to listOf("local_government_office"))
    // Specific business types take precedence over generic "store".
    private val priority = listOf("pharmacy", "bank", "health", "education", "government", "food", "shopping")
    fun category(types: List<String>) = priority.firstOrNull { matches(it,types.toSet()) } ?: "all"
    fun matches(category: String, placeTypes: Set<String>): Boolean = category=="all" ||
        types[category]?.any { it in placeTypes } == true
    fun matches(category: String, place: Establishment): Boolean = category=="all" ||
        if(place.googlePlaceId!=null && place.googleTypes.isNotEmpty()) matches(category,place.googleTypes)
        else place.category==category
}
class GooglePlacesRepository(context: Context, key: String) : PlacesRepository {
    override val configured = key.isNotBlank()
    private val client by lazy {
        check(configured) { "API não configurada" }
        if(!Places.isInitialized()) Places.initializeWithNewPlacesApiEnabled(context.applicationContext, key)
        Places.createClient(context.applicationContext)
    }
    private var session: AutocompleteSessionToken? = null
    override val photoSource: PlacePhotoSource get() = photoLoader
    private val photoLoader by lazy { AndroidPlacePhotos(context.applicationContext) { client } }
    private val fields = listOf(Place.Field.ID, Place.Field.DISPLAY_NAME, Place.Field.FORMATTED_ADDRESS,
        Place.Field.LOCATION, Place.Field.TYPES)
    @Suppress("DEPRECATION")
    private fun requestFields(): List<Place.Field> {
        val requested=fields + if(photoLoader.enabled) listOf(Place.Field.PHOTO_METADATAS) else emptyList()
        photoLoader.mask(Place.Field.PHOTO_METADATAS in requested)
        return requested
    }
    override suspend fun nearby(center: GeoPoint, category: String): List<Establishment> {
        val request = SearchNearbyRequest.builder(CircularBounds.newInstance(LatLng(center.latitude, center.longitude), 1500.0), requestFields())
            .setMaxResultCount(20).apply { GoogleCategories.types[category]?.let { setIncludedTypes(it) } }.build()
        return client.searchNearby(request).await().places.map { map(it,category) }.distinctBy { it.id }
    }
    override suspend fun suggest(query: String, center: GeoPoint, category: String): List<PlaceSuggestion> {
        if(query.trim().length < 3) { session=null; return emptyList() }
        val token = session ?: AutocompleteSessionToken.newInstance().also { session=it }
        val request = FindAutocompletePredictionsRequest.builder().setQuery(query).setCountries("BR")
            .setLocationBias(CircularBounds.newInstance(LatLng(center.latitude,center.longitude),15000.0))
            .setSessionToken(token).apply { GoogleCategories.types[category]?.take(5)?.let { setTypesFilter(it) } }.build()
        return client.findAutocompletePredictions(request).await().autocompletePredictions
            .map { PlaceSuggestion(it.placeId, it.getFullText(null).toString(), it.types) }.distinctBy { it.id }
    }
    override suspend fun details(id: String): Establishment {
        val token=session; session=null
        return map(client.fetchPlace(FetchPlaceRequest.builder(id,requestFields()).apply { token?.let { setSessionToken(it) } }.build()).await().place,
            metadataOrigin=PhotoStage.METADATA_DETAILS)
    }
    private fun map(p: Place, requestedCategory: String = "all", metadataOrigin: PhotoStage = PhotoStage.METADATA_NEARBY): Establishment {
        val id=requireNotNull(p.id)
        @Suppress("DEPRECATION")
        if(photoLoader.enabled) photoLoader.register(id,p.photoMetadatas,metadataOrigin)
        val placeTypes=p.placeTypes.orEmpty()
        val category=if(placeTypes.isEmpty() && requestedCategory in GoogleCategories.types) requestedCategory
            else GoogleCategories.category(placeTypes)
        return Establishment(id,p.displayName.orEmpty(),category,GoogleCategories.labels.getValue(category),p.formattedAddress.orEmpty(),"","",0,0,false,
            emptyMap(),MapPosition(0,0),"","","","Informações públicas: Google Maps. " + p.attributions.orEmpty().joinToString(" "),
            remote=true,scoreKnown=false,ratingsKnown=false,mapPositionKnown=false,googlePlaceId=id,
            latitude=p.location?.latitude,longitude=p.location?.longitude,googleTypes=placeTypes.toSet())
    }
}

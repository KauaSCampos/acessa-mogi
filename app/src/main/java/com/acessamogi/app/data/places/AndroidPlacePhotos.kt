package com.acessamogi.app.data.places

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.text.TextUtils
import android.util.Log
import coil.ImageLoader
import coil.request.*
import androidx.core.graphics.drawable.toBitmap
import com.acessamogi.app.BuildConfig
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.libraries.places.api.model.PhotoMetadata
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.*
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import okhttp3.OkHttpClient

@Suppress("DEPRECATION")
internal class AndroidPlacePhotos(private val context: Context, private val client: () -> PlacesClient): PlacePhotoSource {
    override val enabled get()=BuildConfig.GOOGLE_PLACE_PHOTOS_ENABLED && !blocked
    private val metadata=PhotoCatalog<PhotoMetadata>()
    private var blocked=false
    private var nextRequest=0
    private val requestIds=mutableMapOf<String,Int>()
    override fun diagnostic(id: String, event: PhotoEvent) {
        if(!BuildConfig.DEBUG) return
        val number=requestIds.getOrPut(id) { ++nextRequest }
        Log.d("PlacePhotos","request=$number stage=${event.stage} elapsed_ms=${event.elapsedMs.coerceAtLeast(0)} " +
            "metadata_count=${event.count ?: -1} code=${event.code?.toString() ?: "NONE"} exception_type=${event.kind ?: "NONE"} state=${event.state ?: "NONE"} " +
            "metadata_presence=${event.presence ?: "NA"} reason=${event.reason ?: "NA"} " +
            "fallback=${if(event.stage in setOf(PhotoStage.FALLBACK_REQUEST,PhotoStage.FALLBACK_SUCCESS,PhotoStage.FALLBACK_RESULT)) "COMMUNITY" else "NA"}")
    }
    fun mask(includesPhotos: Boolean) {
        if(BuildConfig.DEBUG) Log.d("PlacePhotos","stage=METADATA_MASK photo_field=$includesPhotos api=NEW")
    }
    private val loader by lazy { ImageLoader.Builder(context).memoryCache(null).diskCache(null)
        .okHttpClient(OkHttpClient.Builder().retryOnConnectionFailure(false).build()).build() }
    fun register(id: String, photos: List<PhotoMetadata>?, origin: PhotoStage = PhotoStage.METADATA_NEARBY) {
        val presence=when { photos==null -> MetadataPresence.ABSENT; photos.isEmpty() -> MetadataPresence.EMPTY; else -> MetadataPresence.PRESENT }
        diagnostic(id,PhotoEvent(origin,count=photos?.size,presence=presence,reason=when(presence) {
            MetadataPresence.ABSENT -> PhotoReason.METADATA_ABSENT
            MetadataPresence.EMPTY -> PhotoReason.METADATA_EMPTY
            MetadataPresence.PRESENT -> PhotoReason.METADATA_AVAILABLE
        }))
        if(enabled && !blocked) metadata.register(id,photos,details=origin==PhotoStage.METADATA_DETAILS)
    }
    override fun retain(ids: Set<String>) { metadata.retain(ids) }
    override suspend fun community(bytes: ByteArray): PlacePhotoImage? {
        val result=loader.execute(ImageRequest.Builder(context).data(bytes).size(800,500).allowHardware(false)
            .diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build())
        return (result as? SuccessResult)?.let {
            val drawable=it.drawable
            PlacePhotoImage(if(drawable is BitmapDrawable) drawable else BitmapDrawable(context.resources,drawable.toBitmap()),google=false)
        }
    }
    override suspend fun cover(id: String): PlacePhotoImage? {
        if(!enabled || blocked) return null
        val cancellation=CancellationTokenSource()
        val started=System.nanoTime()
        fun event(stage: PhotoStage, count: Int?=null, code: Int?=null, kind: PhotoFailureKind?=null) =
            diagnostic(id,PhotoEvent(stage,(System.nanoTime()-started)/1000000,count,code,kind))
        try {
            return withTimeout(20000) {
                val photos=metadata.resolve(id) {
                    diagnostic(id,PhotoEvent(PhotoStage.METADATA_REQUEST,reason=PhotoReason.DETAILS_FALLBACK))
                    val place=client().fetchPlace(
                        FetchPlaceRequest.builder(id,listOf(Place.Field.ID,Place.Field.PHOTO_METADATAS))
                            .setCancellationToken(cancellation.token).build()).await().place
                    val matches=place.id==id
                    diagnostic(id,PhotoEvent(PhotoStage.DETAILS_ID_CHECK,reason=if(matches) PhotoReason.DETAILS_ID_MATCH else PhotoReason.DETAILS_ID_MISMATCH))
                    if(!matches) throw PhotoLoadFailure("details_id_mismatch",PhotoFailureKind.PROCESSING)
                    register(id,place.photoMetadatas,PhotoStage.METADATA_DETAILS)
                    place.photoMetadatas
                }
                event(PhotoStage.METADATA_SELECTED,count=photos.size)
                val photo=photos.firstOrNull() ?: return@withTimeout null
                val html=photo.attributions + photo.authorAttributions?.asList().orEmpty().joinToString("<br>") { author ->
                    val name=TextUtils.htmlEncode(author.name)
                    val link=author.uri
                    if(link!=null && link.startsWith("https://")) "<a href=\"${TextUtils.htmlEncode(link)}\">$name</a>" else name
                }
                event(PhotoStage.SDK_URI_REQUEST)
                val uri=client().fetchResolvedPhotoUri(FetchResolvedPhotoUriRequest.builder(photo)
                    .setMaxWidth(800).setMaxHeight(500).setCancellationToken(cancellation.token).build()).await().uri
                event(PhotoStage.SDK_URI_SUCCESS)
                event(PhotoStage.IMAGE_REQUEST)
                val result=loader.execute(ImageRequest.Builder(context).data(uri).allowHardware(false)
                    .diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build())
                if(result is SuccessResult) {
                    val drawable=result.drawable
                    val bitmapDrawable=if(drawable is BitmapDrawable) drawable else BitmapDrawable(context.resources,drawable.toBitmap())
                    event(PhotoStage.IMAGE_SUCCESS)
                    PlacePhotoImage(bitmapDrawable,html)
                } else {
                    val error=(result as? ErrorResult)?.throwable
                    val code=(error as? coil.network.HttpException)?.response?.code
                    val kind=when { code!=null -> PhotoFailureKind.HTTP; error is java.io.IOException -> PhotoFailureKind.NETWORK; else -> PhotoFailureKind.DECODE }
                    event(PhotoStage.FAILURE,code=code,kind=kind)
                    if(code in setOf(401,403,429)) deny("http_$code")
                    throw PhotoLoadFailure("image_error",kind,code)
                }
            }
        } catch(e: TimeoutCancellationException) {
            event(PhotoStage.FAILURE,kind=PhotoFailureKind.TIMEOUT)
            throw PhotoLoadFailure("timeout",PhotoFailureKind.TIMEOUT)
        } catch(e: CancellationException) { throw e
        } catch(e: ApiException) {
            val code=e.statusCode
            val kind=when(code) { 7,17 -> PhotoFailureKind.NETWORK; 15 -> PhotoFailureKind.TIMEOUT; else -> PhotoFailureKind.API }
            event(PhotoStage.FAILURE,code=code,kind=kind)
            if(code in setOf(9010,9011,10,23,403,429)) deny("sdk_$code")
            throw PhotoLoadFailure("sdk_$code",kind,code)
        } catch(_: java.io.IOException) {
            event(PhotoStage.FAILURE,kind=PhotoFailureKind.NETWORK)
            throw PhotoLoadFailure("network",PhotoFailureKind.NETWORK)
        } finally { cancellation.cancel() }
    }
    private fun deny(reason: String): Nothing { blocked=true; throw PhotoAccessBlocked(reason) }
}

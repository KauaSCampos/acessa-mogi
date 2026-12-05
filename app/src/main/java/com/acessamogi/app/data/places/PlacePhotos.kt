package com.acessamogi.app.data.places

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Transient display state only, never serialized or written to disk. */
data class PlacePhotoImage(val image: Any, val attributionHtml: String = "", val google: Boolean = true)
enum class PhotoStatus { LOADING, SUCCESS, NO_PHOTO, ERROR }
enum class PhotoStage { QUEUED, START, METADATA_NEARBY, METADATA_DETAILS, METADATA_REQUEST, METADATA_SELECTED, DETAILS_ID_CHECK,
    SDK_URI_REQUEST, SDK_URI_SUCCESS, IMAGE_REQUEST, IMAGE_SUCCESS, FALLBACK_REQUEST, FALLBACK_SUCCESS, FALLBACK_RESULT,
    FAILURE, CANCELLED, FINAL, UI_BOUND }
enum class PhotoFailureKind { API, HTTP, NETWORK, TIMEOUT, CANCELLED, DECODE, METADATA, PROCESSING, UNKNOWN }
enum class MetadataPresence { ABSENT, EMPTY, PRESENT }
enum class PhotoReason { METADATA_ABSENT, METADATA_EMPTY, METADATA_AVAILABLE, DETAILS_FALLBACK,
    DETAILS_ID_MATCH, DETAILS_ID_MISMATCH, COMMUNITY_NO_IMAGE, COMMUNITY_SUCCESS, COMMUNITY_ERROR,
    GOOGLE_DISABLED_OR_BLOCKED, GOOGLE_OR_PROCESSING_ERROR }
data class PhotoEvent(val stage: PhotoStage, val elapsedMs: Long = 0, val count: Int? = null,
                      val code: Int? = null, val kind: PhotoFailureKind? = null, val state: PhotoStatus? = null,
                      val presence: MetadataPresence? = null, val reason: PhotoReason? = null)
data class PlacePhotoState(val status: PhotoStatus = PhotoStatus.LOADING, val image: PlacePhotoImage? = null,
                          val error: String? = null) {
    val loading get()=status==PhotoStatus.LOADING
}
class PhotoLoadFailure(val reason: String, val kind: PhotoFailureKind = PhotoFailureKind.UNKNOWN,
                       val code: Int? = null): Exception(reason)
class PhotoAccessBlocked(val reason: String): Exception(reason)
/** Keeps the first response's photo order stable while that place remains in the UI. */
class PhotoCatalog<T> {
    private data class Entry<T>(val photos: List<T>?, val details: Boolean)
    private val entries=mutableMapOf<String,Entry<T>>()
    private val attempted=mutableSetOf<String>()
    fun register(id: String, photos: List<T>?, details: Boolean = false) {
        val old=entries[id]
        // Keep a usable cover stable; never let an incomplete Nearby response mask Details.
        if(old?.photos?.isNotEmpty()==true || (old?.details==true && !details && photos.isNullOrEmpty())) return
        entries[id]=Entry(photos?.toList(),details)
    }
    fun photos(id: String): List<T>? = entries[id]?.photos
    suspend fun resolve(id: String, fetchDetails: suspend () -> List<T>?): List<T> {
        entries[id]?.photos?.takeIf { it.isNotEmpty() }?.let { return it }
        if(entries[id]?.details!=true) {
            if(!attempted.add(id)) throw PhotoLoadFailure("metadata_lookup_already_attempted",PhotoFailureKind.PROCESSING)
            register(id,fetchDetails(),details=true)
        }
        return entries[id]?.photos ?: throw PhotoLoadFailure("metadata_absent",PhotoFailureKind.METADATA)
    }
    fun retain(ids: Set<String>) { entries.keys.retainAll(ids); attempted.retainAll(ids) }
}
interface PlacePhotoSource {
    val enabled: Boolean
    suspend fun cover(id: String): PlacePhotoImage?
    suspend fun community(bytes: ByteArray): PlacePhotoImage? = PlacePhotoImage(bytes,google=false)
    fun retain(ids: Set<String>) {}
    fun diagnostic(id: String, event: PhotoEvent) {}
}

/** Main-thread controller: visible requests first, at most two total/one progressive request. */
class PlacePhotos(private val scope: CoroutineScope, private val source: PlacePhotoSource,
                  private val requestTimeoutMs: Long = 30000, private val queueTimeoutMs: Long = 45000,
                  private val fallback: suspend (String) -> PlacePhotoImage? = { null }) {
    private val mutable=MutableStateFlow<Map<String,PlacePhotoState>>(emptyMap())
    val states=mutable.asStateFlow()
    private var wanted=emptySet<String>()
    private val visible=mutableMapOf<String,Int>()
    private val pending=linkedSetOf<String>()
    private val jobs=mutableMapOf<String,Job>()
    private val deadlines=mutableMapOf<String,Job>()
    private val background=mutableSetOf<String>()
    private var pump: Job?=null
    private var generation=0
    private var blocked: String?=null

    fun show(ids: List<String>) {
        wanted=ids.toSet()
        jobs.keys.filter { it !in wanted }.toList().forEach { jobs.remove(it)?.cancel(); background.remove(it) }
        deadlines.keys.filter { it !in wanted }.toList().forEach { deadlines.remove(it)?.cancel() }
        pending.retainAll(wanted); visible.keys.retainAll(wanted)
        mutable.value=mutable.value.filterKeys { it in wanted }
        source.retain(wanted)
        ids.distinct().filter { it !in mutable.value && it !in jobs }.forEach { id ->
            pending.add(id)
            mutable.value=mutable.value + (id to PlacePhotoState())
            source.diagnostic(id,PhotoEvent(PhotoStage.QUEUED,state=PhotoStatus.LOADING))
            val epoch=generation
            deadlines[id]=scope.launch {
                delay(queueTimeoutMs)
                if(epoch==generation && id in wanted && mutable.value[id]?.loading==true) {
                    pending.remove(id)
                    finish(id,PlacePhotoState(PhotoStatus.ERROR,error="queue_timeout"),queueTimeoutMs)
                    jobs[id]?.cancel()
                    schedule()
                }
                deadlines.remove(id)
            }
        }
        schedule()
    }
    fun invalidate(id: String) {
        if (id !in wanted) return
        jobs.remove(id)?.cancel()
        background.remove(id)
        deadlines.remove(id)?.cancel()
        pending.remove(id)
        mutable.value = mutable.value - id
        show(wanted.toList())
    }
    fun visible(id: String): () -> Unit {
        visible[id]=(visible[id] ?: 0)+1
        if(id in wanted) schedule()
        return { val count=(visible[id] ?: 1)-1; if(count<=0) visible.remove(id) else visible[id]=count }
    }
    fun clear() {
        generation++; pump?.cancel(); pump=null
        deadlines.values.forEach { it.cancel() }; deadlines.clear()
        jobs.values.forEach { it.cancel() }; jobs.clear(); background.clear(); pending.clear()
        wanted=emptySet(); mutable.value=emptyMap(); source.retain(emptySet())
    }
    fun displayed(id: String, status: PhotoStatus) { source.diagnostic(id,PhotoEvent(PhotoStage.UI_BOUND,state=status)) }
    private fun finish(id: String, state: PlacePhotoState, elapsed: Long) {
        mutable.value=mutable.value + (id to state)
        deadlines.remove(id)?.cancel()
        source.diagnostic(id,PhotoEvent(PhotoStage.FINAL,elapsed,state=state.status,
            kind=if(state.error?.contains("timeout")==true) PhotoFailureKind.TIMEOUT else null))
    }
    private fun schedule() {
        if(pump?.isActive==true) return
        pump=scope.launch {
            delay(100) // Let composed/visible images claim priority before progressive loading.
            while(jobs.size<2 && pending.isNotEmpty()) {
                val id=pending.firstOrNull { (visible[it] ?: 0)>0 }
                    ?: pending.firstOrNull()?.takeIf { background.isEmpty() } ?: break
                pending.remove(id)
                val progressive=(visible[id] ?: 0)==0
                if(progressive) background.add(id)
                val epoch=generation
                val job=scope.launch(start=CoroutineStart.LAZY) {
                    val started=System.nanoTime()
                    fun elapsed()=(System.nanoTime()-started)/1000000
                    try {
                        source.diagnostic(id,PhotoEvent(PhotoStage.START,state=PhotoStatus.LOADING))
                        val state=withTimeout(requestTimeoutMs) {
                        var error: String?=blocked
                        val google=if(source.enabled && blocked==null) try { source.cover(id) }
                            catch(e: CancellationException) { throw e }
                            catch(e: PhotoAccessBlocked) { blocked=e.reason; error=e.reason; null }
                            catch(e: PhotoLoadFailure) { error=e.reason; source.diagnostic(id,PhotoEvent(PhotoStage.FAILURE,elapsed(),code=e.code,kind=e.kind,
                                reason=when(e.reason) {
                                    "metadata_absent" -> PhotoReason.METADATA_ABSENT
                                    "details_id_mismatch" -> PhotoReason.DETAILS_ID_MISMATCH
                                    else -> PhotoReason.GOOGLE_OR_PROCESSING_ERROR
                                })); null }
                            catch(_: Exception) { error="network_or_image"; source.diagnostic(id,PhotoEvent(PhotoStage.FAILURE,elapsed(),kind=PhotoFailureKind.UNKNOWN)); null } else null
                        currentCoroutineContext().ensureActive()
                        val image=google ?: try {
                            source.diagnostic(id,PhotoEvent(PhotoStage.FALLBACK_REQUEST,elapsed(),
                                reason=if(!source.enabled || blocked!=null) PhotoReason.GOOGLE_DISABLED_OR_BLOCKED else null))
                            withTimeout(8000) { fallback(id) }.also {
                                source.diagnostic(id,PhotoEvent(if(it==null) PhotoStage.FALLBACK_RESULT else PhotoStage.FALLBACK_SUCCESS,elapsed(),count=if(it==null) 0 else 1,
                                    reason=if(it==null) PhotoReason.COMMUNITY_NO_IMAGE else PhotoReason.COMMUNITY_SUCCESS))
                            }
                        }
                            catch(e: TimeoutCancellationException) { error="fallback_timeout"; null }
                            catch(e: CancellationException) { throw e }
                            catch(_: Exception) { error=error ?: "fallback_error";
                                source.diagnostic(id,PhotoEvent(PhotoStage.FAILURE,elapsed(),kind=PhotoFailureKind.UNKNOWN,reason=PhotoReason.COMMUNITY_ERROR)); null }
                        when {
                            image!=null -> PlacePhotoState(PhotoStatus.SUCCESS,image)
                            error!=null -> PlacePhotoState(PhotoStatus.ERROR,error=error)
                            else -> PlacePhotoState(PhotoStatus.NO_PHOTO)
                        }
                        }
                        if(epoch==generation && jobs[id]==currentCoroutineContext()[Job] && id in wanted && mutable.value[id]?.loading==true) finish(id,state,elapsed())
                    } catch(_: TimeoutCancellationException) {
                        if(epoch==generation && jobs[id]==currentCoroutineContext()[Job] && id in wanted && mutable.value[id]?.loading==true)
                            finish(id,PlacePhotoState(PhotoStatus.ERROR,error="timeout"),elapsed())
                    } catch(e: CancellationException) {
                        source.diagnostic(id,PhotoEvent(PhotoStage.CANCELLED,elapsed(),kind=PhotoFailureKind.CANCELLED))
                        if(epoch==generation && jobs[id]==currentCoroutineContext()[Job] && id in wanted && mutable.value[id]?.loading==true)
                            finish(id,PlacePhotoState(PhotoStatus.ERROR,error="cancelled"),elapsed())
                        throw e
                    } catch(_: Exception) {
                        if(epoch==generation && jobs[id]==currentCoroutineContext()[Job] && id in wanted && mutable.value[id]?.loading==true)
                            finish(id,PlacePhotoState(PhotoStatus.ERROR,error="unknown"),elapsed())
                    } finally {
                        if(epoch==generation && jobs[id]==currentCoroutineContext()[Job]) {
                            jobs.remove(id); background.remove(id); schedule()
                        }
                    }
                }
                jobs[id]=job
                job.start()
            }
        }
    }
}

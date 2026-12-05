package com.acessamogi.app.data.supabase

import com.acessamogi.app.data.DataException
import com.acessamogi.app.data.DataProblem
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import java.io.IOException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

internal class DataOwner(val userId: String) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<DataOwner>
}

data class DataResponse(val json: JsonElement, val total: Long? = null)
fun interface DataHttp {
    suspend fun uploadPhoto(path: String, mime: String, bytes: ByteArray): Unit = throw DataException(DataProblem.CONTRACT)
    suspend fun photo(path: String): ByteArray? = null
    suspend fun uploadAssessmentAttachment(path: String, mime: String, bytes: ByteArray): Unit = throw DataException(DataProblem.CONTRACT)
    suspend fun assessmentAttachment(path: String): ByteArray? = null
    suspend fun request(method: String, resource: String, query: Map<String,String>, body: JsonElement?): DataResponse
}

internal class AppDataHttp(private val client: SupabaseClient, private val config: DisposableSupabaseConfig) : DataHttp {
    private val http = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(java.time.Duration.ofSeconds(25)).build()

    override suspend fun uploadPhoto(path: String, mime: String, bytes: ByteArray) {
        require(path.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")))
        uploadObject("establishment-photos", path, mime, bytes)
    }

    override suspend fun uploadAssessmentAttachment(path: String, mime: String, bytes: ByteArray) {
        requireAssessmentPath(path)
        uploadObject("assessment-photos", path, mime, bytes)
    }

    private fun requireAssessmentPath(path: String) {
        val uuid = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
        require(path.matches(Regex("$uuid/$uuid/[0-9a-f]{64}")))
    }

    private suspend fun uploadObject(bucket: String, path: String, mime: String, bytes: ByteArray) {
        require(mime in setOf("image/jpeg","image/png","image/webp") && bytes.size in 1..10485760)
        client.auth.awaitInitialization()
        val owner=coroutineContext[DataOwner]?.userId ?: throw DataException(DataProblem.SESSION)
        val session=client.auth.currentSessionOrNull() ?: throw DataException(DataProblem.SESSION)
        if(session.user?.id!=owner) throw DataException(DataProblem.SESSION)
        val url=(DisposableSupabaseConfig.URL+"/storage/v1/object/$bucket/"+path).toHttpUrl()
        check(DisposableSupabaseConfig.permits(url.scheme,url.host,url.port))
        val req=Request.Builder().url(url).header("apikey",config.publishableKey)
            .header("Authorization","Bearer ${session.accessToken}").header("x-upsert","false")
            .post(bytes.toRequestBody(mime.toMediaType())).build()
        val status=suspendCancellableCoroutine<Int> { continuation ->
            val call=http.newCall(req)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object: Callback {
                override fun onFailure(call: Call,e: IOException) {
                    if(continuation.isActive) continuation.resumeWithException(DataException(DataProblem.UNKNOWN_DELIVERY))
                }
                override fun onResponse(call: Call,response: Response) {
                    val code=response.use { it.code }
                    if(continuation.isActive) continuation.resume(code)
                }
            })
        }
        if(status in 200..299) return
        // A retry may find the immutable object from an earlier successful upload.
        // Never upsert: accept only the exact same bytes, read under the same session/RLS.
        if(status in setOf(400,409) && readObject(bucket, path)?.contentEquals(bytes)==true) return
        throw DataException(when(status) { 401 -> DataProblem.SESSION;403 -> DataProblem.PERMISSION;429 -> DataProblem.QUOTA;in 500..599 -> DataProblem.UNKNOWN_DELIVERY;else -> DataProblem.INVALID })
    }

    override suspend fun photo(path: String): ByteArray? {
        require(path.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")))
        return readObject("establishment-photos", path)
    }

    override suspend fun assessmentAttachment(path: String): ByteArray? {
        requireAssessmentPath(path)
        return readObject("assessment-photos", path)
    }

    private suspend fun readObject(bucket: String, path: String): ByteArray? {
        client.auth.awaitInitialization()
        val session=client.auth.currentSessionOrNull() ?: throw DataException(DataProblem.SESSION)
        val owner=coroutineContext[DataOwner]?.userId ?: throw DataException(DataProblem.SESSION)
        if(session.user?.id!=owner) throw DataException(DataProblem.SESSION)
        val url=(DisposableSupabaseConfig.URL+"/storage/v1/object/authenticated/$bucket/"+path).toHttpUrl()
        check(DisposableSupabaseConfig.permits(url.scheme,url.host,url.port))
        val request=Request.Builder().url(url).header("apikey",config.publishableKey)
            .header("Authorization","Bearer ${session.accessToken}").build()
        return suspendCancellableCoroutine { continuation ->
            val call=http.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object: Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if(continuation.isActive) continuation.resumeWithException(DataException(DataProblem.NETWORK))
                }
                override fun onResponse(call: Call, response: Response) {
                    try {
                        val bytes=response.use {
                            val body=it.body ?: return@use null
                            if(!it.isSuccessful || body.contentType()?.let { type -> "${type.type}/${type.subtype}" } !in setOf("image/jpeg","image/png","image/webp")) return@use null
                            if(body.contentLength()>10485760) return@use null
                            body.byteStream().use streamUse@ { stream ->
                                val output=java.io.ByteArrayOutputStream()
                                val buffer=ByteArray(8192)
                                var count=stream.read(buffer)
                                while(count!=-1) {
                                    if(output.size()+count>10485760) return@streamUse null
                                    output.write(buffer,0,count); count=stream.read(buffer)
                                }
                                output.toByteArray()
                            }
                        }
                        if(continuation.isActive) continuation.resume(bytes)
                    } catch(_: Exception) {
                        if(continuation.isActive) continuation.resumeWithException(DataException(DataProblem.CONTRACT))
                    }
                }
            })
        }
    }

    override suspend fun request(method: String, resource: String, query: Map<String,String>, body: JsonElement?): DataResponse {
        require(resource.matches(Regex("(?:rpc/)?[a-z_]+")) || resource=="functions/google-place")
        client.auth.awaitInitialization()
        val session = client.auth.currentSessionOrNull() ?: throw DataException(DataProblem.SESSION)
        val owner=coroutineContext[DataOwner]?.userId ?: throw DataException(DataProblem.SESSION)
        if(session.user?.id!=owner) {
            throw DataException(DataProblem.SESSION)
        }
        val path=if(resource=="functions/google-place") "/functions/v1/google-place" else "/rest/v1/$resource"
        val url = (DisposableSupabaseConfig.URL + path).toHttpUrl().newBuilder().apply {
            query.forEach { (key,value) -> addQueryParameter(key,value) }
        }.build()
        if (!DisposableSupabaseConfig.permits(url.scheme,url.host,url.port)) {
            throw DataException(DataProblem.PERMISSION)
        }
        val request = Request.Builder().url(url).header("apikey",config.publishableKey)
            .header("Authorization","Bearer ${session.accessToken}")
            .header("Prefer",when {
                method=="GET" -> "count=exact"
                method=="POST" && resource=="user_accessibility_needs" -> "return=representation,resolution=ignore-duplicates"
                else -> "return=representation"
            })
            .method(method,body?.toString()?.toRequestBody("application/json".toMediaType())).build()
        return suspendCancellableCoroutine { continuation ->
            val call=http.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object: Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if(continuation.isActive) continuation.resumeWithException(DataException(if(method=="GET") DataProblem.NETWORK else DataProblem.UNKNOWN_DELIVERY))
                }
                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use {
                            val raw = response.body?.string().orEmpty()
                            val json = try { if(raw.isBlank()) JsonNull else Json.parseToJsonElement(raw) }
                            catch (_: Exception) { throw DataException(if(method=="GET") DataProblem.CONTRACT else DataProblem.UNKNOWN_DELIVERY) }
                            if (!response.isSuccessful) {
                                throw if(method!="GET" && response.code>=500) DataException(DataProblem.UNKNOWN_DELIVERY) else dataError(response.code,json)
                            }
                            val result=DataResponse(json,response.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull())
                            if(continuation.isActive) continuation.resume(result)
                        }
                    } catch(e: Exception) {
                        val safe = e as? DataException ?: DataException(if(method=="GET") DataProblem.CONTRACT else DataProblem.UNKNOWN_DELIVERY)
                        if(continuation.isActive) continuation.resumeWithException(safe)
                    }
                }
            })
        }
    }
}

internal fun dataError(status: Int, json: JsonElement): DataException {
    val obj = json as? JsonObject
    val code = (obj?.get("code") as? JsonPrimitive)?.content
    val message = (obj?.get("message") as? JsonPrimitive)?.content
    return DataException(when {
        status==401 || code in setOf("PGRST301","PGRST302","PGRST303") -> DataProblem.SESSION
        status==403 -> DataProblem.PERMISSION
        status==409 || code=="23505" || (code=="P0001" && message=="Conflito de revisão") -> DataProblem.CONFLICT
        status>=500 -> DataProblem.SERVER
        status==429 -> DataProblem.QUOTA
        status in 400..499 -> DataProblem.INVALID
        else -> DataProblem.SERVER
    })
}

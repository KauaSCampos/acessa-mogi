package com.acessamogi.app.data.supabase

import com.acessamogi.app.data.*
import com.acessamogi.app.model.*
import kotlinx.serialization.json.*
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException

class SupabaseAppRepository(private val http: DataHttp, private val includeLegacyCatalog: Boolean = true) : AppRepository {
    override suspend fun submitPhotos(userId: String, establishmentId: String, batchId: String, photos: List<PhotoUpload>): List<PhotoReview> = withContext(DataOwner(userId)) {
        require(photos.isNotEmpty() && photos.map { it.id }.distinct().size==photos.size)
        require(photos.all { it.category in PhotoCategories.all && it.mimeType in setOf("image/jpeg","image/png","image/webp") })
        val manifest=JsonArray(photos.map { json("id" to value(it.id),"category" to value(it.category),"caption" to value(it.caption)) })
        val prepared=request("POST","rpc/prepare_photo_batch",body=json("p_id" to value(batchId),"p_establishment_id" to value(establishmentId),"p_photos" to manifest))
        if((prepared as? JsonPrimitive)?.contentOrNull!=batchId) throw DataException(DataProblem.CONTRACT)
        val batch=one("photo_batches",mapOf("id" to "eq.$batchId","user_id" to "eq.$userId"))
        if(batch.text("user_id")!=userId || batch.text("establishment_id")!=establishmentId) throw DataException(DataProblem.CONTRACT)
        for(photo in if(batch.text("submitted_at").isBlank()) photos else emptyList()) {
            val bytes=photo.readBytes()
            if(bytes.isEmpty() || bytes.size>10485760) throw DataException(DataProblem.INVALID)
            http.uploadPhoto(photo.id,photo.mimeType,bytes)
        }
        val submitted=request("POST","rpc/finalize_photo_batch",body=json("p_id" to value(batchId)))
        if((submitted as? JsonPrimitive)?.contentOrNull!=batchId) throw DataException(DataProblem.CONTRACT)
        val rows = all("establishment_photos", filters = mapOf("batch_id" to "eq.$batchId", "user_id" to "eq.$userId"))
        if (rows.size != photos.size || rows.map { it.text("id") }.toSet() != photos.map { it.id }.toSet() ||
            rows.any { it.text("published_at").isBlank() }) throw DataException(DataProblem.CONTRACT)
        rows.map { PhotoReview(it.text("id"), PhotoSendState.PUBLISHED, it.text("category_id"), it.text("caption")) }
    }

    override suspend fun publishedPhotos(userId: String, establishmentId: String, googlePlaceId: String?): List<PublishedPhoto> =
        withContext(DataOwner(userId)) {
            val internal = if (googlePlaceId != null) lookupGooglePlace(googlePlaceId) ?: return@withContext emptyList()
                else establishmentId
            val photos = mutableListOf<PublishedPhoto>()
            val pageSize = 50
            var offset = 0
            do {
                val rows = publicPhotoRows(internal, pageSize, offset)
                photos += rows.mapNotNull { row ->
                    val id = row.text("id")
                    if (row.text("establishment_id") == internal && row.text("object_path") == id)
                        PublishedPhoto(id, row.text("caption")) else null
                }
                offset += rows.size
            } while (rows.size == pageSize)
            photos.distinctBy { it.id }
        }

    override suspend fun publishedPhotoBytes(userId: String, photoId: String): ByteArray? =
        withContext(DataOwner(userId)) { http.photo(photoId) }

    private suspend fun lookupGooglePlace(googlePlaceId: String): String? =
        (request("POST", "rpc/resolve_google_place", body = json("p_place_id" to value(googlePlaceId))) as? JsonPrimitive)
            ?.contentOrNull

    override suspend fun communityCover(userId: String, googlePlaceId: String, accepts: suspend (ByteArray) -> Boolean): ByteArray? = withContext(DataOwner(userId)) {
        // Read-only lookup: never calls the registration Edge Function.
        val internal = lookupGooglePlace(googlePlaceId) ?: return@withContext null
        approvedCover(internal, accepts)
    }
    override suspend fun communityCoverById(userId: String, establishmentId: String, accepts: suspend (ByteArray) -> Boolean): ByteArray? = withContext(DataOwner(userId)) {
        approvedCover(establishmentId, accepts)
    }
    private suspend fun approvedCover(internal: String, accepts: suspend (ByteArray) -> Boolean): ByteArray? {
        var offset = 0
        while (true) {
            val rows = publicPhotoRows(internal, 1, offset)
            val photo = rows.singleOrNull() ?: return null
            val path = photo.text("object_path")
            if (photo.text("establishment_id") != internal || path != photo.text("id")) return null
            http.photo(path)?.let { if (accepts(it)) return it }
            offset++
        }
    }
    private suspend fun publicPhotoRows(establishmentId: String, limit: Int, offset: Int) =
        request("POST", "rpc/list_public_photos", body = json(
            "p_establishment_id" to value(establishmentId),
            "p_limit" to JsonPrimitive(limit),
            "p_offset" to JsonPrimitive(offset),
        )).rows()

    override suspend fun googleSummaries(userId: String, ids: List<String>): Map<String, GoogleAccessibility> = withContext(DataOwner(userId)) {
        require(ids.size<=20)
        request("POST","rpc/google_place_summaries",body=json("p_place_ids" to JsonArray(ids.distinct().map(::value))))
            .rows().associate { it.text("place_id") to GoogleAccessibility(it.text("internal_id"),it["score"]?.jsonPrimitive?.intOrNull,it.requiredInt("ratings")) }
    }
    private suspend fun request(method: String, resource: String, query: Map<String,String> = emptyMap(), body: JsonElement?=null) =
        http.request(method,resource,query,body).json
    private suspend fun all(table: String, order: String="id", filters: Map<String,String> = emptyMap()): List<JsonObject> {
        val rows = mutableListOf<JsonObject>()
        while(true) {
            val result = http.request("GET",table,filters + mapOf("select" to "*","order" to order,"limit" to "100","offset" to rows.size.toString()),null)
            val page = result.json.rows(); rows.addAll(page)
            if (result.total!=null) {
                if(rows.size>=result.total) break
                if(page.isEmpty()) throw DataException(DataProblem.CONTRACT)
            } else if(page.size<100) break
        }
        return rows
    }
    private suspend fun one(table: String, filters: Map<String,String> = emptyMap()) = all(table,if(table=="my_statistics") "user_id" else "id",filters).singleOrNull()
        ?: throw DataException(DataProblem.CONTRACT)

    override suspend fun googleAccessibility(userId: String, placeId: String): Pair<Int?,Int> = withContext(DataOwner(userId)) {
        val row=request("POST","rpc/google_place_accessibility",body=json("p_place_id" to value(placeId))).rows().single()
        row["score"]?.jsonPrimitive?.intOrNull to row.requiredInt("ratings")
    }
    override suspend fun googleFeatures(userId: String, placeIds: List<String>): Map<String, Map<String, Boolean>> =
        withContext(DataOwner(userId)) {
            if (placeIds.isEmpty()) return@withContext emptyMap()
            request("POST", "rpc/google_place_features", body = json("p_place_ids" to JsonArray(placeIds.distinct().map(::value))))
                .rows().groupBy { it.text("place_id") }.mapValues { (_, rows) ->
                    rows.associate { it.text("feature_key") to it.requiredFlag("present") }
                }
        }
    override suspend fun resolveGooglePlace(userId: String, placeId: String): String? = withContext(DataOwner(userId)) {
        val result=request("POST","rpc/resolve_google_place",body=json("p_place_id" to value(placeId)))
        (result as? JsonPrimitive)?.contentOrNull ?: request("POST","functions/google-place",
            body=json("place_id" to value(placeId))).jsonObject.text("id").takeIf { it.isNotBlank() }
    }
    override suspend fun load(userId: String): AppSnapshot = withContext(DataOwner(userId)) {
        val profile = one("profiles",mapOf("id" to "eq.$userId"))
        val statistics = one("my_statistics",mapOf("user_id" to "eq.$userId"))
        if(profile.text("id")!=userId || statistics.text("user_id")!=userId) throw DataException(DataProblem.SESSION)
        val needs = all("user_accessibility_needs","need_id",mapOf("user_id" to "eq.$userId"))
        val achievements = all("my_achievement_progress")
        val historyRows = all("my_history","created_at.desc,id.desc")
        val historyPlaceIds = historyRows
            .filter { it.text("establishment_name") == GENERIC_GOOGLE_PLACE_NAME }
            .map { it.text("establishment_id") }.distinct()
        val googleIds = historyGoogleIds(historyPlaceIds)
        val history = historyRows.map { AppJson.history(it, googleIds[it.text("establishment_id")]) }
        val categoryOrder=listOf("food","health","shopping","bank","pharmacy","education","government")
        val categories = listOf(PlaceCategory("all","Todos","#5F6368","#F1F3F4","LayoutGrid")) + all("place_categories")
            .sortedBy { categoryOrder.indexOf(it.text("id")).takeIf { index -> index>=0 } ?: Int.MAX_VALUE }.map(AppJson::category)
        val criteria = all("accessibility_criteria","position")
        if(criteria.map { it.text("id") }.toSet()!=AccessibilityChecklist.criterionIds || criteria.size!=12) throw DataException(DataProblem.CONTRACT)
        val features = if(includeLegacyCatalog) all("establishment_features","establishment_id,criterion_id") else emptyList()
        val establishments = if(includeLegacyCatalog) all("establishments").map { AppJson.establishment(it,features) } else emptyList()
        AppSnapshot(AccountData(userId,AppJson.profile(profile,statistics,needs,achievements),history),categories,establishments)
    }

    private suspend fun historyGoogleIds(establishmentIds: List<String>): Map<String, String> = buildMap {
        for (ids in establishmentIds.chunked(40)) {
            val rows = try {
                request("GET", "establishments", mapOf(
                    "select" to "id,google_place_id",
                    "id" to ids.joinToString(",", "in.(", ")"),
                    "limit" to ids.size.toString(),
                )).rows()
            } catch (e: CancellationException) {
                throw e
            } catch (_: DataException) {
                continue
            }
            for (row in rows) {
                val id = row.text("id")
                val googleId = row.text("google_place_id")
                if (id in ids && googleId.isNotBlank()) put(id, googleId)
            }
        }
    }
    override suspend fun saveProfile(userId: String, edit: ProfileEdit): Unit = withContext(DataOwner(userId)) {
        if(edit.name.isBlank() || (edit.username.isNotBlank() && !edit.username.matches(Regex("@[a-zA-Z0-9._]{3,40}")))) throw DataException(DataProblem.INVALID)
        val initials = edit.name.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
        val updated = request("POST", "rpc/save_my_profile", body = json(
            "p_name" to value(edit.name.trim()),
            "p_initials" to value(initials),
            "p_username" to if (edit.username.isBlank()) JsonNull else value(edit.username),
            "p_needs" to JsonArray(edit.needs.map { value(needId(it)) }),
        ))
        if ((updated as? JsonPrimitive)?.contentOrNull != userId) throw DataException(DataProblem.CONTRACT)
    }
    override suspend fun assessment(userId: String, establishmentId: String): SavedAssessment? = withContext(DataOwner(userId)) {
        val found = all("assessments",filters=mapOf("establishment_id" to "eq.$establishmentId"))
        if(found.size>1) throw DataException(DataProblem.CONTRACT)
        val row=found.singleOrNull() ?: return@withContext null
        AppJson.assessment(row,all("assessment_answers","criterion_id",mapOf("assessment_id" to "eq.${row.text("id")}")))
    }
    override suspend fun submit(userId: String, command: AssessmentCommand): SavedAssessment = withContext(DataOwner(userId)) {
        if(!AccessibilityChecklist.criterionIds.containsAll(command.selected)) throw DataException(DataProblem.INVALID)
        val body = mutableMapOf<String,JsonElement>("p_id" to value(command.id),"p_selected" to JsonArray(command.selected.sorted().map(::value)),"p_note" to value(command.note))
        val rpc = if (command.attachments.isNotEmpty()) {
            body["p_establishment_id"] = value(command.establishmentId)
            body["p_expected_revision"] = command.expectedRevision?.let(::JsonPrimitive) ?: JsonNull
            body["p_digests"] = JsonArray(command.attachments.map { value(it.digest) })
            for (attachment in command.attachments) {
                val bytes = attachment.readBytes()
                val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                if (digest != attachment.digest || bytes.size !in 1..10485760) throw DataException(DataProblem.INVALID)
                http.uploadAssessmentAttachment("$userId/${command.id}/$digest", attachment.mimeType, bytes)
            }
            "save_assessment_with_attachments"
        } else if(command.expectedRevision==null) {
            body["p_establishment_id"]=value(command.establishmentId); "submit_assessment"
        } else { body["p_expected_revision"]=JsonPrimitive(command.expectedRevision); "update_assessment" }
        val response = request("POST","rpc/$rpc",body=JsonObject(body))
        val result = response as? JsonPrimitive ?: throw DataException(DataProblem.CONTRACT)
        if (rpc == "update_assessment") {
            if (result.intOrNull == null) throw DataException(DataProblem.CONTRACT)
        } else if (result.contentOrNull != command.id) throw DataException(DataProblem.CONTRACT)
        assessment(userId,command.establishmentId)?.takeIf { it.id==command.id } ?: throw DataException(DataProblem.CONTRACT)
    }
    override suspend fun assessmentAttachments(userId: String, assessmentId: String): List<String> = withContext(DataOwner(userId)) {
        all("assessment_attachments", "created_at,digest", mapOf("assessment_id" to "eq.$assessmentId", "user_id" to "eq.$userId"))
            .map { it.text("digest") }
    }

    override suspend fun assessmentAttachment(userId: String, assessmentId: String, digest: String): ByteArray? =
        withContext(DataOwner(userId)) { http.assessmentAttachment("$userId/$assessmentId/$digest") }
    override suspend fun reviews(userId: String, establishmentId: String): List<CommunityReview> = withContext(DataOwner(userId)) {
        val result = mutableListOf<CommunityReview>(); var offset = 0
        while(true) {
            val page = request("POST","rpc/list_public_reviews",body=json("p_establishment_id" to value(establishmentId),
                "p_limit" to JsonPrimitive(100),"p_offset" to JsonPrimitive(offset))).rows()
            result.addAll(page.map(AppJson::review)); if(page.size<100) break; offset+=page.size
        }
        result
    }
}

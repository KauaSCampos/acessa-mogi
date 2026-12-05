package com.acessamogi.app

import com.acessamogi.app.data.*
import com.acessamogi.app.data.supabase.*
import com.acessamogi.app.model.*
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

// Synthetic protocol fixtures only. No SDK client, socket, key or remote account.
class AppRepositoryContractTest {
    private val user="11111111-1111-4111-8111-111111111111"
    private val place="22222222-2222-4222-8222-222222222222"
    private val assessment="33333333-3333-4333-8333-333333333333"
    private fun obj(text: String) = Json.parseToJsonElement(text).jsonObject
    private val profile get()=obj("""{"id":"$user","name":"Real Test","initials":"RT","username":"@real.test"}""")
    private val stats get()=obj("""{"user_id":"$user","member_since":"2026-01-01T00:00:00Z","total_assessments":0,"total_contributions":7,"verified_ratings":0,"assessment_accuracy_percent":0,"total_photos":0,"total_points":0,"level_id":null}""")
    private val saved get()=obj("""{"id":"$assessment","establishment_id":"$place","note":"private","score":0,"revision":1,"created_at":"2026-01-01T00:00:00Z"}""")
    private fun answers(selected: Set<String> = emptySet()) = AccessibilityChecklist.criterionIds.map {
        obj("""{"assessment_id":"$assessment","criterion_id":"$it","present":${it in selected}}""")
    }
    data class Call(val method: String,val resource: String,val query: Map<String,String>,val body: JsonElement?,val owner: String?)
    private inner class Http : DataHttp {
        val uploads=mutableListOf<Triple<String,String,List<Byte>>>()
        val attachmentUploads=mutableListOf<String>()
        override suspend fun uploadAssessmentAttachment(path: String, mime: String, bytes: ByteArray) {
            assertEquals(user, coroutineContext[DataOwner]?.userId)
            attachmentUploads += path
        }
        var uploadFailure=false
        override suspend fun uploadPhoto(path: String,mime: String,bytes: ByteArray) {
            if(uploadFailure) throw DataException(DataProblem.UNKNOWN_DELIVERY)
            uploads.add(Triple(path,mime,bytes.toList()))
        }
        val photoPaths=mutableListOf<String>()
        var unavailablePhoto: String? = null
        override suspend fun photo(path: String): ByteArray? {
            photoPaths.add(path)
            return if (path == unavailablePhoto) null else byteArrayOf(1, 2, 3)
        }
        val calls=mutableListOf<Call>()
        val tables=mutableMapOf<String,List<JsonObject>>(
            "profiles" to listOf(profile),"my_statistics" to listOf(stats),"my_history" to emptyList(),
            "my_achievement_progress" to emptyList(),"user_accessibility_needs" to emptyList(),
            "place_categories" to listOf(obj("""{"id":"food","label":"Alimentação"}""")),
            "accessibility_criteria" to AccessibilityChecklist.criterionIds.map { json("id" to value(it)) },
            "establishment_features" to emptyList(),"establishments" to emptyList(),
            "assessments" to listOf(saved),"assessment_answers" to answers(),
        )
        var handler: ((Call)->DataResponse?)?=null
        override suspend fun request(method: String,resource: String,query: Map<String,String>,body: JsonElement?): DataResponse {
            val call=Call(method,resource,query,body,coroutineContext[DataOwner]?.userId); calls+=call
            handler?.invoke(call)?.let { return it }
            check(method=="GET") { "Unexpected mutation" }
            val rows=tables[resource] ?: error("Unexpected resource")
            val offset=query["offset"]?.toInt() ?: 0
            return DataResponse(JsonArray(rows.drop(offset).take(100)),rows.size.toLong())
        }
    }

    @Test fun googleModeDoesNotDownloadLegacyCatalog() = runTest {
        val http=Http()
        val data=SupabaseAppRepository(http,includeLegacyCatalog=false).load(user)
        assertTrue(data.establishments.isEmpty())
        assertTrue(http.calls.none { it.resource in setOf("establishments","establishment_features") })
    }
    @Test fun genericHistoryNamesResolveByEstablishmentUuidWithoutLoadingTheCatalog() = runTest {
        val unrelated = "66666666-6666-4666-8666-666666666666"
        val http = Http().apply {
            tables["my_history"] = listOf(obj("""{
                "id":"$assessment","kind":"photo","establishment_id":"$place",
                "establishment_name":"Local Google Places","points":10,"photos_count":1,
                "created_at":"2026-11-18T00:00:00Z"
            }"""))
            handler = { call ->
                if (call.resource != "establishments") null else {
                    assertEquals("GET", call.method)
                    assertEquals("id,google_place_id", call.query["select"])
                    assertEquals("in.($place)", call.query["id"])
                    DataResponse(JsonArray(listOf(
                        obj("""{"id":"$unrelated","google_place_id":"wrong"}"""),
                        obj("""{"id":"$place","google_place_id":"bunkyo-fixture"}"""),
                    )))
                }
            }
        }
        val entry = SupabaseAppRepository(http, includeLegacyCatalog = false).load(user).account.contributions.single()
        assertEquals("bunkyo-fixture", entry.googlePlaceId)
        assertEquals(10, entry.points)
        assertEquals(1, entry.photosCount)
    }
    private fun photoHttp(batchId: String, submitted: Boolean = false, published: Boolean = true): Http = Http().apply {
        tables["photo_batches"]=listOf(json("id" to value(batchId),"user_id" to value(user),"establishment_id" to value(place),
            "submitted_at" to if(submitted) value("2026-11-17T00:00:00Z") else JsonNull))
        tables["establishment_photos"]=listOf(json("id" to value(assessment),"published_at" to if(published) value("2026-11-18T00:00:00Z") else JsonNull,"category_id" to value("Entrada / Rampa"),"caption" to value("Entrada")))
        handler={ call -> when(call.resource) {
            "rpc/prepare_photo_batch","rpc/finalize_photo_batch" -> DataResponse(JsonPrimitive(batchId))
            else -> null
        } }
    }
    @Test fun photoUploadReservesUploadsFinalizesAndConfirmsImmediatePublication()=runTest {
        val batchId="44444444-4444-4444-8444-444444444444"; val http=photoHttp(batchId)
        val result=SupabaseAppRepository(http).submitPhotos(user,place,batchId,listOf(PhotoUpload(assessment,"Entrada / Rampa","Entrada","image/jpeg") {byteArrayOf(1,2)}))
        assertEquals(PhotoSendState.PUBLISHED,result.single().status)
        assertEquals(assessment,http.uploads.single().first)
        assertTrue(http.calls.all { it.owner==user })
        val body=http.calls.first().body!!.jsonObject
        assertEquals(setOf("p_id","p_establishment_id","p_photos"),body.keys)
        assertEquals(setOf("id","category","caption"),body["p_photos"]!!.jsonArray.single().jsonObject.keys)
        assertTrue(http.calls.none { it.resource.contains("moderate") || it.resource.contains("point") })
    }
    @Test fun uploadReturnsAnErrorIfTheServerHasNotPublishedThePhoto() = runTest {
        val batchId = "44444444-4444-4444-8444-444444444444"
        val http = photoHttp(batchId, published = false)
        val failure = runCatching {
            SupabaseAppRepository(http).submitPhotos(user, place, batchId,
                listOf(PhotoUpload(assessment, "Outro", "Teste", "image/jpeg") { byteArrayOf(1) }))
        }.exceptionOrNull() as DataException
        assertEquals(DataProblem.CONTRACT, failure.problem)
        assertEquals(1, http.uploads.size)
        assertEquals(1, http.calls.count { it.resource == "establishment_photos" })
    }

    @Test fun uncertainUploadDoesNotFinalizeOrReportSuccess()=runTest {
        val batchId="44444444-4444-4444-8444-444444444444"; val http=photoHttp(batchId).apply {uploadFailure=true}
        try { SupabaseAppRepository(http).submitPhotos(user,place,batchId,listOf(PhotoUpload(assessment,"Entrada / Rampa","Entrada","image/jpeg") {byteArrayOf(1)})); fail() }
        catch(e: DataException) { assertEquals(DataProblem.UNKNOWN_DELIVERY,e.problem) }
        assertTrue(http.calls.none { it.resource=="rpc/finalize_photo_batch" })
    }
    @Test fun alreadySubmittedBatchSkipsStorageAndReturnsActualModerationStatus()=runTest {
        val batchId="44444444-4444-4444-8444-444444444444"; val http=photoHttp(batchId,submitted=true)
        val rows=SupabaseAppRepository(http).submitPhotos(user,place,batchId,listOf(PhotoUpload(assessment,"Entrada / Rampa","Entrada","image/jpeg") {error("Do not reread files")}))
        assertTrue(http.uploads.isEmpty()); assertEquals(PhotoSendState.PUBLISHED,rows.single().status)
    }
    @Test fun pendingUploadRejectsUnsupportedFormatBeforeCreatingManifest()=runTest {
        val http=Http()
        try { SupabaseAppRepository(http).submitPhotos(user,place,"batch",listOf(PhotoUpload(assessment,"Outro","","image/svg+xml"){byteArrayOf(1)})); fail() }
        catch(_: IllegalArgumentException) { }
        assertTrue(http.calls.isEmpty()); assertTrue(http.uploads.isEmpty())
    }
    @Test fun galleryListsOnlyMatchingPublishedRowsAndDownloadsPrivateObjectById() = runTest {
        val http = Http().apply {
            handler = { call ->
                assertEquals("rpc/list_public_photos", call.resource)
                assertEquals(user, call.owner)
                DataResponse(JsonArray(listOf(json(
                    "id" to value(assessment), "object_path" to value(assessment),
                    "establishment_id" to value(place), "caption" to value("Entrada"),
                ))))
            }
        }
        val repo = SupabaseAppRepository(http)
        assertEquals(listOf(PublishedPhoto(assessment, "Entrada")), repo.publishedPhotos(user, place))
        assertTrue(http.photoPaths.isEmpty())
        assertArrayEquals(byteArrayOf(1,2,3), repo.publishedPhotoBytes(user, assessment))
        assertEquals(listOf(assessment), http.photoPaths)
    }

    @Test fun legacyPlaceCoverUsesApprovedPrivateObjectsWithoutGoogleLookupOrPublicUrl()=runTest {
        val http=Http().apply { handler={ call ->
            assertEquals("rpc/list_public_photos",call.resource)
            DataResponse(JsonArray(listOf(json("id" to value(assessment),"object_path" to value(assessment),"establishment_id" to value(place)))))
        } }
        assertArrayEquals(byteArrayOf(1,2,3),SupabaseAppRepository(http).communityCoverById(user,place))
        assertEquals(listOf(assessment),http.photoPaths)
        assertEquals(1,http.calls.size); assertEquals(user,http.calls.single().owner)
    }
    @Test fun communityCoverOnlyReadsPublishedRpcAndAuthenticatedObject()=runTest {
        val http=Http()
        http.handler={ call -> when(call.resource) {
            "rpc/resolve_google_place" -> DataResponse(JsonPrimitive(place))
            "rpc/list_public_photos" -> DataResponse(JsonArray(listOf(json("id" to value(assessment),"object_path" to value(assessment),"establishment_id" to value(place)))))
            else -> error("Unexpected resource")
        } }
        assertArrayEquals(byteArrayOf(1,2,3),SupabaseAppRepository(http).communityCover(user,"google-fixture"))
        assertEquals(listOf(assessment),http.photoPaths)
        assertTrue(http.calls.all { it.owner==user })
        assertEquals(listOf("rpc/resolve_google_place","rpc/list_public_photos"),http.calls.map { it.resource })
        assertEquals(1,http.calls.last().body!!.jsonObject["p_limit"]!!.jsonPrimitive.int)
    }
    @Test fun unavailablePreferredCoverUsesNextApprovedPrivateObject() = runTest {
        val alternate = "44444444-4444-4444-8444-444444444444"
        val offsets = mutableListOf<Int>()
        val http = Http().apply {
            unavailablePhoto = assessment
            handler = { call ->
                assertEquals("rpc/list_public_photos", call.resource)
                val offset = call.body!!.jsonObject.getValue("p_offset").jsonPrimitive.int
                offsets.add(offset)
                val id = listOf(assessment, alternate)[offset]
                DataResponse(JsonArray(listOf(json(
                    "id" to value(id), "object_path" to value(id), "establishment_id" to value(place),
                ))))
            }
        }
        assertArrayEquals(byteArrayOf(1, 2, 3), SupabaseAppRepository(http).communityCoverById(user, place))
        assertEquals(listOf(0, 1), offsets)
        assertEquals(listOf(assessment, alternate), http.photoPaths)
    }

    @Test fun unknownGooglePlaceNeverRegistersForPhotoFallback()=runTest {
        val http=Http(); http.handler={ DataResponse(JsonNull) }
        assertNull(SupabaseAppRepository(http).communityCover(user,"new-place"))
        assertEquals(1,http.calls.size); assertTrue(http.photoPaths.isEmpty())
    }
    @Test fun noPublishedPhotoDoesNotAccessStorage()=runTest {
        val http=Http(); http.handler={ call -> if(call.resource=="rpc/resolve_google_place") DataResponse(JsonPrimitive(place)) else DataResponse(JsonArray(emptyList())) }
        assertNull(SupabaseAppRepository(http).communityCover(user,"google-fixture")); assertTrue(http.photoPaths.isEmpty())
    }
    @Test fun fallbackRejectsMismatchedPlaceOrObjectPath()=runTest {
        val http=Http(); http.handler={ call -> if(call.resource=="rpc/resolve_google_place") DataResponse(JsonPrimitive(place)) else
            DataResponse(JsonArray(listOf(json("id" to value(assessment),"object_path" to value("../private"),"establishment_id" to value(user))))) }
        assertNull(SupabaseAppRepository(http).communityCover(user,"google-fixture")); assertTrue(http.photoPaths.isEmpty())
    }
    @Test fun requestLimitHasItsOwnErrorState() {
        assertEquals(DataProblem.QUOTA,dataError(429,JsonNull).problem)
    }

    @Test fun existingPlaceIdResolvesWithoutProvisioning() = runTest {
        val http=Http()
        http.handler={ call -> if(call.resource=="rpc/resolve_google_place") DataResponse(JsonPrimitive(place)) else null }
        assertEquals(place,SupabaseAppRepository(http).resolveGooglePlace(user,"google-fixture"))
        assertEquals(1,http.calls.size)
        assertEquals("google-fixture",http.calls.single().body!!.jsonObject["p_place_id"]!!.jsonPrimitive.content)
        assertEquals(user,http.calls.single().owner)
    }

    @Test fun newPlaceProvisioningSendsOnlyPlaceIdToTrustedFunction() = runTest {
        val http=Http()
        http.handler={ call -> when(call.resource) {
            "rpc/resolve_google_place" -> DataResponse(JsonNull)
            "functions/google-place" -> DataResponse(json("id" to value(place)))
            else -> null
        } }
        assertEquals(place,SupabaseAppRepository(http).resolveGooglePlace(user,"google-fixture"))
        assertEquals(setOf("place_id"),http.calls.last().body!!.jsonObject.keys)
        assertTrue(http.calls.all { it.owner==user })
    }

    @Test fun emptyAccountUsesOnlyServerValuesAndNoDemoBadgesOrLevels() = runTest {
        val http=Http(); val data=SupabaseAppRepository(http).load(user)
        assertTrue(data.establishments.isEmpty()); assertTrue(data.account.contributions.isEmpty())
        assertEquals("Real Test",data.account.profile.name)
        assertEquals(0,data.account.profile.totalContributions) // assessments, not all contribution kinds
        assertEquals(0,data.account.profile.totalPoints); assertEquals(0,data.account.profile.accuracyPercent)
        assertTrue(data.account.profile.achievements.isEmpty()); assertNull(data.account.profile.levelId)
        assertNull(data.account.profile.goldProgress)
        assertTrue(http.calls.all { it.method=="GET" && it.owner==user })
        assertEquals("user_id",http.calls.first { it.resource=="my_statistics" }.query["order"])
    }

    @Test fun paginationFollowsTotalAndDoesNotTruncateTheCatalog() = runTest {
        val http=Http()
        http.tables["establishments"]=(1..205).map { i -> obj("""{"id":"$i","name":"Local $i","curated_score":null}""") }
        val data=SupabaseAppRepository(http).load(user)
        assertEquals(205,data.establishments.size)
        assertEquals(listOf("0","100","200"),http.calls.filter { it.resource=="establishments" }.map { it.query["offset"] })
    }

    @Test fun missingChecklistCriterionIsAContractFailure() = runTest {
        val http=Http(); http.tables["accessibility_criteria"]=http.tables.getValue("accessibility_criteria").dropLast(1)
        try { SupabaseAppRepository(http).load(user); fail() } catch(e: DataException) { assertEquals(DataProblem.CONTRACT,e.problem) }
    }

    @Test fun profileFromAnotherUserIsRejected() = runTest {
        val http=Http(); http.tables["profiles"]=listOf(obj("""{"id":"other-user"}"""))
        try { SupabaseAppRepository(http).load(user); fail() } catch(e: DataException) { assertEquals(DataProblem.SESSION,e.problem) }
    }

    @Test fun unknownCuratedScoreIsDifferentFromAConfirmedZero() {
        val unknown=AppJson.establishment(obj("""{"id":"$place","name":"Real","curated_score":null}"""),emptyList())
        assertFalse(unknown.scoreKnown); assertFalse(unknown.ratingsKnown); assertFalse(unknown.mapPositionKnown)
        assertTrue(unknown.remote); assertEquals("",unknown.distance); assertEquals("",unknown.photoUrl)
        assertTrue(unknown.features.isEmpty())
        assertTrue(AppJson.establishment(obj("""{"curated_score":0}"""),emptyList()).scoreKnown)
    }

    @Test fun curatedFeaturesMapCriterionIdsToOriginalFigmaFeatureKeys() {
        val feature=obj("""{"establishment_id":"$place","criterion_id":"wide-entrance","present":false}""")
        val p=AppJson.establishment(obj("""{"id":"$place"}"""),listOf(feature))
        assertEquals(mapOf("wideEntrance" to false),p.features)
    }

    @Test fun achievementsUseOnlyRealUnlocksAndServerDefinedProgress() {
        val badges=listOf(
            obj("""{"id":"b1","label":"Bronze","emoji":"B","color":"#CD7F32","assessment_threshold":null,"unlocked_at":null}"""),
            obj("""{"id":"gold","label":"Avaliador Ouro","emoji":"G","color":"#F9AB00","assessment_threshold":50,"current_assessments":49,"unlocked_at":null}""")
        )
        val p=AppJson.profile(profile,stats,emptyList(),badges)
        assertTrue(p.achievements.isEmpty()); assertEquals(49 to 50,p.goldProgress)
        val unlocked=badges[1]+mapOf("unlocked_at" to value("2026-01-01T00:00:00Z"))
        val gold=AppJson.profile(profile,stats,emptyList(),listOf(JsonObject(unlocked)))
        assertEquals(listOf("gold"),gold.achievements.map { it.id }); assertNull(gold.goldProgress)
    }

    @Test fun publicReviewDoesNotInventPrivateAccessibilityNeeds() {
        val r=AppJson.review(obj("""{"id":"x","public_name":"Pseudônimo","public_initials":"P","shared_need_id":null,"created_at":"2026-01-01T00:00:00Z","score":80}"""))
        assertNull(r.disability); assertEquals("Pseudônimo",r.userName)
    }

    @Test fun allTwelveNegativeAnswersAreDecodedAsAValidZero() {
        val a=AppJson.assessment(saved,answers())
        assertEquals(0,a.score); assertTrue(a.selected.isEmpty()); assertEquals(1,a.revision)
        assertThrows(DataException::class.java) { AppJson.assessment(saved,answers().dropLast(1)) }
    }

    @Test fun submissionUsesValidatedRpcAndNeverSendsPointsScoreOrUserId() = runTest {
        val http=Http()
        http.handler={ if(it.resource=="rpc/submit_assessment") DataResponse(value(assessment)) else null }
        val a=SupabaseAppRepository(http).submit(user,AssessmentCommand(assessment,place,emptySet(),"private",null))
        assertEquals(0,a.score)
        val rpc=http.calls.single { it.method=="POST" }
        assertEquals(setOf("p_id","p_establishment_id","p_selected","p_note"),rpc.body!!.jsonObject.keys)
        assertTrue(rpc.body.jsonObject.getValue("p_selected").jsonArray.isEmpty())
        assertEquals(user,rpc.owner)
    }

    @Test fun updateSendsExpectedRevisionAndDecodesScalarRevision() = runTest {
        val http=Http(); http.handler={ if(it.resource=="rpc/update_assessment") DataResponse(JsonPrimitive(2)) else null }
        SupabaseAppRepository(http).submit(user,AssessmentCommand(assessment,place,setOf("ramp"),"changed",1))
        val body=http.calls.single { it.method=="POST" }.body!!.jsonObject
        assertEquals(1,body.getValue("p_expected_revision").jsonPrimitive.int)
        assertFalse(body.containsKey("p_establishment_id")); assertFalse(body.containsKey("points"))
    }

    @Test fun malformedRpcResponseIsNotPresentedAsSuccess() = runTest {
        val http=Http(); http.handler={ if(it.resource.startsWith("rpc/")) DataResponse(JsonArray(listOf(value(assessment)))) else null }
        try { SupabaseAppRepository(http).submit(user,AssessmentCommand(assessment,place,emptySet(),"",null)); fail() }
        catch(e: DataException) { assertEquals(DataProblem.CONTRACT,e.problem) }
    }

    @Test fun assessmentUploadsImmutableAttachmentsBeforeSavingAndRetriesWithSamePath() = runTest {
        val http = Http()
        val bytes = "abc".encodeToByteArray()
        val digest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        val path = "$user/$assessment/$digest"
        http.handler = {
            if (it.resource == "rpc/save_assessment_with_attachments") {
                assertEquals(path, http.attachmentUploads.last())
                assertEquals(user, it.owner)
                val manifest = it.body!!.jsonObject
                assertEquals(listOf(value(digest)), manifest.getValue("p_digests").jsonArray)
                assertFalse(manifest.containsKey("points"))
                DataResponse(value(assessment))
            } else null
        }
        val repository = SupabaseAppRepository(http)
        val command = AssessmentCommand(assessment, place, emptySet(), "private", null,
            listOf(AssessmentAttachmentUpload(digest, "image/jpeg") { bytes }))
        repeat(2) { assertEquals(assessment, repository.submit(user, command).id) }
        assertEquals(listOf(path, path), http.attachmentUploads)
        assertTrue(http.uploads.isEmpty())
    }

    @Test fun profileAndNeedsUseOneOwnerScopedRpcWithoutGamificationFields() = runTest {
        val http = Http()
        http.handler = { if (it.resource == "rpc/save_my_profile") DataResponse(value(user)) else null }
        SupabaseAppRepository(http).saveProfile(user,ProfileEdit("New Name","@new.name",setOf(AccessibilityNeed.VISUAL)))
        val write = http.calls.single()
        assertEquals("POST", write.method)
        assertEquals("rpc/save_my_profile", write.resource)
        assertEquals(user, write.owner)
        val body = write.body!!.jsonObject
        assertEquals(setOf("p_name", "p_initials", "p_username", "p_needs"), body.keys)
        assertEquals(listOf(value("visual")), body.getValue("p_needs").jsonArray)
    }

    @Test fun invalidProfileDoesNotStartAnyHttpOperation() = runTest {
        val http=Http()
        try { SupabaseAppRepository(http).saveProfile(user,ProfileEdit("","invalid",emptySet())); fail() }
        catch(e: DataException) { assertEquals(DataProblem.INVALID,e.problem) }
        assertTrue(http.calls.isEmpty())
    }

    @Test fun errorsAreSafeAndDistinguishPermissionsConflictsAndExpiredSessions() {
        assertEquals(DataProblem.SESSION,dataError(401,JsonNull).problem)
        assertEquals(DataProblem.PERMISSION,dataError(403,obj("""{"code":"42501"}""")).problem)
        assertEquals(DataProblem.CONFLICT,dataError(400,obj("""{"code":"P0001","message":"Conflito de revisão"}""")).problem)
        assertEquals(DataProblem.CONFLICT,dataError(409,JsonNull).problem)
        assertEquals(DataProblem.SERVER,dataError(503,JsonNull).problem)
        val error=dataError(400,obj("""{"message":"synthetic-private-credential"}"""))
        assertFalse(error.toString().contains("synthetic-private-credential"))
    }

    @Test fun missingMandatoryAnswerOrStatisticsCannotBecomeAFalseZero() {
        val invalid=answers().toMutableList()
        invalid[0]=JsonObject(invalid[0]-"present")
        assertThrows(DataException::class.java) { AppJson.assessment(saved,invalid) }
        assertThrows(DataException::class.java) { AppJson.assessment(JsonObject(saved-"score"),answers()) }
        assertThrows(DataException::class.java) { AppJson.profile(profile,JsonObject(stats-"total_points"),emptyList(),emptyList()) }
    }

    @Test fun historyUsesActualLedgerAmountAndPreservesZeroAndWrittenReviewScores() {
        val base=obj("""{"id":"contribution","kind":"checklist","assessment_id":"$assessment","establishment_name":"Local real","category_label":"Educação","created_at":"2026-01-01T00:00:00Z","checklist_score":0,"points":50,"verified":false}""")
        val checklist=AppJson.history(base)
        assertEquals(50,checklist.points); assertEquals(0,checklist.score); assertEquals(assessment,checklist.assessmentId)
        val review=AppJson.history(JsonObject(base+mapOf("kind" to value("review"),"checklist_score" to JsonNull,"written_review_score" to JsonPrimitive(80),"points" to JsonPrimitive(0))))
        assertEquals(0,review.points); assertEquals(80,review.score)
    }

    @Test fun postgresTimestampOffsetsAndMicrosecondsAreDecodedWithoutInventingDates() {
        assertEquals(stamp("2026-11-11T12:34:56.123456Z"),stamp("2026-11-11T12:34:56.123456+00:00"))
        assertEquals("11/11/2026",date("2026-11-11T12:34:56.123456+00:00"))
        assertThrows(DataException::class.java) { stamp("not-a-date") }
    }
}

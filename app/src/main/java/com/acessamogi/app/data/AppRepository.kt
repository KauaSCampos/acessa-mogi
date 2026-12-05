package com.acessamogi.app.data

import com.acessamogi.app.model.*

enum class DataProblem { SESSION, NETWORK, UNKNOWN_DELIVERY, CONFLICT, PERMISSION, INVALID, SERVER, CONTRACT, QUOTA }
class DataException(val problem: DataProblem) : Exception(problem.name)

data class ProfileEdit(val name: String, val username: String, val needs: Set<AccessibilityNeed>)
data class AccountData(val userId: String, val profile: MockProfile, val contributions: List<Contribution>)
data class AppSnapshot(val account: AccountData, val categories: List<PlaceCategory>, val establishments: List<Establishment>)
data class SavedAssessment(val id: String, val establishmentId: String, val selected: Set<String>,
    val note: String, val revision: Int, val score: Int, val createdAt: Long)
// Immutable command, retained across uncertain HTTP outcomes. Never sends score, points or user_id.
data class AssessmentCommand(val id: String, val establishmentId: String, val selected: Set<String>,
    val note: String, val expectedRevision: Int?, val attachments: List<AssessmentAttachmentUpload> = emptyList())
data class AssessmentAttachmentUpload(val digest: String, val mimeType: String, val readBytes: suspend () -> ByteArray)
data class PhotoUpload(val id: String, val category: String, val caption: String, val mimeType: String,
                       val readBytes: suspend () -> ByteArray)

data class PublishedPhoto(val id: String, val caption: String)

interface AppRepository {
    suspend fun submitPhotos(userId: String, establishmentId: String, batchId: String, photos: List<PhotoUpload>): List<PhotoReview> =
        throw DataException(DataProblem.CONTRACT)
    suspend fun publishedPhotos(userId: String, establishmentId: String, googlePlaceId: String? = null): List<PublishedPhoto> = emptyList()
    suspend fun publishedPhotoBytes(userId: String, photoId: String): ByteArray? = null
    suspend fun communityCover(userId: String, googlePlaceId: String, accepts: suspend (ByteArray) -> Boolean = { true }): ByteArray? = null
    suspend fun communityCoverById(userId: String, establishmentId: String, accepts: suspend (ByteArray) -> Boolean = { true }): ByteArray? = null
    suspend fun googleSummaries(userId: String, ids: List<String>): Map<String, GoogleAccessibility> = emptyMap()
    suspend fun googleAccessibility(userId: String, placeId: String): Pair<Int?,Int> = null to 0
    suspend fun googleFeatures(userId: String, placeIds: List<String>): Map<String, Map<String, Boolean>> = emptyMap()
    suspend fun resolveGooglePlace(userId: String, placeId: String): String? = null
    suspend fun load(userId: String): AppSnapshot
    suspend fun saveProfile(userId: String, edit: ProfileEdit)
    suspend fun assessment(userId: String, establishmentId: String): SavedAssessment?
    suspend fun assessmentAttachments(userId: String, assessmentId: String): List<String> = emptyList()
    suspend fun assessmentAttachment(userId: String, assessmentId: String, digest: String): ByteArray? = null
    suspend fun submit(userId: String, command: AssessmentCommand): SavedAssessment
    suspend fun reviews(userId: String, establishmentId: String): List<CommunityReview>
}
data class GoogleAccessibility(val internalId: String, val score: Int?, val ratings: Int)

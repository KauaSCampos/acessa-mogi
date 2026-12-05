package com.acessamogi.app.model

object PhotoCategories {
    val all = listOf("Entrada / Rampa", "Elevador", "Banheiro", "Estacionamento",
        "Piso Tátil", "Corredor", "Sinalização", "Outro")
    const val pointsPerPhoto = 10
}

data class LocalPhotoImage(val reference: String, val mimeType: String, val width: Int, val height: Int) : java.io.Serializable
data class PhotoCaptureTarget(val uri: String, val reference: String) : java.io.Serializable
enum class PhotoSendState { LOCAL_DRAFT, TEMPORARY_LOCAL, PUBLISHED }
data class PhotoReview(val id: String, val status: PhotoSendState, val category: String, val caption: String) : java.io.Serializable
data class EstablishmentPhoto(
    val id: String, val establishmentId: String, val image: LocalPhotoImage,
    val category: String, val caption: String, val sendState: PhotoSendState = PhotoSendState.LOCAL_DRAFT,
) : java.io.Serializable
data class LocalPhotoBatch(val id: String, val establishmentId: String, val photos: List<EstablishmentPhoto>,
                          val createdAtEpochMillis: Long) : java.io.Serializable {
    val expectedRewardPoints: Int get() = photos.size * PhotoCategories.pointsPerPhoto
    val creditedPoints: Int get() = 0
    val sendState: PhotoSendState get() = photos.firstOrNull()?.sendState ?: PhotoSendState.TEMPORARY_LOCAL
}

enum class PhotoSource { GALLERY, CAMERA }
data class PhotoRequest(val id: String, val sessionId: String, val source: PhotoSource,
                        val captureTarget: PhotoCaptureTarget? = null) : java.io.Serializable
data class PhotoFlowState(
    val sessionId: String, val establishmentId: String,
    val photos: List<EstablishmentPhoto> = emptyList(),
    val pendingImages: List<LocalPhotoImage> = emptyList(),
    val showEditor: Boolean = false,
    val category: String = PhotoCategories.all.first(), val caption: String = "",
    val request: PhotoRequest? = null, val busy: Boolean = false,
    val error: String? = null, val completedBatch: LocalPhotoBatch? = null,
    val uploadStarted: Boolean = false,
) : java.io.Serializable {
    val expectedRewardPoints: Int get() = photos.size * PhotoCategories.pointsPerPhoto
    val canConfirm: Boolean get() = photos.isNotEmpty() && pendingImages.isEmpty() && request == null && !busy && completedBatch == null
}

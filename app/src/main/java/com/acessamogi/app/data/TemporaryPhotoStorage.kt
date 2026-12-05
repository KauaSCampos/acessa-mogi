package com.acessamogi.app.data

import com.acessamogi.app.model.LocalPhotoImage
import com.acessamogi.app.model.PhotoCaptureTarget

// Implementations own temporary copies only, never the user's gallery originals.
interface TemporaryPhotoStorage {
    fun bytes(image: LocalPhotoImage): ByteArray = throw java.io.IOException("Leitura indisponível")
    fun importImage(uri: String): LocalPhotoImage
    fun createCapture(): PhotoCaptureTarget
    fun releaseCapture(target: PhotoCaptureTarget)
    fun isReadable(image: LocalPhotoImage): Boolean
    fun release(image: LocalPhotoImage)
    fun clear()
}

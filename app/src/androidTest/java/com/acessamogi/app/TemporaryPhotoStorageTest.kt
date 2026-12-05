package com.acessamogi.app

import android.graphics.Bitmap
import android.os.Parcel
import androidx.core.os.bundleOf
import com.acessamogi.app.data.MockRepository
import com.acessamogi.app.model.PhotoSource
import com.acessamogi.app.ui.main.MainUiState
import com.acessamogi.app.ui.main.PhotoFlowController
import com.acessamogi.app.ui.main.SavedPhotoDraft
import androidx.test.platform.app.InstrumentationRegistry
import com.acessamogi.app.data.AndroidTemporaryPhotoStorage
import com.acessamogi.app.data.decodePhotoPreview
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class TemporaryPhotoStorageTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun approvedStorageBytesDecodeIntoCommunityCoverWithGooglePhotosDisabled() = kotlinx.coroutines.runBlocking {
        val bitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
        val bytes = java.io.ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
            it.toByteArray()
        }
        bitmap.recycle()
        val decoder = com.acessamogi.app.data.places.AndroidPlacePhotos(context) { error("Google Photos disabled") }
        assertFalse(decoder.enabled)
        val cover = decoder.community(bytes)!!
        assertFalse(cover.google)
        assertTrue(cover.image is android.graphics.drawable.BitmapDrawable)
    }

    @Test fun savedInstanceStateKeepsCameraTargetDraftAndPhotosAcrossProcessRecreation() {
        val originalStorage = AndroidTemporaryPhotoStorage(context)
        val parcel = Parcel.obtain()
        try {
            val place = MockRepository.establishments.first()
            val controller = PhotoFlowController().apply { open(place.id) }
            val target = originalStorage.createCapture()
            val bitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
            File(target.reference).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            val previous = originalStorage.importImage(target.uri)
            bitmap.eraseColor(android.graphics.Color.RED)
            File(target.reference).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            bitmap.recycle()
            val gallery = controller.beginRequest(PhotoSource.GALLERY)!!
            controller.acceptImages(gallery, listOf(previous))
            controller.usePhoto()
            controller.selectCategory("Elevador")
            controller.updateCaption("Painel em braille")
            controller.beginRequest(PhotoSource.CAMERA, target)
            val saved = SavedPhotoDraft("owner", MainUiState(detailPlaceId = place.id), place,
                controller.state!!, originalStorage.directoryId)
            parcel.writeBundle(bundleOf("draft" to saved))
            parcel.setDataPosition(0)
            @Suppress("DEPRECATION")
            val restored = parcel.readBundle(SavedPhotoDraft::class.java.classLoader)!!
                .getSerializable("draft") as SavedPhotoDraft
            assertEquals(saved, restored)

            val storage = AndroidTemporaryPhotoStorage(context, restored.directoryId!!,
                restored.draft.photos.map { it.image })
            val flow = PhotoFlowController(storage::release, storage::releaseCapture)
            flow.restore(restored.draft)
            val request = flow.state!!.request!!
            assertEquals(place.id, restored.navigation.detailPlaceId)
            assertEquals(target, request.captureTarget)
            assertTrue(flow.startReading(request))
            assertFalse(flow.startReading(request))
            val capture = storage.importImage(request.captureTarget!!.uri)
            flow.acceptImages(request, listOf(capture))
            assertEquals(listOf(capture), flow.state!!.pendingImages)
            assertEquals("Elevador", flow.state!!.category)
            assertEquals("Painel em braille", flow.state!!.caption)
            assertFalse(File(target.reference).exists())
            assertTrue(storage.isReadable(previous))
        } finally {
            parcel.recycle()
            originalStorage.clear()
        }
    }

    @Test fun captureImportsActualPixelsAndCopySurvivesSourceRemoval() {
        val storage = AndroidTemporaryPhotoStorage(context)
        try {
            val target = storage.createCapture()
            val bitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLUE) }
            File(target.reference).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            bitmap.recycle()
            val image = storage.importImage(target.uri)
            storage.releaseCapture(target)
            assertFalse(File(target.reference).exists())
            assertEquals(32, image.width)
            assertEquals(24, image.height)
            assertTrue(storage.isReadable(image))
            val preview = decodePhotoPreview(image.reference, 128)!!
            assertTrue(android.graphics.Color.blue(preview.getPixel(8, 8)) > 200)
            preview.recycle()
            storage.release(image)
            assertFalse(File(image.reference).exists())
        } finally { storage.clear() }
    }

    @Test fun identicalImagesShareCopyAndOriginalIsNeverDeletedByRelease() {
        val storage = AndroidTemporaryPhotoStorage(context)
        try {
            val target = storage.createCapture()
            val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            File(target.reference).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            val first = storage.importImage(target.uri)
            val second = storage.importImage(target.uri)
            assertEquals(first.reference, second.reference)
            storage.release(first)
            assertTrue(File(second.reference).exists())
            storage.release(second)
            assertFalse(File(second.reference).exists())
            assertTrue(File(target.reference).exists())
            storage.releaseCapture(target)
        } finally { storage.clear() }
    }

    @Test fun invalidImagesAndMissingAccessAreRejectedWithoutLeavingImportedCopies() {
        val storage = AndroidTemporaryPhotoStorage(context)
        try {
            val target = storage.createCapture()
            File(target.reference).writeText("not an image")
            assertTrue(runCatching { storage.importImage(target.uri) }.isFailure)
            assertTrue(runCatching { storage.importImage("content://unavailable.provider/missing") }.isFailure)
            assertTrue(File(target.reference).parentFile!!.listFiles()!!.none { it.extension == "part" || it.extension == "image" })
            storage.releaseCapture(target)
        } finally { storage.clear() }
    }

    @Test fun canceledCaptureDeletesOnlyItsOwnedTemporaryFile() {
        val storage = AndroidTemporaryPhotoStorage(context)
        try {
            val target = storage.createCapture()
            assertTrue(File(target.reference).exists())
            storage.releaseCapture(target)
            assertFalse(File(target.reference).exists())
        } finally { storage.clear() }
    }
}

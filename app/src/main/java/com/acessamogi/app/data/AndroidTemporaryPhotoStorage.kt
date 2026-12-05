package com.acessamogi.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.acessamogi.app.model.LocalPhotoImage
import com.acessamogi.app.model.PhotoCaptureTarget
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

class AndroidTemporaryPhotoStorage(
    context: Context,
    internal val directoryId: String = UUID.randomUUID().toString(),
    restoredImages: List<LocalPhotoImage> = emptyList(),
) : TemporaryPhotoStorage {
    private val app = context.applicationContext
    private val root = File(app.cacheDir, "photo-sessions")
    private val directory: File
    private val references = mutableMapOf<String, Int>()
    private var closed = false
    private val lock = Any()

    init {
        synchronized(activeDirectories) {
            check(root.mkdirs() || root.isDirectory)
            require(UUID.fromString(directoryId).toString() == directoryId)
            directory = File(root, directoryId).apply { check(mkdir() || isDirectory) }
            activeDirectories.add(directory.absolutePath)
            val cutoff = System.currentTimeMillis() - java.util.concurrent.TimeUnit.DAYS.toMillis(7)
            root.listFiles()?.filter {
                it.isDirectory && it.absolutePath !in activeDirectories && it.lastModified() < cutoff
            }?.forEach { it.deleteRecursively() }
            restoredImages.forEach { image ->
                ownedFile(image.reference)?.let { file ->
                    references[file.absolutePath] = (references[file.absolutePath] ?: 0) + 1
                }
            }
        }
    }

    override fun importImage(uri: String): LocalPhotoImage {
        val source = Uri.parse(uri)
        require(source.scheme == "content") { "A imagem deve ser fornecida pelo seletor ou pela câmera." }
        synchronized(lock) { check(!closed) }
        val partial = File(directory, "${UUID.randomUUID()}.part")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            app.contentResolver.openInputStream(source)?.use { input ->
                partial.outputStream().buffered().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total=0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total+=count
                        if(total>10485760) throw IOException("Limite de 10 MiB por foto")
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                    }
                }
            } ?: throw IOException("Imagem indisponível")
            val image = inspect(partial)
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            synchronized(lock) {
                check(!closed)
                val destination = File(directory, "$hash.image")
                if (!destination.exists() && !partial.renameTo(destination)) throw IOException("Falha ao preparar a imagem")
                references[destination.absolutePath] = (references[destination.absolutePath] ?: 0) + 1
                return image.copy(reference = destination.absolutePath)
            }
        } finally { partial.delete() }
    }

    override fun createCapture(): PhotoCaptureTarget = synchronized(lock) {
        check(!closed)
        val file = File.createTempFile("capture-", ".jpg", directory)
        try {
            PhotoCaptureTarget(FileProvider.getUriForFile(app, "${app.packageName}.photo-files", file).toString(), file.absolutePath)
        } catch (error: Exception) { file.delete(); throw error }
    }
    override fun releaseCapture(target: PhotoCaptureTarget) { ownedFile(target.reference)?.delete() }
    override fun release(image: LocalPhotoImage) = synchronized(lock) {
        val file = ownedFile(image.reference) ?: return@synchronized
        val count = references[image.reference] ?: return@synchronized
        if (count <= 1) { references.remove(image.reference); file.delete() }
        else references[image.reference] = count - 1
    }
    override fun isReadable(image: LocalPhotoImage): Boolean = runCatching {
        val file = ownedFile(image.reference) ?: return false
        inspect(file)
        true
    }.getOrDefault(false)
    override fun bytes(image: LocalPhotoImage): ByteArray {
        val file=ownedFile(image.reference) ?: throw IOException("Imagem fora da sessão")
        inspect(file)
        if(file.length() !in 1L..10485760L) throw IOException("Tamanho inválido")
        return file.readBytes()
    }
    override fun clear() {
        synchronized(lock) {
            closed = true
            references.clear()
            directory.deleteRecursively()
        }
        synchronized(activeDirectories) { activeDirectories.remove(directory.absolutePath) }
    }
    private fun ownedFile(reference: String): File? {
        val file = File(reference)
        return if (file.parentFile?.canonicalFile == directory.canonicalFile) file else null
    }
    private fun inspect(file: File): LocalPhotoImage {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        val mime = options.outMimeType ?: throw IOException("Imagem inválida")
        if (mime !in setOf("image/jpeg","image/png","image/webp") || file.length() !in 1L..10485760L || options.outWidth <= 0 || options.outHeight <= 0) throw IOException("Imagem inválida")
        val bitmap = decodePhotoPreview(file.absolutePath, 128) ?: throw IOException("Imagem ilegível")
        bitmap.recycle()
        return LocalPhotoImage(file.absolutePath, mime, options.outWidth, options.outHeight)
    }
    private companion object { val activeDirectories = mutableSetOf<String>() }
}

// Downsample off the main thread and respect EXIF orientation, including mirrored captures.
internal fun decodePhotoPreview(reference: String, targetSize: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(reference, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > targetSize * 2) sample *= 2
    val bitmap = BitmapFactory.decodeFile(reference, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val orientation = runCatching { ExifInterface(reference).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }.getOrDefault(1)
    val matrix = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(-90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
        }
    }
    if (matrix.isIdentity) return bitmap
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also { if (it !== bitmap) bitmap.recycle() }
}

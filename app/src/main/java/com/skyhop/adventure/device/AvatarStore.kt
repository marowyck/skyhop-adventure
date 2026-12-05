package com.skyhop.adventure.device

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File

/** Guarda a selfie que vira o rosto do herói. A foto fica só no aparelho. */
class AvatarStore(private val context: Context) {
    private val avatarFile = File(context.filesDir, "avatar.png")
    private val captureFile = File(context.cacheDir, "captures/selfie.jpg")

    /** Endereço temporário onde o app de câmera grava a foto. */
    fun newCaptureUri(): Uri {
        captureFile.parentFile?.mkdirs()
        captureFile.delete()
        return FileProvider.getUriForFile(context, "${context.packageName}.files", captureFile)
    }

    /** Endireita, recorta no centro, reduz e salva. */
    fun saveFromCapture(): Boolean {
        if (!captureFile.exists() || captureFile.length() == 0L) return false
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(captureFile.path, bounds)
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SIZE) sample *= 2
        val photo = BitmapFactory.decodeFile(
            captureFile.path,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return false

        val matrix = Matrix()
        val exif = ExifInterface(captureFile)
        if (exif.isFlipped) matrix.postScale(-1f, 1f)
        matrix.postRotate(exif.rotationDegrees.toFloat())

        val side = minOf(photo.width, photo.height)
        matrix.postScale(SIZE.toFloat() / side, SIZE.toFloat() / side)
        val avatar = Bitmap.createBitmap(
            photo, (photo.width - side) / 2, (photo.height - side) / 2, side, side, matrix, true,
        )
        avatarFile.outputStream().use { avatar.compress(Bitmap.CompressFormat.PNG, 100, it) }
        captureFile.delete()
        return true
    }

    fun load(): Bitmap? = if (avatarFile.exists()) BitmapFactory.decodeFile(avatarFile.path) else null

    fun delete() {
        avatarFile.delete()
    }

    /** Copia a selfie atual para uma entrada do ranking, que não muda se a foto mudar depois. */
    fun snapshot(stamp: Long): String? {
        if (!avatarFile.exists()) return null
        val copy = File(rankingDir(), "$stamp.png")
        avatarFile.copyTo(copy, overwrite = true)
        return copy.path
    }

    fun clearSnapshots() {
        rankingDir().deleteRecursively()
    }

    private fun rankingDir() = File(context.filesDir, "ranking").apply { mkdirs() }

    private companion object {
        const val SIZE = 256
    }
}

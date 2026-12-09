package com.hisabati.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream

/** صور الوصولات تُحفظ داخل التطبيق في مجلد receipts ويُخزَّن مسارها النسبي فقط */
object Receipts {
    fun dir(c: Context): File = File(c.filesDir, "receipts").apply { mkdirs() }

    fun newFile(c: Context): File = File(dir(c), "r_${System.currentTimeMillis()}.jpg")

    fun rel(f: File): String = "receipts/${f.name}"

    fun file(c: Context, rel: String): File = File(c.filesDir, rel)

    fun uri(c: Context, f: File): Uri = FileProvider.getUriForFile(c, "${c.packageName}.files", f)

    fun delete(c: Context, rel: String?) {
        if (rel != null) file(c, rel).delete()
    }

    fun copyFrom(c: Context, uri: Uri): File? = try {
        val f = newFile(c)
        val ok = c.contentResolver.openInputStream(uri)?.use { input ->
            f.outputStream().use { out -> input.copyTo(out) }
            true
        } ?: false
        if (ok) f else null
    } catch (e: Exception) {
        null
    }

    fun load(f: File, maxPx: Int): Bitmap? {
        if (!f.exists()) return null
        return try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, o)
            var sample = 1
            while (o.outWidth / (sample * 2) >= maxPx || o.outHeight / (sample * 2) >= maxPx) sample *= 2
            val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
            val deg = try {
                when (ExifInterface(f.path).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } catch (e: Exception) {
                0f
            }
            if (deg == 0f) {
                bmp
            } else {
                val m = Matrix().apply { postRotate(deg) }
                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
        } catch (e: Throwable) {
            null
        }
    }

    /** تصغير الصورة لتوفير المساحة وتصحيح اتجاهها */
    fun shrink(f: File) {
        try {
            val b = load(f, 1600) ?: return
            FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        } catch (e: Throwable) {
            // نُبقي الصورة الأصلية
        }
    }
}

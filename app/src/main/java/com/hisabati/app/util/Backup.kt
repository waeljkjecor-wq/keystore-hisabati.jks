package com.hisabati.app.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.hisabati.app.data.AppDatabase
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** نسخة احتياطية كاملة: قاعدة البيانات + صور الوصولات في ملف ZIP واحد */
object Backup {
    private const val DB_ENTRY = "hisabati.db"

    fun export(c: Context, out: Uri) {
        val db = AppDatabase.get(c)
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        val dbFile = c.getDatabasePath(AppDatabase.NAME)
        val os = c.contentResolver.openOutputStream(out) ?: throw IllegalStateException("no stream")
        os.use { stream ->
            ZipOutputStream(stream).use { zip ->
                zip.putNextEntry(ZipEntry(DB_ENTRY))
                dbFile.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                Receipts.dir(c).listFiles()?.forEach { f ->
                    if (f.isFile) {
                        zip.putNextEntry(ZipEntry("receipts/${f.name}"))
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
        }
    }

    /** يعيد true عند النجاح. يجب إعادة تشغيل التطبيق بعدها مباشرة */
    fun restore(c: Context, uri: Uri): Boolean {
        val tmp = File(c.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        var hasDb = false
        val input = c.contentResolver.openInputStream(uri) ?: return false
        input.use { ins ->
            ZipInputStream(ins).use { zip ->
                var e = zip.nextEntry
                while (e != null) {
                    val name = e.name
                    val allowed = name == DB_ENTRY ||
                        (name.startsWith("receipts/") && !name.contains("..") && name.count { it == '/' } == 1)
                    if (!e.isDirectory && allowed) {
                        val f = File(tmp, name)
                        f.parentFile?.mkdirs()
                        f.outputStream().use { zip.copyTo(it) }
                        if (name == DB_ENTRY) hasDb = true
                    }
                    zip.closeEntry()
                    e = zip.nextEntry
                }
            }
        }
        val newDb = File(tmp, DB_ENTRY)
        if (!hasDb || !newDb.exists()) return false
        val header = newDb.inputStream().use { s ->
            val b = ByteArray(15)
            val n = s.read(b)
            if (n < 15) "" else String(b, Charsets.US_ASCII)
        }
        if (header != "SQLite format 3") return false

        AppDatabase.closeInstance()
        val dbFile = c.getDatabasePath(AppDatabase.NAME)
        File(dbFile.path + "-wal").delete()
        File(dbFile.path + "-shm").delete()
        newDb.copyTo(dbFile, overwrite = true)
        File(tmp, "receipts").listFiles()?.forEach { it.copyTo(File(Receipts.dir(c), it.name), overwrite = true) }
        tmp.deleteRecursively()
        return true
    }

    fun restart(a: Activity) {
        val launch = a.packageManager.getLaunchIntentForPackage(a.packageName) ?: return
        val restart = Intent.makeRestartActivityTask(launch.component)
        a.startActivity(restart)
        Runtime.getRuntime().exit(0)
    }
}

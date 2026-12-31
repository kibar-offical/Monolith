package com.monolith.app.util

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.io.FileInputStream
import java.io.FileOutputStream
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/**
 * AndroidX FileProvider bağımlılığı olmadan indirilen APK dosyalarını
 * sistem Paket Yükleyici'ye güvenli content:// URI olarak sunar.
 */
class ApkFileProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = "application/vnd.android.package-archive"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val ctx = context ?: throw FileNotFoundException("Context unavailable")
        val fileName = uri.lastPathSegment?.replace("/", "") ?: throw FileNotFoundException("Invalid APK")
        val apkDir = File(ctx.cacheDir, "apks")
        val target = File(apkDir, fileName)
        if (!target.exists() || !target.canonicalPath.startsWith(apkDir.canonicalPath)) {
            throw FileNotFoundException("APK not found: $fileName")
        }
        return ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val ctx = context
        val name = uri.lastPathSegment ?: "app.apk"
        val size = if (ctx != null) File(File(ctx.cacheDir, "apks"), name).length() else 0L
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor = MatrixCursor(cols)
        val row = cols.map { col ->
            when (col) {
                OpenableColumns.DISPLAY_NAME -> name
                OpenableColumns.SIZE -> size
                else -> null
            }
        }.toTypedArray()
        cursor.addRow(row)
        return cursor
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        fun getApkCacheDir(context: Context): File {
            return File(context.cacheDir, "apks").apply { mkdirs() }
        }

        /**
         * İndirilen APK'yı cihazın Downloads/Monolith/ klasörüne kopyalar.
         * Android 10+ (MediaStore) üzerinde ek depolama izni istemez.
         */
        /**
         * İndirilen APK'yı ana depolama kökündeki /Monolith/ klasörüne kaydeder.
         * (Android 11+ Tüm Dosyalara Erişim izni yoksa güvenli yedek olarak Download/Monolith/ kullanır.)
         */
        fun saveToDownloadsMonolith(context: Context, sourceFile: File, displayName: String): String? {
            // 1) Öncelik: Ana dizinde /Monolith/
            try {
                val mainDir = File(Environment.getExternalStorageDirectory(), "Monolith")
                if ((mainDir.exists() || mainDir.mkdirs()) && mainDir.canWrite()) {
                    val dest = File(mainDir, displayName)
                    FileInputStream(sourceFile).use { input ->
                        FileOutputStream(dest).use { out -> input.copyTo(out) }
                    }
                    return "Dahili Depolama/Monolith/$displayName"
                }
            } catch (_: Exception) {
            }
            // 2) İzin yoksa güvenli yedek: Download/Monolith/
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Monolith")
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                    }
                    "Download/Monolith/$displayName (ana dizin için dosya izni ver)"
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }

        fun buildInstallIntent(context: Context, apkFile: File): Intent {
            val authority = "${context.packageName}.apkprovider"
            val contentUri = Uri.parse("content://$authority/${Uri.encode(apkFile.name)}")
            return Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}

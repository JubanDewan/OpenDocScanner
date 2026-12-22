package com.opendoc.scanner.core.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.max

class LocalFileVault(private val context: Context) {
    val rootDir: File = File(context.filesDir, "vault").apply { mkdirs() }
    val rawDir: File = File(rootDir, "raw").apply { mkdirs() }
    val processedDir: File = File(rootDir, "processed").apply { mkdirs() }
    val thumbsDir: File = File(rootDir, "thumbs").apply { mkdirs() }
    val signaturesDir: File = File(rootDir, "signatures").apply { mkdirs() }
    val stampsDir: File = File(rootDir, "stamps").apply { mkdirs() }
    val tessdataDir: File = File(rootDir, "tessdata").apply { mkdirs() }
    val exportsDir: File = File(rootDir, "exports").apply { mkdirs() }

    fun newRawFile(pageId: String): File = File(rawDir, "$pageId.jpg")
    fun newProcessedFile(pageId: String): File = File(processedDir, "$pageId.jpg")
    fun newThumbFile(pageId: String): File = File(thumbsDir, "$pageId.webp")
    fun newSignatureFile(id: String = UUID.randomUUID().toString()): File = File(signaturesDir, "$id.png")
    fun newStampFile(id: String = UUID.randomUUID().toString()): File = File(stampsDir, "$id.png")
    fun newExportFile(name: String, extension: String): File {
        val safeName = name.replace(Regex("[^a-zA-Z0-9._ -]"), "_").trim().ifEmpty { "OpenDoc" }
        return File(exportsDir, "${safeName}_${System.currentTimeMillis()}.$extension")
    }

    suspend fun saveBitmapJpeg(bitmap: Bitmap, dest: File, quality: Int = 96): File = withContext(Dispatchers.IO) {
        dest.parentFile?.mkdirs()
        FileOutputStream(dest).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 100), out)
        }
        dest
    }

    suspend fun saveBitmapPng(bitmap: Bitmap, dest: File): File = withContext(Dispatchers.IO) {
        dest.parentFile?.mkdirs()
        FileOutputStream(dest).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        dest
    }

    suspend fun saveThumbnail(source: Bitmap, dest: File, maxDimension: Int = 360): File = withContext(Dispatchers.IO) {
        dest.parentFile?.mkdirs()
        val scale = maxDimension.toFloat() / max(source.width, source.height).coerceAtLeast(1)
        val thumb = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            source
        }
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        FileOutputStream(dest).use { out ->
            thumb.compress(format, 82, out)
        }
        if (thumb !== source) thumb.recycle()
        dest
    }

    suspend fun loadBitmap(path: String, maxDimension: Int = 0): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists()) return@withContext null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        var sample = 1
        if (maxDimension > 0) {
            while (opts.outWidth / sample > maxDimension * 2 || opts.outHeight / sample > maxDimension * 2) {
                sample *= 2
            }
        }
        val decoded = BitmapFactory.decodeFile(
            path,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        ) ?: return@withContext null
        applyExifOrientation(decoded, path)
    }

    suspend fun importImageFromUri(uri: Uri, destFile: File, maxDimension: Int = 3200): Bitmap? =
        withContext(Dispatchers.IO) {
            destFile.parentFile?.mkdirs()
            val tempCopy = File(context.cacheDir, "import_${UUID.randomUUID()}.tmp")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempCopy).use { output -> input.copyTo(output) }
                } ?: return@withContext null
                val bitmap = loadBitmap(tempCopy.absolutePath, maxDimension) ?: return@withContext null
                saveBitmapJpeg(bitmap, destFile, quality = 96)
                bitmap
            } finally {
                tempCopy.delete()
            }
        }

    suspend fun copyUriToExportStaging(uri: Uri, fileName: String): File? = withContext(Dispatchers.IO) {
        val dest = File(exportsDir, fileName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
            dest
        }
    }

    suspend fun saveImageToGallery(bitmap: Bitmap, displayName: String, isPng: Boolean = false): Uri? =
        withContext(Dispatchers.IO) {
            val mime = if (isPng) "image/png" else "image/jpeg"
            val ext = if (isPng) "png" else "jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "$displayName.$ext")
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/OpenDocScanner")
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(
                    if (isPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,
                    98,
                    out
                )
            }
            uri
        }

    suspend fun saveFileToDownloads(source: File, displayName: String, mimeType: String): Uri? =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/OpenDocScanner")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext null
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(source).use { it.copyTo(out) }
                }
                uri
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "OpenDocScanner"
                ).apply { mkdirs() }
                val dest = File(dir, displayName)
                source.copyTo(dest, overwrite = true)
                Uri.fromFile(dest)
            }
        }

    fun createShareIntent(file: File, mimeType: String, title: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun exportFullVaultBackup(dbFile: File, targetUri: Uri): Int = withContext(Dispatchers.IO) {
        var entryCount = 0
        context.contentResolver.openOutputStream(targetUri)?.use { rawOut ->
            ZipOutputStream(BufferedOutputStream(rawOut)).use { zos ->
                if (dbFile.exists()) {
                    addFileToZip(zos, dbFile, "database/${dbFile.name}")
                    entryCount++
                }
                listOf(rawDir, processedDir, thumbsDir, signaturesDir, stampsDir).forEach { dir ->
                    dir.walkTopDown().filter { it.isFile }.forEach { file ->
                        val rel = file.relativeTo(rootDir).path.replace('\\', '/')
                        addFileToZip(zos, file, "vault/$rel")
                        entryCount++
                    }
                }
            }
        }
        entryCount
    }

    suspend fun restoreFullVaultBackup(sourceUri: Uri, dbFile: File): Int = withContext(Dispatchers.IO) {
        var restored = 0
        val canonicalRoot = rootDir.canonicalPath
        context.contentResolver.openInputStream(sourceUri)?.use { rawIn ->
            ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val name = entry.name
                        val dest = when {
                            name.startsWith("database/") -> dbFile
                            name.startsWith("vault/") -> {
                                val candidate = File(rootDir, name.removePrefix("vault/"))
                                // Guard against zip-slip path traversal on untrusted archives.
                                if (!candidate.canonicalPath.startsWith(canonicalRoot)) null else candidate
                            }
                            else -> null
                        }
                        if (dest != null) {
                            dest.parentFile?.mkdirs()
                            FileOutputStream(dest).use { out -> zis.copyTo(out) }
                            restored++
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        restored
    }

    private fun addFileToZip(zos: ZipOutputStream, file: File, entryName: String) {
        zos.putNextEntry(ZipEntry(entryName))
        FileInputStream(file).use { it.copyTo(zos) }
        zos.closeEntry()
    }

    private fun applyExifOrientation(bitmap: Bitmap, path: String): Bitmap {
        val orientation = runCatching {
            ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }
}

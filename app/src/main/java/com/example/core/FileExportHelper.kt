package com.example.core

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

private const val MAX_INLINE_BYTES = 18 * 1024 * 1024 // Stay comfortably under 20MB inline limit

data class LoadedAttachment(
    val name: String,
    val mimeType: String,
    val bytes: ByteArray,
    val bitmap: Bitmap? = null
)

object FileExportHelper {

    fun getDisplayName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                } ?: uri.lastPathSegment ?: "attachment"
        } catch (_: Exception) {
            uri.lastPathSegment ?: "attachment"
        }
    }

    suspend fun loadAttachment(context: Context, uri: Uri, fallbackMime: String? = null): Result<LoadedAttachment> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri) ?: fallbackMime ?: "application/octet-stream"
                val name = getDisplayName(context, uri)
                val rawBytes = resolver.openInputStream(uri)?.use { stream ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_INLINE_BYTES) {
                            return@withContext Result.failure(
                                IllegalArgumentException("File exceeds 18 MB limit for AI processing.")
                            )
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected file."))

                val decodedBitmap = if (mime.startsWith("image/")) {
                    val raw = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                    raw?.let { scaleDownBitmap(it, 1600) }
                } else null

                val finalBytes = if (decodedBitmap != null && rawBytes.size > 2_000_000) {
                    val baos = ByteArrayOutputStream()
                    decodedBitmap.compress(Bitmap.CompressFormat.JPEG, 88, baos)
                    baos.toByteArray()
                } else {
                    rawBytes
                }

                Result.success(LoadedAttachment(name = name, mimeType = mime, bytes = finalBytes, bitmap = decodedBitmap))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun scaleDownBitmap(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDimension && h <= maxDimension) return bitmap
        val ratio = w.toFloat() / h.toFloat()
        val newW: Int
        val newH: Int
        if (ratio >= 1f) {
            newW = maxDimension
            newH = (maxDimension / ratio).toInt().coerceAtLeast(1)
        } else {
            newH = maxDimension
            newW = (maxDimension * ratio).toInt().coerceAtLeast(1)
        }
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    suspend fun saveBitmapToGallery(context: Context, bitmap: Bitmap, title: String): Result<Uri> =
        withContext(Dispatchers.IO) {
            try {
                val cleanName = title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(36).ifBlank { "ai_master" }
                val fileName = "${cleanName}_${System.currentTimeMillis()}.png"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AI Master")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Could not create MediaStore entry."))
                resolver.openOutputStream(uri)?.use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                Result.success(uri)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun shareBitmap(context: Context, bitmap: Bitmap, title: String) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "ai_master_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun shareTextFile(
        context: Context,
        content: String,
        fileName: String,
        mimeType: String = "text/plain"
    ) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(dir, safeName)
        file.writeText(content, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, fileName))
    }

    fun sharePlainText(context: Context, text: String, title: String = "AI Master") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_SUBJECT, title)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}

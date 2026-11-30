package com.schoolx.schoolxmessenger.core.utils

import android.Manifest
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import com.schoolx.schoolxmessenger.core.service.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

enum class PickMediaType {
    IMAGE,
    AUDIO,
    DOCUMENT
}

data class AttachmentDownloadResult(
    val success: Boolean,
    val displayPath: String = "",
    val fileUri: Uri? = null,
    val mimeType: String = "application/octet-stream",
    val errorMessage: String? = null
)

/**
 * Enterprise File Permission & Menu-Folder Download Engine (1:1 Parity with iOS AttachmentDownloadManager):
 * - Requests appropriate runtime permissions before picking files or downloading attachments.
 * - Saves downloaded files into public Downloads under:
 *     Downloads/schoolXmessenger/<MenuName>/<FileName>
 */
object AttachmentDownloadManager {

    const val ROOT_FOLDER_NAME = "schoolXmessenger"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun sanitizeMenuFolder(menuName: String?): String {
        val raw = menuName?.trim().orEmpty()
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        return cleaned.ifEmpty { "General" }
    }

    fun sanitizeFileName(fileName: String?, url: String): String {
        val candidate = fileName?.trim().takeIf { !it.isNullOrEmpty() }
            ?: Uri.parse(url).lastPathSegment?.takeIf { it.isNotBlank() }
            ?: "attachment_${System.currentTimeMillis()}"
        val cleaned = candidate.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        return cleaned.ifEmpty { "attachment_${System.currentTimeMillis()}" }
    }

    fun resolveMimeType(fileName: String, fallback: String? = null): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val detected = when (ext) {
            "pdf" -> "application/pdf"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "mp4" -> "video/mp4"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        }
        return detected ?: fallback ?: "application/octet-stream"
    }

    // [2026-11-25] The system pickers (GetContent / OpenDocument / Photo Picker) need no permission, so nothing
    // is asked before picking (READ_MEDIA_* / READ_EXTERNAL_STORAGE were removed from the manifest for Play).
    @Suppress("UNUSED_PARAMETER")
    fun getRequiredPickPermissions(type: PickMediaType): Array<String> = emptyArray()

    fun getRequiredDownloadPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT <= Build.VERSION_CODES.P -> {
                arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                arrayOf(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> emptyArray()
        }
    }

    fun hasPermissions(context: Context, permissions: Array<String>): Boolean {
        if (permissions.isEmpty()) return true
        return permissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun showPermissionDeniedDialog(context: Context, message: String) {
        AlertDialog.Builder(context)
            .setTitle("Permission Required")
            .setMessage(message)
            .setPositiveButton("Open Settings") { _, _ ->
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                context.startActivity(intent)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    suspend fun downloadFileToMenuFolder(
        context: Context,
        url: String,
        fileName: String?,
        menuName: String?,
        mimeType: String? = null
    ): AttachmentDownloadResult = withContext(Dispatchers.IO) {
        try {
            val safeMenu = sanitizeMenuFolder(menuName)
            val safeFile = sanitizeFileName(fileName, url)
            val resolvedMime = resolveMimeType(safeFile, mimeType)

            val reqBuilder = Request.Builder().url(url)
            val token = SessionManager.effectiveToken
            if (!token.isNullOrBlank() && url.contains("schoolqx.com", ignoreCase = true)) {
                val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
                reqBuilder.header("Authorization", bearer)
            }

            val response = httpClient.newCall(reqBuilder.build()).execute()
            if (!response.isSuccessful) {
                response.close()
                return@withContext AttachmentDownloadResult(
                    success = false,
                    errorMessage = "Download failed (HTTP ${response.code})"
                )
            }

            val bodyBytes = response.body?.bytes()
            response.close()
            if (bodyBytes == null || bodyBytes.isEmpty()) {
                return@withContext AttachmentDownloadResult(
                    success = false,
                    errorMessage = "Downloaded file is empty"
                )
            }

            val displayPath = "Downloads/$ROOT_FOLDER_NAME/$safeMenu/$safeFile"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$ROOT_FOLDER_NAME/$safeMenu/"
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeFile)
                    put(MediaStore.Downloads.MIME_TYPE, resolvedMime)
                    put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext AttachmentDownloadResult(
                        success = false,
                        errorMessage = "Unable to create file in $displayPath"
                    )

                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bodyBytes)
                    out.flush()
                } ?: return@withContext AttachmentDownloadResult(
                    success = false,
                    errorMessage = "Unable to write file stream"
                )

                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)

                AttachmentDownloadResult(
                    success = true,
                    displayPath = displayPath,
                    fileUri = uri,
                    mimeType = resolvedMime
                )
            } else {
                @Suppress("DEPRECATION")
                val downloadsRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val targetDir = File(downloadsRoot, "$ROOT_FOLDER_NAME/$safeMenu")
                if (!targetDir.exists()) targetDir.mkdirs()

                var targetFile = File(targetDir, safeFile)
                if (targetFile.exists()) {
                    val base = safeFile.substringBeforeLast('.', safeFile)
                    val ext = safeFile.substringAfterLast('.', "")
                    val stamped = if (ext.isNotEmpty() && ext != safeFile) "${base}_${System.currentTimeMillis()}.$ext" else "${base}_${System.currentTimeMillis()}"
                    targetFile = File(targetDir, stamped)
                }
                FileOutputStream(targetFile).use { fos ->
                    fos.write(bodyBytes)
                    fos.flush()
                }

                AttachmentDownloadResult(
                    success = true,
                    displayPath = "Downloads/$ROOT_FOLDER_NAME/$safeMenu/${targetFile.name}",
                    fileUri = Uri.fromFile(targetFile),
                    mimeType = resolvedMime
                )
            }
        } catch (e: Exception) {
            AttachmentDownloadResult(
                success = false,
                errorMessage = e.localizedMessage ?: "Unable to download file"
            )
        }
    }
}

package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-25] ONE upload process for photos, videos and documents (reuse it on any screen that attaches files).
// Same behaviour as iOS SXUploadQueue.swift.
//
//  - Picking only keeps the file on the phone (cache folder). Nothing is uploaded until Send:
//    queue.uploadAll() then uploads one file after another and returns the attachments for the post.
//  - Limits: 10 files in total (photos + documents + video), at most 1 video, video up to 500 MB,
//    photos / documents up to 25 MB (the server's limits).
//  - Progress: each file (0..100 %) and overall ("3 of 7 files · 45 MB of 120 MB").
//  - Photos / documents go to our server (FeedApi.uploadFile); the video goes straight to Vimeo
//    (FeedApi.videoTicket + FeedApi.uploadVideoToVimeo).
//  - If an upload stops (no internet), files already uploaded are kept; Send again uploads only the rest and the
//    video continues where it stopped.
//
// Composables: SXAttachButtons (Photo / Video + Document pickers), SXPendingFilesView (what will be sent, with
// progress), SXUploadProgressCard (overall progress while sending).

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

enum class SXUploadKind { IMAGE, VIDEO, DOCUMENT }
enum class SXUploadStatus { WAITING, UPLOADING, DONE, FAILED }

class SXPendingFile(
    val kind: SXUploadKind,
    val file: File,              // copy in the app's cache folder
    val name: String,
    val mime: String,
    val size: Long,
    val thumbnail: ImageBitmap? = null,
    val durationMs: Long = 0
) {
    val id: String = UUID.randomUUID().toString()
    var progress by mutableFloatStateOf(0f)
    var status by mutableStateOf(SXUploadStatus.WAITING)
    var error by mutableStateOf<String?>(null)
    var result by mutableStateOf<FeedAttachment?>(null)
    var ticket: FeedApi.VideoTicket? = null   // kept so a retry continues the same Vimeo upload
}

class SXUploadQueue(private val schoolId: () -> String) {
    companion object {
        const val MAX_FILES = 10
        const val MAX_VIDEOS = 1
        const val MAX_VIDEO_BYTES = 500L * 1024 * 1024
        const val MAX_FILE_BYTES = 25L * 1024 * 1024
        private fun folder(context: Context) = File(context.cacheDir, "SXUploads").apply { mkdirs() }
    }

    val items = mutableStateListOf<SXPendingFile>()
    var isUploading by mutableStateOf(false)
        private set
    /** "Only 1 video per message" etc. (shown as a dialog by SXAttachButtons) */
    var notice by mutableStateOf<String?>(null)

    val remaining get() = maxOf(0, MAX_FILES - items.size)
    val hasVideo get() = items.any { it.kind == SXUploadKind.VIDEO }
    val isEmpty get() = items.isEmpty()
    val doneCount get() = items.count { it.result != null }
    val totalBytes get() = items.sumOf { it.size }
    val sentBytes get() = items.sumOf { if (it.result != null) it.size else (it.size * it.progress).toLong() }
    val overallProgress get() = if (totalBytes > 0) sentBytes.toFloat() / totalBytes else 0f
    val hasFailed get() = items.any { it.status == SXUploadStatus.FAILED }
    val countText get() = "${items.size}/$MAX_FILES files" + if (hasVideo) " · 1 video" else ""

    // MARK: Add / remove

    fun remove(id: String) {
        if (isUploading) return
        items.firstOrNull { it.id == id }?.let { it.file.delete(); items.remove(it) }
    }

    /** After the post was sent (or the screen closed): forget the files and delete the cache copies */
    fun reset() {
        items.forEach { it.file.delete() }
        items.clear()
    }

    private fun append(f: SXPendingFile): Boolean {
        val why = when {
            items.size >= MAX_FILES -> "You can attach up to $MAX_FILES files."
            f.kind == SXUploadKind.VIDEO && hasVideo -> "Only 1 video per message."
            f.kind == SXUploadKind.VIDEO && f.size > MAX_VIDEO_BYTES -> "${f.name} is too large. Videos can be up to ${MAX_VIDEO_BYTES / 1_048_576} MB."
            f.kind != SXUploadKind.VIDEO && f.size > MAX_FILE_BYTES -> "${f.name} is too large (25 MB max)."
            else -> null
        }
        if (why != null) { notice = why; f.file.delete(); return false }
        items.add(f)
        return true
    }

    /** Photos / videos from the photo picker (keeps the first video only) */
    suspend fun addPicked(context: Context, uris: List<Uri>) {
        var skippedVideos = 0
        for (uri in uris) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            if (mime.startsWith("video")) {
                if (hasVideo) { skippedVideos++; continue }
                val f = withContext(Dispatchers.IO) { readVideo(context, uri, mime) }
                if (f == null) notice = "Could not open that video." else append(f)
            } else {
                if (items.size >= MAX_FILES) { notice = "You can attach up to $MAX_FILES files."; break }
                withContext(Dispatchers.IO) { readPhoto(context, uri) }?.let { append(it) }
            }
        }
        if (skippedVideos > 0) notice = "Only 1 video per message. The first video was kept."
    }

    /** Documents from the Files picker */
    suspend fun addDocuments(context: Context, uris: List<Uri>) {
        for (uri in uris) {
            if (items.size >= MAX_FILES) { notice = "You can attach up to $MAX_FILES files."; break }
            val f = withContext(Dispatchers.IO) {
                val name = displayName(context, uri)
                val copy = File(folder(context), "${UUID.randomUUID().toString().take(8)}-${name.replace("/", "_")}")
                val ok = runCatching { context.contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(copy).use { input.copyTo(it) } } != null }.getOrDefault(false)
                if (!ok) null else SXPendingFile(SXUploadKind.DOCUMENT, copy, name, context.contentResolver.getType(uri) ?: "application/octet-stream", copy.length())
            }
            if (f == null) notice = "Could not open that file." else append(f)
        }
    }

    // MARK: Upload (called by Send)

    /** Uploads every file not uploaded yet, one after another. Returns all attachments in the order shown.
     *  Throws on the first failure (files already uploaded stay uploaded). */
    suspend fun uploadAll(): List<FeedAttachment> {
        isUploading = true
        try {
            for (f in items.toList()) {
                if (f.result != null) continue
                f.status = SXUploadStatus.UPLOADING
                f.error = null
                if (f.kind != SXUploadKind.VIDEO) f.progress = 0f
                try {
                    val attachment = when (f.kind) {
                        SXUploadKind.VIDEO -> {
                            val t = f.ticket ?: FeedApi.videoTicket(schoolId(), f.size, f.name).also { f.ticket = it }
                            FeedApi.uploadVideoToVimeo(f.file, t.uploadLink, f.size) { f.progress = it.toFloat() }
                            t.attachment
                        }
                        else -> FeedApi.uploadFile(f.file, f.name, f.mime) { f.progress = it.toFloat() }
                    }
                    f.result = attachment
                    f.progress = 1f
                    f.status = SXUploadStatus.DONE
                } catch (e: Exception) {
                    f.status = SXUploadStatus.FAILED
                    f.error = e.message
                    throw FeedApiException("${f.name} could not be uploaded. ${e.message.orEmpty()}")
                }
            }
            return items.mapNotNull { it.result }
        } finally {
            isUploading = false
        }
    }

    // MARK: Reading picked files (background thread)

    /** Photos are resized to 1600 px on the long side and saved as JPEG 80 %, like iOS */
    private fun readPhoto(context: Context, uri: Uri): SXPendingFile? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
        val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        bmp?.let { src ->
            val scale = minOf(1f, 1600f / maxOf(src.width, src.height))
            val out = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
            val file = File(folder(context), "photo-${UUID.randomUUID().toString().take(8)}.jpg")
            FileOutputStream(file).use { out.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            SXPendingFile(SXUploadKind.IMAGE, file, file.name, "image/jpeg", file.length(), thumb(out))
        }
    } catch (_: Exception) { null }

    private fun readVideo(context: Context, uri: Uri, mime: String): SXPendingFile? = try {
        val name = displayName(context, uri)
        val ext = name.substringAfterLast('.', "mp4").lowercase().ifBlank { "mp4" }
        val file = File(folder(context), "video-${UUID.randomUUID().toString().take(8)}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(file).use { input.copyTo(it) } }
        if (!file.exists() || file.length() == 0L) null else {
            val r = MediaMetadataRetriever()
            val (frame, ms) = try {
                r.setDataSource(file.absolutePath)
                r.getFrameAtTime(500_000) to (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L)
            } catch (_: Exception) { null to 0L } finally { runCatching { r.release() } }
            SXPendingFile(SXUploadKind.VIDEO, file, name, mime.ifBlank { "video/mp4" }, file.length(), frame?.let { thumb(it) }, ms)
        }
    } catch (_: Exception) { null }

    private fun thumb(b: Bitmap): ImageBitmap {
        val s = minOf(1f, 300f / maxOf(b.width, b.height))
        return (if (s < 1f) Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true) else b).asImageBitmap()
    }

    private fun displayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.let { return it }
        }
        return uri.lastPathSegment ?: "file"
    }
}

// MARK: - Composables (reusable)

/** "Photo / Video" (multi-select, video only while none is attached) + "Document" (multi-select) */
@Composable
fun SXAttachButtons(queue: SXUploadQueue) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(SXUploadQueue.MAX_FILES)) { uris ->
        if (uris.isNotEmpty()) scope.launch { queue.addPicked(context, uris) }
    }
    val pickDocs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch { queue.addDocuments(context, uris) }
    }
    val enabled = queue.remaining > 0 && !queue.isUploading
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SXSecondaryButton(if (queue.hasVideo) "Photo" else "Photo / Video", icon = Icons.Filled.PhotoLibrary, modifier = Modifier.weight(1f), enabled = enabled) {
                pickMedia.launch(PickVisualMediaRequest(if (queue.hasVideo) ActivityResultContracts.PickVisualMedia.ImageOnly else ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            }
            SXSecondaryButton("Document", icon = Icons.Filled.AttachFile, modifier = Modifier.weight(1f), enabled = enabled) {
                pickDocs.launch(arrayOf("application/pdf", "application/msword", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.ms-powerpoint", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "text/plain"))
            }
        }
        Text("${queue.countText} · up to ${SXUploadQueue.MAX_FILES} files, 1 video", style = SX.caption)
    }
    queue.notice?.let { msg ->
        AlertDialog(
            onDismissRequest = { queue.notice = null },
            confirmButton = { TextButton(onClick = { queue.notice = null }) { Text("OK") } },
            title = { Text("Attachments") },
            text = { Text(msg) }
        )
    }
}

/** What will be sent: photo / video tiles and document rows, each with its upload progress. */
@Composable
fun SXPendingFilesView(queue: SXUploadQueue, editable: Boolean = true) {
    val media = queue.items.filter { it.kind != SXUploadKind.DOCUMENT }
    val docs = queue.items.filter { it.kind == SXUploadKind.DOCUMENT }
    val canRemove = editable && !queue.isUploading
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (media.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(media, key = { it.id }) { f -> SXPendingTile(f, if (canRemove) ({ queue.remove(f.id) }) else null) }
        }
        docs.forEach { f -> SXPendingRow(f, if (canRemove) ({ queue.remove(f.id) }) else null) }
    }
}

@Composable
private fun SXPendingTile(f: SXPendingFile, onRemove: (() -> Unit)?) {
    Box(Modifier.size(104.dp).clip(RoundedCornerShape(12.dp)).background(SX.tint)) {
        f.thumbnail?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (f.kind == SXUploadKind.VIDEO) Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)))).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.PlayArrow, "Video", tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(3.dp))
            Text(sxDuration(f.durationMs), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        when (f.status) {
            SXUploadStatus.UPLOADING -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(progress = { f.progress }, color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
                    Text("${(f.progress * 100).toInt()}%", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            SXUploadStatus.DONE -> Icon(Icons.Filled.CheckCircle, "Uploaded", tint = Color.White, modifier = Modifier.padding(5.dp).size(20.dp))
            SXUploadStatus.FAILED -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Warning, "Upload stopped", tint = Color(0xFFFACC15))
            }
            SXUploadStatus.WAITING -> {}
        }
        if (onRemove != null) Box(
            Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).clickable { onRemove() },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Close, "Remove", tint = Color.White, modifier = Modifier.size(16.dp)) }
    }
}

@Composable
private fun SXPendingRow(f: SXPendingFile, onRemove: (() -> Unit)?) {
    val context = LocalContext.current
    val size = android.text.format.Formatter.formatShortFileSize(context, f.size)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.canvas).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(SX.redBg), contentAlignment = Alignment.Center) {
            Text(sxDocBadge(f.name), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SX.red, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(f.name, style = SX.captionBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when (f.status) {
                    SXUploadStatus.WAITING -> "$size · uploads when you send"
                    SXUploadStatus.UPLOADING -> "Uploading ${(f.progress * 100).toInt()}% of $size"
                    SXUploadStatus.DONE -> "$size · uploaded"
                    SXUploadStatus.FAILED -> "Upload stopped · tap Send to try again"
                },
                style = SX.caption.copy(color = if (f.status == SXUploadStatus.FAILED) SX.red else SX.muted), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */
            )
            if (f.status == SXUploadStatus.UPLOADING) LinearProgressIndicator(progress = { f.progress }, color = SX.indigo, modifier = Modifier.fillMaxWidth())
        }
        if (f.status == SXUploadStatus.DONE) Icon(Icons.Filled.CheckCircle, "Uploaded", tint = SX.green, modifier = Modifier.size(20.dp))
        if (onRemove != null) Icon(Icons.Filled.Close, "Remove ${f.name}", tint = SX.muted, modifier = Modifier.padding(start = 6.dp).size(20.dp).clickable { onRemove() })
    }
}

/** Overall progress while sending: "3 of 7 files uploaded · 45 MB of 120 MB" */
@Composable
fun SXUploadProgressCard(queue: SXUploadQueue, modifier: Modifier = Modifier) {
    if (queue.items.isEmpty() || !(queue.isUploading || queue.hasFailed)) return
    val context = LocalContext.current
    val stopped = queue.hasFailed && !queue.isUploading
    val pending = queue.items.size - queue.doneCount
    Column(modifier.fillMaxWidth().sxCard(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row {
            Text(if (stopped) "Upload stopped" else "Uploading files", style = SX.captionBold.copy(color = if (stopped) SX.red else SX.ink), modifier = Modifier.weight(1f))
            Text("${(queue.overallProgress * 100).toInt()}%", style = SX.captionBold.copy(color = SX.indigo))
        }
        LinearProgressIndicator(progress = { queue.overallProgress }, color = SX.indigo, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
        Text(
            "${queue.doneCount} of ${queue.items.size} files uploaded · " +
                "${android.text.format.Formatter.formatShortFileSize(context, queue.sentBytes)} of ${android.text.format.Formatter.formatShortFileSize(context, queue.totalBytes)}" +
                if (pending > 0) " · $pending pending" else "",
            style = SX.caption
        )
        if (stopped) Text("Files already uploaded are kept. Tap Send again to upload the rest.", style = SX.caption)
    }
}

private fun sxDuration(ms: Long): String { val s = (ms / 1000).toInt(); return "%d:%02d".format(s / 60, s % 60) }

private fun sxDocBadge(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "pdf" -> "PDF"; "doc", "docx" -> "DOC"; "xls", "xlsx" -> "XLS"; "ppt", "pptx" -> "PPT"; else -> "FILE"
}

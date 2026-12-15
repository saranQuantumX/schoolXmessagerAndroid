package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-21] Create -> Choose recipients -> Review & send (SchoolX.pdf pages 4-6). Same behaviour as iOS
// ComposeFlow.swift + RecipientPicker.swift: kind chips limited to what the server allows this sender, draft
// kept per kind, live recipient count from /feed/audience/preview, and Send disabled until someone is selected.

import androidx.compose.material.icons.filled.PhoneForwarded
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.semantics
import android.Manifest
import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// MARK: - Activity

/**
 * Full-screen create flow. Start with [FeedComposeActivity.intent]; on success it finishes with RESULT_OK and
 * [EXTRA_RESULT_TEXT] ("Sent to 42" / "Scheduled for 42") so the caller can show a toast.
 */
class FeedComposeActivity : ComponentActivity() {
    companion object {
        const val EXTRA_KIND = "kind"
        const val EXTRA_RESULT_TEXT = "result_text"
        fun intent(context: Context, kind: SXPostKind = SXPostKind.MESSAGE) =
            Intent(context, FeedComposeActivity::class.java).putExtra(EXTRA_KIND, kind.raw)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FeedSessionExpiry.appContext = applicationContext
        val kind = SXPostKind.from(intent.getStringExtra(EXTRA_KIND))
        setContent {
            SXTheme {
                val model: ComposeModel = viewModel()
                LaunchedEffect(Unit) { model.init(applicationContext, kind) }
                ComposeFlow(model, onClose = { finish() }, onSent = { r ->
                    val text = if (r.status == "scheduled") "Scheduled for ${r.recipientCount}" else "Sent to ${r.recipientCount}"
                    setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_RESULT_TEXT, text))
                    finish()
                })
            }
        }
    }
}

// MARK: - Model

class ComposeModel : ViewModel() {
    // [2026-11-25] screen closed without sending: delete the picked files' cache copies
    override fun onCleared() { uploads.reset(); super.onCleared() }

    var kind by mutableStateOf(SXPostKind.MESSAGE)
    var title by mutableStateOf("")
    var bodyText by mutableStateOf("")
    val attachments = mutableStateListOf<FeedAttachment>()
    /** [2026-11-25] Photos / video / documents picked for this post. Uploaded only when Send is pressed. */
    val uploads = SXUploadQueue { schoolId }
    var uploadingCount by mutableIntStateOf(0)
    var voiceUrl by mutableStateOf<String?>(null)
    var voiceDuration by mutableIntStateOf(0)
    var requiresAck by mutableStateOf(false)
    var isEmergency by mutableStateOf(false)

    // Homework
    var subjectId by mutableStateOf<String?>(null)
    var dueDate by mutableStateOf(Date(System.currentTimeMillis() + 86_400_000L))
    var requiresSubmission by mutableStateOf(false)
    // Notice
    var visibleFrom by mutableStateOf(Date())
    var visibleTo by mutableStateOf(Date(System.currentTimeMillis() + 7 * 86_400_000L))
    var pinned by mutableStateOf(false)
    // Event
    var eventDate by mutableStateOf(Date(System.currentTimeMillis() + 3 * 86_400_000L))
    var eventTime by mutableStateOf("10:00 AM")
    var venue by mutableStateOf("")

    // Recipients
    var options by mutableStateOf<AudienceOptions?>(null)
    var audienceType by mutableStateOf("classes")
    val selectedIds = mutableStateListOf<String>()
    var includeStaff by mutableStateOf(false)
    var preview by mutableStateOf<AudiencePreview?>(null)
    var templates by mutableStateOf<List<FeedTemplate>>(emptyList())

    var scheduleLater by mutableStateOf(false)
    var scheduledAt by mutableStateOf(Date(System.currentTimeMillis() + 3_600_000L))

    var errorMessage by mutableStateOf<String?>(null)
    /** [2026-11-21] Send failed: shown as "Couldn't send" (the post stays so the user can retry). */
    var sendError by mutableStateOf<String?>(null)
    var isSending by mutableStateOf(false)
    var draftSaved by mutableStateOf(false)
    var schoolId = ""
    private var prefs: android.content.SharedPreferences? = null
    private var previewJob: Job? = null
    private var started = false

    /** [2026-12-16] forwarding a message: its id (the content is the original's; only the recipients are chosen) */
    var forwardOf by mutableStateOf<String?>(null)
        private set

    /** [2026-12-16] Forward: the original's content, no draft read or written */
    fun initForward(context: Context, post: FeedPost) {
        if (started) return
        started = true
        schoolId = FeedSession.schoolId
        forwardOf = post.id
        kind = post.kind
        title = post.title
        bodyText = post.body.orEmpty()
        voiceUrl = post.voiceUrl
        voiceDuration = post.voiceDuration ?: 0
        subjectId = post.payload?.subjectId
        loadOptions()
    }

    fun init(context: Context, startKind: SXPostKind) {
        if (started) return
        started = true
        prefs = context.getSharedPreferences("sx_compose_drafts", Context.MODE_PRIVATE)
        schoolId = FeedSession.schoolId
        kind = startKind
        restoreDraft()
        loadOptions()
        loadTemplates()
    }

    val isManager: Boolean get() = options?.sender?.role.let { it == "principal" || it == "admin" || it == "super_admin" }
    /** [2026-11-29] the server says who may send emergency (older servers: managers only) */
    val canEmergency: Boolean get() = options?.canEmergency ?: isManager

    val canContinue: Boolean
        get() {
            val hasTitle = title.isNotBlank()
            if (uploadingCount > 0) return false
            return when (kind) {
                // [2026-11-21] Voice: title optional (server names it "Voice message").
                SXPostKind.VOICE -> voiceUrl != null
                SXPostKind.FILES -> hasTitle && !uploads.isEmpty
                SXPostKind.EVENT -> hasTitle
                // Text may be left out when a photo / file is attached (e.g. a homework sheet)
                SXPostKind.MESSAGE -> hasTitle && bodyText.isNotBlank()
                else -> hasTitle && (bodyText.isNotBlank() || !uploads.isEmpty)
            }
        }

    val hasAudience: Boolean get() = audienceType == "school" || audienceType == "staff" || selectedIds.isNotEmpty()

    fun audienceMap(): Map<String, Any> {
        val m = mutableMapOf<String, Any>("type" to audienceType, "ids" to selectedIds.toList())
        if (audienceType == "school") m["include_staff"] = includeStaff
        return m
    }

    /** [2026-11-22] Homework subjects for the selection: only subjects the sender handles in EVERY selected
     *  class / section (teachers see only their own). Empty when more than one class is selected. */
    val subjectsForSelection: List<AudienceSubject>
        get() {
            val classes = options?.classes ?: return emptyList()
            val lists = mutableListOf<List<AudienceSubject>>()
            val classIds = mutableSetOf<String>()
            for (c in classes) {
                if (c.id in selectedIds) { lists.add(c.subjects ?: emptyList()); classIds.add(c.id) }
                for (sec in c.sections) if (sec.id in selectedIds) { lists.add(sec.subjects ?: c.subjects ?: emptyList()); classIds.add(c.id) }
            }
            if (classIds.size != 1 || lists.isEmpty()) return emptyList()
            return lists.first().filter { sub -> lists.all { l -> l.any { it.id == sub.id } } }
        }

    /** Homework touches more than one class */
    val homeworkSpansClasses: Boolean
        get() = (options?.classes ?: emptyList()).count { c -> c.id in selectedIds || c.sections.any { it.id in selectedIds } } > 1

    /** Homework can be sent only with one of the listed subjects */
    val homeworkSubjectOK: Boolean
        get() = subjectId != null && subjectsForSelection.any { it.id == subjectId }

    // Draft: title + text only, per kind
    private fun draftKey() = "draft.${kind.raw}"
    fun saveDraft() {
        if (forwardOf != null) return   // [2026-12-16] a forward never touches the draft
        prefs?.edit()?.putString(draftKey() + ".title", title)?.putString(draftKey() + ".body", bodyText)?.apply()
        draftSaved = title.isNotBlank() || bodyText.isNotBlank()
    }
    private fun restoreDraft() {
        title = prefs?.getString(draftKey() + ".title", "").orEmpty()
        bodyText = prefs?.getString(draftKey() + ".body", "").orEmpty()
        draftSaved = false
    }
    private fun clearDraft() { prefs?.edit()?.remove(draftKey() + ".title")?.remove(draftKey() + ".body")?.apply() }

    fun switchKind(k: SXPostKind) {
        if (k == kind) return
        saveDraft()
        kind = k
        restoreDraft()
        loadTemplates()
        // Homework can only go to classes / sections / students / groups
        if (k == SXPostKind.HOMEWORK && audienceType in listOf("school", "staff")) { audienceType = "classes"; selectedIds.clear(); schedulePreview() }
    }

    private fun loadOptions() = viewModelScope.launch {
        try {
            val o = FeedApi.options(schoolId)
            options = o
            audienceType = if ("classes" in o.allowedAudiences) "classes" else o.allowedAudiences.firstOrNull() ?: "sections"
        } catch (e: Exception) { errorMessage = e.message }
    }

    private fun loadTemplates() = viewModelScope.launch {
        templates = try { FeedApi.templates(kind.raw) } catch (_: Exception) { emptyList() }
    }

    /** Ask the server who would receive this, 0.4 s after the last change. */
    fun schedulePreview() {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            delay(400)
            preview = if (hasAudience) try { FeedApi.preview(schoolId, audienceMap()) } catch (_: Exception) { null } else null
        }
    }

    fun toggle(id: String) {
        if (id in selectedIds) selectedIds.remove(id) else selectedIds.add(id)
        schedulePreview()
    }

    fun upload(bytes: ByteArray, filename: String, mime: String, asVoice: Boolean = false, seconds: Int = 0) = viewModelScope.launch {
        uploadingCount++
        try {
            val url = FeedApi.upload(bytes, filename, mime)
            if (asVoice) { voiceUrl = url; voiceDuration = seconds } else attachments.add(FeedAttachment(url, filename, mime, bytes.size.toLong()))
        } catch (e: Exception) {
            errorMessage = "Could not upload $filename. ${e.message.orEmpty()}"
        } finally { uploadingCount-- }
    }

    fun send(onDone: (PublishResult) -> Unit) = viewModelScope.launch {
        isSending = true
        // [2026-12-16] forward: the server copies the original's content; only the recipients go from here
        forwardOf?.let { fid ->
            try { onDone(FeedApi.forwardPost(fid, schoolId, audienceMap())) }
            catch (e: Exception) { sendError = e.message ?: "Please check your connection and try again." }
            finally { isSending = false }
            return@launch
        }
        // [2026-11-25] Upload the picked files now (one after another, with progress). If one stops, the ones
        // already uploaded are kept and Send again continues with the rest.
        val files = if (kind != SXPostKind.MESSAGE && kind != SXPostKind.VOICE && !uploads.isEmpty) {
            try { uploads.uploadAll() } catch (e: Exception) {
                sendError = e.message ?: "Upload stopped. Tap Send again."
                isSending = false
                return@launch
            }
        } else emptyList()
        val body = mutableMapOf<String, Any?>(
            "school_id" to schoolId,
            "type" to kind.raw,
            // Voice title is optional; name it here too so servers without the new default accept it
            "title" to title.trim().ifBlank { if (kind == SXPostKind.VOICE) "Voice message" else "" },
            "body" to bodyText.trim(),
            "audience" to audienceMap(),
            "requires_ack" to requiresAck,
            "is_emergency" to isEmergency,
            // Text messages are text only (no photos / files)
            "attachments" to files.map { mapOf("url" to it.url, "name" to it.name.orEmpty(), "mime" to it.mime.orEmpty(), "size" to (it.size ?: 0L)) }
        )
        if (scheduleLater) body["scheduled_at"] = SXDate.isoUtc(scheduledAt)
        when (kind) {
            SXPostKind.VOICE -> { body["voice_url"] = voiceUrl.orEmpty(); body["voice_duration"] = voiceDuration }
            SXPostKind.HOMEWORK -> { subjectId?.let { body["subject_id"] = it }; body["due_date"] = SXDate.ymd(dueDate); body["requires_submission"] = requiresSubmission }
            SXPostKind.NOTICE -> { body["visible_from"] = SXDate.ymd(visibleFrom); body["visible_to"] = SXDate.ymd(visibleTo); body["pinned"] = pinned }
            SXPostKind.EVENT -> { body["event_date"] = SXDate.ymd(eventDate); body["event_time"] = eventTime; body["venue"] = venue }
            else -> {}
        }
        try {
            val r = FeedApi.publish(body)
            clearDraft()
            uploads.reset()          // sent: delete the cache copies
            onDone(r)
        } catch (e: Exception) {
            sendError = e.message ?: "Please check your connection and try again."
        } finally { isSending = false }
    }
}

// MARK: - Flow host

@Composable
fun ComposeFlow(model: ComposeModel, onClose: () -> Unit, onSent: (PublishResult) -> Unit) {
    var step by remember { mutableIntStateOf(1) }
    // [2026-11-21] Every send ends with a clear result: "Sent" (OK closes the screen at once) or "Couldn't send".
    var sent by remember { mutableStateOf<PublishResult?>(null) }
    BackHandler { if (step == 2) step = 1 else { model.saveDraft(); onClose() } }
    Box(Modifier.fillMaxSize().background(SX.canvas).statusBarsPadding().navigationBarsPadding().imePadding()) {
        if (step == 1) ComposeStep(model, onClose = { model.saveDraft(); onClose() }, onNext = { step = 2; model.schedulePreview() })
        else RecipientStep(model, onBack = { step = 1 }, onSent = { sent = it })
    }
    // [2026-11-29] while sending: "Encrypting and sending…" above everything (the review sheet too)
    if (model.isSending) SendingDialog(model)
    sent?.let { r ->
        val scheduled = r.status == "scheduled"
        AlertDialog(
            onDismissRequest = { sent = null; onSent(r) },
            icon = { Icon(Icons.Filled.CheckCircle, null, tint = SX.green, modifier = Modifier.size(40.dp)) },
            title = { Text(if (scheduled) "Scheduled" else "Sent successfully", fontWeight = FontWeight.Bold) },
            // [2026-11-29] voice: say when phones ring and where to see who answered
            text = { val calls = model.kind == SXPostKind.VOICE && model.options?.voiceCall == true
                Text(if (scheduled) "It will go to ${r.recipientCount} people at the chosen time.${if (calls) " Parents’ phones ring then too." else ""}"
                     else "${model.kind.label} sent to ${r.recipientCount} ${if (r.recipientCount == 1) "person" else "people"}.${if (calls) " Parents’ phones start ringing within a minute. See who answered in Sent." else ""}") },
            confirmButton = { TextButton(onClick = { sent = null; onSent(r) }) { Text("OK", fontWeight = FontWeight.SemiBold) } },
            containerColor = Color.White
        )
    }
    model.sendError?.let { msg ->
        AlertDialog(
            onDismissRequest = { model.sendError = null },
            icon = { Icon(Icons.Filled.ErrorOutline, null, tint = SX.red, modifier = Modifier.size(40.dp)) },
            title = { Text("Couldn't send", fontWeight = FontWeight.Bold) },
            text = { Text("$msg\n\nNothing was sent. Check your internet and tap Send again.") },
            confirmButton = { TextButton(onClick = { model.sendError = null }) { Text("OK", fontWeight = FontWeight.SemiBold) } },
            containerColor = Color.White
        )
    }
    model.errorMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { model.errorMessage = null },
            confirmButton = { TextButton(onClick = { model.errorMessage = null }) { Text("OK") } },
            title = { Text("Something went wrong") },
            text = { Text(msg) }
        )
    }
}

// MARK: - Step 1: Create

@Composable
fun ComposeStep(model: ComposeModel, onClose: () -> Unit, onNext: () -> Unit) {
    val context = LocalContext.current
    val kinds = SXPostKind.entries.filter { model.options?.allowedTypes?.contains(it.raw) ?: true }


    Column(Modifier.fillMaxSize()) {
        SXHeader(title = "Create", subtitle = if (model.draftSaved) "Draft saved" else "What do you want to share?", onBack = onClose) {
            SXTag("Step 1 of 2")
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(kinds) { k -> SXChip(k.label, selected = model.kind == k, icon = k.icon) { model.switchKind(k) } }
            }
            if (model.templates.isNotEmpty()) {
                Text("QUICK TEMPLATES", style = SX.caption.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(model.templates) { t ->
                        SXSecondaryButton(t.label) { model.title = t.title; model.bodyText = t.body }
                    }
                }
            }

            Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (model.kind == SXPostKind.VOICE) "Title (optional)" else "Title", style = SX.captionBold)
                plainField(model.title, { if (it.length <= 120) model.title = it }, if (model.kind == SXPostKind.VOICE) "e.g. Rain holiday tomorrow" else "e.g. Sports day on Friday", singleLine = true)
                if (model.kind != SXPostKind.VOICE) {
                    Row { Text(if (model.kind == SXPostKind.FILES) "Note (optional)" else "Message", style = SX.captionBold, modifier = Modifier.weight(1f)); Text("${model.bodyText.length}/1000", style = SX.caption) }
                    plainField(model.bodyText, { if (it.length <= 1000) model.bodyText = it }, "Write clearly for parents. Short sentences work best.", minHeight = 140)
                }
            }

            KindFields(model)

            if (model.kind == SXPostKind.VOICE) VoiceRecorderCard(model)

            // Text and voice messages have no photos / files (use Notice, Homework, Event or File for those)
            // [2026-12-06] voice too: the box no longer shows on the voice screen
            if (model.kind != SXPostKind.MESSAGE && model.kind != SXPostKind.VOICE) Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Attachments", style = SX.captionBold)
                // [2026-11-25] Photos + 1 video (multi-pick) and documents. Kept on the phone; uploaded on Send.
                SXAttachButtons(model.uploads)
                SXPendingFilesView(model.uploads)
            }

            Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                toggleRow("Ask for acknowledgement", "Parents tap \"Acknowledge\" and you see who did", model.requiresAck) { model.requiresAck = it }
                // [2026-11-29] principal, or staff the principal allowed (website → Phone calls → Emergency access)
                if (model.canEmergency && (model.kind == SXPostKind.MESSAGE || model.kind == SXPostKind.VOICE)) {
                    HorizontalDivider(color = SX.hairline)
                    toggleRow("Emergency", if (model.kind == SXPostKind.VOICE) "Rings parents’ phones before every other call. Use only for safety or closures." else "Shown in red at the top for everyone", model.isEmergency) { model.isEmergency = it }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Box(Modifier.fillMaxWidth().background(Color.White).padding(16.dp)) {
            SXPrimaryButton("Next: choose recipients", enabled = model.canContinue) { model.saveDraft(); onNext() }
        }
    }
}

@Composable
private fun KindFields(model: ComposeModel) {
    val context = LocalContext.current
    when (model.kind) {
        SXPostKind.HOMEWORK -> Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            dateRow("Due date", model.dueDate) { pickDate(context, model.dueDate, minToday = true) { model.dueDate = it } }
            toggleRow("Submission needed", "Students hand in work for this", model.requiresSubmission) { model.requiresSubmission = it }
            Text("You'll choose the subject with the class on the next step.", style = SX.caption)
        }
        SXPostKind.NOTICE -> Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            dateRow("Show from", model.visibleFrom) { pickDate(context, model.visibleFrom, minToday = true) { model.visibleFrom = it; if (model.visibleTo.before(it)) model.visibleTo = it } }
            dateRow("Show until", model.visibleTo) { pickDate(context, model.visibleTo, minToday = true) { if (!it.before(model.visibleFrom)) model.visibleTo = it } }
            toggleRow("Pin to top", "Stays above other notices", model.pinned) { model.pinned = it }
        }
        SXPostKind.EVENT -> Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            dateRow("Date", model.eventDate) { pickDate(context, model.eventDate, minToday = true) { model.eventDate = it } }
            Row(Modifier.fillMaxWidth().clickable { pickTime(context) { model.eventTime = it } }.padding(vertical = 6.dp)) {
                Text("Time", style = SX.body, modifier = Modifier.weight(1f)); Text(model.eventTime, style = SX.captionBold.copy(color = SX.indigo))
            }
            Text("Venue", style = SX.captionBold)
            plainField(model.venue, { model.venue = it.take(120) }, "e.g. School auditorium", singleLine = true)
        }
        else -> {}
    }
}

// MARK: - Voice

@Composable
private fun VoiceRecorderCard(model: ComposeModel) {
    val context = LocalContext.current
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    var seconds by remember { mutableIntStateOf(0) }
    // [2026-11-21] The finished recording, kept so the teacher can listen before sending.
    var recorded by remember { mutableStateOf<File?>(null) }
    var take by remember { mutableIntStateOf(0) }
    val recording = recorder != null
    val limit = 180   // [2026-11-29] 3 minutes: voice message, emergency and scheduled voice

    fun stop() {
        val r = recorder ?: return
        recorder = null
        var ok = true
        try { r.stop() } catch (_: Exception) { ok = false } // stop() throws if nothing was captured
        r.release()
        val f = file ?: return
        if (ok && seconds >= 1 && f.exists() && f.length() > 0) {
            recorded = f; take++
            model.upload(f.readBytes(), "voice_${System.currentTimeMillis()}.m4a", "audio/mp4", asVoice = true, seconds = seconds)
        } else {
            model.errorMessage = "The recording was too short. Hold on a little longer and try again."
        }
    }

    fun discard() {
        recorded?.delete(); recorded = null; take++
        model.voiceUrl = null; model.voiceDuration = 0; seconds = 0
    }

    fun start() {
        // A new file for every take, so the preview player never reads a file that is being re-recorded
        SXAudio.willPlay(model) {}   // [2026-11-29] recording stops any voice that is playing
        val f = File(context.cacheDir, "sx_voice_${System.currentTimeMillis()}.m4a")
        val r = newRecorder(context)
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44_100)
            r.setAudioEncodingBitRate(64_000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            file = f; seconds = 0; model.voiceUrl = null; recorded = null; recorder = r
        } catch (e: Exception) {
            r.release(); model.errorMessage = "Could not start recording. ${e.message.orEmpty()}"
        }
    }

    // [2026-11-29] or pick a recording made earlier (MP3, M4A, WAV), 3 minutes or less
    var pickedName by remember { mutableStateOf<String?>(null) }
    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val cr = context.contentResolver
            val mime = cr.getType(uri) ?: "audio/mpeg"
            val ext = when { mime.contains("wav") -> "wav"; mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac") -> "m4a"; else -> "mp3" }
            val f = File(context.cacheDir, "sx_voice_pick_${System.currentTimeMillis()}.$ext")
            cr.openInputStream(uri)?.use { input -> f.outputStream().use { input.copyTo(it) } }
            val mmr = android.media.MediaMetadataRetriever()
            val secs = try { mmr.setDataSource(f.absolutePath); ((mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000).toInt() } finally { mmr.release() }
            when {
                secs < 1 -> { f.delete(); model.errorMessage = "That file has no sound we can play. Choose an MP3, M4A or WAV file." }
                secs > limit + 1 -> { f.delete(); model.errorMessage = "That recording is ${secs / 60} min ${secs % 60} s. It must be 3 minutes or less." }
                else -> {
                    recorded?.delete(); recorded = f; take++; seconds = secs; model.voiceUrl = null
                    pickedName = uri.lastPathSegment?.substringAfterLast('/')
                    model.upload(f.readBytes(), "voice_${System.currentTimeMillis()}.$ext", mime, asVoice = true, seconds = secs)
                }
            }
        } catch (e: Exception) { model.errorMessage = "Could not open that file. ${e.message.orEmpty()}" }
    }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else model.errorMessage = "Allow microphone access in Settings to record a voice message."
    }

    // Release the microphone if the screen closes mid-recording
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { recorder?.let { try { it.stop() } catch (_: Exception) {}; it.release() } } }

    LaunchedEffect(recording) {
        while (recording && recorder != null) {
            delay(1000); seconds++
            if (seconds >= limit) stop()
        }
    }

    Column(Modifier.fillMaxWidth().sxCard(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60), style = SX.title(28))
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(if (recording) androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(SX.red, SX.red)) else SX.gradient).clickable {
                if (recording) stop()
                else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
                else askMic.launch(Manifest.permission.RECORD_AUDIO)
            },
            contentAlignment = Alignment.Center
        ) { Icon(if (recording) Icons.Filled.Stop else Icons.Filled.Mic, if (recording) "Stop" else "Record", tint = Color.White, modifier = Modifier.size(32.dp)) }
        Text(
            when {
                recording -> "Recording… tap to stop (max 3 min)"
                model.uploadingCount > 0 -> "Uploading voice note…"
                model.voiceUrl != null -> "Ready to send · listen below, or tap the mic to record again"
                recorded != null -> "Upload failed. Tap the mic to record again."
                else -> "Tap to record, or choose a file (up to 3 minutes)"
            },
            style = SX.caption, textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (!recording) TextButton(onClick = { pickAudio.launch("audio/*") }) {
            Icon(Icons.Filled.Folder, null, tint = SX.indigo, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text(pickedName ?: "Choose audio file", color = SX.indigo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
        }
        // Listen before sending
        val f = recorded
        if (!recording && f != null && f.exists()) {
            androidx.compose.runtime.key(take) { VoicePlayer(f.absolutePath, model.voiceDuration.takeIf { it > 0 } ?: seconds) }
            TextButton(onClick = { discard() }) {
                Icon(Icons.Filled.Delete, null, tint = SX.red, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                Text("Delete recording", color = SX.red, fontWeight = FontWeight.SemiBold)
            }
        }
        // [2026-12-03] trial pack: emergency voice as a call 3 times, voice message as a call 2 times
        TrialBanner(TrialPlace.VOICE, emergency = model.isEmergency)
        // [2026-11-29] tell the sender this also rings parents' phones
        if (model.options?.voiceCall == true) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.tint).padding(12.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Top) {
                Icon(Icons.Filled.PhoneForwarded, null, tint = SX.indigo, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(10.dp))
                Text(SendCopy.callNote(model.isEmergency, scheduled = false), style = SX.caption.copy(color = SX.ink))
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun newRecorder(context: Context): MediaRecorder {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
    } else {
        MediaRecorder()
    }
}


// MARK: - Step 2: Recipients

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipientStep(model: ComposeModel, onBack: () -> Unit, onSent: (PublishResult) -> Unit) {
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var showReview by remember { mutableStateOf(false) }
    var drillSection by remember { mutableStateOf<AudienceSection?>(null) }
    var drillStudents by remember { mutableStateOf<List<AudiencePerson>?>(null) }
    var staffList by remember { mutableStateOf<List<AudiencePerson>?>(null) }
    val o = model.options

    val tabNames = mapOf("school" to "Whole school", "classes" to "Classes", "sections" to "Sections", "groups" to "Groups", "staff" to "Staff")
    val order = if (model.kind == SXPostKind.HOMEWORK) listOf("classes", "sections", "groups") else listOf("school", "classes", "sections", "groups", "staff")
    // [2026-11-29] emergency from allowed staff: any class or the whole school
    val allowed = o?.allowedAudiences.orEmpty() + (if (model.isEmergency) o?.emergencyAudiences.orEmpty() else emptyList())
    val tabs = order.filter { it in allowed }
    val currentTab = if (model.audienceType == "students") "sections" else model.audienceType

    fun selectTab(t: String) {
        if (t == currentTab) return
        model.audienceType = t; model.selectedIds.clear(); search = ""
        if (t == "staff" && staffList == null) scope.launch { staffList = try { FeedApi.staff(model.schoolId) } catch (_: Exception) { emptyList() } }
        model.schedulePreview()
    }

    Column(Modifier.fillMaxSize()) {
        SXHeader("Choose recipients", "${model.kind.label} · ${model.title}", onBack = onBack) { SXTag("2 of 2") }
        if (o == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                infoPill(o.school?.name ?: "School")
                o.academicYear?.label?.let { infoPill("$it · Current") }
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp)) {
                items(tabs) { t -> SXChip(tabNames[t] ?: t, selected = currentTab == t) { selectTab(t) } }
            }
            Box(Modifier.weight(1f)) {
                when (currentTab) {
                    "school" -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.fillMaxWidth().sxCard()) {
                            Text("Everyone in ${o.school?.name ?: "the school"}", style = SX.headline)
                            Text("${o.totalStudents} students' parents", style = SX.caption)
                        }
                        Box(Modifier.fillMaxWidth().sxCard()) {
                            toggleRow("Also send to all staff", "${o.staffCount} staff members", model.includeStaff) { model.includeStaff = it; model.schedulePreview() }
                        }
                    }
                    "classes" -> SelectList(model, search, { search = it },
                        o.classes.filter { search.isBlank() || it.name.contains(search, true) }.map { Triple(it.id, it.name, "${it.sections.size} section(s) · ${it.students} students") })
                    "sections" -> SelectList(model, search, { search = it },
                        o.classes.flatMap { it.sections }.filter { search.isBlank() || it.label.contains(search, true) }.map { Triple(it.id, it.label, "${it.students} students") },
                        onRowTap = { id -> if (model.audienceType == "students") { model.audienceType = "sections"; model.selectedIds.clear() }; model.toggle(id) },
                        trailingAction = "Pick students" to { id: String ->
                            val s = o.classes.flatMap { it.sections }.first { it.id == id }
                            drillSection = s; drillStudents = null
                            scope.launch { drillStudents = try { FeedApi.students(model.schoolId, s.id) } catch (_: Exception) { emptyList() } }
                        },
                        footer = if (model.audienceType == "students") "${model.selectedIds.size} specific student(s) selected" else null)
                    "groups" -> if (o.groups.isEmpty()) SXEmptyState(Icons.Filled.Group, "No groups yet", "Groups like \"Science club\" or \"Bus 4\" can be created by the school office.")
                        else SelectList(model, search, { search = it }, o.groups.filter { search.isBlank() || it.name.contains(search, true) }.map { Triple(it.id, it.name, "${it.members} members") })
                    "staff" -> {
                        val list = staffList
                        if (list == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        else SelectList(model, search, { search = it }, list.filter { search.isBlank() || it.name.contains(search, true) }.map { Triple(it.id, it.name, it.role?.replaceFirstChar { c -> c.uppercase() } ?: "Staff") },
                            // The server treats an empty staff list as "all staff"
                            footer = if (model.selectedIds.isEmpty()) "No one ticked: goes to all staff" else "${model.selectedIds.size} staff selected")
                    }
                }
            }
        }
        SummaryBar(model) { showReview = true }
    }

    drillSection?.let { section ->
        StudentPickSheet(section, drillStudents, model.selectedIds.toSet().takeIf { model.audienceType == "students" } ?: emptySet(),
            onDismiss = { drillSection = null },
            onDone = { ids ->
                model.audienceType = "students"; model.selectedIds.clear(); model.selectedIds.addAll(ids)
                drillSection = null; model.schedulePreview()
            })
    }
    if (showReview) {
        ModalBottomSheet(onDismissRequest = { showReview = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.White) {
            ReviewSheet(model, onEdit = { showReview = false }, onSent = { showReview = false; onSent(it) })
        }
    }
}

@Composable
private fun SelectList(
    model: ComposeModel,
    search: String,
    onSearch: (String) -> Unit,
    rows: List<Triple<String, String, String>>,
    onRowTap: (String) -> Unit = { model.toggle(it) },
    trailingAction: Pair<String, (String) -> Unit>? = null,
    footer: String? = null
) {
    Column {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Search, null, tint = SX.muted, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                androidx.compose.foundation.text.BasicTextField(search, onSearch, singleLine = true, textStyle = SX.body, modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner -> if (search.isEmpty()) Text("Search", style = SX.body.copy(color = SX.muted)); inner() })
            }
            Spacer(Modifier.width(10.dp))
            val ids = rows.map { it.first }
            val all = ids.isNotEmpty() && model.selectedIds.containsAll(ids)
            Text(if (all) "Clear" else "Select all", style = SX.captionBold.copy(color = SX.indigo),
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(SX.tint).clickable {
                    if (all) model.selectedIds.removeAll(ids) else ids.filter { it !in model.selectedIds }.forEach { model.selectedIds.add(it) }
                    model.schedulePreview()
                }.padding(horizontal = 12.dp, vertical = 13.dp))
        }
        if (footer != null) Text(footer, style = SX.captionBold.copy(color = SX.indigo), modifier = Modifier.padding(start = 16.dp, top = 8.dp))
        LazyColumn(Modifier.padding(16.dp).clip(RoundedCornerShape(16.dp)).background(Color.White)) {
            items(rows, key = { it.first }) { (id, title, subtitle) ->
                val on = id in model.selectedIds
                Row(Modifier.fillMaxWidth().clickable { onRowTap(id) }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (on) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, null, tint = if (on) SX.indigo else SX.hairline)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text(title, style = SX.headline); Text(subtitle, style = SX.caption) }
                    trailingAction?.let { (label, action) ->
                        Text("$label ›", style = SX.captionBold.copy(color = SX.indigo), modifier = Modifier.clickable { action(id) }.padding(6.dp))
                    }
                }
                HorizontalDivider(color = SX.hairline, modifier = Modifier.padding(start = 50.dp))
            }
        }
    }
}

@Composable
private fun SummaryBar(model: ComposeModel, onReview: () -> Unit) {
    val p = model.preview
    val text = when {
        !model.hasAudience || p == null -> "Nobody selected yet"
        else -> listOfNotNull(
            if (p.parents > 0) "${p.parents} parent${if (p.parents == 1) "" else "s"}" else null,
            if (p.staff > 0) "${p.staff} staff" else null
        ).joinToString(" · ").ifEmpty { "Nobody matches this selection" }
    }
    Column(Modifier.fillMaxWidth().background(Color.White).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(SX.tint), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Group, null, tint = SX.indigo) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(text, style = SX.headline)
                if (p != null && model.hasAudience) Text(p.summary, style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (model.selectedIds.isNotEmpty()) TextButton(onClick = { model.selectedIds.clear(); model.schedulePreview() }) { Text("Clear", color = SX.indigo) }
        }
        // [2026-11-22] Homework: subject required; only the sender's own subjects are listed
        val subjects = model.subjectsForSelection
        val isHw = model.kind == SXPostKind.HOMEWORK
        if (isHw && model.hasAudience) {
            when {
                model.homeworkSpansClasses -> Text("Homework goes to one class at a time. Select sections of one class.", style = SX.caption, color = SX.red)
                subjects.isEmpty() -> Text("You don't handle any subject in this class / section.", style = SX.caption, color = SX.red)
                else -> {
                    Text("Subject", style = SX.caption)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(subjects) { s -> SXChip(s.name, selected = model.subjectId == s.id) { model.subjectId = if (model.subjectId == s.id) null else s.id } }
                    }
                }
            }
        }
        val needSubject = isHw && model.hasAudience && !model.homeworkSubjectOK
        SXPrimaryButton(if (needSubject) "Choose a subject" else "Review & send", enabled = (p?.recipients ?: 0) > 0 && (!isHw || model.homeworkSubjectOK), onClick = onReview)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudentPickSheet(section: AudienceSection, students: List<AudiencePerson>?, initial: Set<String>, onDismiss: () -> Unit, onDone: (Set<String>) -> Unit) {
    val selected = remember { mutableStateListOf<String>().apply { addAll(initial) } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().heightIn(max = 620.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(section.label, style = SX.title(18), modifier = Modifier.weight(1f))
                TextButton(enabled = selected.isNotEmpty(), onClick = { onDone(selected.toSet()) }) { Text("Done (${selected.size})") }
            }
            when {
                students == null -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                students.isEmpty() -> SXEmptyState(Icons.Filled.Group, "No students", "This section has no active students yet.")
                else -> LazyColumn {
                    items(students, key = { it.id }) { s ->
                        val on = s.id in selected
                        Row(Modifier.fillMaxWidth().clickable { if (on) selected.remove(s.id) else selected.add(s.id) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (on) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, null, tint = if (on) SX.indigo else SX.hairline)
                            Spacer(Modifier.width(12.dp)); SXAvatar(s.name, 34.dp); Spacer(Modifier.width(12.dp))
                            Column { Text(s.name, style = SX.headline); s.roll?.let { Text("Roll $it", style = SX.caption) } }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// MARK: - Review before sending

@Composable
private fun ReviewSheet(model: ComposeModel, onEdit: () -> Unit, onSent: (PublishResult) -> Unit) {
    val context = LocalContext.current
    var confirmSend by remember { mutableStateOf(false) }   // [2026-11-29] "Are you sure?" before anything goes out
    val p = model.preview
    val who = listOfNotNull(
        if ((p?.parents ?: 0) > 0) "${p?.parents} parent${if (p?.parents == 1) "" else "s"}" else null,
        if ((p?.staff ?: 0) > 0) "${p?.staff} staff" else null
    ).joinToString(" · ")
    val n = p?.recipients ?: 0
    val noun = if ((p?.staff ?: 0) > 0 && (p?.parents ?: 0) == 0) "staff" else "recipients"

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Review before sending", style = SX.title(20))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SX.canvas).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${model.kind.label.uppercase()} · PREVIEW", style = SX.caption.copy(color = SX.indigo, fontWeight = FontWeight.Bold, fontSize = 11.sp))
                if (model.isEmergency) SXTag("Emergency", SX.red, SX.redBg)
            }
            Text(model.title.ifBlank { if (model.kind == SXPostKind.VOICE) "Voice message" else "" }, style = SX.headline)
            if (model.bodyText.isNotBlank()) Text(model.bodyText, style = SX.body.copy(color = SX.ink.copy(alpha = 0.8f)), maxLines = 5, overflow = TextOverflow.Ellipsis)
            // [2026-11-21] Exactly what parents will get: playable voice note + attachment thumbnails
            model.voiceUrl?.takeIf { model.kind == SXPostKind.VOICE }?.let { VoicePlayer(it, model.voiceDuration) }
            if (model.kind != SXPostKind.MESSAGE && model.kind != SXPostKind.VOICE) SXPendingFilesView(model.uploads, editable = false)
        }
        reviewRow(Icons.Filled.Group, who.ifEmpty { "Recipients" }, p?.summary) { TextButton(onClick = onEdit) { Text("Edit", color = SX.indigo) } }
        // [2026-12-16] a forward goes now (no schedule)
        if (model.forwardOf == null) reviewRow(Icons.Filled.Schedule, "When", if (model.scheduleLater) SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault()).format(model.scheduledAt) else "Right now") {
            Row(Modifier.clip(RoundedCornerShape(10.dp)).background(SX.canvas).padding(3.dp)) {
                listOf(false to "Now", true to "Schedule").forEach { (v, label) ->
                    Text(label, style = SX.captionBold.copy(color = if (model.scheduleLater == v) SX.indigo else SX.muted),
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (model.scheduleLater == v) Color.White else Color.Transparent)
                            .clickable {
                                if (v) pickDateTime(context, model.scheduledAt) { model.scheduledAt = it; model.scheduleLater = true } else model.scheduleLater = false
                            }.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
        // [2026-11-29] a voice message also rings parents' phones (when the school has voice calls)
        if (model.kind == SXPostKind.VOICE && model.options?.voiceCall == true) {
            reviewRow(Icons.Filled.PhoneForwarded, if (model.isEmergency) "Rings parents’ phones first" else "Also rings parents’ phones", SendCopy.callNote(model.isEmergency, model.scheduleLater)) {}
        }
        if ((p?.parentsWithoutApp ?: 0) > 0) {
            val k = p!!.parentsWithoutApp
            reviewRow(Icons.Filled.PhoneAndroid, "$k parent${if (k == 1) " hasn't" else "s haven't"} installed the app", "They'll see it once they sign in. Ask the class teacher to help them.") {}
        }
        // [2026-11-25] overall upload progress while sending ("3 of 7 files · 45 MB of 120 MB")
        SXUploadProgressCard(model.uploads)
        SXPrimaryButton(
            if (model.uploads.isUploading) "Uploading ${(model.uploads.overallProgress * 100).toInt()}%…" else if (model.scheduleLater) "Schedule for $n $noun" else "Send to $n $noun",
            icon = Icons.AutoMirrored.Filled.Send, isLoading = model.isSending
        ) {
            if (model.scheduleLater && model.scheduledAt.time < System.currentTimeMillis() + 60_000) {
                model.errorMessage = "Pick a time at least a minute from now."
            } else confirmSend = true   // [2026-11-29] ask first
        }
    }
    if (confirmSend) {
        val what = (if (model.isEmergency) "emergency " else "") + model.kind.label.lowercase()
        val msg = buildList {
            add("It goes to ${who.ifEmpty { "$n $noun" }}.")
            if (model.scheduleLater) add("It will go out ${SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault()).format(model.scheduledAt)}.")
            if (model.kind == SXPostKind.VOICE && model.options?.voiceCall == true) add(SendCopy.callNote(model.isEmergency, model.scheduleLater))
            add("Once sent, it cannot be taken back.")
        }.joinToString("\n\n")
        AlertDialog(
            onDismissRequest = { confirmSend = false },
            title = { Text(if (model.scheduleLater) "Schedule this $what?" else "Send this $what?", fontWeight = FontWeight.Bold) },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { confirmSend = false; model.send(onSent) }) { Text(if (model.scheduleLater) "Schedule" else "Send", fontWeight = FontWeight.SemiBold, color = if (model.isEmergency) SX.red else SX.indigo) } },
            dismissButton = { TextButton(onClick = { confirmSend = false }) { Text("Cancel") } },
            containerColor = Color.White
        )
    }
}

/** [2026-11-29] tells the sender a voice message also rings parents' phones (3 tries if not answered) */
object SendCopy {
    fun callNote(emergency: Boolean, scheduled: Boolean): String {
        val whenText = if (scheduled) "at the chosen time" else "within a minute"
        return if (emergency) "Parents also get this as a phone call, before every other call, $whenText. Anyone who doesn’t answer is called again, up to 3 times."
        else "Parents also get this as a phone call $whenText. Their phone rings and plays your message; anyone who doesn’t answer is called again, up to 3 times."
    }
}

/** [2026-11-29] while a post goes out: "Encrypting and sending…" with the upload progress. Everything goes over
 *  HTTPS (an encrypted connection), which is what the wording promises. Cannot be dismissed while sending. */
@Composable
private fun SendingDialog(model: ComposeModel) {
    androidx.compose.ui.window.Dialog(onDismissRequest = {}, properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        val q = model.uploads
        val what = when (model.kind) { SXPostKind.VOICE -> "your voice message"; SXPostKind.MESSAGE -> "your message"; SXPostKind.HOMEWORK -> "the homework"; SXPostKind.NOTICE -> "the notice"; SXPostKind.EVENT -> "the event"; else -> "your files" }
        Column(Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(22.dp).semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(SX.tint), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Lock, null, tint = SX.indigo, modifier = Modifier.size(28.dp))
            }
            Text("Encrypting and sending…", style = SX.title(18))
            if (q.isUploading) {
                val n = q.items.size
                Text("Uploading ${minOf(q.doneCount + 1, n)} of $n file${if (n == 1) "" else "s"} · ${(q.overallProgress * 100).toInt()}%", style = SX.captionBold)
                LinearProgressIndicator(progress = { q.overallProgress }, modifier = Modifier.fillMaxWidth(), color = SX.indigo, trackColor = SX.hairline)
            } else {
                Text("Sending $what", style = SX.captionBold)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = SX.indigo, trackColor = SX.hairline)
            }
            Text("Sent over a secure, encrypted connection. Keep the app open until it finishes.", style = SX.caption, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

// MARK: - Small helpers

@Composable
private fun reviewRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String?, trailing: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(SX.tint), contentAlignment = Alignment.Center) { Icon(icon, null, tint = SX.indigo, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(title, style = SX.headline); if (!subtitle.isNullOrEmpty()) Text(subtitle, style = SX.caption) }
        trailing()
    }
}

@Composable
private fun infoPill(text: String) {
    Text(text, style = SX.captionBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(CircleShape).background(Color.White).padding(horizontal = 12.dp, vertical = 7.dp))
}

@Composable
fun toggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, style = SX.body); Text(subtitle, style = SX.caption) }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = SX.indigo))
    }
}

@Composable
private fun dateRow(label: String, date: Date, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp)) {
        Text(label, style = SX.body, modifier = Modifier.weight(1f))
        Text(SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(date), style = SX.captionBold.copy(color = SX.indigo))
    }
}

@Composable
private fun plainField(value: String, onChange: (String) -> Unit, placeholder: String, singleLine: Boolean = false, minHeight: Int = 0) {
    TextField(
        value = value, onValueChange = onChange, singleLine = singleLine,
        placeholder = { Text(placeholder, style = SX.body.copy(color = SX.muted)) },
        textStyle = SX.body,
        modifier = Modifier.fillMaxWidth().heightIn(min = minHeight.dp).clip(RoundedCornerShape(12.dp)),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = SX.canvas, unfocusedContainerColor = SX.canvas,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
        )
    )
}

private fun pickDate(context: Context, current: Date, minToday: Boolean, onPicked: (Date) -> Unit) {
    val c = Calendar.getInstance().apply { time = current }
    DatePickerDialog(context, { _, y, m, d -> onPicked(Calendar.getInstance().apply { set(y, m, d, 12, 0, 0) }.time) }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).apply {
        if (minToday) datePicker.minDate = System.currentTimeMillis() - 1000
    }.show()
}

private fun pickTime(context: Context, onPicked: (String) -> Unit) {
    TimePickerDialog(context, { _, h, m ->
        val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m) }
        onPicked(SimpleDateFormat("h:mm a", Locale.US).format(c.time))
    }, 10, 0, false).show()
}

private fun pickDateTime(context: Context, current: Date, onPicked: (Date) -> Unit) {
    val c = Calendar.getInstance().apply { time = current }
    DatePickerDialog(context, { _, y, m, d ->
        TimePickerDialog(context, { _, h, min ->
            onPicked(Calendar.getInstance().apply { set(y, m, d, h, min, 0) }.time)
        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), false).show()
    }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
}

private fun displayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) return c.getString(0) ?: "file"
    }
    return uri.lastPathSegment ?: "file"
}

/** Photos are resized to 1600 px on the long side and saved as JPEG 80 %, like iOS, to keep uploads small. */
private fun readImage(context: Context, uri: Uri): Pair<ByteArray, String>? = try {
    val src = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: null
    src?.let { bmp ->
        val scale = minOf(1f, 1600f / maxOf(bmp.width, bmp.height))
        val out = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        val bos = ByteArrayOutputStream()
        out.compress(Bitmap.CompressFormat.JPEG, 80, bos)
        bos.toByteArray() to (displayName(context, uri).substringBeforeLast('.') + ".jpg")
    }
} catch (_: Exception) { null }

/** Documents up to 15 MB are uploaded as they are. */
private fun readFile(context: Context, uri: Uri): Triple<ByteArray, String, String>? = try {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    if (bytes == null || bytes.size > 15 * 1024 * 1024) null
    else Triple(bytes, displayName(context, uri), context.contentResolver.getType(uri) ?: "application/octet-stream")
} catch (_: Exception) { null }

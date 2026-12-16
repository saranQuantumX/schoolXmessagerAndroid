package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-22] Profile tab for every login (principal, admin, teacher, non-teaching staff, parent):
// shows the details the school filled in, lets the person edit their own details and upload a profile photo.
// Locked (managed by the school): mobile number, Staff ID, admission number, class, role, classes, timetable.
// API: GET /me/profile, POST /me/profile, POST /me/children/:id; photos go through feed/upload.
// Replaces SchoolProfileFragment / ParentProfileFragment, which showed sample data.

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.gson.annotations.SerializedName
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.feature.auth.LoginActivity
import com.schoolx.schoolxmessenger.feature.auth.RoleSelectionActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Calendar

// MARK: - Models (snake_case JSON, FeedApi.gson maps camelCase <-> snake_case)

data class MyProfileData(
    val login: MyLogin = MyLogin(),
    val staff: MyStaff? = null,
    val children: List<MyChild>? = null,
    val lockedNote: String? = null
)
data class MyLogin(val mobile: String? = null, val email: String? = null, val photoUrl: String? = null)
data class MySchool(val id: String? = null, val name: String? = null, val address: String? = null, val schoolCode: String? = null)
data class MyPeriod(val day: String = "", val time: String = "", @SerializedName("class") val className: String = "", val subject: String = "")
data class MyStaff(
    val id: String = "", val photoUrl: String? = null, val name: String? = null, val staffIdNumber: String? = null, val staffType: String? = null, val typeLabel: String? = null,
    val role: String? = null, val isClassTeacher: Boolean? = null, val gender: String? = null, val dateOfBirth: String? = null,
    val bloodGroup: String? = null, val whatsappNumber: String? = null, val motherTongue: String? = null, val address: String? = null,
    val dateOfJoining: String? = null, val residenceType: String? = null, val transport: String? = null, val busName: String? = null,
    val busNumber: String? = null, val school: MySchool? = null, val classes: List<String>? = null, val timetable: List<MyPeriod>? = null
)
data class MyChild(
    val id: String = "", val name: String? = null, val admissionNumber: String? = null, val rollNumber: String? = null,
    @SerializedName("class") val className: String? = null, val school: MySchool? = null, val photoUrl: String? = null,
    val gender: String? = null, val dateOfBirth: String? = null, val dateOfJoining: String? = null, val fatherName: String? = null,
    val motherName: String? = null, val guardianName: String? = null, val parentMobile: String? = null, val whatsappNumber: String? = null,
    val address: String? = null, val studentType: String? = null, val hostelName: String? = null, val busName: String? = null,
    val busNumber: String? = null, val canEdit: Boolean? = null
)

// MARK: - ViewModel

class MyProfileModel : ViewModel() {
    var data by mutableStateOf<MyProfileData?>(null)
    var isLoading by mutableStateOf(false)
    var uploading by mutableStateOf<String?>(null)   // "me" or a child id
    var errorMessage by mutableStateOf<String?>(null)
    var toast by mutableStateOf<String?>(null)
    /** [2026-11-22] staff app shows only staff details, parent app only the children */
    var isParent = false

    fun load() = viewModelScope.launch {
        isLoading = data == null
        try { data = FeedApi.myProfile(FeedSession.schoolId, if (isParent) "parent" else "staff") } catch (e: Exception) { errorMessage = e.message } finally { isLoading = false }
    }

    fun saveMe(body: Map<String, Any?>, done: () -> Unit = {}) = viewModelScope.launch {
        try { FeedApi.saveMyProfile(body + ("school_id" to FeedSession.schoolId) + ("as" to (if (isParent) "parent" else "staff"))); toast = "Profile saved"; done(); load() }
        catch (e: Exception) { errorMessage = e.message }
    }

    fun saveChild(id: String, body: Map<String, Any?>, done: () -> Unit = {}) = viewModelScope.launch {
        try { FeedApi.saveMyChild(id, body); toast = "Saved"; done(); load() } catch (e: Exception) { errorMessage = e.message }
    }

    /** Resize to max 1024 px, JPEG, upload, then save as my photo (childId null) or the child's photo. */
    fun uploadPhoto(context: android.content.Context, uri: Uri, childId: String?) = viewModelScope.launch {
        uploading = childId ?: "me"
        try {
            val bytes = withContext(Dispatchers.IO) {
                val src = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: throw FeedApiException("This photo could not be read")
                val scale = minOf(1f, 1024f / maxOf(src.width, src.height))
                val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
                ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
            }
            val url = FeedApi.upload(bytes, "profile.jpg", "image/jpeg")
            if (childId != null) FeedApi.saveMyChild(childId, mapOf("photo_url" to url))
            else FeedApi.saveMyProfile(mapOf("photo_url" to url, "school_id" to FeedSession.schoolId, "as" to (if (isParent) "parent" else "staff"))) // [2026-11-22] staff / parent photo kept apart
            toast = "Photo updated"
            load()
        } catch (e: Exception) { errorMessage = e.message } finally { uploading = null }
    }
}

// MARK: - Fragment

class MyProfileFragment : Fragment() {
    private val model by lazy { ViewModelProvider(this)[MyProfileModel::class.java] }
    private val isParent get() = arguments?.getBoolean("parent") == true

    companion object {
        fun newInstance(isParent: Boolean) = MyProfileFragment().apply { arguments = Bundle().apply { putBoolean("parent", isParent) } }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        edgeToEdgeTop(view)
    }

    override fun onResume() { super.onResume(); model.isParent = isParent; model.load() }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                SXTheme { CompositionLocalProvider(LocalTopInset provides statusBarTopDp()) {
                    MyProfileScreen(model, isParent,
                        onSwitchLogin = { startActivity(Intent(requireContext(), RoleSelectionActivity::class.java)) },
                        onLogout = {
                            SessionManager.logout()
                            startActivity(Intent(requireContext(), LoginActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK })
                            activity?.finish()
                        })
                } }
            }
        }
}

// MARK: - Screen

private val BLOOD = listOf("", "A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-")
private val GENDERS = listOf("", "Male", "Female", "Other")
private val DAY_SHORT = mapOf("Monday" to "Mon", "Tuesday" to "Tue", "Wednesday" to "Wed", "Thursday" to "Thu", "Friday" to "Fri", "Saturday" to "Sat", "Sunday" to "Sun")

/** "1990-05-10" -> "10 May 1990" */
private fun niceDate(s: String?): String? {
    val p = s?.take(10)?.split("-") ?: return null
    if (p.size != 3) return null
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val m = p[1].toIntOrNull() ?: return null
    return "${p[2].trimStart('0')} ${months.getOrElse(m - 1) { "" }} ${p[0]}"
}

@Composable
fun MyProfileScreen(model: MyProfileModel, isParent: Boolean, onSwitchLogin: () -> Unit, onLogout: () -> Unit) {
    val context = LocalContext.current
    var editMe by remember { mutableStateOf(false) }
    var editChild by remember { mutableStateOf<MyChild?>(null) }
    var photoFor by remember { mutableStateOf<String?>(null) }   // "me" or child id
    var confirmLogout by remember { mutableStateOf(false) }
    val canSwitch = remember { com.schoolx.schoolxmessenger.core.service.AuthNavigator.canSwitchLogin() }   // [2026-12-16]
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val target = photoFor
        if (uri != null && target != null) model.uploadPhoto(context, uri, if (target == "me") null else target)
    }
    val d = model.data
    val name = if (isParent) (d?.children?.firstOrNull()?.fatherName ?: d?.children?.firstOrNull()?.motherName ?: "Parent")
               else (d?.staff?.name ?: SessionManager.userDetails?.staffDetails?.firstOrNull()?.name ?: "Me")

    Box(Modifier.fillMaxSize().background(SX.canvas)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SXTopBar("Profile", "Your details as registered with the school")
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Header with photo
                Column(Modifier.fillMaxWidth().sxCard(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        ProfilePhoto(if (isParent) d?.login?.photoUrl else d?.staff?.photoUrl, name, 96.dp, busy = model.uploading == "me")
                        Box(Modifier.size(32.dp).clip(CircleShape).background(SX.indigo).border(2.dp, Color.White, CircleShape)
                            .clickable { photoFor = "me"; pickPhoto.launch("image/*") }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.CameraAlt, "Change photo", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(name, style = SX.title(22))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val s = d?.staff?.takeIf { !isParent }
                        if (s != null) {
                            SXTag(s.role?.takeIf { it.isNotEmpty() } ?: s.typeLabel ?: "Staff")
                            if (s.isClassTeacher == true) SXTag("Class teacher", SX.amber, SX.amberBg)
                        } else if (isParent || !d?.children.isNullOrEmpty()) SXTag("Parent")
                    }
                    d?.login?.mobile?.let { Text(it, style = SX.caption) }
                }
                if (model.isLoading) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }

                d?.staff?.takeIf { !isParent }?.let { s ->
                    Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("My details", style = SX.headline, modifier = Modifier.weight(1f))
                            TextButton(onClick = { editMe = true }) { Icon(Icons.Filled.Edit, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Edit") }
                        }
                        InfoRow("School", s.school?.name, true)
                        InfoRow("Staff ID", s.staffIdNumber, true)
                        InfoRow("Staff type", s.typeLabel, true)
                        InfoRow("Mobile number", d?.login?.mobile, true)
                        InfoRow("Gender", s.gender)
                        InfoRow("Date of birth", niceDate(s.dateOfBirth))
                        InfoRow("Blood group", s.bloodGroup)
                        InfoRow("WhatsApp", s.whatsappNumber)
                        InfoRow("Email", d?.login?.email)
                        InfoRow("Mother tongue", s.motherTongue)
                        InfoRow("Address", s.address)
                        InfoRow("Date of joining", niceDate(s.dateOfJoining), true)
                        InfoRow("Stays at", s.residenceType, true)
                        InfoRow("Bus", if (s.transport == "Bus") listOfNotNull(s.busName, s.busNumber).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { "Yes" } else "No", true)
                        if (!s.classes.isNullOrEmpty()) InfoRow("Classes & subjects", s.classes.joinToString(", "), true)
                    }
                    if (!s.timetable.isNullOrEmpty()) {
                        Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("My timetable", style = SX.headline)
                            s.timetable.forEach { p ->
                                Row {
                                    Text(DAY_SHORT[p.day] ?: p.day, style = SX.captionBold.copy(color = SX.indigo), modifier = Modifier.width(44.dp))
                                    Column { Text("${p.className} · ${p.subject}", style = SX.body); Text(p.time, style = SX.caption) }
                                }
                            }
                        }
                    }
                }

                if (isParent) d?.children.orEmpty().forEach { c -> ChildCard(c, model, onEdit = { editChild = c }, onPhoto = { photoFor = c.id; pickPhoto.launch("image/*") }) }

                d?.lockedNote?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lock, null, tint = SX.muted, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(6.dp)); Text(it, style = SX.caption)
                    }
                }
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(SX.redBg).clickable { confirmLogout = true }, contentAlignment = Alignment.Center) {
                    Text(if (canSwitch) "Switch login / Log out" else "Log out", style = SX.headline.copy(color = SX.red))
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        model.toast?.let { t ->
            SXToast(t, Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp))
            LaunchedEffect(t) { kotlinx.coroutines.delay(2000); model.toast = null }
        }
    }

    if (editMe) d?.staff?.let { s -> StaffEditDialog(s, d?.login?.email, model) { editMe = false } }
    editChild?.let { c -> ChildEditDialog(c, model) { editChild = null } }
    model.errorMessage?.let { msg ->
        AlertDialog(onDismissRequest = { model.errorMessage = null }, confirmButton = { TextButton(onClick = { model.errorMessage = null }) { Text("OK") } },
            title = { Text("Something went wrong") }, text = { Text(msg) })
    }
    if (confirmLogout) {
        AlertDialog(onDismissRequest = { confirmLogout = false },
            title = { Text(if (canSwitch) "Switch account or log out" else "Log out?") },
            confirmButton = { TextButton(onClick = { confirmLogout = false; onLogout() }) { Text("Log out", color = SX.red) } },
            // [2026-12-16] "Switch login" only when this sign-in has another login to switch to
            dismissButton = { Row { if (canSwitch) TextButton(onClick = { confirmLogout = false; onSwitchLogin() }) { Text("Switch login") }; TextButton(onClick = { confirmLogout = false }) { Text("Cancel") } } })
    }
}

@Composable
private fun ChildCard(c: MyChild, model: MyProfileModel, onEdit: () -> Unit, onPhoto: () -> Unit) {
    val active = SessionManager.selectedChild?.studentId == c.id
    Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.BottomEnd) {
                ProfilePhoto(c.photoUrl, c.name.orEmpty(), 56.dp, busy = model.uploading == c.id)
                if (c.canEdit == true) Box(Modifier.size(22.dp).clip(CircleShape).background(SX.indigo).clickable { onPhoto() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.CameraAlt, "Change photo", tint = Color.White, modifier = Modifier.size(12.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.name.orEmpty(), style = SX.headline)
                Text(listOfNotNull(c.className?.let { "Class $it" }, c.school?.name).joinToString(" · "), style = SX.caption)
            }
            if (c.canEdit == true) TextButton(onClick = onEdit) { Icon(Icons.Filled.Edit, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Edit") }
        }
        if (active) SXTag("Showing in the app", SX.green, SX.greenBg)
        else SessionManager.userDetails?.childDetails?.firstOrNull { it.studentId == c.id }?.let { detail ->
            TextButton(onClick = { SessionManager.selectChild(detail); model.toast = "${c.name ?: "Child"} selected"; model.load() }) { Text("Show this child in the app") }
        }
        InfoRow("Admission no", c.admissionNumber, true)
        InfoRow("Roll no", c.rollNumber, true)
        InfoRow("Gender", c.gender)
        InfoRow("Date of birth", niceDate(c.dateOfBirth))
        InfoRow("Father", c.fatherName)
        InfoRow("Mother", c.motherName)
        InfoRow("Guardian", c.guardianName)
        InfoRow("Parent mobile", c.parentMobile, true)
        InfoRow("WhatsApp", c.whatsappNumber)
        InfoRow("Address", c.address)
        InfoRow("Stays at", if (c.studentType == "Hostel") "Hostel" + (c.hostelName?.let { " · $it" } ?: "") else "Day Scholar", true)
        InfoRow("Bus", listOfNotNull(c.busName, c.busNumber).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { "No" }, true)
        if (c.canEdit != true) Text("Only the parent with the registered mobile number can edit these details.", style = SX.caption)
    }
}

@Composable
private fun InfoRow(label: String, value: String?, locked: Boolean = false) {
    Row(verticalAlignment = Alignment.Top) {
        Text(label, style = SX.caption, modifier = Modifier.width(124.dp))
        Text(value?.takeIf { it.isNotBlank() } ?: "—", style = SX.body, modifier = Modifier.weight(1f))
        if (locked) Icon(Icons.Filled.Lock, "Managed by the school", tint = SX.muted.copy(alpha = 0.6f), modifier = Modifier.size(12.dp))
    }
}

/** Round photo from a URL (downloaded once per URL); initials while loading or when there is no photo. */
@Composable
fun ProfilePhoto(url: String?, name: String, size: Dp, busy: Boolean = false) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, url) {
        value = if (url.isNullOrEmpty()) null else withContext(Dispatchers.IO) {
            try { java.net.URL(url).openStream().use { BitmapFactory.decodeStream(it) } } catch (_: Exception) { null }
        }
    }
    Box(Modifier.size(size).clip(CircleShape).background(SX.tint), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) Image(b.asImageBitmap(), name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else {
            val letters = name.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString("").uppercase()
            Text(letters.ifEmpty { "SX" }, style = SX.title((size.value * 0.36f).toInt()).copy(color = SX.indigo))
        }
        if (busy) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp)) }
    }
}

// MARK: - Edit dialogs

@Composable
private fun DateField(label: String, value: String, onChange: (String) -> Unit) {
    // Tap opens the date picker; "Clear" removes the date
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = SX.caption)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, SX.hairline, RoundedCornerShape(10.dp))
            .clickable {
                val cal = Calendar.getInstance()
                val p = value.split("-").mapNotNull { it.toIntOrNull() }
                if (p.size == 3) cal.set(p[0], p[1] - 1, p[2])
                DatePickerDialog(context, { _, y, m, dd -> onChange("%04d-%02d-%02d".format(y, m + 1, dd)) }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
                    .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
            }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(niceDate(value) ?: "Not set", style = SX.body, modifier = Modifier.weight(1f))
            if (value.isNotEmpty()) Text("Clear", style = SX.captionBold.copy(color = SX.indigo), modifier = Modifier.clickable { onChange("") })
        }
    }
}

@Composable
private fun ChoiceRow(label: String, options: List<String>, value: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = SX.caption)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.filter { it.isNotEmpty() }.forEach { o -> SXChip(o, selected = value == o) { onChange(if (value == o) "" else o) } }
        }
    }
}

@Composable
private fun StaffEditDialog(s: MyStaff, email: String?, model: MyProfileModel, onClose: () -> Unit) {
    var name by remember { mutableStateOf(s.name.orEmpty()) }
    var gender by remember { mutableStateOf(s.gender.orEmpty()) }
    var dob by remember { mutableStateOf(s.dateOfBirth.orEmpty()) }
    var blood by remember { mutableStateOf(s.bloodGroup.orEmpty()) }
    var wa by remember { mutableStateOf(s.whatsappNumber.orEmpty()) }
    var mail by remember { mutableStateOf(email.orEmpty()) }
    var tongue by remember { mutableStateOf(s.motherTongue.orEmpty()) }
    var address by remember { mutableStateOf(s.address.orEmpty()) }
    AlertDialog(onDismissRequest = onClose, title = { Text("Edit my details") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Full name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ChoiceRow("Gender", GENDERS, gender) { gender = it }
                DateField("Date of birth", dob) { dob = it }
                ChoiceRow("Blood group", BLOOD, blood) { blood = it }
                OutlinedTextField(wa, { wa = it.filter { ch -> ch.isDigit() }.take(10) }, label = { Text("WhatsApp number") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(mail, { mail = it }, label = { Text("Email") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(tongue, { tongue = it }, label = { Text("Mother tongue") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(address, { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                Text("Mobile number, Staff ID, role, classes and timetable are managed by the school.", style = SX.caption)
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                model.saveMe(mapOf("name" to name.trim(), "gender" to gender, "date_of_birth" to dob, "blood_group" to blood, "whatsapp_number" to wa,
                    "email" to mail.trim(), "mother_tongue" to tongue, "address" to address), onClose)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } })
}

@Composable
private fun ChildEditDialog(c: MyChild, model: MyProfileModel, onClose: () -> Unit) {
    var gender by remember { mutableStateOf(c.gender.orEmpty()) }
    var dob by remember { mutableStateOf(c.dateOfBirth.orEmpty()) }
    var father by remember { mutableStateOf(c.fatherName.orEmpty()) }
    var mother by remember { mutableStateOf(c.motherName.orEmpty()) }
    var guardian by remember { mutableStateOf(c.guardianName.orEmpty()) }
    var wa by remember { mutableStateOf(c.whatsappNumber.orEmpty()) }
    var address by remember { mutableStateOf(c.address.orEmpty()) }
    AlertDialog(onDismissRequest = onClose, title = { Text("Edit ${c.name.orEmpty()}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ChoiceRow("Gender", GENDERS, gender) { gender = it }
                DateField("Date of birth", dob) { dob = it }
                OutlinedTextField(father, { father = it }, label = { Text("Father name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(mother, { mother = it }, label = { Text("Mother name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(guardian, { guardian = it }, label = { Text("Guardian name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(wa, { wa = it.filter { ch -> ch.isDigit() }.take(10) }, label = { Text("WhatsApp number") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(address, { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                Text("Name, class, admission number and parent mobile are managed by the school.", style = SX.caption)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                model.saveChild(c.id, mapOf("gender" to gender, "date_of_birth" to dob, "father_name" to father, "mother_name" to mother,
                    "guardian_name" to guardian, "whatsapp_number" to wa, "address" to address), onClose)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } })
}

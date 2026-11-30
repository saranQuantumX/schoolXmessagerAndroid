package com.schoolx.schoolxmessenger.feature.schoolside.attendance

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.core.service.*
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.*

class StaffBiometricAttendanceActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStaffBiometricAttendanceBinding
    private var locationManager: LocationManager? = null
    private var currentLocation: Location? = null

    private var allCampusLocations: List<GeofenceLocationItem> = emptyList()
    private var activeLocation: GeofenceLocationItem? = null
    private var todayStatus: BiometricTodayStatus? = null

    private var isInsideCampus: Boolean = false
    private var nearestCampusDistance: Double = Double.MAX_VALUE
    private var nearestCampusLocation: GeofenceLocationItem? = null

    // Personal Staff Attendance Report
    private var allReportItems: List<StaffPersonalAttendanceHistoryItem> = emptyList()
    private var currentReportFilter: String = "month"
    private var customFromDate: Date? = null
    private var customToDate: Date? = null
    private lateinit var personalReportAdapter: PersonalReportAdapter

    private val timeHandler = Handler(Looper.getMainLooper())
    private val timeRunnable = object : Runnable {
        override fun run() {
            updateLiveClock()
            timeHandler.postDelayed(this, 1000)
        }
    }

    private val isPrincipalUser: Boolean
        get() {
            val selectedType = SessionManager.selectedRoleType?.lowercase() ?: ""
            if (selectedType == "staff" || selectedType == "teacher" || selectedType == "p2" || selectedType == "p5") {
                return false
            }
            val role = SessionManager.currentUser?.role?.lowercase() ?: ""
            val staffRole = SessionManager.userDetails?.staffRole?.lowercase() ?: ""
            val priority = SessionManager.userDetails?.priorityType?.lowercase()
                ?: SessionManager.currentUser?.priorityType?.lowercase() ?: ""
            return (SessionManager.userDetails?.isPrincipal == true ||
                role == "principal" || staffRole == "principal" || priority == "p1" || priority == "p6" ||
                !SessionManager.userDetails?.principalSchools.isNullOrEmpty()) &&
                selectedType != "staff"
        }

    private val isAuthorizedCaller: Boolean
        get() = isPrincipalUser

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStaffBiometricAttendanceBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupToolbar()
        setupReportRecyclerView()
        setupListeners()
        startLiveClock()
        checkLocationPermissionsAndStartUpdates()
        loadAttendanceData()
    }

    override fun onResume() {
        super.onResume()
        loadAttendanceData()
    }

    override fun onDestroy() {
        super.onDestroy()
        timeHandler.removeCallbacks(timeRunnable)
        stopLocationUpdates()
    }

    private fun setupToolbar() {
        StatusBarUtils.initStatusBar(this, binding.appBarLayout, lightStatusBar = false)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val statusBarInsets = insets.getInsets(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val navInsets = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.appBarLayout.updatePadding(top = statusBarInsets.top)
            binding.root.updatePadding(bottom = navInsets.bottom)
            insets
        }

        val schoolName = SessionManager.userDetails?.staffDetails?.firstOrNull()?.schoolName
            ?: SessionManager.userDetails?.principalSchools?.firstOrNull()?.schoolName
            ?: "School Campus"
        binding.tvSchoolNameHeader.text = schoolName

        val staffName = SessionManager.userDetails?.staffDetails?.firstOrNull()?.name
            ?: SessionManager.currentUser?.mobileNumber ?: "Staff"
        val staffRole = SessionManager.userDetails?.staffDetails?.firstOrNull()?.roleName
            ?: SessionManager.userDetails?.staffDetails?.firstOrNull()?.staffType?.replaceFirstChar { it.uppercase() }
            ?: "Staff Member"
        binding.tvStaffNamePill.text = "Staff: $staffName • $staffRole"

        binding.btnBack.setOnClickListener { finish() }
        binding.btnRefresh.setOnClickListener {
            loadAttendanceData()
            Toast.makeText(this, "Refreshed attendance status", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupListeners() {
        binding.btnAddLocation.setOnClickListener {
            if (isPrincipalUser) {
                val intent = Intent(this, ManageCampusLocationsActivity::class.java)
                currentLocation?.let {
                    intent.putExtra("extra_lat", it.latitude)
                    intent.putExtra("extra_lon", it.longitude)
                }
                startActivity(intent)
            } else {
                Toast.makeText(this, "Only Principal can configure campus locations.", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnOpenManageLocations.setOnClickListener {
            val intent = Intent(this, ManageCampusLocationsActivity::class.java)
            currentLocation?.let {
                intent.putExtra("extra_lat", it.latitude)
                intent.putExtra("extra_lon", it.longitude)
            }
            startActivity(intent)
        }

        binding.layoutOutsideGeofenceNotice.setOnClickListener {
            showOutsideCampusDialog()
        }

        binding.btnPunchHero.setOnClickListener {
            if (!isInsideCampus) {
                showOutsideCampusDialog()
            } else {
                handlePunchAction()
            }
        }

        binding.btnRefreshGpsLocation.setOnClickListener {
            checkLocationPermissionsAndStartUpdates()
            updateProximityUI()
            Toast.makeText(this, "Refreshing GPS location...", Toast.LENGTH_SHORT).show()
        }

        // Top Main Tab Switcher: Mark Punch vs Attendance Report
        binding.tabLayoutMain.addOnTabSelectedListener(object : com.google.android.material.tabs.TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: com.google.android.material.tabs.TabLayout.Tab?) {
                when (tab?.position) {
                    0 -> {
                        binding.layoutPunchTab.visibility = View.VISIBLE
                        binding.layoutReportTab.visibility = View.GONE
                    }
                    1 -> {
                        binding.layoutPunchTab.visibility = View.GONE
                        binding.layoutReportTab.visibility = View.VISIBLE
                        loadPersonalReport()
                    }
                }
            }
            override fun onTabUnselected(tab: com.google.android.material.tabs.TabLayout.Tab?) {}
            override fun onTabReselected(tab: com.google.android.material.tabs.TabLayout.Tab?) {}
        })

        // Date Range Filter Pickers
        binding.btnFilterFromDate.setOnClickListener {
            showDatePicker(isFromDate = true)
        }
        binding.btnFilterToDate.setOnClickListener {
            showDatePicker(isFromDate = false)
        }
        binding.btnResetDateFilter.setOnClickListener {
            customFromDate = null
            customToDate = null
            binding.btnFilterFromDate.text = "From Date"
            binding.btnFilterToDate.text = "To Date"
            setReportFilter("month")
        }
    }

    private fun showOutsideCampusDialog() {
        if (allCampusLocations.isEmpty()) {
            val title = if (isPrincipalUser) "No Campus Geofence Configured" else "Location Not Added"
            val message = if (isPrincipalUser) {
                "No campus boundaries have been added yet. Please add a campus location to enable biometric attendance for your school."
            } else {
                "Your management location not added. Please contact your school management."
            }
            AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val nearestName = nearestCampusLocation?.displayName ?: "School Campus"
        val distFormatted = formatDistance(nearestCampusDistance)
        val limit = nearestCampusLocation?.radiusMeters?.toInt() ?: 100

        AlertDialog.Builder(this)
            .setTitle("Outside Campus Geofence")
            .setMessage("You are currently $distFormatted away from $nearestName.\n\nBiometric punch is only allowed within ${limit}m of the campus geofence. The punch button will automatically unlock when you enter the school campus.")
            .setPositiveButton("OK", null)
            .setNeutralButton("Refresh GPS") { _, _ ->
                startLocationUpdates()
            }
            .show()
    }

    private fun formatDistance(meters: Double): String {
        val m = meters.toInt()
        return when {
            m < 1000 -> "${m}m"
            m < 10_000 -> "%.1f km".format(meters / 1000.0)
            else -> "%,d km".format(m / 1000)
        }
    }

    private fun updateCallerRoleBadge() {
        val count = allCampusLocations.size
        if (isPrincipalUser) {
            binding.cardCallerRole.visibility = View.VISIBLE
            binding.cardCallerRole.setCardBackgroundColor(Color.parseColor("#F0FDF4"))
            binding.cardCallerRole.strokeColor = Color.parseColor("#BBF7D0")
            binding.ivCallerShield.setImageResource(R.drawable.ic_school)
            binding.ivCallerShield.setColorFilter(Color.parseColor("#16A34A"))
            binding.tvCallerStatusText.text = "Authorized Caller: Principal"
            binding.tvCallerRoleTag.text = "Location Manager"
            binding.btnAddLocation.visibility = View.VISIBLE
            binding.btnAddLocation.text = if (count > 0) "Manage Zones ($count)" else "Add Location"

            // Keep duplicate secondary management card hidden to save vertical space
            binding.cardPrincipalLocationManager.visibility = View.GONE
            binding.tvPrincipalZoneCount.text = "$count Active Campus Geofence Zones Configured"
        } else {
            binding.cardCallerRole.visibility = View.VISIBLE
            binding.cardCallerRole.setCardBackgroundColor(Color.parseColor("#F8FAFC"))
            binding.cardCallerRole.strokeColor = Color.parseColor("#E2E8F0")
            binding.ivCallerShield.setImageResource(R.drawable.ic_person)
            binding.ivCallerShield.setColorFilter(Color.parseColor("#64748B"))
            binding.tvCallerStatusText.text = "Staff Biometric Punch Mode"
            binding.tvCallerRoleTag.text = "Campus Geofenced"
            binding.btnAddLocation.visibility = View.GONE
            binding.cardPrincipalLocationManager.visibility = View.GONE
        }
    }

    private fun startLiveClock() {
        val dateFormat = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault())
        binding.tvTodayDate.text = dateFormat.format(Date())
        updateLiveClock()
        timeHandler.postDelayed(timeRunnable, 1000)
    }

    private fun updateLiveClock() {
        val timeFormat = SimpleDateFormat("hh:mm:ss a", Locale.getDefault())
        binding.tvCurrentLiveTime.text = timeFormat.format(Date())
    }

    private fun loadAttendanceData() {
        lifecycleScope.launch {
            try {
                // 1. Fetch today's status
                val res = withContext(Dispatchers.IO) {
                    ApiClient.api.getBiometricTodayStatus()
                }
                if (res.isSuccessful && res.body()?.status == true) {
                    val statusList = res.body()?.data
                    todayStatus = statusList?.firstOrNull()
                    bindTodayStatus(todayStatus)
                }

                // 2. Fetch all configured campus locations
                val locRes = withContext(Dispatchers.IO) {
                    ApiClient.api.getBiometricLocations()
                }
                if (locRes.isSuccessful && locRes.body()?.status == true) {
                    allCampusLocations = locRes.body()?.data ?: emptyList()
                    activeLocation = allCampusLocations.firstOrNull { it.isActive }
                    bindLocationUI(activeLocation)
                }
            } catch (e: Exception) {
                // Ignore network glitch on background poll
            }
            updateCallerRoleBadge()
            updateProximityUI()
            loadPersonalReport()
        }
    }

    private fun bindTodayStatus(status: BiometricTodayStatus?) {
        updateCallerRoleBadge()

        if (status != null) {
            binding.tvFirstPunchTime.text = status.punchInTimeFormatted ?: "--:--"
            binding.tvLastPunchTime.text = status.punchOutTimeFormatted ?: "--:--"
            binding.tvTotalWorkingHours.text = status.workDurationFormatted ?: status.workingHours ?: "0h 00m"
            val shiftTimingStr = status.shiftTiming ?: "08:30 AM - 04:30 PM"
            val shiftHoursStr = status.shiftHours ?: "8h 00m"
            binding.tvShiftHours.text = " ()"

            val locs = status.campusLocations
            if (!locs.isNullOrEmpty()) {
                allCampusLocations = locs
                activeLocation = locs.firstOrNull { it.isActive }
                bindLocationUI(activeLocation)
            }

            updatePunchButtonUI()
        }
    }

    private fun updatePunchButtonUI() {
        val status = todayStatus

        if (!isInsideCampus) {
            // Locked because user is outside geofence
            binding.btnPunchHero.isEnabled = true // allow click to show educational dialog
            binding.btnPunchHero.alpha = 0.5f
            binding.btnPunchHero.setCardBackgroundColor(Color.parseColor("#94A3B8"))
            binding.btnPunchHero.strokeColor = Color.parseColor("#CBD5E1")
            binding.tvPunchActionLabel.text = "PUNCH LOCKED"
            binding.tvPunchSubLabel.text = "Outside Campus"

            val nearestName = nearestCampusLocation?.displayName ?: "School Campus"
            val distFormatted = formatDistance(nearestCampusDistance)
            val limit = nearestCampusLocation?.radiusMeters?.toInt() ?: 100
            binding.tvPunchHint.text = "Outside range. You are $distFormatted away from $nearestName. Punch unlocks within ${limit}m."
            return
        }

        // Inside geofence: enabled!
        binding.btnPunchHero.isEnabled = true
        binding.btnPunchHero.alpha = 1.0f
        binding.btnPunchHero.setCardBackgroundColor(Color.parseColor("#059669"))
        binding.btnPunchHero.strokeColor = Color.parseColor("#A7F3D0")
        binding.tvPunchActionLabel.text = "PUNCH"

        val punchIn = status?.punchInTimeFormatted
        val punchOut = status?.punchOutTimeFormatted

        if (!punchIn.isNullOrBlank() && punchIn != "--:--" && !punchOut.isNullOrBlank() && punchOut != "--:--") {
            binding.tvPunchSubLabel.text = "1st: $punchIn • Last: $punchOut • Tap to update"
            binding.tvPunchHint.text = "1st Punch: $punchIn • Last Punch: $punchOut • Tap to record new punch"
        } else if (!punchIn.isNullOrBlank() && punchIn != "--:--") {
            binding.tvPunchSubLabel.text = "1st: $punchIn (IN) • Tap to record OUT"
            binding.tvPunchHint.text = "1st Punch recorded at $punchIn. Tap above to record OUT punch"
        } else {
            binding.tvPunchSubLabel.text = "First punch will be recorded as IN"
            binding.tvPunchHint.text = "Tap above to record your biometric attendance punch"
        }
        binding.tvGeofencePolicyStatus.text = "Campus Verified"
    }

    private fun bindLocationUI(loc: GeofenceLocationItem?) {
        val count = allCampusLocations.size
        if (loc != null) {
            val countSuffix = if (count > 1) " (1 of $count Zones)" else ""
            binding.tvLocationName.text = "${loc.displayName}$countSuffix"
            binding.tvLocationAddress.text = loc.address ?: "Campus Boundary"
            binding.tvLocationCoords.text = "Lat: %.4f° • Lon: %.4f° • Radius: %.0fm".format(
                loc.latitude, loc.longitude, loc.radiusMeters
            )
        } else {
            if (isPrincipalUser) {
                binding.tvLocationName.text = "No Geofence Configured"
                binding.tvLocationAddress.text = "Tap 'Manage Locations' above to configure campus coordinates."
                binding.tvLocationCoords.text = "Radius: 100m default"
            } else {
                binding.tvLocationName.text = "Location Not Added"
                binding.tvLocationAddress.text = "Your management location not added. Please contact your school management."
                binding.tvLocationCoords.text = "Contact school administration"
            }
        }
    }

    private fun checkLocationPermissionsAndStartUpdates() {
        val finePerm = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarsePerm = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)

        if (finePerm == PackageManager.PERMISSION_GRANTED || coarsePerm == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates()
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                1001
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        try {
            locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            val gpsEnabled = locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
            val networkEnabled = locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true

            val listener = LocationListener { loc ->
                currentLocation = loc
                updateProximityUI()
            }

            if (gpsEnabled) {
                locationManager?.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3000L, 5f, listener)
                val lastGps = locationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                if (lastGps != null) currentLocation = lastGps
            }
            if (networkEnabled) {
                locationManager?.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 5f, listener)
                val lastNet = locationManager?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                if (currentLocation == null && lastNet != null) currentLocation = lastNet
            }
            updateProximityUI()
        } catch (_: Exception) {}
    }

    private fun stopLocationUpdates() {
        // Automatically released by OS when activity closes
    }

    private fun updateProximityUI() {
        val cur = currentLocation
        val locations = allCampusLocations

        if (locations.isEmpty()) {
            isInsideCampus = false
            binding.layoutPunchButtonContainer.visibility = View.GONE
            binding.layoutOutsideGeofenceNotice.visibility = View.VISIBLE

            if (isPrincipalUser) {
                binding.tvOutsideNoticeTitle.text = "No Campus Geofence Configured"
                binding.tvOutsideDistanceDetail.text = "No campus boundaries have been added by School Management yet. The Punch button is hidden until a campus zone is added."
                binding.tvOutsideGuidanceMessage.text = "Tap 'Manage Locations' above to add your school coordinates."
                binding.btnOpenManageLocations.visibility = View.GONE
            } else {
                binding.tvOutsideNoticeTitle.text = "Location Not Added"
                binding.tvOutsideDistanceDetail.text = "Your management location not added. Please contact your school management."
                binding.tvOutsideGuidanceMessage.text = "Your school management has not added campus geofence locations yet. Please contact your school management."
                binding.btnOpenManageLocations.visibility = View.GONE
            }

            binding.layoutProximityBadge.setBackgroundResource(R.drawable.bg_card_rounded)
            binding.layoutProximityBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#F1F5F9"))
            binding.ivProximityIcon.setImageResource(R.drawable.ic_location)
            binding.ivProximityIcon.setColorFilter(Color.parseColor("#64748B"))
            binding.tvProximityStatus.text = if (isPrincipalUser) "Campus coordinates not set" else "Location not added"
            binding.tvProximityStatus.setTextColor(Color.parseColor("#64748B"))
            binding.tvDistanceMeters.text = "--"
            binding.tvDistanceMeters.setTextColor(Color.parseColor("#64748B"))
            binding.tvPunchHint.text = if (isPrincipalUser) "Campus coordinates not set" else "Your management location not added. Please contact your school management."
            return
        }

        if (cur == null) {
            isInsideCampus = false
            binding.layoutPunchButtonContainer.visibility = View.GONE
            binding.layoutOutsideGeofenceNotice.visibility = View.VISIBLE
            binding.tvOutsideNoticeTitle.text = "Acquiring GPS Position..."
            binding.tvOutsideDistanceDetail.text = "Searching for GPS satellites. Please ensure Location services are turned on."
            binding.tvOutsideGuidanceMessage.text = "The Punch button will automatically appear once your GPS coordinates are locked and verified within the campus boundary."

            binding.layoutProximityBadge.setBackgroundResource(R.drawable.bg_card_rounded)
            binding.layoutProximityBadge.backgroundTintList = ColorStateList.valueOf(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#EFF6FF"))
            binding.ivProximityIcon.setImageResource(R.drawable.ic_location)
            binding.ivProximityIcon.setColorFilter(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#1D4ED8"))
            binding.tvProximityStatus.text = "Detecting GPS coordinates..."
            binding.tvProximityStatus.setTextColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#1D4ED8"))
            binding.tvDistanceMeters.text = "Locating..."
            binding.tvDistanceMeters.setTextColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#2563EB"))
            binding.tvPunchHint.text = "Locating GPS..."
            return
        }

        // Check against ALL configured campus locations
        var foundInside: GeofenceLocationItem? = null
        var foundInsideDistance = 0.0

        var closestDist = Double.MAX_VALUE
        var closestLoc: GeofenceLocationItem? = null

        for (loc in locations) {
            val dist = calculateDistance(cur.latitude, cur.longitude, loc.latitude, loc.longitude)
            if (dist < closestDist) {
                closestDist = dist
                closestLoc = loc
            }
            if (dist <= loc.radiusMeters) {
                foundInside = loc
                foundInsideDistance = dist
                break
            }
        }

        nearestCampusDistance = closestDist
        nearestCampusLocation = closestLoc

        if (foundInside != null) {
            // USER IS INSIDE GEOFENCE: SHOW PUNCH BUTTON, HIDE OUTSIDE WARNING
            isInsideCampus = true
            activeLocation = foundInside

            binding.layoutPunchButtonContainer.visibility = View.VISIBLE
            binding.layoutOutsideGeofenceNotice.visibility = View.GONE

            val distFormatted = formatDistance(foundInsideDistance)
            binding.layoutProximityBadge.setBackgroundResource(R.drawable.bg_card_rounded)
            binding.layoutProximityBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#F0FDF4"))
            binding.ivProximityIcon.setImageResource(R.drawable.ic_check_circle)
            binding.ivProximityIcon.setColorFilter(Color.parseColor("#16A34A"))
            binding.tvProximityStatus.text = "Inside ${foundInside.displayName}"
            binding.tvProximityStatus.setTextColor(Color.parseColor("#15803D"))
            binding.tvDistanceMeters.text = "$distFormatted (Within %.0fm)".format(foundInside.radiusMeters)
            binding.tvDistanceMeters.setTextColor(Color.parseColor("#16A34A"))

            updatePunchButtonUI()
        } else {
            // USER IS OUTSIDE ALL GEOFENCES: HIDE PUNCH BUTTON, SHOW OUTSIDE WARNING
            isInsideCampus = false

            binding.layoutPunchButtonContainer.visibility = View.GONE
            binding.layoutOutsideGeofenceNotice.visibility = View.VISIBLE

            val limit = closestLoc?.radiusMeters?.toInt() ?: 100
            val closestName = closestLoc?.displayName ?: "Campus"
            val distFormatted = formatDistance(closestDist)

            binding.tvOutsideNoticeTitle.text = "Outside Campus Boundary"
            binding.tvOutsideDistanceDetail.text = "You are currently $distFormatted away from '$closestName'. Maximum allowed punch radius is ${limit}m."
            binding.tvOutsideGuidanceMessage.text = "The Punch button will automatically appear on this screen once you arrive at the school campus and your device is within ${limit}m of '$closestName'."

            binding.layoutProximityBadge.setBackgroundResource(R.drawable.bg_card_rounded)
            binding.layoutProximityBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#FEF2F2"))
            binding.ivProximityIcon.setImageResource(R.drawable.ic_warning)
            binding.ivProximityIcon.setColorFilter(Color.parseColor("#DC2626"))
            binding.tvProximityStatus.text = "Outside Campus Geofence"
            binding.tvProximityStatus.setTextColor(Color.parseColor("#B91C1C"))
            binding.tvDistanceMeters.text = "$distFormatted (Limit: ${limit}m)"
            binding.tvDistanceMeters.setTextColor(Color.parseColor("#DC2626"))
            binding.tvPunchHint.text = "Outside geofence ($distFormatted away from $closestName)"
        }
    }

    private fun handlePunchAction() {
        if (!isInsideCampus) {
            showOutsideCampusDialog()
            return
        }
        binding.btnPunchHero.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)

        val cur = currentLocation
        val lat = cur?.latitude ?: activeLocation?.latitude ?: 13.0827
        val lon = cur?.longitude ?: activeLocation?.longitude ?: 80.2707

        val mfg = Build.MANUFACTURER.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
        val deviceInfo = "$mfg ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"
        val deviceId = android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: SessionManager.secureId

        val progress = AlertDialog.Builder(this)
            .setMessage("Recording biometric punch...")
            .setCancelable(false)
            .show()

        lifecycleScope.launch {
            try {
                val req = PunchBiometricRequest(
                    punchType = "PUNCH",
                    latitude = lat,
                    longitude = lon,
                    address = activeLocation?.address ?: "Campus Boundary",
                    deviceInfo = deviceInfo,
                    deviceId = deviceId,
                    deviceIdCamel = deviceId,
                    secureId = deviceId
                )
                val res = withContext(Dispatchers.IO) {
                    ApiClient.api.punchBiometricAttendance(req)
                }
                progress.dismiss()

                if (res.isSuccessful && res.body()?.status == true) {
                    val punchResult = res.body()?.data?.firstOrNull()
                    val punchTime = punchResult?.punchTimeFormatted ?: SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                    val msg = punchResult?.message ?: "Biometric punch recorded successfully at $punchTime!"

                    AlertDialog.Builder(this@StaffBiometricAttendanceActivity)
                        .setTitle("Punch Recorded Successfully")
                        .setMessage(msg)
                        .setPositiveButton("OK") { _, _ ->
                            loadAttendanceData()
                        }
                        .show()
                } else {
                    val rawErr = res.errorBody()?.string() ?: "Could not record punch. Please try again."
                    var displayMsg = rawErr
                    try {
                        val json = org.json.JSONObject(rawErr)
                        if (json.has("message")) {
                            displayMsg = json.getString("message")
                        }
                    } catch (_: Exception) {}

                    val isDeviceRestriction = displayMsg.contains("Device Restriction", ignoreCase = true) || displayMsg.contains("proxy", ignoreCase = true) || res.code() == 403
                    val title = if (isDeviceRestriction) "Device Restriction" else "Punch Failed"

                    AlertDialog.Builder(this@StaffBiometricAttendanceActivity)
                        .setTitle(title)
                        .setMessage(displayMsg)
                        .setPositiveButton("OK", null)
                        .show()
                }
            } catch (e: Exception) {
                progress.dismiss()
                AlertDialog.Builder(this@StaffBiometricAttendanceActivity)
                    .setTitle("Network Error")
                    .setMessage(e.localizedMessage ?: "Could not connect to server.")
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }

    private fun showManageLocationsSheet() {
        val dialog = BottomSheetDialog(this)
        val b = BottomSheetManageLocationsBinding.inflate(layoutInflater)
        dialog.setContentView(b.root)

        val locAdapter = LocationRowAdapter(onDelete = { loc ->
            AlertDialog.Builder(this)
                .setTitle("Delete Location")
                .setMessage("Are you sure you want to delete '${loc.displayName}'?")
                .setPositiveButton("Delete") { _, _ ->
                    deleteLocation(loc.id ?: "", dialog)
                }
                .setNegativeButton("Cancel", null)
                .show()
        })

        b.rvCampusLocations.layoutManager = LinearLayoutManager(this)
        b.rvCampusLocations.adapter = locAdapter

        fun refreshLocs() {
            lifecycleScope.launch {
                try {
                    val res = withContext(Dispatchers.IO) { ApiClient.api.getBiometricLocations() }
                    if (res.isSuccessful && res.body()?.status == true) {
                        val locs = res.body()?.data ?: emptyList()
                        allCampusLocations = locs
                        b.tvLocationCountSubtitle.text = "${locs.size} Active Campus Geofence Zones"
                        b.tvEmptyLocations.visibility = if (locs.isEmpty()) View.VISIBLE else View.GONE
                        locAdapter.setItems(locs)
                        updateProximityUI()
                    }
                } catch (_: Exception) {}
            }
        }

        b.btnAddNewLocation.setOnClickListener {
            dialog.dismiss()
            showAddLocationBottomSheet()
        }

        refreshLocs()
        dialog.show()
    }

    private fun deleteLocation(locId: String, parentDialog: BottomSheetDialog) {
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.api.deleteBiometricLocation(mapOf("id" to locId))
                }
                if (res.isSuccessful) {
                    Toast.makeText(this@StaffBiometricAttendanceActivity, "Location deleted successfully", Toast.LENGTH_SHORT).show()
                    parentDialog.dismiss()
                    loadAttendanceData()
                } else {
                    Toast.makeText(this@StaffBiometricAttendanceActivity, "Failed to delete location", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@StaffBiometricAttendanceActivity, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showAddLocationBottomSheet() {
        val sheetBinding = BottomSheetAddGeofenceLocationBinding.inflate(layoutInflater)
        val dialog = BottomSheetDialog(this)
        dialog.setContentView(sheetBinding.root)

        if (currentLocation != null) {
            sheetBinding.etLatitude.setText(currentLocation?.latitude.toString())
            sheetBinding.etLongitude.setText(currentLocation?.longitude.toString())
        }

        sheetBinding.btnDetectGps.setOnClickListener {
            val loc = currentLocation
            if (loc != null) {
                sheetBinding.etLatitude.setText(loc.latitude.toString())
                sheetBinding.etLongitude.setText(loc.longitude.toString())
                Toast.makeText(this, "Detected GPS: %.4f, %.4f".format(loc.latitude, loc.longitude), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Detecting GPS coordinates, please wait...", Toast.LENGTH_SHORT).show()
                startLocationUpdates()
            }
        }

        sheetBinding.btnSaveLocation.setOnClickListener {
            val name = sheetBinding.etLocationName.text?.toString()?.trim() ?: "Main Campus"
            val addr = sheetBinding.etAddress.text?.toString()?.trim()
            val latStr = sheetBinding.etLatitude.text?.toString()?.trim()
            val lonStr = sheetBinding.etLongitude.text?.toString()?.trim()

            val lat = latStr?.toDoubleOrNull()
            val lon = lonStr?.toDoubleOrNull()

            if (lat == null || lon == null) {
                Toast.makeText(this, "Please enter valid Latitude and Longitude coordinates.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val radius = when {
                sheetBinding.rbRadius50.isChecked -> 50.0
                sheetBinding.rbRadius100.isChecked -> 100.0
                sheetBinding.rbRadius200.isChecked -> 200.0
                sheetBinding.rbRadius500.isChecked -> 500.0
                else -> 100.0
            }

            val progress = AlertDialog.Builder(this)
                .setMessage("Configuring campus geofence location...")
                .setCancelable(false)
                .show()

            lifecycleScope.launch {
                try {
                    val req = SetBiometricLocationRequest(
                        locationName = name,
                        address = addr,
                        latitude = lat,
                        longitude = lon,
                        radiusMeters = radius,
                        isActive = true
                    )
                    val res = withContext(Dispatchers.IO) {
                        ApiClient.api.setBiometricLocation(req)
                    }
                    progress.dismiss()

                    if (res.isSuccessful && res.body()?.status == true) {
                        dialog.dismiss()
                        Toast.makeText(this@StaffBiometricAttendanceActivity, "Campus location saved successfully!", Toast.LENGTH_LONG).show()
                        loadAttendanceData()
                    } else {
                        val err = res.errorBody()?.string() ?: "Failed to save location."
                        Toast.makeText(this@StaffBiometricAttendanceActivity, err, Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    progress.dismiss()
                    Toast.makeText(this@StaffBiometricAttendanceActivity, "Error saving location: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        dialog.show()
    }

    // MARK: - Personal Staff Attendance Report Logic
    private fun setupReportRecyclerView() {
        personalReportAdapter = PersonalReportAdapter()
        binding.rvStaffAttendanceReport.layoutManager = LinearLayoutManager(this)
        binding.rvStaffAttendanceReport.adapter = personalReportAdapter

        binding.tabReportMonth.setOnClickListener { setReportFilter("month") }
        binding.tabReportWeek.setOnClickListener { setReportFilter("week") }
        binding.tabReportToday.setOnClickListener { setReportFilter("today") }
        binding.tabReportAll.setOnClickListener { setReportFilter("all") }
    }

    private fun setReportFilter(filter: String) {
        currentReportFilter = filter

        val selectedBg = R.drawable.bg_tab_selected
        val unselectedColor = Color.parseColor("#64748B")
        val selectedColor = com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(ContextCompat.getColor(this, R.color.primary))

        val tabs = listOf(
            Triple(binding.tabReportMonth, "month", "This Month"),
            Triple(binding.tabReportWeek, "week", "This Week"),
            Triple(binding.tabReportToday, "today", "Today"),
            Triple(binding.tabReportAll, "all", "All")
        )

        for ((tabView, key, _) in tabs) {
            if (key == filter) {
                tabView.setBackgroundResource(selectedBg)
                tabView.setTextColor(selectedColor)
                tabView.setTypeface(null, android.graphics.Typeface.BOLD)
            } else {
                tabView.background = null
                tabView.setTextColor(unselectedColor)
                tabView.setTypeface(null, android.graphics.Typeface.NORMAL)
            }
        }

        applyReportFilter()
    }

    private fun loadPersonalReport() {
        val staffId = SessionManager.userDetails?.staffDetails?.firstOrNull()?.staffId
            ?: SessionManager.currentUser?.id

        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.api.getStaffAttendanceHistory(staffId = staffId)
                }
                if (res.isSuccessful) {
                    val reportResp = res.body()
                    val fetchedItems = reportResp?.items ?: emptyList()
                    allReportItems = fetchedItems
                    applyReportFilter()
                }
            } catch (_: Exception) {
                // Silently retain current data on minor network blip
            }
        }
    }

    private fun showDatePicker(isFromDate: Boolean) {
        val cal = Calendar.getInstance()
        val d = android.app.DatePickerDialog(this, { _, year, month, dayOfMonth ->
            val selected = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, dayOfMonth)
                if (isFromDate) {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                } else {
                    set(Calendar.HOUR_OF_DAY, 23)
                    set(Calendar.MINUTE, 59)
                    set(Calendar.SECOND, 59)
                    set(Calendar.MILLISECOND, 999)
                }
            }
            val displayFmt = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            if (isFromDate) {
                customFromDate = selected.time
                binding.btnFilterFromDate.text = "From: ${displayFmt.format(selected.time)}"
            } else {
                customToDate = selected.time
                binding.btnFilterToDate.text = "To: ${displayFmt.format(selected.time)}"
            }
            applyReportFilter()
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
        d.show()
    }

    private fun applyReportFilter() {
        val now = Date()
        val calNow = java.util.Calendar.getInstance().apply { time = now }
        val currentYear = calNow.get(java.util.Calendar.YEAR)
        val currentMonth = calNow.get(java.util.Calendar.MONTH)
        val currentDay = calNow.get(java.util.Calendar.DAY_OF_YEAR)

        val filtered = allReportItems.filter { item ->
            val d = parseItemDate(item.date) ?: return@filter (customFromDate == null && customToDate == null && currentReportFilter == "all")

            if (customFromDate != null || customToDate != null) {
                val afterFrom = customFromDate?.let { d.time >= it.time } ?: true
                val beforeTo = customToDate?.let { d.time <= it.time } ?: true
                return@filter afterFrom && beforeTo
            }

            val itemCal = java.util.Calendar.getInstance().apply { time = d }
            val itemYear = itemCal.get(java.util.Calendar.YEAR)
            val itemMonth = itemCal.get(java.util.Calendar.MONTH)
            val itemDay = itemCal.get(java.util.Calendar.DAY_OF_YEAR)

            when (currentReportFilter) {
                "today" -> itemYear == currentYear && itemDay == currentDay
                "week" -> {
                    val diffMillis = now.time - d.time
                    val diffDays = diffMillis / (24 * 60 * 60 * 1000L)
                    diffDays in 0..7
                }
                "month" -> itemYear == currentYear && itemMonth == currentMonth
                "all" -> true
                else -> true
            }
        }

        personalReportAdapter.setItems(filtered)

        // Calculate KPI summary badges
        var presentCount = 0
        var lateCount = 0
        var totalMinutesSum = 0

        for (item in filtered) {
            val st = (item.status ?: "").uppercase()
            if (st.contains("PRESENT") || st.contains("LATE") || st.contains("HALF") || !item.inTime.contains("--")) {
                presentCount++
            }
            if (st.contains("LATE") || item.isLate) {
                lateCount++
            }
            totalMinutesSum += parseDurationMinutes(item.hoursText)
        }

        binding.tvReportPresentCount.text = "$presentCount"
        binding.tvReportLateCount.text = "$lateCount"
        val hours = totalMinutesSum / 60
        val mins = totalMinutesSum % 60
        binding.tvReportTotalHours.text = "${hours}h ${String.format(Locale.US, "%02d", mins)}m"

        binding.tvEmptyReport.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        binding.rvStaffAttendanceReport.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun showAttendanceDetailBottomSheet(item: StaffPersonalAttendanceHistoryItem) {
        val sheetDialog = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val sheetBinding = com.schoolx.schoolxmessenger.databinding.DialogBottomSheetAttendanceDetailBinding.inflate(layoutInflater)
        sheetDialog.setContentView(sheetBinding.root)

        sheetBinding.tvSheetDate.text = item.displayDate
        val st = (item.status ?: "PRESENT").uppercase()
        sheetBinding.tvSheetStatusBadge.text = st

        when {
            st.contains("LATE") -> {
                sheetBinding.tvSheetStatusBadge.setBackgroundColor(Color.parseColor("#FEF3C7"))
                sheetBinding.tvSheetStatusBadge.setTextColor(Color.parseColor("#B45309"))
            }
            st.contains("ABSENT") -> {
                sheetBinding.tvSheetStatusBadge.setBackgroundColor(Color.parseColor("#FEE2E2"))
                sheetBinding.tvSheetStatusBadge.setTextColor(Color.parseColor("#DC2626"))
            }
            st.contains("HALF") -> {
                sheetBinding.tvSheetStatusBadge.setBackgroundColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#EFF6FF"))
                sheetBinding.tvSheetStatusBadge.setTextColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#2563EB"))
            }
            else -> {
                sheetBinding.tvSheetStatusBadge.setBackgroundColor(Color.parseColor("#DEF7EC"))
                sheetBinding.tvSheetStatusBadge.setTextColor(Color.parseColor("#03543F"))
            }
        }

        sheetBinding.tvSheetDeviceInfo.text = item.deviceName
        sheetBinding.tvSheetWorkingHours.text = item.hoursText
        sheetBinding.tvSheetShiftHours.text = item.shiftHours ?: "8h 00m"

        sheetBinding.tvSheetPunchInTime.text = item.inTime
        sheetBinding.tvSheetPunchInLocation.text = "📍 ${item.locationName ?: item.punchInLocationName ?: "Main Campus"}"

        sheetBinding.tvSheetPunchOutTime.text = item.outTime
        sheetBinding.tvSheetPunchOutLocation.text = "📍 ${item.locationName ?: "Main Campus"}"

        // Populate Punch Timeline (Every punch recorded on this date)
        val logs = item.punchLogs
        sheetBinding.tvSheetLogsHeader.visibility = View.VISIBLE
        sheetBinding.layoutSheetPunchLogsList.removeAllViews()

        if (!logs.isNullOrEmpty()) {
            for ((index, log) in logs.withIndex()) {
                val rowView = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(24, 16, 24, 16)
                    setBackgroundColor(Color.parseColor("#FFFFFF"))
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(0, 0, 0, 10) }
                    layoutParams = lp
                }

                var punchType = (log.punchType ?: "").uppercase()
                if (punchType.isEmpty() || punchType == "PUNCH") {
                    punchType = if (index == 0) "IN" else if (index == logs.size - 1) "OUT" else "PUNCH"
                }

                val tvTitle = TextView(this).apply {
                    text = "#${index + 1} [$punchType]  ${log.punchTimeFormatted ?: "--:--"} • ${log.locationName ?: "Campus Boundary"}"
                    textSize = 13f
                    setTextColor(Color.parseColor("#0F172A"))
                    setTypeface(null, android.graphics.Typeface.BOLD)
                }

                val tvDev = TextView(this).apply {
                    text = "Device: ${log.deviceInfo ?: item.deviceName}"
                    textSize = 11f
                    setTextColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#1E40AF"))
                }

                rowView.addView(tvTitle)
                rowView.addView(tvDev)
                sheetBinding.layoutSheetPunchLogsList.addView(rowView)
            }
        } else {
            // Standalone single or double punches fallback
            val rowView1 = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(24, 16, 24, 16)
                setBackgroundColor(Color.parseColor("#FFFFFF"))
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 10) }
                layoutParams = lp
            }
            val tv1 = TextView(this).apply {
                text = "#1 [IN]  ${item.inTime} • ${item.locationName ?: item.punchInLocationName ?: "Campus Boundary"}"
                textSize = 13f
                setTextColor(Color.parseColor("#0F172A"))
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            val tvDev1 = TextView(this).apply {
                text = "Device: ${item.deviceName}"
                textSize = 11f
                setTextColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#1E40AF"))
            }
            rowView1.addView(tv1)
            rowView1.addView(tvDev1)
            sheetBinding.layoutSheetPunchLogsList.addView(rowView1)

            if (item.outTime != "--:--" && item.outTime != item.inTime) {
                val rowView2 = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(24, 16, 24, 16)
                    setBackgroundColor(Color.parseColor("#FFFFFF"))
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(0, 0, 0, 10) }
                    layoutParams = lp
                }
                val tv2 = TextView(this).apply {
                    text = "#2 [OUT]  ${item.outTime} • ${item.locationName ?: "Campus Boundary"}"
                    textSize = 13f
                    setTextColor(Color.parseColor("#0F172A"))
                    setTypeface(null, android.graphics.Typeface.BOLD)
                }
                val tvDev2 = TextView(this).apply {
                    text = "Device: ${item.deviceName}"
                    textSize = 11f
                    setTextColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#1E40AF"))
                }
                rowView2.addView(tv2)
                rowView2.addView(tvDev2)
                sheetBinding.layoutSheetPunchLogsList.addView(rowView2)
            }
        }

        sheetBinding.btnSheetClose.setOnClickListener { sheetDialog.dismiss() }
        sheetDialog.show()
    }

    private fun parseItemDate(dateStr: String?): Date? {
        if (dateStr.isNullOrBlank()) return null
        val formats = listOf(
            SimpleDateFormat("dd-MM-yyyy", Locale.US),
            SimpleDateFormat("yyyy-MM-dd", Locale.US),
            SimpleDateFormat("dd MMM yyyy", Locale.US),
            SimpleDateFormat("dd/MM/yyyy", Locale.US)
        )
        for (f in formats) {
            try {
                val d = f.parse(dateStr.trim())
                if (d != null) return d
            } catch (_: Exception) {}
        }
        return null
    }

    private fun parseDurationMinutes(str: String?): Int {
        if (str.isNullOrBlank()) return 0
        var minutes = 0
        val hMatch = Regex("""(\d+)\s*h""", RegexOption.IGNORE_CASE).find(str)
        if (hMatch != null) {
            minutes += (hMatch.groupValues[1].toIntOrNull() ?: 0) * 60
        }
        val mMatch = Regex("""(\d+)\s*m""", RegexOption.IGNORE_CASE).find(str)
        if (mMatch != null) {
            minutes += mMatch.groupValues[1].toIntOrNull() ?: 0
        }
        if (minutes == 0) {
            val plainNum = str.replace(Regex("[^0-9]"), "").toIntOrNull()
            if (plainNum != null && plainNum < 1000) {
                minutes = plainNum
            }
        }
        return minutes
    }

    private inner class PersonalReportAdapter :
        RecyclerView.Adapter<PersonalReportAdapter.VH>() {
        private var items = listOf<StaffPersonalAttendanceHistoryItem>()

        fun setItems(newItems: List<StaffPersonalAttendanceHistoryItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemStaffPersonalAttendanceRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.b.tvRowDate.text = item.displayDate

            val st = (item.status ?: "PRESENT").uppercase()
            holder.b.tvRowStatusBadge.text = st
            when {
                st.contains("LATE") -> {
                    holder.b.tvRowStatusBadge.setBackgroundColor(Color.parseColor("#FEF3C7"))
                    holder.b.tvRowStatusBadge.setTextColor(Color.parseColor("#B45309"))
                }
                st.contains("ABSENT") -> {
                    holder.b.tvRowStatusBadge.setBackgroundColor(Color.parseColor("#FEE2E2"))
                    holder.b.tvRowStatusBadge.setTextColor(Color.parseColor("#DC2626"))
                }
                st.contains("HALF") -> {
                    holder.b.tvRowStatusBadge.setBackgroundColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#EFF6FF"))
                    holder.b.tvRowStatusBadge.setTextColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#2563EB"))
                }
                else -> {
                    holder.b.tvRowStatusBadge.setBackgroundColor(Color.parseColor("#DEF7EC"))
                    holder.b.tvRowStatusBadge.setTextColor(Color.parseColor("#03543F"))
                }
            }

            holder.b.tvRowTimings.text = "In: ${item.inTime} • Out: ${item.outTime}"
            holder.b.tvRowHours.text = item.hoursText
            holder.b.tvRowLocation.text = "📍 ${item.locationName ?: "Campus Boundary"}"
            holder.b.tvRowDevice.text = item.deviceName

            holder.itemView.setOnClickListener {
                showAttendanceDetailBottomSheet(item)
            }
        }

        override fun getItemCount(): Int = items.size

        inner class VH(val b: ItemStaffPersonalAttendanceRowBinding) : RecyclerView.ViewHolder(b.root)
    }

    private fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0 // Earth radius in meters
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    private inner class LocationRowAdapter(val onDelete: (GeofenceLocationItem) -> Unit) :
        RecyclerView.Adapter<LocationRowAdapter.VH>() {
        private var items = listOf<GeofenceLocationItem>()

        fun setItems(newItems: List<GeofenceLocationItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemGeofenceLocationRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.b.tvLocName.text = item.displayName
            holder.b.tvLocAddress.text = item.address ?: "Campus Boundary"
            holder.b.tvLocMeta.text = "Lat: %.4f • Lon: %.4f • Radius: %.0fm".format(item.latitude, item.longitude, item.radiusMeters)
            holder.b.btnDeleteLoc.setOnClickListener { onDelete(item) }
        }

        override fun getItemCount(): Int = items.size

        inner class VH(val b: ItemGeofenceLocationRowBinding) : RecyclerView.ViewHolder(b.root)
    }
}

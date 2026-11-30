package com.schoolx.schoolxmessenger.feature.schoolside.attendance

import android.app.DatePickerDialog
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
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

class PrincipalStaffAttendanceActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPrincipalStaffAttendanceBinding
    private val calendar = Calendar.getInstance()
    private val apiDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val displayDateFormat = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault())

    private var allStaffPunches: List<StaffPunchReportItem> = emptyList()
    private var filteredStaffPunches: List<StaffPunchReportItem> = emptyList()
    private var currentFilterStatus: String = "all" // all, present, late, absent

    private lateinit var adapter: StaffAttdAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPrincipalStaffAttendanceBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupToolbar()
        setupRecyclerView()
        setupFilters()
        loadAttendanceReport()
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

        binding.tvDateSubtitle.text = "Date: ${displayDateFormat.format(calendar.time)}"
        binding.btnBack.setOnClickListener { finish() }

        binding.btnPickDate.setOnClickListener {
            val y = calendar.get(Calendar.YEAR)
            val m = calendar.get(Calendar.MONTH)
            val d = calendar.get(Calendar.DAY_OF_MONTH)

            DatePickerDialog(this, { _, year, month, day ->
                calendar.set(year, month, day)
                binding.tvDateSubtitle.text = "Date: ${displayDateFormat.format(calendar.time)}"
                loadAttendanceReport()
            }, y, m, d).show()
        }

        binding.btnManageLocationsToolbar.setOnClickListener {
            showManageLocationsSheet()
        }
    }

    private fun setupRecyclerView() {
        adapter = StaffAttdAdapter()
        binding.rvStaffAttendance.layoutManager = LinearLayoutManager(this)
        binding.rvStaffAttendance.adapter = adapter
    }

    private fun setupFilters() {
        binding.chipFilterAll.setOnClickListener { applyFilter("all") }
        binding.chipFilterPresent.setOnClickListener { applyFilter("present") }
        binding.chipFilterLate.setOnClickListener { applyFilter("late") }
        binding.chipFilterAbsent.setOnClickListener { applyFilter("absent") }

        binding.etSearchStaff.doAfterTextChanged { text ->
            val query = text?.toString()?.trim() ?: ""
            filterList(query)
        }
    }

    private fun applyFilter(status: String) {
        currentFilterStatus = status

        val chips = listOf(
            binding.chipFilterAll to "all",
            binding.chipFilterPresent to "present",
            binding.chipFilterLate to "late",
            binding.chipFilterAbsent to "absent"
        )

        for ((chip, st) in chips) {
            if (st == status) {
                chip.setBackgroundResource(R.drawable.bg_segment_selected)
                chip.setTextColor(Color.WHITE)
            } else {
                chip.setBackgroundResource(R.drawable.bg_segment_container)
                chip.setTextColor(Color.parseColor("#475569"))
            }
        }

        filterList(binding.etSearchStaff.text?.toString() ?: "")
    }

    private fun filterList(search: String) {
        var list = allStaffPunches

        if (currentFilterStatus != "all") {
            list = list.filter {
                when (currentFilterStatus) {
                    "present" -> it.status?.equals("present", ignoreCase = true) == true && !it.isLate
                    "late" -> it.isLate
                    "absent" -> it.status?.equals("absent", ignoreCase = true) == true || it.inTime == "--:--"
                    else -> true
                }
            }
        }

        if (search.isNotEmpty()) {
            val q = search.lowercase()
            list = list.filter {
                (it.displayName.lowercase().contains(q)) ||
                (it.staffIdNumber?.lowercase()?.contains(q) == true) ||
                (it.staffType?.lowercase()?.contains(q) == true)
            }
        }

        filteredStaffPunches = list
        adapter.setItems(filteredStaffPunches)

        binding.tvEmptyState.visibility = if (filteredStaffPunches.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun loadAttendanceReport() {
        binding.progressBar.visibility = View.VISIBLE
        binding.tvEmptyState.visibility = View.GONE

        val dateStr = apiDateFormat.format(calendar.time)

        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.api.getStaffDailyAttendanceReport(date = dateStr)
                }

                binding.progressBar.visibility = View.GONE

                if (res.isSuccessful && res.body()?.status == true) {
                    val reportData = res.body()?.data?.firstOrNull()
                    val summary = reportData?.summary
                    val rows = reportData?.items ?: emptyList()

                    allStaffPunches = rows

                    // Update summary tiles
                    val total = summary?.totalStaff ?: rows.size
                    val present = summary?.presentCount ?: rows.count { it.status == "present" }
                    val late = summary?.lateCount ?: rows.count { it.isLate }
                    val absent = summary?.absentCount ?: rows.count { it.status == "absent" }

                    binding.tvTotalStaffCount.text = total.toString()
                    binding.tvPresentStaffCount.text = present.toString()
                    binding.tvLateStaffCount.text = late.toString()
                    binding.tvAbsentStaffCount.text = absent.toString()

                    filterList(binding.etSearchStaff.text?.toString() ?: "")
                } else {
                    binding.tvEmptyState.visibility = View.VISIBLE
                    binding.tvEmptyState.text = "Failed to load staff attendance report."
                }
            } catch (e: Exception) {
                binding.progressBar.visibility = View.GONE
                binding.tvEmptyState.visibility = View.VISIBLE
                binding.tvEmptyState.text = "Network error: ${e.localizedMessage}"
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
                .setMessage("Are you sure you want to delete campus location '${loc.displayName}'?")
                .setPositiveButton("Delete") { _, _ ->
                    deleteLocation(loc.id ?: "", dialog)
                }
                .setNegativeButton("Cancel", null)
                .show()
        })

        b.rvCampusLocations.layoutManager = LinearLayoutManager(this)
        b.rvCampusLocations.adapter = locAdapter

        fun loadLocs() {
            lifecycleScope.launch {
                try {
                    val res = withContext(Dispatchers.IO) { ApiClient.api.getBiometricLocations() }
                    if (res.isSuccessful && res.body()?.status == true) {
                        val locs = res.body()?.data ?: emptyList()
                        b.tvLocationCountSubtitle.text = "${locs.size} Active Campus Geofence Zones"
                        b.tvEmptyLocations.visibility = if (locs.isEmpty()) View.VISIBLE else View.GONE
                        locAdapter.setItems(locs)
                    }
                } catch (_: Exception) {}
            }
        }

        b.btnAddNewLocation.setOnClickListener {
            dialog.dismiss()
            showAddLocationSheet()
        }

        loadLocs()
        dialog.show()
    }

    private fun deleteLocation(locId: String, parentDialog: BottomSheetDialog) {
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.api.deleteBiometricLocation(mapOf("id" to locId))
                }
                if (res.isSuccessful) {
                    Toast.makeText(this@PrincipalStaffAttendanceActivity, "Location deleted successfully", Toast.LENGTH_SHORT).show()
                    parentDialog.dismiss()
                    showManageLocationsSheet()
                } else {
                    Toast.makeText(this@PrincipalStaffAttendanceActivity, "Failed to delete location", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@PrincipalStaffAttendanceActivity, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showAddLocationSheet() {
        val dialog = BottomSheetDialog(this)
        val b = BottomSheetAddGeofenceLocationBinding.inflate(layoutInflater)
        dialog.setContentView(b.root)

        b.btnSaveLocation.setOnClickListener {
            val name = b.etLocationName.text?.toString()?.trim() ?: "Main Campus"
            val addr = b.etAddress.text?.toString()?.trim()
            val latStr = b.etLatitude.text?.toString()?.trim()
            val lonStr = b.etLongitude.text?.toString()?.trim()

            val lat = latStr?.toDoubleOrNull()
            val lon = lonStr?.toDoubleOrNull()

            if (lat == null || lon == null) {
                Toast.makeText(this, "Valid Latitude and Longitude required", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val radius = when {
                b.rbRadius50.isChecked -> 50.0
                b.rbRadius100.isChecked -> 100.0
                b.rbRadius200.isChecked -> 200.0
                b.rbRadius500.isChecked -> 500.0
                else -> 100.0
            }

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
                    val res = withContext(Dispatchers.IO) { ApiClient.api.setBiometricLocation(req) }
                    if (res.isSuccessful && res.body()?.status == true) {
                        Toast.makeText(this@PrincipalStaffAttendanceActivity, "Campus location added successfully!", Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                    } else {
                        Toast.makeText(this@PrincipalStaffAttendanceActivity, res.body()?.message ?: "Failed to save location", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this@PrincipalStaffAttendanceActivity, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        dialog.show()
    }

    // RecyclerView Adapter
    private inner class StaffAttdAdapter : RecyclerView.Adapter<StaffAttdAdapter.VH>() {
        private var items = listOf<StaffPunchReportItem>()

        fun setItems(newItems: List<StaffPunchReportItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemPrincipalStaffAttdRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount(): Int = items.size

        inner class VH(val b: ItemPrincipalStaffAttdRowBinding) : RecyclerView.ViewHolder(b.root) {
            fun bind(item: StaffPunchReportItem) {
                b.tvStaffName.text = item.displayName
                val idText = if (!item.staffIdNumber.isNullOrEmpty()) " • ID: ${item.staffIdNumber}" else ""
                b.tvStaffRoleAndId.text = "${item.staffType?.replaceFirstChar { it.uppercase() } ?: "Faculty"}$idText"

                b.tvFirstPunch.text = item.inTime
                b.tvLastPunch.text = item.outTime
                b.tvWorkingHours.text = item.durationText

                val loc = item.punchInLocationName ?: "Campus Geofence"
                val dev = item.deviceInfo?.let { " • $it" } ?: ""
                b.tvPunchLocationAndDevice.text = "📍 $loc$dev"

                val isPresent = item.status?.equals("present", ignoreCase = true) == true || item.inTime != "--:--"
                when {
                    item.isLate -> {
                        b.tvPunchStatusBadge.text = "LATE (${item.lateByMinutes}m)"
                        b.tvPunchStatusBadge.setBackgroundColor(Color.parseColor("#FEF3C7"))
                        b.tvPunchStatusBadge.setTextColor(Color.parseColor("#B45309"))
                    }
                    isPresent -> {
                        b.tvPunchStatusBadge.text = "PRESENT"
                        b.tvPunchStatusBadge.setBackgroundColor(Color.parseColor("#DCFCE7"))
                        b.tvPunchStatusBadge.setTextColor(Color.parseColor("#16A34A"))
                    }
                    else -> {
                        b.tvPunchStatusBadge.text = "ABSENT"
                        b.tvPunchStatusBadge.setBackgroundColor(Color.parseColor("#FEE2E2"))
                        b.tvPunchStatusBadge.setTextColor(Color.parseColor("#DC2626"))
                    }
                }
            }
        }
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

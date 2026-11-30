package com.schoolx.schoolxmessenger.feature.schoolside.attendance

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import com.schoolx.schoolxmessenger.core.service.ApiClient
import com.schoolx.schoolxmessenger.core.service.GeofenceLocationItem
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.core.service.SetBiometricLocationRequest
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.ActivityManageCampusLocationsBinding
import com.schoolx.schoolxmessenger.databinding.ItemGeofenceLocationRowBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ManageCampusLocationsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityManageCampusLocationsBinding
    private lateinit var adapter: LocationRowAdapter
    private var locationManager: LocationManager? = null
    private var currentGpsLocation: Location? = null
    private var editingLocationId: String? = null

    private val isPrincipalUser: Boolean
        get() {
            val role = SessionManager.currentUser?.role?.lowercase() ?: ""
            val staffRole = SessionManager.userDetails?.staffRole?.lowercase() ?: ""
            val priority = SessionManager.userDetails?.priorityType?.lowercase()
                ?: SessionManager.currentUser?.priorityType?.lowercase() ?: ""
            return SessionManager.userDetails?.isPrincipal == true ||
                role == "principal" || staffRole == "principal" || priority == "p1" || priority == "p6" ||
                !SessionManager.userDetails?.principalSchools.isNullOrEmpty()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityManageCampusLocationsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Strict Authorization Guard: Only Principal can access this screen
        if (!isPrincipalUser) {
            AlertDialog.Builder(this)
                .setTitle("Access Restricted")
                .setMessage("Only School Principals and Administrators can add or manage campus geofence locations.")
                .setPositiveButton("OK") { _, _ -> finish() }
                .setCancelable(false)
                .show()
            return
        }

        setupUI()
        setupListeners()

        val passedLat = intent.getDoubleExtra("extra_lat", 0.0)
        val passedLon = intent.getDoubleExtra("extra_lon", 0.0)
        if (passedLat != 0.0 && passedLon != 0.0) {
            val initLoc = Location("passed").apply {
                latitude = passedLat
                longitude = passedLon
            }
            applyDetectedGpsLocation(initLoc)
        }

        startGpsUpdates()
        loadLocations()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopGpsUpdates()
    }

    private fun setupUI() {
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

        val schoolName = SessionManager.userDetails?.principalSchools?.firstOrNull()?.schoolName
            ?: SessionManager.userDetails?.staffDetails?.firstOrNull()?.schoolName
            ?: "School Campus"
        binding.tvSchoolSubtitle.text = "$schoolName • Principal Access"

        adapter = LocationRowAdapter(
            onEdit = { loc -> startEditing(loc) },
            onDelete = { loc ->
                AlertDialog.Builder(this)
                    .setTitle("Delete Campus Location")
                    .setMessage("Are you sure you want to delete '${loc.displayName}'?\n\nStaff will no longer be able to punch attendance at this location.")
                    .setPositiveButton("Delete") { _, _ ->
                        deleteLocation(loc.id ?: "")
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        )

        binding.rvCampusLocations.layoutManager = LinearLayoutManager(this)
        binding.rvCampusLocations.adapter = adapter
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { finish() }
        binding.btnRefresh.setOnClickListener { loadLocations() }

        binding.btnDetectGps.setOnClickListener {
            val loc = currentGpsLocation
            if (loc != null) {
                binding.etLatitude.setText(String.format(java.util.Locale.US, "%.6f", loc.latitude))
                binding.etLongitude.setText(String.format(java.util.Locale.US, "%.6f", loc.longitude))
                Toast.makeText(this, "GPS coordinates filled: %.4f, %.4f".format(loc.latitude, loc.longitude), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Detecting GPS satellite coordinates, please wait...", Toast.LENGTH_SHORT).show()
                startGpsUpdates()
            }
        }

        binding.btnSaveLocation.setOnClickListener {
            saveLocation()
        }

        binding.btnCancelEdit.setOnClickListener {
            resetForm()
        }
    }

    private fun startEditing(loc: GeofenceLocationItem) {
        editingLocationId = loc.id
        binding.btnSaveLocation.text = "Update Campus Zone"
        binding.btnSaveLocation.setBackgroundColor(Color.parseColor("#16A34A"))
        binding.btnCancelEdit.visibility = View.VISIBLE

        binding.etLocationName.setText(loc.displayName)
        binding.etAddress.setText(loc.address ?: "")
        binding.etLatitude.setText(String.format(java.util.Locale.US, "%.6f", loc.latitude))
        binding.etLongitude.setText(String.format(java.util.Locale.US, "%.6f", loc.longitude))

        val r = loc.radiusMeters
        when {
            r < 75.0 -> binding.rbRadius50.isChecked = true
            r < 150.0 -> binding.rbRadius100.isChecked = true
            r < 350.0 -> binding.rbRadius200.isChecked = true
            else -> binding.rbRadius500.isChecked = true
        }

        binding.etLocationName.requestFocus()
        Toast.makeText(this, "Editing '${loc.displayName}'", Toast.LENGTH_SHORT).show()
    }

    private fun resetForm() {
        editingLocationId = null
        binding.btnSaveLocation.text = "Save & Activate Campus Zone"
        binding.btnSaveLocation.setBackgroundColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#2563EB"))
        binding.btnCancelEdit.visibility = View.GONE

        binding.etLocationName.setText("")
        binding.etAddress.setText("")
        binding.rbRadius100.isChecked = true

        val loc = currentGpsLocation
        if (loc != null) {
            applyDetectedGpsLocation(loc)
        } else {
            binding.etLatitude.setText("")
            binding.etLongitude.setText("")
            binding.btnDetectGps.text = "Detecting GPS..."
            startGpsUpdates()
        }
    }

    private fun loadLocations() {
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) { ApiClient.api.getBiometricLocations() }
                if (res.isSuccessful) {
                    val list = res.body()?.data ?: emptyList()
                    adapter.setItems(list)

                    binding.tvActiveZonesBadge.text = "${list.size} Zones"
                    binding.tvActiveZonesTitle.text = "Active Campus Locations (${list.size})"
                    binding.tvEmptyLocations.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                } else {
                    binding.tvActiveZonesBadge.text = "0 Zones"
                    binding.tvActiveZonesTitle.text = "Active Campus Locations (0)"
                    binding.tvEmptyLocations.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                binding.tvActiveZonesBadge.text = "0 Zones"
                binding.tvActiveZonesTitle.text = "Active Campus Locations (0)"
                binding.tvEmptyLocations.visibility = View.VISIBLE
            }
        }
    }

    private fun saveLocation() {
        val name = binding.etLocationName.text?.toString()?.trim()
        val addr = binding.etAddress.text?.toString()?.trim()
        val latStr = binding.etLatitude.text?.toString()?.trim()
        val lonStr = binding.etLongitude.text?.toString()?.trim()

        if (name.isNullOrEmpty()) {
            Toast.makeText(this, "Please enter a location or zone name", Toast.LENGTH_SHORT).show()
            binding.etLocationName.requestFocus()
            return
        }

        val lat = latStr?.toDoubleOrNull()
        val lon = lonStr?.toDoubleOrNull()

        if (lat == null || lon == null) {
            Toast.makeText(this, "Please enter valid Latitude and Longitude coordinates, or tap 'Current GPS'.", Toast.LENGTH_LONG).show()
            return
        }

        val radius = when {
            binding.rbRadius50.isChecked -> 50.0
            binding.rbRadius100.isChecked -> 100.0
            binding.rbRadius200.isChecked -> 200.0
            binding.rbRadius500.isChecked -> 500.0
            else -> 100.0
        }

        val isEditing = (editingLocationId != null)
        val actionTitle = if (isEditing) "Update Campus Zone" else "Save Campus Zone"
        val actionMsg = if (isEditing) {
            "Are you sure you want to update campus geofence zone \"$name\" (Radius: ${radius.toInt()}m)?"
        } else {
            "Are you sure you want to add and activate campus geofence zone \"$name\" (Radius: ${radius.toInt()}m)?"
        }

        com.schoolx.schoolxmessenger.core.utils.ConfirmationDialogHelper.confirmAction(
            context = this,
            title = actionTitle,
            message = actionMsg,
            confirmText = if (isEditing) "Update" else "Save",
            onConfirm = { executeSaveLocation(name, addr, lat, lon, radius, isEditing) }
        )
    }

    private fun executeSaveLocation(
        name: String,
        addr: String?,
        lat: Double,
        lon: Double,
        radius: Double,
        isEditing: Boolean
    ) {
        binding.btnSaveLocation.isEnabled = false
        binding.btnSaveLocation.text = if (isEditing) "Updating Location..." else "Saving Location..."

        lifecycleScope.launch {
            try {
                val req = SetBiometricLocationRequest(
                    id = editingLocationId,
                    locationName = name,
                    address = addr,
                    latitude = lat,
                    longitude = lon,
                    radiusMeters = radius,
                    isActive = true
                )
                val res = withContext(Dispatchers.IO) { ApiClient.api.setBiometricLocation(req) }

                binding.btnSaveLocation.isEnabled = true
                binding.btnSaveLocation.text = if (isEditing) "Update Campus Zone" else "Save & Activate Campus Zone"

                if (res.isSuccessful && res.body()?.status == true) {
                    val msg = if (isEditing) "Campus location '$name' updated successfully!" else "Campus location '$name' activated successfully!"
                    Toast.makeText(this@ManageCampusLocationsActivity, msg, Toast.LENGTH_LONG).show()
                    resetForm()
                    loadLocations()
                } else {
                    val errMsg = res.body()?.message ?: "Failed to save location"
                    Toast.makeText(this@ManageCampusLocationsActivity, errMsg, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                binding.btnSaveLocation.isEnabled = true
                binding.btnSaveLocation.text = if (isEditing) "Update Campus Zone" else "Save & Activate Campus Zone"
                Toast.makeText(this@ManageCampusLocationsActivity, "Network error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun deleteLocation(locId: String) {
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.api.deleteBiometricLocation(mapOf("id" to locId))
                }
                if (res.isSuccessful && res.body()?.status == true) {
                    Toast.makeText(this@ManageCampusLocationsActivity, "Location deleted successfully", Toast.LENGTH_SHORT).show()
                    if (editingLocationId == locId) {
                        resetForm()
                    }
                    loadLocations()
                } else {
                    Toast.makeText(this@ManageCampusLocationsActivity, "Failed to delete location", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@ManageCampusLocationsActivity, "Error deleting location: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun applyDetectedGpsLocation(loc: Location) {
        currentGpsLocation = loc
        // When not in edit mode (i.e. adding a location), automatically fill lat & long
        if (editingLocationId == null) {
            binding.etLatitude.setText(String.format(java.util.Locale.US, "%.6f", loc.latitude))
            binding.etLongitude.setText(String.format(java.util.Locale.US, "%.6f", loc.longitude))
            binding.btnDetectGps.text = "GPS Auto-Detected"
            binding.btnDetectGps.setBackgroundColor(Color.parseColor("#DCFCE7"))
            binding.btnDetectGps.setTextColor(Color.parseColor("#15803D"))

            // Also auto-fetch reverse-geocoded address if address is blank
            if (binding.etAddress.text.isNullOrBlank()) {
                lifecycleScope.launch(Dispatchers.IO) {
                    try {
                        val geocoder = android.location.Geocoder(this@ManageCampusLocationsActivity, java.util.Locale.getDefault())
                        val addresses = geocoder.getFromLocation(loc.latitude, loc.longitude, 1)
                        val addressLine = addresses?.firstOrNull()?.getAddressLine(0)
                        if (!addressLine.isNullOrBlank()) {
                            withContext(Dispatchers.Main) {
                                if (editingLocationId == null && binding.etAddress.text.isNullOrBlank()) {
                                    binding.etAddress.setText(addressLine)
                                }
                            }
                        }
                    } catch (_: Exception) {}
                }
            }
        }
    }

    private fun startGpsUpdates() {
        val finePerm = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        if (finePerm != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                101
            )
            return
        }

        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val locListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                applyDetectedGpsLocation(location)
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        try {
            val lastGps = locationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            val lastNet = locationManager?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            val bestLast = lastGps ?: lastNet
            if (bestLast != null) {
                applyDetectedGpsLocation(bestLast)
            }

            locationManager?.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 5f, locListener)
            locationManager?.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000L, 5f, locListener)
        } catch (_: SecurityException) {}
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startGpsUpdates()
        }
    }

    private fun stopGpsUpdates() {
        locationManager = null
    }

    private inner class LocationRowAdapter(
        val onEdit: (GeofenceLocationItem) -> Unit,
        val onDelete: (GeofenceLocationItem) -> Unit
    ) : RecyclerView.Adapter<LocationRowAdapter.VH>() {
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
            holder.b.tvLocAddress.text = item.address ?: "Campus Zone"
            holder.b.tvLocMeta.text = "Lat: %.4f • Lon: %.4f • Radius: %.0fm".format(item.latitude, item.longitude, item.radiusMeters)
            holder.b.btnEditLoc.setOnClickListener { onEdit(item) }
            holder.b.btnDeleteLoc.setOnClickListener { onDelete(item) }
        }

        override fun getItemCount(): Int = items.size

        inner class VH(val b: ItemGeofenceLocationRowBinding) : RecyclerView.ViewHolder(b.root)
    }
}

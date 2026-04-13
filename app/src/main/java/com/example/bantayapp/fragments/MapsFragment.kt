package com.example.bantayapp.fragments

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.bantayapp.R
import com.example.bantayapp.viewmodel.UserViewModel
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.firebase.firestore.FirebaseFirestore
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.io.IOException

class MapsFragment : Fragment() {

    private lateinit var mapView: MapView
    private lateinit var myLocationOverlay: MyLocationNewOverlay
    private var fusedLocationClient: FusedLocationProviderClient? = null
    private lateinit var fabMyLocation: Button
    private lateinit var fabClearRoute: Button

    private val db = FirebaseFirestore.getInstance()
    private val userViewModel: UserViewModel by activityViewModels()
    private val client = OkHttpClient()
    private val LOCATION_PERMISSION_REQUEST = 1001
    private var pendingMarker: Marker? = null
    private var currentUserLocation: GeoPoint? = null

    private val ORS_API_KEY = "eyJvcmciOiI1YjNjZTM1OTc4NTExMTAwMDFjZjYyNDgiLCJpZCI6Ijc1ZjE3Yjg4MWE1NjRhYzNiZjIyMzdjMWQ3NzkzMWNkIiwiaCI6Im11cm11cjY0In0="

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        Configuration.getInstance().userAgentValue = requireContext().packageName
        return inflater.inflate(R.layout.fragment_maps, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val userRole = userViewModel.role.value ?: "resident"

        try {
            fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity())
        } catch (e: Exception) {
            android.util.Log.e("BANTAY_MAPS", "FusedLocation init failed: ${e.message}")
        }

        fabMyLocation = view.findViewById(R.id.fabMyLocation)
        fabClearRoute = view.findViewById(R.id.fabClearRoute)
        mapView = view.findViewById(R.id.mapView)

        setupMap(userRole)

        fabMyLocation.setOnClickListener { goToMyLocation() }
        fabClearRoute.setOnClickListener {
            mapView.overlays.removeAll { it is Polyline }
            mapView.invalidate()
            fabClearRoute.visibility = View.GONE
        }
    }

    private fun setupMap(userRole: String) {
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)
        mapView.zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
        mapView.controller.setZoom(6.0)
        mapView.controller.setCenter(GeoPoint(12.8797, 121.7740))

        if (hasLocationPermission()) {
            enableMyLocation()
            fetchCurrentLocation()
        } else {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                LOCATION_PERMISSION_REQUEST
            )
        }

        loadEvacuationCenters(userRole)

        if (userRole == "barangay_captain") {
            setupMapTapListener()
        }
    }

    private fun fetchCurrentLocation() {
        if (ActivityCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        try {
            fusedLocationClient?.lastLocation?.addOnSuccessListener { location ->
                if (!isAdded) return@addOnSuccessListener
                if (location != null) {
                    currentUserLocation = GeoPoint(location.latitude, location.longitude)
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("BANTAY_MAPS", "fetchCurrentLocation failed: ${e.message}")
        }
    }

    private fun setupMapTapListener() {
        val mapEventsReceiver = object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                dropTemporaryPin(p)
                return true
            }
            override fun longPressHelper(p: GeoPoint): Boolean = false
        }
        mapView.overlays.add(0, MapEventsOverlay(mapEventsReceiver))
    }

    private fun dropTemporaryPin(point: GeoPoint) {
        pendingMarker?.let { mapView.overlays.remove(it) }
        val marker = Marker(mapView)
        marker.position = point
        marker.title = "New Evacuation Center"
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        mapView.overlays.add(marker)
        mapView.invalidate()
        pendingMarker = marker
        showAddEvacuationDialog(point)
    }

    private fun showAddEvacuationDialog(point: GeoPoint) {
        val dialogView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_add_evacuation, null)

        val etName = dialogView.findViewById<EditText>(R.id.etEvacuationName)
        val btnSave = dialogView.findViewById<Button>(R.id.btnSaveEvacuation)
        val btnCancel = dialogView.findViewById<Button>(R.id.btnCancelEvacuation)

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .setCancelable(false)
            .create()

        btnSave.setOnClickListener {
            val name = etName.text.toString().trim()
            if (name.isEmpty()) { etName.error = "Name is required"; return@setOnClickListener }
            saveEvacuationCenter(name, point)
            dialog.dismiss()
        }

        btnCancel.setOnClickListener {
            pendingMarker?.let { mapView.overlays.remove(it) }
            pendingMarker = null
            mapView.invalidate()
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun saveEvacuationCenter(name: String, point: GeoPoint) {
        val barangayId = userViewModel.barangayId.value ?: ""
        val barangay = userViewModel.barangay.value ?: ""

        val data = hashMapOf(
            "name" to name,
            "latitude" to point.latitude,
            "longitude" to point.longitude,
            "isFull" to false,
            "barangayId" to barangayId,
            "barangay" to barangay
        )

        db.collection("evacuation_centers").add(data)
            .addOnSuccessListener { docRef ->
                if (!isAdded) return@addOnSuccessListener
                Toast.makeText(requireContext(), "Evacuation center saved!", Toast.LENGTH_SHORT).show()
                pendingMarker?.let { mapView.overlays.remove(it) }
                pendingMarker = null
                addEvacuationMarker(docRef.id, name, point, false)
            }
            .addOnFailureListener { e ->
                if (!isAdded) return@addOnFailureListener
                Toast.makeText(requireContext(), "Failed to save: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun loadEvacuationCenters(userRole: String) {
        db.collection("evacuation_centers")
            .get()
            .addOnSuccessListener { documents ->
                if (!isAdded) return@addOnSuccessListener
                for (doc in documents) {
                    val id = doc.id
                    val name = doc.getString("name") ?: continue
                    val lat = doc.getDouble("latitude") ?: continue
                    val lng = doc.getDouble("longitude") ?: continue
                    val isFull = doc.getBoolean("isFull") ?: false
                    if (userRole == "resident" && isFull) continue
                    addEvacuationMarker(id, name, GeoPoint(lat, lng), isFull)
                }
            }
            .addOnFailureListener {
                if (!isAdded) return@addOnFailureListener
                Toast.makeText(requireContext(), "Failed to load evacuation centers", Toast.LENGTH_SHORT).show()
            }
    }

    private fun addEvacuationMarker(docId: String, name: String, point: GeoPoint, isFull: Boolean) {
        val marker = Marker(mapView)
        marker.position = point
        marker.title = name
        marker.snippet = if (isFull) "Full" else "Available"
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        marker.icon = if (isFull)
            resources.getDrawable(R.drawable.ic_marker_red, null)
        else
            resources.getDrawable(R.drawable.ic_marker_green, null)

        val userRole = userViewModel.role.value ?: "resident"
        marker.setOnMarkerClickListener { clickedMarker, _ ->
            if (userRole == "barangay_captain") {
                showToggleOrRouteDialog(docId, name, point, isFull, clickedMarker)
            } else {
                showRouteDialog(name, point)
            }
            true
        }

        mapView.overlays.add(marker)
        mapView.invalidate()
    }

    private fun showRouteDialog(name: String, point: GeoPoint) {
        if (!isAdded) return
        AlertDialog.Builder(requireContext())
            .setTitle(name)
            .setMessage("Get directions to this evacuation center?")
            .setPositiveButton("Get Directions") { _, _ ->
                val from = currentUserLocation
                if (from == null) {
                    Toast.makeText(requireContext(), "Your location is not available yet", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                drawRoute(from, point)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showToggleOrRouteDialog(
        docId: String, name: String, point: GeoPoint,
        currentlyFull: Boolean, marker: Marker
    ) {
        if (!isAdded) return
        val statusText = if (currentlyFull) "Available" else "Full"
        AlertDialog.Builder(requireContext())
            .setTitle(name)
            .setItems(arrayOf("Get Directions", "Mark as $statusText")) { _, which ->
                when (which) {
                    0 -> {
                        val from = currentUserLocation
                        if (from == null) {
                            Toast.makeText(requireContext(), "Your location is not available yet", Toast.LENGTH_SHORT).show()
                            return@setItems
                        }
                        drawRoute(from, point)
                    }
                    1 -> showToggleDialog(docId, name, point, currentlyFull, marker)
                }
            }
            .show()
    }

    private fun showToggleDialog(
        docId: String, name: String, point: GeoPoint,
        currentlyFull: Boolean, marker: Marker
    ) {
        if (!isAdded) return
        val statusText = if (currentlyFull) "Available" else "Full"
        val message = if (currentlyFull) "Mark \"$name\" as Available?" else "Mark \"$name\" as Full?"

        AlertDialog.Builder(requireContext())
            .setTitle("Update Status")
            .setMessage(message)
            .setPositiveButton("Mark as $statusText") { _, _ ->
                val newStatus = !currentlyFull
                db.collection("evacuation_centers").document(docId)
                    .update("isFull", newStatus)
                    .addOnSuccessListener {
                        if (!isAdded) return@addOnSuccessListener
                        Toast.makeText(requireContext(), "$name marked as ${if (newStatus) "Full" else "Available"}", Toast.LENGTH_SHORT).show()
                        mapView.overlays.remove(marker)
                        addEvacuationMarker(docId, name, point, newStatus)
                    }
                    .addOnFailureListener { e ->
                        if (!isAdded) return@addOnFailureListener
                        Toast.makeText(requireContext(), "Update failed: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun drawRoute(from: GeoPoint, to: GeoPoint) {
        if (!isAdded) return
        Toast.makeText(requireContext(), "Loading route...", Toast.LENGTH_SHORT).show()

        val body = JSONObject().apply {
            put("coordinates", JSONArray().apply {
                put(JSONArray().apply { put(from.longitude); put(from.latitude) })
                put(JSONArray().apply { put(to.longitude); put(to.latitude) })
            })
        }

        val request = Request.Builder()
            .url("https://api.openrouteservice.org/v2/directions/foot-walking/geojson")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .header("Authorization", ORS_API_KEY)
            .header("Content-Type", "application/json")
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!isAdded) return
                requireActivity().runOnUiThread {
                    if (!isAdded) return@runOnUiThread
                    Toast.makeText(requireContext(), "Could not load route", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (!isAdded) return
                val bodyStr = response.body?.string() ?: return
                try {
                    val json = JSONObject(bodyStr)
                    val features = json.getJSONArray("features")
                    if (features.length() == 0) {
                        requireActivity().runOnUiThread {
                            if (!isAdded) return@runOnUiThread
                            Toast.makeText(requireContext(), "No route found", Toast.LENGTH_SHORT).show()
                        }
                        return
                    }

                    val coordinates = features.getJSONObject(0)
                        .getJSONObject("geometry")
                        .getJSONArray("coordinates")

                    val points = mutableListOf<GeoPoint>()
                    for (i in 0 until coordinates.length()) {
                        val coord = coordinates.getJSONArray(i)
                        points.add(GeoPoint(coord.getDouble(1), coord.getDouble(0)))
                    }

                    requireActivity().runOnUiThread {
                        if (!isAdded) return@runOnUiThread
                        mapView.overlays.removeAll { it is Polyline }
                        val polyline = Polyline()
                        polyline.setPoints(points)
                        polyline.color = Color.parseColor("#166534")
                        polyline.width = 8f
                        mapView.overlays.add(0, polyline)
                        mapView.invalidate()
                        fabClearRoute.visibility = View.VISIBLE
                        Toast.makeText(requireContext(), "Route loaded!", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    requireActivity().runOnUiThread {
                        if (!isAdded) return@runOnUiThread
                        Toast.makeText(requireContext(), "Could not load route", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
    }

    private fun enableMyLocation() {
        try {
            myLocationOverlay = MyLocationNewOverlay(GpsMyLocationProvider(requireContext()), mapView)
            myLocationOverlay.enableMyLocation()
            myLocationOverlay.enableFollowLocation()
            mapView.overlays.add(myLocationOverlay)
            mapView.invalidate()

            myLocationOverlay.runOnFirstFix {
                if (!isAdded) return@runOnFirstFix
                requireActivity().runOnUiThread {
                    if (!isAdded) return@runOnUiThread
                    mapView.controller.setZoom(15.0)
                    mapView.controller.animateTo(myLocationOverlay.myLocation)
                    currentUserLocation = myLocationOverlay.myLocation
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("BANTAY_MAPS", "enableMyLocation failed: ${e.message}")
        }
    }

    private fun goToMyLocation() {
        if (!hasLocationPermission()) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), LOCATION_PERMISSION_REQUEST)
            return
        }
        if (ActivityCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) return

        try {
            fusedLocationClient?.lastLocation?.addOnSuccessListener { location ->
                if (!isAdded) return@addOnSuccessListener
                if (location != null) {
                    val point = GeoPoint(location.latitude, location.longitude)
                    currentUserLocation = point
                    mapView.controller.animateTo(point)
                    mapView.controller.setZoom(15.0)
                } else {
                    Toast.makeText(requireContext(), "Could not get current location", Toast.LENGTH_SHORT).show()
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("BANTAY_MAPS", "goToMyLocation failed: ${e.message}")
        }
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                enableMyLocation()
                fetchCurrentLocation()
            } else {
                if (!isAdded) return
                Toast.makeText(requireContext(), "Location permission denied", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
    }
}
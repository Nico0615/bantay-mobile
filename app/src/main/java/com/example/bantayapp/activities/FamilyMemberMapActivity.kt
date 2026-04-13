package com.example.bantayapp.activities

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.bantayapp.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.IOException

class FamilyMemberMapActivity : AppCompatActivity() {

    private lateinit var mapView: MapView
    private lateinit var btnClearRoute: Button
    private lateinit var btnMyLocation: Button

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val client = OkHttpClient()

    private var selfLocation: GeoPoint? = null
    private var memberLocation: GeoPoint? = null
    private var memberName: String = "Family Member"

    private var isMapReady = false  // Add this flag

    private val ORS_API_KEY = "eyJvcmciOiI1YjNjZTM1OTc4NTExMTAwMDFjZjYyNDgiLCJpZCI6Ijc1ZjE3Yjg4MWE1NjRhYzNiZjIyMzdjMWQ3NzkzMWNkIiwiaCI6Im11cm11cjY0In0="

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue = packageName
        setContentView(R.layout.activity_family_member_map)

        val memberUid = intent.getStringExtra("memberUid") ?: return
        memberName = intent.getStringExtra("memberName") ?: "Family Member"

        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.tvMemberName).text = memberName

        btnClearRoute = findViewById(R.id.btnClearRoute)
        btnMyLocation = findViewById(R.id.btnMyLocation)

        // Initialize mapView FIRST before anything else
        mapView = findViewById(R.id.mapView)
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)
        mapView.zoomController.setVisibility(
            org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER
        )
        mapView.controller.setZoom(6.0)
        mapView.controller.setCenter(GeoPoint(10.3157, 123.8854))
        isMapReady = true  // Mark map as ready

        btnClearRoute.setOnClickListener {
            mapView.overlays.removeAll { it is Polyline }
            mapView.invalidate()
            btnClearRoute.visibility = View.GONE
        }

        btnMyLocation.setOnClickListener {
            val self = selfLocation
            if (self == null) {
                Toast.makeText(this, "Your location is not available yet", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            mapView.controller.animateTo(self)
            mapView.controller.setZoom(15.0)
        }

        // Load locations AFTER map is initialized
        loadLocations(memberUid, memberName)
    }

    private fun loadLocations(memberUid: String, memberName: String) {
        val currentUid = auth.currentUser?.uid ?: return
        loadMemberLocation(memberUid, memberName)
        loadSelfLocation(currentUid)
    }

    private fun loadMemberLocation(uid: String, name: String) {
        db.collection("users").document(uid)
            .addSnapshotListener { document, _ ->
                if (!isMapReady) return@addSnapshotListener  // Guard
                if (document != null && document.exists()) {
                    val lat = document.getDouble("latitude")
                    val lng = document.getDouble("longitude")
                    val status = document.getString("status") ?: "Unknown"
                    val updatedAt = document.getLong("locationUpdatedAt") ?: 0L

                    if (lat != null && lng != null) {
                        memberLocation = GeoPoint(lat, lng)

                        mapView.overlays.removeAll { overlay ->
                            overlay is Marker && overlay.id == "member"
                        }

                        val marker = Marker(mapView)
                        marker.id = "member"
                        marker.position = memberLocation!!
                        marker.title = name
                        marker.snippet = "Status: $status • Last seen: ${getTimeAgo(updatedAt)}"
                        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)

                        marker.icon = if (status == "Need Help") {
                            resources.getDrawable(R.drawable.ic_marker_person_red, null)
                        } else {
                            resources.getDrawable(R.drawable.ic_marker_person, null)
                        }

                        marker.setOnMarkerClickListener { _, _ ->
                            showMarkerDialog(name, status, updatedAt, memberLocation!!)
                            true
                        }

                        mapView.overlays.add(marker)
                        mapView.controller.setZoom(15.0)
                        mapView.controller.animateTo(memberLocation!!)
                        mapView.invalidate()

                        findViewById<TextView>(R.id.tvLastSeen).text =
                            "Last seen: ${getTimeAgo(updatedAt)}"

                        selfLocation?.let { drawRoute(it, memberLocation!!) }
                    } else {
                        Toast.makeText(this, "$name hasn't shared their location yet", Toast.LENGTH_SHORT).show()
                        findViewById<TextView>(R.id.tvLastSeen).text = "Location not available"
                    }
                }
            }
    }

    private fun loadSelfLocation(uid: String) {
        db.collection("users").document(uid)
            .addSnapshotListener { document, _ ->
                if (!isMapReady) return@addSnapshotListener  // Guard
                if (document != null && document.exists()) {
                    val lat = document.getDouble("latitude")
                    val lng = document.getDouble("longitude")

                    if (lat != null && lng != null) {
                        selfLocation = GeoPoint(lat, lng)

                        mapView.overlays.removeAll { overlay ->
                            overlay is Marker && overlay.id == "self"
                        }

                        val marker = Marker(mapView)
                        marker.id = "self"
                        marker.position = selfLocation!!
                        marker.title = "You"
                        marker.snippet = "Your current location"
                        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        marker.icon = resources.getDrawable(R.drawable.ic_marker_self, null)
                        mapView.overlays.add(marker)
                        mapView.invalidate()

                        memberLocation?.let { drawRoute(selfLocation!!, it) }
                    }
                }
            }
    }

    private fun showMarkerDialog(name: String, status: String, updatedAt: Long, point: GeoPoint) {
        val statusEmoji = when (status) {
            "Safe" -> "Safe"
            "Evacuating" -> "Evacuating"
            "Need Help" -> "Need Help"
            else -> status
        }

        AlertDialog.Builder(this)
            .setTitle(name)
            .setMessage("Status: $statusEmoji\nLast seen: ${getTimeAgo(updatedAt)}")
            .setPositiveButton("Get Directions") { _, _ ->
                val from = selfLocation
                if (from == null) {
                    Toast.makeText(this, "Your location is not available yet", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                drawRoute(from, point)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun drawRoute(from: GeoPoint, to: GeoPoint) {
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
                runOnUiThread {
                    Toast.makeText(this@FamilyMemberMapActivity,
                        "Could not load route", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val bodyStr = response.body?.string() ?: return
                try {
                    val json = JSONObject(bodyStr)
                    val features = json.getJSONArray("features")
                    if (features.length() == 0) {
                        runOnUiThread {
                            Toast.makeText(this@FamilyMemberMapActivity,
                                "No route found", Toast.LENGTH_SHORT).show()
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

                    runOnUiThread {
                        if (!isMapReady) return@runOnUiThread  // Guard
                        mapView.overlays.removeAll { it is Polyline }
                        val polyline = Polyline()
                        polyline.setPoints(points)
                        polyline.color = Color.parseColor("#166534")
                        polyline.width = 8f
                        mapView.overlays.add(0, polyline)
                        mapView.invalidate()
                        btnClearRoute.visibility = View.VISIBLE
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        Toast.makeText(this@FamilyMemberMapActivity,
                            "Could not load route", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
    }

    private fun getTimeAgo(timestamp: Long): String {
        if (timestamp == 0L) return "Unknown"
        val diff = System.currentTimeMillis() - timestamp
        val minutes = diff / 60000
        val hours = minutes / 60
        val days = hours / 24
        return when {
            days >= 1 -> "${days}d ago"
            hours >= 1 -> "${hours}h ago"
            minutes >= 1 -> "${minutes}m ago"
            else -> "Just now"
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

    override fun onDestroy() {
        super.onDestroy()
        isMapReady = false  // Clean up flag on destroy
    }
}
package com.example.bantayapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.bantayapp.activities.GoogleBarangayPickerActivity
import com.example.bantayapp.activities.LoginActivity
import com.example.bantayapp.activities.SuperAdminDashboardActivity
import com.example.bantayapp.fragments.AlertsFragment
import com.example.bantayapp.fragments.ChecklistFragment
import com.example.bantayapp.fragments.HomeFragment
import com.example.bantayapp.fragments.MapsFragment
import com.example.bantayapp.fragments.ProfileFragment
import com.example.bantayapp.helpers.LocationPermissionHelper
import com.example.bantayapp.services.LocationTrackingService
import com.example.bantayapp.viewmodel.UserViewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : AppCompatActivity() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val userViewModel: UserViewModel by viewModels()

    private lateinit var navHome: LinearLayout
    private lateinit var navAlerts: LinearLayout
    private lateinit var navMaps: LinearLayout
    private lateinit var navChecklist: LinearLayout
    private lateinit var navProfile: LinearLayout

    private lateinit var imgNavHome: ImageView
    private lateinit var imgNavAlerts: ImageView
    private lateinit var imgNavMaps: ImageView
    private lateinit var imgNavChecklist: ImageView
    private lateinit var imgNavProfile: ImageView

    private lateinit var tvNavHome: TextView
    private lateinit var tvNavAlerts: TextView
    private lateinit var tvNavMaps: TextView
    private lateinit var tvNavChecklist: TextView
    private lateinit var tvNavProfile: TextView

    private var currentNavId = R.id.navHome

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.hide(android.view.WindowInsets.Type.navigationBars())
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                    android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            or android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    )
        }

        val currentUser = auth.currentUser
        if (currentUser == null) { goToLogin(); return }

        initNavViews()

        val prefs = getSharedPreferences("bantay_prefs", MODE_PRIVATE)
        val cachedRole = prefs.getString("role", null)

        if (cachedRole != null) {
            if (cachedRole == "super_admin") { goToSuperAdmin(); return }

            val barangayId = prefs.getString("barangayId", "") ?: ""
            if (barangayId.isEmpty()) { checkBarangayInFirestore(currentUser.uid); return }

            userViewModel.role.value = cachedRole
            userViewModel.uid.value = currentUser.uid
            userViewModel.barangayId.value = barangayId
            userViewModel.barangay.value = prefs.getString("barangay", "") ?: ""

            setupCustomNav()
            if (savedInstanceState == null) {
                selectNav(R.id.navHome)
                loadFragment(HomeFragment())
            }

            // Start location service
            requestLocationAndStartService()

        } else {
            db.collection("users").document(currentUser.uid).get()
                .addOnSuccessListener { document ->
                    val role = document?.getString("role") ?: "resident"
                    val firstName = document?.getString("firstName") ?: ""
                    val barangayId = document?.getString("barangayId") ?: ""
                    val barangay = document?.getString("barangay") ?: ""

                    if (role == "super_admin") {
                        prefs.edit().putString("role", role).apply()
                        goToSuperAdmin()
                        return@addOnSuccessListener
                    }
                    if (barangayId.isEmpty()) { goToBarangayPicker(); return@addOnSuccessListener }

                    prefs.edit()
                        .putString("role", role)
                        .putString("uid", currentUser.uid)
                        .putString("barangayId", barangayId)
                        .putString("barangay", barangay)
                        .apply()

                    userViewModel.role.value = role
                    userViewModel.uid.value = currentUser.uid
                    userViewModel.firstName.value = firstName
                    userViewModel.barangayId.value = barangayId
                    userViewModel.barangay.value = barangay

                    setupCustomNav()
                    selectNav(R.id.navHome)
                    loadFragment(HomeFragment())

                    // Start location service
                    requestLocationAndStartService()
                }
                .addOnFailureListener {
                    userViewModel.role.value = "resident"
                    setupCustomNav()
                    selectNav(R.id.navHome)
                    loadFragment(HomeFragment())
                }
        }

        if (intent.getStringExtra("openFragment") == "alerts") {
            selectNav(R.id.navAlerts)
            loadFragment(AlertsFragment())
        }
    }

    private fun requestLocationAndStartService() {
        when {
            // Already has background location → start service directly
            LocationPermissionHelper.hasBackgroundLocationPermission(this) -> {
                startLocationService()
            }
            // Has foreground but not background → request background
            LocationPermissionHelper.hasForegroundLocationPermission(this) -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    LocationPermissionHelper.showBackgroundLocationDialog(this)
                } else {
                    startLocationService()
                }
            }
            // No permissions at all → request foreground first
            else -> {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ),
                    LocationPermissionHelper.LOCATION_PERMISSION_REQUEST
                )
            }
        }
    }

    private fun startLocationService() {
        val intent = Intent(this, LocationTrackingService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LocationPermissionHelper.LOCATION_PERMISSION_REQUEST) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Foreground granted → now ask for background
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    !LocationPermissionHelper.hasBackgroundLocationPermission(this)) {
                    LocationPermissionHelper.showBackgroundLocationDialog(this)
                } else {
                    startLocationService()
                }
            }
        }
    }

    private fun initNavViews() {
        navHome = findViewById(R.id.navHome)
        navAlerts = findViewById(R.id.navAlerts)
        navMaps = findViewById(R.id.navMaps)
        navChecklist = findViewById(R.id.navChecklist)
        navProfile = findViewById(R.id.navProfile)

        imgNavHome = findViewById(R.id.imgNavHome)
        imgNavAlerts = findViewById(R.id.imgNavAlerts)
        imgNavMaps = findViewById(R.id.imgNavMaps)
        imgNavChecklist = findViewById(R.id.imgNavChecklist)
        imgNavProfile = findViewById(R.id.imgNavProfile)

        tvNavHome = findViewById(R.id.tvNavHome)
        tvNavAlerts = findViewById(R.id.tvNavAlerts)
        tvNavMaps = findViewById(R.id.tvNavMaps)
        tvNavChecklist = findViewById(R.id.tvNavChecklist)
        tvNavProfile = findViewById(R.id.tvNavProfile)
    }

    private fun setupCustomNav() {
        navHome.setOnClickListener {
            if (currentNavId == R.id.navHome) return@setOnClickListener
            selectNav(R.id.navHome)
            loadFragment(HomeFragment())
        }
        navAlerts.setOnClickListener {
            if (currentNavId == R.id.navAlerts) return@setOnClickListener
            selectNav(R.id.navAlerts)
            loadFragment(AlertsFragment())
        }
        navMaps.setOnClickListener {
            if (currentNavId == R.id.navMaps) return@setOnClickListener
            selectNav(R.id.navMaps)
            loadFragment(MapsFragment())
        }
        navChecklist.setOnClickListener {
            if (currentNavId == R.id.navChecklist) return@setOnClickListener
            selectNav(R.id.navChecklist)
            loadFragment(ChecklistFragment())
        }
        navProfile.setOnClickListener {
            if (currentNavId == R.id.navProfile) return@setOnClickListener
            selectNav(R.id.navProfile)
            loadFragment(ProfileFragment())
        }
    }

    private fun selectNav(navId: Int) {
        currentNavId = navId

        imgNavHome.setImageResource(R.drawable.ic_nav_home)
        imgNavAlerts.setImageResource(R.drawable.ic_nav_alerts)
        imgNavMaps.setImageResource(R.drawable.ic_nav_maps)
        imgNavChecklist.setImageResource(R.drawable.ic_nav_checklist)
        imgNavProfile.setImageResource(R.drawable.ic_nav_profile)

        val normalColor = ContextCompat.getColor(this, R.color.nav_normal)
        tvNavHome.setTextColor(normalColor)
        tvNavAlerts.setTextColor(normalColor)
        tvNavMaps.setTextColor(normalColor)
        tvNavChecklist.setTextColor(normalColor)
        tvNavProfile.setTextColor(normalColor)

        val selectedColor = ContextCompat.getColor(this, R.color.nav_selected)
        when (navId) {
            R.id.navHome -> {
                imgNavHome.setImageResource(R.drawable.ic_nav_home_filled)
                tvNavHome.setTextColor(selectedColor)
            }
            R.id.navAlerts -> {
                imgNavAlerts.setImageResource(R.drawable.ic_nav_alerts_filled)
                tvNavAlerts.setTextColor(selectedColor)
            }
            R.id.navMaps -> {
                imgNavMaps.setImageResource(R.drawable.ic_nav_maps_filled)
                tvNavMaps.setTextColor(selectedColor)
            }
            R.id.navChecklist -> {
                imgNavChecklist.setImageResource(R.drawable.ic_nav_checklist_filled)
                tvNavChecklist.setTextColor(selectedColor)
            }
            R.id.navProfile -> {
                imgNavProfile.setImageResource(R.drawable.ic_nav_profile_filled)
                tvNavProfile.setTextColor(selectedColor)
            }
        }
    }

    fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    private fun checkBarangayInFirestore(uid: String) {
        db.collection("users").document(uid).get()
            .addOnSuccessListener { document ->
                val barangayId = document?.getString("barangayId") ?: ""
                if (barangayId.isEmpty()) {
                    goToBarangayPicker()
                } else {
                    val role = document?.getString("role") ?: "resident"
                    val barangay = document?.getString("barangay") ?: ""

                    getSharedPreferences("bantay_prefs", MODE_PRIVATE)
                        .edit()
                        .putString("role", role)
                        .putString("uid", uid)
                        .putString("barangayId", barangayId)
                        .putString("barangay", barangay)
                        .apply()

                    userViewModel.role.value = role
                    userViewModel.uid.value = uid
                    userViewModel.barangayId.value = barangayId
                    userViewModel.barangay.value = barangay

                    setupCustomNav()
                    selectNav(R.id.navHome)
                    loadFragment(HomeFragment())
                    requestLocationAndStartService()
                }
            }
            .addOnFailureListener { goToBarangayPicker() }
    }

    private fun goToSuperAdmin() {
        val intent = Intent(this, SuperAdminDashboardActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    private fun goToBarangayPicker() {
        val intent = Intent(this, GoogleBarangayPickerActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    private fun goToLogin() {
        getSharedPreferences("bantay_prefs", MODE_PRIVATE).edit().clear().apply()
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }
}
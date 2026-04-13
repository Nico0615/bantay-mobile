package com.example.bantayapp.activities

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.example.bantayapp.R
import com.google.firebase.auth.FirebaseAuth

class SplashActivity : AppCompatActivity() {

    private val auth = FirebaseAuth.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        Handler(Looper.getMainLooper()).postDelayed({
            if (auth.currentUser != null) {
                val prefs = getSharedPreferences("bantay_prefs", MODE_PRIVATE)
                val cachedRole = prefs.getString("role", null)
                if (cachedRole == "super_admin") {
                    startActivity(Intent(this, SuperAdminDashboardActivity::class.java))
                } else {
                    startActivity(Intent(this, com.example.bantayapp.MainActivity::class.java))
                }
            } else {
                startActivity(Intent(this, LoginActivity::class.java))
            }
            finish()
        }, 2500)
    }
}
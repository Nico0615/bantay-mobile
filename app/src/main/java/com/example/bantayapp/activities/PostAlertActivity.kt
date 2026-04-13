package com.example.bantayapp.activities

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.bantayapp.services.FcmHelper
import com.example.bantayapp.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class PostAlertActivity : AppCompatActivity() {

    private lateinit var btnBack: ImageView
    private lateinit var spinnerType: Spinner
    private lateinit var etMessage: EditText
    private lateinit var btnPost: Button
    private lateinit var tvTitle: TextView

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private var isEditMode = false
    private var editDocumentId = ""

    private val alertTypes = listOf(
        "Select Alert Type",
        "Flood Alert",
        "Typhoon Warning",
        "Evacuation Order"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_post_alert)

        btnBack = findViewById(R.id.btnBack)
        spinnerType = findViewById(R.id.spinnerAlertType)
        etMessage = findViewById(R.id.etAlertMessage)
        btnPost = findViewById(R.id.btnPostAlert)
        tvTitle = findViewById(R.id.tvPostAlertTitle)

        isEditMode = intent.getBooleanExtra("isEditMode", false)
        if (isEditMode) {
            editDocumentId = intent.getStringExtra("documentId") ?: ""
            tvTitle.text = "Edit Alert"
            btnPost.text = "Update Alert"
            etMessage.setText(intent.getStringExtra("message") ?: "")
            val type = intent.getStringExtra("type") ?: ""
            val typeIndex = alertTypes.indexOf(type)
            if (typeIndex != -1) spinnerType.setSelection(typeIndex)
        }

        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, alertTypes) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                val text = view.findViewById<TextView>(android.R.id.text1)
                text.setTextColor(
                    if (position == 0) Color.parseColor("#9E9E9E")
                    else Color.BLACK
                )
                return view
            }
        }
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerType.adapter = adapter

        btnBack.setOnClickListener { finish() }
        btnPost.setOnClickListener { postAlert() }
    }

    private fun postAlert() {
        val selectedIndex = spinnerType.selectedItemPosition
        val message = etMessage.text.toString().trim()

        if (selectedIndex == 0) {
            Toast.makeText(this, "Please select an alert type", Toast.LENGTH_SHORT).show()
            return
        }
        if (message.isEmpty()) {
            etMessage.error = "Message is required"
            return
        }

        btnPost.isEnabled = false
        btnPost.text = if (isEditMode) "Updating..." else "Posting..."

        val alertType = alertTypes[selectedIndex]

        if (isEditMode && editDocumentId.isNotEmpty()) {
            db.collection("alerts").document(editDocumentId)
                .update(mapOf("type" to alertType, "message" to message))
                .addOnSuccessListener {
                    Toast.makeText(this, "Alert updated!", Toast.LENGTH_SHORT).show()
                    finish()
                }
                .addOnFailureListener { e ->
                    btnPost.isEnabled = true
                    btnPost.text = "Update Alert"
                    Toast.makeText(this, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        } else {
            val uid = auth.currentUser?.uid ?: return
            val posterName = auth.currentUser?.displayName ?: "Barangay Captain"
            val prefs = getSharedPreferences("bantay_prefs", MODE_PRIVATE)
            val barangayId = prefs.getString("barangayId", "") ?: ""
            val barangay = prefs.getString("barangay", "") ?: ""

            val data = hashMapOf(
                "uid" to uid,
                "posterName" to posterName,
                "type" to alertType,
                "message" to message,
                "timestamp" to System.currentTimeMillis(),
                "barangayId" to barangayId,
                "barangay" to barangay
            )

            db.collection("alerts").add(data)
                .addOnSuccessListener {
                    FcmHelper.sendAlertNotification(this, alertType, message)
                    Toast.makeText(this, "Alert posted!", Toast.LENGTH_SHORT).show()
                    finish()
                }
                .addOnFailureListener { e ->
                    btnPost.isEnabled = true
                    btnPost.text = "Post Alert"
                    Toast.makeText(this, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        }
    }
}
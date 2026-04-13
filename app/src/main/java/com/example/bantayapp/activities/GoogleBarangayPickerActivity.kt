package com.example.bantayapp.activities

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.example.bantayapp.MainActivity
import com.example.bantayapp.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class GoogleBarangayPickerActivity : AppCompatActivity() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private lateinit var etBarangay: EditText
    private lateinit var btnContinue: Button

    private var selectedBarangay: String = ""
    private var selectedBarangayId: String = ""

    private val barangayList = listOf(
        Pair("brgy_sambag2", "Sambag 2"),
        Pair("brgy_sambag1", "Sambag 1"),
        Pair("brgy_mambaling", "Mambaling"),
        Pair("brgy_lahug", "Lahug"),
        Pair("brgy_labangon", "Labangon"),
        Pair("brgy_kasambagan", "Kasambagan"),
        Pair("brgy_kalunasan", "Kalunasan"),
        Pair("brgy_inayawan", "Inayawan"),
        Pair("brgy_guadalupe", "Guadalupe"),
        Pair("brgy_capitolsite", "Capitol Site")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_google_barangay_picker)

        etBarangay = findViewById(R.id.etBarangay)
        btnContinue = findViewById(R.id.btnContinue)

        etBarangay.isFocusable = false
        etBarangay.setOnClickListener { showBarangayPicker() }

        btnContinue.setOnClickListener { saveBarangayAndContinue() }
    }

    private fun showBarangayPicker() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_barangay_picker, null)
        val etSearch = dialogView.findViewById<EditText>(R.id.etSearchBarangay)
        val listView = dialogView.findViewById<ListView>(R.id.lvBarangays)

        var filteredList = barangayList.toMutableList()
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            filteredList.map { it.second }.toMutableList()
        )
        listView.adapter = adapter

        val dialog = AlertDialog.Builder(this)
            .setTitle("Select Barangay")
            .setView(dialogView)
            .setNegativeButton("Cancel", null)
            .create()

        etSearch.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s.toString().lowercase()
                filteredList = barangayList.filter {
                    it.second.lowercase().contains(query)
                }.toMutableList()
                adapter.clear()
                adapter.addAll(filteredList.map { it.second })
                adapter.notifyDataSetChanged()
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        listView.setOnItemClickListener { _, _, position, _ ->
            selectedBarangay = filteredList[position].second
            selectedBarangayId = filteredList[position].first
            etBarangay.setText(selectedBarangay)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun saveBarangayAndContinue() {
        if (selectedBarangay.isEmpty()) {
            etBarangay.error = "Please select a barangay"
            return
        }

        val uid = auth.currentUser?.uid ?: return
        btnContinue.isEnabled = false

        db.collection("users").document(uid)
            .update(mapOf(
                "barangay" to selectedBarangay,
                "barangayId" to selectedBarangayId
            ))
            .addOnSuccessListener {
                getSharedPreferences("bantay_prefs", MODE_PRIVATE)
                    .edit()
                    .putString("role", "resident")
                    .putString("uid", uid)
                    .putString("barangay", selectedBarangay)
                    .putString("barangayId", selectedBarangayId)
                    .apply()

                com.google.firebase.messaging.FirebaseMessaging.getInstance()
                    .subscribeToTopic("alerts")

                val intent = Intent(this, MainActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
            }
            .addOnFailureListener {
                btnContinue.isEnabled = true
                Toast.makeText(this, "Failed to save barangay", Toast.LENGTH_SHORT).show()
            }
    }
}
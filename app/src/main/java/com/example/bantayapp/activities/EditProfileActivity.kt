package com.example.bantayapp.activities

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.example.bantayapp.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class EditProfileActivity : AppCompatActivity() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private lateinit var etFirstName: EditText
    private lateinit var etLastName: EditText
    private lateinit var etBarangay: EditText
    private lateinit var tvEmail: TextView
    private lateinit var tvUid: TextView
    private lateinit var tvRole: TextView
    private lateinit var btnSave: Button
    private lateinit var btnCopyUid: ImageView

    private var selectedBarangay: String = ""
    private var selectedBarangayId: String = ""
    private var barangayList: List<Pair<String, String>> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit_profile)

        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }

        etFirstName = findViewById(R.id.etFirstName)
        etLastName = findViewById(R.id.etLastName)
        etBarangay = findViewById(R.id.etBarangay)
        tvEmail = findViewById(R.id.tvEmail)
        tvUid = findViewById(R.id.tvUid)
        tvRole = findViewById(R.id.tvRole)
        btnSave = findViewById(R.id.btnSave)
        btnCopyUid = findViewById(R.id.btnCopyUid)

        etBarangay.isFocusable = false
        etBarangay.setOnClickListener { showBarangayPicker() }

        btnCopyUid.setOnClickListener {
            val uid = tvUid.text.toString()
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("UID", uid)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(this, "UID copied to clipboard!", Toast.LENGTH_SHORT).show()
        }

        btnSave.setOnClickListener { saveProfile() }

        loadBarangays()
        loadProfile()
    }

    private fun loadBarangays() {
        db.collection("barangays")
            .orderBy("name")
            .get()
            .addOnSuccessListener { snapshot ->
                barangayList = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("barangayId") ?: return@mapNotNull null
                    val name = doc.getString("name") ?: return@mapNotNull null
                    Pair(id, name)
                }
            }
    }

    private fun loadProfile() {
        val uid = auth.currentUser?.uid ?: return

        db.collection("users").document(uid).get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    etFirstName.setText(document.getString("firstName") ?: "")
                    etLastName.setText(document.getString("lastName") ?: "")
                    tvEmail.text = document.getString("email") ?: ""
                    tvUid.text = uid

                    selectedBarangay = document.getString("barangay") ?: ""
                    selectedBarangayId = document.getString("barangayId") ?: ""
                    etBarangay.setText(selectedBarangay)

                    val role = document.getString("role") ?: "resident"
                    tvRole.text = if (role == "barangay_captain") "Barangay Captain" else "Resident"
                }
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to load profile", Toast.LENGTH_SHORT).show()
            }
    }

    private fun showBarangayPicker() {
        if (barangayList.isEmpty()) {
            Toast.makeText(this, "Loading barangays, please wait...", Toast.LENGTH_SHORT).show()
            loadBarangays()
            return
        }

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

    private fun saveProfile() {
        val firstName = etFirstName.text.toString().trim()
        val lastName = etLastName.text.toString().trim()

        if (firstName.isEmpty()) { etFirstName.error = "First name required"; return }
        if (lastName.isEmpty()) { etLastName.error = "Last name required"; return }
        if (selectedBarangay.isEmpty()) { etBarangay.error = "Please select a barangay"; return }

        btnSave.isEnabled = false
        btnSave.text = "Saving..."

        val uid = auth.currentUser?.uid ?: return

        val updates = hashMapOf<String, Any>(
            "firstName" to firstName,
            "lastName" to lastName,
            "barangay" to selectedBarangay,
            "barangayId" to selectedBarangayId
        )

        db.collection("users").document(uid)
            .update(updates)
            .addOnSuccessListener {
                getSharedPreferences("bantay_prefs", MODE_PRIVATE)
                    .edit()
                    .putString("barangay", selectedBarangay)
                    .putString("barangayId", selectedBarangayId)
                    .apply()

                val profileUpdates = com.google.firebase.auth.UserProfileChangeRequest.Builder()
                    .setDisplayName("$firstName $lastName")
                    .build()
                auth.currentUser?.updateProfile(profileUpdates)

                Toast.makeText(this, "Profile updated!", Toast.LENGTH_SHORT).show()
                btnSave.isEnabled = true
                btnSave.text = "Save Changes"
                finish()
            }
            .addOnFailureListener { e ->
                btnSave.isEnabled = true
                btnSave.text = "Save Changes"
                Toast.makeText(this, "Failed to update: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }
}
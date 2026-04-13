package com.example.bantayapp.activities

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.CircleCrop
import com.example.bantayapp.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class SuperAdminDashboardActivity : AppCompatActivity() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private lateinit var rvCaptains: RecyclerView
    private lateinit var btnCreateCaptain: Button
    private lateinit var btnAddBarangay: Button
    private lateinit var btnLogout: TextView
    private lateinit var tvCaptainCount: TextView

    private val captainsList = mutableListOf<Map<String, String>>()
    private lateinit var captainsAdapter: CaptainsAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_super_admin_dashboard)

        rvCaptains = findViewById(R.id.rvCaptains)
        btnCreateCaptain = findViewById(R.id.btnCreateCaptain)
        btnAddBarangay = findViewById(R.id.btnAddBarangay)
        btnLogout = findViewById(R.id.btnLogout)
        tvCaptainCount = findViewById(R.id.tvCaptainCount)

        captainsAdapter = CaptainsAdapter(captainsList) { captain ->
            showDemoteDialog(captain)
        }
        rvCaptains.layoutManager = LinearLayoutManager(this)
        rvCaptains.adapter = captainsAdapter

        btnCreateCaptain.setOnClickListener { showCreateCaptainDialog() }
        btnAddBarangay.setOnClickListener { showAddBarangayDialog() }

        btnLogout.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Log Out")
                .setMessage("Are you sure you want to log out?")
                .setPositiveButton("Log Out") { _, _ ->
                    auth.signOut()
                    val intent = Intent(this, LoginActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        loadCaptains()
        seedBarangaysIfNeeded()
    }

    private fun seedBarangaysIfNeeded() {
        db.collection("barangays").get()
            .addOnSuccessListener { snapshot ->
                if (snapshot.isEmpty) {
                    val defaultBarangays = listOf(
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
                    val batch = db.batch()
                    defaultBarangays.forEach { (id, name) ->
                        val ref = db.collection("barangays").document(id)
                        batch.set(ref, mapOf(
                            "barangayId" to id,
                            "name" to name,
                            "createdAt" to FieldValue.serverTimestamp()
                        ))
                    }
                    batch.commit()
                }
            }
    }

    private fun loadCaptains() {
        db.collection("users")
            .whereEqualTo("role", "barangay_captain")
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    captainsList.clear()
                    snapshot.documents.forEach { doc ->
                        captainsList.add(mapOf(
                            "uid" to (doc.getString("uid") ?: ""),
                            "name" to "${doc.getString("firstName")} ${doc.getString("lastName")}",
                            "email" to (doc.getString("email") ?: ""),
                            "barangay" to (doc.getString("barangay") ?: ""),
                            "avatarUrl" to (doc.getString("avatarUrl") ?: "")
                        ))
                    }
                    captainsAdapter.notifyDataSetChanged()
                    tvCaptainCount.text = "${captainsList.size} Barangay Captain(s)"
                }
            }
    }

    private fun showCreateCaptainDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_create_captain, null)
        val etFirstName = dialogView.findViewById<EditText>(R.id.etFirstName)
        val etLastName = dialogView.findViewById<EditText>(R.id.etLastName)
        val etEmail = dialogView.findViewById<EditText>(R.id.etEmail)
        val etPassword = dialogView.findViewById<EditText>(R.id.etPassword)
        val spinnerBarangay = dialogView.findViewById<Spinner>(R.id.spinnerBarangay)
        val btnCreate = dialogView.findViewById<Button>(R.id.btnCreate)
        val btnCancel = dialogView.findViewById<Button>(R.id.btnCancel)

        db.collection("barangays").get()
            .addOnSuccessListener { snapshot ->
                val barangays = snapshot.documents.map { doc ->
                    Pair(doc.getString("barangayId") ?: "", doc.getString("name") ?: "")
                }.sortedBy { it.second }

                val names = barangays.map { it.second }
                val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, names)
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                spinnerBarangay.adapter = adapter

                val dialog = AlertDialog.Builder(this)
                    .setView(dialogView)
                    .setCancelable(false)
                    .create()

                btnCreate.setOnClickListener {
                    val firstName = etFirstName.text.toString().trim()
                    val lastName = etLastName.text.toString().trim()
                    val email = etEmail.text.toString().trim()
                    val password = etPassword.text.toString().trim()
                    val selectedPos = spinnerBarangay.selectedItemPosition
                    val selectedBarangay = barangays[selectedPos]

                    if (firstName.isEmpty()) { etFirstName.error = "Required"; return@setOnClickListener }
                    if (lastName.isEmpty()) { etLastName.error = "Required"; return@setOnClickListener }
                    if (email.isEmpty()) { etEmail.error = "Required"; return@setOnClickListener }
                    if (password.length < 6) { etPassword.error = "Min 6 characters"; return@setOnClickListener }

                    btnCreate.isEnabled = false
                    btnCreate.text = "Creating..."

                    createCaptainAccount(
                        firstName, lastName, email, password,
                        selectedBarangay.first, selectedBarangay.second,
                        dialog, btnCreate
                    )
                }

                btnCancel.setOnClickListener { dialog.dismiss() }
                dialog.show()
            }
    }

    private fun createCaptainAccount(
        firstName: String, lastName: String,
        email: String, password: String,
        barangayId: String, barangay: String,
        dialog: AlertDialog, btnCreate: Button
    ) {
        auth.createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val newUid = auth.currentUser?.uid ?: return@addOnCompleteListener

                    val userData = hashMapOf(
                        "uid" to newUid,
                        "firstName" to firstName,
                        "lastName" to lastName,
                        "email" to email,
                        "barangay" to barangay,
                        "barangayId" to barangayId,
                        "role" to "barangay_captain",
                        "createdAt" to FieldValue.serverTimestamp()
                    )

                    db.collection("users").document(newUid).set(userData)
                        .addOnSuccessListener {
                            Toast.makeText(this, "Captain account created!", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                            auth.signOut()
                            Toast.makeText(this, "Please log in again as Super Admin", Toast.LENGTH_LONG).show()
                            val intent = Intent(this, LoginActivity::class.java)
                            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            startActivity(intent)
                        }
                        .addOnFailureListener { e ->
                            btnCreate.isEnabled = true
                            btnCreate.text = "Create"
                            Toast.makeText(this, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                } else {
                    btnCreate.isEnabled = true
                    btnCreate.text = "Create"
                    Toast.makeText(this, "Failed to create account: ${task.exception?.message}", Toast.LENGTH_LONG).show()
                }
            }
    }

    private fun showDemoteDialog(captain: Map<String, String>) {
        AlertDialog.Builder(this)
            .setTitle("Remove Captain")
            .setMessage("Demote ${captain["name"]} from ${captain["barangay"]} to resident?")
            .setPositiveButton("Demote") { _, _ ->
                val uid = captain["uid"] ?: return@setPositiveButton
                db.collection("users").document(uid)
                    .update("role", "resident")
                    .addOnSuccessListener {
                        Toast.makeText(this, "${captain["name"]} demoted to resident", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener {
                        Toast.makeText(this, "Failed to demote", Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddBarangayDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_barangay, null)
        val etName = dialogView.findViewById<EditText>(R.id.etBarangayName)
        val btnAdd = dialogView.findViewById<Button>(R.id.btnAddBarangay)
        val btnCancel = dialogView.findViewById<Button>(R.id.btnCancel)

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(false)
            .create()

        btnAdd.setOnClickListener {
            val name = etName.text.toString().trim()
            if (name.isEmpty()) { etName.error = "Name required"; return@setOnClickListener }

            val barangayId = "brgy_${name.lowercase().replace(" ", "_")}"

            db.collection("barangays").document(barangayId)
                .set(mapOf(
                    "barangayId" to barangayId,
                    "name" to name,
                    "createdAt" to FieldValue.serverTimestamp()
                ))
                .addOnSuccessListener {
                    Toast.makeText(this, "$name added!", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
                .addOnFailureListener {
                    Toast.makeText(this, "Failed to add barangay", Toast.LENGTH_SHORT).show()
                }
        }

        btnCancel.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    inner class CaptainsAdapter(
        private val items: MutableList<Map<String, String>>,
        private val onDemote: (Map<String, String>) -> Unit
    ) : RecyclerView.Adapter<CaptainsAdapter.ViewHolder>() {

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(R.id.tvCaptainName)
            val tvBarangay: TextView = view.findViewById(R.id.tvCaptainBarangay)
            val tvEmail: TextView = view.findViewById(R.id.tvCaptainEmail)
            val btnDemote: ImageView = view.findViewById(R.id.btnDemote)
            val imgAvatar: ImageView = view.findViewById(R.id.imgCaptainAvatar)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_captain, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val captain = items[position]
            holder.tvName.text = captain["name"]
            holder.tvBarangay.text = captain["barangay"]
            holder.tvEmail.text = captain["email"]
            holder.btnDemote.setOnClickListener { onDemote(captain) }

            val avatarUrl = captain["avatarUrl"] ?: ""
            if (avatarUrl.isNotEmpty()) {
                Glide.with(holder.itemView.context)
                    .load(avatarUrl)
                    .transform(CircleCrop())
                    .placeholder(R.drawable.ic_default_avatar)
                    .into(holder.imgAvatar)
            } else {
                holder.imgAvatar.setImageResource(R.drawable.ic_default_avatar)
            }
        }

        override fun getItemCount() = items.size
    }
}
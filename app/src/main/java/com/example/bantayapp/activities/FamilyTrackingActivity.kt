package com.example.bantayapp.activities

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.bantayapp.R
import com.example.bantayapp.adapters.FamilyMemberAdapter
import com.example.bantayapp.adapters.FamilyRequestAdapter
import com.example.bantayapp.models.FamilyMember
import com.example.bantayapp.models.FamilyRequest
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class FamilyTrackingActivity : AppCompatActivity() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private lateinit var rvFamilyMembers: RecyclerView
    private lateinit var rvRequests: RecyclerView
    private lateinit var fabAddFamily: FloatingActionButton
    private lateinit var btnMarkStatus: Button
    private lateinit var tvMyStatus: TextView
    private lateinit var tvRequestsHeader: TextView
    private lateinit var familyAdapter: FamilyMemberAdapter
    private lateinit var requestAdapter: FamilyRequestAdapter

    private val currentUid get() = auth.currentUser?.uid ?: ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_family_tracking)

        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }

        rvFamilyMembers = findViewById(R.id.rvFamilyMembers)
        rvRequests = findViewById(R.id.rvRequests)
        fabAddFamily = findViewById(R.id.fabAddFamily)
        btnMarkStatus = findViewById(R.id.btnMarkStatus)
        tvMyStatus = findViewById(R.id.tvMyStatus)
        tvRequestsHeader = findViewById(R.id.tvRequestsHeader)

        familyAdapter = FamilyMemberAdapter(mutableListOf())
        rvFamilyMembers.layoutManager = LinearLayoutManager(this)
        rvFamilyMembers.adapter = familyAdapter

        requestAdapter = FamilyRequestAdapter(
            mutableListOf(),
            onAccept = { request -> acceptRequest(request) },
            onDecline = { request -> declineRequest(request) }
        )
        rvRequests.layoutManager = LinearLayoutManager(this)
        rvRequests.adapter = requestAdapter

        fabAddFamily.setOnClickListener { showAddFamilyDialog() }
        btnMarkStatus.setOnClickListener { showMarkStatusDialog() }

        loadMyStatus()
        loadFamilyMembers()
        loadPendingRequests()
    }

    private fun loadMyStatus() {
        db.collection("users").document(currentUid).get()
            .addOnSuccessListener { doc ->
                val status = doc?.getString("status") ?: "Unknown"
                tvMyStatus.text = "My Status: $status"
                updateStatusColor(status)
            }
    }

    private fun updateStatusColor(status: String) {
        val color = when (status) {
            "Safe" -> android.graphics.Color.parseColor("#16A34A")
            "Evacuating" -> android.graphics.Color.parseColor("#F59E0B")
            "Need Help" -> android.graphics.Color.parseColor("#D32F2F")
            else -> android.graphics.Color.parseColor("#9E9E9E")
        }
        tvMyStatus.setTextColor(color)
    }

    private fun showMarkStatusDialog() {
        val statuses = arrayOf("Safe", "Evacuating", "Need Help")
        AlertDialog.Builder(this)
            .setTitle("Update My Status")
            .setItems(statuses) { _, which ->
                val selectedStatus = statuses[which]
                db.collection("users").document(currentUid)
                    .update("status", selectedStatus)
                    .addOnSuccessListener {
                        tvMyStatus.text = "My Status: $selectedStatus"
                        updateStatusColor(selectedStatus)
                        Toast.makeText(this, "Status updated to $selectedStatus", Toast.LENGTH_SHORT).show()
                    }
            }
            .show()
    }

    private fun showAddFamilyDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_family, null)
        val etUid = dialogView.findViewById<EditText>(R.id.etFamilyUid)
        val btnSend = dialogView.findViewById<Button>(R.id.btnSendRequest)
        val btnCancel = dialogView.findViewById<Button>(R.id.btnCancelRequest)

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(false)
            .create()

        btnSend.setOnClickListener {
            val targetUid = etUid.text.toString().trim()
            if (targetUid.isEmpty()) {
                etUid.error = "Please enter a UID"
                return@setOnClickListener
            }
            if (targetUid == currentUid) {
                etUid.error = "You cannot add yourself"
                return@setOnClickListener
            }
            sendFamilyRequest(targetUid)
            dialog.dismiss()
        }

        btnCancel.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun sendFamilyRequest(targetUid: String) {
        db.collection("users").document(targetUid).get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    Toast.makeText(this, "User not found", Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }

                val senderName = auth.currentUser?.displayName ?: "Unknown"

                val request = hashMapOf(
                    "fromUid" to currentUid,
                    "fromName" to senderName,
                    "status" to "pending",
                    "timestamp" to System.currentTimeMillis()
                )

                db.collection("users").document(targetUid)
                    .collection("familyRequests")
                    .document(currentUid)
                    .set(request)
                    .addOnSuccessListener {
                        Toast.makeText(this, "Request sent!", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener {
                        Toast.makeText(this, "Failed to send request", Toast.LENGTH_SHORT).show()
                    }
            }
            .addOnFailureListener {
                Toast.makeText(this, "User not found", Toast.LENGTH_SHORT).show()
            }
    }

    private fun loadPendingRequests() {
        db.collection("users").document(currentUid)
            .collection("familyRequests")
            .whereEqualTo("status", "pending")
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    val requests = snapshot.documents.mapNotNull { doc ->
                        FamilyRequest(
                            id = doc.id,
                            fromUid = doc.getString("fromUid") ?: "",
                            fromName = doc.getString("fromName") ?: "",
                            status = doc.getString("status") ?: ""
                        )
                    }
                    requestAdapter.updateList(requests)
                    tvRequestsHeader.visibility =
                        if (requests.isEmpty()) android.view.View.GONE
                        else android.view.View.VISIBLE
                }
            }
    }

    private fun acceptRequest(request: FamilyRequest) {
        val batch = db.batch()

        val requestRef = db.collection("users").document(currentUid)
            .collection("familyRequests").document(request.fromUid)
        batch.update(requestRef, "status", "accepted")

        val myFamilyRef = db.collection("users").document(currentUid)
            .collection("family").document(request.fromUid)
        batch.set(myFamilyRef, hashMapOf(
            "uid" to request.fromUid,
            "name" to request.fromName,
            "status" to "Unknown"
        ))

        val theirFamilyRef = db.collection("users").document(request.fromUid)
            .collection("family").document(currentUid)
        val myName = auth.currentUser?.displayName ?: "Unknown"
        batch.set(theirFamilyRef, hashMapOf(
            "uid" to currentUid,
            "name" to myName,
            "status" to "Unknown"
        ))

        batch.commit()
            .addOnSuccessListener {
                Toast.makeText(this, "${request.fromName} added to your family!", Toast.LENGTH_SHORT).show()
                loadFamilyMembers()
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to accept request", Toast.LENGTH_SHORT).show()
            }
    }

    private fun declineRequest(request: FamilyRequest) {
        db.collection("users").document(currentUid)
            .collection("familyRequests").document(request.fromUid)
            .update("status", "declined")
            .addOnSuccessListener {
                Toast.makeText(this, "Request declined", Toast.LENGTH_SHORT).show()
            }
    }

    private fun loadFamilyMembers() {
        db.collection("users").document(currentUid)
            .collection("family")
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    val members = snapshot.documents.mapNotNull { doc ->
                        val memberUid = doc.getString("uid") ?: return@mapNotNull null
                        val name = doc.getString("name") ?: ""

                        db.collection("users").document(memberUid).get()
                            .addOnSuccessListener { userDoc ->
                                val status = userDoc?.getString("status") ?: "Unknown"
                                val updatedMember = FamilyMember(
                                    uid = memberUid,
                                    name = name,
                                    status = status
                                )
                                familyAdapter.updateMember(updatedMember)
                            }

                        FamilyMember(uid = memberUid, name = name, status = "Loading...")
                    }
                    familyAdapter.updateList(members)
                }
            }
    }
}
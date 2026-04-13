package com.example.bantayapp.fragments

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.CircleCrop
import com.example.bantayapp.R
import com.example.bantayapp.activities.EditProfileActivity
import com.example.bantayapp.activities.FamilyTrackingActivity
import com.example.bantayapp.activities.FullScreenImageActivity
import com.example.bantayapp.activities.LoginActivity
import com.example.bantayapp.activities.PrivacyPolicyActivity
import com.example.bantayapp.helpers.CloudinaryUploader
import com.example.bantayapp.services.LocationTrackingService
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import java.io.File
import java.io.FileOutputStream

class ProfileFragment : Fragment() {

    private lateinit var tvFullName: TextView
    private lateinit var tvEmail: TextView
    private lateinit var btnLogout: Button
    private lateinit var layoutEditProfile: LinearLayout
    private lateinit var layoutFamilyTracking: LinearLayout
    private lateinit var layoutChangePassword: LinearLayout
    private lateinit var layoutPrivacyPolicy: LinearLayout
    private lateinit var imgAvatar: ImageView
    private lateinit var btnEditBadge: ImageView
    private lateinit var progressBar: ProgressBar
    private lateinit var progressAvatar: ProgressBar

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private val IMAGE_PICK_REQUEST = 3001

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_profile, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvFullName = view.findViewById(R.id.tvFullName)
        tvEmail = view.findViewById(R.id.tvEmail)
        btnLogout = view.findViewById(R.id.btnLogout)
        layoutEditProfile = view.findViewById(R.id.layoutEditProfile)
        layoutFamilyTracking = view.findViewById(R.id.layoutFamilyTracking)
        layoutChangePassword = view.findViewById(R.id.layoutChangePassword)
        layoutPrivacyPolicy = view.findViewById(R.id.layoutPrivacyPolicy)
        imgAvatar = view.findViewById(R.id.imgAvatar)
        btnEditBadge = view.findViewById(R.id.btnEditBadge)
        progressBar = view.findViewById(R.id.progressBar)
        progressAvatar = view.findViewById(R.id.progressAvatar)

        loadUserProfile()

        // Pencil badge — opens image picker
        btnEditBadge.setOnClickListener {
            val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            startActivityForResult(intent, IMAGE_PICK_REQUEST)
        }

        // Avatar image — opens fullscreen view
        imgAvatar.setOnClickListener {
            val uid = auth.currentUser?.uid ?: return@setOnClickListener
            db.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    if (!isAdded) return@addOnSuccessListener
                    val avatarUrl = doc?.getString("avatarUrl") ?: ""
                    if (avatarUrl.isNotEmpty()) {
                        val intent = Intent(requireContext(), FullScreenImageActivity::class.java)
                        intent.putExtra("imageUrl", avatarUrl)
                        startActivity(intent)
                    }
                }
        }

        layoutEditProfile.setOnClickListener {
            startActivity(Intent(requireContext(), EditProfileActivity::class.java))
        }

        layoutFamilyTracking.setOnClickListener {
            startActivity(Intent(requireContext(), FamilyTrackingActivity::class.java))
        }

        layoutChangePassword.setOnClickListener {
            showChangePasswordDialog()
        }

        layoutPrivacyPolicy.setOnClickListener {
            startActivity(Intent(requireContext(), PrivacyPolicyActivity::class.java))
        }

        btnLogout.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Log Out")
                .setMessage("Are you sure you want to log out?")
                .setPositiveButton("Log Out") { _, _ ->
                    requireActivity().getSharedPreferences("bantay_prefs", 0)
                        .edit().clear().apply()

                    requireActivity().stopService(
                        Intent(requireContext(), LocationTrackingService::class.java)
                    )

                    val uid = auth.currentUser?.uid
                    if (uid != null) {
                        db.collection("users").document(uid)
                            .update(mapOf(
                                "latitude" to null,
                                "longitude" to null,
                                "locationUpdatedAt" to null
                            ))
                    }

                    FirebaseMessaging.getInstance().unsubscribeFromTopic("alerts")
                    FirebaseMessaging.getInstance().deleteToken()
                        .addOnCompleteListener {
                            auth.signOut()
                            val intent = Intent(requireContext(), LoginActivity::class.java)
                            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            startActivity(intent)
                        }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun isValidPassword(password: String): Boolean {
        val hasLetter = password.any { it.isLetter() }
        val hasDigit = password.any { it.isDigit() }
        return password.length >= 6 && hasLetter && hasDigit
    }

    private fun showChangePasswordDialog() {
        val dialogView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_change_password, null)

        val etCurrentPassword = dialogView.findViewById<EditText>(R.id.etCurrentPassword)
        val etNewPassword = dialogView.findViewById<EditText>(R.id.etNewPassword)
        val etConfirmPassword = dialogView.findViewById<EditText>(R.id.etConfirmPassword)
        val btnChange = dialogView.findViewById<Button>(R.id.btnChangePassword)
        val btnCancel = dialogView.findViewById<Button>(R.id.btnCancel)
        val btnToggleCurrent = dialogView.findViewById<ImageView>(R.id.btnToggleCurrentPassword)
        val btnToggleNew = dialogView.findViewById<ImageView>(R.id.btnToggleNewPassword)
        val btnToggleConfirm = dialogView.findViewById<ImageView>(R.id.btnToggleConfirmPassword)

        var isCurrentVisible = false
        var isNewVisible = false
        var isConfirmVisible = false

        btnToggleCurrent.setOnClickListener {
            isCurrentVisible = !isCurrentVisible
            etCurrentPassword.inputType = if (isCurrentVisible)
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            etCurrentPassword.setSelection(etCurrentPassword.text?.length ?: 0)
            btnToggleCurrent.setImageResource(if (isCurrentVisible) R.drawable.ic_eye_open else R.drawable.ic_eye_closed)
        }

        btnToggleNew.setOnClickListener {
            isNewVisible = !isNewVisible
            etNewPassword.inputType = if (isNewVisible)
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            etNewPassword.setSelection(etNewPassword.text?.length ?: 0)
            btnToggleNew.setImageResource(if (isNewVisible) R.drawable.ic_eye_open else R.drawable.ic_eye_closed)
        }

        btnToggleConfirm.setOnClickListener {
            isConfirmVisible = !isConfirmVisible
            etConfirmPassword.inputType = if (isConfirmVisible)
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            etConfirmPassword.setSelection(etConfirmPassword.text?.length ?: 0)
            btnToggleConfirm.setImageResource(if (isConfirmVisible) R.drawable.ic_eye_open else R.drawable.ic_eye_closed)
        }

        etNewPassword.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                val newPassword = etNewPassword.text.toString().trim()
                if (newPassword.isNotEmpty() && !isValidPassword(newPassword)) {
                    etNewPassword.error = "Must have 1 letter and 1 number"
                }
            }
        }

        etConfirmPassword.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                val newPassword = etNewPassword.text.toString().trim()
                val confirm = etConfirmPassword.text.toString().trim()
                if (confirm.isNotEmpty() && confirm != newPassword) {
                    etConfirmPassword.error = "Passwords do not match"
                }
            }
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .setCancelable(false)
            .create()

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnChange.setOnClickListener {
            val currentPassword = etCurrentPassword.text.toString().trim()
            val newPassword = etNewPassword.text.toString().trim()
            val confirmPassword = etConfirmPassword.text.toString().trim()

            if (currentPassword.isEmpty()) { etCurrentPassword.error = "Required"; return@setOnClickListener }
            if (!isValidPassword(newPassword)) {
                etNewPassword.error = "Must have 1 letter and 1 number"
                return@setOnClickListener
            }
            if (newPassword != confirmPassword) { etConfirmPassword.error = "Passwords do not match"; return@setOnClickListener }
            if (newPassword == currentPassword) { etNewPassword.error = "New password must be different"; return@setOnClickListener }

            btnChange.isEnabled = false
            btnChange.text = "Updating..."

            val user = auth.currentUser ?: return@setOnClickListener
            val email = user.email ?: return@setOnClickListener
            val credential = EmailAuthProvider.getCredential(email, currentPassword)

            user.reauthenticate(credential)
                .addOnSuccessListener {
                    user.updatePassword(newPassword)
                        .addOnSuccessListener {
                            if (isAdded) {
                                Toast.makeText(requireContext(), "Password changed successfully!", Toast.LENGTH_SHORT).show()
                                dialog.dismiss()
                            }
                        }
                        .addOnFailureListener {
                            if (isAdded) {
                                btnChange.isEnabled = true
                                btnChange.text = "Update Password"
                                Toast.makeText(requireContext(), "Failed to update password", Toast.LENGTH_SHORT).show()
                            }
                        }
                }
                .addOnFailureListener {
                    if (isAdded) {
                        btnChange.isEnabled = true
                        btnChange.text = "Update Password"
                        etCurrentPassword.error = "Incorrect password"
                    }
                }
        }

        dialog.show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == IMAGE_PICK_REQUEST && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return
            uploadAvatar(uri)
        }
    }

    private fun uploadAvatar(uri: Uri) {
        if (!isAdded) return

        progressAvatar.visibility = View.VISIBLE
        imgAvatar.alpha = 0.5f
        imgAvatar.isClickable = false
        btnEditBadge.isClickable = false

        Glide.with(this)
            .load(uri)
            .transform(CircleCrop())
            .into(imgAvatar)

        val file = uriToFile(uri) ?: run {
            progressAvatar.visibility = View.GONE
            imgAvatar.alpha = 1f
            imgAvatar.isClickable = true
            btnEditBadge.isClickable = true
            Toast.makeText(requireContext(), "Failed to process image", Toast.LENGTH_SHORT).show()
            return
        }

        CloudinaryUploader.uploadImage(
            file = file,
            onSuccess = { imageUrl ->
                if (isAdded) {
                    requireActivity().runOnUiThread {
                        saveAvatarUrl(imageUrl)
                    }
                }
            },
            onFailure = { _ ->
                if (isAdded) {
                    requireActivity().runOnUiThread {
                        progressAvatar.visibility = View.GONE
                        imgAvatar.alpha = 1f
                        imgAvatar.isClickable = true
                        btnEditBadge.isClickable = true
                        loadUserProfile()
                        Toast.makeText(requireContext(), "Upload failed. Please try again.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    private fun saveAvatarUrl(imageUrl: String) {
        val uid = auth.currentUser?.uid ?: return

        db.collection("users").document(uid)
            .update("avatarUrl", imageUrl)
            .addOnSuccessListener {
                if (isAdded) {
                    progressAvatar.visibility = View.GONE
                    imgAvatar.alpha = 1f
                    imgAvatar.isClickable = true
                    btnEditBadge.isClickable = true
                    Toast.makeText(requireContext(), "Profile photo updated!", Toast.LENGTH_SHORT).show()
                    loadAvatarFromUrl(imageUrl)
                }
            }
            .addOnFailureListener {
                if (isAdded) {
                    progressAvatar.visibility = View.GONE
                    imgAvatar.alpha = 1f
                    imgAvatar.isClickable = true
                    btnEditBadge.isClickable = true
                    Toast.makeText(requireContext(), "Failed to save photo", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun loadAvatarFromUrl(url: String) {
        if (!isAdded) return
        Glide.with(this)
            .load(url)
            .transform(CircleCrop())
            .placeholder(R.drawable.ic_default_avatar)
            .error(R.drawable.ic_default_avatar)
            .into(imgAvatar)
    }

    override fun onResume() {
        super.onResume()
        loadUserProfile()
    }

    private fun loadUserProfile() {
        val uid = auth.currentUser?.uid ?: return
        progressBar.visibility = View.VISIBLE

        db.collection("users").document(uid).get()
            .addOnSuccessListener { document ->
                if (!isAdded) return@addOnSuccessListener
                progressBar.visibility = View.GONE

                if (document != null && document.exists()) {
                    val firstName = document.getString("firstName") ?: ""
                    val lastName = document.getString("lastName") ?: ""
                    val email = document.getString("email") ?: ""
                    val avatarUrl = document.getString("avatarUrl") ?: ""

                    tvFullName.text = "$firstName $lastName"
                    tvEmail.text = email

                    if (avatarUrl.isNotEmpty()) {
                        loadAvatarFromUrl(avatarUrl)
                    } else {
                        imgAvatar.setImageResource(R.drawable.ic_default_avatar)
                    }
                }
            }
            .addOnFailureListener {
                if (isAdded) {
                    progressBar.visibility = View.GONE
                    Toast.makeText(requireContext(), "Failed to load profile", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun uriToFile(uri: Uri): File? {
        return try {
            val inputStream = requireContext().contentResolver.openInputStream(uri) ?: return null
            val tempFile = File.createTempFile("avatar", ".jpg", requireContext().cacheDir)
            val outputStream = FileOutputStream(tempFile)
            inputStream.copyTo(outputStream)
            inputStream.close()
            outputStream.close()
            tempFile
        } catch (e: Exception) {
            null
        }
    }
}
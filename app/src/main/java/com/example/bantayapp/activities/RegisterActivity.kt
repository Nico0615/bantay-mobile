package com.example.bantayapp.activities

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.util.Patterns
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.example.bantayapp.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class RegisterActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    private lateinit var etFirstName: EditText
    private lateinit var etLastName: EditText
    private lateinit var etEmail: EditText
    private lateinit var etBarangay: EditText
    private lateinit var etPassword: EditText
    private lateinit var etConfirmPassword: EditText
    private lateinit var btnSignUp: Button
    private lateinit var tvLogin: TextView
    private lateinit var cbTerms: CheckBox
    private lateinit var tvTermsLink: TextView
    private lateinit var btnTogglePassword: ImageView
    private lateinit var btnToggleConfirmPassword: ImageView

    private var isPasswordVisible = false
    private var isConfirmPasswordVisible = false

    private var selectedBarangay: String = ""
    private var selectedBarangayId: String = ""
    private var barangayList: List<Pair<String, String>> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        etFirstName = findViewById(R.id.etFirstName)
        etLastName = findViewById(R.id.etLastName)
        etEmail = findViewById(R.id.etEmail)
        etBarangay = findViewById(R.id.etBarangay)
        etPassword = findViewById(R.id.etPassword)
        etConfirmPassword = findViewById(R.id.etConfirmPassword)
        btnSignUp = findViewById(R.id.btnSignUp)
        tvLogin = findViewById(R.id.tvLogin)
        cbTerms = findViewById(R.id.cbTerms)
        tvTermsLink = findViewById(R.id.tvTermsLink)
        btnTogglePassword = findViewById(R.id.btnTogglePassword)
        btnToggleConfirmPassword = findViewById(R.id.btnToggleConfirmPassword)

        etBarangay.isFocusable = false
        etBarangay.setOnClickListener { showBarangayPicker() }

        tvTermsLink.setOnClickListener {
            startActivity(Intent(this, TermsAndConditionsActivity::class.java))
        }

        // Validate password on focus loss
        etPassword.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                val password = etPassword.text.toString().trim()
                if (password.isNotEmpty() && !isValidPassword(password)) {
                    etPassword.error = "Must have 1 letter and 1 number"
                }
            }
        }

        // Validate confirm password on focus loss
        etConfirmPassword.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                val password = etPassword.text.toString().trim()
                val confirm = etConfirmPassword.text.toString().trim()
                if (confirm.isNotEmpty() && confirm != password) {
                    etConfirmPassword.error = "Passwords do not match"
                }
            }
        }

        // Password eye toggle
        btnTogglePassword.setOnClickListener {
            isPasswordVisible = !isPasswordVisible
            etPassword.inputType = if (isPasswordVisible)
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            else
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            etPassword.setSelection(etPassword.text?.length ?: 0)
            btnTogglePassword.setImageResource(
                if (isPasswordVisible) R.drawable.ic_eye_open else R.drawable.ic_eye_closed
            )
        }

        // Confirm password eye toggle
        btnToggleConfirmPassword.setOnClickListener {
            isConfirmPasswordVisible = !isConfirmPasswordVisible
            etConfirmPassword.inputType = if (isConfirmPasswordVisible)
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            else
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            etConfirmPassword.setSelection(etConfirmPassword.text?.length ?: 0)
            btnToggleConfirmPassword.setImageResource(
                if (isConfirmPasswordVisible) R.drawable.ic_eye_open else R.drawable.ic_eye_closed
            )
        }

        btnSignUp.setOnClickListener { registerUser() }

        tvLogin.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        loadBarangays()
    }

    private fun isValidPassword(password: String): Boolean {
        val hasLetter = password.any { it.isLetter() }
        val hasDigit = password.any { it.isDigit() }
        return password.length >= 6 && hasLetter && hasDigit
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
            .addOnFailureListener {
                Toast.makeText(this, "Failed to load barangays", Toast.LENGTH_SHORT).show()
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

    private fun registerUser() {
        val firstName = etFirstName.text.toString().trim()
        val lastName = etLastName.text.toString().trim()
        val email = etEmail.text.toString().trim()
        val password = etPassword.text.toString().trim()
        val confirmPassword = etConfirmPassword.text.toString().trim()

        if (firstName.isEmpty()) { etFirstName.error = "First name required"; return }
        if (lastName.isEmpty()) { etLastName.error = "Last name required"; return }
        if (email.isEmpty()) { etEmail.error = "Email required"; return }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { etEmail.error = "Enter valid email"; return }
        if (selectedBarangay.isEmpty()) { etBarangay.error = "Please select a barangay"; return }
        if (!isValidPassword(password)) {
            etPassword.error = "Must have 1 letter and 1 number"
            return
        }
        if (password != confirmPassword) { etConfirmPassword.error = "Passwords do not match"; return }
        if (!cbTerms.isChecked) {
            Toast.makeText(this, "Please read and agree to the Terms and Conditions to continue.", Toast.LENGTH_LONG).show()
            return
        }

        btnSignUp.isEnabled = false
        btnSignUp.text = "Creating account..."

        auth.createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener { task ->
                btnSignUp.isEnabled = true
                btnSignUp.text = "Sign Up"

                if (task.isSuccessful) {
                    val user = auth.currentUser
                    val uid = user?.uid

                    val profileUpdates = UserProfileChangeRequest.Builder()
                        .setDisplayName("$firstName $lastName")
                        .build()
                    user?.updateProfile(profileUpdates)

                    if (uid != null) {
                        val userData = hashMapOf(
                            "uid" to uid,
                            "firstName" to firstName,
                            "lastName" to lastName,
                            "email" to email,
                            "barangay" to selectedBarangay,
                            "barangayId" to selectedBarangayId,
                            "role" to "resident",
                            "createdAt" to FieldValue.serverTimestamp()
                        )

                        db.collection("users").document(uid).set(userData)
                            .addOnSuccessListener {
                                user.sendEmailVerification()
                                    .addOnCompleteListener {
                                        auth.signOut()
                                        showVerificationDialog(email)
                                    }
                            }
                            .addOnFailureListener { e ->
                                Toast.makeText(this, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
                            }
                    }
                } else {
                    Toast.makeText(this, "Registration failed. Please try again.", Toast.LENGTH_LONG).show()
                }
            }
    }

    private fun showVerificationDialog(email: String) {
        AlertDialog.Builder(this)
            .setTitle("Verify Your Email ✉️")
            .setMessage("We sent a verification link to:\n\n$email\n\nPlease check your inbox and click the link to verify your account before logging in.")
            .setCancelable(false)
            .setPositiveButton("Go to Login") { _, _ ->
                startActivity(Intent(this, LoginActivity::class.java))
                finish()
            }
            .setNeutralButton("Resend Email") { _, _ ->
                resendVerificationEmail(email)
            }
            .show()
    }

    private fun resendVerificationEmail(email: String) {
        val password = etPassword.text.toString().trim()
        auth.signInWithEmailAndPassword(email, password)
            .addOnSuccessListener {
                auth.currentUser?.sendEmailVerification()
                    ?.addOnSuccessListener {
                        auth.signOut()
                        Toast.makeText(this, "Verification email resent!", Toast.LENGTH_SHORT).show()
                        showVerificationDialog(email)
                    }
                    ?.addOnFailureListener {
                        auth.signOut()
                        Toast.makeText(this, "Failed to resend email", Toast.LENGTH_SHORT).show()
                    }
            }
    }
}
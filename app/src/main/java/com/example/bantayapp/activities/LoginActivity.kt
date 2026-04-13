package com.example.bantayapp.activities

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.util.Patterns
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.bantayapp.MainActivity
import com.example.bantayapp.R
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class LoginActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var googleSignInClient: GoogleSignInClient

    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText
    private lateinit var btnLogin: Button
    private lateinit var tvRegister: TextView
    private lateinit var tvForgot: TextView
    private lateinit var btnGoogle: LinearLayout
    private lateinit var btnTogglePassword: ImageView

    private var isPasswordVisible = false
    private val RC_GOOGLE_SIGN_IN = 9001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        if (auth.currentUser != null) {
            val prefs = getSharedPreferences("bantay_prefs", MODE_PRIVATE)
            val cachedRole = prefs.getString("role", null)
            if (cachedRole != null) { goToMain(); return }
            else { fetchRoleAndGoMain(auth.currentUser!!.uid); return }
        }

        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        btnLogin = findViewById(R.id.btnLogin)
        tvRegister = findViewById(R.id.tvSignUp)
        tvForgot = findViewById(R.id.tvForgot)
        btnGoogle = findViewById(R.id.btnGoogle)
        btnTogglePassword = findViewById(R.id.btnTogglePassword)

        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        googleSignInClient = GoogleSignIn.getClient(this, gso)

        // Eye toggle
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

        btnLogin.setOnClickListener { loginUser() }
        tvRegister.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
        tvForgot.setOnClickListener { showForgotPasswordDialog() }
        btnGoogle.setOnClickListener {
            val signInIntent = googleSignInClient.signInIntent
            startActivityForResult(signInIntent, RC_GOOGLE_SIGN_IN)
        }
    }

    private fun showLoading(show: Boolean) {
        btnLogin.isEnabled = !show
        btnLogin.text = if (show) "Logging in..." else "Log In"
        btnGoogle.isEnabled = !show
        btnGoogle.alpha = if (show) 0.5f else 1f
        etEmail.isEnabled = !show
        etPassword.isEnabled = !show
    }

    private fun showForgotPasswordDialog() {
        val emailInput = EditText(this).apply {
            hint = "Enter your email"
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setPadding(48, 32, 48, 32)
            setBackgroundResource(R.drawable.rounded_edittext)
        }

        AlertDialog.Builder(this)
            .setTitle("Forgot Password")
            .setMessage("Enter your email and we'll send you a reset link.")
            .setView(emailInput)
            .setPositiveButton("Send Reset Link") { _, _ ->
                val email = emailInput.text.toString().trim()
                if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                    Toast.makeText(this, "Please enter a valid email", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                sendPasswordReset(email)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun sendPasswordReset(email: String) {
        auth.sendPasswordResetEmail(email)
            .addOnSuccessListener {
                Toast.makeText(this, "Reset link sent to $email", Toast.LENGTH_LONG).show()
            }
            .addOnFailureListener {
                Toast.makeText(this, "No account found with this email.", Toast.LENGTH_LONG).show()
            }
    }

    private fun loginUser() {
        val email = etEmail.text.toString().trim()
        val password = etPassword.text.toString().trim()

        if (email.isEmpty()) { etEmail.error = "Email required"; return }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { etEmail.error = "Enter valid email"; return }
        if (password.isEmpty()) { etPassword.error = "Password required"; return }

        showLoading(true)

        auth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val user = auth.currentUser ?: return@addOnCompleteListener

                    db.collection("users").document(user.uid).get()
                        .addOnSuccessListener { doc ->
                            val role = doc?.getString("role") ?: "resident"

                            if (role == "super_admin") {
                                fetchRoleAndGoMain(user.uid)
                                return@addOnSuccessListener
                            }

                            if (role == "resident" && !user.isEmailVerified) {
                                showLoading(false)
                                auth.signOut()
                                showNotVerifiedDialog(email, password)
                            } else {
                                fetchRoleAndGoMain(user.uid)
                            }
                        }
                        .addOnFailureListener {
                            showLoading(false)
                            fetchRoleAndGoMain(user.uid)
                        }
                } else {
                    showLoading(false)
                    Toast.makeText(this, "Incorrect email or password. Please try again.", Toast.LENGTH_LONG).show()
                }
            }
    }

    private fun showNotVerifiedDialog(email: String, password: String) {
        AlertDialog.Builder(this)
            .setTitle("Email Not Verified ✉️")
            .setMessage("Please verify your email before logging in.\n\nCheck your inbox for the verification link.")
            .setPositiveButton("OK", null)
            .setNeutralButton("Resend Email") { _, _ ->
                resendVerificationEmail(email, password)
            }
            .show()
    }

    private fun resendVerificationEmail(email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password)
            .addOnSuccessListener {
                auth.currentUser?.sendEmailVerification()
                    ?.addOnSuccessListener {
                        auth.signOut()
                        Toast.makeText(this, "Verification email resent!", Toast.LENGTH_SHORT).show()
                    }
                    ?.addOnFailureListener {
                        auth.signOut()
                        Toast.makeText(this, "Failed to resend email", Toast.LENGTH_SHORT).show()
                    }
            }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == RC_GOOGLE_SIGN_IN) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            try {
                val account = task.getResult(ApiException::class.java)
                firebaseAuthWithGoogle(account.idToken!!)
            } catch (e: ApiException) {
                Toast.makeText(this, "Google Sign-In failed. Please try again.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun firebaseAuthWithGoogle(idToken: String) {
        showLoading(true)
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        auth.signInWithCredential(credential)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val user = auth.currentUser ?: return@addOnCompleteListener
                    val uid = user.uid

                    db.collection("users").document(uid).get()
                        .addOnSuccessListener { doc ->
                            if (!doc.exists()) {
                                val nameParts = (user.displayName ?: "").split(" ")
                                val firstName = nameParts.firstOrNull() ?: ""
                                val lastName = nameParts.drop(1).joinToString(" ")

                                val userData = hashMapOf(
                                    "uid" to uid,
                                    "firstName" to firstName,
                                    "lastName" to lastName,
                                    "email" to (user.email ?: ""),
                                    "role" to "resident",
                                    "barangay" to "",
                                    "barangayId" to "",
                                    "createdAt" to FieldValue.serverTimestamp()
                                )

                                db.collection("users").document(uid).set(userData)
                                    .addOnSuccessListener {
                                        val intent = Intent(this, GoogleBarangayPickerActivity::class.java)
                                        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                        startActivity(intent)
                                    }
                            } else {
                                fetchRoleAndGoMain(uid)
                            }
                        }
                } else {
                    showLoading(false)
                    Toast.makeText(this, "Authentication failed. Please try again.", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun fetchRoleAndGoMain(uid: String) {
        db.collection("users").document(uid).get()
            .addOnSuccessListener { document ->
                val role = document?.getString("role") ?: "resident"
                val barangayId = document?.getString("barangayId") ?: ""
                val barangay = document?.getString("barangay") ?: ""

                getSharedPreferences("bantay_prefs", MODE_PRIVATE)
                    .edit()
                    .putString("role", role)
                    .putString("uid", uid)
                    .putString("barangayId", barangayId)
                    .putString("barangay", barangay)
                    .apply()

                com.google.firebase.messaging.FirebaseMessaging.getInstance()
                    .subscribeToTopic("alerts")

                when (role) {
                    "super_admin" -> {
                        val intent = Intent(this, SuperAdminDashboardActivity::class.java)
                        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        startActivity(intent)
                        finish()
                    }
                    else -> goToMain()
                }
            }
            .addOnFailureListener {
                showLoading(false)
                goToMain()
            }
    }

    private fun goToMain() {
        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}
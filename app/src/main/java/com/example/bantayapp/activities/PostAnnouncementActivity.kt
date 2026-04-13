package com.example.bantayapp.activities

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.example.bantayapp.helpers.CloudinaryUploader
import com.example.bantayapp.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import java.io.FileOutputStream

class PostAnnouncementActivity : AppCompatActivity() {

    private lateinit var etTitle: EditText
    private lateinit var etBody: EditText
    private lateinit var llImageThumbnails: LinearLayout
    private lateinit var tvImageCount: TextView
    private lateinit var btnPickImage: Button
    private lateinit var btnPost: Button
    private lateinit var btnBack: ImageView

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private val selectedImageUris = mutableListOf<Uri>()
    private val IMAGE_PICK_REQUEST = 2001
    private val MAX_IMAGES = 3

    private var isEditMode = false
    private var editDocumentId = ""
    private var existingImageUrls = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_post_announcement)

        etTitle = findViewById(R.id.etTitle)
        etBody = findViewById(R.id.etBody)
        llImageThumbnails = findViewById(R.id.llImageThumbnails)
        tvImageCount = findViewById(R.id.tvImageCount)
        btnPickImage = findViewById(R.id.btnPickImage)
        btnPost = findViewById(R.id.btnPost)
        btnBack = findViewById(R.id.btnBack)

        isEditMode = intent.getBooleanExtra("isEditMode", false)
        if (isEditMode) {
            editDocumentId = intent.getStringExtra("documentId") ?: ""
            etTitle.setText(intent.getStringExtra("title") ?: "")
            etBody.setText(intent.getStringExtra("body") ?: "")
            val urls = intent.getStringArrayListExtra("imageUrls") ?: arrayListOf()
            existingImageUrls.addAll(urls)
            btnPost.text = "Update Announcement"
            // Show existing images as thumbnails
            urls.forEach { url -> addUrlThumbnail(url) }
            updateImageCount()
        }

        btnBack.setOnClickListener { finish() }

        btnPickImage.setOnClickListener {
            val total = selectedImageUris.size + existingImageUrls.size
            if (total >= MAX_IMAGES) {
                Toast.makeText(this, "Maximum $MAX_IMAGES images allowed", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            startActivityForResult(intent, IMAGE_PICK_REQUEST)
        }

        btnPost.setOnClickListener { postAnnouncement() }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == IMAGE_PICK_REQUEST && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            selectedImageUris.add(uri)
            addUriThumbnail(uri)
            updateImageCount()
        }
    }

    private fun addUriThumbnail(uri: Uri) {
        val frame = buildThumbnailFrame()
        val imgView = frame.getChildAt(0) as ImageView
        Glide.with(this).load(uri).centerCrop().into(imgView)

        val btnRemove = frame.getChildAt(1) as ImageView
        btnRemove.setOnClickListener {
            selectedImageUris.remove(uri)
            llImageThumbnails.removeView(frame)
            updateImageCount()
        }
        llImageThumbnails.addView(frame)
    }

    private fun addUrlThumbnail(url: String) {
        val frame = buildThumbnailFrame()
        val imgView = frame.getChildAt(0) as ImageView
        Glide.with(this).load(url).centerCrop().into(imgView)

        val btnRemove = frame.getChildAt(1) as ImageView
        btnRemove.setOnClickListener {
            existingImageUrls.remove(url)
            llImageThumbnails.removeView(frame)
            updateImageCount()
        }
        llImageThumbnails.addView(frame)
    }

    private fun buildThumbnailFrame(): FrameLayout {
        val frame = FrameLayout(this)
        val sizePx = (90 * resources.displayMetrics.density).toInt()
        val marginPx = (8 * resources.displayMetrics.density).toInt()
        val params = LinearLayout.LayoutParams(sizePx, sizePx)
        params.marginEnd = marginPx
        frame.layoutParams = params

        // Thumbnail image
        val imgView = ImageView(this)
        imgView.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        imgView.scaleType = ImageView.ScaleType.CENTER_CROP
        imgView.setBackgroundResource(R.drawable.bg_urgency_banner)
        imgView.clipToOutline = true
        frame.addView(imgView)

        // Remove button
        val btnRemove = ImageView(this)
        val removeSize = (22 * resources.displayMetrics.density).toInt()
        val removeParams = FrameLayout.LayoutParams(removeSize, removeSize)
        removeParams.gravity = android.view.Gravity.TOP or android.view.Gravity.END
        btnRemove.layoutParams = removeParams
        btnRemove.setImageResource(android.R.drawable.ic_delete)
        btnRemove.setColorFilter(android.graphics.Color.WHITE)
        btnRemove.setBackgroundColor(android.graphics.Color.parseColor("#88000000"))
        frame.addView(btnRemove)

        return frame
    }

    private fun updateImageCount() {
        val total = selectedImageUris.size + existingImageUrls.size
        tvImageCount.text = "$total/$MAX_IMAGES"
        btnPickImage.isEnabled = total < MAX_IMAGES
        btnPickImage.alpha = if (total < MAX_IMAGES) 1f else 0.5f
    }

    private fun postAnnouncement() {
        val title = etTitle.text.toString().trim()
        val body = etBody.text.toString().trim()

        if (title.isEmpty()) { etTitle.error = "Title is required"; return }
        if (body.isEmpty()) { etBody.error = "Message is required"; return }

        btnPost.isEnabled = false
        btnPost.text = if (isEditMode) "Updating..." else "Posting..."

        if (selectedImageUris.isEmpty()) {
            saveToFirestore(title, body, existingImageUrls)
        } else {
            uploadAllImages(title, body)
        }
    }

    private fun uploadAllImages(title: String, body: String) {
        val uploadedUrls = mutableListOf<String>()
        uploadedUrls.addAll(existingImageUrls)
        var remaining = selectedImageUris.size

        selectedImageUris.forEach { uri ->
            val file = uriToFile(uri) ?: run {
                remaining--
                if (remaining == 0) saveToFirestore(title, body, uploadedUrls)
                return@forEach
            }

            CloudinaryUploader.uploadImage(
                file = file,
                onSuccess = { imageUrl ->
                    runOnUiThread {
                        uploadedUrls.add(imageUrl)
                        remaining--
                        if (remaining == 0) saveToFirestore(title, body, uploadedUrls)
                    }
                },
                onFailure = { error ->
                    runOnUiThread {
                        remaining--
                        if (remaining == 0) saveToFirestore(title, body, uploadedUrls)
                        Toast.makeText(this, "One image failed to upload: $error", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
    }

    private fun saveToFirestore(title: String, body: String, imageUrls: List<String>) {
        val uid = auth.currentUser?.uid ?: return
        val displayName = auth.currentUser?.displayName ?: "Barangay Captain"

        val prefs = getSharedPreferences("bantay_prefs", MODE_PRIVATE)
        val barangayId = prefs.getString("barangayId", "") ?: ""
        val barangay = prefs.getString("barangay", "") ?: ""

        if (isEditMode && editDocumentId.isNotEmpty()) {
            db.collection("announcements")
                .document(editDocumentId)
                .update(mapOf(
                    "title" to title,
                    "body" to body,
                    "imageUrls" to imageUrls
                ))
                .addOnSuccessListener {
                    Toast.makeText(this, "Announcement updated!", Toast.LENGTH_SHORT).show()
                    finish()
                }
                .addOnFailureListener { e ->
                    btnPost.isEnabled = true
                    btnPost.text = "Update Announcement"
                    Toast.makeText(this, "Update failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        } else {
            db.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    val avatarUrl = doc?.getString("avatarUrl") ?: ""

                    val data = hashMapOf(
                        "uid" to uid,
                        "posterName" to displayName,
                        "avatarUrl" to avatarUrl,
                        "title" to title,
                        "body" to body,
                        "imageUrls" to imageUrls,
                        "timestamp" to System.currentTimeMillis(),
                        "likes" to 0,
                        "comments" to 0,
                        "shares" to 0,
                        "barangayId" to barangayId,
                        "barangay" to barangay
                    )

                    db.collection("announcements")
                        .add(data)
                        .addOnSuccessListener {
                            Toast.makeText(this, "Announcement posted!", Toast.LENGTH_SHORT).show()
                            finish()
                        }
                        .addOnFailureListener { e ->
                            btnPost.isEnabled = true
                            btnPost.text = "Post Announcement"
                            Toast.makeText(this, "Failed to post: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                }
                .addOnFailureListener {
                    btnPost.isEnabled = true
                    btnPost.text = "Post Announcement"
                    Toast.makeText(this, "Failed to fetch profile", Toast.LENGTH_SHORT).show()
                }
        }
    }

    private fun uriToFile(uri: Uri): File? {
        return try {
            val inputStream = contentResolver.openInputStream(uri) ?: return null
            val tempFile = File.createTempFile("upload", ".jpg", cacheDir)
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
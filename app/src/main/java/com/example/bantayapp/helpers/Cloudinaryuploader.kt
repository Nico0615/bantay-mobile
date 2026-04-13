package com.example.bantayapp.helpers

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException

object CloudinaryUploader {

    private const val CLOUD_NAME = "dc17py4n0"
    private const val UPLOAD_PRESET = "bantay"
    private val client = OkHttpClient()

    fun uploadImage(
        file: File,
        onSuccess: (imageUrl: String) -> Unit,
        onFailure: (error: String) -> Unit
    ) {
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                file.name,
                file.asRequestBody("image/*".toMediaTypeOrNull())
            )
            .addFormDataPart("upload_preset", UPLOAD_PRESET)
            .build()

        val request = Request.Builder()
            .url("https://api.cloudinary.com/v1_1/$CLOUD_NAME/image/upload")
            .post(requestBody)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                onFailure(e.message ?: "Upload failed")
            }

            override fun onResponse(call: Call, response: Response) {
                val body = response.body?.string()
                if (response.isSuccessful && body != null) {
                    val json = JSONObject(body)
                    val url = json.getString("secure_url")
                    onSuccess(url)
                } else {
                    onFailure("Upload failed: ${response.code}")
                }
            }
        })
    }
}
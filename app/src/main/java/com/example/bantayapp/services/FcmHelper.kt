package com.example.bantayapp.services

import android.content.Context
import android.util.Log
import com.example.bantayapp.R
import com.google.auth.oauth2.ServiceAccountCredentials
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException

object FcmHelper {

    private const val TAG = "FcmHelper"
    private const val PROJECT_ID = "bantay-app-d9cc9"
    private const val FCM_URL = "https://fcm.googleapis.com/v1/projects/$PROJECT_ID/messages:send"
    private const val TOPIC = "alerts"

    private val client = OkHttpClient()

    fun sendAlertNotification(
        context: Context,
        alertType: String,
        message: String
    ) {
        Thread {
            try {
                val accessToken = getAccessToken(context)
                if (accessToken == null) {
                    Log.e(TAG, "Failed to get access token")
                    return@Thread
                }

                val notification = JSONObject().apply {
                    put("title", "⚠️ $alertType")
                    put("body", message)
                }

                val topicMessage = JSONObject().apply {
                    put("topic", TOPIC)
                    put("notification", notification)
                    put("data", JSONObject().apply {
                        put("type", alertType)
                        put("message", message)
                    })
                }

                val payload = JSONObject().apply {
                    put("message", topicMessage)
                }

                val requestBody = payload.toString()
                    .toRequestBody("application/json".toMediaTypeOrNull())

                val request = Request.Builder()
                    .url(FCM_URL)
                    .post(requestBody)
                    .addHeader("Authorization", "Bearer $accessToken")
                    .addHeader("Content-Type", "application/json")
                    .build()

                client.newCall(request).enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        Log.e(TAG, "FCM request failed: ${e.message}")
                    }

                    override fun onResponse(call: Call, response: Response) {
                        if (response.isSuccessful) {
                            Log.d(TAG, "Notification sent successfully!")
                        } else {
                            Log.e(TAG, "FCM error: ${response.code} - ${response.body?.string()}")
                        }
                    }
                })

            } catch (e: Exception) {
                Log.e(TAG, "Error sending notification: ${e.message}", e)
            }
        }.start()
    }

    private fun getAccessToken(context: Context): String? {
        return try {
            val inputStream = context.resources.openRawResource(R.raw.service_account)
            val credentials = ServiceAccountCredentials
                .fromStream(inputStream)
                .createScoped(listOf("https://www.googleapis.com/auth/firebase.messaging"))
            credentials.refreshIfExpired()
            credentials.accessToken.tokenValue
        } catch (e: Exception) {
            Log.e(TAG, "Error getting access token: ${e.message}", e)
            null
        }
    }
}
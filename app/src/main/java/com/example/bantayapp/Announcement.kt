package com.example.bantayapp

data class Announcement(
    val id: String = "",
    val uid: String = "",
    val posterName: String = "",
    val avatarUrl: String = "",
    val title: String = "",
    val body: String = "",
    val imageUrls: List<String> = emptyList(),
    val timestamp: Long = 0L,
    val likes: Int = 0,
    val comments: Int = 0,
    val shares: Int = 0
)
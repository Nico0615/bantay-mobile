package com.example.bantayapp

data class Alert(
    val id: String = "",
    val uid: String = "",
    val posterName: String = "",
    val type: String = "",
    val message: String = "",
    val timestamp: Long = 0L
)
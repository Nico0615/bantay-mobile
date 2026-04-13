package com.example.bantayapp.models

data class FamilyRequest(
    val id: String = "",
    val fromUid: String = "",
    val fromName: String = "",
    val status: String = "pending"
)
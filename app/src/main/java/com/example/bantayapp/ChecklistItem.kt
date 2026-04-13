package com.example.bantayapp

data class ChecklistItem(
    val id: String = "",
    val name: String = "",
    val isChecked: Boolean = false,
    val isDefault: Boolean = true
)
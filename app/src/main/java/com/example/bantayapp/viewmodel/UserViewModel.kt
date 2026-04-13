package com.example.bantayapp.viewmodel

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel

class UserViewModel : ViewModel() {
    val role = MutableLiveData<String>("resident")
    val uid = MutableLiveData<String>("")
    val firstName = MutableLiveData<String>("")
    val barangayId = MutableLiveData<String>("")
    val barangay = MutableLiveData<String>("")
}
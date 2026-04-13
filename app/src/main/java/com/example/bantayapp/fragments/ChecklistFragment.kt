package com.example.bantayapp.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.bantayapp.adapters.ChecklistAdapter
import com.example.bantayapp.ChecklistItem
import com.example.bantayapp.R
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class ChecklistFragment : Fragment() {

    private lateinit var rvChecklist: RecyclerView
    private lateinit var fabAddItem: FloatingActionButton
    private lateinit var btnReset: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvProgressLabel: TextView
    private lateinit var tvProgressPercent: TextView
    private lateinit var pbChecklist: ProgressBar
    private lateinit var adapter: ChecklistAdapter

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private val defaultItems = listOf(
        "Flashlight",
        "Charger",
        "Water (1 gallon per person)",
        "Important Documents (IDs, insurance)",
        "Batteries",
        "First Aid Kit",
        "Extra Clothes and Blanket"
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_checklist, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvChecklist = view.findViewById(R.id.rvChecklist)
        fabAddItem = view.findViewById(R.id.fabAddItem)
        btnReset = view.findViewById(R.id.btnReset)
        progressBar = view.findViewById(R.id.progressBar)
        tvProgressLabel = view.findViewById(R.id.tvProgressLabel)
        tvProgressPercent = view.findViewById(R.id.tvProgressPercent)
        pbChecklist = view.findViewById(R.id.pbChecklist)

        adapter = ChecklistAdapter(
            items = mutableListOf(),
            onCheckedChanged = { item ->
                updateItemInFirestore(item)
                updateProgress()
            },
            onDeleteItem = { item -> deleteItem(item) }
        )
        rvChecklist.layoutManager = LinearLayoutManager(requireContext())
        rvChecklist.adapter = adapter

        loadChecklist()

        fabAddItem.setOnClickListener { showAddItemDialog() }
        btnReset.setOnClickListener { showResetDialog() }
    }

    private fun updateProgress() {
        val items = adapter.getItems()
        val total = items.size
        val checked = items.count { it.isChecked }
        val percent = if (total > 0) (checked * 100) / total else 0

        tvProgressLabel.text = "$checked of $total items packed"
        tvProgressPercent.text = "$percent%"
        pbChecklist.progress = percent
    }

    private fun showResetDialog() {
        AlertDialog.Builder(requireContext())
            .setTitle("Reset Checklist")
            .setMessage("Uncheck all checked items?")
            .setPositiveButton("Reset") { _, _ -> resetChecklist() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun resetChecklist() {
        val uid = auth.currentUser?.uid ?: return
        val items = adapter.getItems()
        val checkedItems = items.filter { it.isChecked }

        if (checkedItems.isEmpty()) {
            Toast.makeText(requireContext(), "Nothing to reset!", Toast.LENGTH_SHORT).show()
            return
        }

        val batch = db.batch()
        checkedItems.forEach { item ->
            val ref = db.collection("users").document(uid)
                .collection("checklist").document(item.id)
            batch.update(ref, "isChecked", false)
        }

        batch.commit()
            .addOnSuccessListener {
                val updatedItems = items.map { it.copy(isChecked = false) }
                adapter.updateList(updatedItems)
                updateProgress()
                if (isAdded) Toast.makeText(requireContext(), "Checklist reset!", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener {
                if (isAdded) Toast.makeText(requireContext(), "Failed to reset checklist", Toast.LENGTH_SHORT).show()
            }
    }

    private fun loadChecklist() {
        val uid = auth.currentUser?.uid ?: return
        progressBar.visibility = View.VISIBLE

        db.collection("users").document(uid)
            .collection("checklist")
            .get()
            .addOnSuccessListener { snapshot ->
                if (!isAdded) return@addOnSuccessListener
                progressBar.visibility = View.GONE

                if (snapshot.isEmpty) {
                    populateDefaultChecklist(uid)
                } else {
                    val items = snapshot.documents.map { doc ->
                        ChecklistItem(
                            id = doc.id,
                            name = doc.getString("name") ?: "",
                            isChecked = doc.getBoolean("isChecked") ?: false,
                            isDefault = doc.getBoolean("isDefault") ?: true
                        )
                    }
                    adapter.updateList(items)
                    updateProgress()
                }
            }
            .addOnFailureListener {
                if (isAdded) {
                    progressBar.visibility = View.GONE
                    Toast.makeText(requireContext(), "Failed to load checklist", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun populateDefaultChecklist(uid: String) {
        val batch = db.batch()
        val checklistRef = db.collection("users").document(uid).collection("checklist")

        defaultItems.forEach { itemName ->
            val docRef = checklistRef.document()
            batch.set(docRef, mapOf(
                "name" to itemName,
                "isChecked" to false,
                "isDefault" to true
            ))
        }

        batch.commit()
            .addOnSuccessListener { loadChecklist() }
            .addOnFailureListener {
                if (isAdded) {
                    progressBar.visibility = View.GONE
                    Toast.makeText(requireContext(), "Failed to load default checklist", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun updateItemInFirestore(item: ChecklistItem) {
        val uid = auth.currentUser?.uid ?: return
        db.collection("users").document(uid)
            .collection("checklist")
            .document(item.id)
            .update("isChecked", item.isChecked)
    }

    private fun deleteItem(item: ChecklistItem) {
        val uid = auth.currentUser?.uid ?: return

        AlertDialog.Builder(requireContext())
            .setTitle("Delete Item")
            .setMessage("Remove \"${item.name}\" from your checklist?")
            .setPositiveButton("Delete") { _, _ ->
                db.collection("users").document(uid)
                    .collection("checklist")
                    .document(item.id)
                    .delete()
                    .addOnSuccessListener {
                        val index = adapter.getItems().indexOfFirst { it.id == item.id }
                        if (index != -1) adapter.removeItem(index)
                        updateProgress()
                        if (isAdded) Toast.makeText(requireContext(), "Item removed", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener {
                        if (isAdded) Toast.makeText(requireContext(), "Failed to delete item", Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddItemDialog() {
        val editText = EditText(requireContext()).apply {
            hint = "Extra phone charger"
            setPadding(48, 32, 48, 32)
            setBackgroundResource(R.drawable.rounded_edittext)

        }

        AlertDialog.Builder(requireContext())
            .setTitle("Add Item")
            .setView(editText)
            .setPositiveButton("Add") { _, _ ->
                val name = editText.text.toString().trim()
                if (name.isNotEmpty()) {
                    addCustomItem(name)
                } else {
                    Toast.makeText(requireContext(), "Item name cannot be empty", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun addCustomItem(name: String) {
        val uid = auth.currentUser?.uid ?: return

        db.collection("users").document(uid)
            .collection("checklist")
            .add(mapOf("name" to name, "isChecked" to false, "isDefault" to false))
            .addOnSuccessListener { docRef ->
                val newItem = ChecklistItem(id = docRef.id, name = name, isChecked = false, isDefault = false)
                adapter.addItem(newItem)
                updateProgress()
                if (isAdded) Toast.makeText(requireContext(), "Item added!", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener {
                if (isAdded) Toast.makeText(requireContext(), "Failed to add item", Toast.LENGTH_SHORT).show()
            }
    }
}
package com.example.bantayapp.adapters

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import com.example.bantayapp.Alert
import com.example.bantayapp.R
import com.example.bantayapp.activities.PostAlertActivity
import com.google.firebase.firestore.FirebaseFirestore

class AlertsAdapter(
    private val alerts: MutableList<Alert>,
    private val userRole: String = "resident",
    private val currentUid: String = ""
) : RecyclerView.Adapter<AlertsAdapter.ViewHolder>() {

    private val db = FirebaseFirestore.getInstance()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvAlertType: TextView = view.findViewById(R.id.tvAlertType)
        val tvAlertMessage: TextView = view.findViewById(R.id.tvAlertMessage)
        val tvPosterName: TextView = view.findViewById(R.id.tvPosterName)
        val tvTimeAgo: TextView = view.findViewById(R.id.tvTimeAgo)
        val btnEdit: ImageView = view.findViewById(R.id.btnEditAlert)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_alert, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val alert = alerts[position]
        holder.tvAlertType.text = alert.type
        holder.tvAlertMessage.text = alert.message
        holder.tvPosterName.text = alert.posterName
        holder.tvTimeAgo.text = getTimeAgo(alert.timestamp)

        // Color background based on alert type
        val bgColor = when {
            alert.type.contains("Typhoon") -> "#E3F2FD"
            alert.type.contains("Flood") -> "#E8F5E9"
            alert.type.contains("Fire") -> "#FFEBEE"
            alert.type.contains("Evacuation") -> "#FFF3E0"
            else -> "#FFFFFF"
        }
        (holder.itemView as com.google.android.material.card.MaterialCardView)
            .setCardBackgroundColor(Color.parseColor(bgColor))

        // Show three dot menu only for captain who posted it
        if (userRole == "barangay_captain" && alert.uid == currentUid) {
            holder.btnEdit.visibility = View.VISIBLE
            holder.btnEdit.setOnClickListener {
                val popup = PopupMenu(holder.itemView.context, holder.btnEdit)
                popup.menu.add(0, 1, 0, "Edit")
                popup.menu.add(0, 2, 1, "Delete")

                popup.setOnMenuItemClickListener { menuItem ->
                    when (menuItem.itemId) {
                        1 -> {
                            val intent = Intent(holder.itemView.context, PostAlertActivity::class.java).apply {
                                putExtra("isEditMode", true)
                                putExtra("documentId", alert.id)
                                putExtra("type", alert.type)
                                putExtra("message", alert.message)
                            }
                            holder.itemView.context.startActivity(intent)
                            true
                        }
                        2 -> {
                            AlertDialog.Builder(holder.itemView.context)
                                .setTitle("Delete Alert")
                                .setMessage("Are you sure you want to delete this alert?")
                                .setPositiveButton("Delete") { _, _ ->
                                    deleteAlert(alert.id, holder.itemView.context)
                                }
                                .setNegativeButton("Cancel", null)
                                .show()
                            true
                        }
                        else -> false
                    }
                }
                popup.show()
            }
        } else {
            holder.btnEdit.visibility = View.GONE
        }
    }

    private fun deleteAlert(id: String, context: Context) {
        db.collection("alerts").document(id)
            .delete()
            .addOnSuccessListener {
                val index = alerts.indexOfFirst { it.id == id }
                if (index != -1) {
                    alerts.removeAt(index)
                    notifyItemRemoved(index)
                }
                Toast.makeText(context, "Alert deleted", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Toast.makeText(context, "Failed to delete: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    override fun getItemCount() = alerts.size

    fun updateList(newList: List<Alert>) {
        alerts.clear()
        alerts.addAll(newList)
        notifyDataSetChanged()
    }

    fun appendList(newList: List<Alert>) {
        val startPos = alerts.size
        alerts.addAll(newList)
        notifyItemRangeInserted(startPos, newList.size)
    }

    private fun getTimeAgo(timestamp: Long): String {
        if (timestamp == 0L) return ""
        val diff = System.currentTimeMillis() - timestamp
        val minutes = diff / 60000
        val hours = minutes / 60
        val days = hours / 24
        return when {
            days >= 1 -> "${days}d ago"
            hours >= 1 -> "${hours}h ago"
            minutes >= 1 -> "${minutes}m ago"
            else -> "Just now"
        }
    }
}
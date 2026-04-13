package com.example.bantayapp.adapters

import android.content.Intent
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.CircleCrop
import com.example.bantayapp.R
import com.example.bantayapp.activities.FamilyMemberMapActivity
import com.example.bantayapp.models.FamilyMember
import com.google.firebase.firestore.FirebaseFirestore

class FamilyMemberAdapter(
    private val items: MutableList<FamilyMember>
) : RecyclerView.Adapter<FamilyMemberAdapter.ViewHolder>() {

    private val db = FirebaseFirestore.getInstance()

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvMemberName)
        val tvStatus: TextView = view.findViewById(R.id.tvMemberStatus)
        val imgAvatar: ImageView = view.findViewById(R.id.imgMemberAvatar)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_family_member, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val member = items[position]
        holder.tvName.text = member.name
        holder.tvStatus.text = member.status

        val color = when (member.status) {
            "Safe" -> Color.parseColor("#16A34A")
            "Evacuating" -> Color.parseColor("#F59E0B")
            "Need Help" -> Color.parseColor("#D32F2F")
            else -> Color.parseColor("#9E9E9E")
        }
        holder.tvStatus.setTextColor(color)

        // Load avatar from Firestore
        db.collection("users").document(member.uid).get()
            .addOnSuccessListener { doc ->
                val avatarUrl = doc?.getString("avatarUrl") ?: ""
                if (avatarUrl.isNotEmpty()) {
                    Glide.with(holder.itemView.context)
                        .load(avatarUrl)
                        .transform(CircleCrop())
                        .placeholder(R.drawable.ic_default_avatar)
                        .into(holder.imgAvatar)
                } else {
                    holder.imgAvatar.setImageResource(R.drawable.ic_default_avatar)
                }
            }

        // Click → open map
        holder.itemView.setOnClickListener {
            val intent = Intent(holder.itemView.context, FamilyMemberMapActivity::class.java).apply {
                putExtra("memberUid", member.uid)
                putExtra("memberName", member.name)
            }
            holder.itemView.context.startActivity(intent)
        }
    }

    override fun getItemCount() = items.size

    fun updateList(newItems: List<FamilyMember>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    fun updateMember(member: FamilyMember) {
        val index = items.indexOfFirst { it.uid == member.uid }
        if (index != -1) {
            items[index] = member
            notifyItemChanged(index)
        }
    }
}
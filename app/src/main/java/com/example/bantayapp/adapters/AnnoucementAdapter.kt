package com.example.bantayapp.adapters

import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.CircleCrop
import com.example.bantayapp.Announcement
import com.example.bantayapp.R
import com.example.bantayapp.activities.FullScreenImageActivity
import com.example.bantayapp.activities.PostAnnouncementActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class AnnouncementAdapter(
    private val announcements: MutableList<Announcement>,
    private val userRole: String,
    private val context: Context
) : RecyclerView.Adapter<AnnouncementAdapter.ViewHolder>() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val expandedStates = mutableMapOf<Int, Boolean>()
    private val currentImageIndex = mutableMapOf<Int, Int>()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvPosterName: TextView = view.findViewById(R.id.tvPosterName)
        val tvTimeAgo: TextView = view.findViewById(R.id.tvTimeAgo)
        val tvTitle: TextView = view.findViewById(R.id.tvAnnouncementTitle)
        val tvBody: TextView = view.findViewById(R.id.tvBody)
        val tvReadMore: TextView = view.findViewById(R.id.tvReadMore)
        val btnMenu: ImageView = view.findViewById(R.id.btnMenu)
        val imgAnnouncement: ImageView = view.findViewById(R.id.imgAnnouncement)
        val frameImage: FrameLayout = view.findViewById(R.id.frameImage)
        val tvImageBadge: TextView = view.findViewById(R.id.tvImageBadge)
        val imgAvatar: ImageView = view.findViewById(R.id.imgAvatar)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_announcement, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = announcements[position]
        val currentUid = auth.currentUser?.uid
        val isExpanded = expandedStates[position] ?: false
        val imgIndex = currentImageIndex[position] ?: 0

        holder.tvPosterName.text = item.posterName
        holder.tvTimeAgo.text = getTimeAgo(item.timestamp)
        holder.tvTitle.text = item.title
        holder.tvBody.text = item.body

        // Load avatar
        if (item.avatarUrl.isNotEmpty()) {
            Glide.with(context)
                .load(item.avatarUrl)
                .transform(CircleCrop())
                .placeholder(R.drawable.ic_default_avatar)
                .into(holder.imgAvatar)
        } else {
            holder.imgAvatar.setImageResource(R.drawable.ic_default_avatar)
        }

        // Handle images
        if (item.imageUrls.isNotEmpty()) {
            holder.frameImage.visibility = View.VISIBLE
            val safeIndex = imgIndex.coerceIn(0, item.imageUrls.size - 1)
            currentImageIndex[position] = safeIndex

            Glide.with(context)
                .load(item.imageUrls[safeIndex])
                .centerCrop()
                .into(holder.imgAnnouncement)

            // Show badge only if multiple images
            if (item.imageUrls.size > 1) {
                holder.tvImageBadge.visibility = View.VISIBLE
                holder.tvImageBadge.text = "${safeIndex + 1}/${item.imageUrls.size}"
            } else {
                holder.tvImageBadge.visibility = View.GONE
            }

            // Tap image to cycle through or open fullscreen
            holder.imgAnnouncement.setOnClickListener {
                val intent = Intent(context, FullScreenImageActivity::class.java)
                intent.putStringArrayListExtra("imageUrls", ArrayList(item.imageUrls))
                intent.putExtra("startIndex", safeIndex)
                context.startActivity(intent)
            }
        } else {
            holder.frameImage.visibility = View.GONE
            holder.tvImageBadge.visibility = View.GONE
        }

        // Read more / Show less
        val isLongText = item.body.length > 100
        if (isLongText) {
            holder.tvReadMore.visibility = View.VISIBLE
            if (isExpanded) {
                holder.tvBody.maxLines = Int.MAX_VALUE
                holder.tvBody.ellipsize = null
                holder.tvReadMore.text = "Show less"
            } else {
                holder.tvBody.maxLines = 2
                holder.tvBody.ellipsize = android.text.TextUtils.TruncateAt.END
                holder.tvReadMore.text = "Read more"
            }
            holder.tvReadMore.setOnClickListener {
                expandedStates[position] = !isExpanded
                notifyItemChanged(position)
            }
            holder.itemView.setOnClickListener {
                expandedStates[position] = !isExpanded
                notifyItemChanged(position)
            }
        } else {
            holder.tvReadMore.visibility = View.GONE
            holder.tvBody.maxLines = Int.MAX_VALUE
            holder.tvBody.ellipsize = null
            holder.itemView.setOnClickListener(null)
        }

        // 3-dot menu
        if (userRole == "barangay_captain" && currentUid == item.uid) {
            holder.btnMenu.visibility = View.VISIBLE
            holder.btnMenu.setOnClickListener { view ->
                showPopupMenu(view, item, position)
            }
        } else {
            holder.btnMenu.visibility = View.GONE
        }
    }

    private fun showPopupMenu(view: View, item: Announcement, position: Int) {
        val popup = PopupMenu(context, view)
        popup.menu.add(0, 1, 0, "Edit")
        popup.menu.add(0, 2, 1, "Delete")

        popup.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                1 -> {
                    val intent = Intent(context, PostAnnouncementActivity::class.java)
                    intent.putExtra("isEditMode", true)
                    intent.putExtra("documentId", item.id)
                    intent.putExtra("title", item.title)
                    intent.putExtra("body", item.body)
                    intent.putStringArrayListExtra("imageUrls", ArrayList(item.imageUrls))
                    context.startActivity(intent)
                    true
                }
                2 -> {
                    AlertDialog.Builder(context)
                        .setTitle("Delete Announcement")
                        .setMessage("Are you sure you want to delete this announcement?")
                        .setPositiveButton("Delete") { _, _ ->
                            deleteAnnouncement(item.id)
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

    private fun deleteAnnouncement(id: String) {
        db.collection("announcements").document(id)
            .delete()
            .addOnSuccessListener {
                val currentIndex = announcements.indexOfFirst { it.id == id }
                if (currentIndex != -1) {
                    announcements.removeAt(currentIndex)
                    notifyItemRemoved(currentIndex)
                    expandedStates.remove(currentIndex)
                    currentImageIndex.remove(currentIndex)
                }
                Toast.makeText(context, "Announcement deleted", Toast.LENGTH_SHORT).show()
            }
    }

    override fun getItemCount() = announcements.size

    fun updateList(newList: List<Announcement>) {
        announcements.clear()
        announcements.addAll(newList)
        expandedStates.clear()
        currentImageIndex.clear()
        notifyDataSetChanged()
    }

    fun appendList(newList: List<Announcement>) {
        val startPos = announcements.size
        announcements.addAll(newList)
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
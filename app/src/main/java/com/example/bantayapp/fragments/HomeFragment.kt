package com.example.bantayapp.fragments

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.CircleCrop
import com.example.bantayapp.Announcement
import com.example.bantayapp.adapters.AnnouncementAdapter
import com.example.bantayapp.R
import com.example.bantayapp.activities.PostAnnouncementActivity
import com.example.bantayapp.viewmodel.UserViewModel
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query

class HomeFragment : Fragment() {

    private lateinit var rvAnnouncements: RecyclerView
    private lateinit var fabPost: FloatingActionButton
    private lateinit var tvWelcome: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var imgHomeAvatar: ImageView
    private lateinit var adapter: AnnouncementAdapter

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val userViewModel: UserViewModel by activityViewModels()

    private val PAGE_SIZE = 10L
    private var lastVisible: DocumentSnapshot? = null
    private var isLoading = false
    private var isLastPage = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvAnnouncements = view.findViewById(R.id.rvAnnouncements)
        fabPost = view.findViewById(R.id.fabPost)
        tvWelcome = view.findViewById(R.id.tvWelcome)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        progressBar = view.findViewById(R.id.progressBar)
        swipeRefresh = view.findViewById(R.id.swipeRefresh)
        imgHomeAvatar = view.findViewById(R.id.imgHomeAvatar)

        val userRole = userViewModel.role.value ?: "resident"
        val displayName = auth.currentUser?.displayName?.split(" ")?.firstOrNull() ?: "there"
        tvWelcome.text = "Welcome, $displayName! "

        adapter = AnnouncementAdapter(mutableListOf(), userRole, requireContext())
        rvAnnouncements.layoutManager = LinearLayoutManager(requireContext())
        rvAnnouncements.adapter = adapter

        fabPost.visibility = if (userRole == "barangay_captain") View.VISIBLE else View.GONE
        fabPost.setOnClickListener {
            startActivity(Intent(requireContext(), PostAnnouncementActivity::class.java))
        }

        swipeRefresh.setColorSchemeColors(
            android.graphics.Color.parseColor("#16A34A")
        )
        swipeRefresh.setOnRefreshListener {
            resetAndLoad()
        }

        rvAnnouncements.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                val layoutManager = recyclerView.layoutManager as LinearLayoutManager
                val visibleItemCount = layoutManager.childCount
                val totalItemCount = layoutManager.itemCount
                val firstVisibleItem = layoutManager.findFirstVisibleItemPosition()
                if (!isLoading && !isLastPage) {
                    if (visibleItemCount + firstVisibleItem >= totalItemCount - 2) {
                        loadMoreAnnouncements()
                    }
                }
            }
        })

        loadAvatar()

        userViewModel.barangayId.observe(viewLifecycleOwner) { barangayId ->
            if (barangayId.isNotEmpty()) {
                resetAndLoad()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        loadAvatar()
        val barangayId = userViewModel.barangayId.value ?: ""
        if (barangayId.isNotEmpty()) {
            resetAndLoad()
        }
    }

    private fun loadAvatar() {
        val uid = auth.currentUser?.uid ?: return
        db.collection("users").document(uid).get()
            .addOnSuccessListener { document ->
                if (!isAdded) return@addOnSuccessListener
                val avatarUrl = document?.getString("avatarUrl") ?: ""
                if (avatarUrl.isNotEmpty()) {
                    Glide.with(this)
                        .load(avatarUrl)
                        .transform(CircleCrop())
                        .placeholder(R.drawable.ic_default_avatar)
                        .into(imgHomeAvatar)
                } else {
                    imgHomeAvatar.setImageResource(R.drawable.ic_default_avatar)
                }
            }
    }

    private fun resetAndLoad() {
        lastVisible = null
        isLastPage = false
        adapter.updateList(emptyList())
        loadAnnouncements()
    }

    private fun loadAnnouncements() {
        val barangayId = userViewModel.barangayId.value ?: ""
        if (barangayId.isEmpty()) return

        isLoading = true
        if (!swipeRefresh.isRefreshing) {
            progressBar.visibility = View.VISIBLE
        }

        db.collection("announcements")
            .whereEqualTo("barangayId", barangayId)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(PAGE_SIZE)
            .get()
            .addOnSuccessListener { snapshot ->
                if (!isAdded) return@addOnSuccessListener
                isLoading = false
                progressBar.visibility = View.GONE
                swipeRefresh.isRefreshing = false

                if (snapshot.isEmpty) {
                    isLastPage = true
                    tvEmpty.visibility = View.VISIBLE
                    rvAnnouncements.visibility = View.GONE
                    return@addOnSuccessListener
                }

                tvEmpty.visibility = View.GONE
                rvAnnouncements.visibility = View.VISIBLE
                lastVisible = snapshot.documents.last()
                if (snapshot.size() < PAGE_SIZE) isLastPage = true

                val list = snapshot.documents.mapNotNull { doc ->
                    Announcement(
                        id = doc.id,
                        uid = doc.getString("uid") ?: "",
                        posterName = doc.getString("posterName") ?: "",
                        avatarUrl = doc.getString("avatarUrl") ?: "",
                        title = doc.getString("title") ?: "",
                        body = doc.getString("body") ?: "",
                        imageUrls = (doc.get("imageUrls") as? List<*>)
                            ?.filterIsInstance<String>() ?: emptyList(),
                        timestamp = doc.getLong("timestamp") ?: 0L,
                        likes = doc.getLong("likes")?.toInt() ?: 0,
                        comments = doc.getLong("comments")?.toInt() ?: 0,
                        shares = doc.getLong("shares")?.toInt() ?: 0
                    )
                }
                adapter.updateList(list)
            }
            .addOnFailureListener {
                isLoading = false
                progressBar.visibility = View.GONE
                swipeRefresh.isRefreshing = false
                if (isAdded) {
                    tvEmpty.visibility = View.VISIBLE
                    rvAnnouncements.visibility = View.GONE
                }
            }
    }

    private fun loadMoreAnnouncements() {
        val barangayId = userViewModel.barangayId.value ?: ""
        if (barangayId.isEmpty() || lastVisible == null) return

        isLoading = true

        db.collection("announcements")
            .whereEqualTo("barangayId", barangayId)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .startAfter(lastVisible!!)
            .limit(PAGE_SIZE)
            .get()
            .addOnSuccessListener { snapshot ->
                if (!isAdded) return@addOnSuccessListener
                isLoading = false
                if (snapshot.isEmpty) { isLastPage = true; return@addOnSuccessListener }
                lastVisible = snapshot.documents.last()
                if (snapshot.size() < PAGE_SIZE) isLastPage = true
                val list = snapshot.documents.mapNotNull { doc ->
                    Announcement(
                        id = doc.id,
                        uid = doc.getString("uid") ?: "",
                        posterName = doc.getString("posterName") ?: "",
                        avatarUrl = doc.getString("avatarUrl") ?: "",
                        title = doc.getString("title") ?: "",
                        body = doc.getString("body") ?: "",
                        imageUrls = (doc.get("imageUrls") as? List<*>)
                            ?.filterIsInstance<String>() ?: emptyList(),
                        timestamp = doc.getLong("timestamp") ?: 0L,
                        likes = doc.getLong("likes")?.toInt() ?: 0,
                        comments = doc.getLong("comments")?.toInt() ?: 0,
                        shares = doc.getLong("shares")?.toInt() ?: 0
                    )
                }
                adapter.appendList(list)
            }
            .addOnFailureListener { isLoading = false }
    }
}
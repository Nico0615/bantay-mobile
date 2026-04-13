package com.example.bantayapp.fragments

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.example.bantayapp.Alert
import com.example.bantayapp.adapters.AlertsAdapter
import com.example.bantayapp.R
import com.example.bantayapp.activities.PostAlertActivity
import com.example.bantayapp.viewmodel.UserViewModel
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query

class AlertsFragment : Fragment() {

    private lateinit var rvAlerts: RecyclerView
    private lateinit var fabPostAlert: FloatingActionButton
    private lateinit var tvFilter: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var etSearch: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var adapter: AlertsAdapter

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val userViewModel: UserViewModel by activityViewModels()

    private val PAGE_SIZE = 10L
    private var lastVisible: DocumentSnapshot? = null
    private var isLoading = false
    private var isLastPage = false
    private var selectedFilter = "All"
    private var searchQuery = ""

    private val fullAlertsList = mutableListOf<Alert>()

    private val filterTypes = arrayOf(
        "All",
        "Flood Alert",
        "Typhoon Warning",
        "Evacuation Order"
    )

    // 3 days in milliseconds
    private val THREE_DAYS_MS = 3 * 24 * 60 * 60 * 1000L

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_alerts, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvAlerts = view.findViewById(R.id.rvAlerts)
        fabPostAlert = view.findViewById(R.id.fabPostAlert)
        tvFilter = view.findViewById(R.id.tvFilter)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        etSearch = view.findViewById(R.id.etSearch)
        progressBar = view.findViewById(R.id.progressBar)
        swipeRefresh = view.findViewById(R.id.swipeRefresh)

        val userRole = userViewModel.role.value ?: "resident"
        val currentUid = auth.currentUser?.uid ?: ""

        adapter = AlertsAdapter(mutableListOf(), userRole, currentUid)
        rvAlerts.layoutManager = LinearLayoutManager(requireContext())
        rvAlerts.adapter = adapter

        fabPostAlert.visibility = if (userRole == "barangay_captain") View.VISIBLE else View.GONE
        fabPostAlert.setOnClickListener {
            startActivity(Intent(requireContext(), PostAlertActivity::class.java))
        }

        swipeRefresh.setColorSchemeColors(
            android.graphics.Color.parseColor("#16A34A")
        )
        swipeRefresh.setOnRefreshListener {
            resetAndLoad()
        }

        tvFilter.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Filter by Type")
                .setItems(filterTypes) { _, which ->
                    selectedFilter = filterTypes[which]
                    tvFilter.text = "$selectedFilter ▼"
                    resetAndLoad()
                }
                .show()
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s.toString().lowercase().trim()
                filterAndDisplay()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        rvAlerts.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                val layoutManager = recyclerView.layoutManager as LinearLayoutManager
                val visibleItemCount = layoutManager.childCount
                val totalItemCount = layoutManager.itemCount
                val firstVisibleItem = layoutManager.findFirstVisibleItemPosition()
                if (!isLoading && !isLastPage && searchQuery.isEmpty()) {
                    if (visibleItemCount + firstVisibleItem >= totalItemCount - 2) {
                        loadMoreAlerts()
                    }
                }
            }
        })

        userViewModel.barangayId.observe(viewLifecycleOwner) { barangayId ->
            if (barangayId.isNotEmpty()) {
                deleteExpiredAlerts(barangayId)
                resetAndLoad()
            }
        }
    }

    private fun deleteExpiredAlerts(barangayId: String) {
        val cutoffTime = System.currentTimeMillis() - THREE_DAYS_MS

        db.collection("alerts")
            .whereEqualTo("barangayId", barangayId)
            .whereLessThan("timestamp", cutoffTime)
            .get()
            .addOnSuccessListener { snapshot ->
                if (snapshot.isEmpty) return@addOnSuccessListener

                val batch = db.batch()
                snapshot.documents.forEach { doc ->
                    batch.delete(doc.reference)
                }
                batch.commit()
                    .addOnSuccessListener {
                        android.util.Log.d("BANTAY_ALERTS",
                            "Deleted ${snapshot.size()} expired alerts")
                    }
            }
    }

    private fun filterAndDisplay() {
        val filtered = if (searchQuery.isEmpty()) {
            fullAlertsList
        } else {
            fullAlertsList.filter {
                it.message.lowercase().contains(searchQuery) ||
                        it.type.lowercase().contains(searchQuery) ||
                        it.posterName.lowercase().contains(searchQuery)
            }
        }

        adapter.updateList(filtered)
        tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        rvAlerts.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun resetAndLoad() {
        lastVisible = null
        isLastPage = false
        fullAlertsList.clear()
        adapter.updateList(emptyList())
        loadAlerts()
    }

    private fun loadAlerts() {
        val barangayId = userViewModel.barangayId.value ?: ""
        if (barangayId.isEmpty()) return

        isLoading = true
        if (!swipeRefresh.isRefreshing) {
            progressBar.visibility = View.VISIBLE
        }
        tvEmpty.visibility = View.GONE
        rvAlerts.visibility = View.GONE

        val query = if (selectedFilter == "All") {
            db.collection("alerts")
                .whereEqualTo("barangayId", barangayId)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(PAGE_SIZE)
        } else {
            db.collection("alerts")
                .whereEqualTo("barangayId", barangayId)
                .whereEqualTo("type", selectedFilter)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(PAGE_SIZE)
        }

        query.get()
            .addOnSuccessListener { snapshot ->
                if (!isAdded) return@addOnSuccessListener
                isLoading = false
                progressBar.visibility = View.GONE
                swipeRefresh.isRefreshing = false

                if (snapshot.isEmpty) {
                    isLastPage = true
                    tvEmpty.visibility = View.VISIBLE
                    rvAlerts.visibility = View.GONE
                    return@addOnSuccessListener
                }

                rvAlerts.visibility = View.VISIBLE
                lastVisible = snapshot.documents.last()
                if (snapshot.size() < PAGE_SIZE) isLastPage = true

                val cutoffTime = System.currentTimeMillis() - THREE_DAYS_MS

                val list = snapshot.documents.mapNotNull { doc ->
                    val timestamp = doc.getLong("timestamp") ?: 0L
                    if (timestamp < cutoffTime) return@mapNotNull null
                    Alert(
                        id = doc.id,
                        uid = doc.getString("uid") ?: "",
                        posterName = doc.getString("posterName") ?: "",
                        type = doc.getString("type") ?: "",
                        message = doc.getString("message") ?: "",
                        timestamp = timestamp
                    )
                }

                fullAlertsList.addAll(list)
                filterAndDisplay()
            }
            .addOnFailureListener {
                isLoading = false
                progressBar.visibility = View.GONE
                swipeRefresh.isRefreshing = false
                if (isAdded) {
                    tvEmpty.visibility = View.VISIBLE
                    rvAlerts.visibility = View.GONE
                }
            }
    }

    private fun loadMoreAlerts() {
        val barangayId = userViewModel.barangayId.value ?: ""
        if (barangayId.isEmpty() || lastVisible == null) return

        isLoading = true

        val query = if (selectedFilter == "All") {
            db.collection("alerts")
                .whereEqualTo("barangayId", barangayId)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .startAfter(lastVisible!!)
                .limit(PAGE_SIZE)
        } else {
            db.collection("alerts")
                .whereEqualTo("barangayId", barangayId)
                .whereEqualTo("type", selectedFilter)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .startAfter(lastVisible!!)
                .limit(PAGE_SIZE)
        }

        query.get()
            .addOnSuccessListener { snapshot ->
                if (!isAdded) return@addOnSuccessListener
                isLoading = false
                if (snapshot.isEmpty) { isLastPage = true; return@addOnSuccessListener }
                lastVisible = snapshot.documents.last()
                if (snapshot.size() < PAGE_SIZE) isLastPage = true

                val cutoffTime = System.currentTimeMillis() - THREE_DAYS_MS

                val list = snapshot.documents.mapNotNull { doc ->
                    val timestamp = doc.getLong("timestamp") ?: 0L
                    if (timestamp < cutoffTime) return@mapNotNull null
                    Alert(
                        id = doc.id,
                        uid = doc.getString("uid") ?: "",
                        posterName = doc.getString("posterName") ?: "",
                        type = doc.getString("type") ?: "",
                        message = doc.getString("message") ?: "",
                        timestamp = timestamp
                    )
                }
                fullAlertsList.addAll(list)
                filterAndDisplay()
            }
            .addOnFailureListener { isLoading = false }
    }
}
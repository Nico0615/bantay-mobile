package com.example.bantayapp.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.bantayapp.R
import com.example.bantayapp.models.FamilyRequest

class FamilyRequestAdapter(
    private val items: MutableList<FamilyRequest>,
    private val onAccept: (FamilyRequest) -> Unit,
    private val onDecline: (FamilyRequest) -> Unit
) : RecyclerView.Adapter<FamilyRequestAdapter.ViewHolder>() {

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvRequestName)
        val btnAccept: Button = view.findViewById(R.id.btnAccept)
        val btnDecline: Button = view.findViewById(R.id.btnDecline)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_family_request, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val request = items[position]
        holder.tvName.text = "${request.fromName} wants to connect"
        holder.btnAccept.setOnClickListener { onAccept(request) }
        holder.btnDecline.setOnClickListener { onDecline(request) }
    }

    override fun getItemCount() = items.size

    fun updateList(newItems: List<FamilyRequest>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }
}
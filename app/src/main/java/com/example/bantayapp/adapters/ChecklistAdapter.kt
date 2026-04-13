package com.example.bantayapp.adapters

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.bantayapp.ChecklistItem
import com.example.bantayapp.R

class ChecklistAdapter(
    private val items: MutableList<ChecklistItem>,
    private val onCheckedChanged: (ChecklistItem) -> Unit,
    private val onDeleteItem: (ChecklistItem) -> Unit
) : RecyclerView.Adapter<ChecklistAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cbItem: CheckBox = view.findViewById(R.id.cbItem)
        val tvItemName: TextView = view.findViewById(R.id.tvItemName)
        val btnDelete: ImageView = view.findViewById(R.id.btnDeleteItem)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_checklist, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]

        holder.tvItemName.text = item.name

        // Strikethrough text when checked
        if (item.isChecked) {
            holder.tvItemName.paintFlags =
                holder.tvItemName.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            holder.tvItemName.alpha = 0.5f
        } else {
            holder.tvItemName.paintFlags =
                holder.tvItemName.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            holder.tvItemName.alpha = 1.0f
        }

        // Set checkbox without triggering listener
        holder.cbItem.setOnCheckedChangeListener(null)
        holder.cbItem.isChecked = item.isChecked

        holder.cbItem.setOnCheckedChangeListener { _, isChecked ->
            val updatedItem = item.copy(isChecked = isChecked)
            items[position] = updatedItem

            // Update strikethrough immediately
            if (isChecked) {
                holder.tvItemName.paintFlags =
                    holder.tvItemName.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                holder.tvItemName.alpha = 0.5f
            } else {
                holder.tvItemName.paintFlags =
                    holder.tvItemName.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                holder.tvItemName.alpha = 1.0f
            }

            onCheckedChanged(updatedItem)
        }

        holder.btnDelete.setOnClickListener {
            onDeleteItem(item)
        }
    }

    override fun getItemCount() = items.size

    fun updateList(newList: List<ChecklistItem>) {
        items.clear()
        items.addAll(newList)
        notifyDataSetChanged()
    }

    fun addItem(item: ChecklistItem) {
        items.add(item)
        notifyItemInserted(items.size - 1)
    }

    fun removeItem(index: Int) {
        items.removeAt(index)
        notifyItemRemoved(index)
    }

    fun getItems(): List<ChecklistItem> = items
}
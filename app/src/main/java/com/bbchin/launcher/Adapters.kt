package com.bbchin.launcher

import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

class SearchResult(
    val title: String,
    val subtitle: String,
    val icon: Drawable?,
    val onClick: () -> Unit
)

class AppAdapter(
    private val onClick: (AppEntry) -> Unit,
    private val onLong: (AppEntry) -> Unit
) : RecyclerView.Adapter<AppAdapter.VH>() {

    private var data: List<AppEntry> = emptyList()

    fun submit(list: List<AppEntry>) {
        data = list
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.icon)
        val label: TextView = v.findViewById(R.id.label)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val app = data[position]
        holder.icon.setImageDrawable(app.icon)
        holder.label.text = app.label
        holder.itemView.setOnClickListener { onClick(app) }
        holder.itemView.setOnLongClickListener { onLong(app); true }
    }

    override fun getItemCount() = data.size
}

class ResultAdapter : RecyclerView.Adapter<ResultAdapter.VH>() {

    private var data: List<SearchResult> = emptyList()

    fun submit(list: List<SearchResult>) {
        data = list
        notifyDataSetChanged()
    }

    fun first(): SearchResult? = data.firstOrNull()

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.icon)
        val title: TextView = v.findViewById(R.id.title)
        val subtitle: TextView = v.findViewById(R.id.subtitle)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_result, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val r = data[position]
        holder.icon.setImageDrawable(
            r.icon ?: ContextCompat.getDrawable(holder.itemView.context, R.drawable.ic_action)
        )
        holder.title.text = r.title
        holder.subtitle.text = r.subtitle
        holder.itemView.setOnClickListener { r.onClick() }
    }

    override fun getItemCount() = data.size
}

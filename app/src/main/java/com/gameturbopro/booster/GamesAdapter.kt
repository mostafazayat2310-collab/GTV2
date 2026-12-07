package com.gameturbopro.booster

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class GamesAdapter(
    private var items: List<GameItem>,
    private val onLaunchClick: (GameItem) -> Unit
) : RecyclerView.Adapter<GamesAdapter.GameViewHolder>() {

    class GameViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivIcon: ImageView = view.findViewById(R.id.ivAppIcon)
        val tvName: TextView = view.findViewById(R.id.tvAppName)
        val tvTag: TextView = view.findViewById(R.id.tvAppTag)
        val btnLaunch: Button = view.findViewById(R.id.btnLaunchTurbo)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GameViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_game, parent, false)
        return GameViewHolder(view)
    }

    override fun onBindViewHolder(holder: GameViewHolder, position: Int) {
        val item = items[position]
        holder.ivIcon.setImageDrawable(item.icon)
        holder.tvName.text = item.name
        holder.tvTag.text = if (item.isDetectedGame) {
            "لعبة مكتشفة • وضع أداء النظام + شريط FPS"
        } else {
            "تطبيق • تشغيل مع تنظيف عميق"
        }
        holder.btnLaunch.setOnClickListener { onLaunchClick(item) }
    }

    override fun getItemCount(): Int = items.size

    fun updateList(newList: List<GameItem>) {
        items = newList
        notifyDataSetChanged()
    }
}

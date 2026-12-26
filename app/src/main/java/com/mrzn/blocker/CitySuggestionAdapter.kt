/*
 * Copyright (c) 2026 MRZN Apps & Games
 * All Rights Reserved.
 *
 * Licensed under the proprietary license in the LICENSE file.
 * Unauthorized use, reproduction, modification, or distribution is prohibited.
 */

package com.mrzn.blocker

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class CitySuggestionAdapter(
    private val cities: List<City>,
    private val onSelect: (City) -> Unit
) : RecyclerView.Adapter<CitySuggestionAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(android.R.id.text1)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(android.R.layout.simple_list_item_1, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val city = cities[position]
        holder.tvName.text = city.displayName()
        holder.tvName.setTextColor(0xFFFFFFFF.toInt())
        holder.tvName.textSize = 16f
        holder.itemView.setOnClickListener { onSelect(city) }
    }

    override fun getItemCount(): Int = cities.size
}

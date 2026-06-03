package com.zorpan.adkiller.ui.capture

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.zorpan.adkiller.databinding.ItemCapturedNodeBinding
import com.zorpan.adkiller.service.capture.CapturedNode

class CapturedNodeAdapter(
    private val onClick: (CapturedNode) -> Unit
) : ListAdapter<CapturedNode, CapturedNodeAdapter.VH>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<CapturedNode>() {
            override fun areItemsTheSame(o: CapturedNode, n: CapturedNode) =
                o.indexPath == n.indexPath && o.packageName == n.packageName
            override fun areContentsTheSame(o: CapturedNode, n: CapturedNode) = o == n
        }
    }

    class VH(val binding: ItemCapturedNodeBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemCapturedNodeBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val node = getItem(position)
        val b = holder.binding
        b.tvLabel.text = node.displayLabel()
        b.tvBadge.text = when {
            node.clickable -> "可点击"
            !node.viewId.isNullOrBlank() -> "ID"
            else -> ""
        }
        val meta = buildString {
            append(node.className.substringAfterLast('.'))
            if (!node.viewId.isNullOrBlank()) {
                append("  id=").append(node.shortViewId())
            }
            if (!node.description.isNullOrBlank() && node.description != node.text) {
                append("  desc=").append(node.description)
            }
            append("  [")
                .append(node.bounds.left).append(',').append(node.bounds.top)
                .append("-")
                .append(node.bounds.right).append(',').append(node.bounds.bottom)
                .append(']')
        }
        b.tvMeta.text = meta
        b.root.setOnClickListener { onClick(node) }
    }
}

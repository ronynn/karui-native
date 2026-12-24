package io.github.ronynn.karuin

import android.annotation.SuppressLint
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView

class NoteAdapter(
  private val onToggle: (NoteItem) -> Unit,
  private val onMenu: (View, NoteItem) -> Unit,
  private val onToggleSelect: (Long) -> Unit,
  private val onToggleExpand: (Long) -> Unit,
  private val onStartDrag: (RecyclerView.ViewHolder) -> Unit,
  private val onMoveItem: (Int, Int) -> Unit
) : RecyclerView.Adapter<NoteAdapter.Holder>()
{
  private val items = mutableListOf<NoteItem>()
  private var selectMode: Boolean = false
  private var selectedIds: Set<Long> = emptySet()
  private var expandedIds: Set<Long> = emptySet()

  fun submit(
    list: List<NoteItem>,
    selectMode: Boolean,
    selectedIds: Set<Long>,
    expandedIds: Set<Long>
  )
  {
    items.clear()
    items.addAll(list)
    this.selectMode = selectMode
    this.selectedIds = selectedIds
    this.expandedIds = expandedIds
    notifyDataSetChanged()
  }

  fun move(from: Int, to: Int)
  {
    if (from !in items.indices || to !in items.indices || from == to) return
    val moved = items.removeAt(from)
    items.add(to, moved)
    notifyItemMoved(from, to)
    onMoveItem(from, to)
  }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder
  {
    val view = LayoutInflater.from(parent.context).inflate(R.layout.item_note, parent, false)
    return Holder(view)
  }

  override fun getItemCount(): Int = items.size

  @SuppressLint("ClickableViewAccessibility")
  override fun onBindViewHolder(holder: Holder, position: Int)
  {
    val note = items[position]
    val expanded = expandedIds.contains(note.id)
    val prefix = if (note.pinned) "⊢ " else ""

    holder.text.text = prefix + note.text
    holder.text.maxLines = if (expanded) Int.MAX_VALUE else 4
    holder.text.paintFlags = if (note.completed)
    {
      holder.text.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
    }
    else
    {
      holder.text.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
    }

    holder.expand.visibility = if (note.text.length > 220 || note.text.contains('\n')) View.VISIBLE else View.GONE
    holder.expand.text = if (expanded) "collapse ↑" else "expand ↓"
    holder.expand.setOnClickListener { onToggleExpand(note.id) }

    holder.body.setOnClickListener {
      if (selectMode) onToggleSelect(note.id) else onToggle(note)
    }

    holder.drag.setOnTouchListener { _, event ->
      if (event.actionMasked == MotionEvent.ACTION_DOWN)
      {
        onStartDrag(holder)
      }
      false
    }

    holder.menu.text = if (selectMode)
    {
      if (selectedIds.contains(note.id)) "▣" else "☐"
    }
    else
    {
      ":"
    }
    holder.menu.setOnClickListener { view ->
      if (selectMode) onToggleSelect(note.id) else onMenu(view, note)
    }
  }

  class Holder(view: View) : RecyclerView.ViewHolder(view)
  {
    val drag: TextView = view.findViewById(R.id.note_drag)
    val body: View = view.findViewById(R.id.note_body)
    val text: TextView = view.findViewById(R.id.note_text)
    val expand: TextView = view.findViewById(R.id.note_expand)
    val menu: TextView = view.findViewById(R.id.note_menu)
  }

  fun attachTo(recyclerView: RecyclerView): ItemTouchHelper
  {
    val callback = object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)
    {
      override fun isLongPressDragEnabled(): Boolean = false

      override fun onMove(
        rv: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
      ): Boolean
      {
        move(viewHolder.bindingAdapterPosition, target.bindingAdapterPosition)
        return true
      }

      override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit
    }
    return ItemTouchHelper(callback).also { it.attachToRecyclerView(recyclerView) }
  }
}

class TrashAdapter(
  private val onRestore: (Int) -> Unit
) : RecyclerView.Adapter<TrashAdapter.Holder>()
{
  private var items: List<NoteItem> = emptyList()

  fun submit(list: List<NoteItem>)
  {
    items = list
    notifyDataSetChanged()
  }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder
  {
    val view = LayoutInflater.from(parent.context).inflate(R.layout.item_trash_note, parent, false)
    return Holder(view)
  }

  override fun getItemCount(): Int = items.size

  override fun onBindViewHolder(holder: Holder, position: Int)
  {
    val item = items[position]
    holder.text.text = item.text
    holder.restore.setOnClickListener { onRestore(position) }
  }

  class Holder(view: View) : RecyclerView.ViewHolder(view)
  {
    val text: TextView = view.findViewById(R.id.trash_text)
    val restore: TextView = view.findViewById(R.id.trash_restore)
  }
}
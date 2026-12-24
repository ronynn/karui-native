package io.github.ronynn.karuin

import android.content.Context
import android.text.InputType
import android.widget.EditText
import androidx.appcompat.app.AlertDialog

class KaruinDialogs(
  private val context: Context,
  private val bridge: KaruinBridge,
  private val lockManager: KaruinLockManager,
  private val ioManager: KaruinIoManager
)
{
  fun showThemePicker(state: KaruinState, onChanged: () -> Unit)
  {
    val palettes = ThemeEngine.allPalettes(state.customThemes)
    AlertDialog.Builder(context)
      .setTitle("Theme")
      .setItems(palettes.map { it.label }.toTypedArray()) { _, which ->
        bridge.playUiClick()
        state.currentTheme = palettes[which].key
        onChanged()
      }
      .show()
  }

  fun showFontPicker(state: KaruinState, onChanged: () -> Unit)
  {
    val fonts = arrayOf("sans-serif", "serif", "monospace")
    val scales = floatArrayOf(0.85f, 1.0f, 1.15f, 1.25f)
    AlertDialog.Builder(context)
      .setTitle("Font (${bridge.fontFamily()})")
      .setItems(fonts) { _, which ->
        bridge.playUiClick()
        bridge.setFontFamily(fonts[which])
        AlertDialog.Builder(context)
          .setTitle("Font size")
          .setItems(arrayOf("Small (0.85x)", "Normal (1.0x)", "Large (1.15x)", "XL (1.25x)")) { _, sIdx ->
            bridge.playUiClick()
            state.uiScale = scales[sIdx]
            onChanged()
          }
          .show()
      }
      .show()
  }

  fun showMoveNoteDialog(state: KaruinState, note: NoteItem, onMoved: () -> Unit)
  {
    val targets = state.categories.filter { it != note.category }.toTypedArray()
    if (targets.isEmpty()) return
    AlertDialog.Builder(context)
      .setTitle("Move to tab")
      .setItems(targets) { _, which ->
        bridge.playUiClick()
        note.category = targets[which]
        note.updatedAt = System.currentTimeMillis()
        onMoved()
      }
      .show()
  }

  fun showMoveSelectedDialog(state: KaruinState, onMoved: () -> Unit)
  {
    if (state.selectedNoteIds.isEmpty()) return
    val targets = state.categories.toTypedArray()
    AlertDialog.Builder(context)
      .setTitle("Move ${state.selectedNoteIds.size} notes")
      .setItems(targets) { _, which ->
        bridge.playUiClick()
        val dest = targets[which]
        val now = System.currentTimeMillis()
        state.notes.filter { state.selectedNoteIds.contains(it.id) }.forEach {
          it.category = dest
          it.updatedAt = now
        }
        state.selectMode = false
        state.selectedNoteIds.clear()
        onMoved()
      }
      .show()
  }

  fun showTabDialog(
    state: KaruinState,
    tab: String,
    onRefresh: () -> Unit,
    onMutated: (message: String?) -> Unit
  )
  {
    val options = arrayOf(
      if (lockManager.isLocked(state, tab)) "Unlock" else "Lock Tab",
      "Font & size",
      "Calendar tab (${state.calendarTabName})",
      "Remote input tab (${ioManager.getRemoteInputTab()})",
      "Export JSON",
      "Import JSON",
      "Export Markdown",
      "Import Markdown",
      "Puff Completed",
      "Delete Tab"
    )

    AlertDialog.Builder(context)
      .setTitle(tab)
      .setItems(options) { _, which ->
        bridge.playUiClick()
        when (which)
        {
          0 -> lockManager.promptLockOrUnlock(state, tab) { changed, msg ->
            if (changed) onMutated(msg) else { onRefresh(); msg?.let { onMutated(null) } }
          }
          1 -> showFontPicker(state) { onMutated("Font updated") }
          2 -> promptTabName("Calendar tab", state.calendarTabName) { name ->
            state.calendarTabName = name
            onMutated("Calendar tab: $name")
          }
          3 -> promptTabName("Remote input tab", ioManager.getRemoteInputTab()) { name ->
            ioManager.setRemoteInputTab(name)
            onMutated("Input tab: $name")
          }
          4 -> ioManager.exportJson(state)
          5 -> ioManager.importJson(state)
          6 -> ioManager.exportMarkdown(state)
          7 -> ioManager.importMarkdown(state)
          8 -> {
            val done = state.notes.filter { it.category == tab && it.completed && it.groupId == null }
            state.notes.removeAll(done)
            state.recycleBin.addAll(done)
            onMutated("Puffed ${done.size} completed")
          }
          9 -> if (state.categories.size > 1)
          {
            val removed = state.notes.filter { it.category == tab }
            state.notes.removeAll(removed)
            state.recycleBin.addAll(removed)
            state.categories.remove(tab)
            lockManager.clearLock(state, tab)
            if (state.activeCategory == tab) state.activeCategory = state.categories.first()
            onMutated("Deleted $tab")
          }
        }
      }
      .show()
  }

  private fun promptTabName(title: String, current: String, onSave: (String) -> Unit)
  {
    val input = EditText(context).apply {
      setText(current)
      inputType = InputType.TYPE_CLASS_TEXT
    }
    AlertDialog.Builder(context)
      .setTitle(title)
      .setView(input)
      .setPositiveButton("Save") { _, _ ->
        val clean = input.text.toString().trim()
        if (clean.isNotEmpty()) onSave(clean)
      }
      .setNegativeButton("Cancel", null)
      .show()
  }
}
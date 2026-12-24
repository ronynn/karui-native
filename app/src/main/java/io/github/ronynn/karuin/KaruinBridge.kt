package io.github.ronynn.karuin

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import org.json.JSONArray

class KaruinBridge(private val context: Context)
{
  private val queuePrefs = context.getSharedPreferences("note_queue", Context.MODE_PRIVATE)
  private val statePrefs = context.getSharedPreferences("karuin_state", Context.MODE_PRIVATE)

  fun consumePendingQueue(state: KaruinState): Boolean
  {
    var changed = false

    val pendingRaw = queuePrefs.getString("pending_notes_json", null)
    if (!pendingRaw.isNullOrBlank() && pendingRaw != "[]")
    {
      runCatching {
        val arr = JSONArray(pendingRaw)
        val now = System.currentTimeMillis()
        for (i in 0 until arr.length())
        {
          val obj = arr.optJSONObject(i) ?: continue
          val text = obj.optString("text", "").trim()
          if (text.isEmpty()) continue
          val tab = obj.optString("tab", "Inbox").ifBlank { "Inbox" }
          ensureCategory(state, tab, now + i)
          val item = NoteItem(id = now + i, text = text, category = tab, updatedAt = now + i)
          if (state.addNoteBottom) state.notes.add(item) else state.notes.add(0, item)
          changed = true
        }
      }
      queuePrefs.edit().remove("pending_notes_json").apply()
    }

    val importRaw = queuePrefs.getString("pending_import_json", null)
    if (!importRaw.isNullOrBlank() && importRaw != "[]")
    {
      runCatching {
        val arr = JSONArray(importRaw)
        val now = System.currentTimeMillis()
        for (i in 0 until arr.length())
        {
          val payload = arr.optString(i, "").trim()
          if (payload.isEmpty()) continue
          ensureCategory(state, "Inbox", now + 500 + i)
          val item = NoteItem(id = now + 500 + i, text = payload, category = "Inbox", updatedAt = now + 500 + i)
          if (state.addNoteBottom) state.notes.add(item) else state.notes.add(0, item)
          changed = true
        }
      }
      queuePrefs.edit().remove("pending_import_json").apply()
    }

    return changed
  }

  fun notifyWidgets()
  {
    val mgr = AppWidgetManager.getInstance(context)
    val ids = mgr.getAppWidgetIds(ComponentName(context, NotesWidgetProvider::class.java))
    if (ids.isNotEmpty())
    {
      mgr.notifyAppWidgetViewDataChanged(ids, R.id.widget_list_view)
      NotesWidgetProvider().onUpdate(context, mgr, ids)
    }
    val broadcast = Intent(MainActivity.ACTION_NOTE_ADDED).apply { setPackage(context.packageName) }
    context.sendBroadcast(broadcast)
  }

  fun playUiClick()
  {
    runCatching {
      val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      audio?.playSoundEffect(AudioManager.FX_KEY_CLICK)
    }
  }

  fun fontFamily(): String = statePrefs.getString("fontFamily", "sans-serif") ?: "sans-serif"

  fun setFontFamily(family: String)
  {
    statePrefs.edit().putString("fontFamily", family).apply()
  }

  private fun ensureCategory(state: KaruinState, tab: String, stamp: Long)
  {
    if (!state.categories.contains(tab)) state.categories.add(tab)
    state.categoryMeta.putIfAbsent(tab, CategoryMeta(stamp, stamp))
  }
}
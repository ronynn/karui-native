package io.github.ronynn.karuin

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import org.json.JSONArray
import org.json.JSONObject

class KaruinIoManager(
  private val activity: ComponentActivity,
  private val syncManager: MarkdownSyncManager,
  private val onImported: (message: String) -> Unit
)
{
  private var pendingExportContent: String = ""
  private var targetState: KaruinState? = null

  private val exportJsonLauncher: ActivityResultLauncher<String> =
    activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      writeUri(uri, pendingExportContent, "Exported JSON")
    }

  private val exportMdLauncher: ActivityResultLauncher<String> =
    activity.registerForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
      writeUri(uri, pendingExportContent, "Exported Markdown")
    }

  private val importJsonLauncher: ActivityResultLauncher<Array<String>> =
    activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      val st = targetState ?: return@registerForActivityResult
      if (uri == null) return@registerForActivityResult
      val raw = readUri(uri) ?: return@registerForActivityResult
      importJsonIntoState(raw, st)
      onImported("Imported JSON")
    }

  private val importMdLauncher: ActivityResultLauncher<Array<String>> =
    activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      val st = targetState ?: return@registerForActivityResult
      if (uri == null) return@registerForActivityResult
      val raw = readUri(uri) ?: return@registerForActivityResult
      val tempUri = uri.toString()
      val prev = st.syncFileUri
      st.syncFileUri = tempUri
      syncManager.readAndMerge(tempUri, st)
      st.syncFileUri = prev
      onImported("Imported Markdown")
    }

  fun exportJson(state: KaruinState)
  {
    val root = JSONObject().apply {
      put("activeCategory", state.activeCategory)
      put("calendarTabName", state.calendarTabName)
      put("categories", JSONArray(state.categories))
      put("notes", JSONArray().apply {
        for (n in state.notes)
        {
          put(JSONObject().apply {
            put("id", n.id)
            put("text", n.text)
            put("completed", n.completed)
            put("category", n.category)
            put("pinned", n.pinned)
            put("updatedAt", n.updatedAt)
            put("scheduledDate", n.scheduledDate ?: JSONObject.NULL)
          })
        }
      })
    }
    pendingExportContent = root.toString(2)
    exportJsonLauncher.launch("karuin-backup.json")
  }

  fun importJson(state: KaruinState)
  {
    targetState = state
    importJsonLauncher.launch(arrayOf("application/json", "text/plain"))
  }

  fun exportMarkdown(state: KaruinState)
  {
    val sb = StringBuilder()
    for (cat in state.categories)
    {
      sb.append("## ").append(cat).append("\n")
      for (n in state.notes.filter { it.category == cat })
      {
        val mark = if (n.completed) "[x]" else "[ ]"
        sb.append("- ").append(mark).append(" ").append(n.text).append("\n")
      }
      sb.append("\n")
    }
    pendingExportContent = sb.toString()
    exportMdLauncher.launch("karuin-notes.md")
  }

  fun importMarkdown(state: KaruinState)
  {
    targetState = state
    importMdLauncher.launch(arrayOf("text/markdown", "text/plain", "*/*"))
  }

  fun setRemoteInputTab(tabName: String)
  {
    val clean = tabName.trim().ifBlank { "Inbox" }
    activity.getSharedPreferences("note_queue", Context.MODE_PRIVATE)
      .edit().putString("inbox_tab_name", clean).apply()
  }

  fun getRemoteInputTab(): String =
    activity.getSharedPreferences("note_queue", Context.MODE_PRIVATE)
      .getString("inbox_tab_name", "Inbox") ?: "Inbox"

  private fun writeUri(uri: Uri?, content: String, okMessage: String)
  {
    if (uri == null) return
    runCatching {
      activity.contentResolver.openOutputStream(uri, "rwt")?.use { out ->
        out.write(content.toByteArray())
      }
      onImported(okMessage)
    }
  }

  private fun readUri(uri: Uri): String? =
    runCatching {
      activity.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    }.getOrNull()

  private fun importJsonIntoState(raw: String, state: KaruinState)
  {
    runCatching {
      val root = JSONObject(raw)
      val cats = root.optJSONArray("categories")
      if (cats != null)
      {
        for (i in 0 until cats.length())
        {
          val c = cats.optString(i, "").trim()
          if (c.isNotEmpty() && !state.categories.contains(c)) state.categories.add(c)
        }
      }
      val calTab = root.optString("calendarTabName", "").trim()
      if (calTab.isNotEmpty()) state.calendarTabName = calTab

      val notesArr = root.optJSONArray("notes") ?: return
      val existingIds = state.notes.map { it.id }.toHashSet()
      for (i in 0 until notesArr.length())
      {
        val o = notesArr.optJSONObject(i) ?: continue
        val id = o.optLong("id", System.currentTimeMillis() + i)
        if (existingIds.contains(id)) continue
        state.notes.add(
          NoteItem(
            id = id,
            text = o.optString("text", ""),
            completed = o.optBoolean("completed", false),
            category = o.optString("category", "Inbox"),
            pinned = o.optBoolean("pinned", false),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            scheduledDate = o.optString("scheduledDate", "").ifBlank { null }
          )
        )
      }
    }
  }
}
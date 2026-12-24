package io.github.ronynn.karuin

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class KaruinState(private val context: Context)
{
  private val prefs = context.getSharedPreferences("karuin_state", Context.MODE_PRIVATE)
  private val syncPrefs = context.getSharedPreferences("sync_prefs", Context.MODE_PRIVATE)

  val categories = mutableListOf("Inbox", "Main")
  var activeCategory: String = "Main"
  val notes = mutableListOf<NoteItem>()
  val recycleBin = mutableListOf<NoteItem>()
  val categoryMeta = mutableMapOf<String, CategoryMeta>()
  val customThemes = mutableMapOf<String, ThemePalette>()

  val unlockedTabs = mutableSetOf<String>()
  val selectedNoteIds = mutableSetOf<Long>()
  val expandedNoteIds = mutableSetOf<Long>()

  var currentScreen: Int = 0
  var selectMode: Boolean = false
  var editingNoteId: Long? = null
  var editingTabName: String? = null

  var currentTheme: String = "gruvbox"
  var uiScale: Float = 1f
  var calendarTabName: String = "Calkarui"
  var syncFileUri: String = syncPrefs.getString("sync_file_uri", "") ?: ""

  var showFab: Boolean = true
  var keepKeyboard: Boolean = false
  var addNoteBottom: Boolean = false
  var moveCompletedBottom: Boolean = false
  var sortAlphabetical: Boolean = false
  var enterNewLine: Boolean = false
  var disableScreenshots: Boolean = false
  var calendarEnabled: Boolean = true
  var weekStartsMonday: Boolean = false

  init
  {
    loadPrefs()
  }

  fun isTabLocked(tab: String): Boolean
  {
    val salt = categoryMeta[tab]?.lockSalt ?: return false
    return salt.isNotBlank() && !unlockedTabs.contains(tab)
  }

  private fun noteToJson(n: NoteItem): JSONObject = JSONObject().apply {
    put("id", n.id)
    put("text", n.text)
    put("completed", n.completed)
    put("category", n.category)
    put("pinned", n.pinned)
    put("updatedAt", n.updatedAt)
    put("groupId", n.groupId ?: JSONObject.NULL)
    put("scheduledDate", n.scheduledDate ?: JSONObject.NULL)
    put("recurrence", n.recurrence ?: JSONObject.NULL)
    put("encryptedText", n.encryptedText ?: JSONObject.NULL)
  }

  private fun noteFromJson(o: JSONObject, fallbackId: Long): NoteItem = NoteItem(
    id = o.optLong("id", fallbackId),
    text = o.optString("text", ""),
    completed = o.optBoolean("completed", false),
    category = o.optString("category", "Main"),
    pinned = o.optBoolean("pinned", false),
    updatedAt = o.optLong("updatedAt", 0L),
    encryptedText = o.optString("encryptedText", "").ifBlank { null },
    groupId = if (o.isNull("groupId")) null else o.optLong("groupId"),
    scheduledDate = if (o.isNull("scheduledDate")) null else o.optString("scheduledDate"),
    recurrence = if (o.isNull("recurrence")) null else o.optString("recurrence")
  )

  private fun loadPrefs()
  {
    showFab = prefs.getBoolean("showFab", true)
    keepKeyboard = prefs.getBoolean("keepKeyboard", false)
    addNoteBottom = prefs.getBoolean("addNoteBottom", false)
    moveCompletedBottom = prefs.getBoolean("moveCompletedBottom", false)
    sortAlphabetical = prefs.getBoolean("sortAlphabetical", false)
    enterNewLine = prefs.getBoolean("enterNewLine", false)
    disableScreenshots = prefs.getBoolean("disableScreenshots", false)
    calendarEnabled = prefs.getBoolean("calendarEnabled", true)
    weekStartsMonday = prefs.getBoolean("weekStartsMonday", false)
    currentTheme = prefs.getString("currentTheme", "gruvbox") ?: "gruvbox"
    uiScale = prefs.getFloat("uiScale", 1f)
    calendarTabName = prefs.getString("calendarTabName", "Calkarui") ?: "Calkarui"

    categories.clear()
    runCatching {
      val arr = JSONArray(prefs.getString("categories_json", "[]") ?: "[]")
      for (i in 0 until arr.length())
      {
        val name = arr.optString(i, "").trim()
        if (name.isNotEmpty() && !categories.contains(name)) categories.add(name)
      }
    }
    if (categories.isEmpty())
    {
      categories.add("Inbox")
      categories.add("Main")
    }
    val savedActive = prefs.getString("activeCategory", categories.first()) ?: categories.first()
    activeCategory = if (categories.contains(savedActive)) savedActive else categories.first()

    categoryMeta.clear()
    runCatching {
      val obj = JSONObject(prefs.getString("category_meta_json", "{}") ?: "{}")
      val keys = obj.keys()
      while (keys.hasNext())
      {
        val k = keys.next()
        val m = obj.optJSONObject(k) ?: continue
        categoryMeta[k] = CategoryMeta(
          id = m.optLong("id", 0L),
          updatedAt = m.optLong("updatedAt", 0L),
          lockSalt = m.optString("lockSalt", "").ifBlank { null }
        )
      }
    }

    notes.clear()
    runCatching {
      val arr = JSONArray(prefs.getString("notes_json", "[]") ?: "[]")
      for (i in 0 until arr.length())
      {
        val o = arr.optJSONObject(i) ?: continue
        notes.add(noteFromJson(o, i.toLong() + 1))
      }
    }

    recycleBin.clear()
    runCatching {
      val arr = JSONArray(prefs.getString("recycle_bin_json", "[]") ?: "[]")
      for (i in 0 until arr.length())
      {
        val o = arr.optJSONObject(i) ?: continue
        recycleBin.add(noteFromJson(o, 100_000L + i))
      }
    }
  }

  fun persistPrefs()
  {
    syncPrefs.edit().putString("sync_file_uri", syncFileUri).apply()

    val catsArr = JSONArray()
    for (c in categories) catsArr.put(c)

    val metaObj = JSONObject()
    for ((k, m) in categoryMeta)
    {
      metaObj.put(k, JSONObject().apply {
        put("id", m.id)
        put("updatedAt", m.updatedAt)
        put("lockSalt", m.lockSalt ?: JSONObject.NULL)
      })
    }

    val notesArr = JSONArray()
    for (n in notes) notesArr.put(noteToJson(n))

    val trashArr = JSONArray()
    for (n in recycleBin) trashArr.put(noteToJson(n))

    prefs.edit()
      .putBoolean("showFab", showFab)
      .putBoolean("keepKeyboard", keepKeyboard)
      .putBoolean("addNoteBottom", addNoteBottom)
      .putBoolean("moveCompletedBottom", moveCompletedBottom)
      .putBoolean("sortAlphabetical", sortAlphabetical)
      .putBoolean("enterNewLine", enterNewLine)
      .putBoolean("disableScreenshots", disableScreenshots)
      .putBoolean("calendarEnabled", calendarEnabled)
      .putBoolean("weekStartsMonday", weekStartsMonday)
      .putString("currentTheme", currentTheme)
      .putFloat("uiScale", uiScale)
      .putString("calendarTabName", calendarTabName)
      .putString("categories_json", catsArr.toString())
      .putString("activeCategory", activeCategory)
      .putString("category_meta_json", metaObj.toString())
      .putString("notes_json", notesArr.toString())
      .putString("recycle_bin_json", trashArr.toString())
      .apply()
  }
}
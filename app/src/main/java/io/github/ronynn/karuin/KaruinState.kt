package io.github.ronynn.karuin

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class KaruinState(private val context: Context)
{
  private val prefs = context.getSharedPreferences("karuin_state", Context.MODE_PRIVATE)

  var currentScreen: Int = 0
  var currentTheme: String = "gruvbox"
  var uiScale: Float = 1.0f
  var activeCategory: String = "Inbox"
  var calendarTabName: String = "Calkarui"
  var syncFileUri: String = ""

  var keepKeyboard: Boolean = false
  var addNoteBottom: Boolean = false
  var moveCompletedBottom: Boolean = false
  var sortAlphabetical: Boolean = false
  var enterNewLine: Boolean = false
  var disableScreenshots: Boolean = false
  var removeTransitions: Boolean = false
  var calendarEnabled: Boolean = true
  var weekStartsMonday: Boolean = true
  var notificationEnabled: Boolean = false

  var selectMode: Boolean = false
  var editingNoteId: Long? = null
  var editingTabName: String? = null

  val categories: MutableList<String> = mutableListOf("Inbox", "Work", "Calkarui")
  val categoryMeta: MutableMap<String, CategoryMeta> = mutableMapOf()
  val unlockedTabs: MutableSet<String> = mutableSetOf()
  val notes: MutableList<NoteItem> = mutableListOf()
  val recycleBin: MutableList<NoteItem> = mutableListOf()
  val selectedNoteIds: MutableSet<Long> = mutableSetOf()
  val expandedNoteIds: MutableSet<Long> = mutableSetOf()
  val customThemes: MutableMap<String, ThemePalette> = mutableMapOf()

  init
  {
    loadPrefs()
    notificationEnabled = NotificationHelper.isEnabled(context)
  }

  fun isTabLocked(tab: String): Boolean
  {
    val salt = categoryMeta[tab]?.lockSalt ?: return false
    return salt.contains(":") && !unlockedTabs.contains(tab)
  }

  // --- SECTION: PREFERENCES ---
  fun loadPrefs()
  {
    currentScreen = prefs.getInt("currentScreen", 0)
    currentTheme = prefs.getString("currentTheme", "gruvbox") ?: "gruvbox"
    uiScale = prefs.getFloat("uiScale", 1.0f).coerceIn(0.8f, 1.3f)
    activeCategory = prefs.getString("activeCategory", "Inbox") ?: "Inbox"
    calendarTabName = prefs.getString("calendarTabName", "Calkarui") ?: "Calkarui"
    syncFileUri = prefs.getString("syncFileUri", "") ?: ""

    keepKeyboard = prefs.getBoolean("keepKeyboard", false)
    addNoteBottom = prefs.getBoolean("addNoteBottom", false)
    moveCompletedBottom = prefs.getBoolean("moveCompletedBottom", false)
    sortAlphabetical = prefs.getBoolean("sortAlphabetical", false)
    enterNewLine = prefs.getBoolean("enterNewLine", false)
    disableScreenshots = prefs.getBoolean("disableScreenshots", false)
    removeTransitions = prefs.getBoolean("removeTransitions", false)
    calendarEnabled = prefs.getBoolean("calendarEnabled", true)
    weekStartsMonday = prefs.getBoolean("weekStartsMonday", true)

    categories.clear()
    val catsRaw = prefs.getString("categories_json", null)
    if (!catsRaw.isNullOrBlank())
    {
      runCatching {
        val arr = JSONArray(catsRaw)
        for (i in 0 until arr.length())
        {
          val c = arr.optString(i, "").trim()
          if (c.isNotEmpty() && !categories.contains(c)) categories.add(c)
        }
      }
    }
    if (categories.isEmpty()) categories.addAll(listOf("Inbox", "Work", "Calkarui"))
    if (!categories.contains(activeCategory)) activeCategory = categories.first()

    categoryMeta.clear()
    val metaRaw = prefs.getString("category_meta_json", null)
    if (!metaRaw.isNullOrBlank())
    {
      runCatching {
        val obj = JSONObject(metaRaw)
        val keys = obj.keys()
        var idx = 0L
        while (keys.hasNext())
        {
          val k = keys.next()
          val m = obj.optJSONObject(k) ?: continue
          val salt = m.optString("lockSalt", "").ifBlank { null }
          val id = m.optLong("id", System.currentTimeMillis() + idx++)
          categoryMeta[k] = CategoryMeta(
            id = id,
            updatedAt = m.optLong("updatedAt", 0L),
            lockSalt = salt
          )
        }
      }
    }

    notes.clear()
    parseNotesArray(prefs.getString("notes_json", null), notes)

    recycleBin.clear()
    parseNotesArray(prefs.getString("trash_json", null), recycleBin)
  }

  fun persistPrefs()
  {
    val metaObj = JSONObject()
    for ((k, v) in categoryMeta)
    {
      metaObj.put(k, JSONObject().apply {
        put("id", v.id)
        put("updatedAt", v.updatedAt)
        put("lockSalt", v.lockSalt ?: JSONObject.NULL)
      })
    }

    prefs.edit()
      .putInt("currentScreen", currentScreen)
      .putString("currentTheme", currentTheme)
      .putFloat("uiScale", uiScale)
      .putString("activeCategory", activeCategory)
      .putString("calendarTabName", calendarTabName)
      .putString("syncFileUri", syncFileUri)
      .putBoolean("keepKeyboard", keepKeyboard)
      .putBoolean("addNoteBottom", addNoteBottom)
      .putBoolean("moveCompletedBottom", moveCompletedBottom)
      .putBoolean("sortAlphabetical", sortAlphabetical)
      .putBoolean("enterNewLine", enterNewLine)
      .putBoolean("disableScreenshots", disableScreenshots)
      .putBoolean("removeTransitions", removeTransitions)
      .putBoolean("calendarEnabled", calendarEnabled)
      .putBoolean("weekStartsMonday", weekStartsMonday)
      .putString("categories_json", JSONArray(categories).toString())
      .putString("category_meta_json", metaObj.toString())
      .putString("notes_json", serializeNotesArray(notes).toString())
      .putString("trash_json", serializeNotesArray(recycleBin).toString())
      .apply()
  }

  // --- SECTION: SERIALIZATION ---
  private fun parseNotesArray(raw: String?, out: MutableList<NoteItem>)
  {
    if (raw.isNullOrBlank()) return
    runCatching {
      val arr = JSONArray(raw)
      for (i in 0 until arr.length())
      {
        val o = arr.optJSONObject(i) ?: continue
        val groupId: Long? = if (o.isNull("groupId")) null else o.optLong("groupId", 0L).takeIf { it != 0L }
        out.add(
          NoteItem(
            id = o.optLong("id", System.currentTimeMillis() + i),
            text = o.optString("text", ""),
            completed = o.optBoolean("completed", false),
            category = o.optString("category", "Inbox"),
            pinned = o.optBoolean("pinned", false),
            updatedAt = o.optLong("updatedAt", 0L),
            scheduledDate = o.optString("scheduledDate", "").ifBlank { null },
            groupId = groupId,
            encryptedText = o.optString("encryptedText", "").ifBlank { null }
          )
        )
      }
    }
  }

  private fun serializeNotesArray(list: List<NoteItem>): JSONArray
  {
    val arr = JSONArray()
    for (n in list)
    {
      arr.put(JSONObject().apply {
        put("id", n.id)
        put("text", n.text)
        put("completed", n.completed)
        put("category", n.category)
        put("pinned", n.pinned)
        put("updatedAt", n.updatedAt)
        put("scheduledDate", n.scheduledDate ?: JSONObject.NULL)
        put("groupId", n.groupId ?: JSONObject.NULL)
        put("encryptedText", n.encryptedText ?: JSONObject.NULL)
      })
    }
    return arr
  }
}
package io.github.ronynn.karuin

data class CategoryMeta(
  val id: Long,
  var updatedAt: Long,
  var lockSalt: String? = null
)

data class NoteItem(
  val id: Long,
  var text: String,
  var completed: Boolean = false,
  var category: String = "Inbox",
  var pinned: Boolean = false,
  var updatedAt: Long = System.currentTimeMillis(),
  var encryptedText: String? = null,
  var groupId: Long? = null,
  var scheduledDate: String? = null,
  var recurrence: String? = null
)

data class ThemePalette(
  val key: String,
  val label: String,
  val bg: Int,
  val surface: Int,
  val border: Int,
  val text: Int,
  val accent: Int,
  val accentTxt: Int,
  val gray: Int
)
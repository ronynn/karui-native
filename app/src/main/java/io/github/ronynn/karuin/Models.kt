package io.github.ronynn.karuin

data class CategoryMeta(
  val createdAt: Long = 0L,
  var updatedAt: Long = 0L,
  var lockSalt: String? = null
)

data class NoteItem(
  val id: Long,
  var text: String,
  var completed: Boolean = false,
  var category: String = "Inbox",
  var pinned: Boolean = false,
  var updatedAt: Long = System.currentTimeMillis(),
  var scheduledDate: String? = null,
  var groupId: String? = null,
  var encryptedText: String? = null
)
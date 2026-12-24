package io.github.ronynn.karuin

object CleanMarkdownCodec
{
  fun encode(
    categories: List<String>,
    notes: List<NoteItem>,
    meta: Map<String, CategoryMeta>
  ): String
  {
    val sb = StringBuilder()
    categories.forEachIndexed { catIdx, cat ->
      val salt = meta[cat]?.lockSalt
      if (salt != null)
      {
        sb.append("## ").append(cat).append(" [lock:").append(salt).append("]\n")
      }
      else
      {
        sb.append("## ").append(cat).append('\n')
      }

      val catNotes = notes.filter { it.category == cat }
      for (n in catNotes)
      {
        val mark = if (n.completed) "x" else " "
        val raw = if (salt != null)
        {
          n.encryptedText ?: n.text.takeIf { it.startsWith("[enc]") } ?: continue
        }
        else
        {
          n.text
        }
        val line = raw.replace("\r\n", "\\n").replace("\n", "\\n")
        val pinPrefix = if (n.pinned) "Pinned: " else ""
        sb.append("- [").append(mark).append("] ").append(pinPrefix).append(line).append('\n')
      }

      if (catIdx < categories.lastIndex) sb.append('\n')
    }
    return sb.toString()
  }

  fun decode(markdown: String, existingNotes: List<NoteItem>): Pair<List<String>, List<NoteItem>>
  {
    val cats = mutableListOf<String>()
    val parsed = mutableListOf<NoteItem>()
    var currentCat = "Inbox"
    var seed = System.currentTimeMillis()

    val existingByKey = existingNotes.associateBy { "${it.category}\u0000${it.text}" }

    for (rawLine in markdown.replace("\r", "").split('\n'))
    {
      val line = rawLine.trim()
      if (line.startsWith("## "))
      {
        val header = line.removePrefix("## ").trim()
        val lockIdx = header.indexOf(" [lock:")
        currentCat = if (lockIdx >= 0) header.substring(0, lockIdx).trim() else header
        if (currentCat.isNotEmpty() && !cats.contains(currentCat)) cats.add(currentCat)
      }
      else if (line.startsWith("- [ ] ") || line.startsWith("- [x] ") || line.startsWith("- [X] "))
      {
        val completed = line[3] == 'x' || line[3] == 'X'
        var body = line.substring(6).trim().replace("\\n", "\n")
        val pinned = body.startsWith("Pinned: ")
        if (pinned) body = body.removePrefix("Pinned: ")
        if (body.isEmpty()) continue

        val prev = existingByKey["$currentCat\u0000$body"]
        val id = prev?.id ?: (seed++)
        val enc = if (body.startsWith("[enc]")) body else prev?.encryptedText

        parsed.add(
          NoteItem(
            id = id,
            text = body,
            completed = completed,
            category = currentCat,
            pinned = pinned,
            updatedAt = prev?.updatedAt ?: seed,
            encryptedText = enc
          )
        )
      }
    }

    if (cats.isEmpty()) cats.add("Inbox")
    return cats to parsed
  }
}
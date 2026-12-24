package io.github.ronynn.karuin

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.UUID

class MarkdownSyncManager(private val context: Context)
{
  fun persistUriPermission(uri: Uri)
  {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    try
    {
      context.contentResolver.takePersistableUriPermission(uri, flags)
    }
    catch (_: SecurityException)
    {
    }
  }

  fun writeSync(uriString: String, state: KaruinState): Boolean
  {
    if (uriString.isBlank()) return false
    return try
    {
      val uri = Uri.parse(uriString)
      val md = CleanMarkdownCodec.encode(state.categories, state.notes, state.categoryMeta)
      context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
        out.write(md.toByteArray(Charsets.UTF_8))
      } ?: return false
      true
    }
    catch (_: Exception)
    {
      false
    }
  }

  fun readAndMerge(uriString: String, state: KaruinState): Boolean
  {
    if (uriString.isBlank()) return false
    return try
    {
      val uri = Uri.parse(uriString)
      val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        ?: return false
      val (cats, imported) = CleanMarkdownCodec.decode(text, state.notes)
      val now = System.currentTimeMillis()
      for (c in cats)
      {
        if (!state.categories.contains(c)) state.categories.add(c)
        state.categoryMeta.putIfAbsent(
          c,
          CategoryMeta(id = UUID.randomUUID().toString(), updatedAt = now)
        )
      }
      val byId = state.notes.associateBy { it.id }.toMutableMap()
      for (n in imported)
      {
        if (state.isTabLocked(n.category) && !CryptoHelper.isEncrypted(n.text)) continue
        byId[n.id] = n
      }
      state.notes.clear()
      state.notes.addAll(byId.values)
      true
    }
    catch (_: Exception)
    {
      false
    }
  }
}
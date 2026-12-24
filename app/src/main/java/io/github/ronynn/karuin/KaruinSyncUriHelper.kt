package io.github.ronynn.karuin

import android.content.Context
import android.net.Uri

class KaruinSyncUriHelper(
  private val context: Context,
  private val syncManager: MarkdownSyncManager
)
{
  fun connectUri(uri: Uri, state: KaruinState)
  {
    syncManager.persistUriPermission(uri)
    state.syncFileUri = uri.toString()
  }

  fun syncNow(state: KaruinState): Boolean
  {
    val uri = state.syncFileUri
    if (uri.isBlank()) return false
    val readOk = syncManager.readAndMerge(uri, state)
    val writeOk = syncManager.writeSync(uri, state)
    return readOk && writeOk
  }

  fun writeOnly(state: KaruinState)
  {
    val uri = state.syncFileUri
    if (uri.isNotBlank()) syncManager.writeSync(uri, state)
  }
}
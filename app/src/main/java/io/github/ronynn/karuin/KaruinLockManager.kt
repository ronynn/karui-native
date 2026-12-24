package io.github.ronynn.karuin

import android.content.Context
import android.text.InputType
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import java.security.MessageDigest
import kotlin.random.Random

class KaruinLockManager(private val context: Context)
{
  fun isLocked(state: KaruinState, tab: String): Boolean
  {
    val stored = state.categoryMeta[tab]?.lockSalt ?: return false
    return stored.contains(":") && !state.unlockedTabs.contains(tab)
  }

  fun promptLockOrUnlock(
    state: KaruinState,
    tab: String,
    onDone: (changed: Boolean, message: String?) -> Unit
  )
  {
    val meta = state.categoryMeta.getOrPut(tab) {
      val now = System.currentTimeMillis()
      CategoryMeta(now, now)
    }
    val existing = meta.lockSalt

    if (existing.isNullOrBlank())
    {
      showPinDialog("Set lock for $tab", "Quick PIN or passphrase") { pin ->
        if (pin.isEmpty())
        {
          onDone(false, null)
          return@showPinDialog
        }
        val salt = Random.nextLong().toString(16)
        meta.lockSalt = "$salt:${hash(salt, pin)}"
        meta.updatedAt = System.currentTimeMillis()
        state.unlockedTabs.remove(tab)
        onDone(true, "Locked $tab")
      }
      return
    }

    if (state.unlockedTabs.contains(tab))
    {
      state.unlockedTabs.remove(tab)
      onDone(true, "Locked $tab")
      return
    }

    showPinDialog("Unlock $tab", "Enter PIN") { pin ->
      if (verify(existing, pin))
      {
        state.unlockedTabs.add(tab)
        onDone(false, "Unlocked $tab")
      }
      else
      {
        onDone(false, "Wrong PIN")
      }
    }
  }

  fun clearLock(state: KaruinState, tab: String)
  {
    state.categoryMeta[tab]?.let {
      it.lockSalt = null
      it.updatedAt = System.currentTimeMillis()
    }
    state.unlockedTabs.remove(tab)
  }

  private fun showPinDialog(title: String, hint: String, onSubmit: (String) -> Unit)
  {
    val input = EditText(context).apply {
      this.hint = hint
      inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
    }
    AlertDialog.Builder(context)
      .setTitle(title)
      .setView(input)
      .setPositiveButton("OK") { _, _ -> onSubmit(input.text.toString()) }
      .setNegativeButton("Cancel") { _, _ -> onSubmit("") }
      .show()
  }

  private fun verify(stored: String, pin: String): Boolean
  {
    val parts = stored.split(":", limit = 2)
    if (parts.size != 2) return false
    return hash(parts[0], pin) == parts[1]
  }

  private fun hash(salt: String, pin: String): String
  {
    val bytes = MessageDigest.getInstance("SHA-256").digest("$salt:$pin".toByteArray())
    return bytes.joinToString("") { "%02x".format(it) }
  }
}
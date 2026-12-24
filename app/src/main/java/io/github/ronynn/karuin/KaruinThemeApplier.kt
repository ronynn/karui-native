package io.github.ronynn.karuin

import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

class KaruinThemeApplier(private val bridge: KaruinBridge)
{
  fun typeface(): Typeface = when (bridge.fontFamily())
  {
    "serif" -> Typeface.SERIF
    "monospace" -> Typeface.MONOSPACE
    else -> Typeface.SANS_SERIF
  }

  fun applyChrome(
    topBar: View,
    appTitle: TextView,
    tabHome: TextView,
    tabCalendar: TextView,
    tabSettings: TextView,
    editTextarea: EditText,
    fabBtn: TextView,
    toastBanner: TextView,
    palette: ThemePalette,
    scale: Float
  )
  {
    val tf = typeface()
    topBar.setBackgroundColor(palette.surface)
    appTitle.setTextColor(palette.text)
    appTitle.typeface = Typeface.create(tf, Typeface.BOLD)
    appTitle.textSize = 18f * scale

    for (tab in listOf(tabHome, tabCalendar, tabSettings))
    {
      tab.typeface = tf
      tab.textSize = 14f * scale
    }

    editTextarea.setBackgroundColor(palette.bg)
    editTextarea.setTextColor(palette.text)
    editTextarea.typeface = tf
    editTextarea.textSize = 15f * scale

    fabBtn.setBackgroundColor(palette.accent)
    fabBtn.setTextColor(palette.accentTxt)
    fabBtn.typeface = Typeface.create(tf, Typeface.BOLD)

    toastBanner.setBackgroundColor(palette.border)
    toastBanner.setTextColor(palette.text)
    toastBanner.typeface = tf
  }

  fun applyScreen(root: View?, palette: ThemePalette, scale: Float)
  {
    if (root == null) return
    val tf = typeface()
    root.setBackgroundColor(palette.bg)
    applyRecursive(root, palette, tf, scale)
  }

  private fun applyRecursive(view: View, palette: ThemePalette, tf: Typeface, scale: Float)
  {
    when (view)
    {
      is EditText -> {
        view.setBackgroundColor(palette.surface)
        view.setTextColor(palette.text)
        view.setHintTextColor(palette.gray)
        view.typeface = tf
        view.textSize = 14f * scale
      }
      is Button -> {
        view.setBackgroundColor(palette.surface)
        view.setTextColor(palette.accent)
        view.typeface = tf
      }
      is TextView -> {
        view.typeface = tf
        if (view.id == R.id.stats_text || view.id == R.id.ghost_line || view.id == R.id.sync_path_display)
        {
          view.setTextColor(palette.gray)
        }
      }
    }

    if (view is ViewGroup)
    {
      for (i in 0 until view.childCount)
      {
        applyRecursive(view.getChildAt(i), palette, tf, scale)
      }
    }
  }
}
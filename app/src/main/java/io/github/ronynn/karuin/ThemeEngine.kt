package io.github.ronynn.karuin

import android.app.Activity
import android.graphics.Color
import android.view.WindowManager

object ThemeEngine
{
  private val presets: Map<String, ThemePalette> = mapOf(
    "gruvbox" to ThemePalette(
      key = "gruvbox",
      label = "Gruvbox",
      bg = Color.parseColor("#1d2021"),
      surface = Color.parseColor("#282828"),
      border = Color.parseColor("#3c3836"),
      text = Color.parseColor("#fbf1c7"),
      accent = Color.parseColor("#fe8019"),
      accentTxt = Color.parseColor("#282828"),
      gray = Color.parseColor("#928374")
    ),
    "nord" to ThemePalette(
      key = "nord",
      label = "Nord",
      bg = Color.parseColor("#242933"),
      surface = Color.parseColor("#2e3440"),
      border = Color.parseColor("#3b4252"),
      text = Color.parseColor("#eceff4"),
      accent = Color.parseColor("#88c0d0"),
      accentTxt = Color.parseColor("#242933"),
      gray = Color.parseColor("#7b88a1")
    ),
    "dracula" to ThemePalette(
      key = "dracula",
      label = "Dracula",
      bg = Color.parseColor("#1e1f29"),
      surface = Color.parseColor("#282a36"),
      border = Color.parseColor("#44475a"),
      text = Color.parseColor("#f8f8f2"),
      accent = Color.parseColor("#bd93f9"),
      accentTxt = Color.parseColor("#1e1f29"),
      gray = Color.parseColor("#6272a4")
    ),
    "catppuccin" to ThemePalette(
      key = "catppuccin",
      label = "Catppuccin Mocha",
      bg = Color.parseColor("#11111b"),
      surface = Color.parseColor("#1e1e2e"),
      border = Color.parseColor("#313244"),
      text = Color.parseColor("#cdd6f4"),
      accent = Color.parseColor("#cba6f7"),
      accentTxt = Color.parseColor("#11111b"),
      gray = Color.parseColor("#7f849c")
    ),
    "everforest" to ThemePalette(
      key = "everforest",
      label = "Everforest",
      bg = Color.parseColor("#232a2e"),
      surface = Color.parseColor("#2d353b"),
      border = Color.parseColor("#475258"),
      text = Color.parseColor("#d3c6aa"),
      accent = Color.parseColor("#a7c080"),
      accentTxt = Color.parseColor("#232a2e"),
      gray = Color.parseColor("#859289")
    ),
    "solarized" to ThemePalette(
      key = "solarized",
      label = "Solarized Dark",
      bg = Color.parseColor("#002b36"),
      surface = Color.parseColor("#073642"),
      border = Color.parseColor("#586e75"),
      text = Color.parseColor("#fdf6e3"),
      accent = Color.parseColor("#b58900"),
      accentTxt = Color.parseColor("#002b36"),
      gray = Color.parseColor("#839496")
    ),
    "rosepine" to ThemePalette(
      key = "rosepine",
      label = "Rose Pine",
      bg = Color.parseColor("#191724"),
      surface = Color.parseColor("#1f1d2e"),
      border = Color.parseColor("#403d52"),
      text = Color.parseColor("#e0def4"),
      accent = Color.parseColor("#ebbcba"),
      accentTxt = Color.parseColor("#191724"),
      gray = Color.parseColor("#6e6a86")
    ),
    "tokyo" to ThemePalette(
      key = "tokyo",
      label = "Tokyo Night",
      bg = Color.parseColor("#16161e"),
      surface = Color.parseColor("#1a1b26"),
      border = Color.parseColor("#292e42"),
      text = Color.parseColor("#c0caf5"),
      accent = Color.parseColor("#7aa2f7"),
      accentTxt = Color.parseColor("#16161e"),
      gray = Color.parseColor("#565f89")
    )
  )

  fun allPalettes(customThemes: Map<String, ThemePalette>): List<ThemePalette>
  {
    val merged = LinkedHashMap<String, ThemePalette>(presets)
    merged.putAll(customThemes)
    return merged.values.toList()
  }

  fun paletteForKey(key: String, customThemes: Map<String, ThemePalette>): ThemePalette =
    customThemes[key] ?: presets[key] ?: presets.getValue("gruvbox")

  fun isLightPalette(palette: ThemePalette): Boolean
  {
    val r = Color.red(palette.bg) / 255.0
    val g = Color.green(palette.bg) / 255.0
    val b = Color.blue(palette.bg) / 255.0
    val luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
    return luminance > 0.55
  }

  fun applyToActivity(activity: Activity, palette: ThemePalette, uiScale: Float)
  {
    activity.window.decorView.setBackgroundColor(palette.bg)
    val content = activity.findViewById<android.view.View>(android.R.id.content)
    content?.setBackgroundColor(palette.bg)
    SystemBarHelper.apply(activity, isLightPalette(palette))

    val clamped = uiScale.coerceIn(0.8f, 1.3f)
    val cfg = activity.resources.configuration
    if (cfg.fontScale != clamped)
    {
      cfg.fontScale = clamped
    }
  }

  fun setScreenshotDisabled(activity: Activity, disabled: Boolean)
  {
    if (disabled)
    {
      activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    else
    {
      activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
  }
}
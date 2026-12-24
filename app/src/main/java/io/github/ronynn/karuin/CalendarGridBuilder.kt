package io.github.ronynn.karuin

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import java.util.Calendar
import java.util.Locale

class CalendarGridBuilder(
  private val context: Context,
  private val bridge: KaruinBridge,
  private val onStateChanged: () -> Unit
)
{
  private var year: Int
  private var month: Int

  init
  {
    val cal = Calendar.getInstance()
    year = cal.get(Calendar.YEAR)
    month = cal.get(Calendar.MONTH)
  }

  fun render(
    container: LinearLayout,
    state: KaruinState,
    palette: ThemePalette
  )
  {
    container.removeAllViews()

    val header = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      setPadding(0, 0, 0, 16)
    }

    val prevBtn = TextView(context).apply {
      text = "<"
      setTextColor(palette.accent)
      textSize = 18f
      setPadding(24, 8, 24, 8)
      setOnClickListener {
        bridge.playUiClick()
        shiftMonth(-1)
        render(container, state, palette)
      }
    }

    val titleTv = TextView(context).apply {
      layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
      gravity = Gravity.CENTER
      setTextColor(palette.text)
      textSize = 16f
      typeface = Typeface.DEFAULT_BOLD
      text = formatMonthYear(year, month)
    }

    val nextBtn = TextView(context).apply {
      text = ">"
      setTextColor(palette.accent)
      textSize = 18f
      setPadding(24, 8, 24, 8)
      setOnClickListener {
        bridge.playUiClick()
        shiftMonth(1)
        render(container, state, palette)
      }
    }

    header.addView(prevBtn)
    header.addView(titleTv)
    header.addView(nextBtn)
    container.addView(header)

    val dayLabels = if (state.weekStartsMonday)
    {
      listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    }
    else
    {
      listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    }

    val dowRow = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      setPadding(0, 0, 0, 8)
    }
    for (label in dayLabels)
    {
      val tv = TextView(context).apply {
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        gravity = Gravity.CENTER
        text = label
        textSize = 12f
        setTextColor(palette.gray)
      }
      dowRow.addView(tv)
    }
    container.addView(dowRow)

    val grid = GridLayout(context).apply {
      columnCount = 7
      rowCount = 6
      layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
      )
    }

    val firstCal = Calendar.getInstance().apply {
      set(Calendar.YEAR, year)
      set(Calendar.MONTH, month)
      set(Calendar.DAY_OF_MONTH, 1)
    }
    val maxDays = firstCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val rawDow = firstCal.get(Calendar.DAY_OF_WEEK)
    val offset = if (state.weekStartsMonday) (rawDow + 5) % 7 else rawDow - 1

    val todayCal = Calendar.getInstance()
    val isCurrentMonth = todayCal.get(Calendar.YEAR) == year && todayCal.get(Calendar.MONTH) == month
    val todayDay = todayCal.get(Calendar.DAY_OF_MONTH)

    for (cell in 0 until 42)
    {
      val dayNum = cell - offset + 1
      val cellView = TextView(context).apply {
        layoutParams = GridLayout.LayoutParams().apply {
          width = 0
          height = dp(44)
          columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
          setMargins(dp(2), dp(2), dp(2), dp(2))
        }
        gravity = Gravity.CENTER
        textSize = 14f

        if (dayNum < 1 || dayNum > maxDays)
        {
          text = ""
          setBackgroundColor(palette.bg)
        }
        else
        {
          val isoDate = formatIsoDate(year, month, dayNum)
          val count = state.notes.count { it.scheduledDate == isoDate }
          val isToday = isCurrentMonth && dayNum == todayDay

          text = if (count > 0) "$dayNum*" else "$dayNum"
          setBackgroundColor(if (isToday) palette.accent else palette.surface)
          setTextColor(if (isToday) palette.accentTxt else if (count > 0) palette.accent else palette.text)
          setOnClickListener {
            bridge.playUiClick()
            showDayDialog(isoDate, state, container, palette)
          }
        }
      }
      grid.addView(cellView)
    }

    container.addView(grid)
  }

  private fun showDayDialog(
    isoDate: String,
    state: KaruinState,
    container: LinearLayout,
    palette: ThemePalette
  )
  {
    val scheduled = state.notes.filter { it.scheduledDate == isoDate }
    val summary = if (scheduled.isEmpty())
    {
      "No notes on $isoDate"
    }
    else
    {
      scheduled.joinToString("\n") { (if (it.completed) "[x] " else "[ ] ") + it.text }
    }

    val options = mutableListOf("Add note to $isoDate")
    if (scheduled.isNotEmpty()) options.add("Clear dates on this day")
    val candidates = state.notes.filter { it.scheduledDate != isoDate }.take(10)
    for (n in candidates) options.add("Attach existing: ${n.text.take(32)}")

    AlertDialog.Builder(context)
      .setTitle(isoDate)
      .setMessage(summary)
      .setItems(options.toTypedArray()) { _, which ->
        if (which == 0)
        {
          promptNewNoteForDate(isoDate, state, container, palette)
          return@setItems
        }
        if (scheduled.isNotEmpty() && which == 1)
        {
          scheduled.forEach { it.scheduledDate = null }
        }
        else
        {
          val offset = if (scheduled.isNotEmpty()) 2 else 1
          candidates.getOrNull(which - offset)?.scheduledDate = isoDate
        }
        state.persistPrefs()
        onStateChanged()
        render(container, state, palette)
      }
      .setNegativeButton("Close", null)
      .show()
  }

  private fun promptNewNoteForDate(
    isoDate: String,
    state: KaruinState,
    container: LinearLayout,
    palette: ThemePalette
  )
  {
    val input = EditText(context).apply {
      hint = "Note for $isoDate"
      inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    }
    AlertDialog.Builder(context)
      .setTitle("New note ($isoDate)")
      .setView(input)
      .setPositiveButton("Add") { _, _ ->
        val text = input.text.toString().trim()
        if (text.isNotEmpty())
        {
          val tab = state.calendarTabName.ifBlank { state.activeCategory }
          if (!state.categories.contains(tab)) state.categories.add(tab)
          val note = NoteItem(
            id = System.currentTimeMillis(),
            text = text,
            category = tab,
            scheduledDate = isoDate
          )
          if (state.addNoteBottom) state.notes.add(note) else state.notes.add(0, note)
          state.persistPrefs()
          onStateChanged()
          render(container, state, palette)
        }
      }
      .setNegativeButton("Cancel", null)
      .show()
  }

  private fun shiftMonth(delta: Int)
  {
    val cal = Calendar.getInstance().apply {
      set(Calendar.YEAR, year)
      set(Calendar.MONTH, month)
      add(Calendar.MONTH, delta)
    }
    year = cal.get(Calendar.YEAR)
    month = cal.get(Calendar.MONTH)
  }

  private fun formatMonthYear(y: Int, m: Int): String
  {
    val cal = Calendar.getInstance().apply {
      set(Calendar.YEAR, y)
      set(Calendar.MONTH, m)
      set(Calendar.DAY_OF_MONTH, 1)
    }
    return cal.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.getDefault()).orEmpty() + " $y"
  }

  private fun formatIsoDate(y: Int, m: Int, d: Int): String =
    String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)

  private fun dp(value: Int): Int =
    (value * context.resources.displayMetrics.density).toInt()
}
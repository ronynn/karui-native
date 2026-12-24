package io.github.ronynn.karuin

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlin.random.Random

class MainActivity : AppCompatActivity()
{
  companion object
  {
    const val ACTION_NOTE_ADDED = "io.github.ronynn.karuin.ACTION_NOTE_ADDED"
    const val ACTION_OPEN_FLOATING = "io.github.ronynn.karuin.ACTION_OPEN_FLOATING"
    const val ACTION_CLOSE_FLOATING = "io.github.ronynn.karuin.ACTION_CLOSE_FLOATING"
  }

  private lateinit var state: KaruinState
  private lateinit var syncManager: MarkdownSyncManager
  private lateinit var syncHelper: KaruinSyncUriHelper
  private lateinit var bridge: KaruinBridge
  private lateinit var lockManager: KaruinLockManager
  private lateinit var ioManager: KaruinIoManager
  private lateinit var dialogs: KaruinDialogs
  private lateinit var calendarGrid: CalendarGridBuilder
  private lateinit var themeApplier: KaruinThemeApplier
  private lateinit var pomodoro: KaruinPomodoroController
  private var dragHelper: ItemTouchHelper? = null

  private lateinit var topBar: View
  private lateinit var topFade: View
  private lateinit var bottomDock: View
  private lateinit var appTitle: TextView
  private lateinit var tabHome: TextView
  private lateinit var tabCalendar: TextView
  private lateinit var tabSettings: TextView
  private lateinit var statsText: TextView
  private lateinit var noteInput: EditText
  private lateinit var pager: ViewPager2
  private lateinit var editTextarea: EditText
  private lateinit var toastBanner: TextView

  private var homeView: View? = null
  private var calendarView: View? = null
  private var settingsView: View? = null

  private val pickSyncFile = registerForActivityResult(
    ActivityResultContracts.CreateDocument("text/markdown")
  ) { uri ->
    if (uri != null)
    {
      syncHelper.connectUri(uri, state)
      syncHelper.syncNow(state)
      persistState(syncFile = true, notifyWidgets = true)
      refreshNotesList()
      refreshSettings()
      showToast("Sync connected")
    }
  }

  private val requestNotificationsPerm = registerForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { granted ->
    state.notificationEnabled = granted
    NotificationHelper.setEnabled(this, granted)
    if (granted) NotificationHelper.show(this, false)
    else
    {
      NotificationHelper.cancel(this)
      showToast("Notification permission denied")
    }
    refreshSettings()
  }

  private val noteAdapter = NoteAdapter(
    onToggle = { note -> toggleNote(note) },
    onMenu = { anchor, note -> showNoteMenu(anchor, note) },
    onToggleSelect = { id -> toggleSelect(id) },
    onToggleExpand = { id ->
      if (!state.expandedNoteIds.add(id)) state.expandedNoteIds.remove(id)
      refreshNotesList()
    },
    onStartDrag = { holder -> dragHelper?.startDrag(holder) },
    onMoveItem = { from, to -> reorderStateNotes(from, to) }
  )

  private val trashAdapter = TrashAdapter(onRestore = { index -> restoreTrash(index) })

  private val noteReceiver = object : BroadcastReceiver()
  {
    override fun onReceive(context: Context?, intent: Intent?)
    {
      if (intent?.action == ACTION_NOTE_ADDED)
      {
        if (bridge.consumePendingQueue(state)) persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
        refreshNotesList()
        refreshStats()
      }
    }
  }

  private val toastRunnable = Runnable { toastBanner.visibility = View.GONE }

  override fun onCreate(savedInstanceState: Bundle?)
  {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)

    if (handleFloatingIntent(intent)) return

    setContentView(R.layout.activity_main)

    state = KaruinState(this)
    syncManager = MarkdownSyncManager(this)
    syncHelper = KaruinSyncUriHelper(this, syncManager)
    bridge = KaruinBridge(this)
    lockManager = KaruinLockManager(this)
    ioManager = KaruinIoManager(this, syncManager) { msg ->
      persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
      refreshNotesList()
      refreshStats()
      refreshCalendar()
      refreshSettings()
      showToast(msg)
    }
    dialogs = KaruinDialogs(this, bridge, lockManager, ioManager)
    calendarGrid = CalendarGridBuilder(this, bridge) {
      persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
      refreshNotesList()
      refreshStats()
    }
    themeApplier = KaruinThemeApplier(bridge)
    pomodoro = KaruinPomodoroController(this, bridge)

    bindChrome()
    applyEdgeInsets()
    setupPager()
    setupBackHandler()
    registerQueueReceiver()

    if (state.syncFileUri.isNotBlank()) syncHelper.syncNow(state)
    if (bridge.consumePendingQueue(state)) persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)

    NotificationHelper.ensureMatchesPreference(this)
    applyVisualState()
    switchScreen(state.currentScreen)
  }

  override fun onNewIntent(intent: Intent)
  {
    super.onNewIntent(intent)
    setIntent(intent)
    if (handleFloatingIntent(intent)) return
    if (intent.action == ACTION_NOTE_ADDED)
    {
      if (bridge.consumePendingQueue(state)) persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
      refreshNotesList()
      refreshStats()
    }
  }

  override fun onResume()
  {
    super.onResume()
    if (state.syncFileUri.isNotBlank()) syncHelper.syncNow(state)
    if (bridge.consumePendingQueue(state)) persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
    NotificationHelper.ensureMatchesPreference(this)
    refreshNotesList()
    refreshStats()
    bridge.notifyWidgets()
  }

  override fun onStop()
  {
    super.onStop()
    persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
  }

  override fun onDestroy()
  {
    runCatching { unregisterReceiver(noteReceiver) }
    super.onDestroy()
  }

  private fun handleFloatingIntent(intent: Intent?): Boolean
  {
    val action = intent?.action ?: return false
    if (action == ACTION_OPEN_FLOATING)
    {
      runCatching { startService(Intent(this, FloatingWindowService::class.java)) }
      finish()
      return true
    }
    if (action == ACTION_CLOSE_FLOATING)
    {
      runCatching { stopService(Intent(this, FloatingWindowService::class.java)) }
      finish()
      return true
    }
    return false
  }

  private fun bindChrome()
  {
    topBar = findViewById(R.id.top_bar)
    topFade = findViewById(R.id.top_fade)
    bottomDock = findViewById(R.id.bottom_dock)
    appTitle = findViewById(R.id.app_title)
    tabHome = findViewById(R.id.tab_home)
    tabCalendar = findViewById(R.id.tab_calendar)
    tabSettings = findViewById(R.id.tab_settings)
    statsText = findViewById(R.id.stats_text)
    noteInput = findViewById(R.id.note_in)
    pager = findViewById(R.id.screen_pager)
    editTextarea = findViewById(R.id.edit_textarea)
    toastBanner = findViewById(R.id.toast_banner)

    tabHome.setOnClickListener { switchScreen(0) }
    tabCalendar.setOnClickListener { if (state.calendarEnabled) switchScreen(1) }
    tabSettings.setOnClickListener { switchScreen(if (state.calendarEnabled) 2 else 1) }

    findViewById<View>(R.id.btn_sort).setOnClickListener {
      bridge.playUiClick()
      state.sortAlphabetical = !state.sortAlphabetical
      persistState(notifyWidgets = true)
      refreshNotesList()
    }

    findViewById<View>(R.id.btn_submit).setOnClickListener {
      bridge.playUiClick()
      val raw = noteInput.text.toString()
      val text = if (state.enterNewLine) raw.trimEnd() else raw.trim()
      if (text.isEmpty()) return@setOnClickListener
      if (text.startsWith("/"))
      {
        val tab = text.removePrefix("/").trim()
        if (tab.isNotEmpty() && !state.categories.contains(tab))
        {
          state.categories.add(tab)
          state.activeCategory = tab
          state.categoryMeta[tab] = CategoryMeta(System.currentTimeMillis(), System.currentTimeMillis())
          persistState(notifyWidgets = true)
        }
      }
      else if (!lockManager.isLocked(state, state.activeCategory))
      {
        val note = NoteItem(id = System.currentTimeMillis(), text = text, category = state.activeCategory)
        if (state.addNoteBottom) state.notes.add(note) else state.notes.add(0, note)
        persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
      }
      noteInput.setText("")
      refreshNotesList()
      refreshStats()
    }
  }

  private fun applyEdgeInsets()
  {
    val root = findViewById<View>(android.R.id.content)
    ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
      val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
      val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
      val bottomPad = maxOf(bars.bottom, ime.bottom)

      topBar.setPadding(bars.left + 20, bars.top + 16, bars.right + 20, 12)
      topFade.layoutParams = topFade.layoutParams.apply { height = bars.top + 118 }
      bottomDock.translationY = -(bottomPad - bars.bottom).toFloat()
      bottomDock.setPadding(12, 12, 12, 12)
      editTextarea.setPadding(bars.left + 24, bars.top + 48, bars.right + 24, bottomPad + 24)
      toastBanner.translationY = -bottomPad.toFloat()
      insets
    }
  }

  private fun setupPager()
  {
    pager.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>()
    {
      override fun getItemCount(): Int = if (state.calendarEnabled) 3 else 2
      override fun getItemViewType(position: Int): Int = position

      override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder
      {
        val inflater = LayoutInflater.from(parent.context)
        val view = when (viewType)
        {
          0 -> inflater.inflate(R.layout.include_home_screen, parent, false).also { homeView = it; bindHome(it) }
          1 -> if (state.calendarEnabled)
            inflater.inflate(R.layout.include_calendar_screen, parent, false).also { calendarView = it; bindCalendar(it) }
          else
            inflater.inflate(R.layout.include_settings_screen, parent, false).also { settingsView = it; bindSettings(it) }
          else -> inflater.inflate(R.layout.include_settings_screen, parent, false).also { settingsView = it; bindSettings(it) }
        }
        return object : RecyclerView.ViewHolder(view) {}
      }

      override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int)
      {
        when (position)
        {
          0 -> { refreshNotesList(); refreshStats() }
          1 -> if (state.calendarEnabled) refreshCalendar() else refreshSettings()
          2 -> refreshSettings()
        }
      }
    }

    pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback()
    {
      override fun onPageSelected(position: Int)
      {
        state.currentScreen = position
        if (!state.keepKeyboard) noteInput.clearFocus()
        updatePivotTabs()
        syncBottomDock()
      }
    })
  }

  private fun setupBackHandler()
  {
    onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true)
    {
      override fun handleOnBackPressed()
      {
        if (editTextarea.visibility == View.VISIBLE) { finishEditor(); return }
        if (state.selectMode) { state.selectMode = false; state.selectedNoteIds.clear(); refreshNotesList(); return }
        isEnabled = false
        onBackPressedDispatcher.onBackPressed()
      }
    })
  }

  private fun registerQueueReceiver()
  {
    val filter = IntentFilter(ACTION_NOTE_ADDED)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(noteReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
    else registerReceiver(noteReceiver, filter)
  }

  private fun persistState(syncFile: Boolean = false, notifyWidgets: Boolean = false)
  {
    state.persistPrefs()
    if (syncFile) syncHelper.writeOnly(state)
    if (notifyWidgets) bridge.notifyWidgets()
  }

  private fun switchScreen(index: Int)
  {
    bridge.playUiClick()
    val clamped = index.coerceIn(0, (pager.adapter?.itemCount ?: 1) - 1)
    state.currentScreen = clamped
    pager.setCurrentItem(clamped, !state.removeTransitions)
    updatePivotTabs()
    syncBottomDock()
  }

  private fun syncBottomDock()
  {
    bottomDock.visibility = if (state.currentScreen == 0 && editTextarea.visibility != View.VISIBLE)
    {
      View.VISIBLE
    }
    else
    {
      View.GONE
    }
  }

  private fun updatePivotTabs()
  {
    tabCalendar.visibility = if (state.calendarEnabled) View.VISIBLE else View.GONE
    val settingsIndex = if (state.calendarEnabled) 2 else 1
    val active = state.currentScreen
    val palette = ThemeEngine.paletteForKey(state.currentTheme, state.customThemes)

    fun style(tv: TextView, isActive: Boolean)
    {
      tv.alpha = if (isActive) 1f else 0.35f
      tv.setTextColor(if (isActive) palette.accent else palette.text)
    }

    style(tabHome, active == 0)
    style(tabCalendar, state.calendarEnabled && active == 1)
    style(tabSettings, active == settingsIndex)
  }

  private fun bindHome(root: View)
  {
    val notesList = root.findViewById<RecyclerView>(R.id.notes_list)
    notesList.layoutManager = LinearLayoutManager(this)
    notesList.adapter = noteAdapter
    dragHelper = noteAdapter.attachTo(notesList)

    notesList.addOnScrollListener(object : RecyclerView.OnScrollListener()
    {
      override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int)
      {
        if (state.removeTransitions)
        {
          appTitle.visibility = View.GONE
          return
        }
        val offset = recyclerView.computeVerticalScrollOffset()
        appTitle.visibility = if (offset > 48) View.GONE else View.VISIBLE
      }
    })

    root.findViewById<View>(R.id.btn_tab_menu).setOnClickListener {
      bridge.playUiClick()
      dialogs.showTabDialog(
        state = state,
        tab = state.activeCategory,
        onRefresh = { refreshNotesList() },
        onMutated = { msg ->
          persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
          applyVisualState()
          refreshNotesList()
          refreshStats()
          refreshCalendar()
          refreshSettings()
          msg?.let { showToast(it) }
        }
      )
    }

    root.findViewById<View>(R.id.btn_move_selected).setOnClickListener {
      bridge.playUiClick()
      dialogs.showMoveSelectedDialog(state) {
        persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
        refreshNotesList()
        refreshStats()
      }
    }

    root.findViewById<View>(R.id.select_cancel).setOnClickListener {
      bridge.playUiClick()
      state.selectMode = false
      state.selectedNoteIds.clear()
      refreshNotesList()
    }

    refreshNotesList()
    refreshStats()
  }

  private fun reorderStateNotes(fromDisplayIdx: Int, toDisplayIdx: Int)
  {
    val catNotes = state.notes.filter { it.category == state.activeCategory }.toMutableList()
    if (fromDisplayIdx !in catNotes.indices || toDisplayIdx !in catNotes.indices) return
    val moved = catNotes.removeAt(fromDisplayIdx)
    catNotes.add(toDisplayIdx, moved)
    state.sortAlphabetical = false
    val others = state.notes.filter { it.category != state.activeCategory }
    state.notes.clear()
    state.notes.addAll(others)
    state.notes.addAll(catNotes)
    persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
  }

  private fun refreshStats()
  {
    val catNotes = state.notes.filter { it.category == state.activeCategory }
    val rem = catNotes.count { !it.completed }
    val comp = catNotes.count { it.completed }
    statsText.text = "Remaining: $rem  Completed: $comp"
  }

  private fun refreshNotesList()
  {
    val root = homeView ?: return
    val tabsBar = root.findViewById<LinearLayout>(R.id.tabs_bar)
    val ghost = root.findViewById<TextView>(R.id.ghost_line)
    val selectBar = root.findViewById<View>(R.id.select_bar)
    val selectCount = root.findViewById<TextView>(R.id.select_count)

    tabsBar.removeAllViews()
    val palette = ThemeEngine.paletteForKey(state.currentTheme, state.customThemes)
    for (cat in state.categories)
    {
      val tv = TextView(this).apply {
        text = if (lockManager.isLocked(state, cat)) "⊷ $cat" else cat
        setPadding(24, 12, 24, 12)
        setBackgroundColor(if (cat == state.activeCategory) palette.accent else palette.bg)
        setTextColor(if (cat == state.activeCategory) palette.accentTxt else palette.text)
        setOnClickListener {
          bridge.playUiClick()
          state.activeCategory = cat
          persistState()
          refreshNotesList()
          refreshStats()
        }
      }
      tabsBar.addView(tv)
    }

    val catNotes = state.notes.filter { it.category == state.activeCategory }
    selectBar.visibility = if (state.selectMode) View.VISIBLE else View.GONE
    selectCount.text = "${state.selectedNoteIds.size} selected"

    if (lockManager.isLocked(state, state.activeCategory))
    {
      ghost.visibility = View.VISIBLE
      ghost.text = "Locked - tap : to unlock"
      noteAdapter.submit(emptyList(), false, emptySet(), emptySet())
      return
    }

    ghost.visibility = View.GONE
    val sorted = catNotes.sortedWith { a, b ->
      when
      {
        a.pinned != b.pinned -> if (a.pinned) -1 else 1
        state.moveCompletedBottom && a.completed != b.completed -> if (a.completed) 1 else -1
        state.sortAlphabetical -> a.text.compareTo(b.text, ignoreCase = true)
        else -> 0
      }
    }
    noteAdapter.submit(sorted, state.selectMode, state.selectedNoteIds, state.expandedNoteIds)
  }

  private fun toggleNote(note: NoteItem)
  {
    bridge.playUiClick()
    note.completed = !note.completed
    note.updatedAt = System.currentTimeMillis()
    persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
    refreshNotesList()
    refreshStats()
  }

  private fun toggleSelect(id: Long)
  {
    bridge.playUiClick()
    if (!state.selectedNoteIds.add(id)) state.selectedNoteIds.remove(id)
    refreshNotesList()
  }

  private fun showNoteMenu(anchor: View, note: NoteItem)
  {
    bridge.playUiClick()
    val menu = PopupMenu(this, anchor)
    menu.menu.add(0, 1, 0, "Copy")
    menu.menu.add(0, 2, 1, "Edit")
    menu.menu.add(0, 3, 2, if (note.pinned) "Unpin" else "Pin")
    menu.menu.add(0, 4, 3, "Move to tab")
    menu.menu.add(0, 5, 4, "Select notes")
    menu.menu.add(0, 6, 5, "Delete")
    menu.setOnMenuItemClickListener { item ->
      bridge.playUiClick()
      when (item.itemId)
      {
        1 -> {
          val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
          cm.setPrimaryClip(ClipData.newPlainText("note", note.text))
          showToast("Note copied")
        }
        2 -> startNoteEditor(note)
        3 -> { note.pinned = !note.pinned; note.updatedAt = System.currentTimeMillis(); persistState(notifyWidgets = true); refreshNotesList() }
        4 -> dialogs.showMoveNoteDialog(state, note) {
          persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
          refreshNotesList()
          refreshStats()
        }
        5 -> { state.selectMode = true; state.selectedNoteIds.add(note.id); refreshNotesList() }
        6 -> {
          state.notes.remove(note)
          state.recycleBin.add(note)
          persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
          refreshNotesList()
          refreshStats()
          refreshSettings()
        }
      }
      true
    }
    menu.show()
  }

  private fun startNoteEditor(note: NoteItem)
  {
    state.editingNoteId = note.id
    state.editingTabName = null
    editTextarea.setText(note.text)
    editTextarea.visibility = View.VISIBLE
    editTextarea.requestFocus()
    syncBottomDock()
  }

  private fun finishEditor()
  {
    val draft = editTextarea.text.toString()
    val noteId = state.editingNoteId
    if (noteId != null)
    {
      state.notes.firstOrNull { it.id == noteId }?.let {
        it.text = draft
        it.encryptedText = null
        it.updatedAt = System.currentTimeMillis()
      }
    }
    state.editingNoteId = null
    state.editingTabName = null
    editTextarea.visibility = View.GONE
    persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
    syncBottomDock()
    refreshNotesList()
    refreshStats()
  }

  private fun bindCalendar(root: View)
  {
    val timer = root.findViewById<TextView>(R.id.pomodoro_timer)
    fun bindPreset(id: Int, mins: Int)
    {
      root.findViewById<Button>(id).setOnClickListener {
        timer.text = String.format("%02d:00", mins)
        pomodoro.start(mins)
      }
    }
    bindPreset(R.id.pomo_25, 25)
    bindPreset(R.id.pomo_5, 5)
    bindPreset(R.id.pomo_15, 15)
    bindPreset(R.id.pomo_50, 50)
    root.findViewById<View>(R.id.pomo_stop)?.setOnClickListener {
      pomodoro.stop()
      timer.text = "00:00"
    }
    timer.setOnLongClickListener {
      pomodoro.stop()
      timer.text = "00:00"
      true
    }
    refreshCalendar()
  }

  private fun refreshCalendar()
  {
    val root = calendarView ?: return
    val container = root.findViewById<LinearLayout>(R.id.calendar_container)
    val palette = ThemeEngine.paletteForKey(state.currentTheme, state.customThemes)
    calendarGrid.render(container, state, palette)
  }

  private fun bindSettings(root: View)
  {
    bindThemeGrid(root)

    val trashList = root.findViewById<RecyclerView>(R.id.trash_list)
    trashList.layoutManager = LinearLayoutManager(this)
    trashList.adapter = trashAdapter

    fun wireSwitch(id: Int, getter: () -> Boolean, setter: (Boolean) -> Unit)
    {
      val sw = root.findViewById<SwitchMaterial>(id)
      sw.isChecked = getter()
      sw.setOnCheckedChangeListener { _, checked ->
        bridge.playUiClick()
        setter(checked)
        persistState()
        applyVisualState()
      }
    }

    val swNotif = root.findViewById<SwitchMaterial>(R.id.sw_status_notification)
    swNotif.isChecked = state.notificationEnabled
    swNotif.setOnCheckedChangeListener { _, checked ->
      bridge.playUiClick()
      if (checked)
      {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
        {
          requestNotificationsPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
          return@setOnCheckedChangeListener
        }
        state.notificationEnabled = true
        NotificationHelper.setEnabled(this, true)
        NotificationHelper.show(this, false)
      }
      else
      {
        state.notificationEnabled = false
        NotificationHelper.setEnabled(this, false)
        NotificationHelper.cancel(this)
      }
    }

    wireSwitch(R.id.sw_keep_keyboard, { state.keepKeyboard }, { state.keepKeyboard = it })
    wireSwitch(R.id.sw_add_bottom, { state.addNoteBottom }, { state.addNoteBottom = it })
    wireSwitch(R.id.sw_move_completed_bottom, { state.moveCompletedBottom }, { state.moveCompletedBottom = it })
    wireSwitch(R.id.sw_sort_alpha, { state.sortAlphabetical }, { state.sortAlphabetical = it; refreshNotesList(); refreshStats() })
    wireSwitch(R.id.sw_enter_newline, { state.enterNewLine }, { state.enterNewLine = it })
    wireSwitch(R.id.sw_disable_screenshots, { state.disableScreenshots }, { state.disableScreenshots = it })
    wireSwitch(R.id.sw_remove_transitions, { state.removeTransitions }, { state.removeTransitions = it })
    wireSwitch(R.id.sw_calendar_enabled, { state.calendarEnabled }, {
      state.calendarEnabled = it
      pager.adapter?.notifyDataSetChanged()
      if (!it && state.currentScreen > 0) switchScreen(0)
    })
    wireSwitch(R.id.sw_week_monday, { state.weekStartsMonday }, { state.weekStartsMonday = it; refreshCalendar() })

    root.findViewById<View>(R.id.btn_set_sync).setOnClickListener {
      bridge.playUiClick()
      pickSyncFile.launch("karuin-notes.md")
    }
    root.findViewById<View>(R.id.btn_sync_now).setOnClickListener {
      bridge.playUiClick()
      if (state.syncFileUri.isBlank()) { showToast("Set sync file first"); return@setOnClickListener }
      val ok = syncHelper.syncNow(state)
      persistState(notifyWidgets = true)
      refreshNotesList()
      refreshStats()
      refreshSettings()
      showToast(if (ok) "Synced" else "Sync check failed")
    }
    root.findViewById<View>(R.id.btn_clear_trash).setOnClickListener {
      bridge.playUiClick()
      state.recycleBin.clear()
      persistState()
      refreshSettings()
    }

    val quotes = listOf(
      "Simplicity is prerequisite for reliability." to "Edsger W. Dijkstra",
      "Focus on being productive instead of busy." to "Tim Ferriss",
      "Order and simplification are the first steps toward mastery." to "Thomas Mann"
    )
    val q = quotes[Random.nextInt(quotes.size)]
    root.findViewById<TextView>(R.id.quote_text).text = q.first
    root.findViewById<TextView>(R.id.quote_author).text = "- ${q.second}"
    refreshSettings()
  }

  private fun bindThemeGrid(root: View)
  {
    val grid = root.findViewById<GridLayout>(R.id.theme_grid)
    grid.removeAllViews()
    val palettes = ThemeEngine.allPalettes(state.customThemes)
    val current = ThemeEngine.paletteForKey(state.currentTheme, state.customThemes)

    for (p in palettes)
    {
      val selected = p.key == state.currentTheme
      val btn = Button(this).apply {
        text = p.label
        textSize = 11f
        setBackgroundColor(if (selected) current.accent else current.surface)
        setTextColor(if (selected) current.accentTxt else current.text)
        layoutParams = GridLayout.LayoutParams().apply {
          width = 0
          height = GridLayout.LayoutParams.WRAP_CONTENT
          columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
          setMargins(4, 4, 4, 4)
        }
        setOnClickListener {
          bridge.playUiClick()
          state.currentTheme = p.key
          persistState()
          applyVisualState()
          bindThemeGrid(root)
          refreshNotesList()
          refreshCalendar()
        }
      }
      grid.addView(btn)
    }
  }

  private fun refreshSettings()
  {
    val root = settingsView ?: return
    root.findViewById<TextView>(R.id.sync_path_display).text = state.syncFileUri.ifBlank { "No sync target set." }
    root.findViewById<SwitchMaterial>(R.id.sw_status_notification)?.isChecked = state.notificationEnabled
    trashAdapter.submit(state.recycleBin.toList())
  }

  private fun restoreTrash(index: Int)
  {
    bridge.playUiClick()
    val item = state.recycleBin.getOrNull(index) ?: return
    state.recycleBin.removeAt(index)
    if (!state.categories.contains(item.category)) state.categories.add(item.category)
    state.notes.add(0, item)
    persistState(syncFile = state.syncFileUri.isNotBlank(), notifyWidgets = true)
    refreshNotesList()
    refreshStats()
    refreshSettings()
  }

  private fun applyVisualState()
  {
    val palette = ThemeEngine.paletteForKey(state.currentTheme, state.customThemes)
    ThemeEngine.applyToActivity(this, palette, state.uiScale)
    ThemeEngine.setScreenshotDisabled(this, state.disableScreenshots)
    themeApplier.applyChrome(
      topBar, appTitle, tabHome, tabCalendar, tabSettings,
      editTextarea, statsText, toastBanner, palette, state.uiScale
    )
    themeApplier.applyScreen(homeView, palette, state.uiScale)
    themeApplier.applyScreen(calendarView, palette, state.uiScale)
    themeApplier.applyScreen(settingsView, palette, state.uiScale)
    updatePivotTabs()
    syncBottomDock()
  }

  private fun showToast(message: String)
  {
    toastBanner.removeCallbacks(toastRunnable)
    toastBanner.text = message
    toastBanner.visibility = View.VISIBLE
    toastBanner.postDelayed(toastRunnable, 2000)
  }
}
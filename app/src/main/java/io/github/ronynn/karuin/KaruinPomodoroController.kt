package io.github.ronynn.karuin

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

class KaruinPomodoroController(
  private val context: Context,
  private val bridge: KaruinBridge
)
{
  fun start(minutes: Int)
  {
    bridge.playUiClick()
    val endMs = System.currentTimeMillis() + minutes * 60_000L
    val hasOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    if (hasOverlay)
    {
      val intent = Intent(context, PomodoroFloatingService::class.java).apply {
        action = PomodoroFloatingService.ACTION_START
        putExtra(PomodoroFloatingService.EXTRA_END_TIME, endMs)
      }
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
        else context.startService(intent)
      }.onFailure {
        CalendarNotificationReceiver.schedulePomodoro(context, endMs)
      }
    }
    else
    {
      CalendarNotificationReceiver.schedulePomodoro(context, endMs)
    }

    CalendarNotificationReceiver.schedulePomodoroAlarm(context, endMs)
  }

  fun stop()
  {
    bridge.playUiClick()
    val intent = Intent(context, PomodoroFloatingService::class.java).apply {
      action = PomodoroFloatingService.ACTION_STOP
    }
    runCatching { context.startService(intent) }
    CalendarNotificationReceiver.cancelPomodoro(context)
  }

  fun isRunning(): Boolean = CalendarNotificationReceiver.isPomodoroRunning(context)
}
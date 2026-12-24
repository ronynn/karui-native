package io.github.ronynn.karuin;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.WindowInsetsController;
import android.view.WindowManager;

public final class SystemBarHelper
{
  private SystemBarHelper() {}

  public static void apply(Activity activity)
  {
    apply(activity, false);
  }

  public static void apply(Activity activity, boolean light)
  {
    if (activity == null) return;

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP)
    {
      activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
      activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
      activity.getWindow().setStatusBarColor(Color.TRANSPARENT);
      activity.getWindow().setNavigationBarColor(Color.TRANSPARENT);
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
    {
      activity.getWindow().setStatusBarContrastEnforced(false);
      activity.getWindow().setNavigationBarContrastEnforced(false);
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP)
    {
      int sysUi = View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE;

      if (light)
      {
        sysUi |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        {
          sysUi |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
      }

      activity.getWindow().getDecorView().setSystemUiVisibility(sysUi);
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
    {
      WindowInsetsController wic = activity.getWindow().getInsetsController();
      if (wic != null)
      {
        int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                 | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        wic.setSystemBarsAppearance(light ? mask : 0, mask);
      }
    }
  }
}
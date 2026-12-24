package io.github.ronynn.karuin;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.text.style.TypefaceSpan;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class NotesRemoteViewsFactory implements RemoteViewsService.RemoteViewsFactory
{
  private final Context mContext;
  private final int mAppWidgetId;
  private final List<NoteItem> mNotes = new ArrayList<>();
  private String mFontFamily = "sans-serif";

  public static class NoteItem
  {
    public final String text;
    public final boolean completed;
    public final String raw;

    public NoteItem(String text, boolean completed, String raw)
    {
      this.text = text;
      this.completed = completed;
      this.raw = raw;
    }
  }

  public NotesRemoteViewsFactory(Context context, Intent intent)
  {
    mContext = context;
    mAppWidgetId = intent.getIntExtra(
      AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
  }

  @Override
  public void onCreate() {}

  @Override
  public void onDataSetChanged()
  {
    mNotes.clear();

    SharedPreferences statePrefs = mContext.getSharedPreferences("karuin_state", Context.MODE_PRIVATE);
    String fallbackTab = statePrefs.getString("activeCategory", "Inbox");
    if (fallbackTab == null || fallbackTab.trim().isEmpty()) fallbackTab = "Inbox";

    SharedPreferences widgetPrefs = mContext.getSharedPreferences("widget_prefs", Context.MODE_PRIVATE);
    String targetTab = widgetPrefs.getString("widget_tab_" + mAppWidgetId, fallbackTab);
    if (targetTab == null || targetTab.trim().isEmpty()) targetTab = fallbackTab;

    mFontFamily = normalizeFont(widgetPrefs.getString("widget_font_" + mAppWidgetId, "sans-serif"));

    try
    {
      loadPendingNotesForTab(targetTab);

      String uriStr = resolveSyncUri(statePrefs);
      boolean loadedFromSync = false;
      if (uriStr != null && !uriStr.isEmpty())
      {
        loadedFromSync = loadFromMarkdownUri(uriStr, targetTab);
      }

      if (!loadedFromSync)
      {
        loadFromSharedPreferences(statePrefs, targetTab);
      }
    }
    catch (Throwable ignored) {}
  }

  private String normalizeFont(String raw)
  {
    if (raw == null || raw.trim().isEmpty() || "DEFAULT".equals(raw)) return "sans-serif";
    if ("MONOSPACE".equals(raw)) return "monospace";
    return raw;
  }

  private String resolveSyncUri(SharedPreferences statePrefs)
  {
    SharedPreferences syncPrefs = mContext.getSharedPreferences("sync_prefs", Context.MODE_PRIVATE);
    String uriStr = syncPrefs.getString("sync_file_uri", null);
    if (uriStr != null && !uriStr.trim().isEmpty()) return uriStr.trim();

    String stateUri = statePrefs.getString("syncFileUri", null);
    if (stateUri != null && !stateUri.trim().isEmpty()) return stateUri.trim();
    return null;
  }

  // --- SECTION: QUEUE & FILE LOADERS ---
  private void loadPendingNotesForTab(String targetTab)
  {
    SharedPreferences queue = mContext.getSharedPreferences("note_queue", Context.MODE_PRIVATE);
    String json = queue.getString("pending_notes_json", "[]");
    if (json == null || json.isEmpty() || "[]".equals(json)) return;

    try
    {
      JSONArray arr = new JSONArray(json);
      List<NoteItem> pending = new ArrayList<>();
      for (int i = 0; i < arr.length(); i++)
      {
        JSONObject item = arr.optJSONObject(i);
        if (item == null) continue;
        String text = item.optString("text", "");
        String tab = item.optString("tab", "Inbox");
        if (text.isEmpty() || !tab.equalsIgnoreCase(targetTab)) continue;
        pending.add(new NoteItem(text, false, "- [ ] " + text));
      }
      for (int i = pending.size() - 1; i >= 0; i--)
      {
        mNotes.add(0, pending.get(i));
      }
    }
    catch (Exception ignored) {}
  }

  private boolean loadFromMarkdownUri(String uriStr, String targetTab)
  {
    try
    {
      Uri uri = Uri.parse(uriStr);
      try
      {
        mContext.getContentResolver().takePersistableUriPermission(
          uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
      }
      catch (SecurityException ignored) {}

      InputStream inputStream = mContext.getContentResolver().openInputStream(uri);
      if (inputStream == null) return false;

      String currentCategory = "Inbox";
      try (BufferedReader reader = new BufferedReader(
        new InputStreamReader(inputStream, StandardCharsets.UTF_8)))
      {
        String line;
        while ((line = reader.readLine()) != null)
        {
          String trimmed = line.trim();
          if (trimmed.startsWith("## "))
          {
            currentCategory = trimmed.substring(3).replaceAll("<!--.*?-->", "").trim();
            if (currentCategory.isEmpty()) currentCategory = "Inbox";
          }
          else if (currentCategory.equalsIgnoreCase(targetTab) && isChecklistLine(trimmed))
          {
            boolean completed = trimmed.startsWith("- [x]") || trimmed.startsWith("- [X]");
            String content = trimmed.length() > 5
              ? trimmed.substring(5).replaceAll("<!--.*?-->", "").trim()
              : "";
            if (!content.isEmpty())
            {
              mNotes.add(new NoteItem(content, completed, line));
            }
          }
        }
      }
      return true;
    }
    catch (Exception e)
    {
      return false;
    }
  }

  private boolean isChecklistLine(String trimmed)
  {
    return trimmed.startsWith("- [ ]") || trimmed.startsWith("- [x]") || trimmed.startsWith("- [X]");
  }

  private void loadFromSharedPreferences(SharedPreferences statePrefs, String targetTab)
  {
    String jsonStr = statePrefs.getString("notes_json", null);
    if (jsonStr == null || jsonStr.trim().isEmpty())
    {
      SharedPreferences queue = mContext.getSharedPreferences("note_queue", Context.MODE_PRIVATE);
      jsonStr = queue.getString("notes_data", null);
    }
    if (jsonStr == null || jsonStr.trim().isEmpty()) return;

    try
    {
      JSONArray array = new JSONArray(jsonStr);
      for (int i = 0; i < array.length(); i++)
      {
        JSONObject obj = array.optJSONObject(i);
        if (obj == null) continue;

        String category = obj.optString("category", "Inbox");
        if (!category.equalsIgnoreCase(targetTab)) continue;

        String text = obj.optString("text", "");
        boolean completed = obj.optBoolean("completed", false);
        if (!text.isEmpty())
        {
          String rawMark = completed ? "- [x] " : "- [ ] ";
          mNotes.add(new NoteItem(text, completed, rawMark + text));
        }
      }
    }
    catch (Exception ignored) {}
  }

  @Override
  public void onDestroy()
  {
    mNotes.clear();
  }

  @Override
  public int getCount()
  {
    return mNotes.size();
  }

  @Override
  public RemoteViews getViewAt(int position)
  {
    if (position < 0 || position >= mNotes.size()) return null;

    NoteItem item = mNotes.get(position);
    RemoteViews views = new RemoteViews(mContext.getPackageName(), R.layout.widget_item);

    SpannableString span = new SpannableString(item.text);
    if (item.completed)
    {
      span.setSpan(new StrikethroughSpan(), 0, span.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    span.setSpan(new TypefaceSpan(mFontFamily), 0, span.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

    views.setTextViewText(R.id.widget_item_text, span);

    Intent fillInIntent = new Intent();
    fillInIntent.putExtra("raw_note", item.raw);
    fillInIntent.putExtra("widget_id", mAppWidgetId);
    views.setOnClickFillInIntent(R.id.widget_item_text, fillInIntent);

    return views;
  }

  @Override
  public RemoteViews getLoadingView()
  {
    return new RemoteViews(mContext.getPackageName(), R.layout.widget_loading);
  }

  @Override
  public int getViewTypeCount()
  {
    return 1;
  }

  @Override
  public long getItemId(int position)
  {
    return position;
  }

  @Override
  public boolean hasStableIds()
  {
    return true;
  }
}
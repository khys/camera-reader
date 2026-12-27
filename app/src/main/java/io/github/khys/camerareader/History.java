package io.github.khys.camerareader;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Scan history, text only: the decoded value, its format and when
 * it was read. Photos are never stored. Kept on this device only
 * (no sync), newest first, capped so it cannot grow without bound. */
final class History {
    static final class Entry {
        final long id;
        final int mode;
        final int format;
        final String value;
        final long atMs;

        Entry(long id, int mode, int format, String value, long atMs) {
            this.id = id;
            this.mode = mode;
            this.format = format;
            this.value = value;
            this.atMs = atMs;
        }
    }

    private static final String PREFS = "history";
    private static final String KEY = "entries";
    private static final int MAX_ENTRIES = 200;

    private History() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static synchronized List<Entry> list(Context context) {
        List<Entry> entries = new ArrayList<>();
        String json = prefs(context).getString(KEY, null);
        if (json == null) {
            return entries;
        }
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                entries.add(new Entry(
                        obj.optLong("id"),
                        obj.optInt("mode"),
                        obj.optInt("format"),
                        obj.optString("value", ""),
                        obj.optLong("at")));
            }
        } catch (Exception ignored) {
            // A corrupt history reads as empty rather than crashing.
        }
        return entries;
    }

    static synchronized int count(Context context) {
        return list(context).size();
    }

    static synchronized void add(Context context, int mode, int format,
                                 String value) {
        if (value == null || value.isEmpty()) {
            return;
        }
        List<Entry> entries = list(context);
        long now = System.currentTimeMillis();
        entries.add(0, new Entry(now, mode, format, value, now));
        while (entries.size() > MAX_ENTRIES) {
            entries.remove(entries.size() - 1);
        }
        save(context, entries);
    }

    static synchronized void remove(Context context, long id) {
        List<Entry> entries = list(context);
        entries.removeIf(entry -> entry.id == id);
        save(context, entries);
    }

    static synchronized void clear(Context context) {
        prefs(context).edit().remove(KEY).apply();
    }

    private static void save(Context context, List<Entry> entries) {
        try {
            JSONArray array = new JSONArray();
            for (Entry entry : entries) {
                JSONObject obj = new JSONObject();
                obj.put("id", entry.id);
                obj.put("mode", entry.mode);
                obj.put("format", entry.format);
                obj.put("value", entry.value);
                obj.put("at", entry.atMs);
                array.put(obj);
            }
            prefs(context).edit().putString(KEY, array.toString()).apply();
        } catch (Exception ignored) {
        }
    }
}

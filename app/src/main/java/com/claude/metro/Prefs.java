package com.claude.metro;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** Saved settings and the Start screen layout. */
public final class Prefs {
    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("metro", Context.MODE_PRIVATE);
    }

    public static int accent(Context c) { return sp(c).getInt("accent", 0xFF1BA1E2); }
    public static void setAccent(Context c, int v) { sp(c).edit().putInt("accent", v).apply(); bump(c); }

    public static boolean moreTiles(Context c) { return sp(c).getBoolean("moreTiles", false); }
    public static void setMoreTiles(Context c, boolean v) { sp(c).edit().putBoolean("moreTiles", v).apply(); bump(c); }

    public static boolean originalIcons(Context c) { return sp(c).getBoolean("origIcons", false); }
    public static void setOriginalIcons(Context c, boolean v) { sp(c).edit().putBoolean("origIcons", v).apply(); bump(c); }

    /** Changes whenever something needs the Start screen to be rebuilt. */
    public static int stamp(Context c) { return sp(c).getInt("stamp", 0); }
    public static void bump(Context c) { sp(c).edit().putInt("stamp", stamp(c) + 1).apply(); }

    public static boolean flag(Context c, String k) { return sp(c).getBoolean("f_" + k, false); }
    public static void setFlag(Context c, String k, boolean v) { sp(c).edit().putBoolean("f_" + k, v).apply(); }

    public static List<Tile> loadTiles(Context c) {
        String s = sp(c).getString("tiles", null);
        if (s == null) return null;
        List<Tile> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) out.add(Tile.fromJson(a.getJSONObject(i)));
        } catch (Exception e) {
            return null;
        }
        return out;
    }

    public static void saveTiles(Context c, List<Tile> tiles) {
        JSONArray a = new JSONArray();
        for (Tile t : tiles) a.put(t.toJson());
        sp(c).edit().putString("tiles", a.toString()).apply();
    }

    public static void clearTiles(Context c) {
        sp(c).edit().remove("tiles").apply();
        bump(c);
    }
}

package com.claude.metro;

import org.json.JSONObject;

/** One tile on the Start screen. */
public class Tile {
    public static final int SMALL = 0, MEDIUM = 1, WIDE = 2;
    public static final String APP = "app", PHONE = "phone", MESSAGES = "messages",
            CLOCK = "clock", PHOTOS = "photos";

    public String type;
    public String pkg, cls;
    public int size = MEDIUM;
    /** 0 = use the theme accent color. */
    public int color;

    public static Tile app(String pkg, String cls, int size) {
        Tile t = new Tile();
        t.type = APP; t.pkg = pkg; t.cls = cls; t.size = size;
        return t;
    }

    public static Tile special(String type, int size) {
        Tile t = new Tile();
        t.type = type; t.size = size;
        return t;
    }

    public String key() {
        return APP.equals(type) ? pkg + "/" + cls : type;
    }

    public int spanW() { return size == SMALL ? 1 : size == MEDIUM ? 2 : 4; }
    public int spanH() { return size == SMALL ? 1 : 2; }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("type", type);
            o.put("size", size);
            if (color != 0) o.put("color", color);
            if (pkg != null) o.put("pkg", pkg);
            if (cls != null) o.put("cls", cls);
        } catch (Exception ignored) {}
        return o;
    }

    public static Tile fromJson(JSONObject o) {
        Tile t = new Tile();
        t.type = o.optString("type", APP);
        t.size = o.optInt("size", MEDIUM);
        t.color = o.optInt("color", 0);
        t.pkg = o.has("pkg") ? o.optString("pkg") : null;
        t.cls = o.has("cls") ? o.optString("cls") : null;
        return t;
    }
}

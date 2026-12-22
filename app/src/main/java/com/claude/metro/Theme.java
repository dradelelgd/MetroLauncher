package com.claude.metro;

import android.content.Context;
import android.graphics.Typeface;

/** Windows Phone colours and fonts. */
public final class Theme {
    private Theme() {}

    /** The 20 accent colours of Windows Phone 8 / 8.1. */
    public static final int[] ACCENTS = {
            0xFFA4C400, 0xFF60A917, 0xFF008A00, 0xFF00ABA9, 0xFF1BA1E2,
            0xFF0050EF, 0xFF6A00FF, 0xFFAA00FF, 0xFFF472D0, 0xFFD80073,
            0xFFA20025, 0xFFE51400, 0xFFFA6800, 0xFFF0A30A, 0xFFE3C800,
            0xFF825A2C, 0xFF6D8764, 0xFF647687, 0xFF76608A, 0xFF87794E};
    public static final String[] NAMES = {
            "lime", "green", "emerald", "teal", "cyan",
            "cobalt", "indigo", "violet", "pink", "magenta",
            "crimson", "red", "orange", "amber", "yellow",
            "brown", "olive", "steel", "mauve", "taupe"};

    public static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    public static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    public static final Typeface SEMIBOLD = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }
}

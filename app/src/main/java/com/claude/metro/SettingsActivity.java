package com.claude.metro;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** "start+theme" settings page, Windows Phone style. */
public class SettingsActivity extends Activity {

    private LinearLayout col;
    private boolean shownOnce;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        build();
    }

    private int dp(float v) { return Theme.dp(this, v); }

    private void build() {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(22), dp(26), dp(22), dp(40));
        sv.addView(col);
        setContentView(sv);

        TextView app = text("METRO LAUNCHER", 13, Theme.SEMIBOLD, Color.WHITE);
        col.addView(app);
        TextView title = text("start+theme", 44, Theme.LIGHT, Color.WHITE);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.bottomMargin = dp(18);
        col.addView(title, tl);

        section("Accent color");
        TextView cur = text(currentName(), 15, Theme.REGULAR, Prefs.accent(this));
        col.addView(cur);
        GridLayout g = new GridLayout(this);
        g.setColumnCount(5);
        int w = getResources().getDisplayMetrics().widthPixels - dp(44);
        int size = (w - 5 * dp(8)) / 5;
        for (int i = 0; i < Theme.ACCENTS.length; i++) {
            final int color = Theme.ACCENTS[i];
            FrameLayout sq = new FrameLayout(this);
            GradientDrawable d = new GradientDrawable();
            d.setColor(color);
            if (color == Prefs.accent(this)) d.setStroke(dp(3), Color.WHITE);
            sq.setBackground(d);
            sq.setOnClickListener(v -> {
                Prefs.setAccent(this, color);
                recreate();
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = size;
            lp.height = size;
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            g.addView(sq, lp);
        }
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-2, -2);
        glp.topMargin = dp(8);
        col.addView(g, glp);

        section("Start screen");
        toggle("Show more tiles", Prefs.moreTiles(this), on -> Prefs.setMoreTiles(this, on));
        toggle("Original app icons (in color)", Prefs.originalIcons(this), on -> Prefs.setOriginalIcons(this, on));

        section("Pin tiles");
        button("pin Clock tile", v -> pinSpecial(Tile.CLOCK, Tile.WIDE));
        button("pin Photos tile", v -> pinSpecial(Tile.PHOTOS, Tile.WIDE));
        button("pin Phone tile", v -> pinSpecial(Tile.PHONE, Tile.MEDIUM));
        button("pin Messaging tile", v -> pinSpecial(Tile.MESSAGES, Tile.MEDIUM));

        section("Permissions");
        button("calls & photos", v -> requestPermissions(new String[]{
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.READ_CONTACTS,
                Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES
                        : Manifest.permission.READ_EXTERNAL_STORAGE}, 5));
        button("set as default home screen", v -> open(new Intent(Settings.ACTION_HOME_SETTINGS)));

        section("Other");
        button("reset start screen", v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("reset start screen?")
                .setMessage("Your tiles go back to the default layout.")
                .setPositiveButton("reset", (d, x) -> {
                    Prefs.clearTiles(this);
                    Toast.makeText(this, "Start screen reset", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("cancel", null).show());

        TextView ver = text("Metro Launcher · version " + MainActivity.VERSION, 13, Theme.REGULAR, 0xFF8A8A8A);
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-2, -2);
        vl.topMargin = dp(36);
        col.addView(ver, vl);
    }

    @Override protected void onResume() {
        super.onResume();
        // refresh the ✓ next to notification access after coming back
        if (shownOnce) build();
        shownOnce = true;
    }

    private String currentName() {
        int a = Prefs.accent(this);
        for (int i = 0; i < Theme.ACCENTS.length; i++) if (Theme.ACCENTS[i] == a) return Theme.NAMES[i];
        return "";
    }

    private TextView text(String s, float sp, android.graphics.Typeface tf, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTypeface(tf);
        t.setTextColor(color);
        return t;
    }

    private void section(String s) {
        TextView t = text(s, 15, Theme.REGULAR, 0xFF9A9A9A);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(26);
        lp.bottomMargin = dp(4);
        col.addView(t, lp);
    }

    private interface OnToggle { void set(boolean on); }

    private void toggle(String label, boolean value, OnToggle cb) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextColor(Color.WHITE);
        s.setTextSize(19);
        s.setTypeface(Theme.LIGHT);
        s.setChecked(value);
        s.setPadding(0, dp(10), 0, dp(10));
        s.setOnCheckedChangeListener((b, on) -> cb.set(on));
        col.addView(s, new LinearLayout.LayoutParams(-1, -2));
    }

    private void button(String label, View.OnClickListener l) {
        TextView t = text(label, 19, Theme.LIGHT, Color.WHITE);
        t.setPadding(0, dp(10), 0, dp(10));
        t.setGravity(Gravity.CENTER_VERTICAL);
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        t.setBackgroundResource(tv.resourceId);
        t.setOnClickListener(l);
        col.addView(t, new LinearLayout.LayoutParams(-1, -2));
    }

    private void open(Intent i) {
        try { startActivity(i); }
        catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {}
        }
    }

    private void pinSpecial(String type, int size) {
        List<Tile> l = Prefs.loadTiles(this);
        if (l == null) return;
        for (Tile t : l) if (type.equals(t.type)) {
            Toast.makeText(this, "Already on Start", Toast.LENGTH_SHORT).show();
            return;
        }
        l.add(Tile.special(type, size));
        Prefs.saveTiles(this, l);
        Prefs.bump(this);
        Toast.makeText(this, "Pinned to Start", Toast.LENGTH_SHORT).show();
    }
}

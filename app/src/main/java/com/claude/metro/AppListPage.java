package com.claude.metro;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The Windows Phone 8.1 app list: alphabetical, letter headers, jump grid, search. */
public class AppListPage {

    public interface Host {
        void launchApp(AppRepo.App a);
        void pinApp(AppRepo.App a);
        void appInfo(AppRepo.App a);
        void uninstall(AppRepo.App a);
        void openSettings();
        Bitmap appIcon(AppRepo.App a, int px);
        int accent();
    }

    private static final String KEYS = "#abcdefghijklmnopqrstuvwxyz";
    private static final String GLOBE = "🌐";
    private static final Object SETTINGS_ROW = new Object();

    private static final class Header {
        final String key;
        Header(String k) { key = k; }
    }

    private final Context c;
    private final Host host;
    public final FrameLayout root;
    private final ListView list;
    private final EditText search;
    private final FrameLayout jump;
    private final GridLayout jumpGrid;

    private final List<AppRepo.App> apps = new ArrayList<>();
    private final List<Object> rows = new ArrayList<>();
    private final Map<String, Integer> headerPos = new HashMap<>();
    private final Set<String> present = new HashSet<>();
    private final BaseAdapter adapter;

    public AppListPage(Context ctx, Host h) {
        c = ctx;
        host = h;
        root = new FrameLayout(c);

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);

        search = new EditText(c);
        search.setHint("search");
        search.setHintTextColor(0xFF8A8A8A);
        search.setTextColor(Color.WHITE);
        search.setTextSize(18);
        search.setTypeface(Theme.REGULAR);
        search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_DONE);
        search.setPadding(dp(12), 0, dp(12), 0);
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(0xFF1E1E1E);
        search.setBackground(sb);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, dp(46));
        slp.setMargins(dp(16), dp(30), dp(16), dp(10));
        col.addView(search, slp);

        list = new ListView(c);
        list.setDivider(null);
        list.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        list.setVerticalScrollBarEnabled(false);
        list.setPadding(dp(16), 0, dp(16), dp(40));
        list.setClipToPadding(false);
        list.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        col.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        jump = new FrameLayout(c);
        jump.setBackgroundColor(0xF2000000);
        jump.setVisibility(View.GONE);
        jump.setClickable(true);
        jump.setOnClickListener(v -> hideJump());
        ScrollView js = new ScrollView(c);
        js.setVerticalScrollBarEnabled(false);
        jumpGrid = new GridLayout(c);
        jumpGrid.setColumnCount(4);
        jumpGrid.setPadding(dp(14), dp(40), dp(14), dp(30));
        js.addView(jumpGrid, new FrameLayout.LayoutParams(-1, -2));
        jump.addView(js, new FrameLayout.LayoutParams(-1, -1));
        root.addView(jump, new FrameLayout.LayoutParams(-1, -1));

        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            Object o = rows.get(pos);
            if (o == SETTINGS_ROW) host.openSettings();
            else if (o instanceof Header) showJump();
            else if (o instanceof AppRepo.App) {
                hideKeyboard();
                host.launchApp((AppRepo.App) o);
            }
        });
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            Object o = rows.get(pos);
            if (o instanceof AppRepo.App) {
                showMenu(v, (AppRepo.App) o);
                return true;
            }
            return false;
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable s) { rebuildRows(); }
        });
    }

    private int dp(float v) { return Theme.dp(c, v); }

    // ------------------------------------------------------------------ data

    static String keyOf(String label) {
        if (TextUtils.isEmpty(label)) return "#";
        String first = label.substring(0, 1);
        String base = Normalizer.normalize(first, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        char ch = base.isEmpty() ? first.charAt(0) : Character.toLowerCase(base.charAt(0));
        if (ch >= 'a' && ch <= 'z') return String.valueOf(ch);
        if (ch < 128) return "#";
        return GLOBE;
    }

    private static int groupIndex(String k) {
        if (k.equals(GLOBE)) return 100;
        int i = KEYS.indexOf(k);
        return i < 0 ? 0 : i;
    }

    public void setApps(List<AppRepo.App> l) {
        apps.clear();
        apps.addAll(l);
        Collections.sort(apps, (a, b) -> {
            int g = groupIndex(keyOf(a.label)) - groupIndex(keyOf(b.label));
            if (g != 0) return g;
            return a.label.toLowerCase(Locale.ROOT).compareTo(b.label.toLowerCase(Locale.ROOT));
        });
        rebuildRows();
    }

    private void rebuildRows() {
        rows.clear();
        headerPos.clear();
        present.clear();
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            rows.add(SETTINGS_ROW);
            String cur = null;
            for (AppRepo.App a : apps) {
                String k = keyOf(a.label);
                if (!k.equals(cur)) {
                    cur = k;
                    headerPos.put(k, rows.size());
                    present.add(k);
                    rows.add(new Header(k));
                }
                rows.add(a);
            }
        } else {
            for (AppRepo.App a : apps)
                if (a.label.toLowerCase(Locale.ROOT).contains(q)) rows.add(a);
        }
        adapter.notifyDataSetChanged();
    }

    public void refreshTheme() { adapter.notifyDataSetChanged(); }

    // ------------------------------------------------------------------ jump grid

    private void showJump() {
        hideKeyboard();
        jumpGrid.removeAllViews();
        int w = root.getWidth() > 0 ? root.getWidth() : c.getResources().getDisplayMetrics().widthPixels;
        int size = (w - dp(28) - 4 * dp(8)) / 4;
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < KEYS.length(); i++) keys.add(String.valueOf(KEYS.charAt(i)));
        keys.add(GLOBE);
        int accent = host.accent();
        for (String k : keys) {
            boolean on = present.contains(k);
            FrameLayout sq = new FrameLayout(c);
            sq.setBackgroundColor(on ? accent : 0xFF262626);
            TextView t = new TextView(c);
            t.setText(k);
            t.setTextColor(on ? Color.WHITE : 0xFF5A5A5A);
            t.setTextSize(34);
            t.setTypeface(Theme.LIGHT);
            t.setIncludeFontPadding(false);
            FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
            tl.setMargins(dp(8), 0, 0, dp(6));
            sq.addView(t, tl);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = size;
            lp.height = size;
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            if (on) {
                sq.setOnClickListener(v -> {
                    Integer pos = headerPos.get(k);
                    hideJump();
                    if (pos != null) list.setSelection(pos);
                });
            }
            jumpGrid.addView(sq, lp);
        }
        jump.setVisibility(View.VISIBLE);
        jump.setAlpha(0f);
        jumpGrid.setScaleX(1.15f);
        jumpGrid.setScaleY(1.15f);
        jump.animate().alpha(1f).setDuration(160).start();
        jumpGrid.animate().scaleX(1f).scaleY(1f).setDuration(200).start();
    }

    public boolean isJumpVisible() { return jump.getVisibility() == View.VISIBLE; }

    public void hideJump() {
        if (!isJumpVisible()) return;
        jump.animate().alpha(0f).setDuration(140).withEndAction(() -> jump.setVisibility(View.GONE)).start();
    }

    // ------------------------------------------------------------------ misc

    private void showMenu(View anchor, AppRepo.App a) {
        PopupMenu m = new PopupMenu(c, anchor);
        m.getMenu().add(0, 1, 0, "pin to start");
        m.getMenu().add(0, 2, 1, "app info");
        m.getMenu().add(0, 3, 2, "uninstall");
        m.setOnMenuItemClickListener(it -> {
            switch (it.getItemId()) {
                case 1: host.pinApp(a); break;
                case 2: host.appInfo(a); break;
                case 3: host.uninstall(a); break;
            }
            return true;
        });
        m.show();
    }

    public void hideKeyboard() {
        InputMethodManager im = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
    }

    public void reset() {
        hideKeyboard();
        if (search.getText().length() > 0) search.setText("");
        jump.setVisibility(View.GONE);
        list.setSelection(0);
    }

    /** Turnstile-out animation for the whole list before an app opens. */
    public void turnstileOut() {
        list.setPivotX(0);
        list.setPivotY(list.getHeight() / 2f);
        list.animate().rotationY(-80).alpha(0f).setDuration(200).start();
    }

    public void resetAnim() {
        list.animate().cancel();
        list.setRotationY(0);
        list.setAlpha(1f);
    }

    // ------------------------------------------------------------------ adapter

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int p) { return rows.get(p); }
        @Override public long getItemId(int p) { return p; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int p) { return rows.get(p) instanceof Header ? 0 : 1; }

        @Override public View getView(int p, View v, ViewGroup parent) {
            Object o = rows.get(p);
            int accent = host.accent();
            if (o instanceof Header) {
                if (v == null) v = makeHeader();
                FrameLayout sq = (FrameLayout) ((LinearLayout) v).getChildAt(0);
                GradientDrawable g = new GradientDrawable();
                g.setColor(Color.TRANSPARENT);
                g.setStroke(dp(2), accent);
                sq.setBackground(g);
                ((TextView) sq.getChildAt(0)).setText(((Header) o).key);
                return v;
            }
            if (v == null) v = makeRow();
            LinearLayout row = (LinearLayout) v;
            FrameLayout sq = (FrameLayout) row.getChildAt(0);
            ImageView iv = (ImageView) sq.getChildAt(0);
            TextView tv = (TextView) row.getChildAt(1);
            sq.setBackgroundColor(accent);
            if (o == SETTINGS_ROW) {
                iv.setImageResource(android.R.drawable.ic_menu_preferences);
                iv.setColorFilter(Color.WHITE);
                tv.setText("start+theme");
            } else {
                AppRepo.App a = (AppRepo.App) o;
                iv.clearColorFilter();
                iv.setImageBitmap(host.appIcon(a, dp(34)));
                tv.setText(a.label);
            }
            return v;
        }

        private View makeHeader() {
            LinearLayout l = new LinearLayout(c);
            l.setPadding(0, dp(14), 0, dp(6));
            FrameLayout sq = new FrameLayout(c);
            TextView t = new TextView(c);
            t.setTextColor(Color.WHITE);
            t.setTextSize(26);
            t.setTypeface(Theme.LIGHT);
            t.setIncludeFontPadding(false);
            FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
            tl.setMargins(dp(6), 0, 0, dp(4));
            sq.addView(t, tl);
            l.addView(sq, new LinearLayout.LayoutParams(dp(50), dp(50)));
            return l;
        }

        private View makeRow() {
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(5), 0, dp(5));
            FrameLayout sq = new FrameLayout(c);
            ImageView iv = new ImageView(c);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            sq.addView(iv, new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER));
            row.addView(sq, new LinearLayout.LayoutParams(dp(50), dp(50)));
            TextView tv = new TextView(c);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(20);
            tv.setTypeface(Theme.LIGHT);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.leftMargin = dp(14);
            row.addView(tv, tl);
            return row;
        }
    }
}

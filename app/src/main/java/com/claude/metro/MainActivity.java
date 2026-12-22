package com.claude.metro;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.CallLog;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Metro Launcher v1 — Windows Phone 8.1 (Lumia 1020) style home screen. */
public class MainActivity extends Activity implements TileGrid.Listener, TileView.Host, AppListPage.Host {

    public static final String VERSION = "1.2";

    private static final int REQ_PERMS = 1, REQ_HOME = 2, REQ_PHOTOS = 3;

    private HorizontalPager pager;
    private ScrollView startScroll;
    private TileGrid grid;
    private AppListPage appPage;
    private View arrow;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final ExecutorService photoBg = Executors.newSingleThreadExecutor();
    private final Map<String, Bitmap> iconCache = new HashMap<>();
    private final PhotoSource photos = new PhotoSource();
    private final Random rnd = new Random();

    private int builtStamp = -1;
    private boolean appsReady, resumed, launched, observersOn;
    private String dialerPkg, smsPkg;
    private BroadcastReceiver timeRx, pkgRx;
    private ContentObserver observer;

    // ------------------------------------------------------------------ lifecycle

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);

        pager = new HorizontalPager(this);

        startScroll = new ScrollView(this);
        startScroll.setVerticalScrollBarEnabled(false);
        startScroll.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        grid = new TileGrid(this);
        grid.listener = this;
        grid.scroller = startScroll;
        col.addView(grid, new LinearLayout.LayoutParams(-1, -2));
        arrow = makeArrow();
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(46), dp(46));
        alp.gravity = Gravity.END;
        alp.setMargins(0, dp(10), dp(14), dp(40));
        col.addView(arrow, alp);
        startScroll.addView(col, new FrameLayout.LayoutParams(-1, -2));
        pager.addView(startScroll);

        appPage = new AppListPage(this, this);
        pager.addView(appPage.root);
        setContentView(pager);

        pager.listener = p -> {
            if (grid.isEditMode()) grid.exitEditMode();
            if (p == 0) appPage.hideKeyboard();
        };

        NotifService.onChange = () -> h.post(this::applyLive);
        resolveDefaults();
        registerReceivers();
        registerObservers();
        reloadApps();

        if (!Prefs.flag(this, "askedPerms")) {
            Prefs.setFlag(this, "askedPerms", true);
            requestPerms();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (appsReady && builtStamp != Prefs.stamp(this)) {
            iconCache.clear();
            buildTiles();
            appPage.refreshTheme();
            ((GradientDrawable) arrow.getBackground()).setStroke(dp(2), Color.WHITE);
        } else {
            turnstileIn(launched);
        }
        launched = false;
        appPage.resetAnim();
        if (appsReady && hasPhotoPerm() && photos.isEmpty()) loadPhotos();
        registerObservers();
        updateClocks();
        refreshLive();
        h.removeCallbacks(flipLoop);
        h.removeCallbacks(photoLoop);
        h.postDelayed(flipLoop, 2500);
        h.postDelayed(photoLoop, 5000);
    }

    @Override protected void onPause() {
        super.onPause();
        resumed = false;
        h.removeCallbacks(flipLoop);
        h.removeCallbacks(photoLoop);
        if (grid.isEditMode()) grid.exitEditMode();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        NotifService.onChange = null;
        try { unregisterReceiver(timeRx); } catch (Exception ignored) {}
        try { unregisterReceiver(pkgRx); } catch (Exception ignored) {}
        if (observer != null) getContentResolver().unregisterContentObserver(observer);
        bg.shutdown();
        photoBg.shutdown();
    }

    /** Home button pressed while we are already showing. */
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (grid.isEditMode()) { grid.exitEditMode(); return; }
        if (appPage.isJumpVisible()) appPage.hideJump();
        if (pager.getPage() != 0) {
            pager.setPage(0, true);
            appPage.reset();
        } else {
            startScroll.smoothScrollTo(0, 0);
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (appPage.isJumpVisible()) { appPage.hideJump(); return; }
        if (grid.isEditMode()) { grid.exitEditMode(); return; }
        if (pager.getPage() != 0) { pager.setPage(0, true); appPage.reset(); return; }
        startScroll.smoothScrollTo(0, 0);
    }

    private int dp(float v) { return Theme.dp(this, v); }

    private View makeArrow() {
        TextView t = new TextView(this);
        t.setText("→");
        t.setTextColor(Color.WHITE);
        t.setTextSize(22);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(Color.TRANSPARENT);
        g.setStroke(dp(2), Color.WHITE);
        t.setBackground(g);
        t.setOnClickListener(v -> pager.setPage(1, true));
        return t;
    }

    // ------------------------------------------------------------------ apps & tiles

    private void resolveDefaults() {
        try {
            TelecomManager tm = (TelecomManager) getSystemService(TELECOM_SERVICE);
            dialerPkg = tm != null ? tm.getDefaultDialerPackage() : null;
        } catch (Exception e) { dialerPkg = null; }
        try { smsPkg = Telephony.Sms.getDefaultSmsPackage(this); } catch (Exception e) { smsPkg = null; }
    }

    private void reloadApps() {
        bg.execute(() -> {
            List<AppRepo.App> l = AppRepo.load(this);
            h.post(() -> {
                appsReady = true;
                iconCache.clear();
                appPage.setApps(l);
                buildTiles();
            });
        });
    }

    private void buildTiles() {
        List<Tile> tiles = Prefs.loadTiles(this);
        if (tiles == null) {
            tiles = defaultTiles();
            Prefs.saveTiles(this, tiles);
        }
        boolean changed = false;
        for (Iterator<Tile> it = tiles.iterator(); it.hasNext(); ) {
            Tile t = it.next();
            if (!Tile.APP.equals(t.type)) continue;
            if (AppRepo.find(t.pkg, t.cls) != null) continue;
            AppRepo.App a = AppRepo.findByPkg(t.pkg);
            if (a != null) t.cls = a.cls; else it.remove();
            changed = true;
        }
        if (changed) Prefs.saveTiles(this, tiles);

        grid.setColumns(Prefs.moreTiles(this) ? 6 : 4);
        List<TileView> views = new ArrayList<>();
        for (Tile t : tiles) views.add(new TileView(this, t, this));
        grid.setTiles(views);
        builtStamp = Prefs.stamp(this);
        applyLive();
        updateClocks();
        loadPhotos();
    }

    private void addApp(List<Tile> l, String pkg, int size) {
        if (pkg == null) return;
        AppRepo.App a = AppRepo.findByPkg(pkg);
        if (a == null) return;
        for (Tile t : l) if (Tile.APP.equals(t.type) && pkg.equals(t.pkg)) return;
        l.add(Tile.app(a.pkg, a.cls, size));
    }

    private String pkgFor(Intent i) {
        try {
            ResolveInfo ri = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null && !"android".equals(ri.activityInfo.packageName))
                return ri.activityInfo.packageName;
        } catch (Exception ignored) {}
        return null;
    }

    private List<Tile> defaultTiles() {
        List<Tile> l = new ArrayList<>();
        l.add(Tile.special(Tile.CLOCK, Tile.WIDE));
        l.add(Tile.special(Tile.PHONE, Tile.MEDIUM));
        l.add(Tile.special(Tile.MESSAGES, Tile.MEDIUM));
        if (AppRepo.findByPkg("com.whatsapp") != null) addApp(l, "com.whatsapp", Tile.MEDIUM);
        else addApp(l, "com.whatsapp.w4b", Tile.MEDIUM);
        addApp(l, pkgFor(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)), Tile.SMALL);
        addApp(l, "com.android.chrome", Tile.SMALL);
        addApp(l, "com.android.settings", Tile.SMALL);
        addApp(l, "com.android.vending", Tile.SMALL);
        l.add(Tile.special(Tile.PHOTOS, Tile.WIDE));
        addApp(l, "com.google.android.youtube", Tile.MEDIUM);
        addApp(l, "com.google.android.apps.maps", Tile.MEDIUM);
        return l;
    }

    // ------------------------------------------------------------------ TileView.Host

    @Override public int accent() { return Prefs.accent(this); }

    @Override public String label(Tile t) {
        switch (t.type) {
            case Tile.PHONE: return "Phone";
            case Tile.MESSAGES: return "Messaging";
            case Tile.CLOCK: return "Clock";
            case Tile.PHOTOS: return "Photos";
            default:
                AppRepo.App a = AppRepo.find(t.pkg, t.cls);
                return a != null ? a.label : t.pkg;
        }
    }

    private Drawable drawableFor(Tile t) {
        PackageManager pm = getPackageManager();
        try {
            switch (t.type) {
                case Tile.PHONE: {
                    ResolveInfo ri = pm.resolveActivity(new Intent(Intent.ACTION_DIAL), 0);
                    if (ri != null) return ri.loadIcon(pm);
                    return dialerPkg != null ? pm.getApplicationIcon(dialerPkg) : null;
                }
                case Tile.MESSAGES: {
                    if (smsPkg == null) return null;
                    AppRepo.App a = AppRepo.findByPkg(smsPkg);
                    return a != null ? a.icon : pm.getApplicationIcon(smsPkg);
                }
                case Tile.APP: {
                    AppRepo.App a = AppRepo.find(t.pkg, t.cls);
                    if (a == null) a = AppRepo.findByPkg(t.pkg);
                    return a != null ? a.icon : null;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    @Override public Bitmap icon(Tile t, int px) {
        String key = t.key() + "@" + px;
        Bitmap b = iconCache.get(key);
        if (b != null) return b;
        b = IconUtil.render(drawableFor(t), px, !Prefs.originalIcons(this));
        iconCache.put(key, b);
        return b;
    }

    @Override public Bitmap appIcon(AppRepo.App a, int px) {
        String key = "list:" + a.key() + "@" + px;
        Bitmap b = iconCache.get(key);
        if (b != null) return b;
        b = IconUtil.render(a.icon, px, !Prefs.originalIcons(this));
        iconCache.put(key, b);
        return b;
    }

    // ------------------------------------------------------------------ TileGrid.Listener

    @Override public void onTileClick(TileView tv) {
        if (Tile.PHOTOS.equals(tv.tile.type) && !hasPhotoPerm()) {
            requestPermissions(new String[]{photoPerm()}, REQ_PHOTOS);
            return;
        }
        turnstileOut(tv, () -> launchTile(tv.tile));
    }

    @Override public void onTilesChanged() { Prefs.saveTiles(this, grid.models()); }

    @Override public void onTileResized(TileView t) {
        applyLive();
        updateClocks();
        if (Tile.PHOTOS.equals(t.tile.type)) nextPhoto(false);
    }

    @Override public void onTileColor(TileView tv) {
        android.widget.GridLayout g = new android.widget.GridLayout(this);
        g.setColumnCount(5);
        int pad = dp(16);
        g.setPadding(pad, pad, pad, 0);
        int size = dp(48);
        final AlertDialog[] dlg = new AlertDialog[1];
        for (int c : Theme.ACCENTS) {
            View sq = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setColor(c);
            if (c == tv.tile.color) d.setStroke(dp(3), Color.WHITE);
            sq.setBackground(d);
            sq.setOnClickListener(v -> { setTileColor(tv, c); if (dlg[0] != null) dlg[0].dismiss(); });
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
            lp.width = size; lp.height = size;
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            g.addView(sq, lp);
        }
        dlg[0] = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("tile color")
                .setView(g)
                .setPositiveButton("theme color", (d, w) -> setTileColor(tv, 0))
                .setNegativeButton("cancel", null)
                .show();
    }

    private void setTileColor(TileView tv, int color) {
        tv.tile.color = color;
        tv.rebuild();
        onTilesChanged();
        applyLive();
        updateClocks();
        if (Tile.PHOTOS.equals(tv.tile.type)) nextPhoto(false);
    }

    private void launchTile(Tile t) {
        Intent i = null;
        PackageManager pm = getPackageManager();
        switch (t.type) {
            case Tile.APP:
                i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(new ComponentName(t.pkg, t.cls));
                break;
            case Tile.PHONE:
                i = new Intent(Intent.ACTION_DIAL);
                break;
            case Tile.MESSAGES:
                if (smsPkg != null) i = pm.getLaunchIntentForPackage(smsPkg);
                if (i == null) i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING);
                break;
            case Tile.CLOCK:
                i = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
                break;
            case Tile.PHOTOS:
                i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY);
                break;
        }
        startSafely(i);
    }

    private void startSafely(Intent i) {
        if (i == null) { turnstileIn(false); return; }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            startActivity(i);
            launched = true;
        } catch (Exception e) {
            Toast.makeText(this, "Can't open this app", Toast.LENGTH_SHORT).show();
            turnstileIn(false);
            appPage.resetAnim();
        }
    }

    // ------------------------------------------------------------------ AppListPage.Host

    @Override public void launchApp(AppRepo.App a) {
        appPage.turnstileOut();
        h.postDelayed(() -> startSafely(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(a.pkg, a.cls))), 190);
    }

    @Override public void pinApp(AppRepo.App a) {
        for (TileView tv : grid.tiles()) {
            if (Tile.APP.equals(tv.tile.type) && a.pkg.equals(tv.tile.pkg) && a.cls.equals(tv.tile.cls)) {
                Toast.makeText(this, "Already on Start", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        TileView tv = new TileView(this, Tile.app(a.pkg, a.cls, Tile.MEDIUM), this);
        grid.addTile(tv);
        onTilesChanged();
        applyLive();
        pager.setPage(0, true);
        appPage.reset();
        startScroll.postDelayed(() -> startScroll.smoothScrollTo(0, Math.max(0, tv.getTop() - dp(60))), 300);
    }

    @Override public void appInfo(AppRepo.App a) {
        startSafely(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg)));
    }

    @SuppressWarnings("deprecation")
    @Override public void uninstall(AppRepo.App a) {
        startSafely(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.pkg)));
    }

    @Override public void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    // ------------------------------------------------------------------ turnstile

    private void turnstileOut(View origin, Runnable then) {
        if (grid.isEditMode()) return;
        long maxDelay = 0;
        int sy = startScroll.getScrollY(), vh = Math.max(1, startScroll.getHeight());
        for (TileView t : grid.tiles()) {
            if (!grid.isVisibleInScroller(t)) continue;
            t.setPivotX(-t.getLeft());
            t.setPivotY(t.getHeight() / 2f);
            long delay = (long) (Math.max(0, t.getTop() - sy) / (float) vh * 140f);
            if (t == origin) delay += 70;
            maxDelay = Math.max(maxDelay, delay);
            t.animate().rotationY(-90).alpha(0f).scaleX(1f).scaleY(1f).rotationX(0)
                    .setStartDelay(delay).setDuration(170)
                    .setInterpolator(new AccelerateInterpolator()).start();
        }
        arrow.animate().alpha(0f).setDuration(120).start();
        h.postDelayed(then, maxDelay + 160);
    }

    private void turnstileIn(boolean animate) {
        int sy = startScroll.getScrollY(), vh = Math.max(1, startScroll.getHeight());
        for (TileView t : grid.tiles()) {
            t.animate().cancel();
            t.setTranslationX(0);
            t.setTranslationY(0);
            t.setRotationX(0);
            t.setScaleX(t.baseScale);
            t.setScaleY(t.baseScale);
            if (animate && grid.isVisibleInScroller(t)) {
                t.setPivotX(-t.getLeft());
                t.setPivotY(t.getHeight() / 2f);
                t.setRotationY(-70);
                t.setAlpha(0f);
                long delay = (long) (Math.max(0, t.getTop() - sy) / (float) vh * 140f);
                t.animate().rotationY(0).alpha(t.baseAlpha).setStartDelay(delay).setDuration(260)
                        .setInterpolator(new DecelerateInterpolator(1.5f))
                        .withEndAction(t::resetPivot).start();
            } else {
                t.setRotationY(0);
                t.setAlpha(t.baseAlpha);
                t.resetPivot();
            }
        }
        arrow.animate().cancel();
        arrow.setAlpha(1f);
    }

    // ------------------------------------------------------------------ live tiles

    private void refreshLive() {
        bg.execute(() -> {
            LiveData.refresh(this);
            h.post(this::applyLive);
        });
    }

    private NotifService.Info notif(String pkg) {
        if (pkg == null) return null;
        return NotifService.info.get(pkg);
    }

    private void applyLive() {
        for (TileView tv : grid.tiles()) {
            Tile t = tv.tile;
            switch (t.type) {
                case Tile.PHONE: {
                    int n = LiveData.missedCalls;
                    if (n < 0) {
                        NotifService.Info i = notif(dialerPkg);
                        n = i == null ? 0 : i.count;
                        tv.setCount(n);
                        tv.setBack(i == null ? null : i.title, i == null ? null : i.text);
                    } else {
                        tv.setCount(n);
                        String who = LiveData.missedName;
                        tv.setBack(n > 0 ? (TextUtils.isEmpty(who) ? "Missed call" : who) : null,
                                n > 0 ? (n == 1 ? "missed call" : n + " missed calls") : null);
                    }
                    break;
                }
                case Tile.MESSAGES: {
                    int n = LiveData.unreadSms;
                    if (n < 0) {
                        NotifService.Info i = notif(smsPkg);
                        tv.setCount(i == null ? 0 : i.count);
                        tv.setBack(i == null ? null : i.title, i == null ? null : i.text);
                    } else {
                        tv.setCount(n);
                        tv.setBack(n > 0 ? LiveData.smsFrom : null, n > 0 ? LiveData.smsBody : null);
                    }
                    break;
                }
                case Tile.APP: {
                    NotifService.Info i = notif(t.pkg);
                    tv.setCount(i == null ? 0 : i.count);
                    tv.setBack(i == null ? null : i.title, i == null ? null : i.text);
                    break;
                }
            }
        }
    }

    private void updateClocks() {
        for (TileView tv : grid.tiles()) if (Tile.CLOCK.equals(tv.tile.type)) tv.updateClock();
    }

    private final Runnable flipLoop = new Runnable() {
        @Override public void run() {
            if (!resumed) return;
            if (!grid.isEditMode()) {
                List<TileView> c = new ArrayList<>();
                for (TileView tv : grid.tiles()) if (tv.canFlip() && grid.isVisibleInScroller(tv)) c.add(tv);
                if (!c.isEmpty()) c.get(rnd.nextInt(c.size())).flip();
            }
            h.postDelayed(this, 3000 + rnd.nextInt(2500));
        }
    };

    private final Runnable photoLoop = new Runnable() {
        @Override public void run() {
            if (!resumed) return;
            if (!grid.isEditMode()) nextPhoto(true);
            h.postDelayed(this, 7000);
        }
    };

    private static String photoPerm() {
        return Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean hasPhotoPerm() { return LiveData.has(this, photoPerm()); }

    private void loadPhotos() {
        if (!hasPhotoPerm()) return;
        photoBg.execute(() -> {
            photos.load(this);
            h.post(() -> nextPhoto(false));
        });
    }

    private void nextPhoto(boolean animate) {
        for (TileView tv : grid.tiles()) {
            if (!Tile.PHOTOS.equals(tv.tile.type)) continue;
            Uri u = photos.next();
            if (u == null) return;
            int px = Math.max(256, Math.min(720, tv.getWidth()));
            photoBg.execute(() -> {
                Bitmap b = PhotoSource.thumb(this, u, px);
                h.post(() -> tv.showPhoto(b, animate));
            });
        }
    }

    // ------------------------------------------------------------------ receivers

    private void registerReceivers() {
        timeRx = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { updateClocks(); }
        };
        IntentFilter tf = new IntentFilter();
        tf.addAction(Intent.ACTION_TIME_TICK);
        tf.addAction(Intent.ACTION_TIME_CHANGED);
        tf.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(timeRx, tf);

        pkgRx = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                resolveDefaults();
                reloadApps();
            }
        };
        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(pkgRx, pf);
    }

    private void registerObservers() {
        if (observersOn) return;
        observer = new ContentObserver(h) {
            @Override public void onChange(boolean self) { refreshLive(); }
        };
        boolean any = false;
        if (LiveData.has(this, Manifest.permission.READ_CALL_LOG)) {
            try { getContentResolver().registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer); any = true; }
            catch (Exception ignored) {}
        }
        if (LiveData.has(this, Manifest.permission.READ_SMS)) {
            try { getContentResolver().registerContentObserver(Uri.parse("content://sms"), true, observer); any = true; }
            catch (Exception ignored) {}
        }
        observersOn = any;
    }

    // ------------------------------------------------------------------ permissions

    private void requestPerms() {
        List<String> p = new ArrayList<>();
        p.add(Manifest.permission.READ_CALL_LOG);
        p.add(Manifest.permission.READ_CONTACTS);
        p.add(Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE);
        requestPermissions(p.toArray(new String[0]), REQ_PERMS);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == REQ_PHOTOS) {
            if (hasPhotoPerm()) {
                loadPhotos();
            } else {
                Toast.makeText(this, "Allow \"Photos and videos\" in Permissions", Toast.LENGTH_LONG).show();
                startSafely(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            }
            return;
        }
        if (code != REQ_PERMS) return;
        registerObservers();
        refreshLive();
        loadPhotos();
        requestHome();
    }

    private void requestHome() {
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager rm = getSystemService(RoleManager.class);
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                try {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_HOME);
                    return;
                } catch (Exception ignored) {}
            }
        }
    }

    @Override protected void onActivityResult(int code, int res, Intent data) {
        super.onActivityResult(code, res, data);
        // v1.1: no notification access (blocked by Play Protect for sideloaded apps)
    }

    public static boolean notifAccessOn(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(c.getPackageName());
    }

    private void askNotifAccess() {
        if (notifAccessOn(this) || Prefs.flag(this, "askedNotif")) return;
        Prefs.setFlag(this, "askedNotif", true);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("live tiles")
                .setMessage("To show WhatsApp messages and counts on your tiles, Metro needs notification access.\n\n"
                        + "On the next screen, turn on Metro Launcher.")
                .setPositiveButton("allow", (d, w) -> {
                    try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); }
                    catch (Exception ignored) {}
                })
                .setNegativeButton("not now", null)
                .show();
    }
}

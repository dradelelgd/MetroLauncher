package com.claude.metro;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.List;

/** The list of installed apps that can be opened. */
public final class AppRepo {
    private AppRepo() {}

    public static final class App {
        public String label, pkg, cls;
        public Drawable icon;
        public String key() { return pkg + "/" + cls; }
    }

    private static volatile List<App> apps = new ArrayList<>();

    public static List<App> all() { return apps; }

    public static List<App> load(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
        List<App> out = new ArrayList<>();
        for (ResolveInfo ri : list) {
            if (ri.activityInfo == null) continue;
            if (ri.activityInfo.packageName.equals(c.getPackageName())) continue;
            App a = new App();
            a.pkg = ri.activityInfo.packageName;
            a.cls = ri.activityInfo.name;
            CharSequence l = ri.loadLabel(pm);
            a.label = l == null ? a.pkg : l.toString().trim();
            try { a.icon = ri.loadIcon(pm); } catch (Exception ignored) {}
            out.add(a);
        }
        apps = out;
        return out;
    }

    public static App find(String pkg, String cls) {
        for (App a : apps) if (a.pkg.equals(pkg) && a.cls.equals(cls)) return a;
        return null;
    }

    public static App findByPkg(String pkg) {
        if (pkg == null) return null;
        for (App a : apps) if (a.pkg.equals(pkg)) return a;
        return null;
    }
}

package com.claude.metro;

import android.app.Notification;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.HashMap;
import java.util.Map;

/** Reads notifications (WhatsApp etc.) so tiles can show counts and the latest message. */
public class NotifService extends NotificationListenerService {

    public static final class Info {
        public int count;
        public String title, text;
        long time;
    }

    public static volatile Map<String, Info> info = new HashMap<>();
    public static volatile Runnable onChange;

    @Override public void onListenerConnected() { rebuild(); }
    @Override public void onNotificationPosted(StatusBarNotification sbn) { rebuild(); }
    @Override public void onNotificationRemoved(StatusBarNotification sbn) { rebuild(); }

    @Override public void onListenerDisconnected() {
        info = new HashMap<>();
        Runnable r = onChange;
        if (r != null) r.run();
    }

    private void rebuild() {
        Map<String, Info> m = new HashMap<>();
        try {
            StatusBarNotification[] arr = getActiveNotifications();
            if (arr != null) for (StatusBarNotification sbn : arr) {
                Notification n = sbn.getNotification();
                if (n == null || !sbn.isClearable()) continue;
                if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                Bundle ex = n.extras;
                int msgs = 1;
                if (ex != null) {
                    Parcelable[] list = ex.getParcelableArray(Notification.EXTRA_MESSAGES);
                    if (list != null && list.length > 0) msgs = list.length;
                }
                Info i = m.get(sbn.getPackageName());
                if (i == null) { i = new Info(); m.put(sbn.getPackageName(), i); }
                i.count += msgs;
                if (ex != null && sbn.getPostTime() >= i.time) {
                    i.time = sbn.getPostTime();
                    CharSequence t = ex.getCharSequence(Notification.EXTRA_TITLE);
                    CharSequence x = ex.getCharSequence(Notification.EXTRA_TEXT);
                    i.title = t == null ? null : t.toString();
                    i.text = x == null ? null : x.toString();
                }
            }
        } catch (Exception ignored) {}
        info = m;
        Runnable r = onChange;
        if (r != null) r.run();
    }
}

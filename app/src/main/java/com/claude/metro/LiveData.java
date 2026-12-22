package com.claude.metro;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.text.TextUtils;

/** Missed calls and unread text messages for the Phone and Messaging tiles. */
public final class LiveData {
    private LiveData() {}

    /** -1 means "no permission", so the tile falls back to notification counts. */
    public static volatile int missedCalls = -1;
    public static volatile String missedName;
    public static volatile int unreadSms = -1;
    public static volatile String smsFrom, smsBody;

    public static boolean has(Context c, String perm) {
        return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    public static void refresh(Context c) {
        ContentResolver cr = c.getContentResolver();
        if (has(c, Manifest.permission.READ_CALL_LOG)) {
            int n = 0; String name = null;
            try (Cursor cu = cr.query(CallLog.Calls.CONTENT_URI,
                    new String[]{CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER},
                    CallLog.Calls.TYPE + "=? AND " + CallLog.Calls.NEW + "=1",
                    new String[]{String.valueOf(CallLog.Calls.MISSED_TYPE)},
                    CallLog.Calls.DATE + " DESC")) {
                if (cu != null) {
                    n = cu.getCount();
                    if (cu.moveToFirst()) {
                        name = cu.getString(0);
                        if (TextUtils.isEmpty(name)) name = contactName(c, cu.getString(1));
                    }
                }
            } catch (Exception ignored) {}
            missedCalls = n; missedName = name;
        } else {
            missedCalls = -1;
        }

        if (has(c, Manifest.permission.READ_SMS)) {
            int n = 0; String from = null, body = null;
            try (Cursor cu = cr.query(Uri.parse("content://sms/inbox"),
                    new String[]{"address", "body"}, "read=0", null, "date DESC")) {
                if (cu != null) {
                    n = cu.getCount();
                    if (cu.moveToFirst()) {
                        from = contactName(c, cu.getString(0));
                        body = cu.getString(1);
                    }
                }
            } catch (Exception ignored) {}
            unreadSms = n; smsFrom = from; smsBody = body;
        } else {
            unreadSms = -1;
        }
    }

    static String contactName(Context c, String number) {
        if (TextUtils.isEmpty(number)) return null;
        if (!has(c, Manifest.permission.READ_CONTACTS)) return number;
        Uri u = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
        try (Cursor cu = c.getContentResolver().query(u,
                new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            if (cu != null && cu.moveToFirst()) {
                String n = cu.getString(0);
                if (!TextUtils.isEmpty(n)) return n;
            }
        } catch (Exception ignored) {}
        return number;
    }
}

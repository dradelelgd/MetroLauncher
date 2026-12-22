package com.claude.metro;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Size;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Recent pictures for the Photos live tile. */
public class PhotoSource {
    private final List<Uri> uris = new ArrayList<>();
    private int idx;

    public synchronized void load(Context c) {
        uris.clear();
        Uri base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        try (Cursor cu = c.getContentResolver().query(base,
                new String[]{MediaStore.Images.Media._ID}, null, null,
                MediaStore.Images.Media.DATE_ADDED + " DESC")) {
            int n = 0;
            while (cu != null && cu.moveToNext() && n < 60) {
                uris.add(ContentUris.withAppendedId(base, cu.getLong(0)));
                n++;
            }
        } catch (Exception ignored) {}
        Collections.shuffle(uris);
        idx = 0;
    }

    public synchronized boolean isEmpty() { return uris.isEmpty(); }

    public synchronized Uri next() {
        if (uris.isEmpty()) return null;
        Uri u = uris.get(idx % uris.size());
        idx++;
        return u;
    }

    @SuppressWarnings("deprecation")
    public static Bitmap thumb(Context c, Uri u, int px) {
        try {
            if (Build.VERSION.SDK_INT >= 29)
                return c.getContentResolver().loadThumbnail(u, new Size(px, px), null);
            return MediaStore.Images.Thumbnails.getThumbnail(c.getContentResolver(),
                    ContentUris.parseId(u), MediaStore.Images.Thumbnails.MINI_KIND, null);
        } catch (Exception e) {
            return null;
        }
    }
}

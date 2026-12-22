package com.claude.metro;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;

/** Turns app icons into Windows Phone style white glyphs when possible. */
public final class IconUtil {
    private IconUtil() {}

    public static Bitmap render(Drawable d, int px, boolean glyph) {
        if (px <= 0) px = 1;
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        if (d == null) return b;
        Canvas cv = new Canvas(b);
        try {
            Drawable src = d;
            if (d.getConstantState() != null) src = d.getConstantState().newDrawable().mutate();
            if (glyph && src instanceof AdaptiveIconDrawable) {
                AdaptiveIconDrawable a = (AdaptiveIconDrawable) src;
                Drawable layer = null;
                boolean tint = false;
                if (Build.VERSION.SDK_INT >= 33) {
                    layer = a.getMonochrome();
                    tint = layer != null;
                }
                if (layer == null) layer = a.getForeground();
                if (layer != null) {
                    layer = layer.mutate();
                    if (tint) layer.setTint(Color.WHITE);
                    int ext = px / 4;
                    layer.setBounds(-ext, -ext, px + ext, px + ext);
                    layer.draw(cv);
                    return b;
                }
            }
            src.setBounds(0, 0, px, px);
            src.draw(cv);
        } catch (Exception ignored) {}
        return b;
    }
}

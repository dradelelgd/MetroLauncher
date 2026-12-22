package com.claude.metro;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** A Windows Phone live tile: front face, optional back face that flips, tilt on press. */
public class TileView extends FrameLayout {

    public interface Host {
        int accent();
        Bitmap icon(Tile t, int px);
        String label(Tile t);
    }

    public final Tile tile;
    private final Host host;

    public float baseScale = 1f, baseAlpha = 1f;
    public boolean tiltEnabled = true;

    private FrameLayout front, back;
    // app tiles
    private ImageView icon;
    private TextView count, label, badge;
    // clock tile
    private TextView cTime, cDay, cDate;
    // photos tile
    private ImageView pA, pB;
    private TextView pLabel;
    private boolean aOnTop = true;
    private TextView pHint;
    private Bitmap lastPhoto;
    // back face
    private TextView bTitle, bText, bCount;

    private boolean showingBack, hasBack, flipping;
    private int curCount;
    private String curTitle, curText;

    public TileView(Context c, Tile t, Host h) {
        super(c);
        tile = t;
        host = h;
        setClickable(true);
        setLongClickable(true);
        setHapticFeedbackEnabled(true);
        setOutlineProvider(null);
        setCameraDistance(9000 * getResources().getDisplayMetrics().density);
        rebuild();
    }

    private int dp(float v) { return Theme.dp(getContext(), v); }

    private TextView text(float sp, Typeface tf) {
        TextView t = new TextView(getContext());
        t.setTextColor(Color.WHITE);
        t.setTextSize(sp);
        t.setTypeface(tf);
        t.setIncludeFontPadding(false);
        return t;
    }

    /** Builds the tile contents for its current type and size. */
    public void rebuild() {
        removeAllViews();
        animate().cancel();
        flipping = false;
        showingBack = false;
        icon = null; count = null; label = null; badge = null;
        cTime = null; cDay = null; cDate = null;
        pA = null; pB = null; pLabel = null;
        bTitle = null; bText = null; bCount = null;

        int accent = tile.color != 0 ? tile.color : host.accent();
        front = new FrameLayout(getContext());
        back = new FrameLayout(getContext());
        front.setBackgroundColor(accent);
        back.setBackgroundColor(accent);
        float cam = 9000 * getResources().getDisplayMetrics().density;
        front.setCameraDistance(cam);
        back.setCameraDistance(cam);
        addView(back, new LayoutParams(-1, -1));
        addView(front, new LayoutParams(-1, -1));
        back.setVisibility(INVISIBLE);

        switch (tile.type) {
            case Tile.CLOCK: buildClock(); break;
            case Tile.PHOTOS: buildPhotos(); break;
            default: buildApp(); buildBack(); break;
        }
        if (getWidth() > 0) applyMetrics(getWidth(), getHeight());
        setCount(curCount);
        setBack(curTitle, curText);
        if (cTime != null) updateClock();
    }

    // ------------------------------------------------------------------ builders

    private void buildApp() {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        icon = new ImageView(getContext());
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));
        count = text(30, Theme.LIGHT);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.leftMargin = dp(8);
        row.addView(count, clp);
        count.setVisibility(GONE);
        front.addView(row, new LayoutParams(-2, -2, Gravity.CENTER));

        if (tile.size != Tile.SMALL) {
            label = labelView(host.label(tile));
            front.addView(label, labelParams());
        } else {
            badge = text(11, Theme.SEMIBOLD);
            LayoutParams lp = new LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
            lp.setMargins(0, dp(4), dp(5), 0);
            front.addView(badge, lp);
            badge.setVisibility(GONE);
        }
    }

    private TextView labelView(String s) {
        TextView l = text(12.5f, Theme.REGULAR);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        l.setText(s);
        return l;
    }

    private LayoutParams labelParams() {
        LayoutParams lp = new LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.START);
        lp.setMargins(dp(8), 0, dp(8), dp(7));
        return lp;
    }

    private void buildBack() {
        if (tile.size == Tile.SMALL) return;
        LinearLayout col = new LinearLayout(getContext());
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(10), dp(9), dp(10), dp(26));
        bTitle = text(16, Theme.SEMIBOLD);
        bTitle.setSingleLine(true);
        bTitle.setEllipsize(TextUtils.TruncateAt.END);
        bText = text(14, Theme.REGULAR);
        bText.setEllipsize(TextUtils.TruncateAt.END);
        bText.setMaxLines(4);
        bText.setLineSpacing(dp(2), 1f);
        col.addView(bTitle, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(5);
        col.addView(bText, tlp);
        back.addView(col, new LayoutParams(-1, -1));

        back.addView(labelView(host.label(tile)), labelParams());
        bCount = text(12.5f, Theme.REGULAR);
        LayoutParams cp = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        cp.setMargins(0, 0, dp(8), dp(7));
        back.addView(bCount, cp);
    }

    private void buildClock() {
        cTime = text(40, Theme.LIGHT);
        cDay = text(15, Theme.REGULAR);
        cDate = text(15, Theme.REGULAR);
        if (tile.size == Tile.SMALL) {
            front.addView(cTime, new LayoutParams(-2, -2, Gravity.CENTER));
        } else if (tile.size == Tile.MEDIUM) {
            LayoutParams l1 = new LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
            l1.setMargins(dp(10), dp(10), 0, 0);
            front.addView(cDay, l1);
            front.addView(cTime, new LayoutParams(-2, -2, Gravity.CENTER));
            LayoutParams l3 = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
            l3.setMargins(dp(10), 0, 0, dp(9));
            front.addView(cDate, l3);
        } else {
            LayoutParams l1 = new LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | Gravity.START);
            l1.leftMargin = dp(14);
            front.addView(cTime, l1);
            LinearLayout side = new LinearLayout(getContext());
            side.setOrientation(LinearLayout.VERTICAL);
            side.setGravity(Gravity.END);
            side.addView(cDay);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
            dl.topMargin = dp(6);
            side.addView(cDate, dl);
            LayoutParams l2 = new LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | Gravity.END);
            l2.rightMargin = dp(14);
            front.addView(side, l2);
        }
    }

    private void buildPhotos() {
        pA = new ImageView(getContext());
        pB = new ImageView(getContext());
        pA.setScaleType(ImageView.ScaleType.CENTER_CROP);
        pB.setScaleType(ImageView.ScaleType.CENTER_CROP);
        front.addView(pA, new LayoutParams(-1, -1));
        front.addView(pB, new LayoutParams(-1, -1));
        pB.setVisibility(INVISIBLE);
        aOnTop = true;
        if (lastPhoto != null) pA.setImageBitmap(lastPhoto);
        pHint = text(13, Theme.REGULAR);
        pHint.setGravity(Gravity.CENTER);
        pHint.setText(tile.size == Tile.SMALL ? "tap" : "tap to show your photos");
        pHint.setVisibility(lastPhoto == null ? VISIBLE : GONE);
        LayoutParams hp = new LayoutParams(-2, -2, Gravity.CENTER);
        front.addView(pHint, hp);
        if (tile.size != Tile.SMALL) {
            pLabel = labelView(host.label(tile));
            pLabel.setShadowLayer(4, 0, 1, 0xAA000000);
            front.addView(pLabel, labelParams());
        }
    }

    // ------------------------------------------------------------------ sizing

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (w > 0 && h > 0) post(() -> applyMetrics(getWidth(), getHeight()));
    }

    private void applyMetrics(int w, int h) {
        if (w <= 0 || h <= 0) return;
        int m = Math.min(w, h);
        if (icon != null) {
            int px = tile.size == Tile.SMALL ? (int) (w * 0.5f) : (int) (m * 0.40f);
            ViewGroup.LayoutParams lp = icon.getLayoutParams();
            if (lp.width != px) {
                lp.width = px;
                lp.height = px;
                icon.setLayoutParams(lp);
            }
            icon.setImageBitmap(host.icon(tile, px));
            count.setTextSize(TypedValue.COMPLEX_UNIT_PX, m * 0.27f);
        }
        if (cTime != null) {
            float s = tile.size == Tile.SMALL ? w * 0.26f : tile.size == Tile.MEDIUM ? h * 0.30f : h * 0.38f;
            cTime.setTextSize(TypedValue.COMPLEX_UNIT_PX, s);
        }
    }

    // ------------------------------------------------------------------ live content

    public void setCount(int n) {
        curCount = n;
        String s = n <= 0 ? "" : n > 99 ? "99+" : String.valueOf(n);
        if (count != null) {
            count.setText(s);
            count.setVisibility(n > 0 && tile.size != Tile.SMALL ? VISIBLE : GONE);
        }
        if (badge != null) {
            badge.setText(s);
            badge.setVisibility(n > 0 ? VISIBLE : GONE);
        }
        if (bCount != null) bCount.setText(s);
    }

    public void setBack(String title, String text) {
        curTitle = title;
        curText = text;
        boolean has = bTitle != null && (!TextUtils.isEmpty(title) || !TextUtils.isEmpty(text));
        if (has) {
            bTitle.setText(title == null ? "" : title);
            bText.setText(text == null ? "" : text);
        }
        hasBack = has;
        if (!has && showingBack) {
            front.animate().cancel();
            back.animate().cancel();
            front.setRotationX(0);
            back.setRotationX(0);
            front.setVisibility(VISIBLE);
            back.setVisibility(INVISIBLE);
            showingBack = false;
            flipping = false;
        }
    }

    public boolean canFlip() { return hasBack && !showingBack && !flipping; }

    /** Flips to the back face, then flips back to the front a few seconds later. */
    public void flip() {
        if (!hasBack || flipping || getWidth() == 0) return;
        flipping = true;
        final View out = showingBack ? back : front;
        final View in = showingBack ? front : back;
        final boolean toBack = !showingBack;
        showingBack = toBack;
        out.animate().rotationX(90).setDuration(200).setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> {
                    out.setVisibility(INVISIBLE);
                    out.setRotationX(0);
                    in.setRotationX(-90);
                    in.setVisibility(VISIBLE);
                    in.animate().rotationX(0).setDuration(200).setInterpolator(new DecelerateInterpolator())
                            .withEndAction(() -> {
                                flipping = false;
                                if (toBack) postDelayed(() -> { if (showingBack) flip(); }, 4500);
                            }).start();
                }).start();
    }

    public void updateClock() {
        if (cTime == null) return;
        Date now = new Date();
        boolean is24 = DateFormat.is24HourFormat(getContext());
        cTime.setText(new SimpleDateFormat(is24 ? "HH:mm" : "h:mm", Locale.ENGLISH).format(now));
        cDay.setText(new SimpleDateFormat("EEEE", Locale.ENGLISH).format(now));
        cDate.setText(new SimpleDateFormat("MMMM d", Locale.ENGLISH).format(now));
    }

    /** New picture for the Photos tile; slides up over the old one. */
    public void showPhoto(Bitmap b, boolean animate) {
        if (pA == null || b == null) return;
        lastPhoto = b;
        if (pHint != null) pHint.setVisibility(GONE);
        final ImageView top = aOnTop ? pA : pB;
        final ImageView next = aOnTop ? pB : pA;
        aOnTop = !aOnTop;
        next.setImageBitmap(b);
        next.setVisibility(VISIBLE);
        next.bringToFront();
        if (pLabel != null) pLabel.bringToFront();
        if (!animate || getHeight() == 0) {
            next.setTranslationY(0);
            top.setVisibility(INVISIBLE);
            return;
        }
        next.setTranslationY(getHeight());
        next.animate().translationY(0).setDuration(650).setInterpolator(new DecelerateInterpolator(1.5f))
                .withEndAction(() -> top.setVisibility(INVISIBLE)).start();
    }

    // ------------------------------------------------------------------ tilt

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (tiltEnabled) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: press(e.getX(), e.getY()); break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: release(); break;
            }
        }
        return super.dispatchTouchEvent(e);
    }

    private void press(float x, float y) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        if (cx == 0) return;
        setPivotX(cx);
        setPivotY(cy);
        float max = tile.size == Tile.WIDE ? 5f : 8f;
        float rx = (cy - y) / cy * max;
        float ry = (x - cx) / cx * max;
        animate().rotationX(rx).rotationY(ry).scaleX(baseScale * 0.97f).scaleY(baseScale * 0.97f)
                .setStartDelay(0).setDuration(90).setInterpolator(new DecelerateInterpolator()).start();
    }

    public void release() {
        animate().rotationX(0).rotationY(0).scaleX(baseScale).scaleY(baseScale).alpha(baseAlpha)
                .setStartDelay(0).setDuration(140).setInterpolator(new DecelerateInterpolator()).start();
    }

    public boolean hasPhoto() { return lastPhoto != null; }

    public void resetPivot() {
        setPivotX(getWidth() / 2f);
        setPivotY(getHeight() / 2f);
    }
}

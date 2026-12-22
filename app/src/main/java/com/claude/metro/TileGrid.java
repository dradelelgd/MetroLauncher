package com.claude.metro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Start screen grid. Packs small / medium / wide tiles like Windows Phone,
 * and handles "edit mode": press and hold a tile, drag it, unpin it or resize it.
 */
public class TileGrid extends ViewGroup {

    public interface Listener {
        void onTileClick(TileView t);
        void onTilesChanged();
        void onTileResized(TileView t);
        void onTileColor(TileView t);
    }

    public Listener listener;
    public ScrollView scroller;

    private final List<TileView> order = new ArrayList<>();
    private final Map<TileView, int[]> cells = new HashMap<>();
    private int cols = 4, unit, rows;
    private final int gap, padH, padTop, padBottom;

    private boolean editMode, pendingDrag, dragging, tapEmpty, animateNext;
    private TileView selected, lastSwap;
    private int pressedBtn; // 0 none, 1 unpin, 2 resize
    private float rawX, rawY, downRawX, downRawY, grabX, grabY, dragLeft, dragTop;
    private final int slop;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint colorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public TileGrid(Context c) {
        super(c);
        gap = Theme.dp(c, 6);
        padH = Theme.dp(c, 10);
        padTop = Theme.dp(c, 26);
        padBottom = Theme.dp(c, 6);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setClipChildren(false);
        setWillNotDraw(false);
        fill.setColor(Color.WHITE);
        stroke.setColor(Color.BLACK);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Theme.dp(c, 2));
        stroke.setStrokeCap(Paint.Cap.ROUND);
    }

    private int dp(float v) { return Theme.dp(getContext(), v); }

    // ------------------------------------------------------------------ tiles

    public List<TileView> tiles() { return order; }

    public List<Tile> models() {
        List<Tile> l = new ArrayList<>();
        for (TileView t : order) l.add(t.tile);
        return l;
    }

    public void setColumns(int c) {
        cols = c;
        requestLayout();
    }

    public void setTiles(List<TileView> list) {
        exitEditMode();
        removeAllViews();
        order.clear();
        for (TileView t : list) addTileInternal(t);
        requestLayout();
    }

    public void addTile(TileView t) {
        addTileInternal(t);
        requestLayout();
    }

    private void addTileInternal(TileView t) {
        order.add(t);
        addView(t);
        t.setOnClickListener(v -> {
            if (!editMode && listener != null) listener.onTileClick(t);
        });
        t.setOnLongClickListener(v -> {
            enterEditMode(t);
            return true;
        });
    }

    // ------------------------------------------------------------------ layout

    private static boolean occ(List<boolean[]> g, int r, int c) {
        return r < g.size() && g.get(r)[c];
    }

    private void mark(List<boolean[]> g, int r, int c, int w, int h) {
        while (g.size() < r + h) g.add(new boolean[cols]);
        for (int y = r; y < r + h; y++) for (int x = c; x < c + w; x++) g.get(y)[x] = true;
    }

    private boolean free(List<boolean[]> g, int r, int c, int w, int h) {
        if (c + w > cols) return false;
        for (int y = r; y < r + h; y++) for (int x = c; x < c + w; x++) if (occ(g, y, x)) return false;
        return true;
    }

    private int[] findFree(List<boolean[]> g, int w, int h) {
        for (int r = 0; ; r += 2)
            for (int c = 0; c + w <= cols; c += 2)
                if (free(g, r, c, w, h)) return new int[]{c, r};
    }

    /** Windows Phone packing: small tiles fill 2x2 blocks, medium/wide snap to the 2-unit grid. */
    private void place() {
        cells.clear();
        List<boolean[]> g = new ArrayList<>();
        int sbR = -1, sbC = -1;
        for (TileView t : order) {
            int s = t.tile.size;
            if (s == Tile.SMALL) {
                int[] spot = null;
                if (sbR >= 0) {
                    outer:
                    for (int dr = 0; dr < 2; dr++)
                        for (int dc = 0; dc < 2; dc++)
                            if (!occ(g, sbR + dr, sbC + dc)) { spot = new int[]{sbC + dc, sbR + dr}; break outer; }
                }
                if (spot == null) {
                    int[] b = findFree(g, 2, 2);
                    sbR = b[1]; sbC = b[0];
                    spot = b;
                }
                mark(g, spot[1], spot[0], 1, 1);
                cells.put(t, spot);
            } else {
                int w = s == Tile.MEDIUM ? 2 : Math.min(4, cols);
                int[] p = findFree(g, w, 2);
                mark(g, p[1], p[0], w, 2);
                cells.put(t, p);
            }
        }
        rows = g.size();
    }

    private int span(int units) { return units * unit + (units - 1) * gap; }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        unit = Math.max(1, (w - 2 * padH - (cols - 1) * gap) / cols);
        place();
        for (TileView t : order) {
            int sw = t.tile.size == Tile.WIDE ? Math.min(4, cols) : t.tile.spanW();
            t.measure(MeasureSpec.makeMeasureSpec(span(sw), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(span(t.tile.spanH()), MeasureSpec.EXACTLY));
        }
        int h = padTop + (rows > 0 ? span(rows) : 0) + padBottom;
        setMeasuredDimension(w, h);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        boolean anim = animateNext;
        animateNext = false;
        for (TileView v : order) {
            int[] c = cells.get(v);
            if (c == null) continue;
            int left = padH + c[0] * (unit + gap);
            int top = padTop + c[1] * (unit + gap);
            boolean had = v.getWidth() > 0;
            float oldX = v.getLeft() + v.getTranslationX(), oldY = v.getTop() + v.getTranslationY();
            v.layout(left, top, left + v.getMeasuredWidth(), top + v.getMeasuredHeight());
            if (v == selected && dragging) {
                v.setTranslationX(dragLeft - left);
                v.setTranslationY(dragTop - top);
            } else if (anim && had && (oldX != left || oldY != top)) {
                v.setTranslationX(oldX - left);
                v.setTranslationY(oldY - top);
                v.animate().translationX(0).translationY(0).setDuration(220)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
        }
    }

    // ------------------------------------------------------------------ edit mode

    public boolean isEditMode() { return editMode; }

    private void enterEditMode(TileView t) {
        editMode = true;
        tapEmpty = false;
        pressedBtn = 0;
        select(t);
        pendingDrag = true;
        float[] g = toGrid(downRawX, downRawY);
        grabX = g[0] - t.getLeft();
        grabY = g[1] - t.getTop();
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
    }

    private void select(TileView t) {
        selected = t;
        for (TileView v : order) {
            boolean sel = !editMode || v == selected;
            v.tiltEnabled = !editMode;
            v.baseScale = sel ? 1f : 0.9f;
            v.baseAlpha = sel ? 1f : 0.65f;
            v.resetPivot();
            v.animate().rotationX(0).rotationY(0).scaleX(v.baseScale).scaleY(v.baseScale)
                    .alpha(v.baseAlpha).setStartDelay(0).setDuration(160)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
        invalidate();
    }

    public void exitEditMode() {
        if (!editMode) return;
        if (dragging) endDrag();
        editMode = false;
        pendingDrag = false;
        selected = null;
        select(null);
        invalidate();
    }

    private float[] toGrid(float rx, float ry) {
        int[] loc = new int[2];
        getLocationOnScreen(loc);
        return new float[]{rx - loc[0], ry - loc[1]};
    }

    private TileView hitTile(float x, float y, TileView exclude) {
        for (TileView t : order) {
            if (t == exclude) continue;
            if (x >= t.getLeft() && x < t.getRight() && y >= t.getTop() && y < t.getBottom()) return t;
        }
        return null;
    }

    private float[] btnCenter(int which) {
        TileView s = selected;
        if (which == 3)
            return new float[]{s.getLeft() + s.getTranslationX() + dp(4), s.getBottom() + s.getTranslationY() - dp(4)};
        float r = s.getRight() + s.getTranslationX() - dp(4);
        float y = which == 1 ? s.getTop() + s.getTranslationY() + dp(4) : s.getBottom() + s.getTranslationY() - dp(4);
        return new float[]{r, y};
    }

    private int hitButton(float x, float y) {
        if (!editMode || selected == null || dragging) return 0;
        float rad = dp(24);
        for (int b = 1; b <= 3; b++) {
            float[] c = btnCenter(b);
            float dx = x - c[0], dy = y - c[1];
            if (dx * dx + dy * dy <= rad * rad) return b;
        }
        return 0;
    }

    @Override protected void dispatchDraw(Canvas cv) {
        super.dispatchDraw(cv);
        if (!editMode || selected == null || dragging) return;
        float r = dp(15);
        // unpin button (X)
        float[] a = btnCenter(1);
        cv.drawCircle(a[0], a[1], r, fill);
        float k = dp(5);
        cv.drawLine(a[0] - k, a[1] - k, a[0] + k, a[1] + k, stroke);
        cv.drawLine(a[0] - k, a[1] + k, a[0] + k, a[1] - k, stroke);
        // resize button (diagonal arrow)
        float[] b = btnCenter(2);
        cv.drawCircle(b[0], b[1], r, fill);
        float q = dp(6), h = dp(3.5f);
        cv.drawLine(b[0] - q, b[1] - q, b[0] + q, b[1] + q, stroke);
        cv.drawLine(b[0] - q, b[1] - q, b[0] - q + h, b[1] - q, stroke);
        cv.drawLine(b[0] - q, b[1] - q, b[0] - q, b[1] - q + h, stroke);
        cv.drawLine(b[0] + q, b[1] + q, b[0] + q - h, b[1] + q, stroke);
        cv.drawLine(b[0] + q, b[1] + q, b[0] + q, b[1] + q - h, stroke);
        // color button (4 little squares)
        float[] c = btnCenter(3);
        cv.drawCircle(c[0], c[1], r, fill);
        float sq = dp(4.5f), g = dp(1);
        int[] cols = {0xFFE51400, 0xFF1BA1E2, 0xFF60A917, 0xFFF0A30A};
        for (int i = 0; i < 4; i++) {
            float x0 = c[0] + (i % 2 == 0 ? -sq - g : g);
            float y0 = c[1] + (i < 2 ? -sq - g : g);
            colorPaint.setColor(cols[i]);
            cv.drawRect(x0, y0, x0 + sq, y0 + sq, colorPaint);
        }
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downRawX = rawX = e.getRawX();
            downRawY = rawY = e.getRawY();
        }
        return editMode;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!editMode) return false;
        rawX = e.getRawX();
        rawY = e.getRawY();
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                downRawX = rawX;
                downRawY = rawY;
                pendingDrag = false;
                tapEmpty = false;
                pressedBtn = hitButton(x, y);
                if (pressedBtn == 0) {
                    TileView t = hitTile(x, y, null);
                    if (t == null) {
                        tapEmpty = true;
                    } else {
                        if (t != selected) select(t);
                        pendingDrag = true;
                        grabX = x - t.getLeft();
                        grabY = y - t.getTop();
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (pendingDrag && !dragging && selected != null
                        && Math.hypot(rawX - downRawX, rawY - downRawY) > slop) startDrag();
                if (dragging) updateDrag();
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (dragging) {
                    endDrag();
                } else if (pressedBtn != 0 && hitButton(x, y) == pressedBtn) {
                    if (pressedBtn == 1) unpinSelected();
                    else if (pressedBtn == 2) resizeSelected();
                    else if (listener != null && selected != null) listener.onTileColor(selected);
                } else if (tapEmpty) {
                    exitEditMode();
                }
                pendingDrag = false;
                pressedBtn = 0;
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                if (dragging) endDrag();
                pendingDrag = false;
                return true;
        }
        return true;
    }

    private void startDrag() {
        dragging = true;
        lastSwap = null;
        selected.setZ(20);
        selected.animate().scaleX(1.06f).scaleY(1.06f).setDuration(120).start();
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        invalidate();
        postOnAnimation(autoScroll);
    }

    private void updateDrag() {
        if (selected == null) return;
        float[] g = toGrid(rawX, rawY);
        dragLeft = g[0] - grabX;
        dragTop = g[1] - grabY;
        selected.setTranslationX(dragLeft - selected.getLeft());
        selected.setTranslationY(dragTop - selected.getTop());
        TileView target = hitTile(g[0], g[1], selected);
        if (target != null && target != lastSwap) {
            int to = order.indexOf(target);
            order.remove(selected);
            order.add(to, selected);
            lastSwap = target;
            animateNext = true;
            requestLayout();
        } else if (target == null) {
            lastSwap = null;
        }
    }

    private void endDrag() {
        dragging = false;
        removeCallbacks(autoScroll);
        TileView s = selected;
        if (s != null) {
            s.setZ(0);
            s.animate().translationX(0).translationY(0).scaleX(1f).scaleY(1f).setDuration(180)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
        invalidate();
        if (listener != null) listener.onTilesChanged();
    }

    private final Runnable autoScroll = new Runnable() {
        @Override public void run() {
            if (!dragging || scroller == null) return;
            int[] l = new int[2];
            scroller.getLocationOnScreen(l);
            float y = rawY - l[1];
            int edge = dp(80), d = 0;
            if (y < edge) d = -dp(9);
            else if (y > scroller.getHeight() - edge) d = dp(9);
            if (d != 0) {
                int before = scroller.getScrollY();
                scroller.scrollBy(0, d);
                if (scroller.getScrollY() != before) updateDrag();
            }
            postOnAnimation(this);
        }
    };

    private void unpinSelected() {
        TileView s = selected;
        if (s == null) return;
        s.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        order.remove(s);
        removeView(s);
        selected = null;
        select(null);
        animateNext = true;
        requestLayout();
        if (listener != null) listener.onTilesChanged();
    }

    private void resizeSelected() {
        TileView s = selected;
        if (s == null) return;
        int next;
        switch (s.tile.size) {
            case Tile.MEDIUM: next = Tile.SMALL; break;
            case Tile.SMALL: next = Tile.WIDE; break;
            default: next = Tile.MEDIUM; break;
        }
        s.tile.size = next;
        s.rebuild();
        s.baseScale = 1f;
        s.baseAlpha = 1f;
        s.tiltEnabled = false;
        animateNext = true;
        requestLayout();
        invalidate();
        if (listener != null) {
            listener.onTileResized(s);
            listener.onTilesChanged();
        }
    }

    /** Helper for the caller: is a view within the visible part of the scroller? */
    public boolean isVisibleInScroller(View v) {
        if (scroller == null) return true;
        int sy = scroller.getScrollY(), h = scroller.getHeight();
        return v.getBottom() >= sy && v.getTop() <= sy + h;
    }
}

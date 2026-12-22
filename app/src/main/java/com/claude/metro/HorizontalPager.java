package com.claude.metro;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;

/** Two full-screen pages side by side: Start and the app list. */
public class HorizontalPager extends ViewGroup {
    public interface Listener { void onPage(int page); }

    public Listener listener;
    private int page;
    private float downX, downY, lastX;
    private boolean dragging;
    private VelocityTracker vt;
    private final int slop, minFling;
    private ValueAnimator anim;

    public HorizontalPager(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        minFling = Theme.dp(c, 350);
    }

    public int getPage() { return page; }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        for (int i = 0; i < getChildCount(); i++)
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        setMeasuredDimension(w, h);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l, h = b - t;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).layout(i * w, 0, (i + 1) * w, h);
        if (!dragging && (anim == null || !anim.isRunning())) scrollTo(page * w, 0);
    }

    private void track(MotionEvent e) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(e);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        track(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getX(); downY = e.getY();
                dragging = false;
                if (anim != null && anim.isRunning()) { anim.cancel(); dragging = true; return true; }
                return false;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getX() - downX, dy = e.getY() - downY;
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                    dragging = true; lastX = e.getX();
                    return true;
                }
                return false;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!dragging) recycle();
                return false;
        }
        return dragging;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        track(e);
        int w = getWidth();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getX(); downY = e.getY();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(e.getX() - downX) > slop) { dragging = true; lastX = e.getX(); }
                if (dragging) {
                    int max = (getChildCount() - 1) * w;
                    int nx = (int) Math.max(0, Math.min(max, getScrollX() + (lastX - e.getX())));
                    scrollTo(nx, 0);
                    lastX = e.getX();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging && w > 0) {
                    vt.computeCurrentVelocity(1000);
                    float v = vt.getXVelocity();
                    int target;
                    if (v < -minFling) target = page + 1;
                    else if (v > minFling) target = page - 1;
                    else target = Math.round(getScrollX() / (float) w);
                    setPage(target, true);
                }
                dragging = false;
                recycle();
                return true;
        }
        return true;
    }

    private void recycle() { if (vt != null) { vt.recycle(); vt = null; } }

    public void setPage(int p, boolean animate) {
        p = Math.max(0, Math.min(getChildCount() - 1, p));
        int old = page;
        page = p;
        int target = p * getWidth();
        if (anim != null) anim.cancel();
        if (!animate || getWidth() == 0) {
            scrollTo(target, 0);
        } else {
            anim = ValueAnimator.ofInt(getScrollX(), target);
            anim.setDuration(260);
            anim.setInterpolator(new DecelerateInterpolator(1.6f));
            anim.addUpdateListener(a -> scrollTo((int) a.getAnimatedValue(), 0));
            anim.start();
        }
        if (old != p && listener != null) listener.onPage(p);
    }

    public View page(int i) { return getChildAt(i); }
}

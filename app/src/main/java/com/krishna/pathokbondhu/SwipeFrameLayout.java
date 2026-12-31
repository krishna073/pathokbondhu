package com.krishna.pathokbondhu;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/**
 * Page area (PDF/CBZ): swipe, tap-side page turn, and 2-second hold
 * for copy (v1.8). Observes touches in dispatchTouchEvent and always
 * passes them on, so nothing else about the page view changes.
 * A hold shorter than Swipe.COPY_HOLD_MS does nothing at all;
 * moving the finger cancels the hold. A fired hold suppresses the
 * tap/swipe that the release would otherwise cause. A touch that
 * stops auto page-turn (v1.12) is likewise swallowed whole: no
 * tap turn, no swipe turn, no copy hold from that same touch.
 */
public class SwipeFrameLayout extends FrameLayout {
    public interface TapListener { void onTap(int direction); }
    public interface HoldListener { void onHold(); }
    /** @return true if this touch stopped auto page-turn (swallow it). */
    public interface TouchDownListener { boolean onTouchDown(); }

    private Swipe.Listener listener;
    private TapListener tapListener;
    private HoldListener holdListener;
    private TouchDownListener touchDownListener;
    private float thresholdPx = 120f;
    private final float slopPx;
    private float downX, downY;
    private long downTime;
    private boolean tracking;
    private boolean holdFired;
    private boolean gestureSuppressed; // touch stopped auto page-turn
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable holdRunnable = () -> {
        if (!tracking) return;
        holdFired = true;
        if (holdListener != null) holdListener.onHold();
    };

    public SwipeFrameLayout(Context ctx) {
        super(ctx);
        slopPx = ViewConfiguration.get(ctx).getScaledTouchSlop();
        setClickable(true);      // keep receiving the whole gesture
        setLongClickable(false); // no system ~0.5s long-press (v1.8)
    }

    public void setSwipeListener(Swipe.Listener l, float thresholdPx) {
        this.listener = l;
        this.thresholdPx = thresholdPx;
    }

    public void setTapListener(TapListener l) { this.tapListener = l; }
    public void setHoldListener(HoldListener l) { this.holdListener = l; }
    public void setTouchDownListener(TouchDownListener l) {
        this.touchDownListener = l;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                gestureSuppressed = touchDownListener != null
                        && touchDownListener.onTouchDown();
                downX = ev.getX(); downY = ev.getY();
                downTime = ev.getEventTime(); tracking = true; holdFired = false;
                handler.removeCallbacks(holdRunnable);
                if (!gestureSuppressed)
                    handler.postDelayed(holdRunnable, Swipe.COPY_HOLD_MS);
                break;
            case MotionEvent.ACTION_MOVE:
                if (tracking && (Math.abs(ev.getX() - downX) > slopPx
                        || Math.abs(ev.getY() - downY) > slopPx)) {
                    handler.removeCallbacks(holdRunnable); // movement cancels copy
                }
                break;
            case MotionEvent.ACTION_UP:
                handler.removeCallbacks(holdRunnable);
                if (tracking && !holdFired && !gestureSuppressed) {
                    float dx = ev.getX() - downX, dy = ev.getY() - downY;
                    long dur = ev.getEventTime() - downTime;
                    int dir = Swipe.decide(dx, dy, dur, thresholdPx);
                    if (dir != 0) {
                        if (listener != null) listener.onSwipe(dir);
                    } else if (tapListener != null) {
                        int tap = Swipe.decideTap(downX, getWidth(), dx, dy, dur, slopPx);
                        if (tap != 0) tapListener.onTap(tap);
                    }
                }
                tracking = false;
                break;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                handler.removeCallbacks(holdRunnable);
                tracking = false;
                break;
            default:
                break;
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override protected void onDetachedFromWindow() {
        handler.removeCallbacks(holdRunnable);
        super.onDetachedFromWindow();
    }
}

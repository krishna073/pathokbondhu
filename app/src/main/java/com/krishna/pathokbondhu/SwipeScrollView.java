package com.krishna.pathokbondhu;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ScrollView;

/**
 * Text reader scroll view: swipe, tap-side page turn, and 2-second
 * hold for copy selection (v1.8).
 *
 * The finger-down is held back from the text view at first:
 *  - quick release in a side zone = tap page turn, middle = nothing;
 *  - movement past touch slop = hand the gesture over (scroll/swipe);
 *  - still holding after ~1.5s = hand it over, so the system's own
 *    long-press selection starts at about 2s total. A shorter press
 *    never reaches the text view, so no selection popup annoys.
 * Once handed over, every event passes through untouched, so
 * scrolling and selection drag-extend work exactly as before.
 */
public class SwipeScrollView extends ScrollView {
    public interface TapListener { void onTap(int direction); }
    /** @return true if this touch stopped auto-scroll (tap must not turn). */
    public interface TouchDownListener { boolean onTouchDown(); }

    private Swipe.Listener listener;
    private TapListener tapListener;
    private TouchDownListener touchDownListener;
    private float thresholdPx = 140f;
    private final float slopPx;
    private final long forwardDelayMs;
    private float downX, downY;
    private long downTime;
    private boolean tracking;
    private boolean forwarded;     // child/scroll has the gesture
    private boolean holdForwarded; // handed over by the 2s-copy timer
    private boolean tapSuppressed; // touch stopped auto-scroll
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable forwardRunnable = () -> {
        if (!tracking || forwarded) return;
        holdForwarded = true;
        forwardDown(SystemClock.uptimeMillis());
    };

    public SwipeScrollView(Context ctx) {
        super(ctx);
        ViewConfiguration vc = ViewConfiguration.get(ctx);
        slopPx = vc.getScaledTouchSlop();
        forwardDelayMs = Swipe.selectionForwardDelayMs(
                ViewConfiguration.getLongPressTimeout());
    }

    public void setSwipeListener(Swipe.Listener l, float thresholdPx) {
        this.listener = l;
        this.thresholdPx = thresholdPx;
    }

    public void setTapListener(TapListener l) { this.tapListener = l; }
    public void setTouchDownListener(TouchDownListener l) { this.touchDownListener = l; }

    /** Hand the buffered finger-down to the child/scroll machinery. */
    private void forwardDown(long eventTime) {
        forwarded = true;
        MotionEvent down = MotionEvent.obtain(eventTime, eventTime,
                MotionEvent.ACTION_DOWN, downX, downY, 0);
        super.dispatchTouchEvent(down);
        down.recycle();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                tapSuppressed = touchDownListener != null
                        && touchDownListener.onTouchDown();
                downX = ev.getX(); downY = ev.getY();
                downTime = ev.getEventTime();
                tracking = true; forwarded = false; holdForwarded = false;
                handler.removeCallbacks(forwardRunnable);
                handler.postDelayed(forwardRunnable, forwardDelayMs);
                return true; // hold back until tap / move / 2s-copy decides
            }
            case MotionEvent.ACTION_MOVE: {
                if (tracking && !forwarded) {
                    if (Math.abs(ev.getX() - downX) <= slopPx
                            && Math.abs(ev.getY() - downY) <= slopPx) {
                        return true; // still a possible tap/hold; swallow jitter
                    }
                    handler.removeCallbacks(forwardRunnable);
                    forwardDown(ev.getEventTime());
                }
                return super.dispatchTouchEvent(ev);
            }
            case MotionEvent.ACTION_UP: {
                handler.removeCallbacks(forwardRunnable);
                boolean wasTracking = tracking;
                tracking = false;
                if (wasTracking && !forwarded) {
                    // Never reached the text view: swipe or tap only.
                    float dx = ev.getX() - downX, dy = ev.getY() - downY;
                    long dur = ev.getEventTime() - downTime;
                    int dir = Swipe.decide(dx, dy, dur, thresholdPx);
                    if (dir != 0) {
                        if (listener != null) listener.onSwipe(dir);
                    } else if (!tapSuppressed && tapListener != null) {
                        int tap = Swipe.decideTap(downX, getWidth(), dx, dy, dur, slopPx);
                        if (tap != 0) tapListener.onTap(tap);
                    }
                    return true;
                }
                boolean result = super.dispatchTouchEvent(ev);
                if (wasTracking && !holdForwarded && listener != null) {
                    int dir = Swipe.decide(ev.getX() - downX, ev.getY() - downY,
                            ev.getEventTime() - downTime, thresholdPx);
                    if (dir != 0) listener.onSwipe(dir);
                }
                return result;
            }
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN: {
                handler.removeCallbacks(forwardRunnable);
                boolean wasTracking = tracking;
                tracking = false;
                if (wasTracking && !forwarded) {
                    forwardDown(ev.getEventTime());
                }
                return super.dispatchTouchEvent(ev);
            }
            default:
                return super.dispatchTouchEvent(ev);
        }
    }

    @Override protected void onDetachedFromWindow() {
        handler.removeCallbacks(forwardRunnable);
        super.onDetachedFromWindow();
    }
}

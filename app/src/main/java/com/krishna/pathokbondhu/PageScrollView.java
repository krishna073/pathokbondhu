package com.krishna.pathokbondhu;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ScrollView;

/**
 * Scroll-mode page area (v1.14, PDF/CBZ): pages stacked vertically,
 * finger scroll up/down is the only paging gesture — no tap-side
 * zones, no horizontal swipe turn. A still 2-second hold asks for
 * copy of the page under the finger (same hold as page mode);
 * moving the finger cancels the hold and scrolls as usual.
 * Observes touches in dispatchTouchEvent and always passes them
 * on, so ScrollView scrolling/flinging is untouched.
 */
public class PageScrollView extends ScrollView {
    /** Hold fired at view coordinates (x, y); y + scrollY = content Y. */
    public interface HoldListener { void onHold(float x, float y); }
    public interface TouchDownListener { void onTouchDown(); }

    private HoldListener holdListener;
    private TouchDownListener touchDownListener;
    private final float slopPx;
    private float downX, downY;
    private boolean tracking;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable holdRunnable = () -> {
        if (!tracking) return;
        if (holdListener != null) holdListener.onHold(downX, downY);
    };

    public PageScrollView(Context ctx) {
        super(ctx);
        slopPx = ViewConfiguration.get(ctx).getScaledTouchSlop();
        setLongClickable(false); // no system ~0.5s long-press (v1.8 rule)
        setVerticalScrollBarEnabled(false);
    }

    public void setHoldListener(HoldListener l) { this.holdListener = l; }
    public void setTouchDownListener(TouchDownListener l) {
        this.touchDownListener = l;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (touchDownListener != null) touchDownListener.onTouchDown();
                downX = ev.getX(); downY = ev.getY();
                tracking = true;
                handler.removeCallbacks(holdRunnable);
                handler.postDelayed(holdRunnable, Swipe.COPY_HOLD_MS);
                break;
            case MotionEvent.ACTION_MOVE:
                if (tracking && (Math.abs(ev.getX() - downX) > slopPx
                        || Math.abs(ev.getY() - downY) > slopPx)) {
                    handler.removeCallbacks(holdRunnable); // scrolling cancels copy
                }
                break;
            case MotionEvent.ACTION_UP:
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

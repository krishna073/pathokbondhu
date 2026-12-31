package com.krishna.pathokbondhu;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.ScrollView;

/**
 * Text reader scroll view that also reports horizontal swipes.
 * Observes touches in dispatchTouchEvent and always passes them on,
 * so vertical scrolling and text selection keep working as before.
 * Only a quick, clearly horizontal gesture counts (see Swipe.decide),
 * so a long-press selection drag never turns the page.
 */
public class SwipeScrollView extends ScrollView {
    private Swipe.Listener listener;
    private Runnable touchDownListener;
    private float thresholdPx = 140f;
    private float downX, downY;
    private long downTime;
    private boolean tracking;

    public SwipeScrollView(Context ctx) { super(ctx); }

    public void setSwipeListener(Swipe.Listener l, float thresholdPx) {
        this.listener = l;
        this.thresholdPx = thresholdPx;
    }

    /** Called on every finger-down (v1.4: pauses auto-scroll, marks activity). */
    public void setTouchDownListener(Runnable r) { this.touchDownListener = r; }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (touchDownListener != null) touchDownListener.run();
                downX = ev.getX(); downY = ev.getY();
                downTime = ev.getEventTime(); tracking = true;
                break;
            case MotionEvent.ACTION_UP:
                if (tracking && listener != null) {
                    int dir = Swipe.decide(ev.getX() - downX, ev.getY() - downY,
                            ev.getEventTime() - downTime, thresholdPx);
                    if (dir != 0) listener.onSwipe(dir);
                }
                tracking = false;
                break;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                tracking = false;
                break;
            default:
                break;
        }
        return super.dispatchTouchEvent(ev);
    }
}

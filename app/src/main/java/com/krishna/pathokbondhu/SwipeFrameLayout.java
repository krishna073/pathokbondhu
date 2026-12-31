package com.krishna.pathokbondhu;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.FrameLayout;

/**
 * Page area (PDF/CBZ) that reports horizontal swipes.
 * Observes touches in dispatchTouchEvent and always passes them on,
 * so nothing else about the page view changes.
 */
public class SwipeFrameLayout extends FrameLayout {
    private Swipe.Listener listener;
    private float thresholdPx = 120f;
    private float downX, downY;
    private long downTime;
    private boolean tracking;

    public SwipeFrameLayout(Context ctx) { super(ctx); }

    public void setSwipeListener(Swipe.Listener l, float thresholdPx) {
        this.listener = l;
        this.thresholdPx = thresholdPx;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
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

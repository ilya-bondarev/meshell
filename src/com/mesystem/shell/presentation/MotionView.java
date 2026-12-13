package com.mesystem.shell;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** One clock per illustration. A still view starts at its final frame; only a pending job may loop. */
abstract class MotionView extends View {
    private final int duration;
    private final boolean loop;
    private boolean pending;
    private ValueAnimator animator;
    protected float phase=1;

    MotionView(Context c,int duration,boolean animate,boolean loop) {
        super(c); this.duration=duration; pending=animate; this.loop=loop;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void frame(float value) { phase=value; invalidate(); }
    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if(!visible) { stop(); return; }
        if(!pending || animator!=null) return;
        pending=loop;
        if(!Ui.motion()) return;
        animator=ValueAnimator.ofFloat(0,1); animator.setInterpolator(new LinearInterpolator()); animator.setDuration(duration);
        if(loop) animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.addUpdateListener(a -> frame(a.getAnimatedFraction()));
        animator.start();
    }
    private void stop() {
        if(animator!=null) { animator.cancel(); animator=null; frame(1); }
    }
    @Override protected void onDetachedFromWindow() { stop(); super.onDetachedFromWindow(); }
}

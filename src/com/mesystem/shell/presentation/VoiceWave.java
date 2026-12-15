package com.mesystem.shell;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** Nine round equalizer bars; no bitmaps, allocations in draw or idle animation clock. */
final class VoiceWave extends View {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] heights=new float[9];
    private boolean speaking,listening;
    private float amplitude;
    private int countdown;
    private long start;
    VoiceWave(Context c) { super(c); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    void state(boolean input,boolean output,int color,int previewMs) {
        countdown=previewMs; start=SystemClock.uptimeMillis();
        listening=input; speaking=output; amplitude=0;
        ink.setColor(color); java.util.Arrays.fill(heights,0); invalidate();
    }
    void level(float value) { amplitude=Math.max(value,amplitude*.6f); }
    @Override protected void onDraw(Canvas c) {
        boolean animate=(listening || speaking || countdown>0) && isShown() && Ui.motion();
        float h=getHeight()/2f,step=getWidth()/10f,r=step*.31f;
        if(animate && countdown>0) {
            long elapsed=SystemClock.uptimeMillis()-start;
            float right=getWidth()*Math.max(0,1f-(float)elapsed/countdown);
            ink.setAlpha(55); c.drawRoundRect(0,h-r,getWidth(),h+r,r,r,ink);
            ink.setAlpha(255); c.drawRoundRect(0,h-r,right,h+r,r,r,ink);
            if(elapsed<countdown) postInvalidateDelayed(50);
            return;
        }
        double t=animate?SystemClock.uptimeMillis()*.007:0;
        for(int i=0;i<heights.length;i++) {
            float center=1-Math.abs(4-i)*.16f;
            float pulse=(float)(.55+.45*Math.sin(t+i*1.25));
            float target=animate?center*(speaking?.3f+.55f*pulse:.08f+pulse*(.10f+amplitude*.8f)):center*(i%2==0?.72f:.33f);
            heights[i]=animate?heights[i]+(target-heights[i])*.48f:target;
            float x=(i+1)*step,dy=r+(h-r)*heights[i];
            c.drawRoundRect(x-r,h-dy,x+r,h+dy,r,r,ink);
        }
        if(animate) { amplitude*=.86f; postInvalidateDelayed(50); }
    }
}

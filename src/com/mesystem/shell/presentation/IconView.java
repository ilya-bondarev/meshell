package com.mesystem.shell;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.PixelFormat;
import android.graphics.ColorFilter;
import android.widget.TextView;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

final class IconView extends View {
    static final int HOME=1,CHAT=2,TERMINAL=3,GRID=4,SETTINGS=5,PLUS=6,CLIP=7,MIC=8,SEND=9,STOP=10,
        COPY=11,HISTORY=12,BACK=13,REFRESH=14,PLAY=15,POWER=16,UP=17,DOWN=18,LEFT=19,RIGHT=20,
        SAVE=21,TRASH=22,WIFI=23,CPU=24,SENSOR=25,CHART=26,BLUETOOTH=27,NOTES=28,PHONE=29,TV=30,MORE=31,
        FOX=32,SEARCH=33,KEY=34,CHEVRON=35,BRANCH=36,STAR=37,STAR_FULL=38,DOWNLOAD=39,SHIELD=40,FOLDER=41,STORE=42,
        PERSON=43,PACKAGE=44,IMAGE=45,BATTERY=46,SUN=47,SCREEN=48,COMPOSE=49,TUNE=50,LANGUAGE=51,ARCHIVE=52,CHECK=53,PALETTE=54,ROBOT=55,NONE=56,BELL=57,ORBIT=58,
        DIE=59,COIN=60,POLY=61,MOON=62,THERMOMETER=63,RECORD=64,CLOUD=65,CLEAR=66,CALL=67,HANG_UP=68,PAUSE=69,MUTED=70,LOCK=71,UNLOCK=72;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private int icon,color=Ui.INK;
    private int size=22;
    IconView(Context context,int icon,String description,OnClickListener action) {
        super(context); this.icon=icon; setContentDescription(description);
        setMinimumWidth(Ui.dp(context,44)); setMinimumHeight(Ui.dp(context,44));
        if(action!=null) {
            setOnClickListener(action); setFocusable(true);
            int inset=Ui.dp(context,5);
            setBackground(new InsetDrawable(Ui.ripple(context,Ui.shape(context,0,18,0),18),inset));
        }
    }
    void icon(int value) { if(icon!=value) { icon=value; invalidate(); } }
    void color(int value) { if(color!=value) { color=value; invalidate(); } }
    void glyphSize(int value) { size=value; invalidate(); }
    /** Inline glyphs share exactly the same paths as their standalone controls. */
    static void decorate(TextView label,int start,int end,int size,int color) {
        label.setCompoundDrawablesRelative(glyph(label,start,size,color),null,glyph(label,end,size,color),null);
        label.setCompoundDrawablePadding(Ui.dp(label.getContext(),9));
    }
    private static Drawable glyph(View owner,int icon,int size,int color) {
        if(icon==0) return null;
        Drawable d=new Drawable() {
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); final Path lines=new Path();
            { p.setColor(color); }
            @Override public void draw(Canvas c) { c.save(); c.translate(getBounds().left,getBounds().top); c.scale(getBounds().width()/24f,getBounds().height()/24f); drawGlyph(c,icon,p,lines); c.restore(); }
            @Override public void setAlpha(int alpha) { p.setAlpha(alpha); invalidateSelf(); }
            @Override public void setColorFilter(ColorFilter filter) { p.setColorFilter(filter); invalidateSelf(); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
        int px=Ui.dp(owner.getContext(),size); d.setBounds(0,0,px,px); return d;
    }
    @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }
    private static void line(Path path,Paint paint,Canvas c,float... xy) {
        path.reset(); path.moveTo(xy[0],xy[1]); for(int i=2;i<xy.length;i+=2) path.lineTo(xy[i],xy[i+1]); c.drawPath(path,paint);
    }
    private static void rect(Paint paint,Canvas c,float l,float t,float r,float b,float radius) { c.drawRoundRect(l,t,r,b,radius,radius,paint); }
    @Override protected void onDraw(Canvas c) {
        float side=Ui.dp(getContext(),size),scale=side/24; c.save(); c.translate((getWidth()-side)/2,(getHeight()-side)/2); c.scale(scale,scale);
        paint.setColor(isEnabled()?color:Ui.MUTED); paint.setAlpha(isEnabled()?(isPressed()?160:255):90); drawGlyph(c,icon,paint,path); c.restore();
    }
    static void drawGlyph(Canvas c,int icon,Paint paint,Path path) {
        path.reset(); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.8f); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND);
        switch(icon) {
case CHECK: line(path,paint,c,4,12,9,17,20,6); break;
case BELL:
                path.moveTo(4,17); path.cubicTo(8,12,3,5,12,4); path.cubicTo(21,5,16,12,20,17); path.close(); c.drawPath(path,paint);
                line(path,paint,c,12,2.5f,12,4); c.drawArc(new RectF(10,17,14,21),15,150,false,paint); break;
            case CLEAR:
                line(path,paint,c,6,6,18,18); line(path,paint,c,6,18,18,6); break;
            case DIE:
                rect(paint,c,3,3,21,21,4); paint.setStyle(Paint.Style.FILL);
                for(int i=0;i<4;i++) c.drawCircle(8+(i%2)*8,8+(i/2)*8,1.4f,paint);
                c.drawCircle(12,12,1.4f,paint); break;
            case COIN:
                c.drawCircle(12,12,9,paint); c.drawCircle(12,12,6,paint);
                line(path,paint,c,10,11,12,9,12,15); break;
            case POLY:
                line(path,paint,c,12,2,21,7,21,17,12,22,3,17,3,7,12,2,20,17,4,17,12,2); break;
            case MOON:
                path.moveTo(20.7f,14.3f); path.cubicTo(18,24,3,22.5f,3,12); path.cubicTo(3,7,6.5f,3.8f,10,3);
                path.cubicTo(6.8f,10,14,17,20.7f,14.3f); path.close(); c.drawPath(path,paint); break;
            case THERMOMETER:
                path.moveTo(7,13); path.lineTo(7,5); path.cubicTo(7,1,13,1,13,5); path.lineTo(13,13);
                path.cubicTo(18,17,13,22,10,22); path.cubicTo(6,22,3,17,7,13); c.drawPath(path,paint);
                line(path,paint,c,10,10,10,17); line(path,paint,c,17,6,20,6); line(path,paint,c,17,10,19,10); break;
            case RECORD:
                c.drawCircle(12,12,9,paint); paint.setStyle(Paint.Style.FILL); c.drawCircle(12,12,4.5f,paint); break;
            case CLOUD:
                path.moveTo(7,19); path.cubicTo(0,19,1,10,6,10); path.cubicTo(7,2,18,3,18,11);
                path.cubicTo(23,11,23,19,18,19); path.close(); c.drawPath(path,paint); break;
            case ORBIT:
                c.drawCircle(12,12,7,paint); c.save(); c.rotate(-32,12,12); c.drawOval(1,9,23,15,paint); c.restore();
                paint.setStyle(Paint.Style.FILL); c.drawCircle(17,4,2,paint); break;
            case NONE: c.drawCircle(12,12,8.5f,paint); line(path,paint,c,6,18,18,6); break;
case ROBOT: rect(paint,c,3,7,21,20,4); line(path,paint,c,12,3,12,7); line(path,paint,c,8,12,8,14); line(path,paint,c,16,12,16,14); break;
case PALETTE: path.moveTo(21,11); path.cubicTo(21,0,3,0,3,13); path.cubicTo(3,21,14,24,14,19); path.cubicTo(11,12,21,18,21,11); c.drawPath(path,paint); paint.setStyle(Paint.Style.FILL); c.drawCircle(8,10,1.4f,paint); c.drawCircle(13,7.5f,1.4f,paint); c.drawCircle(17,10,1.4f,paint); break;
case MORE: paint.setStyle(Paint.Style.FILL); c.drawCircle(5,12,1.5f,paint); c.drawCircle(12,12,1.5f,paint); c.drawCircle(19,12,1.5f,paint); break;
            case HOME: line(path,paint,c,3,10.5f,12,3,21,10.5f,20,10.5f,20,21,14.5f,21,14.5f,14.5f,9.5f,14.5f,9.5f,21,4,21,4,10.5f,3,10.5f); break;
            case CHAT: path.moveTo(7,3.5f); path.lineTo(17,3.5f); path.quadTo(21,3.5f,21,7.5f); path.lineTo(21,14); path.quadTo(21,18,17,18); path.lineTo(10,18); path.lineTo(5,21); path.lineTo(5,17.5f); path.quadTo(3,17,3,14); path.lineTo(3,7.5f); path.quadTo(3,3.5f,7,3.5f); c.drawPath(path,paint); line(path,paint,c,7.5f,9,16.5f,9); line(path,paint,c,7.5f,13,13,13); break;
            case TERMINAL: rect(paint,c,2,4,22,20,3); line(path,paint,c,6,8,10,12,6,16); line(path,paint,c,13,16,17,16); break;
            case GRID: for(int x=3;x<=14;x+=11) for(int y=3;y<=14;y+=11) rect(paint,c,x,y,x+7,y+7,2); break;
            case SETTINGS: // Eight rounded gear teeth, with a distinct central bore.
                for(int i=0;i<32;i++) { double a=2*Math.PI*(i+.5)/32; float r=i%4<2?9.7f:7.7f;
                    float x=12+r*(float)Math.cos(a),y=12+r*(float)Math.sin(a); if(i==0) path.moveTo(x,y); else path.lineTo(x,y); }
                path.close(); c.drawPath(path,paint); c.drawCircle(12,12,3.25f,paint); break;
            case COMPOSE: line(path,paint,c,12,4,5,4,4,5,4,19,5,20,19,20,20,19,20,12); line(path,paint,c,10,11.5f,18,3.5f,21,6.5f,13,14.5f,9,15.5f,10,11.5f); break;
            case TUNE: line(path,paint,c,3,7,7,7); c.drawCircle(10,7,2.6f,paint); line(path,paint,c,13,7,21,7); line(path,paint,c,3,17,12,17); c.drawCircle(15,17,2.6f,paint); line(path,paint,c,18,17,21,17); break;
            case LANGUAGE: c.drawCircle(12,12,9,paint); c.drawOval(8,3,16,21,paint); line(path,paint,c,3.5f,12,20.5f,12); break;
            case ARCHIVE: rect(paint,c,3,4,21,9,1); rect(paint,c,5,9,19,20,1.5f); line(path,paint,c,10,12.5f,14,12.5f); break;
            case PLUS: line(path,paint,c,12,5,12,19); line(path,paint,c,5,12,19,12); break;
            case CLIP: path.moveTo(8.5f,13); path.lineTo(15,6.5f); path.cubicTo(17.5f,4,21.2f,7.6f,18.7f,10.2f); path.lineTo(10.2f,18.7f); path.cubicTo(5.7f,23.2f,0,17.2f,4.5f,12.7f); path.lineTo(14,3.2f); c.drawPath(path,paint); break;
            case LOCK: case UNLOCK:
                rect(paint,c,4,10,20,22,3); line(path,paint,c,12,15,12,17);
                path.reset(); path.moveTo(7,10); path.lineTo(7,7);
                path.cubicTo(7,0,17,0,17,7); if(icon==LOCK) path.lineTo(17,10);
                c.drawPath(path,paint); break;
            case PAUSE: line(path,paint,c,8,5,8,19); line(path,paint,c,16,5,16,19); break;
            case CALL: case HANG_UP:
                c.save(); if(icon==HANG_UP) c.rotate(135,12,12);
                path.moveTo(4,3); path.lineTo(8,3); path.lineTo(10,8); path.lineTo(7.5f,10.5f);
                path.quadTo(9,14,13.5f,16.5f); path.lineTo(16,14); path.lineTo(21,16); path.lineTo(21,20);
                path.cubicTo(21,24,3,17,3,4); path.close(); c.drawPath(path,paint); c.restore(); break;
            case MIC: case MUTED:
                if(icon==MUTED) line(path,paint,c,3,3,21,21);
                rect(paint,c,8,2,16,15,4); c.drawArc(new RectF(5,7,19,19),0,180,false,paint); line(path,paint,c,12,19,12,22); line(path,paint,c,8,22,16,22); break;
            case SEND: line(path,paint,c,5,10,12,3,19,10); line(path,paint,c,12,3,12,21); break;
            case STOP: paint.setStyle(Paint.Style.FILL); rect(paint,c,5,5,19,19,3); break;
            case COPY: rect(paint,c,8,7,21,21,2); line(path,paint,c,5,16,3,16,3,3,16,3,16,5); break;
            case HISTORY: c.drawArc(new RectF(4,4,22,22),-120,300,false,paint); line(path,paint,c,4,3,4,9,10,9); line(path,paint,c,13,8,13,13,17,15); break;
            case BACK: line(path,paint,c,10,4,3,12,10,20); line(path,paint,c,3,12,21,12); break;
            case REFRESH: c.drawArc(new RectF(4,4,20,20),35,300,false,paint); line(path,paint,c,21,5,21,11,15,11); break;
            case PLAY: line(path,paint,c,7,3,21,12,7,21,7,3); break;
            case POWER: c.drawArc(new RectF(3,4,21,22),-50,280,false,paint); line(path,paint,c,12,2,12,12); break;
            case UP: line(path,paint,c,4,16,12,8,20,16); break;
            case DOWN: line(path,paint,c,4,8,12,16,20,8); break;
            case LEFT: line(path,paint,c,16,4,8,12,16,20); break;
            case RIGHT: line(path,paint,c,8,4,16,12,8,20); break;
            case SAVE: line(path,paint,c,3,3,18,3,21,6,21,21,3,21,3,3); rect(paint,c,7,3,16,9,1); rect(paint,c,7,14,17,21,1); break;
            case TRASH: line(path,paint,c,4,6,20,6); line(path,paint,c,8,6,8,3,16,3,16,6); line(path,paint,c,6,7,7,21,17,21,18,7); line(path,paint,c,10,10,10,18); line(path,paint,c,14,10,14,18); break;
            case WIFI: c.drawArc(new RectF(-1,3,25,27),-140,100,false,paint); c.drawArc(new RectF(3,8,21,26),-140,100,false,paint); c.drawArc(new RectF(7,13,17,23),-140,100,false,paint); c.drawCircle(12,21,0.8f,paint); break;
            case CPU: rect(paint,c,5,5,19,19,3); rect(paint,c,9,9,15,15,1); for(int n=8;n<=16;n+=4) { line(path,paint,c,n,2,n,5); line(path,paint,c,n,19,n,22); line(path,paint,c,2,n,5,n); line(path,paint,c,19,n,22,n); } break;
            case SENSOR: c.drawCircle(12,12,3,paint); c.drawArc(new RectF(5,5,19,19),-60,120,false,paint); c.drawArc(new RectF(5,5,19,19),120,120,false,paint); c.drawArc(new RectF(1,1,23,23),-60,120,false,paint); c.drawArc(new RectF(1,1,23,23),120,120,false,paint); break;
            case CHART: line(path,paint,c,3,3,3,21,22,21); line(path,paint,c,6,16,11,11,15,14,21,5); break;
            case BLUETOOTH: line(path,paint,c,12,2,20,8,5,19); line(path,paint,c,5,5,20,16,12,22,12,2); break;
            case NOTES: rect(paint,c,4,2,20,22,3); line(path,paint,c,8,7,16,7); line(path,paint,c,8,12,16,12); line(path,paint,c,8,17,13,17); break;
            case PHONE: rect(paint,c,6,2,18,22,3); line(path,paint,c,10,5,14,5); c.drawCircle(12,19,0.6f,paint); break;
            case TV: rect(paint,c,2,4,22,18,3); line(path,paint,c,12,18,12,22); line(path,paint,c,8,22,16,22); break;
            case FOX: line(path,paint,c,4,3,9,8,15,8,20,3,20,12,12,21,4,12,4,3); paint.setStyle(Paint.Style.FILL); c.drawCircle(9,12.5f,1.3f,paint); c.drawCircle(15,12.5f,1.3f,paint); c.drawCircle(12,16.5f,1.1f,paint); break;
            case SEARCH: c.drawCircle(10.5f,10.5f,6.5f,paint); line(path,paint,c,15.5f,15.5f,21,21); break;
            case KEY: c.drawCircle(7.5f,14.5f,4.5f,paint); line(path,paint,c,11,11,20,2); line(path,paint,c,16,6,19,9); line(path,paint,c,14,8,16,10); break;
            case CHEVRON: line(path,paint,c,9,5,16,12,9,19); break;
            case BRANCH: c.drawCircle(6,5,2.5f,paint); c.drawCircle(6,19,2.5f,paint); c.drawCircle(18,6,2.5f,paint); line(path,paint,c,6,7.5f,6,16.5f); path.moveTo(18,8.5f); path.cubicTo(18,14,6,11,6,16.5f); c.drawPath(path,paint); break;
            case STAR: case STAR_FULL:
                if(icon==STAR_FULL) paint.setStyle(Paint.Style.FILL_AND_STROKE);
                for(int i=0;i<10;i++) { double a=Math.PI*(i*36-90)/180; float r=i%2==0?9.5f:4.1f,x=12+(float)Math.cos(a)*r,y=12.8f+(float)Math.sin(a)*r; if(i==0) path.moveTo(x,y); else path.lineTo(x,y); }
                path.close(); c.drawPath(path,paint); break;
            case DOWNLOAD: line(path,paint,c,12,3,12,15); line(path,paint,c,7,10,12,15,17,10); line(path,paint,c,4,17,4,21,20,21,20,17); break;
            case SHIELD: path.moveTo(12,2.5f); path.lineTo(20,5.5f); path.lineTo(20,11); path.cubicTo(20,16,16.5f,19.5f,12,21.5f); path.cubicTo(7.5f,19.5f,4,16,4,11); path.lineTo(4,5.5f); path.close(); c.drawPath(path,paint); line(path,paint,c,8.5f,12,11,14.5f,15.5f,9.5f); break;
            case FOLDER: line(path,paint,c,3,5,9,5,11,7.5f,21,7.5f,21,19,3,19,3,5); break;
            case STORE: rect(paint,c,4,8,20,21,2.5f); c.drawArc(new RectF(8,3,16,12),180,180,false,paint); line(path,paint,c,8,7.5f,8,10); line(path,paint,c,16,7.5f,16,10); break;
            case PERSON: c.drawCircle(12,8,4,paint); c.drawArc(new RectF(4,14,20,30),180,180,false,paint); break;
            case PACKAGE: line(path,paint,c,12,2.5f,20.5f,7,20.5f,17,12,21.5f,3.5f,17,3.5f,7,12,2.5f); line(path,paint,c,3.5f,7,12,11.5f,20.5f,7); line(path,paint,c,12,11.5f,12,21.5f); break;
            case IMAGE: rect(paint,c,3,4,21,20,3); c.drawCircle(8.5f,9.5f,1.8f,paint); line(path,paint,c,3,17,9,12,13,16,16,13,21,17); break;
            case BATTERY: rect(paint,c,2.5f,7,19,17,2.5f); line(path,paint,c,21.5f,10.5f,21.5f,13.5f); line(path,paint,c,6,10,6,14); line(path,paint,c,9.5f,10,9.5f,14); line(path,paint,c,13,10,13,14); break;
            case SUN: c.drawCircle(12,12,4,paint); for(int i=0;i<8;i++) { double a=i*Math.PI/4; line(path,paint,c,12+(float)Math.cos(a)*7,12+(float)Math.sin(a)*7,12+(float)Math.cos(a)*9.5f,12+(float)Math.sin(a)*9.5f); } break;
            case SCREEN: rect(paint,c,6,2,18,22,3); rect(paint,c,9,6,15,12,1); line(path,paint,c,9,16,15,16); break;
            default: c.drawCircle(12,12,8,paint);
        }
        path.reset();
    }
}

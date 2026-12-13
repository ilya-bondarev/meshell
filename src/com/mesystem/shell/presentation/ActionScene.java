package com.mesystem.shell;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;
import java.util.ArrayList;
import services.modules.ActionResult;
import services.modules.ActionResult.Scene;

/** A 100-unit stage. Travel is decorative; scores, faces and fills come only from the command. */
final class ActionScene extends MotionView {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final ActionResult result;
    private final int accent,light,shade,glyph;
    private final ArrayList<View> tracks=new ArrayList<>();
    private View answer;
    private final boolean toss;
    private static final int WHITE=0xfffafaff, GOLD=0xffffcd58, INK=0xff28223f;

    // The same symbol follows the action from its button to the live progress indicator.
    static int symbol(String id,String action) {
        switch(action) {
            case "list": return IconView.GRID;
            case "count": case "summary": case "forecast": return IconView.CHART;
            case "trim": return IconView.TRASH;
            case "status": return "battery".equals(id)?IconView.BATTERY:IconView.PALETTE;
            case "details": return IconView.NOTES;
            case "dark": case "moon": return IconView.MOON;
            case "light": case "today": return IconView.SUN;
            case "auto": return IconView.REFRESH;
            case "card": return IconView.PHONE;
            case "logo": case "android": return IconView.ROBOT;
            case "coin": return IconView.COIN;
            case "die": return IconView.DIE;
            case "d20": return IconView.POLY;
            case "magic": return IconView.ORBIT;
            case "password": return IconView.KEY;
            case "interfaces": return IconView.WIFI;
            case "public-ip": return IconView.LANGUAGE;
            case "check": return IconView.CHECK;
            case "speed": case "downloads": return IconView.DOWNLOAD;
            case "ping": return IconView.SENSOR;
            case "cpu": return IconView.CPU;
            case "memory": return IconView.PACKAGE;
            case "screenshot": return IconView.SCREEN;
            case "record": return IconView.RECORD;
            case "recent": case "uptime": return IconView.HISTORY;
            case "folders": return IconView.FOLDER;
            case "media": return IconView.IMAGE;
            case "large-files": return IconView.SEARCH;
            case "disk": return IconView.ARCHIVE;
            case "thermal": return IconView.THERMOMETER;
            case "now": return IconView.CLOUD;
            default: return IconView.PLAY;
        }
    }
    ActionScene(Context c,int accent,int glyph,ActionResult result) {
        super(c,result==null?1000:800,true,result==null);
        this.result=result; this.accent=accent; this.glyph=glyph;
        light=Themes.blend(accent,WHITE,.52f); shade=Themes.blend(accent,INK,.54f);
        toss=result!=null && (result.scene==Scene.DIE || result.scene==Scene.D20 || result.scene==Scene.COIN || result.scene==Scene.BALL);
        p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.DEFAULT_BOLD);
    }
    void reveal(View text) { answer=text; }
    void grow(View fill) {
        fill.setPivotX(0); fill.setScaleX(growth(phase,tracks.size())); tracks.add(fill);
    }
    private static float growth(float t,int i) { return ease((t-Math.min(i,8)*.04f)/.68f); }
    private static float ease(float t) { float u=1-Math.max(0,Math.min(1,t)); return 1-u*u*u; }
    @Override void frame(float t) {
        super.frame(t);
        if(answer!=null) {
            float a=ease(toss?(t-.64f)/.36f:t*2);
            answer.setAlpha(a); answer.setTranslationY((1-a)*Ui.dp(getContext(),9));
        }
        for(int i=0;i<tracks.size();i++) tracks.get(i).setScaleX(growth(t,i));
    }
    private Paint fill(int color) { p.setStyle(Paint.Style.FILL); p.setColor(color); return p; }
    private Paint edge(int color,float width) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(width); p.setColor(color); return p; }
    private void box(Canvas c,float l,float t,float r,float b,float radius,int color) {
        c.drawRoundRect(l,t,r,b,radius,radius,fill(color));
    }
    private void dot(Canvas c,float x,float y,float radius,int color) { c.drawCircle(x,y,radius,fill(color)); }
    private void glyph(Canvas c,int id,int color,float size,float x,float y) {
        c.save(); c.translate(x-size/2,y-size/2); c.scale(size/24,size/24);
        IconView.drawGlyph(c,id,fill(color),path); c.restore();
    }
    private void number(Canvas c,String value,int color,float size,float y) {
        p.setTextSize(size); c.drawText(value,50,y-(p.ascent()+p.descent())/2,fill(color));
    }
    private void sparkle(Canvas c,float x,float y,float r,int color) {
        path.rewind(); path.moveTo(x,y-r); path.quadTo(x,y,x+r,y); path.quadTo(x,y,x,y+r);
        path.quadTo(x,y,x-r,y); path.quadTo(x,y,x,y-r); c.drawPath(path,fill(color));
    }
    @Override protected void onDraw(Canvas c) {
        c.save(); c.scale(getWidth()/100f,getHeight()/100f);
        float t=ease(phase),w=1-t;
        dot(c,50,50,46,Ui.wash(accent,23));
        if(result==null) {
            c.drawArc(7,7,93,93,360*phase-90,105,false,edge(accent,5));
            float pulse=(float)Math.sin(Math.PI*phase);
            if(glyph==IconView.RECORD) dot(c,50,50,22+6*pulse,Ui.wash(0xffff576d,100));
            glyph(c,glyph,glyph==IconView.RECORD?0xffff576d:accent,50+5*pulse,50,50);
        } else {
            if(toss) {
                float bounce=(float)Math.sin(Math.PI*Math.min(1,phase*1.6f));
                c.drawOval(25+8*bounce,82,75-8*bounce,89,fill(Ui.wash(shade,86)));
                c.translate(0,-13*bounce+4*(float)Math.sin(phase*Math.PI*6)*(1-phase));
            } else {
                float scale=1-.3f*w; c.scale(scale,scale,50,50);
            }
            drawResult(c,t,w);
        }
        c.restore();
    }
    private void drawResult(Canvas c,float t,float w) {
        switch(result.scene) {
            case DIE:
                c.rotate(-480*w,50,50);
                c.scale(1,1-.28f*Math.abs((float)Math.sin(phase*4*Math.PI)),50,50);
                box(c,19,22,81,85,14,shade); box(c,19,18,81,80,14,WHITE);
                int face=phase<.61f?1+((int)(phase*14)%6):result.face;
                if(face%2!=0) dot(c,50,49,5.1f,0xffde2759);
                if(face>1) { dot(c,33,32,5,0xffde2759); dot(c,67,66,5,0xffde2759); }
                if(face>=4) { dot(c,33,66,5,0xffde2759); dot(c,67,32,5,0xffde2759); }
                if(face==6) { dot(c,33,49,5,0xffde2759); dot(c,67,49,5,0xffde2759); }
                break;
            case D20:
                c.rotate(-520*w,50,50);
                path.rewind(); path.moveTo(50,10); path.lineTo(85,30); path.lineTo(85,70);
                path.lineTo(50,90); path.lineTo(15,70); path.lineTo(15,30); path.close();
                c.drawPath(path,fill(shade)); c.drawPath(path,edge(light,3));
                path.rewind(); path.moveTo(50,10); path.lineTo(21,67); path.lineTo(79,67); path.close();
                c.drawPath(path,fill(light)); c.drawPath(path,edge(WHITE,2));
                c.drawLine(15,30,85,30,edge(light,2)); c.drawLine(21,67,50,90,p); c.drawLine(79,67,50,90,p);
                if(phase>.48f) number(c,result.headline,INK,22,54);
                break;
            case COIN:
                float turn=(float)Math.cos(phase*Math.PI*4);
                c.scale(1,Math.max(.09f,Math.abs(turn)),50,50);
                dot(c,50,54,35,0xffb76721); dot(c,50,49,35,GOLD); c.drawCircle(50,49,29,edge(0xffffeb9a,3));
                glyph(c,(turn>0)==result.headline.equals("Heads")?IconView.STAR_FULL:IconView.ORBIT,0xff9d4d15,49,50,49);
                sparkle(c,77,23,10,WHITE); break;
            case BALL:
                c.rotate(24*(float)Math.sin(phase*18)*(1-phase),50,50);
                dot(c,50,50,37,0xff1b143c); dot(c,48,46,33,0xff423465); dot(c,50,50,23,0xffc1bbff);
                number(c,"8",INK,33,50); sparkle(c,24,27,11,WHITE); sparkle(c,79,63,7,light); break;
            case BATTERY:
                box(c,8,24,86,76,13,light); box(c,13,29,81,71,9,INK); box(c,89,41,96,59,3,light);
                float width=result.fraction*t*60;
                if(width>0) box(c,17,33,17+width,67,6,0xff60eeb6);
                for(int i=1;i<4;i++) c.drawLine(17+i*15,34,17+i*15,66,edge(Ui.wash(INK,110),2));
                break;
            case FOLDER:
                box(c,13,21,46,47,7,0xffe28a29); box(c,13,29,87,79,8,0xffe28a29);
                box(c,19,26+12*w,81,70,5,WHITE); box(c,24,33+8*w,77,70,5,0xffffe4ac);
                c.save(); c.skew(-.11f*t,0); box(c,13+8*t,32+11*t,87+8*t,79,8,GOLD); c.restore();
                box(c,26,44+9*t,50,49+9*t,2,0xffbd601a); break;
            case APPS:
                for(int i=0;i<4;i++) {
                    float x=18+(i%2)*35,y=18+(i/2)*35;
                    float a=ease((phase-.09f*i)*1.5f);
                    c.save(); c.scale(a,a,x+14,y+14); box(c,x,y,x+29,y+29,8,i==1?GOLD:i==2?light:accent); c.restore();
                }
                break;
            case CLEAN: case KEY:
                c.rotate(-35*w,50,50); glyph(c,result.scene==Scene.KEY?IconView.KEY:IconView.CHECK,accent,74,48,53);
                sparkle(c,28-7*w,24+20*w,10,GOLD); sparkle(c,77+5*w,70-10*w,7,light); break;
            case DAY: case NIGHT: case AUTO: case SKY:
                if(!result.symbol.isEmpty()) {
                    c.rotate(-18*w,50,50); number(c,result.symbol,accent,55,50); break;
                }
                c.rotate(-90*w,50,50);
                if(result.scene==Scene.NIGHT) {
                    dot(c,47,52,32,0xffc7c6ff); dot(c,60,40,29,0xff353469); sparkle(c,61,29,9,GOLD); sparkle(c,74,48,6,WHITE);
                } else {
                    glyph(c,IconView.SUN,GOLD,78,50,50); dot(c,50,50,16,GOLD);
                    if(result.scene==Scene.AUTO) c.drawArc(19,19,81,81,-90,180,true,fill(0xff5f59aa));
                    if(result.scene==Scene.SKY) { c.translate(21*w,0); dot(c,62,54,17,light); box(c,31,53,88,76,12,light); }
                }
                break;
            case MOON:
                c.rotate(-55*w,50,50); number(c,result.headline,accent,57,50); sparkle(c,80,22,8,GOLD); break;
            case PHONE:
                c.rotate(12*w,50,50); box(c,24,8,76,92,10,light); box(c,28,12,72,88,7,shade);
                box(c,42,15,58,19,2,INK); box(c,42,82,58,85,1,WHITE);
                glyph(c,IconView.CPU,light,39,50,49); box(c,29,21+t*56,71,23+t*56,1,accent); break;
            case SIGNAL: case PING:
                for(int i=0;i<3;i++) {
                    float k=ease((phase-.13f*i)*1.5f),r=17+i*11;
                    if(result.scene==Scene.PING) c.drawCircle(50,50,r*k,edge(Ui.wash(accent,230-i*55),4));
                    else c.drawArc(50-r,68-r,50+r,68+r,-140,100*k,false,edge(i==2?light:accent,6));
                }
                dot(c,50,result.scene==Scene.PING?50:68,6,accent); break;
            case SPEED:
                c.drawArc(15,15,85,85,140,260*t,false,edge(accent,7));
                c.translate(0,-18*w); glyph(c,IconView.DOWN,accent,54,50,51); break;
            case LOAD:
                for(int i=0;i<Math.min(4,result.rows.size());i++) {
                    float h=60*result.rows.get(i).fraction*ease((phase-.08f*i)*1.5f);
                    box(c,16+i*18,79-h,29+i*18,80,5,i==0?light:accent);
                }
                break;
            case PHOTO: case VIDEO: case GALLERY:
                if(result.scene==Scene.GALLERY) { c.save(); c.rotate(-14*t,50,50); box(c,16,21,81,75,8,shade); c.restore(); }
                box(c,18,25,86,78,9,light); box(c,22,29,82,74,6,INK);
                if(result.scene==Scene.VIDEO) dot(c,52,51,13+4*w,0xffff576d);
                else { glyph(c,IconView.IMAGE,accent,48,52,52); box(c,22,29,82,29+44*w,4,WHITE); }
                break;
            case DISK:
                float f=result.fraction>=0?result.fraction:result.rows.get(0).fraction;
                c.drawCircle(50,50,34,edge(Ui.wash(accent,60),9));
                c.drawArc(16,16,84,84,-90,360*f*t,false,edge(accent,9));
                glyph(c,result.fraction>=0?IconView.ARCHIVE:IconView.CPU,accent,40,50,50); break;
            case CLOCK:
                c.drawCircle(50,50,34,edge(accent,6)); c.drawLine(50,50,66,59,edge(accent,5));
                c.rotate(310*t,50,50); c.drawLine(50,50,50,27,edge(light,5)); break;
            case HEAT:
                box(c,35,12,57,72,11,light); dot(c,46,70,17,light); dot(c,46,70,11,0xffff7a53);
                box(c,41,65-38*t,51,71,5,0xffff7a53); for(int y=21;y<=48;y+=12) box(c,64,y,75,y+4,2,accent); break;
        }
    }
}

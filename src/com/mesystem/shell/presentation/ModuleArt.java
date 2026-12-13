package com.mesystem.shell;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.json.JSONArray;
import org.json.JSONObject;

/** Local 64-unit illustrations. Only the lookup key comes from the catalogue, never drawing instructions. */
final class ModuleArt extends MotionView {
    private static final int SWEEP=540, DURATION=SWEEP+150;
    private static final Map<String,Tile> tiles=new HashMap<>();
    private static String author;
    private final Tile tile;
    private final GradientDrawable background;
    /** Compiled once on the UI thread. Paths and paints are immutable during drawing, even across views. */
    private static void load(Context c) {
        try(BufferedReader in=new BufferedReader(new InputStreamReader(c.getResources().openRawResource(R.raw.module_art),StandardCharsets.UTF_8))) {
            JSONObject art=new JSONObject(in.lines().collect(Collectors.joining()));
            JSONObject data=art.getJSONObject("tiles");
            for(java.util.Iterator<String> ids=data.keys();ids.hasNext();) {
                String id=ids.next(); tiles.put(id,new Tile(data.getJSONObject(id)));
            }
            author=art.getString("author");
        } catch(Exception error) { throw new IllegalStateException("Invalid bundled module artwork",error); }
    }
    static ModuleArt create(Context c,JSONObject item,boolean animate) {
        // Index entries lack source; installed entries always carry it, including local imports.
        if(!"catalog".equals(item.optString("source","catalog")) || item.optString("github").isEmpty()) return null;
        if(author==null) load(c);
        Tile tile=tiles.get(item.optString("id"));
        return tile!=null && author.equalsIgnoreCase(item.optString("github"))?new ModuleArt(c,tile,animate):null;
    }
    private ModuleArt(Context c,Tile tile,boolean animate) {
        super(c,DURATION,animate,false); this.tile=tile;
        background=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{tile.top,tile.bottom});
        setBackground(background); setClipToOutline(true);
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        background.setCornerRadius(Math.min(w,h)*Math.min(.5f,Themes.current.corner(.27f)));
    }
    /** Shared heading, with theme text and a hint of the illustration's colour. */
    LinearLayout heading() {
        Context c=getContext(); LinearLayout row=Ui.row(c); Ui.pad(row,14,14,14,14);
        row.setBackground(panel()); row.addView(this,Ui.size(c,64,64)); return row;
    }
    GradientDrawable panel() {
        Context c=getContext(); int color=Themes.current.day()?tile.bottom:tile.top;
        GradientDrawable panel=Ui.shape(c,Ui.PANEL,20,Themes.blend(Ui.BORDER,color,.32f));
        panel.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        panel.setColors(new int[]{Themes.current.fill(Themes.blend(Ui.PANEL,color,.15f)),Ui.PANEL});
        return panel;
    }
    int accent() { return Themes.blend(Themes.current.day()?tile.bottom:tile.top,Ui.INK,.4f); }

    @Override protected void onDraw(Canvas canvas) { drawLayers(canvas,phase*DURATION); }
    void drawLayers(Canvas canvas,float ms) {
        canvas.save(); canvas.scale(getWidth()/64f,getHeight()/64f);
        for(Layer layer:tile.layers) layer.draw(canvas,ms);
        canvas.restore();
    }

    private static final class Tile {
        final int top,bottom;
        final Layer[] layers;
        Tile(JSONObject data) throws Exception {
            JSONArray gradient=data.getJSONArray("gradient"),items=data.getJSONArray("layers");
            top=Color.parseColor(gradient.getString(0)); bottom=Color.parseColor(gradient.getString(1));
            layers=new Layer[items.length()];
            for(int i=0;i<layers.length;i++) layers[i]=new Layer(items.getJSONObject(i));
        }
    }
    private static final class Layer {
        final float cx,cy,dx,dy,sx,sy,angle;
        final int delay;
        final Shape[] shapes;
        Layer(JSONObject data) throws Exception {
            JSONObject from=data.optJSONObject("from");
            delay=from==null?-SWEEP:from.optInt("delay");
            if(from==null) from=new JSONObject();
            cx=from.optInt("cx",32); cy=from.optInt("cy",32);
            dx=from.optInt("dx"); dy=from.optInt("dy"); angle=from.optInt("rotate");
            sx=(float)from.optDouble("sx",1); sy=(float)from.optDouble("sy",1);
            JSONArray list=data.getJSONArray("shapes"); shapes=new Shape[list.length()];
            for(int i=0;i<shapes.length;i++) shapes[i]=new Shape(list.getJSONArray(i));
        }
        void draw(Canvas c,float ms) {
            boolean moving=ms<delay+SWEEP;
            if(moving) {
                float t=Math.max(0,(ms-delay)/SWEEP);
                // Reverse weight for cubic-bezier(1/3,4/3,2/3,1): a small overshoot, then rest.
                float w=(1-t)*(1-t)*(1-2*t);
                c.save(); c.translate(dx*w,dy*w); c.rotate(angle*w,cx,cy);
                c.scale(1+(sx-1)*w,1+(sy-1)*w,cx,cy);
            }
            for(Shape shape:shapes) c.drawPath(shape.path,shape.paint);
            if(moving) c.restore();
        }
    }
    /** [colour, circle | rounded box | absolute path, optional stroke width]. */
    private static final class Shape {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path=new Path();
        Shape(JSONArray spec) throws Exception {
            paint.setColor(Color.parseColor(spec.getString(0)));
            if(spec.length()>2) {
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth((float)spec.getDouble(2));
                paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND);
            }
            JSONArray coords=spec.getJSONArray(1);
            if(coords.optJSONArray(0)==null) {
                float[] v=values(coords);
                if(v.length==3) path.addCircle(v[0],v[1],v[2],Path.Direction.CW);
                else path.addRoundRect(v[0],v[1],v[0]+v[2],v[1]+v[3],v[4],v[4],Path.Direction.CW);
                return;
            }
            for(int i=0;i<coords.length();i++) {
                float[] v=values(coords.getJSONArray(i));
                if(i==0) path.moveTo(v[0],v[1]);
                else if(v.length==2) path.lineTo(v[0],v[1]);
                else if(v.length==4) path.quadTo(v[0],v[1],v[2],v[3]);
                else path.cubicTo(v[0],v[1],v[2],v[3],v[4],v[5]);
            }
            if(paint.getStyle()==Paint.Style.FILL) path.close();
        }
        private static float[] values(JSONArray coords) throws Exception {
            float[] v=new float[coords.length()];
            for(int i=0;i<v.length;i++) v[i]=(float)coords.getDouble(i);
            return v;
        }
    }
}

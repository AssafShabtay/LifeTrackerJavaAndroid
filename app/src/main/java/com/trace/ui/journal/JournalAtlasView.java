package com.trace.ui.journal;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.*;
import com.trace.R;
import com.trace.memory.data.AtlasRepository.Point;
import java.util.*;
import java.util.function.Consumer;

/** Offline Mercator plot of the user's own recorded locations. No tile service receives the viewport. */
public final class JournalAtlasView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final GestureDetector gestures;
    private final ScaleGestureDetector pinch;
    private List<Point> points=Collections.emptyList();
    private double[] xs={},ys={};
    private double centerX,centerY,spanX,spanY,base;
    private float zoom=1,panX,panY;
    private final float density;
    private final int ink,muted,line,accent,moss,paper;
    private Consumer<Point> select;
    public JournalAtlasView(Context context,AttributeSet attrs){
        super(context,attrs);density=getResources().getDisplayMetrics().density;
        ink=context.getColor(R.color.journal_ink);muted=context.getColor(R.color.journal_muted);line=context.getColor(R.color.journal_art);
        accent=context.getColor(R.color.journal_accent);moss=context.getColor(R.color.journal_moss);paper=context.getColor(R.color.journal_surface);
        gestures=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy){panX-=dx;panY-=dy;invalidate();return true;}
            @Override public boolean onSingleTapConfirmed(MotionEvent e){pick(e.getX(),e.getY());performClick();return true;}
            @Override public boolean onDoubleTap(MotionEvent e){zoom(1.6f,e.getX(),e.getY());return true;}
        });
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){zoom(d.getScaleFactor(),d.getFocusX(),d.getFocusY());return true;}
        });
    }
    void bind(List<Point> data,Consumer<Point> listener){
        points=data;select=listener;xs=new double[data.size()];ys=new double[data.size()];zoom=1;panX=panY=0;
        if(!data.isEmpty()){
            double origin=data.get(0).lng,minX=360,maxX=-360,minY=360,maxY=-360;
            for(int i=0;i<data.size();i++){
                Point p=data.get(i);double lat=Math.toRadians(Math.max(-85,Math.min(85,p.lat)));
                xs[i]=((p.lng-origin+540)%360)-180;ys[i]=-Math.toDegrees(Math.log(Math.tan(Math.PI/4+lat/2)));
                minX=Math.min(minX,xs[i]);maxX=Math.max(maxX,xs[i]);minY=Math.min(minY,ys[i]);maxY=Math.max(maxY,ys[i]);
            }
            centerX=(minX+maxX)/2;centerY=(minY+maxY)/2;spanX=Math.max(.004,maxX-minX);spanY=Math.max(.004,maxY-minY);
        }
        invalidate();
    }
    void step(float factor){zoom(factor,getWidth()/2f,getHeight()/2f);}
    private void zoom(float factor,float px,float py){
        float next=Math.max(.3f,Math.min(80,zoom*factor)),ratio=next/zoom;
        panX=(panX-px+getWidth()/2f)*ratio+px-getWidth()/2f;panY=(panY-py+getHeight()/2f)*ratio+py-getHeight()/2f;zoom=next;invalidate();
    }
    private float x(int i){return (float)((xs[i]-centerX)*base*zoom)+getWidth()/2f+panX;}
    private float y(int i){return (float)((ys[i]-centerY)*base*zoom)+getHeight()/2f+panY;}
    private void pick(float x,float y){
        double best=32*density;Point closest=null;
        for(int i=0;i<points.size();i++){double d=Math.hypot(x(i)-x,y(i)-y);if(d<best){best=d;closest=points.get(i);}}
        if(closest!=null&&select!=null)select.accept(closest);
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        getParent().requestDisallowInterceptTouchEvent(action!=MotionEvent.ACTION_UP&&action!=MotionEvent.ACTION_CANCEL);
        pinch.onTouchEvent(e);gestures.onTouchEvent(e);return true;
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);if(points.isEmpty())return;
        base=Math.max(1,Math.min(getWidth()*.75/spanX,getHeight()*.58/spanY));
        double scale=base*zoom;
        double target=67*density/scale;
        double order=Math.pow(10,Math.floor(Math.log10(target))),interval=order*(target/order>5?10:target/order>2?5:2);
        float step=(float)(interval*scale);
        float originX=(float)((-points.get(0).lng-centerX)*scale)+getWidth()/2f+panX;
        float originY=(float)(-centerY*scale)+getHeight()/2f+panY;
        paint.setColor(line);paint.setAlpha(80);paint.setStrokeWidth(density*.65f);
        for(float x=(originX%step+step)%step;x<getWidth();x+=step)c.drawLine(x,0,x,getHeight(),paint);
        for(float y=(originY%step+step)%step;y<getHeight();y+=step)c.drawLine(0,y,getWidth(),y,paint);
        paint.setColor(moss);paint.setStrokeWidth(2.4f*density);paint.setStrokeCap(Paint.Cap.ROUND);
        for(int i=1;i<points.size();i++)if(points.get(i).route!=0 && points.get(i).route==points.get(i-1).route)c.drawLine(x(i-1),y(i-1),x(i),y(i),paint);
        for(int i=0;i<points.size();i++){
            Point p=points.get(i);if(p.route!=0&&i>0&&points.get(i-1).route==p.route)continue;
            paint.setColor(paper);c.drawCircle(x(i),y(i),5.8f*density,paint);paint.setColor(accent);c.drawCircle(x(i),y(i),3.9f*density,paint);
        }
        paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));paint.setTextSize(11*density);paint.setColor(ink);
        c.drawText("↑ N",12*density,20*density,paint);
        paint.setColor(muted);paint.setTextSize(10*density);
        double lon=((points.get(0).lng+centerX-panX/scale+540)%360)-180;
        double lat=Math.toDegrees(Math.atan(Math.sinh(-Math.toRadians(centerY-panY/scale))));
        c.drawText(String.format(Locale.getDefault(),"%.3f°, %.3f°",lat,lon),12*density,getHeight()-12*density,paint);
    }
}

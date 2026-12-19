package com.auraplayer.app;

import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Glyph extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private String type;
    private final int size;
    Glyph(Context c,String type,int size,String label){
        super(c);this.type=type;this.size=size;
        pen.setStrokeJoin(Paint.Join.ROUND);pen.setStrokeCap(Paint.Cap.ROUND);
        setContentDescription(label);setFocusable(true);
    }
    void icon(String value){if(!type.equals(value)){type=value;invalidate();}}
    private void triangle(Canvas c,float x,float y,float width,float height){
        Path p=new Path();p.moveTo(x,y);p.lineTo(x+width,y+height/2);p.lineTo(x,y+height);p.close();c.drawPath(p,pen);
    }
    protected void onDraw(Canvas c){
        float s=size*getResources().getDisplayMetrics().density/24f;
        c.translate(getWidth()/2f,getHeight()/2f);c.scale(s,s);c.translate(-12,-12);
        pen.setColor(isSelected()?0xffdbbcff:Color.WHITE);pen.setAlpha(isPressed()?150:255);
        pen.setStyle(Paint.Style.FILL_AND_STROKE);pen.setStrokeWidth(1.4f);
        switch(type){
            case "pause":c.drawRoundRect(5,3,10,21,1,1,pen);c.drawRoundRect(14,3,19,21,1,1,pen);break;
            case "play":triangle(c,6,3,15,18);break;
            case "prev":c.scale(-1,1,12,12);
            case "next":triangle(c,2,5,10,14);triangle(c,12,5,10,14);break;
            case "down":c.drawLine(5,9,12,16,pen);c.drawLine(12,16,19,9,pen);break;
            case "queue":for(int i=5;i<=19;i+=7){c.drawCircle(3,i,.7f,pen);c.drawLine(8,i,21,i,pen);}break;
            case "heart":
                Path p=new Path();p.moveTo(12,21);p.cubicTo(-8,8,6,-2,12,6);p.cubicTo(18,-2,32,8,12,21);
                if(!isSelected())pen.setStyle(Paint.Style.STROKE);c.drawPath(p,pen);break;
            case "speaker":
                c.drawRect(3,9,7,15,pen);triangle(c,12,5,-9,14);
                pen.setStyle(Paint.Style.STROKE);c.drawArc(8,6,18,18,-48,96,false,pen);c.drawArc(5,2,22,22,-46,92,false,pen);break;
            case "sort":for(int i=0;i<3;i++)c.drawLine(3,6+i*6,21-i*6,6+i*6,pen);break;
            case "more":for(int i=4;i<=20;i+=8)c.drawCircle(i,12,1.3f,pen);break;
        }
    }
}

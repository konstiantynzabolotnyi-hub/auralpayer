package com.auraplayer.app;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.Build;
import android.util.*;
import android.widget.ImageView;
import java.io.*;
import java.util.concurrent.*;

final class Artwork {
    private final ContentResolver resolver;
    private final ThreadPoolExecutor small=pool(),large=pool();
    private final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(12*1024*1024){
        protected int sizeOf(String key,Bitmap value){return value.getAllocationByteCount();}
    };
    private ThreadPoolExecutor pool(){
        return new ThreadPoolExecutor(1,1,15,TimeUnit.SECONDS,new ArrayBlockingQueue<>(24),new ThreadPoolExecutor.DiscardOldestPolicy());
    }
    Artwork(Context c){resolver=c.getApplicationContext().getContentResolver();}
    void close(){small.shutdownNow();large.shutdownNow();cache.evictAll();}
    interface Tint {void show(int color);}
    void load(ImageView view,Track track,Tint tint){
        int side=tint==null?160:1000;
        String key=track.id+"-"+side;
        view.setTag(key);
        int tone=Color.HSVToColor(new float[]{(track.id*41%115)+205,.54f,.68f});
        if(tint!=null)tint.show(tone);
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xffa29bd8,tone,0xff211932});
        bg.setCornerRadius(view.getResources().getDisplayMetrics().density*(tint==null?10:23));
        view.setBackground(bg);
        view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        view.setImageResource(android.R.drawable.ic_media_play);
        Bitmap hit=cache.get(key);
        if(hit!=null){show(view,hit,tint);return;}
        (tint==null?small:large).execute(()->{
            try{
                Bitmap bitmap=read(track,side);
                if(bitmap==null)return;
                cache.put(key,bitmap);
                view.post(()->{if(key.equals(view.getTag()))show(view,bitmap,tint);});
            }catch(Exception ignored){}catch(OutOfMemoryError e){cache.evictAll();}
        });
    }
    Bitmap read(Track track,int side)throws IOException{
        if(Build.VERSION.SDK_INT>=29)try{
            Bitmap b=resolver.loadThumbnail(track.uri,new Size(side,side),null);
            if(b!=null)return b;
        }catch(Exception ignored){}
        Uri uri=ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"),track.albumId);
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        try(InputStream s=resolver.openInputStream(uri)){BitmapFactory.decodeStream(s,null,o);}
        if(o.outWidth<1||o.outHeight<1)return null;
        o.inJustDecodeBounds=false;o.inSampleSize=1;
        while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>side*1.5)o.inSampleSize*=2;
        try(InputStream s=resolver.openInputStream(uri)){return BitmapFactory.decodeStream(s,null,o);}
    }
    private void show(ImageView view,Bitmap b,Tint tint){
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);view.setImageBitmap(b);
        if(tint==null||b.getConfig()==Bitmap.Config.HARDWARE)return;
        int red=0,green=0,blue=0;
        for(int i=0;i<8;i++)for(int j=0;j<8;j++){
            int c=b.getPixel(i*b.getWidth()/8,j*b.getHeight()/8);
            red+=Color.red(c);green+=Color.green(c);blue+=Color.blue(c);
        }
        tint.show(Color.rgb(red/64,green/64,blue/64));
    }
}

package com.auraplayer.app;

import android.content.ContentUris;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import java.util.Locale;

final class Track {
    final Uri uri;
    final String title,artist,album,format,search;
    final long id,albumId,added;
    final int duration;
    Track(Cursor c){
        id=c.getLong(0);
        uri=ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,id);
        title=value(c,1,"Без названия");
        artist=value(c,2,"Неизвестный исполнитель");
        album=value(c,3,"Без альбома");
        albumId=c.getLong(4);
        added=c.getLong(5);
        duration=Math.max(0,c.getInt(6));
        String name=value(c,7,"");
        int dot=name.lastIndexOf('.');
        format=dot>=0 && name.length()-dot<=7?name.substring(dot+1).toUpperCase(Locale.ROOT):"";
        search=(title+" "+artist+" "+album).toLowerCase(Locale.ROOT);
    }
    static String value(Cursor c,int i,String fallback){
        String s=c.getString(i);
        return s==null||s.trim().isEmpty()||s.equals("<unknown>")?fallback:s;
    }
}

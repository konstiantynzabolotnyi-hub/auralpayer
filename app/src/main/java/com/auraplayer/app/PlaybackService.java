package com.auraplayer.app;

import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import java.util.*;

public class PlaybackService extends Service {
    public static final String CHANNEL = "aura_playback";
    private MediaPlayer player;
    private final ArrayList<Uri> queue = new ArrayList<>();
    private final ArrayList<String> titles = new ArrayList<>();
    private int index = -1;
    private final IBinder binder = new LocalBinder();
    public class LocalBinder extends Binder { public PlaybackService getService() { return PlaybackService.this; } }
    @Override public void onCreate() {
        super.onCreate();
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Music playback", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }
    @Override public IBinder onBind(Intent intent) { return binder; }
    public void playList(ArrayList<Uri> tracks, ArrayList<String> names, int at) {
        queue.clear(); queue.addAll(tracks); titles.clear(); titles.addAll(names);
        playAt(at);
    }
    public void playAt(int at) {
        if (at < 0 || at >= queue.size()) return;
        index = at;
        if (player != null) { player.release(); player = null; }
        try {
            player = new MediaPlayer();
            player.setDataSource(this, queue.get(index));
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setOnCompletionListener(mp -> next());
            player.prepare(); player.start(); notifyPlayback();
        } catch (Exception e) { if (player != null) { player.release(); player = null; } stopForeground(STOP_FOREGROUND_REMOVE); }
    }
    public void toggle() { if (player == null) return; if (player.isPlaying()) player.pause(); else player.start(); notifyPlayback(); }
    public void next() { if (!queue.isEmpty()) playAt((index + 1) % queue.size()); }
    public void previous() { if (!queue.isEmpty()) playAt((index - 1 + queue.size()) % queue.size()); }
    public boolean hasTrack() { return player != null; }
    public int duration() { try { return player == null ? 0 : player.getDuration(); } catch (Exception e) { return 0; } }
    public int position() { try { return player == null ? 0 : player.getCurrentPosition(); } catch (Exception e) { return 0; } }
    public void seekTo(int ms) { if (player != null) player.seekTo(Math.max(0, Math.min(ms, duration()))); }
    public boolean isPlaying() { return player != null && player.isPlaying(); }
    public String currentTitle() { return index >= 0 && index < titles.size() ? titles.get(index) : "Nothing playing"; }
    private PendingIntent action(String name, int code) {
        Intent i = new Intent(this, PlaybackService.class).setAction(name);
        return PendingIntent.getService(this, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private void notifyPlayback() {
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(currentTitle())
            .setContentText("Aura Player").setOngoing(isPlaying())
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous, "Previous", action("PREV", 1)).build())
            .addAction(new Notification.Action.Builder(isPlaying() ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, isPlaying() ? "Pause" : "Play", action("TOGGLE", 2)).build())
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next, "Next", action("NEXT", 3)).build());
        startForeground(100, b.build());
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            switch (intent.getAction()) { case "PREV": previous(); break; case "NEXT": next(); break; case "TOGGLE": toggle(); break; }
        }
        return START_STICKY;
    }
    @Override public void onDestroy() { if (player != null) player.release(); super.onDestroy(); }
}

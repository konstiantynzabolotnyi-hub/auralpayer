package com.auraplayer.app;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.os.*;
import android.widget.Toast;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public class PlaybackService extends Service {
    final class LocalBinder extends Binder { PlaybackService service(){return PlaybackService.this;} }
    public IBinder onBind(Intent i){return new LocalBinder();}
    private final HandlerThread thread=new HandlerThread("Aura audio");
    private final Handler ui=new Handler(Looper.getMainLooper());
    private Handler audio;
    private volatile MediaPlayer player;
    private Artwork artwork;
    private android.graphics.Bitmap thumbnail;
    private final java.util.concurrent.ExecutorService covers=java.util.concurrent.Executors.newSingleThreadExecutor();
    private MediaSession session;
    private AudioManager manager;
    private AudioFocusRequest focus;
    private boolean ready,resume;
    private volatile boolean closed;
    private final AtomicInteger generation=new AtomicInteger();
    volatile List<Track> queue=Collections.emptyList();
    volatile int index=-1,position,duration;
    volatile boolean playing,loading,repeat;
    volatile Track current;
    private final AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private final BroadcastReceiver unplug=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){audio.post(()->pause(false));}
    };
    public void onCreate(){
        super.onCreate();
        thread.start();
        artwork=new Artwork(this);
        audio=new Handler(thread.getLooper());
        manager=getSystemService(AudioManager.class);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(change->{
                if(change==AudioManager.AUDIOFOCUS_GAIN){if(resume)startAudio();}
                else pause(change!=AudioManager.AUDIOFOCUS_LOSS);
            },audio).build();
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("aura_playback","Музыка",NotificationManager.IMPORTANCE_LOW));
        session=new MediaSession(this,"AuraPlayer");
        session.setCallback(new MediaSession.Callback(){
            public void onPlay(){if(!playing&&!loading)toggle();}
            public void onPause(){audio.post(()->pause(false));}
            public void onSkipToNext(){step(1);}
            public void onSkipToPrevious(){step(-1);}
            public void onSeekTo(long p){seek((int)p);}
            public void onStop(){audio.post(()->stopAudio());}
        },ui);
        IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(unplug,filter,RECEIVER_NOT_EXPORTED);
        else registerReceiver(unplug,filter);
    }
    public int onStartCommand(Intent i,int flags,int id){
        if(i!=null && i.getAction()!=null){
            switch(i.getAction()){
                case "prev":step(-1);break;
                case "next":step(1);break;
                case "toggle":toggle();break;
                case "stop":audio.post(()->stopAudio());break;
            }
        }
        if(current==null)stopSelf(id);
        return START_NOT_STICKY;
    }
    void select(List<Track> list,int at){
        if(closed||at<0||at>=list.size())return;
        int token=generation.incrementAndGet();
        queue=list; index=at;
        Track track=list.get(at);
        current=track;thumbnail=null;
        covers.execute(()->{
            if(closed||generation.get()!=token)return;
            try{
                android.graphics.Bitmap b=artwork.read(track,360);
                if(b==null)return;
                android.graphics.Bitmap image=b.copy(android.graphics.Bitmap.Config.ARGB_8888,false);
                ui.post(()->{
                    if(!closed&&generation.get()==token&&session.isActive()){
                        thumbnail=image;update();
                    }
                });
            }catch(Exception ignored){}catch(OutOfMemoryError ignored){}
        });
        position=0;duration=track.duration;loading=true;playing=false;
        try{
            startService(new Intent(this,PlaybackService.class));
            publish();
        }catch(RuntimeException e){audio.post(()->fail(token,e));return;}
        audio.post(()->{
            if(token!=generation.get())return;
            releasePlayer();
            try{
                MediaPlayer p=player=new MediaPlayer();
                p.setAudioAttributes(attrs);
                p.setOnErrorListener((mp,w,x)->{
                    if(player==mp)fail(token,new Exception("MediaPlayer "+w+"/"+x));
                    return true;
                });
                p.setOnPreparedListener(mp->{
                    if(player!=mp||token!=generation.get())return;
                    try{
                        ready=true;duration=Math.max(0,mp.getDuration());
                        startAudio();
                    }catch(RuntimeException e){fail(token,e);}
                });
                p.setOnCompletionListener(mp->{
                    if(player==mp&&token==generation.get())ui.post(()->{
                        if(token==generation.get())step(repeat?0:1);
                    });
                });
                p.setDataSource(this,track.uri);
                if(token==generation.get())p.prepareAsync();
            }catch(Exception e){fail(token,e);}
        });
    }
    void step(int delta){if(!queue.isEmpty())select(queue,(index+delta+queue.size())%queue.size());}
    void toggle(){
        if(loading||current==null)return;
        if(player==null){select(queue,index);return;}
        audio.post(()->{if(playing)pause(false);else startAudio();});
    }
    void seek(int ms){
        int token=generation.get();
        audio.post(()->{
            if(!ready||token!=generation.get())return;
            try{
                position=Math.max(0,Math.min(duration,ms));
                player.seekTo(position,MediaPlayer.SEEK_CLOSEST);
                update();
            }catch(RuntimeException e){fail(token,e);}
        });
    }
    private final Runnable clock=new Runnable(){
        public void run(){
            if(!ready||!playing||closed)return;
            try{position=player.getCurrentPosition();audio.postDelayed(this,300);}
            catch(RuntimeException e){fail(generation.get(),e);}
        }
    };
    private void startAudio(){
        if(!ready||closed)return;
        try{
            resume=false;loading=false;
            if(manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
                message("Звук занят другим приложением");update();return;
            }
            player.start();playing=true;audio.removeCallbacks(clock);audio.post(clock);update();
        }catch(RuntimeException e){fail(generation.get(),e);}
    }
    private void pause(boolean transientLoss){
        resume=transientLoss&&(playing||resume);
        if(!playing||!ready)return;
        if(!transientLoss)manager.abandonAudioFocusRequest(focus);
        try{player.pause();playing=false;update();}
        catch(RuntimeException e){fail(generation.get(),e);}
    }
    private void releasePlayer(){
        audio.removeCallbacks(clock);
        ready=resume=false;
        MediaPlayer p=player;player=null;
        if(p!=null)p.release();
    }
    private void stopAudio(){
        int token=generation.get();
        releasePlayer();manager.abandonAudioFocusRequest(focus);
        playing=loading=false;
        ui.post(()->{
            if(token!=generation.get()||closed)return;
            session.setActive(false);stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
        });
    }
    private void fail(int token,Exception e){
        if(token!=generation.get()||closed)return;
        android.util.Log.e("AuraPlayer","Playback failed",e);
        stopAudio();message("Не удалось воспроизвести трек. Выбери другой файл.");
    }
    private void message(String s){ui.post(()->Toast.makeText(this,s,Toast.LENGTH_SHORT).show());}
    private void update(){ui.post(()->{
        if(!closed && current!=null && session.isActive())try{publish();}catch(RuntimeException e){android.util.Log.e("AuraPlayer","Notification",e);}
    });}
    private PendingIntent command(String name){
        return PendingIntent.getService(this,0,new Intent(this,PlaybackService.class).setAction(name),PendingIntent.FLAG_IMMUTABLE);
    }
    private void publish(){
        Track t=current;
        MediaMetadata.Builder metadata=new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,t.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST,t.artist).putLong(MediaMetadata.METADATA_KEY_DURATION,duration)
            .putString(MediaMetadata.METADATA_KEY_ALBUM,t.album);
        if(thumbnail!=null)metadata.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,thumbnail);
        session.setMetadata(metadata.build());
        session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY_PAUSE|
            PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SEEK_TO|
            PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY|PlaybackState.ACTION_STOP)
            .setState(loading?PlaybackState.STATE_BUFFERING:playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,
            position,playing?1f:0f).build());
        session.setActive(true);
        Notification n=new Notification.Builder(this,"aura_playback").setSmallIcon(android.R.drawable.ic_media_play)
            .setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_TRANSPORT)
            .setLargeIcon(thumbnail).setContentTitle(t.title).setContentText(t.artist).setOnlyAlertOnce(true).setOngoing(playing)
            .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE))
            .addAction(android.R.drawable.ic_media_previous,"Назад",command("prev"))
            .addAction(playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,"Пуск / пауза",command("toggle"))
            .addAction(android.R.drawable.ic_media_next,"Далее",command("next"))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel,"Стоп",command("stop"))
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2)).build();
        startForeground(100,n);
    }
    public void onDestroy(){
        closed=true;generation.incrementAndGet();unregisterReceiver(unplug);
        covers.shutdownNow();artwork.close();session.release();audio.post(()->{releasePlayer();manager.abandonAudioFocusRequest(focus);thread.quitSafely();});
        super.onDestroy();
    }
}

package com.auraplayer.app;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private final ArrayList<Uri> uris=new ArrayList<>();
    private final ArrayList<String> titles=new ArrayList<>(),artists=new ArrayList<>(),albums=new ArrayList<>();
    private final ArrayList<Long> albumIds=new ArrayList<>();
    private final ArrayList<Integer> shown=new ArrayList<>();
    private LinearLayout results,mini,root; private TextView miniTitle,miniArtist,miniPlay,header;
    private EditText search; private PlaybackService playback; private boolean bound=false; private String section="Songs";
    private final int bg=Color.rgb(12,12,15),surface=Color.rgb(29,29,34),muted=Color.rgb(160,160,169),accent=Color.rgb(250,61,91);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable ticker=new Runnable(){public void run(){updateMini();handler.postDelayed(this,800);}};
    private final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName n,IBinder b){playback=((PlaybackService.LocalBinder)b).getService();bound=true;updateMini();}
        public void onServiceDisconnected(ComponentName n){bound=false;playback=null;}
    };
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,1);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    private TextView button(String s,int size){TextView t=text(s,size,Color.WHITE,true);t.setGravity(Gravity.CENTER);return t;}
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);build();
        Intent i=new Intent(this,PlaybackService.class);bindService(i,connection,BIND_AUTO_CREATE);
        String p=Build.VERSION.SDK_INT>=33?Manifest.permission.READ_MEDIA_AUDIO:Manifest.permission.READ_EXTERNAL_STORAGE;
        if(checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED)load();else requestPermissions(new String[]{p},11);
        handler.post(ticker);
    }
    private void build(){
        root=column();root.setBackgroundColor(bg);
        LinearLayout top=column();pad(top,24,16);
        TextView brand=text("AURA",13,accent,true);top.addView(brand);
        header=text("Library",34,Color.WHITE,true);top.addView(header);
        root.addView(top);
        search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setTextColor(Color.WHITE);search.setHintTextColor(muted);search.setHint("Search your music");search.setBackground(shape(surface,13));pad(search,16,10);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(48));sp.setMargins(dp(20),0,dp(20),dp(14));root.addView(search,sp);
        LinearLayout tabs=row();pad(tabs,20,4);
        for(String tab:new String[]{"Songs","Albums","Artists"}){
            TextView v=button(tab,14);v.setTextColor(tab.equals(section)?Color.WHITE:muted);
            v.setBackground(shape(tab.equals(section)?surface:bg,20));tabs.addView(v,new LinearLayout.LayoutParams(0,dp(42),1));
            v.setOnClickListener(w->{section=tab;header.setText(tab.equals("Songs")?"Library":tab);build();render();});
        }
        root.addView(tabs);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);results=column();pad(results,18,8);scroll.addView(results);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        mini=row();mini.setBackground(shape(surface,15));pad(mini,10,8);
        TextView note=button("♫",25);note.setBackground(shape(Color.rgb(55,45,58),10));mini.addView(note,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout names=column();names.setPadding(dp(12),0,0,0);miniTitle=text("Not playing",14,Color.WHITE,true);miniTitle.setSingleLine();miniTitle.setEllipsize(TextUtils.TruncateAt.END);
        miniArtist=text("Choose a song",12,muted,false);miniArtist.setSingleLine();names.addView(miniTitle);names.addView(miniArtist);mini.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        miniPlay=button("▶",24);mini.addView(miniPlay,new LinearLayout.LayoutParams(dp(46),dp(50)));miniPlay.setOnClickListener(v->{if(bound){playback.toggle();updateMini();}});
        TextView next=button("⏭",23);mini.addView(next,new LinearLayout.LayoutParams(dp(40),dp(50)));next.setOnClickListener(v->{if(bound){playback.next();updateMini();}});
        mini.setOnClickListener(v->openPlayer());
        LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,dp(68));mp.setMargins(dp(12),dp(6),dp(12),dp(10));root.addView(mini,mp);
        setContentView(root);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){render();}public void afterTextChanged(Editable e){}});
        updateMini();
    }
    private void load(){
        uris.clear();titles.clear();artists.clear();albums.clear();albumIds.clear();
        Uri base=MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String[] cols={MediaStore.Audio.Media._ID,MediaStore.Audio.Media.TITLE,MediaStore.Audio.Media.ARTIST,MediaStore.Audio.Media.ALBUM,MediaStore.Audio.Media.ALBUM_ID};
        try(Cursor c=getContentResolver().query(base,cols,MediaStore.Audio.Media.IS_MUSIC+" != 0",null,MediaStore.Audio.Media.TITLE+" COLLATE NOCASE ASC")){
            if(c!=null)while(c.moveToNext()){uris.add(ContentUris.withAppendedId(base,c.getLong(0)));titles.add(clean(c.getString(1),"Untitled track"));artists.add(clean(c.getString(2),"Unknown artist"));albums.add(clean(c.getString(3),"Unknown album"));albumIds.add(c.getLong(4));}
        }catch(Exception e){Toast.makeText(this,"Cannot read music library",Toast.LENGTH_LONG).show();}
        render();
    }
    private String clean(String s,String fallback){return s==null||s.trim().isEmpty()||s.equalsIgnoreCase("<unknown>")?fallback:s;}
    private ImageView art(long id,int size){
        ImageView v=new ImageView(this);v.setScaleType(ImageView.ScaleType.CENTER_CROP);v.setBackground(shape(surface,10));
        try{Uri uri=ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"),id);v.setImageURI(uri);}catch(Exception ignored){}
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));return v;
    }
    private void render(){
        if(results==null)return;results.removeAllViews();shown.clear();
        String q=search==null?"":search.getText().toString().toLowerCase(Locale.ROOT);
        HashSet<String> seen=new HashSet<>();
        for(int i=0;i<titles.size();i++){
            String key=section.equals("Albums")?albums.get(i):section.equals("Artists")?artists.get(i):titles.get(i)+" "+artists.get(i)+" "+albums.get(i);
            if(!key.toLowerCase(Locale.ROOT).contains(q))continue;
            if(!section.equals("Songs")&&!seen.add(key))continue;
            shown.add(i);
        }
        TextView count=text(shown.size()+" "+section.toLowerCase(Locale.ROOT),12,muted,false);pad(count,5,10);results.addView(count);
        if(shown.isEmpty()){TextView empty=text(titles.isEmpty()?"No local music found":"No matches",17,muted,false);pad(empty,8,30);results.addView(empty);return;}
        for(int i:shown){
            LinearLayout item=row();pad(item,5,9);item.addView(art(albumIds.get(i),54));
            LinearLayout info=column();info.setPadding(dp(14),0,dp(4),0);
            String name=section.equals("Albums")?albums.get(i):section.equals("Artists")?artists.get(i):titles.get(i);
            String detail=section.equals("Albums")?artists.get(i):section.equals("Artists")?"Artist":artists.get(i);
            TextView t=text(name,16,Color.WHITE,true);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);
            TextView sub=text(detail,13,muted,false);sub.setSingleLine();sub.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(t);info.addView(sub);item.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            TextView more=button("›",27);more.setTextColor(muted);item.addView(more,new LinearLayout.LayoutParams(dp(25),dp(54)));
            results.addView(item);
            item.setOnClickListener(v->{
                ArrayList<Uri> queue=new ArrayList<>();ArrayList<String> names=new ArrayList<>();
                int at=0;
                for(int j=0;j<titles.size();j++){
                    if(section.equals("Albums")&&!albums.get(j).equals(albums.get(i)))continue;
                    if(section.equals("Artists")&&!artists.get(j).equals(artists.get(i)))continue;
                    if(section.equals("Songs")&&!((titles.get(j)+" "+artists.get(j)+" "+albums.get(j)).toLowerCase(Locale.ROOT).contains(q)))continue;
                    if(j==i)at=queue.size();queue.add(uris.get(j));names.add(titles.get(j));
                }
                if(bound){playback.playList(queue,names,at);updateMini();}else Toast.makeText(this,"Player is connecting",Toast.LENGTH_SHORT).show();
            });
        }
    }
    private void updateMini(){if(miniTitle==null)return;miniTitle.setText(bound?playback.currentTitle():"Not playing");miniArtist.setText(bound&&playback.hasTrack()?"AuraPlayer":"Choose a song");miniPlay.setText(bound&&playback.isPlaying()?"❚❚":"▶");}
    private void openPlayer(){
        if(!bound||!playback.hasTrack())return;
        final Dialog d=new Dialog(this);LinearLayout page=column();page.setBackgroundColor(bg);pad(page,25,22);
        TextView close=button("⌄",30);page.addView(close,new LinearLayout.LayoutParams(-1,dp(55)));close.setOnClickListener(v->d.dismiss());
        TextView cover=button("♫",110);cover.setBackground(shape(surface,24));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,0,1);cp.setMargins(dp(15),dp(25),dp(15),dp(35));page.addView(cover,cp);
        TextView title=text(playback.currentTitle(),25,Color.WHITE,true);page.addView(title);
        TextView subtitle=text("AuraPlayer • On device",14,muted,false);page.addView(subtitle);
        SeekBar seek=new SeekBar(this);seek.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));LinearLayout.LayoutParams sk=new LinearLayout.LayoutParams(-1,dp(48));sk.topMargin=dp(30);page.addView(seek,sk);
        TextView timing=text("",12,muted,false);page.addView(timing);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean u){}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){playback.seekTo(b.getProgress());}});
        LinearLayout controls=row();controls.setGravity(Gravity.CENTER);
        TextView prev=button("⏮",33),play=button("❚❚",40),next=button("⏭",33);
        controls.addView(prev,new LinearLayout.LayoutParams(0,dp(90),1));controls.addView(play,new LinearLayout.LayoutParams(0,dp(90),1));controls.addView(next,new LinearLayout.LayoutParams(0,dp(90),1));page.addView(controls);
        prev.setOnClickListener(v->{playback.previous();title.setText(playback.currentTitle());});
        next.setOnClickListener(v->{playback.next();title.setText(playback.currentTitle());});
        play.setOnClickListener(v->{playback.toggle();play.setText(playback.isPlaying()?"❚❚":"▶");updateMini();});
        Runnable progress=new Runnable(){public void run(){if(!d.isShowing())return;int duration=playback.duration(),position=playback.position();seek.setMax(Math.max(duration,1));seek.setProgress(position);timing.setText(time(position)+"                                      "+time(duration));title.setText(playback.currentTitle());play.setText(playback.isPlaying()?"❚❚":"▶");handler.postDelayed(this,500);}};
        d.setContentView(page);if(d.getWindow()!=null)d.getWindow().setLayout(-1,-1);d.show();d.getWindow().setLayout(-1,-1);handler.post(progress);
    }
    private String time(int ms){int s=Math.max(0,ms)/1000;return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==11&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)load();else render();}
    @Override protected void onDestroy(){handler.removeCallbacks(ticker);if(bound)unbindService(connection);super.onDestroy();}
}
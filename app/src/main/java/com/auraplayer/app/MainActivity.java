package com.auraplayer.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.AudioManager;
import android.os.*;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import static android.view.ViewGroup.LayoutParams.*;

public class MainActivity extends Activity {
    static final int WHITE=Color.WHITE,SOFT=0xffc7c5d4,PURPLE=0xffd5bcff,PANEL=0xff252430;
    final Handler main=new Handler(Looper.getMainLooper());
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final ArrayList<Track> library=new ArrayList<>();
    final TextView[] tabs=new TextView[4];
    List<Track> shown=Collections.emptyList();
    Map<String,List<Track>> groups=Collections.emptyMap();
    int section,sort,revision,visibleSection;
    Artwork art;
    SharedPreferences prefs;
    PlaybackService service;
    AudioManager sound;
    boolean bound,dragging,volumeDrag,restore;
    FrameLayout root;
    LinearLayout home,mini,page;
    ScrollView player;
    TextView status,miniTitle,miniArtist,title,artist,elapsed,remaining,format,repeat;
    ImageView miniCover,cover;
    Glyph smallPlay,play,heart;
    EditText search;
    ListView list;
    SeekBar seek,volume;
    Track displayed;
    final String permission=Build.VERSION.SDK_INT>=33?Manifest.permission.READ_MEDIA_AUDIO:Manifest.permission.READ_EXTERNAL_STORAGE;
    final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName n,IBinder b){
            service=((PlaybackService.LocalBinder)b).service();refresh();
            if(restore&&service.current!=null)expand();restore=false;
        }
        public void onServiceDisconnected(ComponentName n){service=null;collapse();}
    };
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    LinearLayout box(boolean horizontal){
        LinearLayout l=new LinearLayout(this);l.setOrientation(horizontal?0:1);
        l.setGravity(horizontal?Gravity.CENTER_VERTICAL:Gravity.CENTER_HORIZONTAL);return l;
    }
    LinearLayout.LayoutParams lp(int w,int h,float weight){
        return new LinearLayout.LayoutParams(w>0?dp(w):w,h>0?dp(h):h,weight);
    }
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    GradientDrawable shape(int c,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(dp(r));return g;
    }
    TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);t.setGravity(Gravity.CENTER_VERTICAL);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);return t;
    }
    Glyph button(LinearLayout l,String key,int size,int side,String name,Runnable run){
        Glyph g=new Glyph(this,key,size,name);l.addView(g,lp(side,side,0));
        g.setOnClickListener(v->run.run());return g;
    }
    ImageView image(){
        ImageView i=new ImageView(this);i.setClipToOutline(true);return i;
    }
    void gap(LinearLayout l,int h){l.addView(new Space(this),lp(1,h,0));}
    void flex(LinearLayout l){l.addView(new Space(this),lp(0,1,1));}
    public void onCreate(Bundle b){
        super.onCreate(b);
        restore=b!=null&&b.getBoolean("expanded");
        prefs=getSharedPreferences("aura",MODE_PRIVATE);sort=prefs.getInt("sort",0);
        art=new Artwork(this);sound=getSystemService(AudioManager.class);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        root=new FrameLayout(this);root.setBackgroundColor(0xff101016);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,in)->{
                Insets x=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(x.left,x.top,x.right,x.bottom);return in;
            });
        }
        buildHome();buildPlayer();setContentView(root);
        bound=bindService(new Intent(this,PlaybackService.class),connection,BIND_AUTO_CREATE);
        if(checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED)scan();
        else requestPermissions(Build.VERSION.SDK_INT>=33?new String[]{permission,Manifest.permission.POST_NOTIFICATIONS}:new String[]{permission},7);
    }
    public void onRequestPermissionsResult(int r,String[] p,int[] grants){
        super.onRequestPermissionsResult(r,p,grants);
        if(r==7&&grants.length>0&&grants[0]==0)scan();
        else status.setText("Нажми, чтобы разрешить доступ к музыке");
    }
    void buildHome(){
        home=box(false);pad(home,16,6);root.addView(home);
        LinearLayout header=box(true);
        header.addView(label("Медиатека",30,WHITE,true),lp(0,62,1));
        button(header,"sort",24,48,"Сортировка",()->new AlertDialog.Builder(this)
            .setTitle("Сортировка").setSingleChoiceItems(new String[]{"По названию","По исполнителю","Сначала новые","По длительности"},sort,(d,n)->{
                sort=n;prefs.edit().putInt("sort",n).apply();d.dismiss();filter();
            }).show());
        home.addView(header);
        search=new EditText(this);search.setHint("Поиск музыки");search.setTextSize(16);search.setTextColor(WHITE);
        search.setHintTextColor(SOFT);search.setSingleLine();search.setBackground(shape(PANEL,16));pad(search,16,0);
        home.addView(search,lp(-1,46,0));
        search.addTextChangedListener(new TextWatcher(){
            public void onTextChanged(CharSequence s,int a,int b,int c){main.removeCallbacks(debounce);main.postDelayed(debounce,160);}
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable e){}
        });
        gap(home,12);LinearLayout nav=box(true);
        String[] names={"Треки","Альбомы","Артисты","Любимые"};
        for(int i=0;i<4;i++){
            final int n=i;
            TextView tab=tabs[i]=label(names[i],13,SOFT,true);tab.setGravity(Gravity.CENTER);
            tab.setOnClickListener(v->{section=n;filter();});nav.addView(tab,lp(0,40,1));
        }
        home.addView(nav);styleTabs();
        status=label("Читаю медиатеку…",13,SOFT,false);
        status.setOnClickListener(v->{
            if(checkSelfPermission(permission)==0)scan();
            else startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));
        });
        home.addView(status,lp(-1,36,0));
        list=new ListView(this);list.setDivider(null);list.setAdapter(adapter);
        list.setOnItemClickListener((parent,v,i,id)->{
            if(service==null||i>=shown.size())return;
            Track t=shown.get(i);
            if(visibleSection==1||visibleSection==2)service.select(groups.get(group(t,visibleSection)),0);
            else service.select(shown,i);
            expand();
        });
        home.addView(list,lp(-1,0,1));
        mini=box(true);mini.setBackground(shape(PANEL,20));pad(mini,10,8);
        miniCover=image();mini.addView(miniCover,lp(48,48,0));
        LinearLayout details=box(false);pad(details,10,0);
        details.addView(miniTitle=label("",15,WHITE,true),lp(-1,-2,0));
        details.addView(miniArtist=label("",13,SOFT,false),lp(-1,-2,0));
        mini.addView(details,lp(0,-2,1));
        smallPlay=button(mini,"play",22,48,"Пуск или пауза",this::toggle);
        button(mini,"next",22,46,"Следующий трек",()->step(1));
        mini.setOnClickListener(v->expand());mini.setVisibility(View.GONE);home.addView(mini);
    }
    void scan(){
        status.setText("Читаю медиатеку…");
        worker.execute(()->{
            List<Track> result=new ArrayList<>();
            String[] fields={"_id","title","artist","album","album_id","date_added","duration","_display_name"};
            try(Cursor c=getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,fields,"is_music!=0",null,null)){
                if(c==null)throw new IllegalStateException();
                while(c.moveToNext()&&!Thread.currentThread().isInterrupted())result.add(new Track(c));
            }catch(Exception e){main.post(()->status.setText("Не удалось прочитать музыку. Повторить"));return;}
            library.clear();library.addAll(result);
            main.post(()->{if(!isDestroyed())filter();});
        });
    }
    void styleTabs(){
        for(int i=0;i<4;i++){
            tabs[i].setBackground(shape(i==section?0xff403653:0,16));
            tabs[i].setTextColor(i==section?PURPLE:SOFT);
        }
    }
    final Runnable debounce=this::filter;
    String group(Track t,int s){return s==1?String.valueOf(t.albumId):t.artist;}
    void filter(){
        styleTabs();int token=++revision,s=section,order=sort;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        list.setEnabled(false);
        worker.execute(()->{
            List<Track> matches=new ArrayList<>();
            for(Track t:library)if(t.search.contains(q)&&(s!=3||prefs.getBoolean("fav"+t.id,false)))matches.add(t);
            matches.sort((a,b)->{
                int diff=order==1?a.artist.compareToIgnoreCase(b.artist):order==2?Long.compare(b.added,a.added):
                    order==3?Integer.compare(b.duration,a.duration):0;
                return diff==0?a.title.compareToIgnoreCase(b.title):diff;
            });
            Map<String,List<Track>> map=new LinkedHashMap<>();
            List<Track> result=new ArrayList<>();
            if(s==1||s==2){
                for(Track t:matches)map.computeIfAbsent(group(t,s),k->new ArrayList<>()).add(t);
                for(List<Track> g:map.values())result.add(g.get(0));
                if(order==0)result.sort((a,b)->s==1?a.album.compareToIgnoreCase(b.album):a.artist.compareToIgnoreCase(b.artist));
            }else result.addAll(matches);
            main.post(()->{
                if(token!=revision||isDestroyed())return;
                visibleSection=s;shown=result;groups=map;adapter.notifyDataSetChanged();list.setSelection(0);list.setEnabled(true);
                status.setText(result.isEmpty()?(s==3?"Здесь появятся любимые треки":"Музыка не найдена"):"Всего  ·  "+result.size());
            });
        });
    }
    class Row extends LinearLayout{
        ImageView thumb=image();
        TextView first=label("",16,WHITE,true),second=label("",13,SOFT,false),end=label("",12,SOFT,false);
        Row(){
            super(MainActivity.this);setGravity(Gravity.CENTER_VERTICAL);pad(this,2,8);
            addView(thumb,lp(52,52,0));LinearLayout info=box(false);pad(info,12,0);
            info.addView(first,lp(-1,-2,0));info.addView(second,lp(-1,-2,0));
            addView(info,lp(0,-2,1));addView(end);
        }
    }
    final BaseAdapter adapter=new BaseAdapter(){
        public int getCount(){return shown.size();}
        public Track getItem(int i){return shown.get(i);}
        public long getItemId(int i){return getItem(i).id;}
        public View getView(int i,View v,ViewGroup parent){
            Row r=v==null?new Row():(Row)v;
            Track t=getItem(i);int s=visibleSection;
            r.first.setText(s==1?t.album:s==2?t.artist:t.title);
            r.second.setText(s==2?"Треков  ·  "+groups.get(t.artist).size():t.artist);
            r.end.setText(s==1||s==2?"›":time(t.duration));
            art.load(r.thumb,t,null);return r;
        }
    };
    SeekBar slider(){
        SeekBar b=new SeekBar(this);
        b.setProgressTintList(ColorStateList.valueOf(WHITE));
        b.setProgressBackgroundTintList(ColorStateList.valueOf(0x49ffffff));
        b.setThumbTintList(ColorStateList.valueOf(WHITE));pad(b,9,0);return b;
    }
    void buildPlayer(){
        player=new ScrollView(this);player.setFillViewport(true);player.setVerticalScrollBarEnabled(false);
        page=box(false);pad(page,24,6);player.addView(page);root.addView(player);
        player.setVisibility(View.GONE);
        LinearLayout bar=box(true);
        button(bar,"down",24,48,"Свернуть",this::collapse);
        TextView brand=label("A U R A",12,SOFT,true);brand.setGravity(Gravity.CENTER);
        bar.addView(brand,lp(0,48,1));
        button(bar,"more",19,48,"О треке",()->{
            Track t=displayed;
            if(t!=null)new AlertDialog.Builder(this).setTitle(t.title).setMessage(t.artist+"\n"+t.album+"\n"+t.format+"   "+time(t.duration))
                .setPositiveButton("Закрыть",null).show();
        });
        page.addView(bar);
        FrameLayout well=new FrameLayout(this);
        cover=image();cover.setElevation(dp(10));cover.setContentDescription("Обложка. Смахни влево или вправо для смены трека");
        well.addView(cover,new FrameLayout.LayoutParams(dp(180),dp(180),Gravity.CENTER));
        well.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int edge=Math.min(dp(490),Math.min(r-l,b-t-dp(14)));
            if(edge>0&&cover.getLayoutParams().width!=edge)
                cover.setLayoutParams(new FrameLayout.LayoutParams(edge,edge,Gravity.CENTER));
        });
        page.addView(well,lp(-1,202,1));
        cover.setOnClickListener(v->toggle());
        cover.setOnTouchListener(new View.OnTouchListener(){
            float x,y; boolean horizontal;
            public boolean onTouch(View v,MotionEvent e){
                float dx=e.getRawX()-x,dy=e.getRawY()-y;
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        x=e.getRawX();y=e.getRawY();horizontal=false;return true;
                    case MotionEvent.ACTION_MOVE:
                        if(Math.abs(dx)>dp(10)&&Math.abs(dx)>Math.abs(dy)*1.4f){
                            horizontal=true;v.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        if(horizontal){v.setTranslationX(dx*.32f);v.setAlpha(Math.max(.55f,1-Math.abs(dx)/v.getWidth()));}
                        return true;
                    case MotionEvent.ACTION_UP:
                        if(Math.abs(dx)>dp(48)&&Math.abs(dx)>Math.abs(dy)*1.4f)step(dx<0?1:-1);
                        else if(Math.abs(dx)<dp(9)&&Math.abs(dy)<dp(9))v.performClick();
                    case MotionEvent.ACTION_CANCEL:
                        v.animate().translationX(0).alpha(1).setDuration(155).start();return true;
                }
                return true;
            }
        });
        gap(page,18);
        LinearLayout meta=box(true),names=box(false);
        title=label("",24,WHITE,true);artist=label("",17,SOFT,false);
        names.addView(title,lp(-1,-2,0));names.addView(artist,lp(-1,-2,0));meta.addView(names,lp(0,-2,1));
        heart=button(meta,"heart",23,48,"Избранное",()->{
            if(displayed==null)return;
            boolean fav=!heart.isSelected();heart.setSelected(fav);heart.invalidate();
            prefs.edit().putBoolean("fav"+displayed.id,fav).apply();if(section==3)filter();
        });
        heart.setBackground(shape(0x20ffffff,24));page.addView(meta);
        gap(page,12);seek=slider();page.addView(seek,lp(-1,40,0));
        LinearLayout timing=box(true);elapsed=label("",13,SOFT,false);remaining=label("",13,SOFT,false);
        format=label("",11,WHITE,true);format.setBackground(shape(0x20ffffff,7));pad(format,9,3);
        remaining.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        timing.addView(elapsed,lp(0,24,1));timing.addView(format);timing.addView(remaining,lp(0,24,1));page.addView(timing);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            Track target;
            public void onStartTrackingTouch(SeekBar b){dragging=true;target=displayed;}
            public void onProgressChanged(SeekBar b,int p,boolean user){if(user)times(p,b.getMax());}
            public void onStopTrackingTouch(SeekBar b){
                dragging=false;if(service!=null&&target==service.current)service.seek(b.getProgress());
            }
        });
        gap(page,20);
        LinearLayout transport=box(true);flex(transport);
        button(transport,"prev",31,60,"Предыдущий трек",()->step(-1));flex(transport);
        play=button(transport,"play",32,74,"Пуск или пауза",this::toggle);play.setBackground(shape(0x30ffffff,37));
        flex(transport);button(transport,"next",31,60,"Следующий трек",()->step(1));flex(transport);
        page.addView(transport);gap(page,15);
        LinearLayout volumeRow=box(true);
        button(volumeRow,"speaker",20,40,"Без звука",()->{try{sound.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_TOGGLE_MUTE,0);}catch(SecurityException ignored){}});
        volume=slider();volume.setMax(sound.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        volume.setEnabled(!sound.isVolumeFixed());volumeRow.addView(volume,lp(0,44,1));page.addView(volumeRow);
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){volumeDrag=true;}
            public void onProgressChanged(SeekBar b,int p,boolean user){
                if(user)try{sound.setStreamVolume(AudioManager.STREAM_MUSIC,p,0);}catch(SecurityException ignored){}
            }
            public void onStopTrackingTouch(SeekBar b){volumeDrag=false;}
        });
        LinearLayout footer=box(true);repeat=label("Повтор трека",14,SOFT,true);
        repeat.setOnClickListener(v->{if(service!=null){service.repeat=!service.repeat;refresh();}});
        footer.addView(repeat,lp(0,52,1));
        TextView queue=label("Очередь",14,WHITE,true);queue.setOnClickListener(v->queueDialog());footer.addView(queue);
        button(footer,"queue",21,48,"Очередь",this::queueDialog);page.addView(footer);
    }
    void queueDialog(){
        if(service==null)return;
        List<Track> snapshot=service.queue;
        ArrayAdapter<Track> items=new ArrayAdapter<Track>(this,android.R.layout.simple_list_item_1,snapshot){
            public View getView(int i,View v,ViewGroup parent){
                TextView t=(TextView)super.getView(i,v,parent);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);
                t.setText(getItem(i).title);t.setTextColor(getItem(i)==displayed?PURPLE:WHITE);return t;
            }
        };
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Очередь").setAdapter(items,(d,i)->{
            if(service!=null)service.select(snapshot,i);
        }).show();
        dialog.getListView().setSelection(service.index);
    }
    void expand(){
        if(service==null||service.current==null)return;
        getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
        home.setVisibility(View.GONE);player.setVisibility(View.VISIBLE);player.scrollTo(0,0);refresh();
    }
    void collapse(){home.setVisibility(View.VISIBLE);player.setVisibility(View.GONE);}
    public void onBackPressed(){if(player.getVisibility()==View.VISIBLE)collapse();else super.onBackPressed();}
    void step(int delta){if(service!=null){service.step(delta);refresh();}}
    void toggle(){if(service!=null)service.toggle();}
    String time(int ms){int s=Math.max(0,ms)/1000;return s/60+":"+(s%60<10?"0":"")+s%60;}
    void times(int p,int d){elapsed.setText(time(p));remaining.setText("−"+time(d-p));}
    int blend(int a,int b,float t){
        return Color.rgb((int)(Color.red(a)*(1-t)+Color.red(b)*t),(int)(Color.green(a)*(1-t)+Color.green(b)*t),(int)(Color.blue(a)*(1-t)+Color.blue(b)*t));
    }
    void refresh(){
        PlaybackService s=service;if(s==null||s.current==null)return;
        Track t=s.current;
        if(displayed!=t){
            displayed=t;mini.setVisibility(View.VISIBLE);
            title.setText(t.title);miniTitle.setText(t.title);artist.setText(t.artist);miniArtist.setText(t.artist);
            heart.setSelected(prefs.getBoolean("fav"+t.id,false));heart.invalidate();
            art.load(miniCover,t,null);
            art.load(cover,t,c->{
                player.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{blend(0xff17172a,c,.26f),blend(0xff28233c,c,.39f),0xff141321}));
            });
        }
        String icon=s.playing?"pause":"play";play.icon(icon);smallPlay.icon(icon);
        if(player.getVisibility()!=View.VISIBLE)return;
        repeat.setTextColor(s.repeat?PURPLE:SOFT);repeat.setText(s.repeat?"↻  Повтор включён":"↻  Повтор трека");
        format.setText(s.loading?"Загрузка…":t.format);
        format.setVisibility(format.length()==0?View.INVISIBLE:View.VISIBLE);
        if(!dragging){
            seek.setEnabled(!s.loading&&s.duration>0);
            seek.setMax(Math.max(1,s.duration));seek.setProgress(s.position);times(s.position,s.duration);
        }
        if(!volumeDrag)volume.setProgress(sound.getStreamVolume(AudioManager.STREAM_MUSIC));
    }
    final Runnable tick=new Runnable(){public void run(){refresh();main.postDelayed(this,350);}};
    public void onStart(){super.onStart();main.post(tick);}
    public void onStop(){main.removeCallbacks(tick);super.onStop();}
    protected void onSaveInstanceState(Bundle b){b.putBoolean("expanded",player.getVisibility()==View.VISIBLE);super.onSaveInstanceState(b);}
    protected void onDestroy(){
        revision++;main.removeCallbacksAndMessages(null);worker.shutdownNow();art.close();
        if(bound)unbindService(connection);super.onDestroy();
    }
}

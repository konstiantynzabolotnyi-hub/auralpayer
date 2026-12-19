package com.auraplayer.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.util.*;

public class MainActivity extends Activity {
    private final ArrayList<Uri> uris = new ArrayList<>();
    private final ArrayList<String> titles = new ArrayList<>();
    private final ArrayList<String> artists = new ArrayList<>();
    private final ArrayList<Integer> filtered = new ArrayList<>();
    private LinearLayout list;
    private TextView now;
    private PlaybackService playback;
    private boolean bound;
    private final ServiceConnection connection = new ServiceConnection() {
        public void onServiceConnected(ComponentName name, IBinder binder) { playback = ((PlaybackService.LocalBinder) binder).getService(); bound = true; refreshNow(); }
        public void onServiceDisconnected(ComponentName name) { bound = false; playback = null; }
    };
    private TextView label(String text, int size) {
        TextView t = new TextView(this); t.setText(text); t.setTextSize(size); t.setTextColor(Color.rgb(25,25,29)); t.setPadding(18, 14, 18, 14); return t;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Color.rgb(249,249,251));
        TextView title = label("Aura  ·  Library", 29); title.setTypeface(null, 1); root.addView(title);
        EditText search = new EditText(this); search.setSingleLine(true); search.setHint("Search songs or artists"); root.addView(search);
        ScrollView scroll = new ScrollView(this); list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        now = label("Nothing playing", 16); root.addView(now);
        LinearLayout controls = new LinearLayout(this); controls.setGravity(Gravity.CENTER);
        Button prev = new Button(this); prev.setText("◀◀"); controls.addView(prev);
        Button play = new Button(this); play.setText("▶ / ❚❚"); controls.addView(play);
        Button next = new Button(this); next.setText("▶▶"); controls.addView(next);
        root.addView(controls); setContentView(root);
        prev.setOnClickListener(v -> { if (bound) { playback.previous(); refreshNow(); } });
        play.setOnClickListener(v -> { if (bound) { playback.toggle(); refreshNow(); } });
        next.setOnClickListener(v -> { if (bound) { playback.next(); refreshNow(); } });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { filter(s.toString()); }
            public void afterTextChanged(Editable e) {}
        });
        startService(new Intent(this, PlaybackService.class));
        bindService(new Intent(this, PlaybackService.class), connection, BIND_AUTO_CREATE);
        String perm = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE;
        if (checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{perm}, 10); else loadSongs();
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 10 && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) loadSongs();
        else list.addView(label("Allow audio access in Android settings to see your music.", 16));
    }
    private void loadSongs() {
        uris.clear(); titles.clear(); artists.clear();
        Uri base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String[] cols = {MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST};
        try (Cursor c = getContentResolver().query(base, cols, MediaStore.Audio.Media.IS_MUSIC + " != 0", null, MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC")) {
            if (c != null) while (c.moveToNext()) {
                uris.add(android.content.ContentUris.withAppendedId(base, c.getLong(0)));
                titles.add(c.getString(1) == null ? "Unknown track" : c.getString(1));
                artists.add(c.getString(2) == null ? "Unknown artist" : c.getString(2));
            }
        } catch (SecurityException e) { list.addView(label("Cannot read audio library: permission denied.", 16)); return; }
        filter("");
    }
    private void filter(String q) {
        filtered.clear(); String needle = q.toLowerCase(Locale.ROOT);
        for (int i=0; i<titles.size(); i++) if ((titles.get(i)+" "+artists.get(i)).toLowerCase(Locale.ROOT).contains(needle)) filtered.add(i);
        list.removeAllViews();
        if (filtered.isEmpty()) list.addView(label("No local music found", 16));
        for (int pos=0; pos<filtered.size(); pos++) {
            final int selected = pos, original = filtered.get(pos);
            TextView item = label(titles.get(original)+"\n"+artists.get(original), 17);
            item.setOnClickListener(v -> {
                if (!bound) return;
                ArrayList<Uri> queue = new ArrayList<>(); ArrayList<String> names = new ArrayList<>();
                for (int idx : filtered) { queue.add(uris.get(idx)); names.add(titles.get(idx)); }
                playback.playList(queue, names, selected); refreshNow();
            });
            list.addView(item);
        }
    }
    private void refreshNow() { now.setText(bound ? playback.currentTitle() : "Nothing playing"); }
    @Override protected void onDestroy() { if (bound) unbindService(connection); super.onDestroy(); }
}

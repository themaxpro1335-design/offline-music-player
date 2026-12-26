package com.example.offlinemusic;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import java.util.ArrayList;

public class MainActivity extends Activity {
    private static final int REQUEST_AUDIO = 100;
    private final ArrayList<Song> songs = new ArrayList<>();
    private MediaPlayer player;
    private TextView nowPlaying;
    private Button playButton;
    private int currentIndex = -1;

    private static class Song {
        long id;
        String title;
        String artist;
        Song(long id, String title, String artist) {
            this.id = id;
            this.title = title;
            this.artist = artist;
        }
        @Override public String toString() {
            return title + "\n" + artist;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(22, 28, 22, 18);
        page.setBackgroundColor(0xFF101010);

        TextView heading = new TextView(this);
        heading.setText("МУЗЫКА");
        heading.setTextColor(0xFFFFD600);
        heading.setTextSize(27);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(4, 8, 4, 18);
        page.addView(heading);

        TextView subtitle = new TextView(this);
        subtitle.setText("ТВОЯ МУЗЫКА • ОФЛАЙН");
        subtitle.setTextColor(0xFFAAAAAA);
        subtitle.setTextSize(12);
        subtitle.setPadding(4, 0, 4, 18);
        page.addView(subtitle);

        ListView list = new ListView(this);
        list.setDividerHeight(1);
        list.setBackgroundColor(0xFF181818);
        list.setSelector(android.R.color.darker_gray);
        page.addView(list, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        nowPlaying = new TextView(this);
        nowPlaying.setText("Выбери песню");
        nowPlaying.setTextColor(0xFFFFFFFF);
        nowPlaying.setTextSize(15);
        nowPlaying.setPadding(8, 16, 8, 12);
        page.addView(nowPlaying);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        playButton = new Button(this);
        playButton.setText("▶  ВОСПРОИЗВЕСТИ");
        playButton.setTextColor(0xFF101010);
        playButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFFFD600));
        controls.addView(playButton);
        page.addView(controls);

        setContentView(page);

        list.setOnItemClickListener((parent, view, position, id) -> playSong(position));
        playButton.setOnClickListener(v -> togglePlayback());

        if (hasAudioPermission()) {
            loadSongs(list);
        } else {
            requestAudioPermission();
        }
    }

    private boolean hasAudioPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            return checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED;
        }
        return Build.VERSION.SDK_INT < 23 ||
                checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestAudioPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.READ_MEDIA_AUDIO}, REQUEST_AUDIO);
        } else if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, REQUEST_AUDIO);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_AUDIO && grantResults.length > 0 &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            ListView list = findListView((android.view.ViewGroup) findViewById(android.R.id.content));
            if (list != null) loadSongs(list);
        } else {
            Toast.makeText(this, "Нужно разрешение для чтения музыки", Toast.LENGTH_LONG).show();
        }
    }

    private ListView findListView(android.view.ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ListView) return (ListView) child;
            if (child instanceof android.view.ViewGroup) {
                ListView found = findListView((android.view.ViewGroup) child);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void loadSongs(ListView list) {
        songs.clear();
        Uri collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String[] projection = {
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST
        };
        String selection = MediaStore.Audio.Media.IS_MUSIC + " != 0";
        try (Cursor cursor = getContentResolver().query(
                collection, projection, selection, null,
                MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC")) {
            if (cursor != null) {
                int idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
                int titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
                int artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
                while (cursor.moveToNext()) {
                    songs.add(new Song(cursor.getLong(idCol),
                            cursor.getString(titleCol),
                            cursor.getString(artistCol)));
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось загрузить музыку", Toast.LENGTH_LONG).show();
        }

        ArrayAdapter<Song> adapter = new ArrayAdapter<Song>(this,
                android.R.layout.simple_list_item_2, android.R.id.text1, songs) {
            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                View row = super.getView(position, convertView, parent);
                TextView title = row.findViewById(android.R.id.text1);
                TextView artist = row.findViewById(android.R.id.text2);
                title.setTextColor(0xFFFFFFFF);
                artist.setTextColor(0xFFAAAAAA);
                title.setTextSize(16);
                artist.setTextSize(12);
                row.setBackgroundColor(0xFF181818);
                return row;
            }
        };
        list.setAdapter(adapter);
        if (songs.isEmpty()) {
            nowPlaying.setText("Музыка не найдена. Добавь MP3-файлы на телефон.");
        } else {
            nowPlaying.setText("Найдено песен: " + songs.size());
        }
    }

    private void playSong(int index) {
        if (index < 0 || index >= songs.size()) return;
        try {
            if (player != null) {
                player.release();
                player = null;
            }
            Song song = songs.get(index);
            Uri uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song.id);
            player = new MediaPlayer();
            player.setDataSource(this, uri);
            player.setOnCompletionListener(mp -> {
                if (currentIndex + 1 < songs.size()) playSong(currentIndex + 1);
                else {
                    playButton.setText("▶  ВОСПРОИЗВЕСТИ");
                }
            });
            player.prepare();
            player.start();
            currentIndex = index;
            nowPlaying.setText("СЕЙЧАС ИГРАЕТ\n" + song.title + " — " + song.artist);
            playButton.setText("Ⅱ  ПАУЗА");
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось воспроизвести файл", Toast.LENGTH_SHORT).show();
        }
    }

    private void togglePlayback() {
        if (player == null) {
            if (!songs.isEmpty()) playSong(0);
            return;
        }
        if (player.isPlaying()) {
            player.pause();
            playButton.setText("▶  ПРОДОЛЖИТЬ");
        } else {
            player.start();
            playButton.setText("Ⅱ  ПАУЗА");
        }
    }

    @Override
    protected void onDestroy() {
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }
}

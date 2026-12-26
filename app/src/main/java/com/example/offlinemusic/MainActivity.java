package com.example.offlinemusic;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQUEST_AUDIO = 100;
    private static final int BG = Color.rgb(8, 8, 11);
    private static final int PANEL = Color.rgb(27, 25, 32);
    private static final int YELLOW = Color.rgb(255, 214, 0);
    private static final int MUTED = Color.rgb(166, 162, 176);

    private final ArrayList<Song> songs = new ArrayList<>();
    private MediaPlayer player;
    private TextView currentTitle, currentArtist, playPause, elapsed, duration;
    private TextView songsCount;
    private LinearLayout recentList;
    private int currentIndex = -1;
    private boolean userSeeking;

    private static class Song {
        long id;
        String title;
        String artist;
        Song(long id, String title, String artist) {
            this.id = id;
            this.title = title == null || title.trim().isEmpty() ? "Без названия" : title;
            this.artist = artist == null || artist.trim().isEmpty() ? "Неизвестный исполнитель" : artist;
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Window w = getWindow();
        w.setStatusBarColor(BG);
        w.setNavigationBarColor(Color.BLACK);
        if (Build.VERSION.SDK_INT >= 29) {
            w.setNavigationBarContrastEnforced(false);
            w.setStatusBarContrastEnforced(false);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(18), dp(8), dp(18), dp(8));

        // Keep all app controls inside the safe area. Android's own triangle/circle/square stay below the app.
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            root.setPadding(dp(18), top + dp(8), dp(18), bottom + dp(8));
            return insets;
        });

        root.addView(makeHeader(), new LinearLayout.LayoutParams(-1, dp(68)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(8), 0, dp(12));
        content.addView(makeHero());
        content.addView(sectionTitle("Моя музыка", "›"));
        content.addView(makeLibraryTiles());
        content.addView(sectionTitle("Недавно добавленные", "›"));
        recentList = new LinearLayout(this);
        recentList.setOrientation(LinearLayout.HORIZONTAL);
        recentList.setGravity(Gravity.TOP);
        content.addView(recentList);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        root.addView(makePlayerCard(), new LinearLayout.LayoutParams(-1, dp(166)));
        root.addView(makeBottomNav(), new LinearLayout.LayoutParams(-1, dp(66)));
        setContentView(root);
        root.requestApplyInsets();

        if (hasAudioPermission()) loadSongs();
        else requestAudioPermission();
    }

    private View makeHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = label("♫", 38, YELLOW, true);
        logo.setGravity(Gravity.CENTER);
        header.addView(logo, new LinearLayout.LayoutParams(dp(54), -1));
        LinearLayout name = new LinearLayout(this);
        name.setOrientation(LinearLayout.VERTICAL);
        name.setPadding(dp(8), 0, 0, 0);
        name.addView(label("ТрекБокс", 25, Color.WHITE, true));
        name.addView(label("Офлайн  •  Моя музыка", 12, MUTED, false));
        header.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        TextView search = label("⌕", 32, Color.WHITE, false);
        search.setGravity(Gravity.CENTER);
        header.addView(search, new LinearLayout.LayoutParams(dp(42), dp(52)));
        TextView settings = label("⚙", 27, Color.WHITE, false);
        settings.setGravity(Gravity.CENTER);
        header.addView(settings, new LinearLayout.LayoutParams(dp(42), dp(52)));
        return header;
    }

    private View makeHero() {
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(22), dp(18), dp(18), dp(18));
        hero.setBackground(gradient(new int[]{0xFF18264D, 0xFF101426, 0xFF30203A}, dp(24), GradientDrawable.Orientation.BL_TR));
        TextView title = label("Твоя музыка\\nвсегда с тобой", 25, Color.WHITE, true);
        hero.addView(title);
        TextView heart = label("♡", 42, YELLOW, true);
        hero.addView(heart);
        TextView sub = label("Слушай свои песни где угодно", 12, 0xFFD4D0E0, false);
        hero.addView(sub);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(158));
        lp.bottomMargin = dp(18);
        hero.setElevation(dp(2));
        View wrap = hero;
        wrap.setClipToOutline(true);
        wrap.setLayoutParams(lp);
        return wrap;
    }

    private View sectionTitle(String title, String arrow) {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(dp(2), dp(3), dp(2), dp(8));
        TextView t = label(title, 21, Color.WHITE, true);
        line.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        line.addView(label(arrow, 28, Color.WHITE, false));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(4);
        return line;
    }

    private View makeLibraryTiles() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, dp(16));
        row.addView(tile("♫", "Все песни", "Загрузка с телефона"), new LinearLayout.LayoutParams(0, dp(76), 1));
        View gap = new View(this);
        row.addView(gap, new LinearLayout.LayoutParams(dp(10), 1));
        row.addView(tile("♡", "Избранное", "Твои любимые треки"), new LinearLayout.LayoutParams(0, dp(76), 1));
        return row;
    }

    private View tile(String icon, String title, String subtitle) {
        LinearLayout tile = new LinearLayout(this);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(12), dp(8), dp(8), dp(8));
        tile.setBackground(rounded(PANEL, dp(18)));
        TextView symbol = label(icon, 31, YELLOW, true);
        symbol.setGravity(Gravity.CENTER);
        tile.addView(symbol, new LinearLayout.LayoutParams(dp(42), -1));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(6), 0, 0, 0);
        words.addView(label(title, 14, Color.WHITE, true));
        TextView small = label(subtitle, 9, MUTED, false);
        words.addView(small);
        tile.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        tile.addView(label("›", 26, MUTED, false));
        return tile;
    }

    private void refreshRecent() {
        recentList.removeAllViews();
        if (songs.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(12), dp(10), dp(12), dp(12));
            empty.setBackground(rounded(PANEL, dp(18)));
            empty.addView(label("♫", 32, YELLOW, true));
            empty.addView(label("Музыка пока не найдена", 14, Color.WHITE, true));
            empty.addView(label("Скачай MP3 на телефон — ТрекБокс найдёт его", 11, MUTED, false));
            recentList.addView(empty, new LinearLayout.LayoutParams(-1, dp(112)));
            return;
        }
        int count = Math.min(3, songs.size());
        for (int i = 0; i < count; i++) {
            final int index = i;
            Song song = songs.get(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(0, 0, dp(8), 0);
            TextView art = label(i == 1 ? "♛" : "♫", 42, YELLOW, true);
            art.setGravity(Gravity.CENTER);
            art.setBackground(gradient(new int[]{0xFF342A20, 0xFF171522}, dp(15), GradientDrawable.Orientation.TL_BR));
            card.addView(art, new LinearLayout.LayoutParams(-1, dp(88)));
            TextView title = label(song.title, 12, Color.WHITE, true);
            title.setMaxLines(1);
            card.addView(title);
            TextView artist = label(song.artist, 10, MUTED, false);
            artist.setMaxLines(1);
            card.addView(artist);
            card.setOnClickListener(v -> playSong(index));
            recentList.addView(card, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }

    private View makePlayerCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(10), dp(12), dp(8));
        card.setBackground(gradient(new int[]{0xFF211D28, 0xFF141318}, dp(22), GradientDrawable.Orientation.TL_BR));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView art = label("♫", 27, YELLOW, true);
        art.setGravity(Gravity.CENTER);
        art.setBackground(rounded(0xFF30291F, dp(12)));
        top.addView(art, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.VERTICAL);
        track.setPadding(dp(10), 0, 0, 0);
        currentTitle = label("Выбери свою песню", 14, Color.WHITE, true);
        currentArtist = label("Твои треки будут здесь", 11, MUTED, false);
        track.addView(currentTitle);
        track.addView(currentArtist);
        top.addView(track, new LinearLayout.LayoutParams(0, -2, 1));
        TextView favorite = label("♡", 28, YELLOW, true);
        top.addView(favorite);
        card.addView(top);

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setGravity(Gravity.CENTER_VERTICAL);
        timeRow.addView(label("●━━━━━━━━━━━━━━━━━━━━", 10, YELLOW, false), new LinearLayout.LayoutParams(0, dp(20), 1));
        card.addView(timeRow);
        LinearLayout times = new LinearLayout(this);
        times.setGravity(Gravity.CENTER_VERTICAL);
        elapsed = label("0:00", 10, MUTED, false);
        duration = label("0:00", 10, MUTED, false);
        times.addView(elapsed, new LinearLayout.LayoutParams(0, -2, 1));
        times.addView(duration);
        card.addView(times);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        TextView previous = control("⇤", 23);
        previous.setOnClickListener(v -> { if (!songs.isEmpty()) playSong(Math.max(0, currentIndex - 1)); });
        controls.addView(previous, new LinearLayout.LayoutParams(0, dp(42), 1));
        playPause = control("▶", 25);
        playPause.setTextColor(BG);
        playPause.setBackground(rounded(YELLOW, dp(50)));
        controls.addView(playPause, new LinearLayout.LayoutParams(dp(48), dp(42)));
        playPause.setOnClickListener(v -> togglePlayback());
        TextView next = control("⇥", 23);
        next.setOnClickListener(v -> { if (!songs.isEmpty()) playSong(Math.min(songs.size() - 1, currentIndex + 1)); });
        controls.addView(next, new LinearLayout.LayoutParams(0, dp(42), 1));
        card.addView(controls);
        return card;
    }

    private View makeBottomNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER);
        nav.setPadding(0, dp(5), 0, 0);
        nav.addView(navItem("⌂", "Главная", true), new LinearLayout.LayoutParams(0, -1, 1));
        nav.addView(navItem("☷", "Плейлисты", false), new LinearLayout.LayoutParams(0, -1, 1));
        nav.addView(navItem("♡", "Избранное", false), new LinearLayout.LayoutParams(0, -1, 1));
        nav.addView(navItem("♙", "Профиль", false), new LinearLayout.LayoutParams(0, -1, 1));
        return nav;
    }

    private View navItem(String icon, String title, boolean selected) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.addView(label(icon, 23, selected ? YELLOW : MUTED, true));
        item.addView(label(title, 10, selected ? YELLOW : MUTED, selected));
        return item;
    }

    private TextView control(String value, int size) {
        TextView t = label(value, size, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private GradientDrawable gradient(int[] colors, int radius, GradientDrawable.Orientation orientation) {
        GradientDrawable d = new GradientDrawable(orientation, colors);
        d.setCornerRadius(radius);
        return d;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private boolean hasAudioPermission() {
        if (Build.VERSION.SDK_INT >= 33)
            return checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED;
        return Build.VERSION.SDK_INT < 23 ||
                checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestAudioPermission() {
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(new String[]{Manifest.permission.READ_MEDIA_AUDIO}, REQUEST_AUDIO);
        else if (Build.VERSION.SDK_INT >= 23)
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, REQUEST_AUDIO);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQUEST_AUDIO && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED)
            loadSongs();
        else if (requestCode == REQUEST_AUDIO)
            Toast.makeText(this, "Разреши доступ к музыке в настройках телефона", Toast.LENGTH_LONG).show();
    }

    private void loadSongs() {
        songs.clear();
        Uri collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String[] projection = {MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST};
        String selection = MediaStore.Audio.Media.IS_MUSIC + " != 0";
        try (Cursor cursor = getContentResolver().query(collection, projection, selection, null,
                MediaStore.Audio.Media.DATE_ADDED + " DESC")) {
            if (cursor != null) {
                int id = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
                int title = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
                int artist = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
                while (cursor.moveToNext())
                    songs.add(new Song(cursor.getLong(id), cursor.getString(title), cursor.getString(artist)));
            }
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось прочитать музыку", Toast.LENGTH_LONG).show();
        }
        refreshRecent();
        if (songsCount != null) songsCount.setText(songs.size() + " треков");
        if (!songs.isEmpty() && currentIndex < 0)
            currentTitle.setText("Найдено песен: " + songs.size());
    }

    private void playSong(int index) {
        if (index < 0 || index >= songs.size()) return;
        try {
            if (player != null) { player.release(); player = null; }
            Song song = songs.get(index);
            Uri uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song.id);
            player = new MediaPlayer();
            player.setDataSource(this, uri);
            player.setOnCompletionListener(mp -> {
                if (currentIndex + 1 < songs.size()) playSong(currentIndex + 1);
                else playPause.setText("▶");
            });
            player.prepare();
            player.start();
            currentIndex = index;
            currentTitle.setText(song.title);
            currentArtist.setText(song.artist);
            playPause.setText("Ⅱ");
            updateTimes();
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось воспроизвести эту песню", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateTimes() {
        if (player == null) return;
        int pos = player.getCurrentPosition() / 1000;
        int len = player.getDuration() / 1000;
        elapsed.setText(String.format(Locale.getDefault(), "%d:%02d", pos / 60, pos % 60));
        duration.setText(String.format(Locale.getDefault(), "%d:%02d", len / 60, len % 60));
    }

    private void togglePlayback() {
        if (player == null) {
            if (!songs.isEmpty()) playSong(0);
            else Toast.makeText(this, "Сначала добавь MP3 на телефон", Toast.LENGTH_SHORT).show();
            return;
        }
        if (player.isPlaying()) {
            player.pause();
            playPause.setText("▶");
        } else {
            player.start();
            playPause.setText("Ⅱ");
        }
        updateTimes();
    }

    @Override protected void onDestroy() {
        if (player != null) { player.release(); player = null; }
        super.onDestroy();
    }
}
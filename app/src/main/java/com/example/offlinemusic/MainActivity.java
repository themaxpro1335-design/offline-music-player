package com.example.offlinemusic;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.content.Intent;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int REQUEST_AUDIO = 100;
    private static final int BG = 0xFF07152F, PANEL = 0xCC14294A;
    private static final int YELLOW = Color.rgb(255,214,0), MUTED = Color.rgb(166,162,176);
    private final ArrayList<Song> songs = new ArrayList<>();
    private final Set<Long> favorites = new HashSet<>(), playlist = new HashSet<>();
    private MediaPlayer player;
    private int currentIndex = -1;
    private String screen = "Главная";
    private LinearLayout root, content, playerCard, nav;
    private TextView currentTitle, currentArtist, playPause, countLabel;
    private SeekBar seek;
    private EditText searchBox;
    private final Handler handler = new Handler();
    private boolean changingSeek = false;
    private static final String SUPABASE_URL = "https://nqbnhsbioqfmlqnkqxug.supabase.co";
    private static final String SUPABASE_KEY = "sb_publishable_fd7rcODxRDlqtKbm9WFzIg_s13O0N42";
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private String artistGroup = "";
    private String artistNickname = "";
    private boolean artistSignedIn = false;

    private static class Song {
        long id; String title, artist;
        Song(long id, String title, String artist) {
            this.id=id;
            this.title=(title==null || title.trim().isEmpty())?"Без названия":title;
            this.artist=(artist==null || artist.trim().isEmpty() || artist.equals("<unknown>"))?"Неизвестный исполнитель":artist;
        }
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(Color.BLACK);
        if (Build.VERSION.SDK_INT >= 29) {
            getWindow().setNavigationBarContrastEnforced(false);
            getWindow().setStatusBarContrastEnforced(false);
        }
        for (String id : getPreferences(0).getStringSet("favorites", new HashSet<>())) { try { favorites.add(Long.parseLong(id)); } catch (Exception ignored) {} }
        for (String id : getPreferences(0).getStringSet("playlist", new HashSet<>())) { try { playlist.add(Long.parseLong(id)); } catch (Exception ignored) {} }
        artistGroup=getPreferences(0).getString("artist_group","");
        artistNickname=getPreferences(0).getString("artist_nickname","");
        artistSignedIn=!artistGroup.isEmpty()&&!artistNickname.isEmpty();
        buildShell();
        if (hasPermission()) loadSongs(); else requestPermission();
    }

    private void buildShell() {
        root = new LinearLayout(this); root.setOrientation(1); root.setBackgroundColor(Color.TRANSPARENT);
        root.setPadding(dp(16),dp(5),dp(16),dp(4));
        root.addView(makeHeader(), new LinearLayout.LayoutParams(-1,dp(62)));
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(false); scroll.setClipToPadding(false);
        content = new LinearLayout(this); content.setOrientation(1); content.setPadding(0,dp(8),0,dp(12));
        scroll.addView(content); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        playerCard = makePlayer(); root.addView(playerCard,new LinearLayout.LayoutParams(-1,dp(126)));
        nav = makeNav(); root.addView(nav,new LinearLayout.LayoutParams(-1,dp(58)));
        FrameLayout stage = new FrameLayout(this);
        stage.addView(new WinterBackdrop(this), new FrameLayout.LayoutParams(-1,-1));
        stage.addView(root, new FrameLayout.LayoutParams(-1,-1));
        setContentView(stage); showScreen("Главная");
    }

    private View makeHeader() {
        LinearLayout h=new LinearLayout(this); h.setGravity(Gravity.CENTER_VERTICAL);
        TextView icon=label("🎧",30,Color.WHITE,true); icon.setGravity(Gravity.CENTER); icon.setBackground(gradient(new int[]{0xFF35B9FF,0xFF4659D9},dp(16))); h.addView(icon,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout brand=new LinearLayout(this); brand.setOrientation(1); brand.setPadding(dp(7),0,0,0);
        brand.addView(label("ТрекБокс",24,Color.WHITE,true)); brand.addView(label("ТВОЯ МУЗЫКА • ОФЛАЙН",9,MUTED,true));
        h.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        TextView refresh=label("↻",28,YELLOW,true); refresh.setGravity(Gravity.CENTER); refresh.setOnClickListener(v->{loadSongs();toast("Библиотека обновлена");});
        h.addView(refresh,new LinearLayout.LayoutParams(dp(42),dp(48)));
        return h;
    }

    private void showScreen(String name) {
        screen=name; content.removeAllViews();
        if ("Главная".equals(name)) showHome();
        else if ("Все песни".equals(name)) showLibrary("");
        else if ("Поиск".equals(name)) showSearch();
        else if ("Избранное".equals(name)) showFavorites();
        else if ("Плейлисты".equals(name)) showPlaylist();
        else if ("Мои песни".equals(name)) showMySongs();
        else showProfile();
        updateNav();
    }

    private void showHome() {
        LinearLayout hero=panel(); hero.setPadding(dp(18),dp(17),dp(18),dp(16));
        hero.setBackground(gradient(new int[]{0xE6224774,0xE6102448,0xE60B1732},dp(22)));
        hero.addView(label("ТВОЯ МУЗЫКА. ТВОИ ПРАВИЛА.",11,YELLOW,true));
        hero.addView(label("Включай любимое",25,Color.WHITE,true));
        hero.addView(label("Вся музыка с телефона — в одном месте.",13,0xFFE0DCE6,false));
        TextView open=action("Открыть все песни  ›"); open.setOnClickListener(v->showScreen("Все песни"));
        hero.addView(open); content.addView(hero,marginBottom(0,dp(16)));
        content.addView(section("Моя музыка"));
        LinearLayout row=new LinearLayout(this);
        row.addView(tile("🎧","Все песни",songs.size()+" треков",()->showScreen("Все песни")),new LinearLayout.LayoutParams(0,dp(88),1));
        row.addView(space(dp(9)));
        row.addView(tile("💜","Избранное",favorites.size()+" треков",()->showScreen("Избранное")),new LinearLayout.LayoutParams(0,dp(88),1));
        content.addView(row,marginBottom(0,dp(9)));
        LinearLayout row2=new LinearLayout(this);
        row2.addView(tile("💿","Плейлист",playlist.size()+" треков",()->showScreen("Плейлисты")),new LinearLayout.LayoutParams(0,dp(88),1));
        row2.addView(space(dp(9)));
        row2.addView(tile("🔍","Поиск","Найти песню",()->showScreen("Поиск")),new LinearLayout.LayoutParams(0,dp(88),1));
        content.addView(row2,marginBottom(0,dp(18)));
        content.addView(section("Недавно добавленные"));
        addSongRows(new ArrayList<>(songs.subList(0,Math.min(5,songs.size()))),false);
        if(songs.isEmpty()) emptyState("♫","Музыка пока не найдена","Добавь MP3 в память телефона и нажми ↻ сверху.");
    }

    private void showLibrary(String query) {
        content.addView(section("Все песни"));
        content.addView(label(songs.size()+" треков на устройстве",12,MUTED,false));
        addSongRows(filter(songs,query),true);
        if(songs.isEmpty()) emptyState("♫","Пока пусто","Скачай MP3 на телефон и обнови библиотеку.");
    }

    private void showSearch() {
        content.addView(section("Поиск музыки"));
        searchBox=new EditText(this); searchBox.setSingleLine(true); searchBox.setTextColor(Color.WHITE);
        searchBox.setHintTextColor(MUTED); searchBox.setHint("Название песни или исполнитель…");
        searchBox.setTextSize(15); searchBox.setPadding(dp(15),0,dp(15),0); searchBox.setBackground(rounded(PANEL,dp(16)));
        content.addView(searchBox,new LinearLayout.LayoutParams(-1,dp(52)));
        LinearLayout results=new LinearLayout(this); results.setOrientation(1); content.addView(results);
        searchBox.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int before,int count){results.removeAllViews(); addRowsInto(results,filter(songs,s.toString()),true);}
            public void afterTextChanged(android.text.Editable e){}
        });
        addRowsInto(results,songs,true);
        searchBox.requestFocus();
    }

    private void showFavorites() {
        content.addView(section("Избранное"));
        content.addView(label("Треки, которые ты отметил сердечком",12,MUTED,false));
        ArrayList<Song> list=new ArrayList<>(); for(Song s:songs) if(favorites.contains(s.id)) list.add(s);
        addSongRows(list,true);
        if(list.isEmpty()) emptyState("♡","Здесь пока пусто","Нажимай на сердечко рядом с песней, чтобы сохранить её.");
    }

    private void showPlaylist() {
        content.addView(section("Мой плейлист"));
        content.addView(label("Добавляй сюда песни кнопкой ＋ в списке треков.",12,MUTED,false));
        ArrayList<Song> list=new ArrayList<>(); for(Song s:songs) if(playlist.contains(s.id)) list.add(s);
        addSongRows(list,true);
        if(list.isEmpty()) emptyState("▤","Плейлист пуст","Открой «Все песни» и нажми ＋ рядом с нужным треком.");
    }

    private void showMySongs() {
        content.addView(section("Мои песни (моей группы)"));
        LinearLayout card=panel();
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(18),dp(24),dp(18),dp(24));
        TextView icon=label("♫",42,YELLOW,true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(rounded(0xFF302718,dp(40)));
        card.addView(icon,new LinearLayout.LayoutParams(dp(76),dp(76)));
        card.addView(label("Музыка моей группы",17,Color.WHITE,true));
        card.addView(label("Здесь будут твои опубликованные песни и альбомы.",12,MUTED,false));
        content.addView(card,marginBottom(0,dp(14)));
        emptyState("♫","Публикаций пока нет","После создания аккаунта исполнителя здесь появятся твои песни и альбомы.");
    }

    private void showProfile() {
        content.addView(section("Профиль"));
        LinearLayout card=panel(); card.setGravity(Gravity.CENTER); card.setPadding(dp(18),dp(24),dp(18),dp(24));
        TextView avatar=label("♫",42,YELLOW,true); avatar.setGravity(Gravity.CENTER); avatar.setBackground(rounded(0xFF302718,dp(40)));
        card.addView(avatar,new LinearLayout.LayoutParams(dp(76),dp(76)));
        card.addView(label(artistSignedIn?artistGroup:"Мой ТрекБокс",17,Color.WHITE,true));
        card.addView(label(artistSignedIn?"Исполнитель: "+artistNickname:"Слушай музыку без регистрации",12,MUTED,false));
        content.addView(card,marginBottom(0,dp(14)));
        if(!artistSignedIn) {
            TextView register=action("♫  Стать исполнителем"); register.setGravity(Gravity.CENTER);
            register.setBackground(rounded(PANEL,dp(14))); register.setPadding(dp(14),dp(15),dp(14),dp(15));
            register.setOnClickListener(v->showArtistAuthDialog()); content.addView(register,marginBottom(0,dp(12)));
            content.addView(label("Аккаунт нужен только для публикации музыки. Слушать песни можно без регистрации.",12,MUTED,false));
        } else {
            TextView publish=action("＋  Опубликовать песню"); publish.setOnClickListener(v->toast("Форма публикации будет подключена следующим этапом.")); content.addView(publish);
            TextView album=action("▤  Опубликовать альбом"); album.setOnClickListener(v->toast("Форма альбома будет подключена следующим этапом.")); content.addView(album);
            TextView logout=action("Выйти из аккаунта исполнителя");
            logout.setOnClickListener(v->{artistSignedIn=false;artistGroup="";artistNickname="";getPreferences(0).edit().remove("artist_group").remove("artist_nickname").apply();showScreen("Профиль");});
            content.addView(logout,marginBottom(0,dp(14)));
        }
        content.addView(infoRow("Всего песен на телефоне",String.valueOf(songs.size())));
        content.addView(infoRow("В избранном",String.valueOf(favorites.size())));
        content.addView(infoRow("В моём плейлисте",String.valueOf(playlist.size())));
        TextView rescan=action("↻  Обновить музыкальную библиотеку"); rescan.setOnClickListener(v->{loadSongs();showScreen("Профиль");});
        content.addView(rescan,marginBottom(0,dp(12)));
        content.addView(label("ТрекБокс • версия 1.3",11,MUTED,false));
    }

    private void showArtistAuthDialog() {
        LinearLayout form=new LinearLayout(this); form.setOrientation(1); form.setPadding(dp(8),dp(6),dp(8),dp(2));
        EditText group=new EditText(this); group.setSingleLine(true); group.setTextColor(Color.WHITE); group.setHintTextColor(MUTED);
        group.setHint("Имя исполнителя или группы"); group.setBackground(rounded(PANEL,dp(12))); group.setPadding(dp(12),0,dp(12),0);
        form.addView(group,new LinearLayout.LayoutParams(-1,dp(52)));
        EditText nickname=new EditText(this); nickname.setSingleLine(true); nickname.setTextColor(Color.WHITE); nickname.setHintTextColor(MUTED);
        nickname.setHint("Псевдоним исполнителя"); nickname.setBackground(rounded(PANEL,dp(12))); nickname.setPadding(dp(12),0,dp(12),0);
        form.addView(nickname,marginBottom(dp(10),dp(8)));
        EditText password=new EditText(this); password.setSingleLine(true); password.setTextColor(Color.WHITE); password.setHintTextColor(MUTED);
        password.setHint("Пароль (не менее 8 символов)"); password.setInputType(129); password.setBackground(rounded(PANEL,dp(12))); password.setPadding(dp(12),0,dp(12),0);
        form.addView(password,marginBottom(dp(10),dp(8)));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Аккаунт исполнителя").setView(form).setNegativeButton("Закрыть",null).create();
        LinearLayout buttons=new LinearLayout(this); buttons.setOrientation(1);
        TextView register=action("Создать аккаунт исполнителя"), login=action("У меня уже есть аккаунт");
        buttons.addView(register); buttons.addView(login); form.addView(buttons);
        register.setOnClickListener(v->{String g=group.getText().toString().trim(),n=nickname.getText().toString().trim(),p=password.getText().toString();if(!validArtistCredentials(g,n,p))return;dialog.dismiss();artistAuth(g,n,p,true);});
        login.setOnClickListener(v->{String g=group.getText().toString().trim(),n=nickname.getText().toString().trim(),p=password.getText().toString();if(!validArtistCredentials(g,n,p))return;dialog.dismiss();artistAuth(g,n,p,false);});
        dialog.show();
    }

    private boolean validArtistCredentials(String group,String nickname,String password) {
        if(group.length()<2||nickname.length()<2){toast("Укажи имя группы и псевдоним (минимум 2 символа)");return false;}
        if(password.length()<8){toast("Пароль должен содержать минимум 8 символов");return false;}
        return true;
    }

    private void artistAuth(String group,String nickname,String password,boolean register) {
        toast(register?"Создаём аккаунт исполнителя…":"Выполняем вход…");
        network.execute(()->{
            HttpURLConnection connection=null;
            try {
                URL url=new URL(SUPABASE_URL+"/rest/v1/rpc/"+(register?"register_artist":"login_artist"));
                connection=(HttpURLConnection)url.openConnection(); connection.setRequestMethod("POST");
                connection.setConnectTimeout(15000); connection.setReadTimeout(15000); connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type","application/json"); connection.setRequestProperty("apikey",SUPABASE_KEY);
                connection.setRequestProperty("Authorization","Bearer "+SUPABASE_KEY);
                JSONObject body=new JSONObject(); body.put("p_group_name",group); body.put("p_nickname",nickname); body.put("p_password",password);
                try(OutputStream out=connection.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
                int code=connection.getResponseCode(); InputStream stream=(code>=200&&code<300)?connection.getInputStream():connection.getErrorStream();
                StringBuilder response=new StringBuilder();
                if(stream!=null)try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null)response.append(line);}
                if(code>=200&&code<300) {
                    JSONObject json=new JSONObject(response.toString()); String g=json.optString("group_name",group),n=json.optString("nickname",nickname);
                    runOnUiThread(()->{artistGroup=g;artistNickname=n;artistSignedIn=true;getPreferences(0).edit().putString("artist_group",g).putString("artist_nickname",n).apply();showScreen("Профиль");toast(register?"Аккаунт исполнителя создан!":"Вход выполнен!");});
                } else {
                    String message="Серверная настройка ещё не применена.";
                    try{JSONObject json=new JSONObject(response.toString());message=json.optString("message",json.optString("details",json.optString("hint",message)));}catch(Exception ignored){}
                    final String error=message;runOnUiThread(()->toast(error));
                }
            } catch(Exception ex){runOnUiThread(()->toast("Ошибка подключения. Проверь интернет."));}
            finally{if(connection!=null)connection.disconnect();}
        });
    }

    private void showMySongs() {
        content.addView(section("Мои песни"));
        if(!artistSignedIn){emptyState("♫","Сначала стань исполнителем","Создай аккаунт в профиле, чтобы управлять публикациями.");TextView go=action("Перейти в профиль  ›");go.setOnClickListener(v->showScreen("Профиль"));content.addView(go);return;}
        LinearLayout card=panel();card.setPadding(dp(16),dp(16),dp(16),dp(16));card.addView(label(artistGroup,18,Color.WHITE,true));card.addView(label("Псевдоним: "+artistNickname,12,MUTED,false));content.addView(card,marginBottom(0,dp(12)));
        emptyState("♫","Публикаций пока нет","Здесь будут песни и альбомы твоей группы.");
    }

    private void addSongRows(ArrayList<Song> list,boolean actions){addRowsInto(content,list,actions);}
    private void addRowsInto(LinearLayout target,ArrayList<Song> list,boolean actions) {
        for(Song s:list) {
            LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(8),dp(7),dp(5),dp(7));
            row.setBackground(rounded(PANEL,dp(14)));
            TextView art=label("♫",23,YELLOW,true); art.setGravity(Gravity.CENTER); art.setBackground(gradient(new int[]{0xFF45300D,0xFF242033},dp(12)));
            row.addView(art,new LinearLayout.LayoutParams(dp(46),dp(46)));
            LinearLayout text=new LinearLayout(this); text.setOrientation(1); text.setPadding(dp(10),0,dp(4),0);
            TextView title=label(s.title,14,Color.WHITE,true); title.setMaxLines(1);
            TextView artist=label(s.artist,11,MUTED,false); artist.setMaxLines(1);
            text.addView(title); text.addView(artist); row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
            TextView fav=label(favorites.contains(s.id)?"♥":"♡",24,YELLOW,true); fav.setGravity(Gravity.CENTER);
            fav.setOnClickListener(v->{toggleFavorite(s);fav.setText(favorites.contains(s.id)?"♥":"♡");});
            row.addView(fav,new LinearLayout.LayoutParams(dp(34),dp(46)));
            if(actions) {
                TextView add=label(playlist.contains(s.id)?"✓":"＋",22,YELLOW,true); add.setGravity(Gravity.CENTER);
                add.setOnClickListener(v->{if(playlist.contains(s.id)){playlist.remove(s.id);toast("Удалено из плейлиста");}else{playlist.add(s.id);toast("Добавлено в плейлист");}saveSets();add.setText(playlist.contains(s.id)?"✓":"＋");});
                row.addView(add,new LinearLayout.LayoutParams(dp(34),dp(46)));
            }
            TextView more=label("⋮",25,Color.WHITE,true); more.setGravity(Gravity.CENTER);
            more.setOnClickListener(v->{showSongMenu(s,more);});
            row.addView(more,new LinearLayout.LayoutParams(dp(30),dp(46)));
            row.setOnClickListener(v->playSong(songs.indexOf(s)));
            target.addView(row,marginBottom(0,dp(7)));
        }
    }

    private void showSongMenu(Song song, View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add("♫  Текст песни");
        menu.getMenu().add(playlist.contains(song.id) ? "✓  Убрать из плейлиста" : "＋  Добавить в плейлист");
        menu.getMenu().add(favorites.contains(song.id) ? "♥  Убрать из избранного" : "♡  Добавить в избранное");
        menu.getMenu().add("↗  Поделиться песней");
        menu.setOnMenuItemClickListener(item -> {
            String action = item.getTitle().toString();
            if (action.contains("Текст песни")) {
                showLyrics(song);
            } else if (action.contains("плейлиста")) {
                if (playlist.contains(song.id)) { playlist.remove(song.id); toast("Убрано из плейлиста"); }
                else { playlist.add(song.id); toast("Добавлено в плейлист"); }
                saveSets(); showScreen(screen);
            } else if (action.contains("избранного")) {
                toggleFavorite(song); showScreen(screen);
            } else if (action.contains("Поделиться")) {
                Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("text/plain");
                share.putExtra(Intent.EXTRA_TEXT, song.title + " — " + song.artist + "\nСлушаю в ТрекБоксе");
                startActivity(Intent.createChooser(share, "Поделиться песней"));
            }
            return true;
        });
        menu.show();
    }

    private void showLyrics(Song song) {
        String key = "lyrics_" + song.id;
        EditText text = new EditText(this);
        text.setText(getPreferences(0).getString(key, ""));
        text.setHint("Вставь сюда текст песни…");
        text.setTextColor(Color.WHITE);
        text.setHintTextColor(MUTED);
        text.setGravity(Gravity.TOP | Gravity.START);
        text.setMinLines(7);
        text.setPadding(dp(14), dp(12), dp(14), dp(12));
        text.setBackground(rounded(PANEL, dp(12)));
        new AlertDialog.Builder(this)
            .setTitle("Текст песни")
            .setMessage(song.title + " • " + song.artist)
            .setView(text)
            .setPositiveButton("Сохранить", (dialog, which) -> {
                getPreferences(0).edit().putString(key, text.getText().toString()).apply();
                toast("Текст песни сохранён");
            })
            .setNegativeButton("Закрыть", null)
            .show();
    }

    private void toggleFavorite(Song s){if(favorites.contains(s.id))favorites.remove(s.id);else favorites.add(s.id);saveSets();}
    private ArrayList<Song> filter(ArrayList<Song> source,String q) {
        ArrayList<Song> out=new ArrayList<>(); String needle=q.toLowerCase(Locale.ROOT).trim();
        for(Song s:source) if(s.title.toLowerCase(Locale.ROOT).contains(needle)||s.artist.toLowerCase(Locale.ROOT).contains(needle))out.add(s);
        return out;
    }

    private LinearLayout makePlayer() {
        LinearLayout card=panel(); card.setPadding(dp(11),dp(8),dp(11),dp(7));
        LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
        TextView art=label("♫",25,YELLOW,true); art.setGravity(Gravity.CENTER); art.setBackground(rounded(0xFF352A18,dp(11)));
        row.addView(art,new LinearLayout.LayoutParams(dp(43),dp(43)));
        LinearLayout names=new LinearLayout(this); names.setOrientation(1); names.setPadding(dp(9),0,0,0);
        currentTitle=label("Выбери песню",13,Color.WHITE,true); currentArtist=label("ТрекБокс • офлайн",10,MUTED,false);
        names.addView(currentTitle); names.addView(currentArtist); row.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        TextView prev=control("|◀",19); prev.setOnClickListener(v->previous()); row.addView(prev);
        playPause=control("▶",20); playPause.setTextColor(BG); playPause.setBackground(rounded(YELLOW,dp(30))); playPause.setGravity(Gravity.CENTER);
        playPause.setOnClickListener(v->togglePlayback()); row.addView(playPause,new LinearLayout.LayoutParams(dp(42),dp(42)));
        TextView next=control("▶|",19); next.setOnClickListener(v->next()); row.addView(next);
        card.addView(row);
        seek=new SeekBar(this); seek.setMax(1000); seek.setProgressTintList(android.content.res.ColorStateList.valueOf(YELLOW)); seek.setThumbTintList(android.content.res.ColorStateList.valueOf(YELLOW));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean user){if(user&&player!=null&&player.getDuration()>0)currentTitle.setText(songs.get(currentIndex).title);}
            public void onStartTrackingTouch(SeekBar b){changingSeek=true;}
            public void onStopTrackingTouch(SeekBar b){if(player!=null&&player.getDuration()>0)player.seekTo((int)(player.getDuration()*b.getProgress()/1000f));changingSeek=false;}
        });
        card.addView(seek,new LinearLayout.LayoutParams(-1,dp(22)));
        return card;
    }

    private LinearLayout makeNav() {
        LinearLayout bar=new LinearLayout(this); bar.setGravity(Gravity.CENTER);
        String[] names={"Главная","Плейлисты","Избранное","Мои песни","Профиль","Поиск"};
        String[] icons={"⌂","▤","♡","♫","♙","⌕"};
        for(int i=0;i<names.length;i++){final String n=names[i];LinearLayout item=new LinearLayout(this);item.setOrientation(1);item.setGravity(Gravity.CENTER);
            item.addView(label(icons[i],21,Color.WHITE,true));item.addView(label(names[i],9,MUTED,false));item.setOnClickListener(v->showScreen(n));bar.addView(item,new LinearLayout.LayoutParams(0,-1,1));}
        return bar;
    }
    private void updateNav(){if(nav==null)return;String[] names={"Главная","Плейлисты","Избранное","Мои песни","Профиль","Поиск"};String[] icons={"⌂","▤","♡","♫","♙","⌕"};nav.removeAllViews();
        for(int i=0;i<names.length;i++){final String n=names[i];boolean sel=screen.equals(n);LinearLayout item=new LinearLayout(this);item.setOrientation(1);item.setGravity(Gravity.CENTER);
            item.addView(label(icons[i],21,sel?YELLOW:MUTED,true));item.addView(label(names[i],9,sel?YELLOW:MUTED,sel));item.setOnClickListener(v->showScreen(n));nav.addView(item,new LinearLayout.LayoutParams(0,-1,1));}
    }

    private void loadSongs() {
        songs.clear(); Uri uri=MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String[] projection={MediaStore.Audio.Media._ID,MediaStore.Audio.Media.TITLE,MediaStore.Audio.Media.ARTIST};
        String order=MediaStore.Audio.Media.DATE_ADDED+" DESC";
        try(Cursor c=getContentResolver().query(uri,projection,null,null,order)){
            if(c!=null){int id=c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID),t=c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE),a=c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
                while(c.moveToNext())songs.add(new Song(c.getLong(id),c.getString(t),c.getString(a)));}
        }catch(Exception e){toast("Не удалось прочитать музыку");}
        favorites.retainAll(ids()); playlist.retainAll(ids()); saveSets();
        if(content!=null)showScreen(screen);
    }
    private Set<Long> ids(){Set<Long> x=new HashSet<>();for(Song s:songs)x.add(s.id);return x;}
    private void saveSets(){Set<String> f=new HashSet<>(),p=new HashSet<>();for(Long x:favorites)f.add(String.valueOf(x));for(Long x:playlist)p.add(String.valueOf(x));
        getPreferences(0).edit().putStringSet("favorites",f).putStringSet("playlist",p).apply();}
    private boolean hasPermission(){if(Build.VERSION.SDK_INT>=33)return checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO)==PackageManager.PERMISSION_GRANTED;return Build.VERSION.SDK_INT<23||checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;}
    private void requestPermission(){if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{Manifest.permission.READ_MEDIA_AUDIO},REQUEST_AUDIO);else if(Build.VERSION.SDK_INT>=23)requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},REQUEST_AUDIO);}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==REQUEST_AUDIO&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)loadSongs();else toast("Разреши доступ к аудиофайлам в настройках телефона");}

    private void playSong(int index){if(index<0||index>=songs.size())return;try{
        if(player!=null){player.release();player=null;}Song s=songs.get(index);Uri u=ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,s.id);
        player=new MediaPlayer();player.setDataSource(this,u);player.setOnCompletionListener(mp->next());player.prepare();player.start();currentIndex=index;
        currentTitle.setText(s.title);currentArtist.setText(s.artist);playPause.setText("Ⅱ");seek.setProgress(0);handler.removeCallbacks(ticker);handler.post(ticker);
    }catch(Exception e){toast("Не удалось воспроизвести песню");}}
    private final Runnable ticker=new Runnable(){public void run(){if(player!=null&&player.isPlaying()&&!changingSeek){int d=player.getDuration();if(d>0)seek.setProgress((int)(player.getCurrentPosition()*1000L/d));}handler.postDelayed(this,500);}};
    private void togglePlayback(){if(player==null){if(!songs.isEmpty())playSong(0);else toast("Сначала добавь MP3 на телефон");return;}if(player.isPlaying()){player.pause();playPause.setText("▶");}else{player.start();playPause.setText("Ⅱ");handler.removeCallbacks(ticker);handler.post(ticker);}}
    private void next(){if(!songs.isEmpty())playSong((currentIndex+1+ songs.size())%songs.size());}
    private void previous(){if(player!=null&&player.getCurrentPosition()>3000)player.seekTo(0);else if(!songs.isEmpty())playSong((currentIndex<=0?songs.size()-1:currentIndex-1));}

    private LinearLayout panel(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setBackground(gradient(new int[]{0xD91B3B63,0xD9102442},dp(18)));return l;}
    private View tile(String ic,String title,String sub,Runnable action){LinearLayout l=panel();l.setPadding(dp(11),dp(9),dp(7),dp(8));TextView a=label(ic,27,Color.WHITE,true);a.setGravity(Gravity.CENTER);int[] colors=title.equals("Все песни")?new int[]{0xFF36B9F6,0xFF315EDB}:title.equals("Избранное")?new int[]{0xFFFF6C9B,0xFF9B55DB}:title.equals("Плейлист")?new int[]{0xFF36D4D0,0xFF2868C9}:new int[]{0xFFFFC45B,0xFFEA7A35};a.setBackground(gradient(colors,dp(14)));l.addView(a,new LinearLayout.LayoutParams(dp(46),dp(42)));TextView name=label(title,14,Color.WHITE,true);name.setPadding(0,dp(4),0,0);l.addView(name);l.addView(label(sub,10,0xFFD4E5FF,false));l.setOnClickListener(v->action.run());return l;}
    private View section(String s){TextView t=label(s,21,Color.WHITE,true);t.setPadding(dp(2),dp(5),0,dp(9));return t;}
    private void emptyState(String ic,String title,String desc){LinearLayout e=panel();e.setGravity(Gravity.CENTER);e.setPadding(dp(16),dp(22),dp(16),dp(22));e.addView(label(ic,34,YELLOW,true));e.addView(label(title,16,Color.WHITE,true));e.addView(label(desc,12,MUTED,false));content.addView(e,marginBottom(0,dp(10)));}
    private TextView action(String s){TextView t=label(s,14,YELLOW,true);t.setPadding(0,dp(12),0,0);return t;}
    private View infoRow(String a,String b){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);l.setPadding(dp(14),dp(13),dp(14),dp(13));l.setBackground(rounded(PANEL,dp(13)));l.addView(label(a,14,Color.WHITE,true),new LinearLayout.LayoutParams(0,-2,1));l.addView(label(b,14,YELLOW,true));return l;}
    private View space(int w){View v=new View(this);v.setLayoutParams(new LinearLayout.LayoutParams(w,1));return v;}
    private LinearLayout.LayoutParams marginBottom(int top,int bottom){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=top;p.bottomMargin=bottom;return p;}
    private TextView control(String s,int z){TextView t=label(s,z,Color.WHITE,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(8),0,dp(8),0);return t;}
    private TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private class WinterBackdrop extends View {
        private final Paint p = new Paint(3);
        WinterBackdrop(Context c){super(c);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c); float w=getWidth(),h=getHeight();
            c.drawColor(0xFF07152F);
            p.setColor(0xFF0D2850); c.drawCircle(w*.52f,h*.18f,w*.62f,p);
            p.setColor(0xFFB8D9FF); for(int i=0;i<42;i++){float x=((i*73)%997)/997f*w;float y=((i*137)%911)/911f*h*.68f;float r=(i%3==0)?dp(1.5f):dp(0.8f);c.drawCircle(x,y,r,p);}
            p.setColor(0xFF102B50); for(int side=0;side<2;side++){float x=side==0?0:w; for(int i=0;i<7;i++){float baseY=h*(.34f+i*.095f);float width=w*(.12f+i*.012f);Path tree=new Path();tree.moveTo(x,baseY-width*.95f);tree.lineTo(x+(side==0?width:-width),baseY+width*.55f);tree.lineTo(x,baseY+width*.3f);tree.lineTo(x+(side==0?width*.72f:-width*.72f),baseY+width*1.25f);tree.lineTo(x,baseY+width*.95f);tree.close();c.drawPath(tree,p);}}
            p.setColor(0xFF173B65); for(int i=0;i<9;i++){float x=(i*127%997)/997f*w;float y=h*(.52f+(i%4)*.1f);Path t=new Path();t.moveTo(x,y-dp(72));t.lineTo(x-dp(34),y+dp(12));t.lineTo(x+dp(34),y+dp(12));t.close();c.drawPath(t,p);}
            p.setColor(0xFFDAEFFF); p.setStrokeWidth(dp(1.2f)); for(int i=0;i<65;i++){float x=((i*151+29)%991)/991f*w;float y=((i*83+17)%977)/977f*h;float r=dp(1.2f+(i%3)*.5f);c.drawCircle(x,y,r,p);if(i%5==0){c.drawLine(x-r*2,y,x+r*2,y,p);c.drawLine(x,y-r*2,x,y+r*2,p);}}
            p.setColor(0xFF071A32); c.drawRect(0,h*.88f,w,h,p);
        }
    }
    private GradientDrawable rounded(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(r);return d;}
    private GradientDrawable gradient(int[] c,int r){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.BL_TR,c);d.setCornerRadius(r);return d;}
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override protected void onDestroy(){handler.removeCallbacks(ticker);if(player!=null){player.release();player=null;}super.onDestroy();}
}
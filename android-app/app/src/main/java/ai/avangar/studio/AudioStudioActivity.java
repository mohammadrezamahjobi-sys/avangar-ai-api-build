package ai.avangar.studio;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;

public class AudioStudioActivity extends Activity {
    private static final int BG=Color.rgb(16,18,29), PANEL=Color.rgb(35,39,57), CYAN=Color.rgb(53,214,208);
    private static final int PICK_AUDIO=7301, MAX_TRACKS=8;
    private final ArrayList<AudioTrack> tracks=new ArrayList<>();
    private final Handler handler=new Handler();
    private LinearLayout trackList;
    private TextView status, masterLabel;
    private SeekBar masterVolume;
    private Button playButton, stopButton;
    private boolean preparing=false, playing=false;
    private int readyCount=0;
    private float masterGain=1f;

    private static class AudioTrack {
        Uri uri;
        String name;
        MediaPlayer player;
        float gain=1f;
        TextView title, volumeText;
        SeekBar volume;
        Button remove;
        boolean prepared=false;
        AudioTrack(Uri u,String n){uri=u;name=n;}
    }

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(20,23,39));
        getWindow().setNavigationBarColor(BG);
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18),dp(24),dp(18),dp(24));
        page.setBackgroundColor(BG);
        page.addView(label("AVANGAR AUDIO",26,Color.WHITE,true));
        page.addView(label("میکسر چندلایه صوتی",17,CYAN,true));
        page.addView(label("تا ۸ فایل صوتی را هم‌زمان پخش کن و بلندی هر لایه را جداگانه تنظیم کن.",13,0xFFB8BBCB,false));
        Button add=button("افزودن فایل‌های صوتی");
        add.setOnClickListener(v->pickAudio());
        page.addView(add);
        LinearLayout master=new LinearLayout(this);
        master.setOrientation(LinearLayout.VERTICAL);
        master.setPadding(dp(12),dp(8),dp(12),dp(8));
        master.setBackgroundColor(PANEL);
        masterLabel=label("صدای کلی: 100٪",14,Color.WHITE,true);
        master.addView(masterLabel);
        masterVolume=new SeekBar(this);
        masterVolume.setMax(100);
        masterVolume.setProgress(100);
        masterVolume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean from){masterGain=p/100f;masterLabel.setText("صدای کلی: "+p+"٪");applyAllVolumes();}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        master.addView(masterVolume);
        page.addView(master,new LinearLayout.LayoutParams(-1,-2));
        trackList=new LinearLayout(this);
        trackList.setOrientation(LinearLayout.VERTICAL);
        page.addView(trackList);
        LinearLayout controls=new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        playButton=button("پخش هم‌زمان لایه‌ها");
        playButton.setOnClickListener(v->playAll());
        controls.addView(playButton,new LinearLayout.LayoutParams(0,-2,1));
        stopButton=button("توقف");
        stopButton.setEnabled(false);
        stopButton.setOnClickListener(v->stopAll());
        controls.addView(stopButton,new LinearLayout.LayoutParams(0,-2,1));
        page.addView(controls);
        status=label("برای شروع، یک یا چند فایل صوتی انتخاب کن. فایل‌ها فقط روی گوشی پردازش می‌شوند.",13,0xFFB8BBCB,false);
        page.addView(status);
        page.addView(label("این نسخه میکس زنده و کنترل مستقل لایه‌ها را انجام می‌دهد؛ رندر و ذخیره میکس نهایی به‌عنوان فایل صوتی هنوز اضافه نشده است.",12,0xFFFFC078,false));
        setContentView(page);
    }

    private void pickAudio(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        startActivityForResult(i,PICK_AUDIO);
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=PICK_AUDIO||resultCode!=RESULT_OK||data==null)return;
        stopAll();
        ArrayList<Uri> chosen=new ArrayList<>();
        if(data.getClipData()!=null){
            for(int i=0;i<data.getClipData().getItemCount();i++)chosen.add(data.getClipData().getItemAt(i).getUri());
        }else if(data.getData()!=null)chosen.add(data.getData());
        int added=0;
        for(Uri uri:chosen){
            if(tracks.size()>=MAX_TRACKS)break;
            boolean duplicate=false;
            for(AudioTrack t:tracks)if(t.uri.equals(uri)){duplicate=true;break;}
            if(duplicate)continue;
            try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
            tracks.add(new AudioTrack(uri,queryName(uri)));
            added++;
        }
        renderTracks();
        status.setText(added>0?added+" لایه صوتی اضافه شد. برای شنیدن میکس، پخش هم‌زمان را بزن.":"فایل جدیدی اضافه نشد؛ سقف ۸ لایه است.");
        status.setTextColor(added>0?CYAN:0xFFFFC078);
    }

    private String queryName(Uri uri){
        try(Cursor c=getContentResolver().query(uri,null,null,null,null)){
            if(c!=null&&c.moveToFirst()){
                int col=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if(col>=0)return c.getString(col);
            }
        }catch(Exception ignored){}
        return "فایل صوتی";
    }

    private void renderTracks(){
        trackList.removeAllViews();
        for(int index=0;index<tracks.size();index++){
            final AudioTrack track=tracks.get(index);
            LinearLayout card=new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12),dp(8),dp(12),dp(8));
            card.setBackgroundColor(PANEL);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.topMargin=dp(8);
            trackList.addView(card,lp);
            LinearLayout heading=new LinearLayout(this);
            heading.setGravity(Gravity.CENTER_VERTICAL);
            track.title=label((index+1)+". "+track.name,13,Color.WHITE,true);
            heading.addView(track.title,new LinearLayout.LayoutParams(0,-2,1));
            track.remove=button("حذف");
            track.remove.setOnClickListener(v->{releaseTrack(track);tracks.remove(track);stopAll();renderTracks();});
            heading.addView(track.remove);
            card.addView(heading);
            track.volumeText=label("بلندی لایه: "+Math.round(track.gain*100)+"٪",12,0xFFB8BBCB,false);
            card.addView(track.volumeText);
            track.volume=new SeekBar(this);
            track.volume.setMax(100);
            track.volume.setProgress(Math.round(track.gain*100));
            track.volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar s,int p,boolean from){track.gain=p/100f;track.volumeText.setText("بلندی لایه: "+p+"٪");applyVolume(track);}
                public void onStartTrackingTouch(SeekBar s){}
                public void onStopTrackingTouch(SeekBar s){}
            });
            card.addView(track.volume);
        }
    }

    private void playAll(){
        if(tracks.isEmpty()){status.setText("ابتدا فایل صوتی اضافه کن.");return;}
        stopAllPlayersOnly();
        preparing=true;playing=false;readyCount=0;
        playButton.setEnabled(false);stopButton.setEnabled(true);
        status.setText("در حال آماده‌سازی "+tracks.size()+" لایه صوتی...");
        final int session=++playSession;
        for(AudioTrack track:tracks){
            try{
                track.player=new MediaPlayer();
                track.prepared=false;
                track.player.setDataSource(this,track.uri);
                track.player.setOnPreparedListener(mp->{
                    if(session!=playSession)return;
                    track.prepared=true;readyCount++;
                    if(readyCount==tracks.size())startPreparedTracks(session);
                });
                track.player.setOnCompletionListener(mp->{
                    if(session==playSession && allFinished()) {
                        playing=false;playButton.setEnabled(true);playButton.setText("پخش دوباره");
                        status.setText("پخش لایه‌ها به پایان رسید.");
                    }
                });
                track.player.setOnErrorListener((mp,what,extra)->{
                    if(session==playSession){
                        status.setText("خطا در خواندن لایه: "+track.name);
                        status.setTextColor(0xFFFF8A80);
                        stopAll();
                    }
                    return true;
                });
                track.player.prepareAsync();
            }catch(Exception e){
                status.setText("بازکردن یکی از لایه‌ها ناموفق بود: "+e.getMessage());
                stopAll();return;
            }
        }
    }

    private int playSession=0;
    private void startPreparedTracks(int session){
        if(session!=playSession)return;
        for(AudioTrack t:tracks)applyVolume(t);
        for(AudioTrack t:tracks)if(t.player!=null)try{t.player.start();}catch(Exception ignored){}
        preparing=false;playing=true;
        playButton.setEnabled(true);playButton.setText("شروع مجدد میکس");
        status.setText("در حال پخش هم‌زمان "+tracks.size()+" لایه صوتی.");
        status.setTextColor(CYAN);
    }

    private boolean allFinished(){
        boolean any=false;
        for(AudioTrack t:tracks){
            if(t.player!=null){
                try{if(t.player.isPlaying())return false; if(t.player.getCurrentPosition()<t.player.getDuration())any=true;}catch(Exception ignored){}
            }
        }
        return !any;
    }

    private void applyAllVolumes(){for(AudioTrack t:tracks)applyVolume(t);}
    private void applyVolume(AudioTrack t){
        if(t.player!=null)try{float value=Math.max(0f,Math.min(1f,t.gain*masterGain));t.player.setVolume(value,value);}catch(Exception ignored){}
    }

    private void stopAll(){playSession++;preparing=false;playing=false;stopAllPlayersOnly();playButton.setEnabled(true);playButton.setText("پخش هم‌زمان لایه‌ها");stopButton.setEnabled(false);}
    private void stopAllPlayersOnly(){for(AudioTrack t:tracks)releaseTrack(t);}
    private void releaseTrack(AudioTrack t){
        if(t.player!=null){try{t.player.stop();}catch(Exception ignored){}try{t.player.release();}catch(Exception ignored){}t.player=null;}
        t.prepared=false;
    }

    private Button button(String value){Button b=new Button(this);b.setText(value);return b;}
    private TextView label(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(null,1);t.setPadding(0,dp(5),0,dp(5));return t;
    }
    private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    @Override protected void onPause(){if(playing||preparing)stopAll();super.onPause();}
    @Override protected void onDestroy(){stopAll();super.onDestroy();}
}

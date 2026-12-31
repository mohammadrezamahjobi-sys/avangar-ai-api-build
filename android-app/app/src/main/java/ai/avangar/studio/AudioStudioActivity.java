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
import java.util.Locale;

public class AudioStudioActivity extends Activity {
    private static final int BG = Color.rgb(16,18,29);
    private static final int PANEL = Color.rgb(35,39,57);
    private static final int CYAN = Color.rgb(53,214,208);
    private static final int PICK_AUDIO = 7301;
    private MediaPlayer player;
    private Uri selectedUri;
    private TextView fileLabel, status, timeLabel;
    private SeekBar seek;
    private Button playButton, stopButton;
    private final Handler handler = new Handler();
    private boolean dragging = false;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(20,23,39));
        getWindow().setNavigationBarColor(BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20),dp(28),dp(20),dp(24));
        page.setBackgroundColor(BG);
        TextView heading = label("AVANGAR AUDIO",27,Color.WHITE,true);
        page.addView(heading);
        page.addView(label("استودیوی پخش و بررسی فایل صوتی",16,CYAN,true));
        addGap(page,18);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16),dp(16),dp(16),dp(16));
        card.setBackgroundColor(PANEL);
        page.addView(card,new LinearLayout.LayoutParams(-1,-2));
        fileLabel=label("هنوز فایلی انتخاب نشده",15,Color.WHITE,true);
        card.addView(fileLabel);
        Button pick = new Button(this);
        pick.setText("انتخاب فایل صوتی از گوشی");
        pick.setOnClickListener(v -> pickAudio());
        card.addView(pick);
        seek=new SeekBar(this);
        seek.setMax(1000);
        card.addView(seek);
        timeLabel=label("00:00 / 00:00",13,0xFFB8BBCB,false);
        timeLabel.setGravity(Gravity.CENTER);
        card.addView(timeLabel);
        LinearLayout controls=new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        playButton=new Button(this);
        playButton.setText("پخش");
        playButton.setEnabled(false);
        playButton.setOnClickListener(v -> togglePlayback());
        controls.addView(playButton);
        stopButton=new Button(this);
        stopButton.setText("توقف");
        stopButton.setEnabled(false);
        stopButton.setOnClickListener(v -> stopPlayback());
        controls.addView(stopButton);
        card.addView(controls);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar s,int progress,boolean fromUser){
                if(fromUser && player!=null && player.isPlaying()) timeLabel.setText(format(player.getDuration()*progress/1000)+" / "+format(player.getDuration()));
            }
            @Override public void onStartTrackingTouch(SeekBar s){dragging=true;}
            @Override public void onStopTrackingTouch(SeekBar s){
                dragging=false;
                if(player!=null){
                    int duration=player.getDuration();
                    player.seekTo(duration*s.getProgress()/1000);
                    updateProgress();
                }
            }
        });
        addGap(page,14);
        status=label("فایل‌های صوتی را بدون بارگذاری در سرور، مستقیماً از گوشی باز کن.",13,0xFFB8BBCB,false);
        page.addView(status);
        page.addView(label("این بخش فعلاً برای انتخاب، پخش، جابه‌جایی در فایل و بررسی مدت‌زمان است؛ برش و میکس چندترکه در مرحله بعد اضافه می‌شود.",12,0xFFFFC078,false));
        setContentView(page);
    }

    private void pickAudio(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        startActivityForResult(intent,PICK_AUDIO);
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=PICK_AUDIO || resultCode!=RESULT_OK || data==null || data.getData()==null)return;
        selectedUri=data.getData();
        try { getContentResolver().takePersistableUriPermission(selectedUri,Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(Exception ignored){}
        stopPlayback();
        fileLabel.setText(queryName(selectedUri));
        playButton.setEnabled(true);
        status.setText("فایل انتخاب شد. برای شروع پخش دکمه پخش را بزن.");
        status.setTextColor(CYAN);
    }

    private String queryName(Uri uri){
        try(Cursor c=getContentResolver().query(uri,null,null,null,null)){
            if(c!=null && c.moveToFirst()){
                int col=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if(col>=0)return c.getString(col);
            }
        }catch(Exception ignored){}
        return "فایل صوتی انتخاب‌شده";
    }

    private void togglePlayback(){
        if(player!=null){
            if(player.isPlaying()){player.pause();playButton.setText("ادامه");status.setText("پخش موقتاً متوقف شد.");}
            else {player.start();playButton.setText("مکث");status.setText("در حال پخش...");updateProgress();}
            return;
        }
        if(selectedUri==null)return;
        playButton.setEnabled(false);
        status.setText("در حال آماده‌سازی فایل صوتی...");
        try{
            player=new MediaPlayer();
            player.setDataSource(this,selectedUri);
            player.setOnPreparedListener(mp->{
                playButton.setEnabled(true);
                stopButton.setEnabled(true);
                seek.setEnabled(true);
                seek.setProgress(0);
                timeLabel.setText("00:00 / "+format(mp.getDuration()));
                mp.start();
                playButton.setText("مکث");
                status.setText("در حال پخش فایل صوتی");
                updateProgress();
            });
            player.setOnCompletionListener(mp->{
                playButton.setText("پخش");
                seek.setProgress(1000);
                status.setText("پخش فایل به پایان رسید.");
                handler.removeCallbacks(progressTask);
            });
            player.setOnErrorListener((mp,what,extra)->{
                releasePlayer();
                status.setText("پخش این فایل ممکن نشد؛ قالب فایل را بررسی کن.");
                playButton.setText("پخش");
                playButton.setEnabled(selectedUri!=null);
                stopButton.setEnabled(false);
                return true;
            });
            player.prepareAsync();
        }catch(Exception e){
            releasePlayer();
            playButton.setEnabled(true);
            status.setText("بازکردن فایل ناموفق بود: "+e.getMessage());
        }
    }

    private final Runnable progressTask=new Runnable(){
        @Override public void run(){
            if(player!=null){
                updateProgress();
                if(player.isPlaying())handler.postDelayed(this,300);
            }
        }
    };

    private void updateProgress(){
        if(player==null)return;
        try{
            int duration=player.getDuration();
            int position=player.getCurrentPosition();
            if(!dragging && duration>0)seek.setProgress((int)(position*1000L/duration));
            timeLabel.setText(format(position)+" / "+format(duration));
            if(player.isPlaying())handler.removeCallbacks(progressTask);
            if(player.isPlaying())handler.postDelayed(progressTask,300);
        }catch(Exception ignored){}
    }

    private void stopPlayback(){
        releasePlayer();
        playButton.setText("پخش");
        playButton.setEnabled(selectedUri!=null);
        stopButton.setEnabled(false);
        seek.setProgress(0);
        timeLabel.setText("00:00 / 00:00");
        status.setText("پخش متوقف شد.");
    }

    private void releasePlayer(){
        handler.removeCallbacks(progressTask);
        if(player!=null){
            try{player.stop();}catch(Exception ignored){}
            try{player.release();}catch(Exception ignored){}
            player=null;
        }
    }

    private String format(int ms){
        int seconds=Math.max(0,ms/1000);
        return String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60);
    }
    private TextView label(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(null,1);
        t.setPadding(0,dp(5),0,dp(5));return t;
    }
    private void addGap(LinearLayout p,int h){p.addView(new android.view.View(this),new LinearLayout.LayoutParams(1,dp(h)));}
    private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    @Override protected void onDestroy(){releasePlayer();super.onDestroy();}
}

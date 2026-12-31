package ai.avangar.studio;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.ActivityManager;
import android.os.Bundle;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.content.Intent;
import android.database.Cursor;
import java.io.File;
import java.text.Normalizer;
import java.util.Locale;

public class AvangarAssistantActivity extends Activity {
    private static final int BG=Color.rgb(16,18,29), PANEL=Color.rgb(35,39,57), CYAN=Color.rgb(53,214,208);
    private static final int MODEL_PICK_REQUEST=731;
    private static final String MODEL_URL="https://huggingface.co/cuesetac/gemma-3-1b-it-litertlm/resolve/main/Gemma3-1B-IT_multi-prefill-seq_q4_ekv4096.litertlm";
    private LinearLayout messages;
    private EditText command;
    private ScrollView scroll;
    private TextView modelStatus;
    private boolean llmReady=false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(20,23,39));
        getWindow().setNavigationBarColor(BG);
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16),dp(18),dp(16),dp(16));
        page.setBackgroundColor(BG);
        TextView title=new TextView(this);
        title.setText("دستیار آوانگار");
        title.setTextColor(Color.WHITE); title.setTextSize(24); title.setGravity(Gravity.RIGHT);
        page.addView(title);
        TextView intro=new TextView(this);
        intro.setText("مغز زبانی آفلاین روی گوشی اجرا می‌شود؛ برای فعال‌سازی، مدل رایگان را یک‌بار دانلود کن. پس از آن برای پاسخ‌گویی به اینترنت یا کلید API نیاز نیست.");
        intro.setTextColor(0xFFB8BBCB); intro.setTextSize(13); intro.setGravity(Gravity.RIGHT);
        page.addView(intro);

        modelStatus=new TextView(this);
        modelStatus.setTextColor(CYAN); modelStatus.setTextSize(13); modelStatus.setGravity(Gravity.RIGHT);
        modelStatus.setPadding(0,dp(8),0,dp(4));
        page.addView(modelStatus);
        Button download=new Button(this); download.setText("دانلود مغز آفلاین (حدود ۵۸۴ مگابایت)");
        download.setOnClickListener(v->confirmModelDownload());
        page.addView(download);
        Button load=new Button(this); load.setText("بارگذاری / فعال‌کردن مغز آفلاین");
        load.setOnClickListener(v->loadLocalBrain());
        page.addView(load);
        updateModelStatus();

        scroll=new ScrollView(this);
        messages=new LinearLayout(this); messages.setOrientation(LinearLayout.VERTICAL); messages.setPadding(0,dp(12),0,dp(12));
        scroll.addView(messages);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        command=new EditText(this); command.setSingleLine(false); command.setMinLines(2);
        command.setTextColor(Color.WHITE); command.setHintTextColor(0xFF9EA4B8); command.setHint("مثلاً: برای این عکس یک اصلاح رنگ طبیعی پیشنهاد بده");
        page.addView(command);
        Button send=new Button(this); send.setText("ارسال فرمان");
        send.setOnClickListener(v->handleCommand());
        page.addView(send);
        addMessage("سلام! تا وقتی مدل آفلاین را نصب نکرده‌ای، فرمان‌های پایه عکس، ویدئو و صدا فعال‌اند. بعد از بارگذاری مدل، گفت‌وگوی فارسی با مدل زبانی محلی فعال می‌شود.",false);
        setContentView(page);
    }

    private void confirmModelDownload() {
        String notice="مدل Gemma 3 یک‌میلیاردپارامتری با حجم حدود ۵۸۴ مگابایت دانلود می‌شود. فایل پس از دانلود روی گوشی می‌ماند و پاسخ‌گویی محلی است. برای دانلود به اینترنت و فضای خالی کافی نیاز داری. استفاده از مدل تابع شرایط مجوز Gemma است؛ قبل از ادامه، شرایط رسمی را بخوان.";
        new AlertDialog.Builder(this).setTitle("راه‌اندازی مغز آفلاین")
            .setMessage(notice)
            .setNeutralButton("مطالعه مجوز", (d,w)->{
                try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://ai.google.dev/gemma/terms"))); }
                catch(Exception e){ addMessage("بازکردن صفحه مجوز ممکن نشد.",false); }
            })
            .setNegativeButton("فعلاً نه",null)
            .setPositiveButton("پذیرش شرایط و دانلود", (d,w)->startModelDownload())
            .show();
    }

    private void startModelDownload() {
        try {
            File model=AvangarLocalBrain.modelFile(this);
            File parent=model.getParentFile();
            if(parent!=null && !parent.exists() && !parent.mkdirs()) throw new IllegalStateException("ساخت پوشه مدل ناموفق بود.");
            DownloadManager.Request request=new DownloadManager.Request(Uri.parse(MODEL_URL));
            request.setTitle("مغز آفلاین آوانگار");
            request.setDescription("دریافت مدل زبانی Gemma 3 · حدود ۵۸۴ مگابایت");
            request.setMimeType("application/octet-stream");
            request.setAllowedOverMetered(true);
            request.setAllowedOverRoaming(false);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationUri(Uri.fromFile(model));
            DownloadManager manager=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
            long id=manager.enqueue(request);
            getPreferences(MODE_PRIVATE).edit().putLong("avangar_model_download_id",id).apply();
            addMessage("دانلود در پس‌زمینه شروع شد. ممکن است بسته به سرعت اینترنت زمان ببرد. وقتی اعلان پایان دانلود را دیدی، به این صفحه برگرد و «بارگذاری / فعال‌کردن مغز آفلاین» را بزن.",false);
            updateModelStatus();
        } catch(Exception e) {
            addMessage("شروع دانلود ناموفق بود: "+e.getMessage(),false);
        }
    }

    private void loadLocalBrain() {
        if(!AvangarLocalBrain.isModelDownloaded(this)) {
            addMessage("فایل مدل هنوز کامل در دسترس نیست. دانلود را کامل کن و دوباره تلاش کن.",false);
            updateModelStatus();
            return;
        }
        modelStatus.setText("در حال بررسی سلامت فایل و بارگذاری مدل روی پردازنده گوشی…");
        AvangarLocalBrain.load(this,new AvangarLocalBrain.Callback() {
            @Override public void onReady() {
                llmReady=true;
                modelStatus.setText("مغز زبانی آفلاین فعال است · پردازش روی گوشی");
                addMessage("مدل زبانی محلی با موفقیت بارگذاری شد. حالا می‌توانی فارسی و آزادانه گفت‌وگو کنی. برای اجرای ابزارهای تدوین، همچنان فقط قابلیت‌هایی را تأیید می‌کنم که واقعاً در برنامه پیاده‌سازی شده‌اند.",false);
            }
            @Override public void onResponse(String text) { addMessage(text,false); }
            @Override public void onError(String message) {
                modelStatus.setText("بارگذاری مدل انجام نشد.");
                addMessage("خطای مدل: "+message,false);
            }
        });
    }

    private void updateModelStatus() {
        File f=AvangarLocalBrain.modelFile(this);
        ActivityManager am=(ActivityManager)getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi=new ActivityManager.MemoryInfo();
        if(am!=null) am.getMemoryInfo(mi);
        long totalMb=mi.totalMem/(1024*1024);
        if(AvangarLocalBrain.isModelDownloaded(this)) {
            modelStatus.setText("فایل مدل آماده است · حافظه RAM دستگاه: "+totalMb+" مگابایت");
        } else if(f.exists()) {
            modelStatus.setText("فایل ناقص یا دانلودنشده · "+(f.length()/(1024*1024))+" مگابایت دریافت شده · RAM: "+totalMb+" مگابایت");
        } else {
            modelStatus.setText("مدل هنوز دانلود نشده · RAM دستگاه: "+totalMb+" مگابایت");
        }
    }

    private void handleCommand() {
        String raw=command.getText().toString().trim();
        if(raw.isEmpty()) return;
        command.setText("");
        addMessage(raw,true);
        if(llmReady) {
            addMessage("در حال فکرکردن با مدل محلی…",false);
            AvangarLocalBrain.send(raw,new AvangarLocalBrain.Callback() {
                @Override public void onReady() {}
                @Override public void onResponse(String text) { addMessage(text,false); }
                @Override public void onError(String message) { addMessage("خطای مدل: "+message,false); }
            });
            return;
        }
        String s=normalize(raw);
        if(containsAny(s,"ویدئو","ویدیو","کلیپ","فیلم","تدوین","برش فیلم")) {
            addMessage("برداشت من: می‌خواهی روی یک ویدئو کار کنی. تدوینگر ویدئو را باز می‌کنم؛ انتخاب فایل و انجام برش داخل همان بخش است.",false);
            open(VideoEditorActivity.class); return;
        }
        if(containsAny(s,"عکس","تصویر","عکسم","عکسو","عکس را","تصویر را")) {
            addMessage("برداشت من: کار تصویری می‌خواهی. ویرایشگر تصویر را باز می‌کنم.",false);
            open(ImageEditorActivity.class); return;
        }
        if(containsAny(s,"میکس","میکسر","ترکیب آهنگ","چند ترک","چند لایه","لایه صوتی","فایل صوتی","صداها را")) {
            addMessage("برداشت من: می‌خواهی چند لایه صوتی را ترکیب یا تنظیم کنی. استودیوی صوتی را باز می‌کنم. خروجی نهایی میکس هنوز در دست توسعه است.",false);
            open(AudioStudioActivity.class); return;
        }
        if(containsAny(s,"موسیقی","آهنگ","ملودی","بیت","ریتم","آهنگسازی","آهنگ سازی")) {
            addMessage("درخواستت مربوط به ساخت موسیقی است. ابزار فعلی ساخت موسیقی الگوریتمی از صفحه اصلی در دسترس است؛ هنوز تولید موسیقی با مدل مولد هوش مصنوعی فعال نیست.",false);
            startActivity(new Intent(this,MainActivity.class)); return;
        }
        if(containsAny(s,"سلام","درود","خوبی","چه کار","چیکار")) {
            addMessage("سلام! فعلاً فرمان‌های موسیقی، میکس صدا، ویرایش عکس و تدوین ویدئو را می‌شناسم. برای گفت‌وگوی آزاد، مدل آفلاین را دانلود و بارگذاری کن.",false); return;
        }
        addMessage("برای فهم آزادانه درخواستت، مدل زبانی آفلاین هنوز بارگذاری نشده است. مدل رایگان را دانلود و فعال کن؛ تا آن زمان فقط فرمان‌های پایه عکس، صدا و ویدئو را می‌شناسم.",false);
    }

    private void open(Class<?> target) {
        try { startActivity(new Intent(this,target)); }
        catch(Exception e) { addMessage("باز کردن ابزار ناموفق بود: "+e.getMessage(),false); }
    }
    private boolean containsAny(String s,String... words) {
        for(String w:words) if(s.contains(normalize(w))) return true;
        return false;
    }
    private String normalize(String value) {
        String s=Normalizer.normalize(value==null?"":value,Normalizer.Form.NFKC)
            .replace('ي','ی').replace('ك','ک').replace('ۀ','ه').replace('ة','ه');
        s=s.replaceAll("[\\u064B-\\u065F\\u0670]","");
        return s.toLowerCase(Locale.ROOT).replaceAll("[\\u200c\\s]+"," ").trim();
    }
    private void addMessage(String value,boolean user) {
        TextView bubble=new TextView(this);
        bubble.setText((user?"تو: ":"آوانگار: ")+value);
        bubble.setTextColor(user?Color.WHITE:0xFFE4E7F0);
        bubble.setTextSize(15); bubble.setGravity(Gravity.RIGHT);
        bubble.setPadding(dp(14),dp(11),dp(14),dp(11));
        bubble.setBackgroundColor(user?0xFF245B67:PANEL);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin=dp(8); messages.addView(bubble,lp);
        scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
    }
    @Override protected void onDestroy() {
        super.onDestroy();
        // Keep the model alive while the activity is recreated; process teardown releases it.
    }
    private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
}

package ai.avangar.studio;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.content.Intent;
import java.text.Normalizer;
import java.util.Locale;

public class AvangarAssistantActivity extends Activity {
    private static final int BG=Color.rgb(16,18,29), PANEL=Color.rgb(35,39,57), CYAN=Color.rgb(53,214,208);
    private LinearLayout messages;
    private EditText command;
    private ScrollView scroll;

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
        intro.setText("درخواستت را فارسی بنویس. فرمان‌ها فعلاً روی گوشی تشخیص داده می‌شوند و برای این بخش کلید API لازم نیست.");
        intro.setTextColor(0xFFB8BBCB); intro.setTextSize(14); intro.setGravity(Gravity.RIGHT);
        page.addView(intro);
        scroll=new ScrollView(this);
        messages=new LinearLayout(this); messages.setOrientation(LinearLayout.VERTICAL); messages.setPadding(0,dp(12),0,dp(12));
        scroll.addView(messages);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        command=new EditText(this); command.setSingleLine(false); command.setMinLines(2);
        command.setTextColor(Color.WHITE); command.setHintTextColor(0xFF9EA4B8); command.setHint("مثلاً: می‌خوام یک ویدئو رو تدوین کنم");
        page.addView(command);
        Button send=new Button(this); send.setText("ارسال فرمان");
        send.setOnClickListener(v->handleCommand());
        page.addView(send);
        addMessage("سلام! من دستیار محلی آوانگارم. بگو می‌خواهی با موسیقی، صدا، عکس یا ویدئو چه کار کنی. اگر فرمانی را هنوز بلد نباشم، صادقانه می‌گویم.",false);
        setContentView(page);
    }

    private void handleCommand() {
        String raw=command.getText().toString().trim();
        if(raw.isEmpty()) return;
        command.setText("");
        addMessage(raw,true);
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
            addMessage("سلام! فعلاً فرمان‌های موسیقی، میکس صدا، ویرایش عکس و تدوین ویدئو را می‌شناسم. درخواستت را مستقیم و ساده بنویس.",false); return;
        }
        addMessage("هنوز نمی‌توانم این درخواست را با اطمینان به یک کار اجرایی تبدیل کنم. فعلاً فرمان‌های مربوط به موسیقی، میکس صدا، عکس و ویدئو را می‌شناسم. برای کارهای پیچیده‌تر باید مغز زبانی محلی به برنامه اضافه شود؛ این نسخه ادعای داشتن آن را ندارد.",false);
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
    private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
}
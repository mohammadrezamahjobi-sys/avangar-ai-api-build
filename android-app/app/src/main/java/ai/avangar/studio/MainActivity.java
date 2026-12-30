package ai.avangar.studio;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(16, 18, 29);
    private static final int PANEL = Color.rgb(35, 39, 57);
    private static final int CYAN = Color.rgb(53, 214, 208);
    private static final String API_BASE_URL = "https://avangar-ai-api.onrender.com";
    private TextView status;
    private Button check;
    private final ExecutorService network = Executors.newSingleThreadExecutor();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(20, 23, 39));
        getWindow().setNavigationBarColor(BG);
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(28), dp(20), dp(24));
        page.setBackgroundColor(BG);
        scroll.addView(page);
        page.addView(text("AVANGAR AI", 30, Color.WHITE, true));
        page.addView(text("YOUR PERSONAL CREATIVE STUDIO", 11, CYAN, true));
        addSpace(page, 26);
        page.addView(text("استودیوی خلاقیت تو", 23, Color.WHITE, true));
        page.addView(text("موسیقی، صدای شخصی، تصویر و ویدئو در یک محیط واحد.", 14, 0xFFB8BBCB, false));
        addSpace(page, 18);
        addModule(page, "♫   آهنگ‌سازی", "ساخت ملودی و موسیقی با هوش مصنوعی");
        addModule(page, "◉   صدای شخصی", "گفتار و خوانندگی با مدل صدای مجاز خودت");
        addModule(page, "▧   ویرایش تصویر", "ترمیم، ترکیب و ویرایش هوشمند عکس");
        addModule(page, "▣   تدوین ویدئو", "میکس صدا و تصویر و ساخت کلیپ");
        addSpace(page, 18);
        page.addView(text("اتصال به موتور ابری", 17, Color.WHITE, true));
        page.addView(text(API_BASE_URL, 13, 0xFFB8BBCB, false));
        check = new Button(this);
        check.setText("بررسی اتصال سرور");
        check.setOnClickListener(v -> checkServer());
        page.addView(check);
        status = text("نسخه 0.5.0؛ تست واقعی سلامت API آماده است. قابلیت‌های تولید محتوا هنوز پیاده‌سازی نشده‌اند.", 12, 0xFFB8BBCB, false);
        page.addView(status);
        setContentView(scroll);
    }

    private void addModule(LinearLayout parent, String title, String detail) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackgroundColor(PANEL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        parent.addView(card, lp);
        card.addView(text(title, 17, CYAN, true));
        card.addView(text(detail, 13, 0xFFCFD2DF, false));
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }
    private void addSpace(LinearLayout parent, int height) {
        View v = new View(this);
        parent.addView(v, new LinearLayout.LayoutParams(1, dp(height)));
    }
    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void checkServer() {
        check.setEnabled(false); check.setText("در حال بررسی...");
        status.setText("در حال ارتباط با سرور آوانگار...");
        network.execute(() -> {
            HttpURLConnection connection = null;
            String result; boolean healthy = false;
            try {
                connection = (HttpURLConnection) new URL(API_BASE_URL + "/health").openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(15000); connection.setReadTimeout(15000);
                int code = connection.getResponseCode();
                InputStream stream = (code >= 200 && code < 400) ? connection.getInputStream() : connection.getErrorStream();
                StringBuilder body = new StringBuilder();
                if (stream != null) try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    String line; while ((line = reader.readLine()) != null) body.append(line);
                }
                String response = body.toString();
                healthy = code == 200 && response.contains("\\\"ok\\\":true") && response.contains("avangar-api");
                result = healthy ? "اتصال موفق؛ سرور آوانگار فعال است.\\n" + response : "پاسخ سرور قابل تأیید نیست (HTTP " + code + "): " + response;
            } catch (Exception e) {
                result = "اتصال ناموفق: " + e.getClass().getSimpleName() + (e.getMessage() == null ? "" : " - " + e.getMessage());
            } finally { if (connection != null) connection.disconnect(); }
            final boolean ok = healthy; final String message = result;
            runOnUiThread(() -> {
                status.setText(message); status.setTextColor(ok ? CYAN : 0xFFFF8A80);
                check.setEnabled(true); check.setText("بررسی دوباره اتصال سرور");
            });
        });
    }
    @Override protected void onDestroy() { network.shutdownNow(); super.onDestroy(); }
}

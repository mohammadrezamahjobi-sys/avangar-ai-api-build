package ai.avangar.studio;

import android.app.Activity;
import android.Manifest;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.media.MediaPlayer;
import android.widget.CheckBox;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.content.Intent;
import android.net.Uri;
import android.content.ContentValues;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.File;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(16, 18, 29);
    private static final int PANEL = Color.rgb(35, 39, 57);
    private static final int CYAN = Color.rgb(53, 214, 208);
    private static final String API_BASE_URL = "https://avangar-ai-api.onrender.com";
    private TextView status;
    private LinearLayout rootPage;
    private Button check, generate, downloadButton;
    private String downloadUrl;
    private String pendingSongTitle = "Avangar composition";
    private Spinner style;
    private EditText bpm, duration, title, voiceApiKey;
    private CheckBox voiceConsent;
    private Button recordVoiceButton, stopVoiceButton, playVoiceButton, uploadVoiceButton, deleteLocalVoiceButton, deleteRemoteVoiceButton;
    private String voiceSampleId = null;
    private MediaRecorder voiceRecorder;
    private MediaPlayer voicePlayer;
    private File voiceSampleFile;
    private boolean voiceRecording = false;
    private static final int VOICE_PERMISSION_REQUEST = 6201;
    private final ExecutorService network = Executors.newSingleThreadExecutor();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(20, 23, 39));
        getWindow().setNavigationBarColor(BG);
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        rootPage = page;
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(28), dp(20), dp(24));
        page.setBackgroundColor(BG);
        scroll.addView(page);
        page.addView(text("AVANGAR AI", 30, Color.WHITE, true));
        page.addView(text("YOUR PERSONAL CREATIVE STUDIO", 11, CYAN, true));
        addSpace(page, 24);
        page.addView(text("استودیوی خلاقیت تو", 23, Color.WHITE, true));
        page.addView(text("موسیقی، صدای شخصی، تصویر و ویدئو در یک محیط واحد.", 14, 0xFFB8BBCB, false));
        addSpace(page, 18);
        addModule(page, "♫   آهنگ‌سازی", "تنظیم چندلایه: ملودی، هارمونی، بیس و ریتم؛ خروجی استریو WAV");
        Button audioStudio = new Button(this);
        audioStudio.setText("باز کردن استودیوی صوتی");
        audioStudio.setOnClickListener(v -> startActivity(new Intent(this, AudioStudioActivity.class)));
        page.addView(audioStudio);
        Button assistantButton = new Button(this);
        assistantButton.setText("گفتگو با دستیار آوانگار");
        assistantButton.setOnClickListener(v -> startActivity(new Intent(this, AvangarAssistantActivity.class)));
        page.addView(assistantButton);
        addModule(page, "◉   صدای شخصی", "ضبط نمونه صدای خودت، بازشنوی و ارسال امن به API با رضایت صریح؛ مدل تبدیل/خوانندگی هنوز نصب نشده");
        addVoiceStudio(page);
        addModule(page, "▧   ویرایش تصویر", "ویرایش حرفه‌ای پایه: نوردهی، کنتراست، اشباع، گرمی رنگ، چرخش، قرینه‌سازی و برش کادر");
        Button imageEditor = new Button(this);
        imageEditor.setText("باز کردن ویرایشگر واقعی تصویر");
        imageEditor.setOnClickListener(v -> startActivity(new Intent(this, ImageEditorActivity.class)));
        page.addView(imageEditor);
        addModule(page, "▣   تدوین ویدئو", "برش واقعی فایل MP4 روی گوشی و ذخیره در پوشه Movies/Avangar");
        Button videoEditor = new Button(this);
        videoEditor.setText("باز کردن تدوینگر ویدئو");
        videoEditor.setOnClickListener(v -> startActivity(new Intent(this, VideoEditorActivity.class)));
        page.addView(videoEditor);
        addSpace(page, 14);
        page.addView(text("ساخت موسیقی", 19, Color.WHITE, true));
        title = edit("نام قطعه", "Avangar composition");
        page.addView(title);
        style = new Spinner(this);
        String[] styles = {"ambient", "cinematic", "electronic", "lofi"};
        style.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, styles));
        page.addView(style);
        bpm = edit("سرعت (BPM، بین 50 تا 160)", "90");
        page.addView(bpm);
        duration = edit("مدت (ثانیه، بین 4 تا 60)", "24");
        page.addView(duration);
        generate = new Button(this);
        generate.setText("ساخت موسیقی و دریافت لینک WAV");
        generate.setOnClickListener(v -> generateMusic());
        page.addView(generate);
        addSpace(page, 12);
        page.addView(text("اتصال به موتور ابری", 17, Color.WHITE, true));
        page.addView(text(API_BASE_URL, 13, 0xFFB8BBCB, false));
        check = new Button(this);
        check.setText("بررسی اتصال سرور");
        check.setOnClickListener(v -> checkServer());
        page.addView(check);
        Button capabilities = new Button(this);
        capabilities.setText("نمایش قابلیت‌های واقعی سرور");
        capabilities.setOnClickListener(v -> checkCapabilities());
        page.addView(capabilities);
        status = text("نسخه "+BuildConfig.VERSION_NAME+"؛ آهنگ‌سازی ابری، ویرایش تصویر با واترمارک و برش ویدئو.", 12, 0xFFB8BBCB, false);
        page.addView(status);
        setContentView(scroll);
    }

    private void addVoiceStudio(LinearLayout page) {
        voiceConsent = new CheckBox(this);
        voiceConsent.setText("تأیید می‌کنم این صدای خودم است و با ذخیره/ارسال این نمونه موافقم.");
        voiceConsent.setTextColor(Color.WHITE);
        page.addView(voiceConsent);
        voiceApiKey = edit("کلید API شخصی (برای ارسال نمونه)", "");
        voiceApiKey.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        page.addView(voiceApiKey);
        recordVoiceButton = new Button(this);
        recordVoiceButton.setText("شروع ضبط نمونه صدا");
        recordVoiceButton.setOnClickListener(v -> startVoiceRecording());
        page.addView(recordVoiceButton);
        stopVoiceButton = new Button(this);
        stopVoiceButton.setText("پایان ضبط");
        stopVoiceButton.setEnabled(false);
        stopVoiceButton.setOnClickListener(v -> stopVoiceRecording());
        page.addView(stopVoiceButton);
        playVoiceButton = new Button(this);
        playVoiceButton.setText("پخش نمونه ضبط‌شده");
        playVoiceButton.setEnabled(false);
        playVoiceButton.setOnClickListener(v -> playVoiceSample());
        page.addView(playVoiceButton);
        uploadVoiceButton = new Button(this);
        uploadVoiceButton.setText("ارسال امن نمونه به سرور");
        uploadVoiceButton.setEnabled(false);
        uploadVoiceButton.setOnClickListener(v -> uploadVoiceSample());
        page.addView(uploadVoiceButton);
        deleteLocalVoiceButton = new Button(this);
        deleteLocalVoiceButton.setText("حذف نمونه ضبط‌شده از گوشی");
        deleteLocalVoiceButton.setEnabled(false);
        deleteLocalVoiceButton.setOnClickListener(v -> deleteLocalVoiceSample());
        page.addView(deleteLocalVoiceButton);
        deleteRemoteVoiceButton = new Button(this);
        deleteRemoteVoiceButton.setText("حذف نمونه ارسال‌شده از سرور");
        deleteRemoteVoiceButton.setEnabled(false);
        deleteRemoteVoiceButton.setOnClickListener(v -> deleteRemoteVoiceSample());
        page.addView(deleteRemoteVoiceButton);
        page.addView(text("نمونه ابتدا فقط در فضای اختصاصی برنامه ذخیره می‌شود. ارسال، اختیاری و فقط با کلید API و تأیید رضایت انجام می‌شود. امکان حذف نسخه محلی و نسخه ارسال‌شده نیز جداگانه وجود دارد. سرویس فعلی فایل را دریافت می‌کند اما هنوز مدل شبیه‌سازی یا خوانندگی ندارد.", 12, 0xFFFFC078, false));
    }

    private void startVoiceRecording() {
        if (voiceConsent == null || !voiceConsent.isChecked()) {
            status.setText("برای ضبط، ابتدا رضایت و مالکیت صدا را تأیید کن.");
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, VOICE_PERMISSION_REQUEST);
            return;
        }
        beginVoiceRecording();
    }

    private void beginVoiceRecording() {
        try {
            File base = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
            if (base == null) throw new Exception("فضای ذخیره‌سازی در دسترس نیست.");
            File folder = new File(base, "Avangar");
            if (!folder.exists() && !folder.mkdirs()) throw new Exception("ساخت پوشه نمونه صدا ناموفق بود.");
            voiceSampleFile = new File(folder, "voice_sample_" + System.currentTimeMillis() + ".m4a");
            if (Build.VERSION.SDK_INT >= 31) voiceRecorder = new MediaRecorder(this);
            else voiceRecorder = new MediaRecorder();
            voiceRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            voiceRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            voiceRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            voiceRecorder.setAudioSamplingRate(44100);
            voiceRecorder.setAudioEncodingBitRate(128000);
            voiceRecorder.setOutputFile(voiceSampleFile.getAbsolutePath());
            voiceRecorder.prepare();
            voiceRecorder.start();
            voiceRecording = true;
            recordVoiceButton.setEnabled(false);
            stopVoiceButton.setEnabled(true);
            playVoiceButton.setEnabled(false);
            uploadVoiceButton.setEnabled(false);
            deleteLocalVoiceButton.setEnabled(false);
            status.setText("ضبط در حال انجام است؛ برای پایان، دکمه پایان ضبط را بزن.");
            status.setTextColor(CYAN);
        } catch (Exception e) {
            releaseVoiceRecorder();
            if (voiceSampleFile != null) voiceSampleFile.delete();
            status.setText("شروع ضبط ناموفق بود: " + e.getMessage());
            status.setTextColor(0xFFFF8A80);
        }
    }

    private void stopVoiceRecording() {
        if (!voiceRecording) return;
        boolean saved = false;
        try {
            voiceRecorder.stop();
            saved = voiceSampleFile != null && voiceSampleFile.isFile() && voiceSampleFile.length() > 1024;
        } catch (RuntimeException e) {
            if (voiceSampleFile != null) voiceSampleFile.delete();
            status.setText("نمونه خیلی کوتاه بود یا ضبط کامل نشد؛ دوباره ضبط کن.");
        } finally {
            releaseVoiceRecorder();
            voiceRecording = false;
            recordVoiceButton.setEnabled(true);
            stopVoiceButton.setEnabled(false);
        }
        playVoiceButton.setEnabled(saved);
        uploadVoiceButton.setEnabled(saved);
        deleteLocalVoiceButton.setEnabled(saved);
        if (saved) {
            status.setText("نمونه صدا ذخیره شد (" + (voiceSampleFile.length() / 1024) + " کیلوبایت). می‌توانی آن را بازشنوی یا با کلید API ارسال کنی.");
            status.setTextColor(CYAN);
        }
    }

    private void deleteLocalVoiceSample() {
        releaseVoicePlayer();
        if (voiceSampleFile == null || !voiceSampleFile.isFile()) {
            status.setText("نمونه محلی برای حذف وجود ندارد.");
            deleteLocalVoiceButton.setEnabled(false);
            return;
        }
        boolean deleted = voiceSampleFile.delete();
        if (deleted) {
            voiceSampleFile = null;
            playVoiceButton.setEnabled(false);
            uploadVoiceButton.setEnabled(false);
            deleteLocalVoiceButton.setEnabled(false);
            status.setText(voiceSampleId == null
                ? "نمونه ضبط‌شده از گوشی حذف شد."
                : "نسخه محلی حذف شد؛ نسخه سرور جداگانه باقی است و با دکمه حذف سرور پاک می‌شود.");
        } else {
            status.setText("حذف فایل محلی ناموفق بود.");
        }
    }

    private void deleteRemoteVoiceSample() {
        if (voiceSampleId == null || voiceSampleId.isEmpty()) {
            status.setText("شناسه نمونه‌ای برای حذف از سرور وجود ندارد.");
            return;
        }
        final String apiKey = voiceApiKey.getText().toString().trim();
        if (apiKey.isEmpty()) {
            status.setText("برای حذف نسخه سرور، کلید API را وارد کن.");
            return;
        }
        deleteRemoteVoiceButton.setEnabled(false);
        status.setText("در حال حذف نمونه از سرور...");
        network.execute(() -> {
            HttpURLConnection c = null;
            String message;
            boolean ok = false;
            try {
                c = (HttpURLConnection) new URL(API_BASE_URL + "/v1/audio/samples/" + voiceSampleId).openConnection();
                c.setRequestMethod("DELETE");
                c.setConnectTimeout(20000);
                c.setReadTimeout(30000);
                c.setRequestProperty("X-API-Key", apiKey);
                String body = readBody(c);
                if (c.getResponseCode() < 200 || c.getResponseCode() >= 300) throw new Exception(body);
                message = "نمونه صدای ارسال‌شده از سرور حذف شد.";
                ok = true;
            } catch (Exception e) {
                message = "حذف از سرور ناموفق بود: " + e.getMessage();
            } finally {
                if (c != null) c.disconnect();
            }
            final boolean success = ok;
            final String result = message;
            runOnUiThread(() -> {
                if (success) voiceSampleId = null;
                deleteRemoteVoiceButton.setEnabled(voiceSampleId != null);
                status.setText(result);
                status.setTextColor(success ? CYAN : 0xFFFF8A80);
            });
        });
    }

    private void releaseVoiceRecorder() {
        if (voiceRecorder != null) {
            try { voiceRecorder.reset(); } catch (Exception ignored) {}
            try { voiceRecorder.release(); } catch (Exception ignored) {}
            voiceRecorder = null;
        }
    }

    private void playVoiceSample() {
        if (voiceSampleFile == null || !voiceSampleFile.isFile()) {
            status.setText("نمونه‌ای برای پخش وجود ندارد.");
            return;
        }
        try {
            releaseVoicePlayer();
            voicePlayer = new MediaPlayer();
            voicePlayer.setDataSource(voiceSampleFile.getAbsolutePath());
            voicePlayer.setOnPreparedListener(player -> {
                player.start();
                status.setText("در حال پخش نمونه صدای ضبط‌شده...");
            });
            voicePlayer.setOnCompletionListener(player -> {
                releaseVoicePlayer();
                status.setText("پخش نمونه صدا تمام شد.");
            });
            voicePlayer.setOnErrorListener((player, what, extra) -> {
                releaseVoicePlayer();
                status.setText("پخش نمونه صدا ناموفق بود.");
                return true;
            });
            voicePlayer.prepareAsync();
        } catch (Exception e) {
            releaseVoicePlayer();
            status.setText("بازکردن نمونه ناموفق بود: " + e.getMessage());
        }
    }

    private void releaseVoicePlayer() {
        if (voicePlayer != null) {
            try { voicePlayer.stop(); } catch (Exception ignored) {}
            try { voicePlayer.release(); } catch (Exception ignored) {}
            voicePlayer = null;
        }
    }

    private void uploadVoiceSample() {
        if (voiceConsent == null || !voiceConsent.isChecked()) {
            status.setText("برای ارسال، تأیید رضایت الزامی است.");
            return;
        }
        final String apiKey = voiceApiKey.getText().toString().trim();
        if (apiKey.isEmpty()) {
            status.setText("برای ارسال نمونه، کلید API را وارد کن.");
            return;
        }
        if (voiceSampleFile == null || !voiceSampleFile.isFile()) {
            status.setText("ابتدا یک نمونه صدا ضبط کن.");
            return;
        }
        if (voiceSampleFile.length() > 25L * 1024L * 1024L) {
            status.setText("حجم نمونه بیش از سقف ۲۵ مگابایت سرور است.");
            return;
        }
        uploadVoiceButton.setEnabled(false);
        status.setText("در حال ارسال امن نمونه صدا...");
        network.execute(() -> {
            HttpURLConnection c = null;
            String message;
            String uploadedId = null;
            boolean ok = false;
            try {
                String boundary = "----AvangarVoice" + System.currentTimeMillis();
                c = (HttpURLConnection) new URL(API_BASE_URL + "/v1/audio/samples").openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setConnectTimeout(20000);
                c.setReadTimeout(120000);
                c.setRequestProperty("X-API-Key", apiKey);
                c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
                c.setChunkedStreamingMode(64 * 1024);
                try (OutputStream out = c.getOutputStream();
                     InputStream in = new java.io.FileInputStream(voiceSampleFile)) {
                    String prefix = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"consent\"\r\n\r\ntrue\r\n"
                        + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"voice-sample.m4a\"\r\n"
                        + "Content-Type: audio/mp4\r\n\r\n";
                    out.write(prefix.getBytes(StandardCharsets.UTF_8));
                    byte[] buffer = new byte[16384];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
                }
                String body = readBody(c);
                if (c.getResponseCode() < 200 || c.getResponseCode() >= 300) throw new Exception(body);
                JSONObject response = new JSONObject(body);
                uploadedId = response.optString("sample_id", "");
                message = "نمونه با موفقیت دریافت شد. شناسه: " + (uploadedId.isEmpty() ? "ثبت شد" : uploadedId)
                    + "\nتوجه: سرور فقط فایل را ذخیره می‌کند؛ مدل تبدیل صدا/خوانندگی هنوز فعال نیست.";
                ok = true;
            } catch (Exception e) {
                message = "ارسال نمونه ناموفق بود: " + e.getMessage();
            } finally {
                if (c != null) c.disconnect();
            }
            final boolean success = ok;
            final String result = message;
            final String remoteId = uploadedId;
            runOnUiThread(() -> {
                if (success && remoteId != null && !remoteId.isEmpty()) {
                    voiceSampleId = remoteId;
                    deleteRemoteVoiceButton.setEnabled(true);
                }
                status.setText(result);
                status.setTextColor(success ? CYAN : 0xFFFF8A80);
                uploadVoiceButton.setEnabled(voiceSampleFile != null && voiceSampleFile.isFile());
            });
        });
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == VOICE_PERMISSION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) beginVoiceRecording();
            else status.setText("بدون مجوز میکروفون امکان ضبط نمونه صدا وجود ندارد.");
        }
    }

    private EditText edit(String hint, String value) {
        EditText e = new EditText(this);
        e.setSingleLine(true); e.setHint(hint); e.setText(value);
        e.setTextColor(Color.WHITE); e.setHintTextColor(0xFF9EA4B8);
        return e;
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
    private String readBody(HttpURLConnection c) throws Exception {
        InputStream stream = c.getResponseCode() < 400 ? c.getInputStream() : c.getErrorStream();
        StringBuilder body = new StringBuilder();
        if (stream != null) try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line; while ((line = reader.readLine()) != null) body.append(line);
        }
        return body.toString();
    }
    private void checkServer() {
        check.setEnabled(false); check.setText("در حال بررسی...");
        status.setText("در حال ارتباط با سرور آوانگار...");
        network.execute(() -> {
            HttpURLConnection c = null; String result; boolean healthy = false;
            try {
                c = (HttpURLConnection) new URL(API_BASE_URL + "/health").openConnection();
                c.setConnectTimeout(20000); c.setReadTimeout(20000);
                String body = readBody(c);
                healthy = c.getResponseCode() == 200 && body.contains("\"ok\":true");
                result = healthy ? "اتصال موفق؛ سرور آوانگار فعال است.\n" + body : "پاسخ سرور قابل تأیید نیست: " + body;
            } catch (Exception e) { result = "اتصال ناموفق: " + e.getMessage(); }
            finally { if (c != null) c.disconnect(); }
            final boolean ok = healthy; final String message = result;
            runOnUiThread(() -> { status.setText(message); status.setTextColor(ok ? CYAN : 0xFFFF8A80); check.setEnabled(true); check.setText("بررسی دوباره اتصال سرور"); });
        });
    }

    private void checkCapabilities() {
        status.setText("در حال دریافت فهرست قابلیت‌های فعال از سرور...");
        network.execute(() -> {
            HttpURLConnection c = null;
            String message;
            boolean ok = false;
            try {
                c = (HttpURLConnection) new URL(API_BASE_URL + "/v1/capabilities").openConnection();
                c.setConnectTimeout(20000);
                c.setReadTimeout(20000);
                String body = readBody(c);
                if (c.getResponseCode() != 200) throw new Exception(body);
                JSONObject response = new JSONObject(body);
                JSONObject available = response.getJSONObject("available");
                JSONObject notes = response.optJSONObject("notes");
                StringBuilder report = new StringBuilder("وضعیت واقعی موتورهای آوانگار\n");
                String[][] labels = {
                    {"health_check", "سلامت سرور"},
                    {"capability_discovery", "تشخیص قابلیت‌ها"},
                    {"procedural_music_wav", "ساخت موسیقی الگوریتمی WAV"},
                    {"layered_stereo_arrangement", "تنظیم چندلایه استریو"},
                    {"voice_sample_upload", "دریافت نمونه صدا"},
                    {"voice_cloning_or_singing", "شبیه‌سازی صدا و خوانندگی"},
                    {"ai_image_generation_or_editing", "تولید/ویرایش هوشمند تصویر"},
                    {"video_editing_or_generation", "پردازش ویدئویی ابری"}
                };
                for (String[] item : labels) {
                    report.append(item[1]).append(": ")
                          .append(available.optBoolean(item[0], false) ? "فعال" : "غیرفعال")
                          .append('\n');
                }
                if (notes != null) {
                    report.append("\nتوضیح موسیقی: ").append(notes.optString("music", ""));
                    report.append("\nتوضیح صدا: ").append(notes.optString("voice", ""));
                    report.append("\nتوضیح تصویر: ").append(notes.optString("image", ""));
                    report.append("\nتوضیح ویدئو: ").append(notes.optString("video", ""));
                }
                message = report.toString();
                ok = true;
            } catch (Exception e) {
                message = "دریافت قابلیت‌ها ناموفق بود: " + e.getMessage();
            } finally {
                if (c != null) c.disconnect();
            }
            final String result = message;
            final boolean success = ok;
            runOnUiThread(() -> {
                status.setText(result);
                status.setTextColor(success ? CYAN : 0xFFFF8A80);
            });
        });
    }

    private void generateMusic() {
        final String songTitle = title.getText().toString().trim();
        final String songStyle = style.getSelectedItem().toString();
        final String songBpm = bpm.getText().toString().trim();
        final String songDuration = duration.getText().toString().trim();
        int b, d;
        try { b = Integer.parseInt(songBpm); d = Integer.parseInt(songDuration); }
        catch (Exception ex) { status.setText("BPM و مدت باید عدد باشند."); return; }
        if (b < 50 || b > 160 || d < 4 || d > 60) { status.setText("BPM باید 50 تا 160 و مدت 4 تا 60 ثانیه باشد."); return; }
        downloadUrl = null;
        if (downloadButton != null) {
            downloadButton.setEnabled(false);
            downloadButton.setText("در انتظار ساخت موسیقی...");
        }
        generate.setEnabled(false); status.setText("در حال ساخت موسیقی روی سرور...");
        network.execute(() -> {
            HttpURLConnection c = null; String message; String link = null;
            try {
                c = (HttpURLConnection) new URL(API_BASE_URL + "/v1/music/generate").openConnection();
                c.setRequestMethod("POST"); c.setDoOutput(true); c.setConnectTimeout(20000); c.setReadTimeout(60000);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                JSONObject json = new JSONObject();
                json.put("title", songTitle.isEmpty() ? "Avangar composition" : songTitle);
                json.put("style", songStyle); json.put("bpm", b); json.put("duration_seconds", d);
                try (OutputStream out = c.getOutputStream()) { out.write(json.toString().getBytes(StandardCharsets.UTF_8)); }
                String body = readBody(c);
                if (c.getResponseCode() != 200) throw new Exception(body);
                JSONObject response = new JSONObject(body);
                link = API_BASE_URL + response.getString("download_url");
                message = "موسیقی ساخته شد. برای دریافت فایل WAV روی دکمه زیر بزن.";
            } catch (Exception e) { message = "ساخت موسیقی ناموفق بود: " + e.getMessage(); }
            finally { if (c != null) c.disconnect(); }
            final String result = message, url = link;
            runOnUiThread(() -> {
                status.setText(result); status.setTextColor(url == null ? 0xFFFF8A80 : CYAN);
                generate.setEnabled(true);
                if (url != null) {
                    downloadUrl = url;
                    pendingSongTitle = songTitle.isEmpty() ? "Avangar composition" : songTitle;
                    if (downloadButton == null) {
                        downloadButton = new Button(this);
                        downloadButton.setOnClickListener(v -> saveMusicToPhone());
                        rootPage.addView(downloadButton);
                    }
                    downloadButton.setText("ذخیرهٔ WAV: " + pendingSongTitle);
                    downloadButton.setEnabled(true);
                } else if (downloadButton != null) {
                    downloadButton.setText("ساخت ناموفق بود؛ دوباره تلاش کن");
                }
            });
        });
    }
    private void saveMusicToPhone() {
        final String sourceUrl = downloadUrl;
        final String sourceTitle = pendingSongTitle;
        if (sourceUrl == null) {
            status.setText("ابتدا یک قطعه بساز.");
            return;
        }
        downloadButton.setEnabled(false);
        status.setText("در حال دریافت و ذخیرهٔ فایل WAV در گوشی...");
        network.execute(() -> {
            HttpURLConnection c = null;
            String result;
            boolean ok = false;
            Uri savedUri = null;
            File savedFile = null;
            try {
                c = (HttpURLConnection) new URL(sourceUrl).openConnection();
                c.setConnectTimeout(20000);
                c.setReadTimeout(120000);
                c.setRequestMethod("GET");
                if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
                String fileName = safeSongFileStem(sourceTitle) + "-" + System.currentTimeMillis() + ".wav";
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Audio.Media.DISPLAY_NAME, fileName);
                    values.put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav");
                    values.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Avangar");
                    values.put(MediaStore.Audio.Media.IS_PENDING, 1);
                    savedUri = getContentResolver().insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values);
                    if (savedUri == null) throw new Exception("ساخت فایل مقصد ناموفق بود.");
                    try (InputStream in = c.getInputStream();
                         OutputStream out = getContentResolver().openOutputStream(savedUri, "w")) {
                        if (out == null) throw new Exception("فایل مقصد قابل نوشتن نیست.");
                        copyValidatedWav(in, out);
                    }
                    ContentValues ready = new ContentValues();
                    ready.put(MediaStore.Audio.Media.IS_PENDING, 0);
                    getContentResolver().update(savedUri, ready, null, null);
                    result = "فایل موسیقی در پوشهٔ Music/Avangar ذخیره شد.";
                } else {
                    File base = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
                    if (base == null) throw new Exception("فضای ذخیره‌سازی در دسترس نیست.");
                    File folder = new File(base, "Avangar");
                    if (!folder.exists() && !folder.mkdirs()) throw new Exception("ساخت پوشه ناموفق بود.");
                    savedFile = new File(folder, fileName);
                    try (InputStream in = c.getInputStream();
                         OutputStream out = new java.io.FileOutputStream(savedFile)) {
                        copyValidatedWav(in, out);
                    }
                    result = "فایل در فضای موسیقی اختصاصی برنامه ذخیره شد: " + savedFile.getAbsolutePath();
                }
                ok = true;
            } catch (Exception e) {
                if (savedUri != null) getContentResolver().delete(savedUri, null, null);
                if (savedFile != null) savedFile.delete();
                result = "ذخیرهٔ فایل ناموفق بود: " + e.getMessage();
            } finally {
                if (c != null) c.disconnect();
            }
            final boolean success = ok;
            final String message = result;
            runOnUiThread(() -> {
                status.setText(message);
                status.setTextColor(success ? CYAN : 0xFFFF8A80);
                downloadButton.setText(success ? "ذخیرهٔ دوبارهٔ WAV: " + sourceTitle : "تلاش دوباره برای ذخیرهٔ WAV");
                downloadButton.setEnabled(true);
            });
        });
    }

    private String safeSongFileStem(String value) {
        String cleaned = value == null ? "" : value.trim().replaceAll("[^\\p{L}\\p{N}_-]+", "_");
        if (cleaned.length() > 48) cleaned = cleaned.substring(0, 48);
        return cleaned.isEmpty() ? "Avangar" : cleaned;
    }

    private long copyValidatedWav(InputStream in, OutputStream out) throws Exception {
        byte[] header = new byte[12];
        int offset = 0;
        while (offset < header.length) {
            int count = in.read(header, offset, header.length - offset);
            if (count < 0) throw new Exception("فایل دریافتی WAV کامل نیست.");
            offset += count;
        }
        if (header[0] != 'R' || header[1] != 'I' || header[2] != 'F' || header[3] != 'F'
                || header[8] != 'W' || header[9] != 'A' || header[10] != 'V' || header[11] != 'E') {
            throw new Exception("فایل دریافتی قالب WAV معتبر ندارد.");
        }
        out.write(header);
        long total = header.length;
        byte[] buffer = new byte[16384];
        int count;
        while ((count = in.read(buffer)) != -1) {
            out.write(buffer, 0, count);
            total += count;
        }
        if (total <= 44) throw new Exception("فایل WAV خالی یا ناقص است.");
        return total;
    }

    @Override protected void onDestroy() {
        if (voiceRecording) {
            try { voiceRecorder.stop(); } catch (Exception ignored) {}
            voiceRecording = false;
        }
        releaseVoiceRecorder();
        releaseVoicePlayer();
        network.shutdownNow();
        super.onDestroy();
    }
}

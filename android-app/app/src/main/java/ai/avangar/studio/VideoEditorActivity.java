package ai.avangar.studio;

import android.app.Activity;
import android.os.Bundle;
import android.os.Environment;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class VideoEditorActivity extends Activity {
    private static final int PICK_VIDEO = 5101;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Uri selectedVideo;
    private TextView status;
    private EditText startField, endField;
    private Button exportButton;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(20,23,39));
        getWindow().setNavigationBarColor(Color.rgb(16,18,29));
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18),dp(24),dp(18),dp(24));
        page.setBackgroundColor(Color.rgb(16,18,29));
        scroll.addView(page);
        page.addView(label("تدوین ویدئوی آوانگار",24,Color.WHITE,true));
        page.addView(label("برش محلی MP4 بدون آپلود و بدون نیاز به اینترنت. خروجی با کیفیت اصلیِ جریان‌های صوت و تصویر ذخیره می‌شود.",14,0xFFB8BBCB,false));
        Button choose = button("انتخاب ویدئو از گوشی");
        choose.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("video/*");
            startActivityForResult(i,PICK_VIDEO);
        });
        page.addView(choose);
        page.addView(label("شروع برش (ثانیه)",15,Color.WHITE,true));
        startField = field("0");
        page.addView(startField);
        page.addView(label("پایان برش (ثانیه)",15,Color.WHITE,true));
        endField = field("15");
        page.addView(endField);
        exportButton = button("برش و ذخیره ویدئو");
        exportButton.setOnClickListener(v -> exportVideo());
        page.addView(exportButton);
        status = label("هنوز ویدئویی انتخاب نشده است.",13,0xFFB8BBCB,false);
        page.addView(status);
        setContentView(scroll);
    }

    private void exportVideo() {
        if (selectedVideo == null) {
            Toast.makeText(this,"ابتدا یک ویدئو انتخاب کن.",Toast.LENGTH_SHORT).show();
            return;
        }
        final double start, end;
        try {
            start = Double.parseDouble(startField.getText().toString().trim());
            end = Double.parseDouble(endField.getText().toString().trim());
        } catch (Exception e) {
            status.setText("زمان شروع و پایان باید عدد باشند."); return;
        }
        if (start < 0 || end <= start || end - start < 0.5 || end > 3600) {
            status.setText("بازه نامعتبر است؛ حداقل طول ۰٫۵ ثانیه و حداکثر زمان ۳۶۰۰ ثانیه است."); return;
        }
        final Uri input = selectedVideo;
        exportButton.setEnabled(false);
        status.setText("در حال برش ویدئو؛ لطفاً برنامه را نبند...");
        worker.execute(() -> {
            String result;
            try {
                File output = new File(getCacheDir(),"avangar_trim_"+System.currentTimeMillis()+".mp4");
                trim(input,output,start,end);
                Uri saved = publish(output);
                output.delete();
                result = "برش با موفقیت ذخیره شد: "+saved;
            } catch (Exception e) {
                result = "برش انجام نشد: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());
            }
            final String message = result;
            runOnUiThread(() -> {
                status.setText(message);
                exportButton.setEnabled(true);
            });
        });
    }

    private void trim(Uri source, File destination, double startSeconds, double endSeconds) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        MediaMuxer muxer = null;
        ParcelFileDescriptor pfd = null;
        boolean muxerStarted = false;
        try {
            pfd = getContentResolver().openFileDescriptor(source,"r");
            if (pfd == null) throw new Exception("فایل ورودی باز نشد");
            extractor.setDataSource(pfd.getFileDescriptor());
            int[] outputTracks = new int[extractor.getTrackCount()];
            java.util.Arrays.fill(outputTracks,-1);
            int videoTrack = -1;
            int tracks = 0;
            for (int i=0;i<extractor.getTrackCount();i++) {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime != null && (mime.startsWith("video/") || mime.startsWith("audio/"))) {
                    outputTracks[i] = tracks;
                    if (mime.startsWith("video/") && videoTrack < 0) videoTrack = i;
                    tracks++;
                }
            }
            if (tracks == 0 || videoTrack < 0) throw new Exception("ویدئوی قابل پردازش پیدا نشد");
            muxer = new MediaMuxer(destination.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            for (int i=0;i<extractor.getTrackCount();i++) {
                if (outputTracks[i] >= 0) {
                    MediaFormat format = extractor.getTrackFormat(i);
                    outputTracks[i] = muxer.addTrack(format);
                }
            }
            MediaFormat videoFormat = extractor.getTrackFormat(videoTrack);
            if (videoFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                int rotation = videoFormat.getInteger(MediaFormat.KEY_ROTATION);
                if (rotation != 0) muxer.setOrientationHint(rotation);
            }
            long requestedStart = (long)(startSeconds*1000000L);
            long requestedEnd = (long)(endSeconds*1000000L);
            extractor.selectTrack(videoTrack);
            extractor.seekTo(requestedStart,MediaExtractor.SEEK_TO_NEXT_SYNC);
            long actualStart = extractor.getSampleTime();
            if (actualStart < 0 || actualStart >= requestedEnd) throw new Exception("در این بازه فریم ویدئویی وجود ندارد");
            extractor.unselectTrack(videoTrack);
            for (int i=0;i<extractor.getTrackCount();i++) if(outputTracks[i]>=0) extractor.selectTrack(i);
            extractor.seekTo(actualStart,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            muxer.start();
            muxerStarted = true;
            ByteBuffer buffer = ByteBuffer.allocate(16*1024*1024);
            MediaCodecBufferInfoCompat info = new MediaCodecBufferInfoCompat();
            while (true) {
                int track = extractor.getSampleTrackIndex();
                if (track < 0) break;
                long time = extractor.getSampleTime();
                if (time < 0 || time > requestedEnd) break;
                if (time >= actualStart && outputTracks[track] >= 0) {
                    buffer.clear();
                    int size = extractor.readSampleData(buffer,0);
                    if (size < 0) break;
                    info.offset=0; info.size=size; info.presentationTimeUs=time-actualStart;
                    info.flags=extractor.getSampleFlags();
                    muxer.writeSampleData(outputTracks[track],buffer,info.toAndroidInfo());
                }
                if (!extractor.advance()) break;
            }
            if (destination.length() < 1024) throw new Exception("خروجی ویدئو خالی است");
        } finally {
            if (muxer != null) {
                try { if (muxerStarted) muxer.stop(); } catch(Exception ignored) {}
                try { muxer.release(); } catch(Exception ignored) {}
            }
            try { extractor.release(); } catch(Exception ignored) {}
            try { if (pfd != null) pfd.close(); } catch(Exception ignored) {}
        }
    }

    private static class MediaCodecBufferInfoCompat {
        int offset,size,flags; long presentationTimeUs;
        android.media.MediaCodec.BufferInfo toAndroidInfo() {
            android.media.MediaCodec.BufferInfo b = new android.media.MediaCodec.BufferInfo();
            b.set(offset,size,presentationTimeUs,flags); return b;
        }
    }

    private Uri publish(File file) throws Exception {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Video.Media.DISPLAY_NAME,"Avangar_"+System.currentTimeMillis()+".mp4");
            values.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");
            values.put(MediaStore.Video.Media.RELATIVE_PATH,Environment.DIRECTORY_MOVIES+"/Avangar");
            Uri uri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values);
            if (uri == null) throw new Exception("ساخت فایل خروجی در گالری ناموفق بود");
            try (InputStream in = new FileInputStream(file);
                 java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new Exception("فایل مقصد باز نشد");
                byte[] data = new byte[65536]; int n;
                while ((n=in.read(data))!=-1) out.write(data,0,n);
            }
            return uri;
        } else {
            File dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
            if (dir == null) throw new Exception("پوشه ذخیره‌سازی در دسترس نیست");
            File target = new File(dir,"Avangar_"+System.currentTimeMillis()+".mp4");
            try (InputStream in = new FileInputStream(file); FileOutputStream out = new FileOutputStream(target)) {
                byte[] data = new byte[65536]; int n;
                while ((n=in.read(data))!=-1) out.write(data,0,n);
            }
            return Uri.fromFile(target);
        }
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if (requestCode==PICK_VIDEO && resultCode==RESULT_OK && data!=null) {
            selectedVideo=data.getData();
            if (selectedVideo!=null) {
                try { getContentResolver().takePersistableUriPermission(selectedVideo,data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION)); } catch(Exception ignored) {}
                status.setText("ویدئو انتخاب شد. زمان شروع و پایان را وارد کن.");
            }
        }
    }
    private EditText field(String value) {
        EditText e=new EditText(this); e.setSingleLine(true); e.setInputType( android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setText(value); e.setTextColor(Color.WHITE); e.setHintTextColor(0xFF9EA4B8); return e;
    }
    private Button button(String title) { Button b=new Button(this); b.setText(title); return b; }
    private TextView label(String value,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if(bold)t.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);
        t.setPadding(0,dp(6),0,dp(6)); return t;
    }
    private int dp(int n) { return (int)(n*getResources().getDisplayMetrics().density+0.5f); }
    @Override protected void onDestroy() { worker.shutdownNow(); super.onDestroy(); }
}

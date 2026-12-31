package ai.avangar.studio;

import android.app.Activity;
import android.os.Bundle;
import android.os.Environment;
import android.content.ContentValues;
import android.content.Intent;
import android.content.ClipData;
import android.graphics.Color;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaMetadataRetriever;
import android.widget.VideoView;
import android.widget.MediaController;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class VideoEditorActivity extends Activity {
    private static final int PICK_VIDEO = 5101;
    private static final int PICK_CLIPS = 5102;
    private static final int PICK_MUSIC = 5103;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Uri selectedVideo;
    private Uri selectedMusic;
    private TextView musicInfo;
    private EditText originalVolumeField, musicVolumeField, musicOffsetField;
    private Button mixButton;
    private final ArrayList<Uri> selectedClips = new ArrayList<>();
    private TextView clipsInfo;
    private Button joinButton;
    private TextView status;
    private EditText startField, endField;
    private Button exportButton, setStartButton, setEndButton;
    private VideoView preview;
    private TextView mediaInfo;
    private long selectedDurationMs = -1;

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
        Button chooseClips = button("انتخاب چند ویدئو برای ساخت یک کلیپ");
        chooseClips.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("video/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(i, PICK_CLIPS);
        });
        page.addView(chooseClips);
        clipsInfo = label("هنوز کلیپی برای ادغام انتخاب نشده است.",13,0xFFB8BBCB,false);
        page.addView(clipsInfo);
        joinButton = button("ادغام کلیپ‌های انتخاب‌شده و ذخیره MP4");
        joinButton.setOnClickListener(v -> joinSelectedClips());
        joinButton.setEnabled(false);
        page.addView(joinButton);
        page.addView(label("میکس موسیقی پس‌زمینه با ویدئو",18,Color.WHITE,true));
        page.addView(label("صدای اصلی و موسیقی جداگانه تنظیم می‌شوند و در خروجی MP4 واقعاً با هم ترکیب می‌شوند.",13,0xFFB8BBCB,false));
        Button chooseMusic = button("انتخاب موسیقی از گوشی");
        chooseMusic.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("audio/*");
            startActivityForResult(i, PICK_MUSIC);
        });
        page.addView(chooseMusic);
        musicInfo = label("هنوز موسیقی پس‌زمینه‌ای انتخاب نشده است.",13,0xFFB8BBCB,false);
        page.addView(musicInfo);
        page.addView(label("بلندی صدای اصلی ویدئو (درصد)",14,Color.WHITE,true));
        originalVolumeField = field("100");
        page.addView(originalVolumeField);
        page.addView(label("بلندی موسیقی پس‌زمینه (درصد)",14,Color.WHITE,true));
        musicVolumeField = field("35");
        page.addView(musicVolumeField);
        page.addView(label("شروع پخش موسیقی از چند ثانیه بعد",14,Color.WHITE,true));
        musicOffsetField = field("0");
        page.addView(musicOffsetField);
        mixButton = button("میکس و ذخیره ویدئوی نهایی");
        mixButton.setEnabled(false);
        mixButton.setOnClickListener(v -> mixBackgroundMusic());
        page.addView(mixButton);
        mediaInfo = label("اطلاعات ویدئو پس از انتخاب نمایش داده می‌شود.",13,0xFFB8BBCB,false);
        page.addView(mediaInfo);
        preview = new VideoView(this);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-1, dp(220));
        previewParams.topMargin = dp(8);
        previewParams.bottomMargin = dp(8);
        page.addView(preview, previewParams);
        MediaController controller = new MediaController(this);
        controller.setAnchorView(preview);
        preview.setMediaController(controller);
        preview.setOnErrorListener((mp, what, extra) -> {
            status.setText("پیش‌نمایش این قالب/کدک روی دستگاه پشتیبانی نمی‌شود؛ ممکن است برش بدون پیش‌نمایش همچنان ممکن باشد.");
            return true;
        });
        page.addView(label("شروع برش (ثانیه)",15,Color.WHITE,true));
        startField = field("0");
        page.addView(startField);
        setStartButton = button("ثبت موقعیت فعلی پخش به‌عنوان شروع");
        setStartButton.setOnClickListener(vw -> setTrimPoint(true));
        page.addView(setStartButton);
        page.addView(label("پایان برش (ثانیه)",15,Color.WHITE,true));
        endField = field("15");
        page.addView(endField);
        setEndButton = button("ثبت موقعیت فعلی پخش به‌عنوان پایان");
        setEndButton.setOnClickListener(vw -> setTrimPoint(false));
        page.addView(setEndButton);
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
        if (start < 0 || end <= start || end - start < 0.5 || end > 3600 || (selectedDurationMs > 0 && end * 1000 > selectedDurationMs + 250)) {
            status.setText("بازه نامعتبر است؛ حداقل طول ۰٫۵ ثانیه و حداکثر زمان ۳۶۰۰ ثانیه است."); return;
        }
        final Uri input = selectedVideo;
        exportButton.setEnabled(false);
        status.setText("در حال برش ویدئو؛ لطفاً برنامه را نبند...");
        worker.execute(() -> {
            String result;
            File output = new File(getCacheDir(),"avangar_trim_"+System.currentTimeMillis()+".mp4");
            try {
                trim(input,output,start,end);
                Uri saved = publish(output);
                result = "برش با موفقیت ذخیره شد: "+saved;
            } catch (Exception e) {
                result = "برش انجام نشد: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());
            } finally {
                if (output.exists()) output.delete();
            }
            final String message = result;
            runOnUiThread(() -> {
                status.setText(message);
                status.setTextColor(message.startsWith("برش با موفقیت") ? 0xFF55D6C2 : 0xFFFF8A80);
                exportButton.setEnabled(true);
            });
        });
    }

 

    private void mixBackgroundMusic() {
        if (selectedVideo == null || selectedMusic == null) {
            status.setText("ابتدا یک ویدئو و یک فایل موسیقی انتخاب کن."); return;
        }
        final int originalVolume, musicVolume;
        final double offsetSeconds;
        try {
            originalVolume = Integer.parseInt(originalVolumeField.getText().toString().trim());
            musicVolume = Integer.parseInt(musicVolumeField.getText().toString().trim());
            offsetSeconds = Double.parseDouble(musicOffsetField.getText().toString().trim());
        } catch (Exception e) { status.setText("درصد صدا و زمان شروع موسیقی باید عدد معتبر باشند."); return; }
        if (originalVolume < 0 || originalVolume > 100 || musicVolume < 0 || musicVolume > 100
                || offsetSeconds < 0 || offsetSeconds > 3600
                || (selectedDurationMs > 0 && offsetSeconds * 1000 >= selectedDurationMs)) {
            status.setText("درصد صدا باید بین صفر تا ۱۰۰ و زمان شروع موسیقی داخل مدت ویدئو باشد."); return;
        }
        final Uri videoUri = selectedVideo, musicUri = selectedMusic;
        final long musicOffsetUs = (long)(offsetSeconds * 1000000L);
        mixButton.setEnabled(false); exportButton.setEnabled(false); joinButton.setEnabled(false);
        status.setText("در حال میکس واقعی صدا و رندر MP4؛ بسته به طول ویدئو ممکن است زمان ببرد...");
        final File output = new File(getCacheDir(), "avangar_mix_" + System.currentTimeMillis() + ".mp4");
        try {
            androidx.media3.common.MediaItem videoItem = androidx.media3.common.MediaItem.fromUri(videoUri);
            androidx.media3.transformer.EditedMediaItem editedVideo =
                    new androidx.media3.transformer.EditedMediaItem.Builder(videoItem)
                            .setEffects(new androidx.media3.transformer.Effects(
                                    java.util.Collections.singletonList(createGainProcessor(originalVolume / 100f)),
                                    java.util.Collections.emptyList())).build();
            androidx.media3.transformer.EditedMediaItemSequence videoSequence =
                    androidx.media3.transformer.EditedMediaItemSequence.withAudioAndVideoFrom(
                            java.util.Collections.singletonList(editedVideo));
            androidx.media3.common.MediaItem musicItem = androidx.media3.common.MediaItem.fromUri(musicUri);
            androidx.media3.transformer.EditedMediaItem editedMusic =
                    new androidx.media3.transformer.EditedMediaItem.Builder(musicItem)
                            .setRemoveVideo(true)
                            .setEffects(new androidx.media3.transformer.Effects(
                                    java.util.Collections.singletonList(createGainProcessor(musicVolume / 100f)),
                                    java.util.Collections.emptyList())).build();
            java.util.Set<Integer> audioTrack = java.util.Collections.singleton(androidx.media3.common.C.TRACK_TYPE_AUDIO);
            androidx.media3.transformer.EditedMediaItemSequence.Builder musicBuilder =
                    new androidx.media3.transformer.EditedMediaItemSequence.Builder(audioTrack);
            if (musicOffsetUs > 0) musicBuilder.addGap(musicOffsetUs);
            androidx.media3.transformer.EditedMediaItemSequence musicSequence = musicBuilder.addItem(editedMusic).build();
            androidx.media3.transformer.Composition composition =
                    new androidx.media3.transformer.Composition.Builder(videoSequence, musicSequence).build();
            androidx.media3.transformer.Transformer transformer =
                    new androidx.media3.transformer.Transformer.Builder(this)
                            .addListener(new androidx.media3.transformer.Transformer.Listener() {
                                @Override public void onCompleted(
                                        androidx.media3.transformer.Composition finishedComposition,
                                        androidx.media3.transformer.ExportResult exportResult) {
                                    worker.execute(() -> {
                                        String message;
                                        try {
                                            if (!output.isFile() || output.length() < 1024) throw new Exception("فایل خروجی معتبر ساخته نشد.");
                                            Uri saved = publish(output);
                                            message = "میکس ویدئو با موفقیت رندر و ذخیره شد: " + saved
                                                    + "\nحجم خروجی: " + (output.length() / 1024) + " کیلوبایت";
                                        } catch (Exception e) { message = "رندر تمام شد اما ذخیره خروجی ناموفق بود: " + e.getMessage(); }
                                        finally { output.delete(); }
                                        final String result = message;
                                        runOnUiThread(() -> {
                                            status.setText(result); status.setTextColor(0xFF55D6C2);
                                            mixButton.setEnabled(selectedVideo != null && selectedMusic != null);
                                            exportButton.setEnabled(true); joinButton.setEnabled(selectedClips.size() >= 2);
                                        });
                                    });
                                }
                                @Override public void onError(
                                        androidx.media3.transformer.Composition failedComposition,
                                        androidx.media3.transformer.ExportResult exportResult,
                                        androidx.media3.transformer.ExportException exception) {
                                    output.delete();
                                    status.setText("میکس انجام نشد: " + (exception.getMessage() == null
                                            ? exception.getErrorCodeName() : exception.getMessage()));
                                    status.setTextColor(0xFFFF8A80);
                                    mixButton.setEnabled(selectedVideo != null && selectedMusic != null);
                                    exportButton.setEnabled(true); joinButton.setEnabled(selectedClips.size() >= 2);
                                }
                            }).build();
            transformer.start(composition, output.getAbsolutePath());
        } catch (Exception e) {
            output.delete();
            status.setText("شروع میکس ناموفق بود: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            status.setTextColor(0xFFFF8A80);
            mixButton.setEnabled(selectedVideo != null && selectedMusic != null);
            exportButton.setEnabled(true); joinButton.setEnabled(selectedClips.size() >= 2);
        }
    }

    private androidx.media3.common.audio.GainProcessor createGainProcessor(final float gain) {
        return new androidx.media3.common.audio.GainProcessor(
                new androidx.media3.common.audio.GainProcessor.GainProvider() {
                    @Override public float getGainFactorAtSamplePosition(long samplePosition, int sampleRate) { return gain; }
                    @Override public long isUnityUntil(long samplePosition, int sampleRate) {
                        return gain == 1f ? androidx.media3.common.C.TIME_END_OF_SOURCE : androidx.media3.common.C.TIME_UNSET;
                    }
                });
    }

    private void addSelectedClip(Uri uri, Intent data) {
        if (uri == null || selectedClips.contains(uri)) return;
        try { getContentResolver().takePersistableUriPermission(uri, data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
        selectedClips.add(uri);
    }
    private void joinSelectedClips() {
        if (selectedClips.size() < 2) { status.setText("برای ادغام، حداقل دو ویدئو انتخاب کن."); return; }
        final ArrayList<Uri> inputs = new ArrayList<>(selectedClips);
        joinButton.setEnabled(false); exportButton.setEnabled(false);
        status.setText("در حال بررسی سازگاری و ادغام کلیپ‌ها...");
        worker.execute(() -> {
            String result;
            File output = new File(getCacheDir(), "avangar_join_" + System.currentTimeMillis() + ".mp4");
            try {
                concatenate(inputs, output);
                Uri saved = publish(output);
                result = "ادغام با موفقیت ذخیره شد: " + saved;
            } catch (Exception e) {
                result = "ادغام انجام نشد: " + (e.getMessage()==null ? e.getClass().getSimpleName() : e.getMessage());
            } finally {
                if (output.exists()) output.delete();
            }
            final String message = result;
            runOnUiThread(() -> {
                status.setText(message);
                status.setTextColor(message.startsWith("ادغام با موفقیت") ? 0xFF55D6C2 : 0xFFFF8A80);
                joinButton.setEnabled(selectedClips.size() >= 2);
                exportButton.setEnabled(true);
            });
        });
    }
    private void concatenate(List<Uri> inputs, File destination) throws Exception {
        MediaMuxer muxer = null; boolean started = false;
        ArrayList<MediaExtractor> extractors = new ArrayList<>();
        ArrayList<ParcelFileDescriptor> descriptors = new ArrayList<>();
        try {
            MediaExtractor first = openExtractor(inputs.get(0), extractors, descriptors);
            int firstVideo = -1;
            ArrayList<Integer> firstTracks = new ArrayList<>();
            ArrayList<MediaFormat> referenceFormats = new ArrayList<>();
            for (int i=0;i<first.getTrackCount();i++) {
                MediaFormat fmt=first.getTrackFormat(i); String mime=fmt.getString(MediaFormat.KEY_MIME);
                if (mime!=null && (mime.startsWith("video/") || mime.startsWith("audio/"))) {
                    if (mime.startsWith("video/") && firstVideo<0) firstVideo=i;
                    firstTracks.add(i); referenceFormats.add(fmt);
                }
            }
            if (firstVideo<0) throw new Exception("کلیپ اول جریان ویدئویی معتبر ندارد.");
            muxer=new MediaMuxer(destination.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int[] muxTracks=new int[firstTracks.size()];
            for(int i=0;i<firstTracks.size();i++) muxTracks[i]=muxer.addTrack(referenceFormats.get(i));
            MediaFormat vf=first.getTrackFormat(firstVideo);
            if(vf.containsKey(MediaFormat.KEY_ROTATION)){int rotation=vf.getInteger(MediaFormat.KEY_ROTATION);if(rotation!=0)muxer.setOrientationHint(rotation);}
            muxer.start(); started=true;
            long offsetUs=0;
            int referenceRotation=readRotationDegrees(inputs.get(0));
            for(int ci=0;ci<inputs.size();ci++){
                MediaExtractor ex=ci==0?first:openExtractor(inputs.get(ci),extractors,descriptors);
                int[] map=new int[ex.getTrackCount()]; java.util.Arrays.fill(map,-1);
                boolean[] used=new boolean[referenceFormats.size()]; int videos=0;
                for(int t=0;t<ex.getTrackCount();t++){
                    MediaFormat candidate=ex.getTrackFormat(t); String mime=candidate.getString(MediaFormat.KEY_MIME);
                    if(mime==null || !(mime.startsWith("video/")||mime.startsWith("audio/")))continue;
                    int match=-1;
                    for(int r=0;r<referenceFormats.size();r++)if(!used[r]&&sameTrackFormat(referenceFormats.get(r),candidate)){match=r;break;}
                    if(match<0)throw new Exception("قالب صوت/تصویر کلیپ شماره "+(ci+1)+" با کلیپ اول سازگار نیست؛ کدک و مشخصات اصلی باید یکسان باشند.");
                    map[t]=match;used[match]=true;if(mime.startsWith("video/"))videos++;ex.selectTrack(t);
                }
                if(videos==0)throw new Exception("کلیپ شماره "+(ci+1)+" جریان ویدئویی ندارد.");
                for(boolean matched:used)if(!matched)throw new Exception("تعداد یا نوع جریان‌های صوتی/تصویری کلیپ شماره "+(ci+1)+" با کلیپ اول یکسان نیست.");
                int rotation=readRotationDegrees(inputs.get(ci));
                if(rotation!=referenceRotation)throw new Exception("زاویه چرخش کلیپ شماره "+(ci+1)+" با کلیپ اول متفاوت است؛ ابتدا جهت ویدئوها را یکسان کن.");
                long duration=readDurationUs(inputs.get(ci));if(duration<=0)throw new Exception("مدت کلیپ شماره "+(ci+1)+" قابل خواندن نیست.");
                if(ci>0)ex.seekTo(0,MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                long clipBaseUs=ex.getSampleTime();
                if(clipBaseUs<0)throw new Exception("نمونه قابل خواندن در کلیپ شماره "+(ci+1)+" پیدا نشد.");
                ByteBuffer buffer=ByteBuffer.allocate(16*1024*1024);
                android.media.MediaCodec.BufferInfo info=new android.media.MediaCodec.BufferInfo();
                while(true){
                    int track=ex.getSampleTrackIndex();if(track<0)break;
                    long pts=ex.getSampleTime();if(pts<0)break;
                    buffer.clear();int size=ex.readSampleData(buffer,0);if(size<0)break;
                    info.set(0,size,offsetUs+Math.max(0L,pts-clipBaseUs),ex.getSampleFlags());
                    muxer.writeSampleData(muxTracks[map[track]],buffer,info);
                    if(!ex.advance())break;
                }
                offsetUs+=duration;
                for(int t=0;t<map.length;t++)if(map[t]>=0)try{ex.unselectTrack(t);}catch(Exception ignored){}
            }
            if(destination.length()<1024)throw new Exception("فایل خروجی خالی است.");
        } finally {
            if(muxer!=null){try{if(started)muxer.stop();}catch(Exception ignored){}try{muxer.release();}catch(Exception ignored){}}
            for(MediaExtractor ex:extractors)try{ex.release();}catch(Exception ignored){}
            for(ParcelFileDescriptor d:descriptors)try{d.close();}catch(Exception ignored){}
        }
    }
    private MediaExtractor openExtractor(Uri uri,ArrayList<MediaExtractor> extractors,ArrayList<ParcelFileDescriptor> descriptors)throws Exception{
        ParcelFileDescriptor pfd=getContentResolver().openFileDescriptor(uri,"r");if(pfd==null)throw new Exception("یکی از فایل‌های انتخاب‌شده باز نشد.");
        descriptors.add(pfd);MediaExtractor ex=new MediaExtractor();ex.setDataSource(pfd.getFileDescriptor());extractors.add(ex);return ex;
    }
    private boolean sameTrackFormat(MediaFormat a,MediaFormat b){
        String ma=a.getString(MediaFormat.KEY_MIME),mb=b.getString(MediaFormat.KEY_MIME);if(ma==null||!ma.equals(mb))return false;
        String[] keys={MediaFormat.KEY_WIDTH,MediaFormat.KEY_HEIGHT,MediaFormat.KEY_SAMPLE_RATE,MediaFormat.KEY_CHANNEL_COUNT,MediaFormat.KEY_FRAME_RATE,MediaFormat.KEY_PROFILE,MediaFormat.KEY_LEVEL};
        for(String key:keys){if(a.containsKey(key)!=b.containsKey(key))return false;if(a.containsKey(key)&&a.getInteger(key)!=b.getInteger(key))return false;}return true;
    }
    private int readRotationDegrees(Uri uri)throws Exception{
        MediaMetadataRetriever r=new MediaMetadataRetriever();
        try{r.setDataSource(this,uri);String value=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);return value==null?0:Integer.parseInt(value);}
        finally{r.release();}
    }
    private long readDurationUs(Uri uri)throws Exception{
        MediaMetadataRetriever r=new MediaMetadataRetriever();try{r.setDataSource(this,uri);String d=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);return d==null?-1:Long.parseLong(d)*1000L;}finally{r.release();}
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

    // Publish atomically: incomplete exports must never appear as finished gallery videos.
    private Uri publish(File file) throws Exception {
        if (file == null || !file.isFile() || file.length() < 1024) {
            throw new Exception("فایل موقت خروجی معتبر یا کامل نیست.");
        }
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Video.Media.DISPLAY_NAME,"Avangar_"+System.currentTimeMillis()+".mp4");
            values.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");
            values.put(MediaStore.Video.Media.RELATIVE_PATH,Environment.DIRECTORY_MOVIES+"/Avangar");
            values.put(MediaStore.Video.Media.IS_PENDING,1);
            Uri uri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values);
            if (uri == null) throw new Exception("ساخت فایل خروجی در گالری ناموفق بود");
            boolean published = false;
            try {
                try (InputStream in = new FileInputStream(file);
                     java.io.OutputStream out = getContentResolver().openOutputStream(uri,"w")) {
                    if (out == null) throw new Exception("فایل مقصد باز نشد");
                    byte[] data = new byte[65536]; int n;
                    while ((n=in.read(data))!=-1) out.write(data,0,n);
                    out.flush();
                }
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.Video.Media.IS_PENDING,0);
                int updated = getContentResolver().update(uri,ready,null,null);
                if (updated != 1) throw new Exception("ثبت نهایی فایل در گالری ناموفق بود.");
                published = true;
                return uri;
            } finally {
                if (!published) {
                    try { getContentResolver().delete(uri,null,null); } catch (Exception ignored) {}
                }
            }
        } else {
            File dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
            if (dir == null) throw new Exception("پوشه ذخیره‌سازی در دسترس نیست");
            File target = new File(dir,"Avangar_"+System.currentTimeMillis()+".mp4");
            boolean published = false;
            try {
                try (InputStream in = new FileInputStream(file); FileOutputStream out = new FileOutputStream(target)) {
                    byte[] data = new byte[65536]; int n;
                    while ((n=in.read(data))!=-1) out.write(data,0,n);
                    out.getFD().sync();
                }
                if (target.length() < 1024) throw new Exception("فایل ذخیره‌شده ناقص است.");
                published = true;
                return Uri.fromFile(target);
            } finally {
                if (!published && target.exists()) target.delete();
            }
        }
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if (requestCode==PICK_CLIPS && resultCode==RESULT_OK && data!=null) {
            selectedClips.clear();
            ClipData clipData = data.getClipData();
            if (clipData != null) {
                for (int i=0;i<clipData.getItemCount();i++) addSelectedClip(clipData.getItemAt(i).getUri(), data);
            } else if (data.getData()!=null) addSelectedClip(data.getData(), data);
            clipsInfo.setText(selectedClips.size()+" کلیپ انتخاب شده است. ترتیب ادغام مطابق ترتیب انتخاب است.");
            joinButton.setEnabled(selectedClips.size() >= 2);
        }
        if (requestCode==PICK_MUSIC && resultCode==RESULT_OK && data!=null) {
            selectedMusic = data.getData();
            if (selectedMusic != null) {
                try { getContentResolver().takePersistableUriPermission(selectedMusic,
                        data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
                musicInfo.setText("موسیقی پس‌زمینه انتخاب شد: " + selectedMusic.getLastPathSegment());
                if (mixButton != null) mixButton.setEnabled(selectedVideo != null);
                status.setText("موسیقی انتخاب شد. درصد صدای اصلی، موسیقی و زمان شروع را تنظیم کن.");
            }
        }
        if (requestCode==PICK_VIDEO && resultCode==RESULT_OK && data!=null) {
            selectedVideo=data.getData();
            if (selectedVideo!=null) {
                try { getContentResolver().takePersistableUriPermission(selectedVideo,data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION)); } catch(Exception ignored) {}
                selectedDurationMs = -1;
                status.setText("ویدئو انتخاب شد؛ در حال خواندن مشخصات و آماده‌سازی پیش‌نمایش...");
                preview.setVideoURI(selectedVideo);
                if (mixButton != null) mixButton.setEnabled(selectedMusic != null);
                preview.setOnPreparedListener(player -> {
                    selectedDurationMs = player.getDuration();
                    int seconds = (int)Math.ceil(selectedDurationMs / 1000.0);
                    if (endField != null) endField.setText(String.valueOf(Math.min(15, Math.max(1, seconds))));
                    mediaInfo.setText(readVideoInfo(selectedVideo, selectedDurationMs));
                    status.setText("پیش‌نمایش آماده است. با کنترل پخش، نقطه شروع و پایان را مستقیماً انتخاب کن.");
                });
                preview.setOnCompletionListener(player -> status.setText("پیش‌نمایش تمام شد؛ می‌توانی نقطه پایان را ثبت کنی."));
            }
        }
    }
    private void setTrimPoint(boolean isStart) {
        if (selectedVideo == null || preview == null) {
            status.setText("ابتدا ویدئو را انتخاب کن.");
            return;
        }
        int positionMs = preview.getCurrentPosition();
        String seconds = String.format(java.util.Locale.US, "%.2f", positionMs / 1000.0);
        if (isStart) {
            startField.setText(seconds);
            if (selectedDurationMs > positionMs + 500) {
                double currentEnd;
                try { currentEnd = Double.parseDouble(endField.getText().toString()); }
                catch (Exception ignored) { currentEnd = -1; }
                if (currentEnd <= positionMs / 1000.0) endField.setText(String.format(java.util.Locale.US, "%.2f", Math.min(selectedDurationMs / 1000.0, positionMs / 1000.0 + 5.0)));
            }
            status.setText("نقطه شروع روی " + seconds + " ثانیه تنظیم شد.");
        } else {
            endField.setText(seconds);
            status.setText("نقطه پایان روی " + seconds + " ثانیه تنظیم شد.");
        }
    }

    private String readVideoInfo(Uri uri, long durationMs) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(this, uri);
            String width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            String rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            String size = "نامشخص";
            try (ParcelFileDescriptor descriptor = getContentResolver().openFileDescriptor(uri, "r")) {
                if (descriptor != null) size = android.text.format.Formatter.formatFileSize(this, descriptor.getStatSize());
            } catch (Exception ignored) {}
            return "مدت: " + String.format(java.util.Locale.US, "%.1f", durationMs / 1000.0)
                + " ثانیه | ابعاد: " + (width == null ? "؟" : width) + "×" + (height == null ? "؟" : height)
                + " | چرخش: " + (rotation == null ? "0" : rotation) + "° | حجم: " + size;
        } catch (Exception e) {
            return "مدت: " + String.format(java.util.Locale.US, "%.1f", durationMs / 1000.0) + " ثانیه | مشخصات کامل قابل خواندن نیست.";
        } finally {
            try { retriever.release(); } catch (Exception ignored) {}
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
    @Override protected void onDestroy() {
        if (preview != null) {
            try { preview.stopPlayback(); } catch (Exception ignored) {}
        }
        worker.shutdownNow();
        super.onDestroy();
    }
}

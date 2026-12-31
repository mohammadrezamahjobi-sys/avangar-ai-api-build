package ai.avangar.studio;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Matrix;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.net.Uri;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class ImageEditorActivity extends Activity {
    private static final int PICK_IMAGE = 4101;
    private ImageView preview;
    private TextView info, exposureLabel, contrastLabel, saturationLabel, warmthLabel, shadowsLabel, highlightsLabel, straightenLabel, vignetteLabel;
    private Bitmap original, edited;
    private int exposure = 0, contrast = 100, saturation = 100, warmth = 0, shadows = 0, highlights = 0;
    private int rotation = 0;
    private float straightenAngle = 0f;
    private boolean flipVertical = false;
    private int vignette = 0;
    private String activePreset = "none";
    private boolean flipHorizontal = false;
    private float cropRatio = 0f; // 0 means original aspect ratio
    private final ExecutorService renderExecutor = Executors.newSingleThreadExecutor();
    private final AtomicInteger renderGeneration = new AtomicInteger(0);
    private EditText watermarkInput;
    private String overlayText = "";
    private int watermarkSizePercent = 5, watermarkOpacity = 90, watermarkColor = Color.WHITE;
    private boolean watermarkOutline = true;
    private int watermarkPosition = 2; // 0 top-left, 1 top-center, 2 bottom-left, 3 bottom-center, 4 bottom-right
    private TextView watermarkSizeLabel, watermarkOpacityLabel;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(20,23,39));
        getWindow().setNavigationBarColor(Color.rgb(16,18,29));
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18),dp(22),dp(18),dp(24));
        page.setBackgroundColor(Color.rgb(16,18,29));
        scroll.addView(page);

        page.addView(label("استودیوی ویرایش تصویر آوانگار",23,Color.WHITE,true));
        page.addView(label("تنظیم نور و رنگ، چرخش، قرینه‌سازی و برش کادر؛ پردازش روی خود گوشی",13,0xFFB8BBCB,false));
        Button choose = button("انتخاب تصویر از گوشی");
        choose.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            startActivityForResult(Intent.createChooser(i,"انتخاب تصویر"),PICK_IMAGE);
        });
        page.addView(choose);

        preview = new ImageView(this);
        preview.setAdjustViewBounds(true);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams imageLp = new LinearLayout.LayoutParams(-1,dp(340));
        imageLp.topMargin=dp(12); imageLp.bottomMargin=dp(12);
        page.addView(preview,imageLp);

        page.addView(label("اصلاح نور و رنگ",18,Color.WHITE,true));
        exposureLabel = label("نوردهی: ۰",14,0xFFCFD2DF,false);
        page.addView(exposureLabel);
        addSlider(page, -100, 100, 0, value -> { exposure=value; exposureLabel.setText("نوردهی: "+value); render(); });
        contrastLabel = label("کنتراست: ۱۰۰٪",14,0xFFCFD2DF,false);
        page.addView(contrastLabel);
        addSlider(page, 0, 200, 100, value -> { contrast=value; contrastLabel.setText("کنتراست: "+value+"٪"); render(); });
        saturationLabel = label("اشباع رنگ: ۱۰۰٪",14,0xFFCFD2DF,false);
        page.addView(saturationLabel);
        addSlider(page, 0, 200, 100, value -> { saturation=value; saturationLabel.setText("اشباع رنگ: "+value+"٪"); render(); });
        warmthLabel = label("گرمی رنگ: ۰",14,0xFFCFD2DF,false);
        page.addView(warmthLabel);
        addSlider(page, -100, 100, 0, value -> { warmth=value; warmthLabel.setText("گرمی رنگ: "+value); render(); });
        shadowsLabel = label("روشن‌کردن سایه‌ها: ۰",14,0xFFCFD2DF,false);
        page.addView(shadowsLabel);
        addSlider(page,-100,100,0,value -> { shadows=value; shadowsLabel.setText("روشن‌کردن سایه‌ها: "+value); render(); });
        highlightsLabel = label("مهار نقاط پرنور: ۰",14,0xFFCFD2DF,false);
        page.addView(highlightsLabel);
        addSlider(page,-100,100,0,value -> { highlights=value; highlightsLabel.setText("مهار نقاط پرنور: "+value); render(); });

        page.addView(label("فیلترهای آماده",18,Color.WHITE,true));
        addAction(page,"اصلی / بازنشانی تنظیمات",() -> resetEdits());
        addAction(page,"سیاه و سفید",() -> { activePreset="none"; saturation=0; saturationLabel.setText("اشباع رنگ: ۰٪"); render(); });
        addAction(page,"سپیا",() -> applyPreset("sepia"));
        addAction(page,"زنده و پررنگ",() -> applyPreset("vivid"));
        addAction(page,"سرد و آبی",() -> applyPreset("cool"));
        addAction(page,"گرم و طلایی",() -> applyPreset("warm"));
        addAction(page,"سینمایی",() -> applyPreset("cinematic"));
        addAction(page,"روشن و شفاف",() -> { activePreset="none"; exposure=18; contrast=115; saturation=112; updateLabels(); render(); });

        page.addView(label("نوشته و واترمارک",18,Color.WHITE,true));
        watermarkInput = new EditText(this);
        watermarkInput.setSingleLine(false);
        watermarkInput.setMinLines(1);
        watermarkInput.setHint("متن دلخواه یا امضای تصویر");
        watermarkInput.setTextColor(Color.WHITE);
        watermarkInput.setHintTextColor(0xFF9297AA);
        page.addView(watermarkInput,new LinearLayout.LayoutParams(-1,dp(54)));
        watermarkSizeLabel = label("اندازه نوشته: ۵٪",14,0xFFCFD2DF,false);
        page.addView(watermarkSizeLabel);
        addSlider(page,2,12,5,value -> { watermarkSizePercent=value; watermarkSizeLabel.setText("اندازه نوشته: "+value+"٪"); render(); });
        watermarkOpacityLabel = label("شفافیت نوشته: ۹۰٪",14,0xFFCFD2DF,false);
        page.addView(watermarkOpacityLabel);
        addSlider(page,20,100,90,value -> { watermarkOpacity=value; watermarkOpacityLabel.setText("شفافیت نوشته: "+value+"٪"); render(); });
        addAction(page,"تغییر رنگ نوشته (سفید / مشکی / فیروزه‌ای)",() -> {
            watermarkColor = watermarkColor==Color.WHITE ? Color.BLACK : (watermarkColor==Color.BLACK ? Color.rgb(53,214,208) : Color.WHITE);
            render();
        });
        addAction(page,"جابه‌جایی محل نوشته (بالا چپ / بالا وسط / پایین چپ / پایین وسط / پایین راست)",() -> { watermarkPosition=(watermarkPosition+1)%5; render(); info.setText("محل نوشته تغییر کرد."); });
        addAction(page,"حاشیه دور نوشته: روشن / خاموش",() -> { watermarkOutline=!watermarkOutline; render(); });
        addAction(page,"ثبت نوشته روی تصویر",() -> { overlayText=watermarkInput.getText().toString().trim(); render(); });
        addAction(page,"حذف نوشته از تصویر",() -> { overlayText=""; watermarkInput.setText(""); render(); });

        page.addView(label("چرخش و کادر",18,Color.WHITE,true));
        addAction(page,"چرخش ۹۰ درجه",() -> { rotation=(rotation+90)%360; render(); });
        addAction(page,"قرینه‌سازی افقی",() -> { flipHorizontal=!flipHorizontal; render(); });
        addAction(page,"قرینه‌سازی عمودی",() -> { flipVertical=!flipVertical; render(); });
        addAction(page,"برش مربع ۱:۱",() -> { cropRatio=1f; render(); });
        addAction(page,"برش پرتره ۴:۵",() -> { cropRatio=4f/5f; render(); });
        addAction(page,"برش عریض ۱۶:۹",() -> { cropRatio=16f/9f; render(); });
        addAction(page,"برش عکس ۳:۲",() -> { cropRatio=3f/2f; render(); });
        addAction(page,"برش عکس ۴:۳",() -> { cropRatio=4f/3f; render(); });
        addAction(page,"برش استوری ۹:۱۶",() -> { cropRatio=9f/16f; render(); });
        addAction(page,"بازگشت به کادر اصلی",() -> { cropRatio=0f; render(); });
        straightenLabel=label("صاف‌کردن کجی تصویر: ۰°",14,0xFFCFD2DF,false);
        page.addView(straightenLabel);
        addSlider(page,-15,15,0,value -> { straightenAngle=value; straightenLabel.setText("صاف‌کردن کجی تصویر: "+value+"°"); render(); });
        vignetteLabel=label("تیرگی گوشه‌ها (وینیت): ۰٪",14,0xFFCFD2DF,false);
        page.addView(vignetteLabel);
        addSlider(page,0,100,0,value -> { vignette=value; vignetteLabel.setText("تیرگی گوشه‌ها (وینیت): "+value+"٪"); render(); });

        Button save=button("ذخیره تصویر در Pictures/Avangar");
        save.setOnClickListener(v -> saveImage());
        page.addView(save);
        info=label("هنوز تصویری انتخاب نشده است.",13,0xFFB8BBCB,false);
        page.addView(info);
        page.addView(label("توجه: حذف هوشمند پس‌زمینه و ترمیم مولد به مدل هوش مصنوعی واقعی نیاز دارد و در این نسخه ادعا نمی‌شود.",12,0xFFFFC078,false));
        setContentView(scroll);
    }

    private interface ValueChanged { void changed(int value); }
    private void addSlider(LinearLayout page,int min,int max,int initial,ValueChanged listener) {
        SeekBar seek = new SeekBar(this);
        seek.setMax(max-min);
        seek.setProgress(initial-min);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar,int progress,boolean fromUser) {
                if(fromUser) listener.changed(progress+min);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        page.addView(seek,new LinearLayout.LayoutParams(-1,dp(42)));
    }

    private void addAction(LinearLayout page,String title,Runnable action) {
        Button b=button(title);
        b.setOnClickListener(v -> { if(original==null){ Toast.makeText(this,"ابتدا تصویر انتخاب کن.",Toast.LENGTH_SHORT).show(); return; } action.run(); });
        page.addView(b);
    }

    private void applyPreset(String preset) {
        activePreset = preset;
        saturation = 100;
        if ("cinematic".equals(preset)) {
            contrast = 118;
            exposure = 3;
        }
        updateLabels();
        render();
    }

    private void updateLabels() {
        exposureLabel.setText("نوردهی: "+exposure);
        contrastLabel.setText("کنتراست: "+contrast+"٪");
        saturationLabel.setText("اشباع رنگ: "+saturation+"٪");
        warmthLabel.setText("گرمی رنگ: "+warmth);
        shadowsLabel.setText("روشن‌کردن سایه‌ها: "+shadows);
        highlightsLabel.setText("مهار نقاط پرنور: "+highlights);
    }

    private void resetEdits() {
        exposure=0; contrast=100; saturation=100; warmth=0; shadows=0; highlights=0;
        rotation=0; straightenAngle=0f; flipHorizontal=false; flipVertical=false; cropRatio=0f; vignette=0; overlayText="";
        activePreset="none";
        watermarkSizePercent=5; watermarkOpacity=90; watermarkColor=Color.WHITE; watermarkPosition=2; watermarkOutline=true;
        if(watermarkSizeLabel!=null) watermarkSizeLabel.setText("اندازه نوشته: ۵٪");
        if(watermarkOpacityLabel!=null) watermarkOpacityLabel.setText("شفافیت نوشته: ۹۰٪");
        if(watermarkInput!=null) watermarkInput.setText("");
        updateLabels();
        if(straightenLabel!=null) straightenLabel.setText("صاف‌کردن کجی تصویر: ۰°");
        if(vignetteLabel!=null) vignetteLabel.setText("تیرگی گوشه‌ها (وینیت): ۰٪");
        render();
    }

        private void render() {
        final Bitmap source = original;
        if (source == null || source.isRecycled()) return;
        final int generation = renderGeneration.incrementAndGet();
        final int exposure = this.exposure, contrast = this.contrast, saturation = this.saturation;
        final int warmth = this.warmth, shadows = this.shadows, highlights = this.highlights;
        final int rotation = this.rotation, vignette = this.vignette;
        final float straightenAngle = this.straightenAngle, cropRatio = this.cropRatio;
        final boolean flipHorizontal = this.flipHorizontal, flipVertical = this.flipVertical;
        final String activePreset = this.activePreset, overlayText = this.overlayText;
        final int watermarkOpacity = this.watermarkOpacity, watermarkColor = this.watermarkColor;
        final int watermarkSizePercent = this.watermarkSizePercent, watermarkPosition = this.watermarkPosition;
        final boolean watermarkOutline = this.watermarkOutline;
        renderExecutor.execute(() -> {
        if (generation != renderGeneration.get() || source.isRecycled()) return;
        try {
            ColorMatrix cm=new ColorMatrix();
            cm.setSaturation(saturation/100f);
            float c=contrast/100f;
            ColorMatrix tone=new ColorMatrix(new float[]{
                c,0,0,0,128f*(1-c)+exposure*.65f,
                0,c,0,0,128f*(1-c)+exposure*.65f,
                0,0,c,0,128f*(1-c)+exposure*.65f,
                0,0,0,1,0});
            cm.postConcat(tone);
            float w=warmth*.0025f;
            ColorMatrix warm=new ColorMatrix(new float[]{
                1+w,0,0,0,0, 0,1,0,0,0, 0,0,1-w,0,0, 0,0,0,1,0});
            cm.postConcat(warm);
            ColorMatrix preset = new ColorMatrix();
            if ("sepia".equals(activePreset)) {
                preset.set(new float[]{
                    .393f,.769f,.189f,0,0,
                    .349f,.686f,.168f,0,0,
                    .272f,.534f,.131f,0,0,
                    0,0,0,1,0
                });
            } else if ("cool".equals(activePreset)) {
                preset.set(new float[]{
                    .94f,0,0,0,0,
                    0,1f,0,0,0,
                    0,0,1.10f,0,3,
                    0,0,0,1,0
                });
            } else if ("warm".equals(activePreset)) {
                preset.set(new float[]{
                    1.10f,0,0,0,3,
                    0,1f,0,0,0,
                    0,0,.92f,0,0,
                    0,0,0,1,0
                });
            } else if ("cinematic".equals(activePreset)) {
                preset.setSaturation(.88f);
            } else if ("vivid".equals(activePreset)) {
                preset.setSaturation(1.12f);
            }
            cm.postConcat(preset);
            Bitmap base=Bitmap.createBitmap(source.getWidth(),source.getHeight(),Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(base);
            Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
            paint.setColorFilter(new ColorMatrixColorFilter(cm));
            canvas.drawBitmap(source,0,0,paint);

            Bitmap toneAdjusted=applyShadowHighlight(base,shadows,highlights);
            if(toneAdjusted!=base) base.recycle();
            Bitmap vignetted=applyVignette(toneAdjusted,vignette);
            if(vignetted!=toneAdjusted) toneAdjusted.recycle();
            Bitmap transformed=vignetted;
            if(rotation!=0 || straightenAngle!=0f || flipHorizontal || flipVertical) {
                Matrix matrix=new Matrix();
                if(flipHorizontal || flipVertical) matrix.postScale(flipHorizontal ? -1f : 1f,flipVertical ? -1f : 1f);
                if(rotation!=0 || straightenAngle!=0f) matrix.postRotate(rotation+straightenAngle);
                transformed=Bitmap.createBitmap(vignetted,0,0,vignetted.getWidth(),vignetted.getHeight(),matrix,true);
                if(transformed!=vignetted) vignetted.recycle();
            }
            if(cropRatio>0f) {
                int width=transformed.getWidth(), height=transformed.getHeight();
                int cropW=width, cropH=height;
                if((float)width/height>cropRatio) cropW=Math.max(1,Math.round(height*cropRatio));
                else cropH=Math.max(1,Math.round(width/cropRatio));
                int left=(width-cropW)/2, top=(height-cropH)/2;
                Bitmap cropped=Bitmap.createBitmap(transformed,left,top,cropW,cropH);
                if(cropped!=transformed) transformed.recycle();
                transformed=cropped;
            }
            if(!overlayText.isEmpty()) {
                Bitmap withText=Bitmap.createBitmap(transformed.getWidth(),transformed.getHeight(),Bitmap.Config.ARGB_8888);
                Canvas textCanvas=new Canvas(withText);
                textCanvas.drawBitmap(transformed,0,0,null);
                Paint textPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
                textPaint.setColor(Color.argb(Math.round(255f*watermarkOpacity/100f),Color.red(watermarkColor),Color.green(watermarkColor),Color.blue(watermarkColor)));
                textPaint.setTextSize(Math.max(18f,transformed.getWidth()*watermarkSizePercent/100f));
                textPaint.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD));
                textPaint.setShadowLayer(4f,2f,2f,Color.BLACK);
                float marginX=Math.max(18f,transformed.getWidth()*0.035f);
                float marginY=Math.max(24f,transformed.getHeight()*0.045f);
                float textWidth=textPaint.measureText(overlayText);
                float x=marginX;
                if(watermarkPosition==1 || watermarkPosition==3) x=Math.max(marginX,(transformed.getWidth()-textWidth)/2f);
                else if(watermarkPosition==4) x=Math.max(marginX,transformed.getWidth()-marginX-textWidth);
                boolean top=watermarkPosition==0 || watermarkPosition==1;
                float y=top ? marginY+textPaint.getTextSize() : transformed.getHeight()-marginY;
                if(watermarkOutline) {
                    textPaint.setStyle(Paint.Style.STROKE);
                    textPaint.setStrokeJoin(Paint.Join.ROUND);
                    textPaint.setStrokeWidth(Math.max(2f,textPaint.getTextSize()*0.075f));
                    textPaint.setColor(Color.BLACK);
                    textCanvas.drawText(overlayText,x,y,textPaint);
                    textPaint.setStyle(Paint.Style.FILL);
                    textPaint.setColor(Color.argb(Math.round(255f*watermarkOpacity/100f),Color.red(watermarkColor),Color.green(watermarkColor),Color.blue(watermarkColor)));
                }
                textCanvas.drawText(overlayText,x,y,textPaint);
                if(transformed!=source) transformed.recycle();
                transformed=withText;
            }
            final Bitmap rendered = transformed;
            runOnUiThread(() -> {
                if (generation == renderGeneration.get() && source == original && !isFinishing()) {
                    replaceEdited(rendered);
                    preview.setImageBitmap(edited);
                    info.setText("پیش‌نمایش به‌روز شد؛ خروجی در اندازه پردازش‌شده ذخیره می‌شود.");
                } else if (rendered != source && !rendered.isRecycled()) {
                    rendered.recycle();
                }
            });
        } catch(Exception e) {
            final String error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            runOnUiThread(() -> {
                if (generation == renderGeneration.get() && source == original && info != null) {
                    info.setText("اعمال تنظیمات ناموفق بود: " + error);
                }
            });
        }
    
        });
    }


    // Local, per-pixel tonal adjustment: lifts dark regions and rolls off bright regions.
    private Bitmap applyShadowHighlight(Bitmap source,int shadowAmount,int highlightAmount) {
        if(shadowAmount==0 && highlightAmount==0) return source;
        int width=source.getWidth(), height=source.getHeight();
        int[] pixels=new int[width*height];
        source.getPixels(pixels,0,width,0,0,width,height);
        float shadow=shadowAmount/100f*0.55f;
        float highlight=highlightAmount/100f*0.55f;
        for(int i=0;i<pixels.length;i++) {
            int color=pixels[i];
            int a=Color.alpha(color), r=Color.red(color), g=Color.green(color), b=Color.blue(color);
            float luma=(0.2126f*r+0.7152f*g+0.0722f*b)/255f;
            float lift=shadow*(1f-luma)*(1f-luma);
            float rolloff=highlight*luma*luma;
            int delta=Math.round(255f*(lift-rolloff));
            pixels[i]=Color.argb(a,clampChannel(r+delta),clampChannel(g+delta),clampChannel(b+delta));
        }
        Bitmap result=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        result.setPixels(pixels,0,width,0,0,width,height);
        return result;
    }

    // Radial vignette darkens image edges while preserving the center.
    private Bitmap applyVignette(Bitmap source,int amount) {
        if(amount<=0) return source;
        int width=source.getWidth(), height=source.getHeight();
        int[] pixels=new int[width*height];
        source.getPixels(pixels,0,width,0,0,width,height);
        float cx=(width-1)/2f, cy=(height-1)/2f;
        float strength=amount/100f*0.78f;
        float corner=(float)Math.sqrt(2f);
        for(int y=0;y<height;y++) {
            float ny=(y-cy)/Math.max(1f,cy);
            for(int x=0;x<width;x++) {
                float nx=(x-cx)/Math.max(1f,cx);
                float distance=(float)Math.sqrt(nx*nx+ny*ny)/corner;
                float edge=Math.max(0f,Math.min(1f,(distance-0.28f)/0.72f));
                float factor=1f-strength*edge*edge;
                int index=y*width+x, color=pixels[index];
                pixels[index]=Color.argb(Color.alpha(color),Math.round(Color.red(color)*factor),Math.round(Color.green(color)*factor),Math.round(Color.blue(color)*factor));
            }
        }
        Bitmap result=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        result.setPixels(pixels,0,width,0,0,width,height);
        return result;
    }

    private int clampChannel(int value) { return Math.max(0,Math.min(255,value)); }

    private void replaceEdited(Bitmap next) {
        if(edited!=null && edited!=original && edited!=next) edited.recycle();
        edited=next;
        if(preview!=null) preview.setImageBitmap(edited);
    }

    private void saveImage() {
        if(edited==null || edited==original){Toast.makeText(this,"ابتدا تصویر را انتخاب و ویرایش کن.",Toast.LENGTH_SHORT).show();return;}
        final Bitmap bitmapToSave = edited;
        String name="Avangar_"+new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date())+".jpg";
        Uri uri=null;
        boolean saved=false;
        try {
            android.content.ContentValues values=new android.content.ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME,name);
            values.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
            if(android.os.Build.VERSION.SDK_INT>=29) {
                values.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/Avangar");
                values.put(MediaStore.Images.Media.IS_PENDING,1);
            }
            uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
            if(uri==null)throw new Exception("ساخت فایل مقصد ناموفق بود");
            try(OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                if(out==null)throw new Exception("فایل خروجی باز نشد");
                if(!bitmapToSave.compress(Bitmap.CompressFormat.JPEG,95,out))
                    throw new Exception("فشرده‌سازی تصویر ناموفق بود.");
                out.flush();
            }
            if(android.os.Build.VERSION.SDK_INT>=29) {
                android.content.ContentValues ready=new android.content.ContentValues();
                ready.put(MediaStore.Images.Media.IS_PENDING,0);
                if(getContentResolver().update(uri,ready,null,null)!=1)
                    throw new Exception("ثبت نهایی تصویر در گالری ناموفق بود.");
            }
            saved=true;
            info.setText("ذخیره شد: Pictures/Avangar/"+name);
            Toast.makeText(this,"تصویر ذخیره شد.",Toast.LENGTH_LONG).show();
        } catch(Exception e) {
            info.setText("خطا در ذخیره: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()));
        } finally {
            if(!saved && uri!=null) {
                try { getContentResolver().delete(uri,null,null); } catch(Exception ignored) {}
            }
        }
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==PICK_IMAGE && resultCode==RESULT_OK && data!=null) {
            Uri uri=data.getData();
            try {
                if(uri==null)throw new Exception("آدرس تصویر معتبر نیست");
                BitmapFactory.Options bounds=new BitmapFactory.Options();
                bounds.inJustDecodeBounds=true;
                try(InputStream probe=getContentResolver().openInputStream(uri)) {
                    if(probe==null)throw new Exception("فایل تصویر باز نشد");
                    BitmapFactory.decodeStream(probe,null,bounds);
                }
                int sample=1;
                while(bounds.outWidth/sample>1600 || bounds.outHeight/sample>1600)sample*=2;
                BitmapFactory.Options options=new BitmapFactory.Options();
                options.inSampleSize=sample;
                options.inPreferredConfig=Bitmap.Config.ARGB_8888;
                Bitmap b;
                try(InputStream in=getContentResolver().openInputStream(uri)) {
                    if(in==null)throw new Exception("فایل تصویر باز نشد");
                    b=BitmapFactory.decodeStream(in,null,options);
                }
                if(b==null)throw new Exception("فرمت تصویر پشتیبانی نمی‌شود");
                renderGeneration.incrementAndGet();
                final Bitmap previousOriginal = original;
                final Bitmap previousEdited = edited;
                original = b;
                edited = b;
                // The single-thread render queue may still be reading the previous source.
                // Recycle old bitmaps only after every earlier render task has left the queue.
                renderExecutor.execute(() -> {
                    if (previousEdited != null && previousEdited != previousOriginal && !previousEdited.isRecycled()) {
                        previousEdited.recycle();
                    }
                    if (previousOriginal != null && !previousOriginal.isRecycled()) {
                        previousOriginal.recycle();
                    }
                });
                exposure=0; contrast=100; saturation=100; warmth=0; shadows=0; highlights=0;
                rotation=0; straightenAngle=0f; flipHorizontal=false; flipVertical=false; cropRatio=0f; vignette=0; overlayText=""; watermarkOutline=true;
                watermarkSizePercent=5; watermarkOpacity=90; watermarkColor=Color.WHITE; watermarkPosition=2;
                activePreset="none";
                if(watermarkSizeLabel!=null) watermarkSizeLabel.setText("اندازه نوشته: ۵٪");
                if(watermarkOpacityLabel!=null) watermarkOpacityLabel.setText("شفافیت نوشته: ۹۰٪");
                if(watermarkInput!=null) watermarkInput.setText("");
                updateLabels();
                if(straightenLabel!=null) straightenLabel.setText("صاف‌کردن کجی تصویر: ۰°");
                if(vignetteLabel!=null) vignetteLabel.setText("تیرگی گوشه‌ها (وینیت): ۰٪");
                preview.setImageBitmap(original);
                info.setText("تصویر آماده ویرایش است: "+b.getWidth()+" × "+b.getHeight());
            } catch(Exception e) {
                Toast.makeText(this,"خواندن تصویر ناموفق بود: "+e.getMessage(),Toast.LENGTH_LONG).show();
            }
        }
    }

    private Button button(String title) { Button b=new Button(this); b.setText(title); return b; }
    private TextView label(String text,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(text); t.setTextSize(size); t.setTextColor(color);
        if(bold)t.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);
        t.setPadding(0,dp(5),0,dp(5)); return t;
    }
    private int dp(int n) { return (int)(n*getResources().getDisplayMetrics().density+.5f); }
    @Override protected void onDestroy() {
        renderGeneration.incrementAndGet();
        renderExecutor.shutdownNow();
        // A render task may still be unwinding after interruption. Do not recycle its
        // source bitmap here; let the worker/activity references be reclaimed safely.
        if (preview != null) preview.setImageDrawable(null);
        super.onDestroy();
    }
}
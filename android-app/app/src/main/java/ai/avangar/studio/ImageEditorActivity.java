package ai.avangar.studio;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.net.Uri;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ImageEditorActivity extends Activity {
    private static final int PICK_IMAGE = 4101;
    private ImageView preview;
    private TextView info;
    private Bitmap original;
    private Bitmap edited;
    private String activeFilter = "اصل تصویر";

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
        TextView heading = label("ویرایشگر تصویر آوانگار",24,Color.WHITE,true);
        page.addView(heading);
        page.addView(label("انتخاب عکس، اعمال فیلتر و ذخیره نسخه ویرایش‌شده روی گوشی",14,0xFFB8BBCB,false));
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
        page.addView(label("فیلترها",18,Color.WHITE,true));
        addFilter(page,"اصلی","normal");
        addFilter(page,"سیاه و سفید","mono");
        addFilter(page,"سپیا","sepia");
        addFilter(page,"روشن‌تر","bright");
        addFilter(page,"کنتراست بیشتر","contrast");
        Button save=button("ذخیره تصویر ویرایش‌شده");
        save.setOnClickListener(v -> saveImage());
        page.addView(save);
        info=label("هنوز تصویری انتخاب نشده است.",13,0xFFB8BBCB,false);
        page.addView(info);
        setContentView(scroll);
    }

    private void addFilter(LinearLayout page,String title,String filter) {
        Button b=button(title);
        b.setOnClickListener(v -> applyFilter(filter));
        page.addView(b);
    }

    private void applyFilter(String filter) {
        if(original==null){Toast.makeText(this,"ابتدا یک تصویر انتخاب کن.",Toast.LENGTH_SHORT).show();return;}
        Bitmap out=Bitmap.createBitmap(original.getWidth(),original.getHeight(),Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(out);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        ColorMatrix matrix=new ColorMatrix();
        if("mono".equals(filter)) matrix.setSaturation(0f);
        else if("sepia".equals(filter)) matrix.set(new float[]{
            .393f,.769f,.189f,0,0, .349f,.686f,.168f,0,0,
            .272f,.534f,.131f,0,0, 0,0,0,1,0});
        else if("bright".equals(filter)) matrix.set(new float[]{
            1,0,0,0,28, 0,1,0,0,28, 0,0,1,0,28, 0,0,0,1,0});
        else if("contrast".equals(filter)) matrix.set(new float[]{
            1.25f,0,0,0,-30, 0,1.25f,0,0,-30, 0,0,1.25f,0,-30, 0,0,0,1,0});
        paint.setColorFilter(new ColorMatrixColorFilter(matrix));
        canvas.drawBitmap(original,0,0,paint);
        if(edited!=null && edited!=original) edited.recycle();
        edited=out; activeFilter=filter;
        preview.setImageBitmap(edited);
        info.setText("فیلتر فعال: "+filterName(filter));
    }

    private String filterName(String f){
        if("mono".equals(f))return "سیاه و سفید";
        if("sepia".equals(f))return "سپیا";
        if("bright".equals(f))return "روشن‌تر";
        if("contrast".equals(f))return "کنتراست بیشتر";
        return "اصلی";
    }

    private void saveImage() {
        if(edited==null){Toast.makeText(this,"ابتدا تصویر را انتخاب کن.",Toast.LENGTH_SHORT).show();return;}
        String name="Avangar_"+new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date())+".jpg";
        try {
            android.content.ContentValues values=new android.content.ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME,name);
            values.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
            values.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/Avangar");
            Uri uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
            if(uri==null)throw new Exception("ذخیره‌سازی در دسترس نیست");
            try(OutputStream out=getContentResolver().openOutputStream(uri)){
                if(out==null)throw new Exception("فایل خروجی باز نشد");
                edited.compress(Bitmap.CompressFormat.JPEG,94,out);
            }
            info.setText("ذخیره شد: Pictures/Avangar/"+name);
            Toast.makeText(this,"تصویر با موفقیت ذخیره شد.",Toast.LENGTH_LONG).show();
        } catch(Exception e){info.setText("خطا در ذخیره: "+e.getMessage());}
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==PICK_IMAGE && resultCode==RESULT_OK && data!=null){
            Uri uri=data.getData();
            try {
            if(uri==null)throw new Exception("آدرس تصویر معتبر نیست");
            BitmapFactory.Options bounds=new BitmapFactory.Options();
            bounds.inJustDecodeBounds=true;
            try(InputStream probe=getContentResolver().openInputStream(uri)){
                if(probe==null)throw new Exception("فایل تصویر باز نشد");
                BitmapFactory.decodeStream(probe,null,bounds);
            }
            int sample=1;
            while(bounds.outWidth/sample>1600 || bounds.outHeight/sample>1600) sample*=2;
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inSampleSize=sample;
            options.inPreferredConfig=Bitmap.Config.ARGB_8888;
            Bitmap b;
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new Exception("فایل تصویر باز نشد");
                b=BitmapFactory.decodeStream(in,null,options);
            }
                if(b==null)throw new Exception("فرمت تصویر پشتیبانی نمی‌شود");
                if(original!=null)original.recycle();
                if(edited!=null && edited!=original)edited.recycle();
                original=b; edited=b; activeFilter="normal";
                preview.setImageBitmap(original);
                info.setText("تصویر آماده ویرایش است.");
            }catch(Exception e){Toast.makeText(this,"خواندن تصویر ناموفق بود: "+e.getMessage(),Toast.LENGTH_LONG).show();}
        }
    }

    private Button button(String title){
        Button b=new Button(this);b.setText(title);
        return b;
    }
    private TextView label(String text,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);
        t.setPadding(0,dp(6),0,dp(6));return t;
    }
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    @Override protected void onDestroy(){
        if(edited!=null && edited!=original)edited.recycle();
        if(original!=null)original.recycle();
        super.onDestroy();
    }
}

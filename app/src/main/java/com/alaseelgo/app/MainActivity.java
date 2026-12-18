package com.alaseelgo.app;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Process;
import android.os.Handler;
import android.os.Looper;
import android.os.Bundle;
import android.util.Size;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.googlecode.tesseract.android.TessBaseAPI;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.label.ImageLabel;
import com.google.mlkit.vision.label.ImageLabeler;
import com.google.mlkit.vision.label.ImageLabeling;
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions;
import com.google.android.gms.tasks.Tasks;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends Activity {
    private static final int REQ_MEDIA = 41;
    private LinearLayout root, results;
    private EditText searchBox;
    private TextView status;
    private ProgressBar progress;
    private Button fullAccessButton;
    private boolean waitingForFullAccess = false;
    private Db db;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService searchWorker = Executors.newSingleThreadExecutor();
    private final ExecutorService imageWorker = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicInteger searchVersion = new AtomicInteger(0);
    private Runnable pendingSearch;
    private volatile boolean scanning = false;
    private TessBaseAPI tess;
    private ImageLabeler imageLabeler;
    private File tessDir;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        db = new Db(this);
        buildUi();
        if (hasMediaPermission()) startInitialScan(); else requestMediaPermission();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(20), dp(18), dp(20)); root.setBackgroundColor(0xFFF5F7FA);
        scroll.addView(root); setContentView(scroll);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_alaseel_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(dp(124), dp(124));
        logoParams.gravity = Gravity.CENTER;
        logoParams.bottomMargin = dp(8);
        root.addView(logo, logoParams);

        TextView brand = new TextView(this); brand.setText("ALASEEL GO"); brand.setTextSize(28); brand.setTextColor(0xFF102B46); brand.setGravity(Gravity.CENTER); brand.setTypeface(null, 1); root.addView(brand);
        TextView madeIn = new TextView(this); madeIn.setText("صنع فلسطيني"); madeIn.setTextSize(9); madeIn.setTextColor(0xFF168BFF); madeIn.setGravity(Gravity.CENTER); madeIn.setPadding(0, 0, 0, dp(5)); root.addView(madeIn);
        TextView sub = new TextView(this); sub.setText("البحث الذكي داخل صور المنتجات"); sub.setTextSize(15); sub.setTextColor(0xFF526477); sub.setGravity(Gravity.CENTER); sub.setPadding(0, dp(4), 0, dp(18)); root.addView(sub);

        searchBox = new EditText(this); searchBox.setSingleLine(true); searchBox.setTextSize(17); searchBox.setHint("اكتب أي كلمة أو رقم داخل الصورة…"); searchBox.setPadding(dp(14), dp(12), dp(14), dp(12)); searchBox.setBackgroundColor(0xFFFFFFFF); root.addView(searchBox, new LinearLayout.LayoutParams(-1, dp(56)));
        searchBox.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence s,int st,int c,int a){} public void onTextChanged(CharSequence s,int st,int before,int count){ scheduleSearch(s.toString()); } public void afterTextChanged(Editable e){} });

        Button scan = new Button(this); scan.setText("فحص جميع الصور / إعادة الفحص"); scan.setOnClickListener(v -> { if (hasMediaPermission()) scanGallery(false); else requestMediaPermission(); }); root.addView(scan);
        fullAccessButton = new Button(this); fullAccessButton.setText("السماح بالوصول إلى جميع الصور"); fullAccessButton.setOnClickListener(v -> { waitingForFullAccess = true; try { Intent settings = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())); startActivity(settings); } catch (Exception e) { waitingForFullAccess = false; Toast.makeText(this, "افتح إعدادات التطبيق ثم الأذونات واختر الصور والفيديوهات ثم السماح بكل الصور.", Toast.LENGTH_LONG).show(); } }); root.addView(fullAccessButton);
        updateAccessButton();
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); progress.setIndeterminate(true); progress.setVisibility(View.GONE); root.addView(progress, new LinearLayout.LayoutParams(-1, dp(5)));
        status = new TextView(this); status.setText("جاهز للبحث"); status.setTextColor(0xFF526477); status.setTextSize(13); status.setPadding(0, dp(8), 0, dp(12)); root.addView(status);
        results = new LinearLayout(this); results.setOrientation(LinearLayout.VERTICAL); root.addView(results);
        scheduleSearch("");
    }

    private boolean hasMediaPermission() {
        if (Build.VERSION.SDK_INT >= 34) {
            return checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                    || checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED;
        }
        String p = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE;
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }
    private boolean hasFullMediaPermission() {
        if (Build.VERSION.SDK_INT >= 34) return checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED;
        return hasMediaPermission();
    }
    private void requestMediaPermission() {
        if (Build.VERSION.SDK_INT >= 34) {
            requestPermissions(new String[]{Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED}, REQ_MEDIA);
        } else {
            String p = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE;
            requestPermissions(new String[]{p}, REQ_MEDIA);
        }
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MEDIA && hasMediaPermission()) startInitialScan();
        else status.setText("يجب السماح بالوصول إلى الصور حتى يتمكن التطبيق من فهرستها.");
    }
    private void startInitialScan() { updateAccessButton(); scanGallery(true); }

    private void updateAccessButton() {
        if (fullAccessButton != null) fullAccessButton.setVisibility(Build.VERSION.SDK_INT >= 34 && hasMediaPermission() && !hasFullMediaPermission() ? View.VISIBLE : View.GONE);
    }

    @Override protected void onResume() {
        super.onResume();
        updateAccessButton();
        if (waitingForFullAccess) {
            waitingForFullAccess = false;
            if (hasFullMediaPermission()) scanGallery(false);
            else if (hasMediaPermission()) status.setText("ما زال الوصول لصور محددة فقط. اختر السماح بكل الصور من إعدادات الأذونات.");
        }
    }

    private void scanGallery(boolean onlyNew) {
        if (scanning) return;
        scanning = true; progress.setVisibility(View.VISIBLE); status.setText("يتم تجهيز محرك قراءة النصوص…");
        worker.execute(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            try {
                ensureTess();
                ArrayList<Photo> photos = loadPhotos();
                int done = 0, readWithText = 0, noText = 0, failed = 0, skipped = 0;
                for (Photo p : photos) {
                    if (onlyNew && db.hasReadableText(p.uri.toString())) { done++; skipped++; continue; }
                    db.put(p.uri.toString(), p.name, "", p.date);
                    try {
                        Bitmap bmp = decodePhotoBitmap(p.uri);
                        if (bmp != null) {
                            try {
                                String text = normalize(recognizeImage(bmp) + " " + describeImage(bmp));
                                db.put(p.uri.toString(), p.name, text, p.date);
                                if (text.trim().isEmpty()) noText++; else readWithText++;
                            } finally {
                                bmp.recycle();
                            }
                        } else {
                            db.put(p.uri.toString(), p.name, "", p.date);
                            failed++;
                        }
                    } catch (OutOfMemoryError oom) {
                        db.put(p.uri.toString(), p.name, "", p.date);
                        failed++;
                        System.gc();
                    } catch (Exception error) {
                        db.put(p.uri.toString(), p.name, "", p.date);
                        failed++;
                    }
                    done++;
                    if (done % 5 == 0) { final int d=done, total=photos.size(); runOnUiThread(() -> status.setText("تم فحص " + d + " من " + total + " صورة…")); }
                }
                final int count=photos.size(), textCount=readWithText, emptyCount=noText, failedCount=failed, skippedCount=skipped;
                runOnUiThread(() -> {
                    updateAccessButton();
                    String note = hasFullMediaPermission() ? "" : " — تنبيه: المعرض لم يُفحص كاملاً لأن الإذن يتيح صوراً محددة فقط. اضغط زر السماح بجميع الصور.";
                    status.setText("انتهى الفحص للصور المتاحة: " + count + " | نص مقروء: " + textCount + " | بلا نص واضح: " + emptyCount + " | تعذر فتحها: " + failedCount + " | تم تجاوزها سابقاً: " + skippedCount + note);
                    progress.setVisibility(View.GONE);
                    scheduleSearch(searchBox.getText().toString());
                });
            } catch (Exception e) {
                runOnUiThread(() -> { status.setText("تعذر تجهيز محرك القراءة. تحقق من اتصال الإنترنت أول مرة ثم أعد المحاولة."); progress.setVisibility(View.GONE); });
            } finally {
                if (tess != null) {
                    try { tess.recycle(); } catch (Exception ignored) { }
                    tess = null;
                }
                if (imageLabeler != null) {
                    try { imageLabeler.close(); } catch (Exception ignored) { }
                    imageLabeler = null;
                }
                scanning = false;
            }
        });
    }

    private Bitmap decodePhotoBitmap(Uri uri) {
        // Prefer Android's media thumbnail pipeline; it supports formats that
        // BitmapFactory stream decoding may not handle consistently.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                return getContentResolver().loadThumbnail(uri, new Size(1600, 1600), null);
            } catch (Exception ignored) { }
            catch (OutOfMemoryError oom) { System.gc(); }
        }
        // Second fallback: ImageDecoder supports HEIC/HEIF and modern formats.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                ImageDecoder.Source source = ImageDecoder.createSource(getContentResolver(), uri);
                return ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
                    int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                    float scale = Math.min(1f, 1600f / Math.max(w, h));
                    decoder.setTargetSize(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    decoder.setMemorySizePolicy(ImageDecoder.MEMORY_POLICY_LOW_RAM);
                });
            } catch (Exception ignored) { }
            catch (OutOfMemoryError oom) { System.gc(); }
        }
        // Final fallback for older Android versions and providers without thumbnails.
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2;
            try (InputStream imageIn = getContentResolver().openInputStream(uri)) {
                if (imageIn == null) return null;
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                opts.inPreferredConfig = Bitmap.Config.RGB_565;
                return BitmapFactory.decodeStream(imageIn, null, opts);
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private String recognizeImage(Bitmap bmp) {
        StringBuilder combined = new StringBuilder();
        try {
            tess.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
            tess.setImage(bmp);
            String first = tess.getUTF8Text();
            tess.clear();
            if (first != null) combined.append(first.trim());

            if (combined.length() < 15) {
                tess.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT);
                tess.setImage(bmp);
                String sparse = tess.getUTF8Text();
                tess.clear();
                if (sparse != null && sparse.trim().length() > combined.length()) {
                    combined.setLength(0);
                    combined.append(sparse.trim());
                }
            }


        } catch (OutOfMemoryError oom) {
            tess.clear();
            System.gc();
        } finally {
            tess.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
        }
        return combined.toString();
    }

    private void ensureTess() throws Exception {
        if (tess != null) return;
        tessDir = new File(getFilesDir(), "tesseract"); File data = new File(tessDir, "tessdata"); if (!data.exists()) data.mkdirs();
        downloadIfMissing("eng", new File(data, "eng.traineddata"));
        downloadIfMissing("ara", new File(data, "ara.traineddata"));
        tess = new TessBaseAPI();
        if (!tess.init(tessDir.getAbsolutePath(), "ara+eng")) throw new Exception("Tesseract init failed");
        tess.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
        imageLabeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS);
    }
    private String describeImage(Bitmap bmp) {
        if (imageLabeler == null) return "";
        StringBuilder tags = new StringBuilder();
        try {
            java.util.List<ImageLabel> labels = Tasks.await(imageLabeler.process(InputImage.fromBitmap(bmp, 0)), 5, TimeUnit.SECONDS);
            for (ImageLabel label : labels) {
                if (label.getConfidence() < 0.48f) continue;
                String name = label.getText().toLowerCase(Locale.ROOT);
                tags.append(" ").append(name);
                if (name.contains("faucet") || name.contains("tap") || name.contains(" plumbing")) tags.append(" حنفية خلاط صنبور مغسلة faucet tap mixer");
                if (name.contains("toilet") || name.contains("toilette")) tags.append(" مرحاض تواليت كرسي حمام wc toilet");
                if (name.contains("sink") || name.contains("washbasin") || name.contains("basin")) tags.append(" مغسلة حوض lavabo sink basin");
                if (name.contains("shower") || name.contains("bath")) tags.append(" دش شاور بانيو حمام shower bathtub");
                if (name.contains("mirror")) tags.append(" مرآة مراية mirror");
                if (name.contains("furniture") || name.contains("cabinet")) tags.append(" خزانة حمام اثاث حمام cabinet furniture");
            }
        } catch (Exception ignored) { }
        return tags.toString();
    }
    private void downloadIfMissing(String lang, File target) throws Exception {
        if (target.exists() && target.length() > 100000) return;
        URL url = new URL("https://github.com/tesseract-ocr/tessdata_fast/raw/main/" + lang + ".traineddata");
        HttpURLConnection c = (HttpURLConnection) url.openConnection(); c.setConnectTimeout(20000); c.setReadTimeout(60000); c.connect();
        if (c.getResponseCode() != 200) throw new Exception("Could not download OCR model");
        File tmp = new File(target.getAbsolutePath()+".tmp");
        try (InputStream in=c.getInputStream(); FileOutputStream out=new FileOutputStream(tmp)) {
            byte[] b=new byte[8192]; int n;
            while((n=in.read(b))!=-1) out.write(b,0,n);
            out.getFD().sync();
        } finally { c.disconnect(); }
        if (tmp.length() < 100000 || !tmp.renameTo(target)) { tmp.delete(); throw new Exception("Could not save OCR model"); }
    }

    private ArrayList<Photo> loadPhotos() {
        ArrayList<Photo> list = new ArrayList<>();
        Uri collection = B
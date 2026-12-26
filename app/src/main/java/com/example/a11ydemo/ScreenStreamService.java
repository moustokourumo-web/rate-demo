package com.example.a11ydemo;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.WindowManager;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ScreenStreamService extends Service {
    private static final String TAG = "A11yMirror";
    private MediaProjection mediaProjection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private HandlerThread handlerThread;
    private Handler handler;
    private final ExecutorService netEx = Executors.newSingleThreadExecutor();
    private int captureW, captureH;

    private String getBaseUrl() {
        SharedPreferences prefs = getSharedPreferences("demo", MODE_PRIVATE);
        String u = prefs.getString("base_url", "").trim();
        if (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;

        int resultCode = intent.getIntExtra("resultCode", -1);
        Intent data = intent.getParcelableExtra("data");
        if (resultCode == -1 || data == null) return START_NOT_STICKY;

        startForeground(99, buildNotification());

        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if (mpm == null) return START_NOT_STICKY;
        mediaProjection = mpm.getMediaProjection(resultCode, data);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int realW = dm.widthPixels;
        int realH = dm.heightPixels;
        captureW = 360;
        captureH = Math.max(1, (int) (realH * (360f / realW)));

        imageReader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 2);
        virtualDisplay = mediaProjection.createVirtualDisplay(
                "Mirror",
                captureW, captureH, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.getSurface(), null, null
        );

        handlerThread = new HandlerThread("MirrorThread");
        handlerThread.start();
        handler = new Handler(handlerThread.getLooper());

        scheduleCapture();
        return START_STICKY;
    }

    private Notification buildNotification() {
        String ch = "mirror_ch";
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(new NotificationChannel(ch, "Miroir", NotificationManager.IMPORTANCE_LOW));
        }
        return new NotificationCompat.Builder(this, ch)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("Miroir ecran actif")
                .setContentText("Envoi vers le tableau de bord PC")
                .build();
    }

    private void scheduleCapture() {
        if (handler == null) return;
        handler.postDelayed(() -> {
            captureOne();
            scheduleCapture();
        }, 400); // ~2.5 images/sec
    }

    private void captureOne() {
        Image image = null;
        try {
            image = imageReader.acquireLatestImage();
            if (image == null) return;

            Image.Plane[] planes = image.getPlanes();
            ByteBuffer buffer = planes[0].getBuffer();
            int pixelStride = planes[0].getPixelStride();
            int rowStride = planes[0].getRowStride();
            int rowPadding = rowStride - pixelStride * captureW;

            Bitmap raw = Bitmap.createBitmap(captureW + rowPadding / pixelStride, captureH, Bitmap.Config.ARGB_8888);
            raw.copyPixelsFromBuffer(buffer);
            Bitmap cropped = Bitmap.createBitmap(raw, 0, 0, captureW, captureH);

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            cropped.compress(Bitmap.CompressFormat.JPEG, 45, baos);
            byte[] jpeg = baos.toByteArray();

            raw.recycle();
            cropped.recycle();

            String base = getBaseUrl();
            if (!base.isEmpty()) {
                netEx.execute(() -> postFrame(base + "/api/frame", jpeg));
            }
        } catch (Exception e) {
            Log.d(TAG, "capture: " + e.getMessage());
        } finally {
            if (image != null) image.close();
        }
    }

    private void postFrame(String urlStr, byte[] jpeg) {
        try {
            URL url = new URL(urlStr);
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setConnectTimeout(4000);
            c.setReadTimeout(4000);
            c.setRequestProperty("Content-Type", "image/jpeg");
            OutputStream os = c.getOutputStream();
            os.write(jpeg);
            os.close();
            c.getResponseCode();
            c.disconnect();
        } catch (Exception ignored) {}
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        try { if (virtualDisplay != null) virtualDisplay.release(); } catch (Exception ignored) {}
        try { if (imageReader != null) imageReader.close(); } catch (Exception ignored) {}
        try { if (mediaProjection != null) mediaProjection.stop(); } catch (Exception ignored) {}
        if (handlerThread != null) handlerThread.quitSafely();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) { return null; }
}
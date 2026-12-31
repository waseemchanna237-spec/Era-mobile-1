package com.era.assistant;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.ImageView;

// Background mic ke liye foreground service aur ghoomne wala bubble
public class EraVoiceService extends Service {
    interface Listener { void on(String action); }
    static Listener listener;
    static EraVoiceService instance;
    static Bitmap picture;
    static boolean muted;

    private ImageView bubble;
    private WindowManager windows;
    private PowerManager.WakeLock lock;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP".equals(intent.getAction())) {
            EraTts.stop();
            emit("stop");
            stopSelf();
            return START_NOT_STICKY;
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(
                new NotificationChannel("era", "ERA voice", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0,
                getPackageManager().getLaunchIntentForPackage(getPackageName()), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, EraVoiceService.class).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new androidx.core.app.NotificationCompat.Builder(this, "era")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("ERA chalu hai")
                .setContentText("Mic background mein kaam kar sakta hai")
                .setContentIntent(open)
                .addAction(0, "Stop", stop)
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(7, n);
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (lock == null) {
            lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "era:voice");
            lock.setReferenceCounted(false);
        }
        lock.acquire(60 * 60 * 1000L); // har start par taaza
        instance = this;
        draw();
        return START_NOT_STICKY;
    }

    private void emit(String action) {
        if (listener != null) listener.on(action);
    }

    void draw() {
        if (!Settings.canDrawOverlays(this)) return;
        int size = (int) (64 * getResources().getDisplayMetrics().density);
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(muted ? 0xFFFF5C6C : 0xFF2DE39A);
        c.drawCircle(size / 2f, size / 2f, size / 2f, p);
        if (picture != null) {
            int side = Math.min(picture.getWidth(), picture.getHeight());
            Bitmap square = Bitmap.createBitmap(picture, (picture.getWidth() - side) / 2, 0, side, side);
            BitmapShader shader = new BitmapShader(Bitmap.createScaledBitmap(square, size, size, true),
                    Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            p.setShader(shader);
            c.drawCircle(size / 2f, size / 2f, size / 2f - size / 16f, p);
        }
        if (bubble != null) {
            bubble.setImageBitmap(out);
            return;
        }
        windows = getSystemService(WindowManager.class);
        final WindowManager.LayoutParams at = new WindowManager.LayoutParams(size, size,
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        at.gravity = Gravity.TOP | Gravity.START;
        at.x = getResources().getDisplayMetrics().widthPixels - size;
        at.y = size * 3;
        bubble = new ImageView(this);
        bubble.setImageBitmap(out);
        int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        bubble.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;
            boolean moved;

            public boolean onTouch(View v, MotionEvent e) {
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startX = at.x;
                    startY = at.y;
                    moved = false;
                } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    if (Math.hypot(dx, dy) > slop) moved = true;
                    if (moved) {
                        at.x = startX + (int) dx;
                        at.y = startY + (int) dy;
                        windows.updateViewLayout(bubble, at);
                    }
                } else if (e.getAction() == MotionEvent.ACTION_UP && !moved) {
                    // lamba dabane se app khulti hai, chhota tap mic on/off
                    if (e.getEventTime() - e.getDownTime() > 600) {
                        startActivity(getPackageManager().getLaunchIntentForPackage(getPackageName())
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } else { EraTts.stop(); emit("tap"); }
                }
                return true;
            }
        });
        windows.addView(bubble, at);
    }

    @Override
    public void onTaskRemoved(Intent root) { stopSelf(); }

    @Override
    public void onDestroy() {
        if (bubble != null) windows.removeView(bubble);
        bubble = null;
        if (lock != null && lock.isHeld()) lock.release();
        instance = null;
        super.onDestroy();
    }
}

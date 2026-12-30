package com.liquidglass.launcher.wallpaper;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.service.wallpaper.WallpaperService;
import android.view.SurfaceHolder;

import com.liquidglass.launcher.core.DeviceOptimizer;
import com.liquidglass.launcher.core.LauncherPrefs;
import com.liquidglass.launcher.core.WallpaperHelper;
import com.liquidglass.launcher.depth.DepthSensorController;

import java.util.Random;
import java.util.concurrent.Executors;

/**
 * True Android Live Depth Wallpaper Service!
 * Works directly on BOTH the Android Lock Screen and Home Screen with:
 * - Custom Lock Screen photo or built-in liquid depth preset
 * - Live tilt-reactive 4D parallax + moving 5D caustic light sheen
 * - Floating translucent liquid-glass water droplets & dew condensation
 * - Zero battery waste (pauses sensor & animation immediately when screen is hidden!)
 */
public class LiquidDepthWallpaperService extends WallpaperService {
    @Override
    public Engine onCreateEngine() {
        return new DepthEngine();
    }

    private class DepthEngine extends Engine implements DepthSensorController.Listener {
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dropPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect srcRect = new Rect();
        private final RectF dstRect = new RectF();

        private LauncherPrefs prefs;
        private DeviceOptimizer optimizer;
        private DepthSensorController sensor;
        private Bitmap wpBitmap;
        private int loadedVersion = -1;
        private int loadedHomeVersion = -1;
        private boolean visible = false;
        private float tiltX = 0f, tiltY = 0f;
        private float xOffset = 0.5f;

        private float[] px, py, pr, pSpeed, pDepth, pAlpha;
        private int particleCount = 20;
        private long lastMs = 0L;

        private final Runnable drawTask = new Runnable() {
            @Override
            public void run() {
                drawFrame();
                if (visible) {
                    handler.postDelayed(this, 33L); // Smooth 30fps, ultra-low battery!
                }
            }
        };

        @Override
        public void onCreate(SurfaceHolder surfaceHolder) {
            super.onCreate(surfaceHolder);
            prefs = new LauncherPrefs(getApplicationContext());
            optimizer = new DeviceOptimizer(getApplicationContext());
            sensor = new DepthSensorController(getApplicationContext());
            sensor.setListener(this);
            initParticles();
            loadBitmapAsync();
        }

        private void initParticles() {
            int tier = optimizer.getActiveTier(prefs);
            particleCount = optimizer.getParticleCount(tier);
            px = new float[particleCount];
            py = new float[particleCount];
            pr = new float[particleCount];
            pSpeed = new float[particleCount];
            pDepth = new float[particleCount];
            pAlpha = new float[particleCount];
            Random rng = new Random(9021L);
            for (int i = 0; i < particleCount; i++) {
                px[i] = rng.nextFloat();
                py[i] = rng.nextFloat();
                pDepth[i] = 0.3f + rng.nextFloat() * 0.9f;
                pr[i] = 4f + pDepth[i] * 14f;
                pSpeed[i] = 0.008f + rng.nextFloat() * 0.018f;
                pAlpha[i] = 0.10f + rng.nextFloat() * 0.18f;
            }
        }

        private void loadBitmapAsync() {
            loadedVersion = prefs.getLockWallpaperVersion();
            loadedHomeVersion = prefs.getWallpaperVersion();
            Executors.newSingleThreadExecutor().execute(new Runnable() {
                @Override
                public void run() {
                    final Bitmap b = WallpaperHelper.loadLockWallpaperBitmap(
                            getApplicationContext(), prefs, optimizer);
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            Bitmap old = wpBitmap;
                            wpBitmap = b;
                            if (old != null && old != b && !old.isRecycled()) old.recycle();
                            drawFrame();
                        }
                    });
                }
            });
        }

        @Override
        public void onVisibilityChanged(boolean visible) {
            this.visible = visible;
            handler.removeCallbacks(drawTask);
            if (visible) {
                if (prefs.getLockWallpaperVersion() != loadedVersion
                        || prefs.getWallpaperVersion() != loadedHomeVersion) {
                    loadBitmapAsync();
                }
                sensor.recenter();
                sensor.start(prefs.getLockParallax() > 0);
                lastMs = System.currentTimeMillis();
                handler.post(drawTask);
            } else {
                sensor.stop();
            }
        }

        @Override
        public void onOffsetsChanged(float xOffset, float yOffset, float xStep, float yStep,
                                     int xPixels, int yPixels) {
            this.xOffset = xOffset;
        }

        @Override
        public void onDepthChanged(float tx, float ty) {
            this.tiltX = tx;
            this.tiltY = ty;
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            super.onSurfaceDestroyed(holder);
            visible = false;
            handler.removeCallbacks(drawTask);
            sensor.stop();
        }

        @Override
        public void onDestroy() {
            super.onDestroy();
            visible = false;
            handler.removeCallbacks(drawTask);
            sensor.stop();
            if (wpBitmap != null && !wpBitmap.isRecycled()) {
                wpBitmap.recycle();
            }
            wpBitmap = null;
        }

        private void drawFrame() {
            SurfaceHolder holder = getSurfaceHolder();
            if (holder == null) return;
            Canvas canvas = null;
            try {
                canvas = holder.lockCanvas();
                if (canvas == null) return;
                int w = canvas.getWidth();
                int h = canvas.getHeight();
                if (w <= 0 || h <= 0) return;

                float pStrength = prefs.getLockParallax() / 100f;
                if (wpBitmap != null && !wpBitmap.isRecycled()) {
                    float ox = -tiltX * w * 0.065f * pStrength - (xOffset - 0.5f) * w * 0.08f * pStrength;
                    float oy = tiltY * h * 0.045f * pStrength;
                    float scale = Math.max((w * 1.24f) / wpBitmap.getWidth(), (h * 1.18f) / wpBitmap.getHeight());
                    float dw = wpBitmap.getWidth() * scale;
                    float dh = wpBitmap.getHeight() * scale;
                    float left = (w - dw) * 0.5f + ox;
                    float top = (h - dh) * 0.5f + oy;
                    srcRect.set(0, 0, wpBitmap.getWidth(), wpBitmap.getHeight());
                    dstRect.set(left, top, left + dw, top + dh);
                    canvas.drawBitmap(wpBitmap, srcRect, dstRect, bmpPaint);
                } else {
                    canvas.drawColor(0xFF041024);
                }

                int dim = Math.round(prefs.getLockDim() * 2.55f);
                if (dim > 0) canvas.drawColor(Color.argb(dim, 2, 6, 18));

                // 5D moving caustic light sheen
                float lx = w * (0.34f + tiltX * 0.34f);
                float ly = h * (0.24f - tiltY * 0.24f);
                sheenPaint.setShader(new RadialGradient(lx, ly, Math.max(w, h) * 0.65f,
                        new int[]{0x2878E8FF, 0x0A4CC9F0, 0x00000000},
                        new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, sheenPaint);

                // Floating translucent water-drop depth particles
                if (prefs.isLockDroplets()) {
                    long now = System.currentTimeMillis();
                    float dt = lastMs == 0L ? 0.016f : Math.min(0.08f, (now - lastMs) / 1000f);
                    lastMs = now;
                    for (int i = 0; i < particleCount; i++) {
                        py[i] -= pSpeed[i] * dt;
                        if (py[i] < -0.05f) py[i] = 1.05f;
                        float d = pDepth[i];
                        float cx = px[i] * w + tiltX * w * 0.07f * d * pStrength;
                        float cy = py[i] * h - tiltY * h * 0.05f * d * pStrength;
                        float r = pr[i] * 1.4f;
                        int ac = Math.round(pAlpha[i] * 255f);
                        dropPaint.setShader(new RadialGradient(cx - r * 0.28f, cy - r * 0.28f, r,
                                new int[]{
                                        Color.argb(Math.min(255, ac + 40), 255, 255, 255),
                                        Color.argb(Math.max(10, ac / 2), 160, 232, 255),
                                        0x00FFFFFF
                                },
                                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                        canvas.drawCircle(cx, cy, r, dropPaint);
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas);
                    } catch (Throwable ignored) {}
                }
            }
        }
    }
}

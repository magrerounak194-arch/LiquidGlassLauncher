package com.liquidglass.launcher.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.Random;

/**
 * Multi-plane 4D/5D depth wallpaper view with smooth tilt & scroll parallax,
 * subtle vignette/dim, dynamic moving light caustic, and floating liquid glass
 * ambient dew bokeh particles (auto-scaled for 2GB–8GB+ RAM phones).
 */
public class DepthWallpaperView extends View {
    private Bitmap wallpaperBitmap;
    private float tiltX = 0f;
    private float tiltY = 0f;
    private float scrollFraction = 0f; // 0..1 across home pages

    private float parallaxStrength = 0.7f;
    private int dimAlpha = 30;
    private boolean particlesEnabled = true;
    private boolean sheenEnabled = true;
    private boolean scrollDepthEnabled = true;

    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint vignettePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();

    private float[] px, py, pr, pSpeed, pDepth, pAlpha;
    private int particleCount = 0;
    private long lastFrameMs = 0L;
    private boolean active = true;

    public DepthWallpaperView(Context context) {
        super(context);
        setWillNotDraw(false);
        initParticles(18);
    }

    public void setWallpaperBitmap(Bitmap bmp) {
        if (this.wallpaperBitmap != bmp) {
            Bitmap old = this.wallpaperBitmap;
            this.wallpaperBitmap = bmp;
            if (old != null && !old.isRecycled()) {
                old.recycle();
            }
        }
        invalidate();
    }

    public void configure(float parallaxStrength, int dimPct, boolean particles,
                          boolean sheen, boolean scrollDepth, int particleCount) {
        this.parallaxStrength = Math.max(0f, Math.min(1f, parallaxStrength));
        this.dimAlpha = Math.round(Math.max(0, Math.min(65, dimPct)) * 2.55f);
        this.particlesEnabled = particles;
        this.sheenEnabled = sheen;
        this.scrollDepthEnabled = scrollDepth;
        if (this.particleCount != particleCount) {
            initParticles(particleCount);
        }
        invalidate();
    }

    public void setDepth(float tiltX, float tiltY) {
        this.tiltX = tiltX;
        this.tiltY = tiltY;
        invalidate();
    }

    public void setScrollFraction(float fraction) {
        this.scrollFraction = Math.max(0f, Math.min(1f, fraction));
        if (scrollDepthEnabled) invalidate();
    }

    public void setActive(boolean active) {
        this.active = active;
        if (active && particlesEnabled) {
            lastFrameMs = System.currentTimeMillis();
            postInvalidateOnAnimation();
        }
    }

    private void initParticles(int count) {
        this.particleCount = Math.max(0, Math.min(48, count));
        px = new float[this.particleCount];
        py = new float[this.particleCount];
        pr = new float[this.particleCount];
        pSpeed = new float[this.particleCount];
        pDepth = new float[this.particleCount];
        pAlpha = new float[this.particleCount];

        Random rng = new Random(7331L);
        for (int i = 0; i < this.particleCount; i++) {
            px[i] = rng.nextFloat();
            py[i] = rng.nextFloat();
            pDepth[i] = 0.25f + rng.nextFloat() * 0.95f;
            pr[i] = 2.5f + pDepth[i] * 13f * getResources().getDisplayMetrics().density * 0.5f;
            pSpeed[i] = 0.008f + rng.nextFloat() * 0.018f;
            pAlpha[i] = 0.07f + rng.nextFloat() * 0.16f;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        // 1. Wallpaper layer (Plane 0) with smooth tilt + page scroll 4D parallax
        if (wallpaperBitmap != null && !wallpaperBitmap.isRecycled()) {
            float maxShiftX = w * 0.065f * parallaxStrength;
            float maxShiftY = h * 0.045f * parallaxStrength;
            float scrollShift = scrollDepthEnabled ? (scrollFraction - 0.5f) * w * 0.09f * parallaxStrength : 0f;

            float ox = -tiltX * maxShiftX - scrollShift;
            float oy = tiltY * maxShiftY;

            // Overscale wallpaper slightly so borders never show during parallax
            float padX = w * 0.12f;
            float padY = h * 0.08f;

            int bw = wallpaperBitmap.getWidth();
            int bh = wallpaperBitmap.getHeight();
            float targetW = w + padX * 2f;
            float targetH = h + padY * 2f;
            float scale = Math.max(targetW / bw, targetH / bh);
            float drawW = bw * scale;
            float drawH = bh * scale;
            float left = (w - drawW) * 0.5f + ox;
            float top = (h - drawH) * 0.5f + oy;

            srcRect.set(0, 0, bw, bh);
            dstRect.set(left, top, left + drawW, top + drawH);
            canvas.drawBitmap(wallpaperBitmap, srcRect, dstRect, bmpPaint);
        }

        // 2. Optional dim & soft depth vignette (improves contrast for borderless transparent icons)
        if (dimAlpha > 0) {
            canvas.drawColor(Color.argb(dimAlpha, 2, 6, 18));
        }

        // 3. 5D Ambient Moving Light Caustic Sheen
        if (sheenEnabled && parallaxStrength > 0.05f) {
            float lx = w * (0.30f + tiltX * 0.34f + (scrollDepthEnabled ? (scrollFraction - 0.5f) * 0.2f : 0f));
            float ly = h * (0.22f - tiltY * 0.24f);
            float lr = Math.max(w, h) * 0.65f;
            sheenPaint.setShader(new RadialGradient(lx, ly, lr,
                    new int[]{0x2278E8FF, 0x0A4CC9F0, 0x00000000},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, sheenPaint);
        }

        // 4. Subtle vignette framing around screen edges
        vignettePaint.setShader(new RadialGradient(w * 0.5f, h * 0.48f, Math.max(w, h) * 0.72f,
                new int[]{0x00000000, 0x24020612},
                new float[]{0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, vignettePaint);

        // 5. 5D Floating Translucent Liquid Glass Dew / Bokeh Particles (multi-plane parallax!)
        if (particlesEnabled && particleCount > 0) {
            long now = System.currentTimeMillis();
            float dt = lastFrameMs == 0L ? 0.016f : Math.min(0.08f, (now - lastFrameMs) / 1000f);
            lastFrameMs = now;

            for (int i = 0; i < particleCount; i++) {
                py[i] -= pSpeed[i] * dt;
                if (py[i] < -0.05f) {
                    py[i] = 1.05f;
                }
                float d = pDepth[i];
                float cx = px[i] * w + tiltX * w * 0.06f * d * parallaxStrength
                        - (scrollDepthEnabled ? (scrollFraction - 0.5f) * w * 0.14f * d : 0f);
                float cy = py[i] * h - tiltY * h * 0.04f * d * parallaxStrength;
                float r = pr[i];

                int aCenter = Math.round(pAlpha[i] * 255f);
                int aRim = Math.round(pAlpha[i] * 0.35f * 255f);
                particlePaint.setShader(new RadialGradient(
                        cx - r * 0.3f, cy - r * 0.3f, r,
                        new int[]{
                                Color.argb(Math.min(255, aCenter + 28), 255, 255, 255),
                                Color.argb(aRim, 160, 232, 255),
                                0x00FFFFFF
                        },
                        new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, r, particlePaint);
            }

            if (active && isAttachedToWindow()) {
                postInvalidateDelayed(33L); // Smooth 30fps gentle ambient float (saves battery & 2GB RAM!)
            }
        }
    }
}

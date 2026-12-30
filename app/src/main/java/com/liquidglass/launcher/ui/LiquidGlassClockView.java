package com.liquidglass.launcher.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.text.format.DateFormat;
import android.view.View;

import com.liquidglass.launcher.core.LauncherPrefs;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Pure Blurred Transparent Liquid-Glass Water-Drop Clock Widget!
 * Renders digits as thick curved translucent water-glass droplets with:
 * - Real frosted/blurred backdrop wallpaper refraction inside every digit
 * - 3D rounded dome bevel & normal-mapped specular highlight reacting to tilt
 * - Crisp Fresnel icy-white glass edge & opposite-side caustic glow
 * - Scattered realistic mini 3D water droplets & condensation beads
 * - Translucent blurred water-drop date & battery pill underneath
 */
public class LiquidGlassClockView extends View {
    private int style = LauncherPrefs.CLOCK_LIQUID_DIGITAL;
    private int sizePct = 100;
    private int formatMode = LauncherPrefs.CLOCK_FMT_AUTO;
    private boolean showDroplets = true;
    private boolean showDatePill = true;
    private int blurStrengthPct = 75;

    private float tiltX = 0f;
    private float tiltY = 0f;
    private int batteryPct = -1;
    private boolean charging = false;

    private Bitmap backdropSource;
    private Bitmap blurredBackdrop;
    private Bitmap cachedTimeGlass;
    private String cachedKey = "";

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path timePath = new Path();
    private final Rect textBounds = new Rect();
    private boolean receiverRegistered = false;

    private final BroadcastReceiver tickReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                if (level >= 0 && scale > 0) {
                    batteryPct = Math.round((level * 100f) / scale);
                }
                charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL;
            }
            invalidate();
        }
    };

    public LiquidGlassClockView(Context context) {
        super(context);
        setWillNotDraw(false);
        float d = getResources().getDisplayMetrics().density;
        setCameraDistance(d * 8000f);
    }

    public void configure(int style, int sizePct, int formatMode,
                          boolean droplets, boolean datePill, int blurPct) {
        this.style = style;
        this.sizePct = Math.max(65, Math.min(140, sizePct));
        this.formatMode = formatMode;
        this.showDroplets = droplets;
        this.showDatePill = datePill;
        this.blurStrengthPct = Math.max(0, Math.min(100, blurPct));
        rebuildBlurredBackdrop();
        cachedKey = "";
        setVisibility(style == LauncherPrefs.CLOCK_HIDDEN ? GONE : VISIBLE);
        requestLayout();
        invalidate();
    }

    public void setBackdropBitmap(Bitmap wp) {
        this.backdropSource = wp;
        rebuildBlurredBackdrop();
        cachedKey = "";
        invalidate();
    }

    private void rebuildBlurredBackdrop() {
        if (blurredBackdrop != null && !blurredBackdrop.isRecycled()) {
            blurredBackdrop.recycle();
        }
        blurredBackdrop = null;
        if (backdropSource == null || backdropSource.isRecycled()) return;
        try {
            // Downsample sharply then box-blur for ultra-fast silky frosted glass behind clock digits!
            int sw = Math.max(48, Math.min(120, backdropSource.getWidth() / 6));
            int sh = Math.max(64, Math.min(180, backdropSource.getHeight() / 6));
            Bitmap small = Bitmap.createScaledBitmap(backdropSource, sw, sh, true);
            int radius = Math.max(2, Math.round(2 + (blurStrengthPct / 100f) * 8f));
            blurredBackdrop = blurBitmap(small, radius);
            if (blurredBackdrop != small) small.recycle();
        } catch (Throwable ignored) {}
    }

    public void setDepth(float tiltX, float tiltY, int depthMode, float strength) {
        this.tiltX = tiltX;
        this.tiltY = tiltY;
        if (depthMode >= LauncherPrefs.DEPTH_3D && strength > 0f) {
            float d = getResources().getDisplayMetrics().density;
            setRotationY(tiltX * 9f * strength);
            setRotationX(-tiltY * 7f * strength);
            if (depthMode >= LauncherPrefs.DEPTH_4D) {
                setTranslationX(tiltX * 14f * d * strength);
                setTranslationY(-tiltY * 10f * d * strength);
            } else {
                setTranslationX(0f);
                setTranslationY(0f);
            }
        } else {
            setRotationX(0f);
            setRotationY(0f);
            setTranslationX(0f);
            setTranslationY(0f);
        }
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!receiverRegistered) {
            try {
                IntentFilter filter = new IntentFilter();
                filter.addAction(Intent.ACTION_TIME_TICK);
                filter.addAction(Intent.ACTION_TIME_CHANGED);
                filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
                filter.addAction(Intent.ACTION_BATTERY_CHANGED);
                Intent sticky = getContext().registerReceiver(tickReceiver, filter);
                if (sticky != null) {
                    int level = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                    int status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                    if (level >= 0 && scale > 0) batteryPct = Math.round((level * 100f) / scale);
                    charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                            || status == BatteryManager.BATTERY_STATUS_FULL;
                }
                receiverRegistered = true;
            } catch (Throwable ignored) {}
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (receiverRegistered) {
            try {
                getContext().unregisterReceiver(tickReceiver);
            } catch (Throwable ignored) {}
            receiverRegistered = false;
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float d = getResources().getDisplayMetrics().density;
        float scale = sizePct / 100f;
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int baseH = style == LauncherPrefs.CLOCK_ANALOG_ORB ? 164 : 132;
        int h = Math.round(baseH * d * scale);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || style == LauncherPrefs.CLOCK_HIDDEN) return;

        if (style == LauncherPrefs.CLOCK_ANALOG_ORB) {
            drawLiquidAnalogOrb(canvas, w, h);
        } else {
            drawBlurredWaterDropDigitalClock(canvas, w, h);
        }
    }

    private void drawBlurredWaterDropDigitalClock(Canvas canvas, int w, int h) {
        float d = getResources().getDisplayMetrics().density;
        float scale = sizePct / 100f;

        boolean use24 = formatMode == LauncherPrefs.CLOCK_FMT_24H
                || (formatMode == LauncherPrefs.CLOCK_FMT_AUTO && DateFormat.is24HourFormat(getContext()));
        Date now = new Date();
        SimpleDateFormat tf = new SimpleDateFormat(use24 ? "HH:mm" : "hh:mm", Locale.getDefault());
        String timeStr = tf.format(now);
        String amPm = use24 ? "" : new SimpleDateFormat("a", Locale.getDefault()).format(now);

        float textSize = 80f * d * scale;
        Typeface face;
        if (style == LauncherPrefs.CLOCK_MINIMAL_THIN) {
            face = Typeface.create("sans-serif-thin", Typeface.NORMAL);
        } else if (style == LauncherPrefs.CLOCK_BOLD_CRYSTAL) {
            face = Typeface.create("sans-serif-black", Typeface.BOLD);
        } else {
            // Plump rounded bold silhouette makes water-drop liquid glass look insanely realistic!
            face = Typeface.create("sans-serif", Typeface.BOLD);
        }

        fillPaint.setTypeface(face);
        fillPaint.setTextSize(textSize);
        fillPaint.setLetterSpacing(0.03f);
        fillPaint.getTextBounds(timeStr, 0, timeStr.length(), textBounds);

        float textW = fillPaint.measureText(timeStr);
        float maxW = w * 0.88f;
        if (textW > maxW && textW > 1f) {
            textSize *= (maxW / textW);
            fillPaint.setTextSize(textSize);
            fillPaint.getTextBounds(timeStr, 0, timeStr.length(), textBounds);
            textW = fillPaint.measureText(timeStr);
        }

        float cx = w * 0.5f;
        float baselineY = (showDatePill ? h * 0.62f : h * 0.72f);
        float startX = cx - textW * 0.5f;

        String cacheKey = timeStr + "|" + style + "|" + w + "x" + h + "|" + blurStrengthPct + "|" + showDroplets;
        if (cachedTimeGlass == null || cachedTimeGlass.isRecycled() || !cacheKey.equals(cachedKey)) {
            rebuildTimeGlassBitmap(timeStr, face, textSize, startX, baselineY, w, h, d, scale);
            cachedKey = cacheKey;
        }

        // 1. Soft refractive shadow floating beneath the water-drop numerals (moves with 3D tilt!)
        if (cachedTimeGlass != null && !cachedTimeGlass.isRecycled()) {
            timePath.reset();
            fillPaint.getTextPath(timeStr, 0, timeStr.length(), startX, baselineY, timePath);
            canvas.save();
            canvas.translate(-tiltX * 5.5f * d + 1.5f * d, tiltY * 5f * d + 5f * d);
            shadowPaint.setStyle(Paint.Style.FILL);
            shadowPaint.setColor(0x36020818);
            canvas.drawPath(timePath, shadowPaint);
            canvas.restore();

            // 2. Render pre-baked blurred liquid-glass water-drop numerals
            canvas.drawBitmap(cachedTimeGlass, 0f, 0f, bmpPaint);

            // 3. Live 5D moving specular sheen band reacting smoothly to phone tilt!
            canvas.save();
            canvas.clipPath(timePath);
            float sheenX = startX + textW * (0.5f + tiltX * 0.48f);
            glintPaint.setStyle(Paint.Style.FILL);
            glintPaint.setShader(new LinearGradient(
                    sheenX - textW * 0.24f, baselineY - textBounds.height(),
                    sheenX + textW * 0.24f, baselineY,
                    new int[]{0x00FFFFFF, 0x42FFFFFF, 0x10B8F2FF, 0x00FFFFFF},
                    new float[]{0f, 0.45f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(startX - 8f, baselineY - textBounds.height() - 12f,
                    startX + textW + 8f, baselineY + 12f, glintPaint);
            canvas.restore();
        }

        // AM/PM crisp floating glass badge
        if (!amPm.isEmpty()) {
            subPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            subPaint.setTextSize(12.5f * d * scale);
            subPaint.setColor(0xE0FFFFFF);
            subPaint.setShadowLayer(4f * d, 0f, 1.5f * d, 0x66000000);
            canvas.drawText(amPm.toUpperCase(Locale.getDefault()),
                    startX + textW + 6f * d, baselineY - textBounds.height() * 0.56f, subPaint);
            subPaint.clearShadowLayer();
        }

        if (showDatePill) {
            drawBlurredDatePill(canvas, cx, baselineY + 26f * d * scale, d * scale, now);
        }
    }

    /**
     * Bakes high-craft translucent blurred liquid-glass water-drop digits using:
     * - Downsampled 3D rounded dome normal map built from the digit alpha channel
     * - Live blurred wallpaper backdrop refracted inside every numeral curve
     * - Thick curved water-drop Fresnel rim, upper-left softbox sheen, bottom caustic glow
     * - Real mini 3D dew droplets perched along the wet digits
     */
    private void rebuildTimeGlassBitmap(String timeStr, Typeface face, float textSize,
                                        float startX, float baselineY, int w, int h, float d, float scale) {
        if (cachedTimeGlass != null && !cachedTimeGlass.isRecycled()) {
            cachedTimeGlass.recycle();
        }
        try {
            // Compute at slightly compact scale for instant silky smoothness on 2GB+ RAM phones
            int rw = Math.max(120, Math.min(w, 640));
            float ratio = rw / (float) Math.max(1, w);
            int rh = Math.max(48, Math.round(h * ratio));

            Bitmap mask = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888);
            Canvas mc = new Canvas(mask);
            Paint mp = new Paint(Paint.ANTI_ALIAS_FLAG);
            mp.setTypeface(face);
            mp.setTextSize(textSize * ratio);
            mp.setLetterSpacing(0.03f);
            mp.setColor(Color.WHITE);
            mc.drawText(timeStr, startX * ratio, baselineY * ratio, mp);

            int total = rw * rh;
            int[] px = new int[total];
            mask.getPixels(px, 0, rw, 0, 0, rw, rh);

            float[] alpha = new float[total];
            for (int i = 0; i < total; i++) {
                alpha[i] = ((px[i] >>> 24) & 0xFF) / 255f;
            }

            // Soft dome heightfield for plump water-drop curvature!
            float[] dome = alpha.clone();
            float[] tmp = new float[total];
            int blurR = Math.max(2, Math.round(5.5f * ratio * d));
            boxBlurFloat(dome, tmp, rw, rh, blurR);
            boxBlurFloat(dome, tmp, rw, rh, Math.max(1, blurR / 2));

            // Prepare blurred backdrop wallpaper pixels mapped to clock area (if available)
            int[] bgPx = null;
            if (blurredBackdrop != null && !blurredBackdrop.isRecycled()) {
                Bitmap cropBg = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888);
                Canvas bc = new Canvas(cropBg);
                int bw = blurredBackdrop.getWidth();
                int bh = blurredBackdrop.getHeight();
                // Sample upper-center band of wallpaper directly behind clock!
                int srcTop = Math.round(bh * 0.06f);
                int srcH = Math.max(16, Math.round(bh * 0.22f));
                Rect srcR = new Rect(0, srcTop, bw, Math.min(bh, srcTop + srcH));
                RectF dstR = new RectF(0, 0, rw, rh);
                bc.drawBitmap(blurredBackdrop, srcR, dstR, bmpPaint);
                bgPx = new int[total];
                cropBg.getPixels(bgPx, 0, rw, 0, 0, rw, rh);
                cropBg.recycle();
            }

            // Light vector (upper-left softbox)
            float lx = -0.52f, ly = -0.68f, lz = 0.52f;
            float ll = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
            lx /= ll; ly /= ll; lz /= ll;
            float hx = lx, hy = ly, hz = lz + 1f;
            float hl = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
            hx /= hl; hy /= hl; hz /= hl;

            float blurMix = 0.30f + (blurStrengthPct / 100f) * 0.52f;

            for (int y = 0; y < rh; y++) {
                int yU = Math.max(0, y - 1);
                int yD = Math.min(rh - 1, y + 1);
                for (int x = 0; x < rw; x++) {
                    int idx = y * rw + x;
                    float a = alpha[idx];
                    if (a < 0.02f) {
                        px[idx] = 0;
                        continue;
                    }
                    int xL = Math.max(0, x - 1);
                    int xR = Math.min(rw - 1, x + 1);

                    float gx = (dome[y * rw + xL] - dome[y * rw + xR]) * 18f;
                    float gy = (dome[yU * rw + x] - dome[yD * rw + x]) * 18f;
                    float gz = 1f;
                    float invN = 1f / (float) Math.sqrt(gx * gx + gy * gy + gz * gz);
                    float nx = gx * invN;
                    float ny = gy * invN;
                    float nz = gz * invN;

                    // Sample blurred wallpaper with subtle Snell-like water-drop refraction offset!
                    float br = 0.78f, bg = 0.90f, bb = 1.0f;
                    if (bgPx != null) {
                        int sx = Math.max(0, Math.min(rw - 1, Math.round(x + nx * 14f)));
                        int sy = Math.max(0, Math.min(rh - 1, Math.round(y + ny * 14f)));
                        int bcol = bgPx[sy * rw + sx];
                        br = ((bcol >>> 16) & 0xFF) / 255f;
                        bg = ((bcol >>> 8) & 0xFF) / 255f;
                        bb = (bcol & 0xFF) / 255f;
                        // Brighten & frost slightly like thick clear blurred water glass
                        br = clamp01(br * 0.85f + 0.28f);
                        bg = clamp01(bg * 0.88f + 0.32f);
                        bb = clamp01(bb * 0.92f + 0.38f);
                    }

                    // Translucent liquid glass body tint
                    float ndotl = Math.max(0f, nx * lx + ny * ly + nz * lz);
                    float shade = 0.78f + ndotl * 0.26f;
                    float r = br * shade * (1f - blurMix * 0.25f) + 0.18f * blurMix;
                    float g = bg * shade * (1f - blurMix * 0.22f) + 0.22f * blurMix;
                    float b = bb * shade * (1f - blurMix * 0.18f) + 0.28f * blurMix;

                    // Crisp Fresnel icy-white rim edge (water droplet contour!)
                    float fresnel = (float) Math.pow(clamp01(1f - nz), 2.1f) * 0.95f;
                    // Razor-sharp glossy specular lobe
                    float ndoth = Math.max(0f, nx * hx + ny * hy + nz * hz);
                    float spec = (float) Math.pow(ndoth, 28.0) * 0.92f + (float) Math.pow(ndoth, 7.0) * 0.22f;
                    // Subtle lower-right glowing caustic bounce
                    float caustic = clamp01(nx * 0.6f + ny * 0.75f) * clamp01(1f - nz * 0.8f) * 0.45f;

                    // Subtle thick glass rim edge darkening right inside the outer Fresnel edge
                    float innerEdge = clamp01(1f - Math.abs(dome[idx] - 0.56f) * 3.8f);
                    r = clamp01(r * (1f - innerEdge * 0.14f) + fresnel * 0.88f + spec + caustic * 0.65f);
                    g = clamp01(g * (1f - innerEdge * 0.10f) + fresnel * 0.96f + spec + caustic * 0.82f);
                    b = clamp01(b * (1f - innerEdge * 0.06f) + fresnel * 1.06f + spec + caustic * 0.96f);

                    // Translucent hollow glass center (wallpaper softly peeks right through!), bright crisp rims!
                    float coreOpacity = style == LauncherPrefs.CLOCK_MINIMAL_THIN ? 0.34f : 0.46f;
                    float outA = a * clamp01(coreOpacity + fresnel * 0.62f + spec * 0.58f + caustic * 0.22f);
                    px[idx] = (Math.round(outA * 255f) << 24)
                            | (Math.round(r * 255f) << 16)
                            | (Math.round(g * 255f) << 8)
                            | Math.round(b * 255f);
                }
            }

            Bitmap baked = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888);
            baked.setPixels(px, 0, rw, 0, 0, rw, rh);

            // Overlay delicate crisp Fresnel stroke + scattered mini 3D dew droplets
            Canvas oc = new Canvas(baked);
            Paint ep = new Paint(Paint.ANTI_ALIAS_FLAG);
            ep.setTypeface(face);
            ep.setTextSize(textSize * ratio);
            ep.setLetterSpacing(0.03f);
            ep.setStyle(Paint.Style.STROKE);
            ep.setStrokeWidth(Math.max(1f, 1.55f * ratio * d));
            ep.setShader(new LinearGradient(
                    startX * ratio, (baselineY - textBounds.height()) * ratio,
                    (startX + fillPaint.measureText(timeStr)) * ratio, baselineY * ratio,
                    new int[]{0xF2FFFFFF, 0x55B8EEFF, 0x38FFFFFF, 0xDDFFFFFF},
                    new float[]{0f, 0.38f, 0.68f, 1f}, Shader.TileMode.CLAMP));
            oc.drawText(timeStr, startX * ratio, baselineY * ratio, ep);

            if (showDroplets) {
                Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
                float[] rx = {0.06f, 0.16f, 0.28f, 0.39f, 0.55f, 0.66f, 0.78f, 0.89f, 0.94f, 0.11f, 0.45f, 0.73f, 0.22f, 0.61f};
                float[] ry = {0.26f, 0.68f, 0.36f, 0.78f, 0.28f, 0.64f, 0.32f, 0.62f, 0.42f, 0.52f, 0.48f, 0.74f, 0.20f, 0.44f};
                float tw = fillPaint.measureText(timeStr) * ratio;
                float th = textBounds.height() * ratio;
                float sx = startX * ratio;
                float topY = baselineY * ratio - th;
                for (int i = 0; i < rx.length; i++) {
                    int mx = Math.max(0, Math.min(rw - 1, Math.round(sx + tw * rx[i])));
                    int my = Math.max(0, Math.min(rh - 1, Math.round(topY + th * ry[i])));
                    if (alpha[my * rw + mx] < 0.7f) continue;
                    float dr = (i % 3 == 0 ? 3.8f : (i % 2 == 0 ? 2.6f : 1.7f)) * ratio * d * scale;
                    drawMiniDroplet(oc, dp, mx, my, dr);
                }
            }

            cachedTimeGlass = Bitmap.createScaledBitmap(baked, w, h, true);
            if (cachedTimeGlass != baked) baked.recycle();
            mask.recycle();
        } catch (Throwable t) {
            cachedTimeGlass = null;
        }
    }

    private void drawMiniDroplet(Canvas c, Paint p, float cx, float cy, float r) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(cx + r * 0.22f, cy + r * 0.24f, r * 1.15f,
                new int[]{0x55000E24, 0x00000000}, new float[]{0.3f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx + r * 0.22f, cy + r * 0.24f, r * 1.15f, p);

        p.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                new int[]{0x420A1E36, 0x18FFFFFF, 0x88E8F8FF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, p);

        p.setShader(null);
        p.setColor(0xF5FFFFFF);
        c.drawCircle(cx - r * 0.34f, cy - r * 0.34f, Math.max(0.8f, r * 0.28f), p);
    }

    private void drawLiquidAnalogOrb(Canvas canvas, int w, int h) {
        float d = getResources().getDisplayMetrics().density;
        float scale = sizePct / 100f;
        float cx = w * 0.5f;
        float r = Math.min(w, showDatePill ? h * 0.72f : h * 0.88f) * 0.44f;
        float cy = r + 10f * d;

        // Real blurred wallpaper refraction inside the crystal analog orb!
        if (blurredBackdrop != null && !blurredBackdrop.isRecycled()) {
            canvas.save();
            Path circle = new Path();
            circle.addCircle(cx, cy, r, Path.Direction.CW);
            canvas.clipPath(circle);
            BitmapShader shader = new BitmapShader(blurredBackdrop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            float s = Math.max((r * 2.4f) / blurredBackdrop.getWidth(), (r * 2.4f) / blurredBackdrop.getHeight());
            m.setScale(s, s);
            m.postTranslate(cx - r * 1.2f + tiltX * 14f, cy - r * 1.2f - tiltY * 14f);
            shader.setLocalMatrix(m);
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setShader(shader);
            fillPaint.setAlpha(185);
            canvas.drawCircle(cx, cy, r, fillPaint);
            fillPaint.setAlpha(255);
            canvas.restore();
        }

        // Translucent frosted liquid-glass dome glaze
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setShader(new RadialGradient(
                cx - r * 0.32f + tiltX * r * 0.22f,
                cy - r * 0.32f - tiltY * r * 0.22f,
                r * 1.25f,
                new int[]{0x66FFFFFF, 0x24BFEFFF, 0x160A1B33, 0x48FFFFFF},
                new float[]{0f, 0.45f, 0.82f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, fillPaint);

        // Thick Fresnel crystal bezel
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(2.6f * d);
        strokePaint.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                new int[]{0xF5FFFFFF, 0x48A0EAFF, 0x28FFFFFF, 0xCCFFFFFF},
                new float[]{0f, 0.38f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, strokePaint);

        // Silky curved upper-left softbox highlight oval
        canvas.save();
        canvas.rotate(-34f, cx, cy);
        RectF oval = new RectF(cx - r * 0.68f, cy - r * 0.86f, cx + r * 0.68f, cy - r * 0.16f);
        fillPaint.setShader(new RadialGradient(cx, cy - r * 0.68f, r * 0.62f,
                new int[]{0x75FFFFFF, 0x18FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawOval(oval, fillPaint);
        canvas.restore();

        // Hour ticks
        glintPaint.setShader(null);
        glintPaint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 12; i++) {
            double ang = Math.toRadians(i * 30 - 90);
            float inner = (i % 3 == 0) ? r * 0.75f : r * 0.83f;
            float outer = r * 0.90f;
            glintPaint.setColor(i % 3 == 0 ? 0xEEFFFFFF : 0x80FFFFFF);
            glintPaint.setStrokeWidth((i % 3 == 0 ? 2.5f : 1.4f) * d);
            canvas.drawLine(
                    cx + (float) Math.cos(ang) * inner,
                    cy + (float) Math.sin(ang) * inner,
                    cx + (float) Math.cos(ang) * outer,
                    cy + (float) Math.sin(ang) * outer,
                    glintPaint);
        }

        // Clock hands
        Calendar cal = Calendar.getInstance();
        int hr = cal.get(Calendar.HOUR);
        int min = cal.get(Calendar.MINUTE);
        double hrAng = Math.toRadians((hr + min / 60.0) * 30.0 - 90.0);
        double minAng = Math.toRadians(min * 6.0 - 90.0);

        glintPaint.setColor(0xF5FFFFFF);
        glintPaint.setStrokeWidth(3.8f * d);
        glintPaint.setShadowLayer(4f * d, 0, 2f * d, 0x66000000);
        canvas.drawLine(cx, cy,
                cx + (float) Math.cos(hrAng) * r * 0.48f,
                cy + (float) Math.sin(hrAng) * r * 0.48f, glintPaint);

        glintPaint.setColor(0xFFD8F6FF);
        glintPaint.setStrokeWidth(2.4f * d);
        canvas.drawLine(cx, cy,
                cx + (float) Math.cos(minAng) * r * 0.70f,
                cy + (float) Math.sin(minAng) * r * 0.70f, glintPaint);
        glintPaint.clearShadowLayer();

        glintPaint.setStyle(Paint.Style.FILL);
        glintPaint.setColor(0xFFFFFFFF);
        canvas.drawCircle(cx, cy, 4.4f * d, glintPaint);

        if (showDroplets) {
            float[] dAng = {215, 310, 42, 130, 260, 18, 172};
            float[] dRad = {0.62f, 0.52f, 0.72f, 0.65f, 0.42f, 0.36f, 0.56f};
            for (int i = 0; i < dAng.length; i++) {
                double a = Math.toRadians(dAng[i]);
                float gx = cx + (float) Math.cos(a) * r * dRad[i];
                float gy = cy + (float) Math.sin(a) * r * dRad[i];
                float gr = (i == 0 ? 5.2f : (i < 4 ? 3.2f : 2.1f)) * d;
                drawMiniDroplet(canvas, glintPaint, gx, gy, gr);
            }
        }

        if (showDatePill) {
            drawBlurredDatePill(canvas, cx, cy + r + 24f * d * scale, d * scale, new Date());
        }
    }

    private void drawBlurredDatePill(Canvas canvas, float cx, float y, float s, Date now) {
        String dateStr = new SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(now);
        String text = batteryPct >= 0
                ? dateStr + "  •  " + batteryPct + "%" + (charging ? " ⚡" : "")
                : dateStr;

        subPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        subPaint.setTextSize(13f * s);
        subPaint.setLetterSpacing(0.04f);
        float tw = subPaint.measureText(text);

        RectF pill = new RectF(cx - tw * 0.5f - 16f * s, y - 15f * s, cx + tw * 0.5f + 16f * s, y + 8f * s);
        float rad = 14f * s;

        // Real blurred backdrop fill inside the translucent glass pill
        if (blurredBackdrop != null && !blurredBackdrop.isRecycled()) {
            canvas.save();
            Path pp = new Path();
            pp.addRoundRect(pill, rad, rad, Path.Direction.CW);
            canvas.clipPath(pp);
            BitmapShader bs = new BitmapShader(blurredBackdrop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            float sc = Math.max(getWidth() / (float) blurredBackdrop.getWidth(), 1f);
            m.setScale(sc, sc);
            bs.setLocalMatrix(m);
            fillPaint.setShader(bs);
            fillPaint.setAlpha(155);
            canvas.drawRoundRect(pill, rad, rad, fillPaint);
            fillPaint.setAlpha(255);
            canvas.restore();
        }

        // Milky liquid glass sheen glaze
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setShader(new LinearGradient(pill.left, pill.top, pill.left, pill.bottom,
                new int[]{0x48FFFFFF, 0x16B8ECFF, 0x2EFFFFFF}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(pill, rad, rad, fillPaint);

        // Fresnel crisp rim border
        strokePaint.setShader(new LinearGradient(pill.left, pill.top, pill.right, pill.bottom,
                new int[]{0xAAFFFFFF, 0x30FFFFFF, 0x7AFFFFFF}, null, Shader.TileMode.CLAMP));
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(1.1f * s);
        canvas.drawRoundRect(pill, rad, rad, strokePaint);

        subPaint.setColor(0xF5FFFFFF);
        subPaint.setShadowLayer(4f * s, 0f, 1.5f * s, 0x70000000);
        canvas.drawText(text, cx - tw * 0.5f, y, subPaint);
        subPaint.clearShadowLayer();
    }

    private static Bitmap blurBitmap(Bitmap src, int radius) {
        int w = src.getWidth(), h = src.getHeight();
        int[] pix = new int[w * h];
        int[] tmp = new int[w * h];
        src.getPixels(pix, 0, w, 0, 0, w, h);
        int r = Math.max(1, Math.min(14, radius));
        int div = r * 2 + 1;
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 0; y < h; y++) {
                int row = y * w;
                int sr = 0, sg = 0, sb = 0;
                for (int x = -r; x <= r; x++) {
                    int c = pix[row + Math.max(0, Math.min(w - 1, x))];
                    sr += (c >>> 16) & 0xFF; sg += (c >>> 8) & 0xFF; sb += c & 0xFF;
                }
                for (int x = 0; x < w; x++) {
                    tmp[row + x] = 0xFF000000 | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                    int rem = pix[row + Math.max(0, x - r)];
                    int add = pix[row + Math.min(w - 1, x + r + 1)];
                    sr += ((add >>> 16) & 0xFF) - ((rem >>> 16) & 0xFF);
                    sg += ((add >>> 8) & 0xFF) - ((rem >>> 8) & 0xFF);
                    sb += (add & 0xFF) - (rem & 0xFF);
                }
            }
            for (int x = 0; x < w; x++) {
                int sr = 0, sg = 0, sb = 0;
                for (int y = -r; y <= r; y++) {
                    int c = tmp[Math.max(0, Math.min(h - 1, y)) * w + x];
                    sr += (c >>> 16) & 0xFF; sg += (c >>> 8) & 0xFF; sb += c & 0xFF;
                }
                for (int y = 0; y < h; y++) {
                    pix[y * w + x] = 0xFF000000 | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                    int rem = tmp[Math.max(0, y - r) * w + x];
                    int add = tmp[Math.min(h - 1, y + r + 1) * w + x];
                    sr += ((add >>> 16) & 0xFF) - ((rem >>> 16) & 0xFF);
                    sg += ((add >>> 8) & 0xFF) - ((rem >>> 8) & 0xFF);
                    sb += (add & 0xFF) - (rem & 0xFF);
                }
            }
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(pix, 0, w, 0, 0, w, h);
        return out;
    }

    private static void boxBlurFloat(float[] data, float[] tmp, int w, int h, int radius) {
        if (radius <= 0) return;
        float inv = 1f / (radius * 2 + 1);
        for (int y = 0; y < h; y++) {
            int row = y * w;
            float sum = 0f;
            for (int x = -radius; x <= radius; x++) {
                sum += data[row + Math.max(0, Math.min(w - 1, x))];
            }
            for (int x = 0; x < w; x++) {
                tmp[row + x] = sum * inv;
                sum += data[row + Math.min(w - 1, x + radius + 1)] - data[row + Math.max(0, x - radius)];
            }
        }
        for (int x = 0; x < w; x++) {
            float sum = 0f;
            for (int y = -radius; y <= radius; y++) {
                sum += tmp[Math.max(0, Math.min(h - 1, y)) * w + x];
            }
            for (int y = 0; y < h; y++) {
                data[y * w + x] = sum * inv;
                sum += tmp[Math.min(h - 1, y + radius + 1) * w + x] - tmp[Math.max(0, y - radius) * w + x];
            }
        }
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }
}

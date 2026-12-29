package com.liquidglass.launcher.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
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
 * Transparent Liquid Glass Clock widget — completely borderless (no heavy box!)
 * featuring crystal translucent typography, refractive Fresnel edges, moving
 * 5D specular sheen, tiny water droplet glints, and an Analog Liquid Orb mode.
 */
public class LiquidGlassClockView extends View {
    private int style = LauncherPrefs.CLOCK_LIQUID_DIGITAL;
    private int sizePct = 100;
    private int formatMode = LauncherPrefs.CLOCK_FMT_AUTO;
    private boolean showDroplets = true;
    private boolean showDatePill = true;

    private float tiltX = 0f;
    private float tiltY = 0f;
    private int batteryPct = -1;
    private boolean charging = false;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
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

    public void configure(int style, int sizePct, int formatMode, boolean droplets, boolean datePill) {
        this.style = style;
        this.sizePct = Math.max(65, Math.min(140, sizePct));
        this.formatMode = formatMode;
        this.showDroplets = droplets;
        this.showDatePill = datePill;
        setVisibility(style == LauncherPrefs.CLOCK_HIDDEN ? GONE : VISIBLE);
        requestLayout();
        invalidate();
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
        int baseH = style == LauncherPrefs.CLOCK_ANALOG_ORB ? 156 : 122;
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
            drawLiquidDigitalClock(canvas, w, h);
        }
    }

    private void drawLiquidDigitalClock(Canvas canvas, int w, int h) {
        float d = getResources().getDisplayMetrics().density;
        float scale = sizePct / 100f;

        boolean use24 = formatMode == LauncherPrefs.CLOCK_FMT_24H
                || (formatMode == LauncherPrefs.CLOCK_FMT_AUTO && DateFormat.is24HourFormat(getContext()));
        Date now = new Date();
        SimpleDateFormat tf = new SimpleDateFormat(use24 ? "HH:mm" : "hh:mm", Locale.getDefault());
        String timeStr = tf.format(now);
        String amPm = use24 ? "" : new SimpleDateFormat("a", Locale.getDefault()).format(now);

        float textSize = 72f * d * scale;
        Typeface face;
        float strokeW;
        if (style == LauncherPrefs.CLOCK_MINIMAL_THIN) {
            face = Typeface.create("sans-serif-thin", Typeface.NORMAL);
            strokeW = 1.6f * d * scale;
        } else if (style == LauncherPrefs.CLOCK_BOLD_CRYSTAL) {
            face = Typeface.create("sans-serif-medium", Typeface.BOLD);
            strokeW = 2.8f * d * scale;
        } else {
            face = Typeface.create("sans-serif-light", Typeface.BOLD);
            strokeW = 2.3f * d * scale;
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

        timePath.reset();
        fillPaint.getTextPath(timeStr, 0, timeStr.length(), startX, baselineY, timePath);

        // 1. Soft 3D depth cast shadow moving opposite to tilt
        canvas.save();
        float shX = -tiltX * 6f * d + 2f * d;
        float shY = tiltY * 5f * d + 5f * d;
        canvas.translate(shX, shY);
        shadowPaint.setStyle(Paint.Style.FILL);
        shadowPaint.setColor(0x45020818);
        canvas.drawPath(timePath, shadowPaint);
        canvas.restore();

        // 2. Translucent liquid-glass inner body fill (wallpaper shines softly through!)
        float shimmerShift = tiltX * w * 0.22f;
        fillPaint.setStyle(Paint.Style.FILL);
        int fillAlphaTop = style == LauncherPrefs.CLOCK_MINIMAL_THIN ? 0x52 : 0x62;
        int fillAlphaMid = style == LauncherPrefs.CLOCK_MINIMAL_THIN ? 0x1E : 0x26;
        int fillAlphaBot = style == LauncherPrefs.CLOCK_MINIMAL_THIN ? 0x44 : 0x56;
        fillPaint.setShader(new LinearGradient(
                startX + shimmerShift, baselineY - textBounds.height(),
                startX + textW - shimmerShift, baselineY,
                new int[]{
                        Color.argb(fillAlphaTop, 255, 255, 255),
                        Color.argb(fillAlphaMid, 190, 235, 255),
                        Color.argb(fillAlphaBot, 235, 250, 255)
                },
                new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawPath(timePath, fillPaint);

        // 3. Refractive Fresnel bright crystal edge stroke (signature liquid glass look!)
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(strokeW);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setShader(new LinearGradient(
                startX - shimmerShift * 0.7f, baselineY - textBounds.height(),
                startX + textW + shimmerShift * 0.7f, baselineY + 4f * d,
                new int[]{
                        0xEEFFFFFF,
                        0x66B8EEFF,
                        0x28FFFFFF,
                        0xCCFFFFFF
                },
                new float[]{0f, 0.35f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawPath(timePath, strokePaint);

        // 4. Tiny glossy water-droplet glints clipped inside the transparent clock numerals
        if (showDroplets) {
            canvas.save();
            canvas.clipPath(timePath);
            // Sweeping glass sheen band across upper half of numerals
            glintPaint.setStyle(Paint.Style.FILL);
            glintPaint.setShader(new LinearGradient(
                    startX, baselineY - textBounds.height(),
                    startX, baselineY - textBounds.height() * 0.42f,
                    new int[]{0x75FFFFFF, 0x10FFFFFF},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRect(startX - 10f, baselineY - textBounds.height() - 10f,
                    startX + textW + 10f, baselineY - textBounds.height() * 0.40f, glintPaint);

            // Scattered micro crystal dew glints inside digits
            glintPaint.setShader(null);
            float[] relX = {0.08f, 0.21f, 0.34f, 0.56f, 0.69f, 0.84f, 0.93f, 0.14f, 0.44f, 0.77f};
            float[] relY = {0.22f, 0.64f, 0.38f, 0.26f, 0.72f, 0.31f, 0.58f, 0.82f, 0.52f, 0.46f};
            for (int i = 0; i < relX.length; i++) {
                float gx = startX + textW * relX[i];
                float gy = baselineY - textBounds.height() * relY[i];
                float gr = (i % 3 == 0 ? 2.4f : 1.3f) * d * scale;
                glintPaint.setColor(0x55000000);
                canvas.drawCircle(gx + gr * 0.35f, gy + gr * 0.35f, gr * 1.05f, glintPaint);
                glintPaint.setColor(0xD8FFFFFF);
                canvas.drawCircle(gx - gr * 0.25f, gy - gr * 0.25f, gr * 0.65f, glintPaint);
            }
            canvas.restore();
        }

        // AM/PM crisp floating label
        if (!amPm.isEmpty()) {
            subPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            subPaint.setTextSize(13f * d * scale);
            subPaint.setColor(0xDDFFFFFF);
            subPaint.setShadowLayer(4f * d, 0f, 1.5f * d, 0x66000000);
            canvas.drawText(amPm.toUpperCase(Locale.getDefault()),
                    startX + textW + 6f * d, baselineY - textBounds.height() * 0.56f, subPaint);
        }

        // 5. Borderless liquid-glass date & battery shimmer line underneath
        if (showDatePill) {
            drawDateAndBatteryGlassLine(canvas, cx, baselineY + 26f * d * scale, d * scale, now);
        }
    }

    private void drawLiquidAnalogOrb(Canvas canvas, int w, int h) {
        float d = getResources().getDisplayMetrics().density;
        float scale = sizePct / 100f;
        float cx = w * 0.5f;
        float r = Math.min(w, showDatePill ? h * 0.72f : h * 0.88f) * 0.44f;
        float cy = r + 10f * d;

        // 1. Subtle refractive orb interior (completely translucent!)
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setShader(new RadialGradient(
                cx - r * 0.3f + tiltX * r * 0.2f,
                cy - r * 0.3f - tiltY * r * 0.2f,
                r * 1.2f,
                new int[]{0x42FFFFFF, 0x16BFEFFF, 0x0A0A1B33, 0x35FFFFFF},
                new float[]{0f, 0.45f, 0.82f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, fillPaint);

        // 2. Fresnel glass bezel rim
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(2.4f * d);
        strokePaint.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                new int[]{0xE8FFFFFF, 0x38A0EAFF, 0x20FFFFFF, 0xB8FFFFFF},
                new float[]{0f, 0.38f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, strokePaint);

        // 3. Sweeping top-left glossy reflection arc (matches liquid glass aesthetic!)
        RectF oval = new RectF(cx - r * 0.84f, cy - r * 0.84f, cx + r * 0.84f, cy + r * 0.84f);
        strokePaint.setStrokeWidth(r * 0.14f);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setShader(new LinearGradient(cx - r, cy - r, cx, cy,
                new int[]{0x66FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        canvas.drawArc(oval, 198f, 82f, false, strokePaint);

        // 4. Hour ticks
        glintPaint.setShader(null);
        glintPaint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 12; i++) {
            double ang = Math.toRadians(i * 30 - 90);
            float inner = (i % 3 == 0) ? r * 0.76f : r * 0.84f;
            float outer = r * 0.91f;
            glintPaint.setColor(i % 3 == 0 ? 0xE0FFFFFF : 0x70FFFFFF);
            glintPaint.setStrokeWidth((i % 3 == 0 ? 2.4f : 1.3f) * d);
            canvas.drawLine(
                    cx + (float) Math.cos(ang) * inner,
                    cy + (float) Math.sin(ang) * inner,
                    cx + (float) Math.cos(ang) * outer,
                    cy + (float) Math.sin(ang) * outer,
                    glintPaint);
        }

        // 5. Clock hands
        Calendar cal = Calendar.getInstance();
        int hr = cal.get(Calendar.HOUR);
        int min = cal.get(Calendar.MINUTE);
        double hrAng = Math.toRadians((hr + min / 60.0) * 30.0 - 90.0);
        double minAng = Math.toRadians(min * 6.0 - 90.0);

        glintPaint.setColor(0xEEFFFFFF);
        glintPaint.setStrokeWidth(3.6f * d);
        glintPaint.setShadowLayer(4f * d, 0, 2f * d, 0x66000000);
        canvas.drawLine(cx, cy,
                cx + (float) Math.cos(hrAng) * r * 0.48f,
                cy + (float) Math.sin(hrAng) * r * 0.48f, glintPaint);

        glintPaint.setColor(0xF5D8F6FF);
        glintPaint.setStrokeWidth(2.4f * d);
        canvas.drawLine(cx, cy,
                cx + (float) Math.cos(minAng) * r * 0.70f,
                cy + (float) Math.sin(minAng) * r * 0.70f, glintPaint);
        glintPaint.clearShadowLayer();

        // Center crystal droplet pin
        glintPaint.setStyle(Paint.Style.FILL);
        glintPaint.setColor(0xFFFFFFFF);
        canvas.drawCircle(cx, cy, 4.2f * d, glintPaint);

        // Micro water droplets on orb glass
        if (showDroplets) {
            float[] dAng = {215, 310, 42, 130, 260};
            float[] dRad = {0.62f, 0.52f, 0.72f, 0.65f, 0.42f};
            for (int i = 0; i < dAng.length; i++) {
                double a = Math.toRadians(dAng[i]);
                float gx = cx + (float) Math.cos(a) * r * dRad[i];
                float gy = cy + (float) Math.sin(a) * r * dRad[i];
                float gr = (i == 0 ? 4.2f : 2.3f) * d;
                glintPaint.setColor(0x45000000);
                canvas.drawCircle(gx + gr * 0.25f, gy + gr * 0.25f, gr, glintPaint);
                glintPaint.setColor(0xCCFFFFFF);
                canvas.drawCircle(gx - gr * 0.25f, gy - gr * 0.25f, gr * 0.45f, glintPaint);
            }
        }

        if (showDatePill) {
            drawDateAndBatteryGlassLine(canvas, cx, cy + r + 24f * d * scale, d * scale, new Date());
        }
    }

    private void drawDateAndBatteryGlassLine(Canvas canvas, float cx, float y, float s, Date now) {
        String dateStr = new SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(now);
        String text = batteryPct >= 0
                ? dateStr + "  •  " + batteryPct + "%" + (charging ? " ⚡" : "")
                : dateStr;

        subPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        subPaint.setTextSize(13.5f * s);
        subPaint.setLetterSpacing(0.04f);
        float tw = subPaint.measureText(text);

        // Ultra-subtle translucent glass pill outline (almost invisible, pure liquid glass glint!)
        RectF pill = new RectF(cx - tw * 0.5f - 14f * s, y - 14f * s, cx + tw * 0.5f + 14f * s, y + 7f * s);
        fillPaint.setShader(null);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(0x1CFFFFFF);
        canvas.drawRoundRect(pill, 16f * s, 16f * s, fillPaint);

        strokePaint.setShader(new LinearGradient(pill.left, pill.top, pill.right, pill.bottom,
                new int[]{0x58FFFFFF, 0x18FFFFFF, 0x42FFFFFF}, null, Shader.TileMode.CLAMP));
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(1f * s);
        canvas.drawRoundRect(pill, 16f * s, 16f * s, strokePaint);

        subPaint.setColor(0xE8F4FFFE);
        subPaint.setShadowLayer(4f * s, 0f, 1.5f * s, 0x70000000);
        canvas.drawText(text, cx - tw * 0.5f, y, subPaint);
        subPaint.clearShadowLayer();
    }
}

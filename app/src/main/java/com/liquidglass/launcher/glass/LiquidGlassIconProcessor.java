package com.liquidglass.launcher.glass;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;

import com.liquidglass.launcher.core.LauncherPrefs;

import java.util.Random;

/**
 * Transforms ANY system or installed app icon into a borderless, zero-background,
 * crystal-clear 3D liquid glass icon with realistic water droplets, refractive
 * dome curvature, inner caustics, and sweeping curved specular reflections.
 */
public final class LiquidGlassIconProcessor {

    private LiquidGlassIconProcessor() {}

    public static Bitmap render(Drawable drawable,
                                int outputSize,
                                int seed,
                                int shapeMode,
                                boolean stripFlatBg,
                                int dropletStyle,
                                int transparencyPct,
                                int glossPct,
                                float densityMultiplier) {
        if (drawable == null || outputSize <= 0) return null;

        try {
            // 1. Extract crisp source icon onto transparent canvas with small padding
            Bitmap src = extractIconBitmap(drawable, outputSize, shapeMode, stripFlatBg);
            if (src == null) return null;

            // 2. Apply shape mask / smart borderless background stripping
            int w = src.getWidth();
            int h = src.getHeight();
            int total = w * h;
            int[] pixels = new int[total];
            src.getPixels(pixels, 0, w, 0, 0, w, h);

            if (shapeMode == LauncherPrefs.SHAPE_LIQUID_SPHERE) {
                applySphereMask(pixels, w, h);
            } else {
                // Zero-BG silhouette: optionally flood-fill remove flat neutral white/gray/black plate
                if (stripFlatBg && hasSolidNeutralBorder(pixels, w, h)) {
                    stripEdgeConnectedBackground(pixels, w, h);
                } else if (shapeMode == LauncherPrefs.SHAPE_NATURAL_CRYSTAL) {
                    trimHardSquareCorners(pixels, w, h, 0.24f);
                }
            }

            // Ensure icon fills cleanly with small safe margin for rim highlight (no clipping)
            Bitmap clean = tightenAndCenter(pixels, w, h, outputSize, 0.045f);
            src.recycle();
            if (clean == null) return null;

            // 3. Read centered pixels and compute alpha-based glass dome heightfield + internal bevel
            clean.getPixels(pixels, 0, outputSize, 0, 0, outputSize, outputSize);
            applyLiquidGlassShader(pixels, outputSize, outputSize, transparencyPct, glossPct);

            Bitmap glassBmp = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888);
            glassBmp.setPixels(pixels, 0, outputSize, 0, 0, outputSize, outputSize);
            clean.recycle();

            // 4. Composite curved studio softbox specular arcs & realistic 3D water droplets
            Bitmap maskAlpha = glassBmp.extractAlpha();
            Canvas canvas = new Canvas(glassBmp);

            // Overlay layer so specular reflections and water droplets respect the exact alpha silhouette
            Paint layerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            int save = canvas.saveLayer(0, 0, outputSize, outputSize, layerPaint);

            float glossFactor = Math.max(0.2f, Math.min(1.0f, glossPct / 100f));
            drawSpecularArcs(canvas, outputSize, glossFactor);

            if (dropletStyle != LauncherPrefs.DROPLETS_OFF) {
                drawWaterDroplets(canvas, pixels, outputSize, seed, dropletStyle, glossFactor, densityMultiplier);
            }

            // Clip all overlays strictly inside the icon's exact borderless alpha silhouette
            Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            maskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            canvas.drawBitmap(maskAlpha, 0, 0, maskPaint);
            canvas.restoreToCount(save);

            maskAlpha.recycle();
            return glassBmp;
        } catch (OutOfMemoryError oom) {
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Bitmap extractIconBitmap(Drawable drawable, int size, int shapeMode, boolean stripFlatBg) {
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable adaptive = (AdaptiveIconDrawable) drawable;
            Drawable fg = adaptive.getForeground();
            Drawable bg = adaptive.getBackground();

            // Draw slightly zoomed out from 108dp adaptive space so nothing is awkwardly cropped
            int inset = Math.round(-size * 0.22f);
            if (shapeMode == LauncherPrefs.SHAPE_LIQUID_SPHERE) {
                if (bg != null) {
                    bg.setBounds(inset, inset, size - inset, size - inset);
                    bg.draw(canvas);
                }
                if (fg != null) {
                    fg.setBounds(inset, inset, size - inset, size - inset);
                    fg.draw(canvas);
                }
                return bmp;
            }

            // For Pure Silhouette (Zero BG): check if background is a flat neutral white/off-white/black plate
            if (stripFlatBg && fg != null) {
                boolean neutralBg = isDrawableMostlyNeutralPlate(bg);
                boolean colorfulFg = isForegroundVibrant(fg);
                if (neutralBg && colorfulFg) {
                    // Render ONLY the colorful foreground glyph with ZERO background plate!
                    int fgInset = Math.round(-size * 0.14f);
                    fg.setBounds(fgInset, fgInset, size - fgInset, size - fgInset);
                    fg.draw(canvas);
                    if (countOpaquePixels(bmp) > size * size * 0.03f) {
                        return bmp;
                    }
                    bmp.eraseColor(Color.TRANSPARENT);
                }
            }

            // Colored adaptive background (e.g. WhatsApp green, YouTube red): render as clean round crystal sphere
            if (bg != null) {
                bg.setBounds(inset, inset, size - inset, size - inset);
                bg.draw(canvas);
            }
            if (fg != null) {
                fg.setBounds(inset, inset, size - inset, size - inset);
                fg.draw(canvas);
            }
            int[] px = new int[size * size];
            bmp.getPixels(px, 0, size, 0, 0, size, size);
            trimHardSquareCorners(px, size, size, shapeMode == LauncherPrefs.SHAPE_PURE_SILHOUETTE ? 0.50f : 0.30f);
            bmp.setPixels(px, 0, size, 0, 0, size, size);
            return bmp;
        }

        // Standard / legacy / Bitmap / Vector drawable
        if (drawable instanceof BitmapDrawable) {
            Bitmap b = ((BitmapDrawable) drawable).getBitmap();
            if (b != null && !b.isRecycled()) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                RectF dst = fitRect(b.getWidth(), b.getHeight(), size);
                canvas.drawBitmap(b, null, dst, p);
                return bmp;
            }
        }

        int pad = Math.round(size * 0.04f);
        drawable.setBounds(pad, pad, size - pad, size - pad);
        drawable.draw(canvas);
        return bmp;
    }

    private static RectF fitRect(int bw, int bh, int size) {
        if (bw <= 0 || bh <= 0) return new RectF(0, 0, size, size);
        float maxSide = size * 0.94f;
        float scale = Math.min(maxSide / bw, maxSide / bh);
        float dw = bw * scale;
        float dh = bh * scale;
        float left = (size - dw) * 0.5f;
        float top = (size - dh) * 0.5f;
        return new RectF(left, top, left + dw, top + dh);
    }

    private static boolean isDrawableMostlyNeutralPlate(Drawable d) {
        if (d == null) return true;
        try {
            int s = 24;
            Bitmap tmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(tmp);
            d.setBounds(0, 0, s, s);
            d.draw(c);
            int neutralCount = 0;
            int total = 0;
            int firstR = 0, firstG = 0, firstB = 0;
            int maxDiff = 0;
            float[] hsv = new float[3];
            for (int y = 4; y < s - 4; y += 2) {
                for (int x = 4; x < s - 4; x += 2) {
                    int col = tmp.getPixel(x, y);
                    int a = Color.alpha(col);
                    if (a < 20) {
                        neutralCount++;
                        total++;
                        continue;
                    }
                    int r = Color.red(col), g = Color.green(col), b = Color.blue(col);
                    if (total == 0) {
                        firstR = r; firstG = g; firstB = b;
                    } else {
                        int diff = Math.abs(r - firstR) + Math.abs(g - firstG) + Math.abs(b - firstB);
                        if (diff > maxDiff) maxDiff = diff;
                    }
                    Color.colorToHSV(col, hsv);
                    // White / very light gray / off-white / dark flat plate
                    boolean lightNeutral = (hsv[1] < 0.16f && hsv[2] > 0.78f);
                    boolean darkNeutral = (hsv[1] < 0.18f && hsv[2] < 0.22f);
                    if (lightNeutral || darkNeutral) neutralCount++;
                    total++;
                }
            }
            tmp.recycle();
            return total == 0 || (neutralCount >= total * 0.86f && maxDiff < 55);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isForegroundVibrant(Drawable fg) {
        if (fg == null) return false;
        try {
            int s = 32;
            Bitmap tmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(tmp);
            fg.setBounds(0, 0, s, s);
            fg.draw(c);
            int opaque = 0;
            int colorful = 0;
            int dark = 0;
            float[] hsv = new float[3];
            for (int y = 4; y < s - 4; y += 2) {
                for (int x = 4; x < s - 4; x += 2) {
                    int col = tmp.getPixel(x, y);
                    if (Color.alpha(col) < 80) continue;
                    opaque++;
                    Color.colorToHSV(col, hsv);
                    if (hsv[1] > 0.24f && hsv[2] > 0.18f) colorful++;
                    if (hsv[2] < 0.35f) dark++;
                }
            }
            tmp.recycle();
            return opaque > 12 && (colorful >= opaque * 0.18f || dark >= opaque * 0.30f);
        } catch (Throwable t) {
            return false;
        }
    }

    private static int countOpaquePixels(Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int count = 0;
        for (int y = 0; y < h; y += 4) {
            for (int x = 0; x < w; x += 4) {
                if (Color.alpha(bmp.getPixel(x, y)) > 100) count++;
            }
        }
        return count * 16;
    }

    private static void applySphereMask(int[] pixels, int w, int h) {
        float cx = (w - 1) * 0.5f;
        float cy = (h - 1) * 0.5f;
        float radius = Math.min(w, h) * 0.455f;
        for (int y = 0; y < h; y++) {
            float dy = y - cy;
            for (int x = 0; x < w; x++) {
                float dx = x - cx;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                int idx = y * w + x;
                int a = (pixels[idx] >>> 24) & 0xFF;
                if (a == 0) continue;
                float coverage = clamp01(radius - d + 0.75f);
                int newA = Math.round(a * coverage);
                pixels[idx] = (newA << 24) | (pixels[idx] & 0x00FFFFFF);
            }
        }
    }

    private static void trimHardSquareCorners(int[] pixels, int w, int h, float cornerRatio) {
        // Only round corners if the bitmap actually fills near its corners like a square plate
        int cornerOpaque = 0;
        int[][] probes = {{6, 6}, {w - 7, 6}, {6, h - 7}, {w - 7, h - 7}};
        for (int[] pt : probes) {
            if (pt[0] >= 0 && pt[0] < w && pt[1] >= 0 && pt[1] < h) {
                if (((pixels[pt[1] * w + pt[0]] >>> 24) & 0xFF) > 180) cornerOpaque++;
            }
        }
        if (cornerOpaque < 3) return;

        float margin = Math.min(w, h) * 0.045f;
        float left = margin, top = margin, right = w - 1 - margin, bottom = h - 1 - margin;
        float r = Math.min(right - left, bottom - top) * cornerRatio;
        float innerL = left + r, innerR = right - r, innerT = top + r, innerB = bottom - r;

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int idx = y * w + x;
                int a = (pixels[idx] >>> 24) & 0xFF;
                if (a == 0) continue;
                float dx = Math.max(Math.max(innerL - x, 0f), x - innerR);
                float dy = Math.max(Math.max(innerT - y, 0f), y - innerB);
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                float coverage = clamp01(r - d + 0.75f);
                if (coverage < 1f) {
                    int newA = Math.round(a * coverage);
                    pixels[idx] = (newA << 24) | (pixels[idx] & 0x00FFFFFF);
                }
            }
        }
    }

    private static boolean hasSolidNeutralBorder(int[] pixels, int w, int h) {
        int samples = 0, opaqueNeutral = 0, transparent = 0;
        int sumR = 0, sumG = 0, sumB = 0;
        float[] hsv = new float[3];
        int step = Math.max(2, w / 16);
        for (int i = 0; i < w; i += step) {
            int[] edgeCoords = {i, (h - 1) * w + i};
            for (int idx : edgeCoords) {
                samples++;
                int col = pixels[idx];
                int a = (col >>> 24) & 0xFF;
                if (a < 25) {
                    transparent++;
                    continue;
                }
                Color.colorToHSV(col, hsv);
                if (hsv[1] < 0.14f && (hsv[2] > 0.85f || hsv[2] < 0.16f)) {
                    opaqueNeutral++;
                    sumR += (col >>> 16) & 0xFF;
                    sumG += (col >>> 8) & 0xFF;
                    sumB += col & 0xFF;
                }
            }
        }
        return samples > 0 && opaqueNeutral > samples * 0.55f && transparent < samples * 0.45f;
    }

    /**
     * Flood-fills inward from image borders to remove flat solid white/light/dark plates
     * while strictly preserving interior whites (e.g. Chrome's white inner ring or glyphs).
     */
    private static void stripEdgeConnectedBackground(int[] pixels, int w, int h) {
        int total = w * h;
        // Sample dominant border color
        int refR = 0, refG = 0, refB = 0, cnt = 0;
        int[] seeds = {0, w - 1, (h - 1) * w, total - 1, w / 2, (h - 1) * w + w / 2};
        for (int s : seeds) {
            int col = pixels[s];
            if (((col >>> 24) & 0xFF) > 150) {
                refR += (col >>> 16) & 0xFF;
                refG += (col >>> 8) & 0xFF;
                refB += col & 0xFF;
                cnt++;
            }
        }
        if (cnt == 0) return;
        refR /= cnt; refG /= cnt; refB /= cnt;

        boolean[] visited = new boolean[total];
        int[] queue = new int[total];
        int head = 0, tail = 0;

        for (int x = 0; x < w; x++) {
            int topIdx = x;
            int botIdx = (h - 1) * w + x;
            if (!visited[topIdx] && matchesBg(pixels[topIdx], refR, refG, refB, 42)) {
                visited[topIdx] = true; queue[tail++] = topIdx;
            }
            if (!visited[botIdx] && matchesBg(pixels[botIdx], refR, refG, refB, 42)) {
                visited[botIdx] = true; queue[tail++] = botIdx;
            }
        }
        for (int y = 0; y < h; y++) {
            int lIdx = y * w;
            int rIdx = y * w + (w - 1);
            if (!visited[lIdx] && matchesBg(pixels[lIdx], refR, refG, refB, 42)) {
                visited[lIdx] = true; queue[tail++] = lIdx;
            }
            if (!visited[rIdx] && matchesBg(pixels[rIdx], refR, refG, refB, 42)) {
                visited[rIdx] = true; queue[tail++] = rIdx;
            }
        }

        while (head < tail) {
            int idx = queue[head++];
            int x = idx % w;
            int y = idx / w;
            if (x > 0) {
                int n = idx - 1;
                if (!visited[n] && matchesBg(pixels[n], refR, refG, refB, 34)) {
                    visited[n] = true; queue[tail++] = n;
                }
            }
            if (x < w - 1) {
                int n = idx + 1;
                if (!visited[n] && matchesBg(pixels[n], refR, refG, refB, 34)) {
                    visited[n] = true; queue[tail++] = n;
                }
            }
            if (y > 0) {
                int n = idx - w;
                if (!visited[n] && matchesBg(pixels[n], refR, refG, refB, 34)) {
                    visited[n] = true; queue[tail++] = n;
                }
            }
            if (y < h - 1) {
                int n = idx + w;
                if (!visited[n] && matchesBg(pixels[n], refR, refG, refB, 34)) {
                    visited[n] = true; queue[tail++] = n;
                }
            }
        }

        // Safety check: don't wipe out an icon that became almost completely empty
        int remaining = 0;
        for (int i = 0; i < total; i++) {
            if (!visited[i] && ((pixels[i] >>> 24) & 0xFF) > 80) remaining++;
        }
        if (remaining < total * 0.08f) return;

        for (int i = 0; i < total; i++) {
            if (visited[i]) {
                pixels[i] = 0x00000000;
            }
        }

        // Soft 1-pixel anti-alias edge feather adjacent to removed background
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                int idx = y * w + x;
                if (visited[idx]) continue;
                int a = (pixels[idx] >>> 24) & 0xFF;
                if (a == 0) continue;
                if (visited[idx - 1] || visited[idx + 1] || visited[idx - w] || visited[idx + w]) {
                    int diff = colorDiff(pixels[idx], refR, refG, refB);
                    if (diff < 85) {
                        float k = clamp01((diff - 22f) / 63f);
                        int newA = Math.round(a * k);
                        pixels[idx] = (newA << 24) | (pixels[idx] & 0x00FFFFFF);
                    }
                }
            }
        }
    }

    private static boolean matchesBg(int col, int refR, int refG, int refB, int tol) {
        int a = (col >>> 24) & 0xFF;
        if (a < 25) return true;
        return colorDiff(col, refR, refG, refB) <= tol;
    }

    private static int colorDiff(int col, int refR, int refG, int refB) {
        int dr = Math.abs(((col >>> 16) & 0xFF) - refR);
        int dg = Math.abs(((col >>> 8) & 0xFF) - refG);
        int db = Math.abs((col & 0xFF) - refB);
        return Math.max(dr, Math.max(dg, db));
    }

    private static Bitmap tightenAndCenter(int[] pixels, int w, int h, int outputSize, float padFraction) {
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (((pixels[y * w + x] >>> 24) & 0xFF) > 16) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        Bitmap tmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        tmp.setPixels(pixels, 0, w, 0, 0, w, h);
        if (maxX <= minX || maxY <= minY) return tmp;

        int bw = maxX - minX + 1;
        int bh = maxY - minY + 1;
        float target = outputSize * (1f - padFraction * 2f);
        float scale = Math.min(target / bw, target / bh);
        float dw = bw * scale;
        float dh = bh * scale;
        float left = (outputSize - dw) * 0.5f;
        float top = (outputSize - dh) * 0.5f;

        Bitmap out = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(tmp,
                new android.graphics.Rect(minX, minY, maxX + 1, maxY + 1),
                new RectF(left, top, left + dw, top + dh),
                p);
        tmp.recycle();
        return out;
    }

    /**
     * Core liquid-glass 3D optical shader:
     * - Smooth dome heightfield from icon alpha mask + radial sphere
     * - Internal luminance micro-bevel (brings out rings like Chrome's inner white ring & blue orb)
     * - Jewel saturation boost + gentle translucent crystal opacity
     * - Thick curved rim glass darkening + bright Fresnel edge highlight
     * - Opposite-side colored caustic refraction glow (like yellow/green glow in photo)
     */
    private static void applyLiquidGlassShader(int[] pixels, int w, int h,
                                               int transparencyPct, int glossPct) {
        int total = w * h;
        float[] alpha = new float[total];
        float[] lum = new float[total];
        for (int i = 0; i < total; i++) {
            int col = pixels[i];
            float a = ((col >>> 24) & 0xFF) / 255f;
            alpha[i] = a;
            if (a > 0.01f) {
                float r = ((col >>> 16) & 0xFF) / 255f;
                float g = ((col >>> 8) & 0xFF) / 255f;
                float b = (col & 0xFF) / 255f;
                lum[i] = (0.299f * r + 0.587f * g + 0.114f * b) * a;
            }
        }

        // Fast multi-pass separable box blur builds a remarkably smooth glass dome heightfield
        float[] hWide = alpha.clone();
        float[] tmp = new float[total];
        int r1 = Math.max(3, Math.round(w * 0.055f));
        int r2 = Math.max(2, Math.round(w * 0.025f));
        boxBlur(hWide, tmp, w, h, r1);
        boxBlur(hWide, tmp, w, h, r1);

        float[] hBevel = alpha.clone();
        boxBlur(hBevel, tmp, w, h, r2);

        float[] lumBlur = lum.clone();
        boxBlur(lumBlur, tmp, w, h, Math.max(1, r2 / 2));

        // Key light direction (upper-left studio softbox)
        float lx = -0.52f, ly = -0.66f, lz = 0.54f;
        float lLen = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx /= lLen; ly /= lLen; lz /= lLen;

        // Halfway vector for Blinn-Phong specular (view = (0, 0, 1))
        float hx = lx, hy = ly, hz = lz + 1f;
        float hLen = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
        hx /= hLen; hy /= hLen; hz /= hLen;

        float gloss = Math.max(0.25f, Math.min(1.0f, glossPct / 100f));
        float transKeep = 1f - Math.max(0f, Math.min(0.45f, transparencyPct / 100f));
        float cx = (w - 1) * 0.5f;
        float cy = (h - 1) * 0.5f;
        float invMaxR = 1f / (Math.min(w, h) * 0.48f);

        for (int y = 0; y < h; y++) {
            int yUp = Math.max(0, y - 1);
            int yDn = Math.min(h - 1, y + 1);
            float nySphere = (y - cy) * invMaxR;
            for (int x = 0; x < w; x++) {
                int idx = y * w + x;
                float a = alpha[idx];
                if (a < 0.01f) continue;

                int xLt = Math.max(0, x - 1);
                int xRt = Math.min(w - 1, x + 1);

                // Combine wide glass dome + sharp edge bevel
                float domeL = hWide[y * w + xLt] * 0.65f + hBevel[y * w + xLt] * 0.35f;
                float domeR = hWide[y * w + xRt] * 0.65f + hBevel[y * w + xRt] * 0.35f;
                float domeU = hWide[yUp * w + x] * 0.65f + hBevel[yUp * w + x] * 0.35f;
                float domeD = hWide[yDn * w + x] * 0.65f + hBevel[yDn * w + x] * 0.35f;

                float nxSphere = (x - cx) * invMaxR;
                float gx = (domeL - domeR) * 14f + nxSphere * 0.48f;
                float gy = (domeU - domeD) * 14f + nySphere * 0.48f;

                // Subtle internal contrast micro-bevel (makes inner rings & icons pop in 3D!)
                float lgx = (lumBlur[y * w + xLt] - lumBlur[y * w + xRt]) * 2.2f;
                float lgy = (lumBlur[yUp * w + x] - lumBlur[yDn * w + x]) * 2.2f;
                gx += lgx;
                gy += lgy;

                float gz = 1.0f;
                float invN = 1f / (float) Math.sqrt(gx * gx + gy * gy + gz * gz);
                float nx = gx * invN;
                float ny = gy * invN;
                float nz = gz * invN;

                // Extract RGB and give rich jewel/jelly saturation boost
                int col = pixels[idx];
                float r = ((col >>> 16) & 0xFF) / 255f;
                float g = ((col >>> 8) & 0xFF) / 255f;
                float b = (col & 0xFF) / 255f;

                float avg = (r + g + b) * 0.3333f;
                float satBoost = 1.24f;
                r = clamp01(avg + (r - avg) * satBoost);
                g = clamp01(avg + (g - avg) * satBoost);
                b = clamp01(avg + (b - avg) * satBoost);

                // Diffuse dome curvature shading
                float ndotl = Math.max(0f, nx * lx + ny * ly + nz * lz);
                float domeLight = 0.80f + ndotl * 0.34f;

                // Thick curved glass inner rim darkening
                float edgeHeight = hBevel[idx];
                float rimDepth = clamp01((edgeHeight - 0.10f) / 0.60f);
                float thicknessShadow = 0.72f + 0.28f * rimDepth;

                // Apply curvature + thickness shading
                r *= domeLight * thicknessShadow;
                g *= domeLight * thicknessShadow;
                b *= domeLight * thicknessShadow;

                // Opposite-side internal caustic glow (bottom-right vibrant light through colored glass!)
                float causticDir = clamp01((nxSphere * 0.62f + nySphere * 0.78f + 0.15f) * 0.9f);
                float causticRim = clamp01(1f - Math.abs(edgeHeight - 0.70f) * 3.1f);
                float caustic = causticDir * causticRim * 0.42f * gloss;
                r += (r * 0.85f + 0.22f) * caustic;
                g += (g * 0.85f + 0.20f) * caustic;
                b += (b * 0.85f + 0.20f) * caustic;

                // Broad glass sheen + crisp Blinn-Phong specular highlight
                float ndoth = Math.max(0f, nx * hx + ny * hy + nz * hz);
                float specBroad = (float) Math.pow(ndoth, 10.0) * 0.24f * gloss;
                float specSharp = (float) Math.pow(ndoth, 48.0) * 0.68f * gloss;

                // Outer crisp Fresnel icy-white rim reflection
                float fresnel = (float) Math.pow(clamp01(1f - nz), 2.75) * 0.56f * gloss;
                // Secondary bright rim edge along outer boundary
                float outerEdge = clamp01(1f - Math.abs(edgeHeight - 0.52f) * 4.2f) * 0.20f * gloss;

                float whiteAdd = specBroad + specSharp + fresnel * 0.72f + outerEdge;
                // Slight cool crystal tint on Fresnel rim
                r = clamp01(r + whiteAdd * 0.96f);
                g = clamp01(g + whiteAdd * 0.99f);
                b = clamp01(b + whiteAdd * 1.05f + fresnel * 0.08f);

                // Keep highlights and thick rims more opaque, core softly translucent like real liquid glass
                float localOpaqueBoost = clamp01(whiteAdd * 1.15f + (1f - rimDepth) * 0.28f);
                float outAlpha = a * clamp01(transKeep + (1f - transKeep) * localOpaqueBoost);
                int ia = Math.round(outAlpha * 255f);
                int ir = Math.round(r * 255f);
                int ig = Math.round(g * 255f);
                int ib = Math.round(b * 255f);
                pixels[idx] = (ia << 24) | (ir << 16) | (ig << 8) | ib;
            }
        }
    }

    /** Draws silky, feathered curved studio softbox reflections echoing the reference photo. */
    private static void drawSpecularArcs(Canvas canvas, int size, float gloss) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // 1. Broad upper-left curved dome softbox sheen (soft feathered crescent, no hard caps)
        canvas.save();
        canvas.rotate(-36f, size * 0.5f, size * 0.5f);
        RectF softbox = new RectF(size * 0.14f, size * 0.055f, size * 0.86f, size * 0.43f);
        p.setShader(new RadialGradient(
                size * 0.50f, size * 0.11f, size * 0.36f,
                new int[]{
                        argb(0.56f * gloss, 255, 255, 255),
                        argb(0.24f * gloss, 238, 250, 255),
                        0x00FFFFFF
                },
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawOval(softbox, p);

        // 2. Crisp narrower window-pane specular highlight nested inside upper-left curve
        RectF crispBand = new RectF(size * 0.24f, size * 0.085f, size * 0.76f, size * 0.24f);
        p.setShader(new LinearGradient(
                size * 0.24f, size * 0.085f,
                size * 0.76f, size * 0.24f,
                new int[]{
                        0x00FFFFFF,
                        argb(0.68f * gloss, 255, 255, 255),
                        argb(0.18f * gloss, 240, 250, 255),
                        0x00FFFFFF
                },
                new float[]{0f, 0.34f, 0.68f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawOval(crispBand, p);
        canvas.restore();

        // 3. Delicate tapered curved rim arc along upper-left edge
        Path rimArc = new Path();
        RectF outer = new RectF(size * 0.08f, size * 0.08f, size * 0.92f, size * 0.92f);
        RectF inner = new RectF(size * 0.145f, size * 0.145f, size * 0.855f, size * 0.855f);
        rimArc.arcTo(outer, 194f, 92f, true);
        rimArc.arcTo(inner, 286f, -92f, false);
        rimArc.close();
        p.setShader(new LinearGradient(
                size * 0.12f, size * 0.14f,
                size * 0.56f, size * 0.46f,
                new int[]{
                        argb(0.08f * gloss, 255, 255, 255),
                        argb(0.52f * gloss, 255, 255, 255),
                        argb(0.05f * gloss, 255, 255, 255)
                },
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawPath(rimArc, p);

        // 4. Secondary lower-right caustic bounce crescent
        canvas.save();
        canvas.rotate(142f, size * 0.5f, size * 0.5f);
        RectF bounce = new RectF(size * 0.19f, size * 0.075f, size * 0.81f, size * 0.28f);
        p.setShader(new RadialGradient(
                size * 0.50f, size * 0.12f, size * 0.30f,
                new int[]{
                        argb(0.36f * gloss, 255, 255, 255),
                        argb(0.12f * gloss, 225, 248, 255),
                        0x00FFFFFF
                },
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawOval(bounce, p);
        canvas.restore();
    }

    /**
     * Procedurally renders realistic 3D water droplets & micro-condensation dew beads
     * directly on opaque interior pixels of the glass icon (deterministic per app!).
     */
    private static void drawWaterDroplets(Canvas canvas, int[] pixels, int size, int seed,
                                          int style, float gloss, float densityMult) {
        Random rng = new Random(seed * 2654435761L ^ 0x5DEECE66DL);
        int majorCount, microCount;
        switch (style) {
            case LauncherPrefs.DROPLETS_SUBTLE:
                majorCount = 3;
                microCount = 12;
                break;
            case LauncherPrefs.DROPLETS_HEAVY_RAIN:
                majorCount = 9;
                microCount = 46;
                break;
            case LauncherPrefs.DROPLETS_EXACT_PHOTO:
            default:
                majorCount = 6;
                microCount = 30;
                break;
        }

        majorCount = Math.max(1, Math.round(majorCount * densityMult));
        microCount = Math.max(4, Math.round(microCount * densityMult));

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // Large & medium refractive water droplets (with shadow + magnified lens + caustic + pinpoint glint!)
        int placed = 0;
        for (int attempt = 0; attempt < majorCount * 12 && placed < majorCount; attempt++) {
            float fx = 0.14f + rng.nextFloat() * 0.72f;
            float fy = 0.14f + rng.nextFloat() * 0.72f;
            int px = Math.round(fx * (size - 1));
            int py = Math.round(fy * (size - 1));
            int col = pixels[py * size + px];
            if (((col >>> 24) & 0xFF) < 195) continue;

            float r = size * (0.024f + rng.nextFloat() * 0.036f);
            float stretch = 0.88f + rng.nextFloat() * 0.28f;
            float angle = -35f + rng.nextFloat() * 70f;
            drawSingleDroplet(canvas, p, fx * size, fy * size, r, stretch, angle, col, gloss, true);
            placed++;
        }

        // One hero glossy elongated dew bead near the bottom-right curve (echoing the reference Chrome photo!)
        if (style != LauncherPrefs.DROPLETS_SUBTLE) {
            for (int attempt = 0; attempt < 20; attempt++) {
                float fx = 0.60f + rng.nextFloat() * 0.22f;
                float fy = 0.64f + rng.nextFloat() * 0.20f;
                int px = Math.min(size - 1, Math.round(fx * (size - 1)));
                int py = Math.min(size - 1, Math.round(fy * (size - 1)));
                int col = pixels[py * size + px];
                if (((col >>> 24) & 0xFF) > 190) {
                    drawSingleDroplet(canvas, p, fx * size, fy * size,
                            size * 0.044f, 1.32f, 38f, col, gloss, true);
                    break;
                }
            }
        }

        // Tiny micro-condensation mist beads across the wet curved surface
        int microPlaced = 0;
        for (int attempt = 0; attempt < microCount * 8 && microPlaced < microCount; attempt++) {
            float fx = 0.11f + rng.nextFloat() * 0.78f;
            float fy = 0.11f + rng.nextFloat() * 0.78f;
            int px = Math.round(fx * (size - 1));
            int py = Math.round(fy * (size - 1));
            int col = pixels[py * size + px];
            if (((col >>> 24) & 0xFF) < 175) continue;

            float r = size * (0.008f + rng.nextFloat() * 0.013f);
            drawSingleDroplet(canvas, p, fx * size, fy * size, r, 1f, 0f, col, gloss, false);
            microPlaced++;
        }
    }

    private static void drawSingleDroplet(Canvas canvas, Paint p, float cx, float cy,
                                          float r, float stretch, float angle,
                                          int baseColor, float gloss, boolean detailed) {
        int br = (baseColor >>> 16) & 0xFF;
        int bg = (baseColor >>> 8) & 0xFF;
        int bb = baseColor & 0xFF;

        canvas.save();
        canvas.translate(cx, cy);
        if (angle != 0f) canvas.rotate(angle);
        canvas.scale(1f, stretch);

        // 1. Soft refractive shadow cast underneath bottom-right of droplet
        float shOff = r * 0.24f;
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(shOff, shOff, r * 1.18f,
                new int[]{argb(detailed ? 0.44f : 0.30f, 0, 0, 0), 0x00000000},
                new float[]{0.35f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(shOff, shOff, r * 1.18f, p);

        // 2. Refractive droplet body (dark top meniscus + glowing bright caustic bottom!)
        int lightR = Math.min(255, Math.round(br * 1.28f + 55));
        int lightG = Math.min(255, Math.round(bg * 1.28f + 55));
        int lightB = Math.min(255, Math.round(bb * 1.28f + 55));
        int darkR = Math.round(br * 0.42f);
        int darkG = Math.round(bg * 0.42f);
        int darkB = Math.round(bb * 0.42f);

        p.setShader(new LinearGradient(-r * 0.7f, -r * 0.8f, r * 0.7f, r * 0.8f,
                new int[]{
                        argb(detailed ? 0.45f : 0.34f, darkR, darkG, darkB),
                        argb(0.08f, br, bg, bb),
                        argb(detailed ? 0.62f : 0.44f, lightR, lightG, lightB)
                },
                new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(0, 0, r, p);

        if (detailed) {
            // 3. Crisp translucent rim ring separating water drop from curved glass
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(0.75f, r * 0.13f));
            p.setColor(argb(0.32f, 0, 0, 0));
            canvas.drawCircle(0, 0, r * 0.94f, p);

            // 4. Internal bottom glowing caustic arc
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(0.75f, r * 0.22f));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(argb(0.55f * gloss, 255, 255, 255));
            RectF inner = new RectF(-r * 0.74f, -r * 0.74f, r * 0.74f, r * 0.74f);
            canvas.drawArc(inner, 28f, 92f, false, p);
        }

        // 5. Razor-sharp upper-left specular pinpoint glint
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(argb(Math.min(1f, 0.92f * gloss), 255, 255, 255));
        float gx = -r * 0.34f, gy = -r * 0.34f;
        canvas.drawCircle(gx, gy, Math.max(0.8f, r * (detailed ? 0.24f : 0.30f)), p);

        if (detailed) {
            // Tiny secondary glint opposite
            p.setColor(argb(0.55f * gloss, 255, 255, 255));
            canvas.drawCircle(r * 0.26f, r * 0.30f, Math.max(0.6f, r * 0.12f), p);
        }

        canvas.restore();
    }

    /** Fast separable box blur on a float array (O(W*H) independent of radius!). */
    private static void boxBlur(float[] data, float[] tmp, int w, int h, int radius) {
        if (radius <= 0) return;
        float inv = 1f / (radius * 2 + 1);
        // Horizontal pass
        for (int y = 0; y < h; y++) {
            int row = y * w;
            float sum = 0f;
            for (int x = -radius; x <= radius; x++) {
                int cx = Math.max(0, Math.min(w - 1, x));
                sum += data[row + cx];
            }
            for (int x = 0; x < w; x++) {
                tmp[row + x] = sum * inv;
                int remove = Math.max(0, x - radius);
                int add = Math.min(w - 1, x + radius + 1);
                sum += data[row + add] - data[row + remove];
            }
        }
        // Vertical pass
        for (int x = 0; x < w; x++) {
            float sum = 0f;
            for (int y = -radius; y <= radius; y++) {
                int cy = Math.max(0, Math.min(h - 1, y));
                sum += tmp[cy * w + x];
            }
            for (int y = 0; y < h; y++) {
                data[y * w + x] = sum * inv;
                int remove = Math.max(0, y - radius);
                int add = Math.min(h - 1, y + radius + 1);
                sum += tmp[add * w + x] - tmp[remove * w + x];
            }
        }
    }

    private static int argb(float a, int r, int g, int b) {
        int ia = Math.max(0, Math.min(255, Math.round(a * 255f)));
        return (ia << 24) | (r << 16) | (g << 8) | b;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }
}

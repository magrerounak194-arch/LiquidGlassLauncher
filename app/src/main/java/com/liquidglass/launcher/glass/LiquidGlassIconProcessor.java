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
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;

import com.liquidglass.launcher.core.LauncherPrefs;

import java.util.Random;

/**
 * v2 Bulletproof Borderless Liquid Glass Icon Engine:
 * - Eliminates white/off-white/light-gray backgrounds from ALL system & installed apps
 *   (including AdaptiveIconDrawable white gradients AND white circles/squircles inside
 *   transparent borders!).
 * - Preserves inner whites (e.g. Chrome inner ring, WhatsApp phone, YouTube play triangle).
 * - Supports 7 distinct liquid-glass icon themes + photorealistic water droplets.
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
        return render(drawable, outputSize, seed, shapeMode, stripFlatBg, dropletStyle,
                transparencyPct, glossPct, densityMultiplier, LauncherPrefs.THEME_CRYSTAL_CLEAR);
    }

    public static Bitmap render(Drawable drawable,
                                int outputSize,
                                int seed,
                                int shapeMode,
                                boolean stripFlatBg,
                                int dropletStyle,
                                int transparencyPct,
                                int glossPct,
                                float densityMultiplier,
                                int themeMode) {
        if (drawable == null || outputSize <= 0) return null;

        if (themeMode == LauncherPrefs.THEME_CHROME_3D_COIN) {
            return ExtraIconThemes.renderChrome3DCoin(drawable, outputSize, seed, stripFlatBg);
        }
        if (themeMode == LauncherPrefs.THEME_MARBLE_CHROME_MEDALLION) {
            return ExtraIconThemes.renderMarbleChromeMedallion(drawable, outputSize, seed, stripFlatBg);
        }

        try {
            // 1. Extract source icon (aggressively drops white/neutral adaptive bg layer!)
            Bitmap src = extractIconBitmap(drawable, outputSize, shapeMode, stripFlatBg);
            if (src == null) return null;

            int w = src.getWidth();
            int h = src.getHeight();
            int total = w * h;
            int[] pixels = new int[total];
            src.getPixels(pixels, 0, w, 0, 0, w, h);

            // 2. Strip baked-in white circles / squircles / solid light plates even inside transparent margins
            if (stripFlatBg) {
                int[] backup = pixels.clone();
                boolean stripped = stripOuterWhiteAndNeutralPlate(pixels, w, h);
                if (stripped && countSolidPixels(pixels) < total * 0.045f) {
                    // Safety restore if stripping wiped an all-white glyph
                    System.arraycopy(backup, 0, pixels, 0, total);
                }
            }

            if (shapeMode == LauncherPrefs.SHAPE_LIQUID_SPHERE) {
                applySphereMask(pixels, w, h);
            } else if (shapeMode == LauncherPrefs.SHAPE_NATURAL_CRYSTAL) {
                trimHardSquareCorners(pixels, w, h, 0.24f);
            }

            // Tighten & center the pure floating icon glyph with crisp safe margin
            Bitmap clean = tightenAndCenter(pixels, w, h, outputSize, 0.055f);
            src.recycle();
            if (clean == null) return null;

            // 3. Apply 3D liquid-glass optical dome shader + selected icon theme
            clean.getPixels(pixels, 0, outputSize, 0, 0, outputSize, outputSize);
            applyLiquidGlassShader(pixels, outputSize, outputSize, transparencyPct, glossPct, themeMode);

            Bitmap glassBmp = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888);
            glassBmp.setPixels(pixels, 0, outputSize, 0, 0, outputSize, outputSize);
            clean.recycle();

            // 4. Composite silky curved softbox specular reflections & 3D water droplets
            Bitmap maskAlpha = glassBmp.extractAlpha();
            Canvas canvas = new Canvas(glassBmp);

            Paint layerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            int save = canvas.saveLayer(0, 0, outputSize, outputSize, layerPaint);

            float glossFactor = Math.max(0.22f, Math.min(1.0f, glossPct / 100f));
            if (themeMode == LauncherPrefs.THEME_OBSIDIAN_DARK) {
                glossFactor = Math.max(0.82f, glossFactor);
            } else if (themeMode == LauncherPrefs.THEME_PURE_TRANSPARENT) {
                glossFactor = Math.max(0.90f, glossFactor);
            }
            drawSpecularArcs(canvas, outputSize, glossFactor, themeMode);

            if (dropletStyle != LauncherPrefs.DROPLETS_OFF) {
                drawWaterDroplets(canvas, pixels, outputSize, seed, dropletStyle, glossFactor, densityMultiplier, themeMode);
            }

            // Clip strictly inside the icon's exact borderless alpha silhouette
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

            // Draw adaptive layers safely with slight bleed margin so foreground glyphs are never clipped
            int fgInset = Math.round(-size * 0.16f);
            int bgInset = Math.round(-size * 0.22f);

            // CRITICAL FIX: For white / off-white / light-gray adaptive backgrounds,
            // drop the background layer COMPLETELY regardless of whether foreground is colorful or dark!
            if (stripFlatBg && fg != null && isDrawableLightOrWhitePlate(bg)) {
                fg.setBounds(fgInset, fgInset, size - fgInset, size - fgInset);
                fg.draw(canvas);
                if (countOpaquePixels(bmp) > size * size * 0.025f) {
                    return bmp;
                }
                bmp.eraseColor(Color.TRANSPARENT);
            }

            // Vibrant colored background (e.g. WhatsApp green, YouTube red, Spotify green)
            if (bg != null) {
                bg.setBounds(bgInset, bgInset, size - bgInset, size - bgInset);
                bg.draw(canvas);
            }
            if (fg != null) {
                fg.setBounds(fgInset, fgInset, size - fgInset, size - fgInset);
                fg.draw(canvas);
            }

            // If user explicitly chose Liquid Sphere, keep exact sphere; otherwise soft-round square plates
            if (shapeMode != LauncherPrefs.SHAPE_LIQUID_SPHERE) {
                int[] px = new int[size * size];
                bmp.getPixels(px, 0, size, 0, 0, size, size);
                trimHardSquareCorners(px, size, size, shapeMode == LauncherPrefs.SHAPE_PURE_SILHOUETTE ? 0.50f : 0.30f);
                bmp.setPixels(px, 0, size, 0, 0, size, size);
            }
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

        int pad = Math.round(size * 0.05f);
        drawable.setBounds(pad, pad, size - pad, size - pad);
        drawable.draw(canvas);
        return bmp;
    }

    private static RectF fitRect(int bw, int bh, int size) {
        if (bw <= 0 || bh <= 0) return new RectF(0, 0, size, size);
        float maxSide = size * 0.92f;
        float scale = Math.min(maxSide / bw, maxSide / bh);
        float dw = bw * scale;
        float dh = bh * scale;
        float left = (size - dw) * 0.5f;
        float top = (size - dh) * 0.5f;
        return new RectF(left, top, left + dw, top + dh);
    }

    /**
     * Detects white, off-white, very light gray, or light neutral gradient adaptive backgrounds.
     * Catches OEM plates (#FFFFFF, #F5F6F8, #EBEBEB, subtle light gradients) that v1 missed!
     */
    private static boolean isDrawableLightOrWhitePlate(Drawable d) {
        if (d == null) return true;
        try {
            int s = 24;
            Bitmap tmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(tmp);
            d.setBounds(0, 0, s, s);
            d.draw(c);

            int lightNeutralCount = 0;
            int total = 0;
            float sumLum = 0f;
            float sumSat = 0f;
            float[] hsv = new float[3];

            for (int y = 2; y < s - 2; y += 2) {
                for (int x = 2; x < s - 2; x += 2) {
                    int col = tmp.getPixel(x, y);
                    int a = Color.alpha(col);
                    total++;
                    if (a < 25) {
                        lightNeutralCount++;
                        sumLum += 1f;
                        continue;
                    }
                    Color.colorToHSV(col, hsv);
                    sumLum += hsv[2];
                    sumSat += hsv[1];
                    // Pure white, off-white, light gray, subtle pastel-white
                    if (hsv[1] <= 0.19f && hsv[2] >= 0.72f) {
                        lightNeutralCount++;
                    }
                }
            }
            tmp.recycle();
            if (total == 0) return true;
            float avgLum = sumLum / total;
            float avgSat = sumSat / total;
            return (lightNeutralCount >= total * 0.74f) || (avgLum >= 0.80f && avgSat <= 0.20f);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Multi-stage outer white/off-white/light-gray plate stripper:
     * Walks from ALL 4 image borders THROUGH transparent pixels straight into any
     * white circle / squircle / rounded-square outer plate, deleting the white plate
     * cleanly while strictly preserving interior whites (like Chrome's inner white ring
     * or WhatsApp's white handset!).
     */
    private static boolean stripOuterWhiteAndNeutralPlate(int[] pixels, int w, int h) {
        int total = w * h;
        boolean[] visited = new boolean[total];
        int[] queue = new int[total];
        int head = 0, tail = 0;

        // Seed from all 4 outer image borders (transparent OR light neutral!)
        for (int x = 0; x < w; x++) {
            int t = x;
            int b = (h - 1) * w + x;
            if (!visited[t] && isOuterBgPixel(pixels[t], 196, 36)) {
                visited[t] = true; queue[tail++] = t;
            }
            if (!visited[b] && isOuterBgPixel(pixels[b], 196, 36)) {
                visited[b] = true; queue[tail++] = b;
            }
        }
        for (int y = 0; y < h; y++) {
            int l = y * w;
            int r = y * w + (w - 1);
            if (!visited[l] && isOuterBgPixel(pixels[l], 196, 36)) {
                visited[l] = true; queue[tail++] = l;
            }
            if (!visited[r] && isOuterBgPixel(pixels[r], 196, 36)) {
                visited[r] = true; queue[tail++] = r;
            }
        }

        // Also seed near-border corners (handles slightly inset rounded-square OEM plates)
        int inset = Math.max(2, w / 20);
        int[] extraSeeds = {
                inset * w + inset,
                inset * w + (w - 1 - inset),
                (h - 1 - inset) * w + inset,
                (h - 1 - inset) * w + (w - 1 - inset),
                inset * w + w / 2,
                (h - 1 - inset) * w + w / 2,
                (h / 2) * w + inset,
                (h / 2) * w + (w - 1 - inset)
        };
        for (int s : extraSeeds) {
            if (s >= 0 && s < total && !visited[s] && isOuterBgPixel(pixels[s], 204, 30)) {
                visited[s] = true;
                queue[tail++] = s;
            }
        }

        int removedOpaque = 0;
        while (head < tail) {
            int idx = queue[head++];
            if (((pixels[idx] >>> 24) & 0xFF) >= 30) {
                removedOpaque++;
            }
            int x = idx % w;
            int y = idx / w;
            if (x > 0) {
                int n = idx - 1;
                if (!visited[n] && isOuterBgPixel(pixels[n], 206, 32)) {
                    visited[n] = true; queue[tail++] = n;
                }
            }
            if (x < w - 1) {
                int n = idx + 1;
                if (!visited[n] && isOuterBgPixel(pixels[n], 206, 32)) {
                    visited[n] = true; queue[tail++] = n;
                }
            }
            if (y > 0) {
                int n = idx - w;
                if (!visited[n] && isOuterBgPixel(pixels[n], 206, 32)) {
                    visited[n] = true; queue[tail++] = n;
                }
            }
            if (y < h - 1) {
                int n = idx + w;
                if (!visited[n] && isOuterBgPixel(pixels[n], 206, 32)) {
                    visited[n] = true; queue[tail++] = n;
                }
            }
        }

        if (removedOpaque < total * 0.015f) {
            return false;
        }

        // Clear all flood-filled background pixels
        for (int i = 0; i < total; i++) {
            if (visited[i]) {
                pixels[i] = 0x00000000;
            }
        }

        // 2-pass anti-aliased white halo & soft shadow fringe cleanup along stripped edges
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 1; y < h - 1; y++) {
                for (int x = 1; x < w - 1; x++) {
                    int idx = y * w + x;
                    int a = (pixels[idx] >>> 24) & 0xFF;
                    if (a == 0) continue;
                    boolean touchesVoid =
                            ((pixels[idx - 1] >>> 24) & 0xFF) == 0 ||
                            ((pixels[idx + 1] >>> 24) & 0xFF) == 0 ||
                            ((pixels[idx - w] >>> 24) & 0xFF) == 0 ||
                            ((pixels[idx + w] >>> 24) & 0xFF) == 0;
                    if (!touchesVoid) continue;

                    int r = (pixels[idx] >>> 16) & 0xFF;
                    int g = (pixels[idx] >>> 8) & 0xFF;
                    int b = pixels[idx] & 0xFF;
                    int maxC = Math.max(r, Math.max(g, b));
                    int minC = Math.min(r, Math.min(g, b));
                    int sat = maxC - minC;
                    int lum = (r + g + b) / 3;

                    // Remove very white neutral halo pixels cleanly
                    if (lum >= 218 && sat <= 34) {
                        pixels[idx] = 0x00000000;
                    } else if (lum >= 182 && sat <= 28) {
                        float fade = clamp01((222f - lum) / 40f);
                        int newA = Math.round(a * fade);
                        pixels[idx] = (newA << 24) | (r << 16) | (g << 8) | b;
                    }
                }
            }
        }
        return true;
    }

    private static boolean isOuterBgPixel(int col, int minLum, int maxSpread) {
        int a = (col >>> 24) & 0xFF;
        // Walk RIGHT THROUGH transparent pixels so white circles/squircles inside transparent margins get caught!
        if (a < 32) return true;
        int r = (col >>> 16) & 0xFF;
        int g = (col >>> 8) & 0xFF;
        int b = col & 0xFF;
        int maxC = Math.max(r, Math.max(g, b));
        int minC = Math.min(r, Math.min(g, b));
        int spread = maxC - minC;
        int lum = (r * 3 + g * 6 + b) / 10;
        // Matches pure white, off-white, very light gray, and faint OEM drop shadows around white plates
        return lum >= minLum && spread <= maxSpread;
    }

    private static int countSolidPixels(int[] pixels) {
        int c = 0;
        for (int p : pixels) {
            if (((p >>> 24) & 0xFF) > 90) c++;
        }
        return c;
    }

    private static int countOpaquePixels(Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int count = 0;
        for (int y = 0; y < h; y += 4) {
            for (int x = 0; x < w; x += 4) {
                if (Color.alpha(bmp.getPixel(x, y)) > 90) count++;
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

    private static Bitmap tightenAndCenter(int[] pixels, int w, int h, int outputSize, float padFraction) {
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (((pixels[y * w + x] >>> 24) & 0xFF) > 20) {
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
                new Rect(minX, minY, maxX + 1, maxY + 1),
                new RectF(left, top, left + dw, top + dh),
                p);
        tmp.recycle();
        return out;
    }

    /**
     * Core 3D Liquid Glass Optical Shader with 7 distinct themes!
     */
    private static void applyLiquidGlassShader(int[] pixels, int w, int h,
                                               int transparencyPct, int glossPct, int theme) {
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

        // Key light (upper-left studio softbox)
        float lx = -0.52f, ly = -0.66f, lz = 0.54f;
        float lLen = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx /= lLen; ly /= lLen; lz /= lLen;

        float hx = lx, hy = ly, hz = lz + 1f;
        float hLen = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
        hx /= hLen; hy /= hLen; hz /= hLen;

        float gloss = Math.max(0.25f, Math.min(1.0f, glossPct / 100f));
        float baseTrans = transparencyPct / 100f;
        if (theme == LauncherPrefs.THEME_PURE_TRANSPARENT) {
            baseTrans = Math.max(0.46f, baseTrans);
        }
        float transKeep = 1f - Math.max(0f, Math.min(0.62f, baseTrans));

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

                float domeL = hWide[y * w + xLt] * 0.65f + hBevel[y * w + xLt] * 0.35f;
                float domeR = hWide[y * w + xRt] * 0.65f + hBevel[y * w + xRt] * 0.35f;
                float domeU = hWide[yUp * w + x] * 0.65f + hBevel[yUp * w + x] * 0.35f;
                float domeD = hWide[yDn * w + x] * 0.65f + hBevel[yDn * w + x] * 0.35f;

                float nxSphere = (x - cx) * invMaxR;
                float gx = (domeL - domeR) * 14f + nxSphere * 0.48f;
                float gy = (domeU - domeD) * 14f + nySphere * 0.48f;

                // Internal luminance micro-bevel
                gx += (lumBlur[y * w + xLt] - lumBlur[y * w + xRt]) * 2.2f;
                gy += (lumBlur[yUp * w + x] - lumBlur[yDn * w + x]) * 2.2f;

                float gz = 1.0f;
                float invN = 1f / (float) Math.sqrt(gx * gx + gy * gy + gz * gz);
                float nx = gx * invN;
                float ny = gy * invN;
                float nz = gz * invN;

                int col = pixels[idx];
                float r = ((col >>> 16) & 0xFF) / 255f;
                float g = ((col >>> 8) & 0xFF) / 255f;
                float b = (col & 0xFF) / 255f;

                float avg = (r + g + b) * 0.3333f;

                // Apply Icon Theme Color Grading
                float fresnelR = 0.96f, fresnelG = 0.99f, fresnelB = 1.05f;
                switch (theme) {
                    case LauncherPrefs.THEME_AQUA_FROST:
                        r = clamp01(avg * 0.55f + r * 0.45f) * 0.72f + 0.14f;
                        g = clamp01(avg * 0.42f + g * 0.58f) * 0.88f + 0.14f;
                        b = clamp01(avg * 0.32f + b * 0.68f) * 0.92f + 0.24f;
                        fresnelR = 0.82f; fresnelG = 1.05f; fresnelB = 1.15f;
                        break;

                    case LauncherPrefs.THEME_OBSIDIAN_DARK:
                        r = clamp01(avg * 0.45f + r * 0.35f) * 0.34f + 0.03f;
                        g = clamp01(avg * 0.45f + g * 0.35f) * 0.38f + 0.04f;
                        b = clamp01(avg * 0.45f + b * 0.42f) * 0.46f + 0.07f;
                        fresnelR = 0.80f; fresnelG = 0.95f; fresnelB = 1.20f;
                        break;

                    case LauncherPrefs.THEME_NEON_PRISM: {
                        float sat = 1.48f;
                        r = clamp01(avg + (r - avg) * sat);
                        g = clamp01(avg + (g - avg) * sat);
                        b = clamp01(avg + (b - avg) * sat);
                        // Iridescent cyan <-> magenta rim dispersion based on position!
                        float irid = clamp01((nxSphere + nySphere) * 0.5f + 0.5f);
                        fresnelR = 0.35f + irid * 1.15f;
                        fresnelG = 1.05f - irid * 0.58f;
                        fresnelB = 1.22f;
                        break;
                    }

                    case LauncherPrefs.THEME_ROSE_GOLD:
                        r = clamp01(avg * 0.48f + r * 0.52f) * 1.02f + 0.18f;
                        g = clamp01(avg * 0.52f + g * 0.48f) * 0.76f + 0.08f;
                        b = clamp01(avg * 0.56f + b * 0.44f) * 0.68f + 0.07f;
                        fresnelR = 1.18f; fresnelG = 0.92f; fresnelB = 0.86f;
                        break;

                    case LauncherPrefs.THEME_EMERALD_DEW:
                        r = clamp01(avg * 0.55f + r * 0.45f) * 0.56f + 0.05f;
                        g = clamp01(avg * 0.35f + g * 0.65f) * 1.02f + 0.16f;
                        b = clamp01(avg * 0.48f + b * 0.52f) * 0.78f + 0.10f;
                        fresnelR = 0.72f; fresnelG = 1.18f; fresnelB = 0.96f;
                        break;

                    case LauncherPrefs.THEME_PURE_TRANSPARENT:
                        r = clamp01(avg * 0.50f + r * 0.50f) * 0.78f + 0.24f;
                        g = clamp01(avg * 0.50f + g * 0.50f) * 0.84f + 0.28f;
                        b = clamp01(avg * 0.45f + b * 0.55f) * 0.90f + 0.34f;
                        fresnelR = 1.05f; fresnelG = 1.08f; fresnelB = 1.18f;
                        break;

                    case LauncherPrefs.THEME_CRYSTAL_CLEAR:
                    default:
                        float satBoost = 1.24f;
                        r = clamp01(avg + (r - avg) * satBoost);
                        g = clamp01(avg + (g - avg) * satBoost);
                        b = clamp01(avg + (b - avg) * satBoost);
                        break;
                }

                float ndotl = Math.max(0f, nx * lx + ny * ly + nz * lz);
                float domeLight = 0.80f + ndotl * 0.34f;
                float edgeHeight = hBevel[idx];
                float rimDepth = clamp01((edgeHeight - 0.10f) / 0.60f);
                float thicknessShadow = 0.72f + 0.28f * rimDepth;

                r *= domeLight * thicknessShadow;
                g *= domeLight * thicknessShadow;
                b *= domeLight * thicknessShadow;

                // Opposite-side internal caustic glow
                float causticDir = clamp01((nxSphere * 0.62f + nySphere * 0.78f + 0.15f) * 0.9f);
                float causticRim = clamp01(1f - Math.abs(edgeHeight - 0.70f) * 3.1f);
                float caustic = causticDir * causticRim * 0.42f * gloss;
                r += (r * 0.85f + 0.22f * fresnelR) * caustic;
                g += (g * 0.85f + 0.20f * fresnelG) * caustic;
                b += (b * 0.85f + 0.20f * fresnelB) * caustic;

                // Specular highlight & Fresnel rim
                float ndoth = Math.max(0f, nx * hx + ny * hy + nz * hz);
                float specBroad = (float) Math.pow(ndoth, 10.0) * 0.24f * gloss;
                float specSharp = (float) Math.pow(ndoth, 48.0) * 0.72f * gloss;
                float fresnel = (float) Math.pow(clamp01(1f - nz), 2.65) * 0.62f * gloss;
                float outerEdge = clamp01(1f - Math.abs(edgeHeight - 0.52f) * 4.2f) * 0.24f * gloss;

                if (theme == LauncherPrefs.THEME_NEON_PRISM || theme == LauncherPrefs.THEME_PURE_TRANSPARENT) {
                    fresnel *= 1.32f;
                    outerEdge *= 1.28f;
                }

                float whiteAdd = specBroad + specSharp + fresnel * 0.72f + outerEdge;
                r = clamp01(r + whiteAdd * fresnelR);
                g = clamp01(g + whiteAdd * fresnelG);
                b = clamp01(b + whiteAdd * fresnelB);

                float localOpaqueBoost = clamp01(whiteAdd * 1.25f + (1f - rimDepth) * 0.34f);
                float outAlpha = a * clamp01(transKeep + (1f - transKeep) * localOpaqueBoost);
                int ia = Math.round(outAlpha * 255f);
                int ir = Math.round(r * 255f);
                int ig = Math.round(g * 255f);
                int ib = Math.round(b * 255f);
                pixels[idx] = (ia << 24) | (ir << 16) | (ig << 8) | ib;
            }
        }
    }

    /** Silky, feathered curved studio softbox reflections echoing the reference photo. */
    private static void drawSpecularArcs(Canvas canvas, int size, float gloss, int theme) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int tintR = 240, tintG = 250, tintB = 255;
        if (theme == LauncherPrefs.THEME_ROSE_GOLD) {
            tintR = 255; tintG = 232; tintB = 220;
        } else if (theme == LauncherPrefs.THEME_EMERALD_DEW) {
            tintR = 220; tintG = 255; tintB = 240;
        } else if (theme == LauncherPrefs.THEME_NEON_PRISM) {
            tintR = 225; tintG = 245; tintB = 255;
        }

        canvas.save();
        canvas.rotate(-36f, size * 0.5f, size * 0.5f);
        RectF softbox = new RectF(size * 0.14f, size * 0.055f, size * 0.86f, size * 0.43f);
        p.setShader(new RadialGradient(
                size * 0.50f, size * 0.11f, size * 0.36f,
                new int[]{
                        argb(0.56f * gloss, 255, 255, 255),
                        argb(0.24f * gloss, tintR, tintG, tintB),
                        0x00FFFFFF
                },
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawOval(softbox, p);

        RectF crispBand = new RectF(size * 0.24f, size * 0.085f, size * 0.76f, size * 0.24f);
        p.setShader(new LinearGradient(
                size * 0.24f, size * 0.085f,
                size * 0.76f, size * 0.24f,
                new int[]{
                        0x00FFFFFF,
                        argb(0.68f * gloss, 255, 255, 255),
                        argb(0.18f * gloss, tintR, tintG, tintB),
                        0x00FFFFFF
                },
                new float[]{0f, 0.34f, 0.68f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawOval(crispBand, p);
        canvas.restore();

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
                        argb(0.54f * gloss, 255, 255, 255),
                        argb(0.05f * gloss, tintR, tintG, tintB)
                },
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawPath(rimArc, p);

        canvas.save();
        canvas.rotate(142f, size * 0.5f, size * 0.5f);
        RectF bounce = new RectF(size * 0.19f, size * 0.075f, size * 0.81f, size * 0.28f);
        p.setShader(new RadialGradient(
                size * 0.50f, size * 0.12f, size * 0.30f,
                new int[]{
                        argb(0.36f * gloss, 255, 255, 255),
                        argb(0.14f * gloss, tintR, tintG, tintB),
                        0x00FFFFFF
                },
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawOval(bounce, p);
        canvas.restore();
    }

    private static void drawWaterDroplets(Canvas canvas, int[] pixels, int size, int seed,
                                          int style, float gloss, float densityMult, int theme) {
        Random rng = new Random(seed * 2654435761L ^ 0x5DEECE66DL);
        int majorCount, microCount;
        switch (style) {
            case LauncherPrefs.DROPLETS_SUBTLE:
                majorCount = 3; microCount = 12; break;
            case LauncherPrefs.DROPLETS_HEAVY_RAIN:
                majorCount = 9; microCount = 46; break;
            case LauncherPrefs.DROPLETS_EXACT_PHOTO:
            default:
                majorCount = 6; microCount = 30; break;
        }
        if (theme == LauncherPrefs.THEME_EMERALD_DEW) {
            majorCount += 2;
            microCount += 10;
        }

        majorCount = Math.max(1, Math.round(majorCount * densityMult));
        microCount = Math.max(4, Math.round(microCount * densityMult));

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int placed = 0;
        for (int attempt = 0; attempt < majorCount * 12 && placed < majorCount; attempt++) {
            float fx = 0.14f + rng.nextFloat() * 0.72f;
            float fy = 0.14f + rng.nextFloat() * 0.72f;
            int px = Math.round(fx * (size - 1));
            int py = Math.round(fy * (size - 1));
            int col = pixels[py * size + px];
            if (((col >>> 24) & 0xFF) < 140) continue;

            float r = size * (0.024f + rng.nextFloat() * 0.036f);
            float stretch = 0.88f + rng.nextFloat() * 0.28f;
            float angle = -35f + rng.nextFloat() * 70f;
            drawSingleDroplet(canvas, p, fx * size, fy * size, r, stretch, angle, col, gloss, true);
            placed++;
        }

        if (style != LauncherPrefs.DROPLETS_SUBTLE) {
            for (int attempt = 0; attempt < 20; attempt++) {
                float fx = 0.60f + rng.nextFloat() * 0.22f;
                float fy = 0.64f + rng.nextFloat() * 0.20f;
                int px = Math.min(size - 1, Math.round(fx * (size - 1)));
                int py = Math.min(size - 1, Math.round(fy * (size - 1)));
                int col = pixels[py * size + px];
                if (((col >>> 24) & 0xFF) > 130) {
                    drawSingleDroplet(canvas, p, fx * size, fy * size,
                            size * 0.044f, 1.32f, 38f, col, gloss, true);
                    break;
                }
            }
        }

        int microPlaced = 0;
        for (int attempt = 0; attempt < microCount * 8 && microPlaced < microCount; attempt++) {
            float fx = 0.11f + rng.nextFloat() * 0.78f;
            float fy = 0.11f + rng.nextFloat() * 0.78f;
            int px = Math.round(fx * (size - 1));
            int py = Math.round(fy * (size - 1));
            int col = pixels[py * size + px];
            if (((col >>> 24) & 0xFF) < 120) continue;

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

        float shOff = r * 0.24f;
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(shOff, shOff, r * 1.18f,
                new int[]{argb(detailed ? 0.44f : 0.30f, 0, 0, 0), 0x00000000},
                new float[]{0.35f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(shOff, shOff, r * 1.18f, p);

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
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(0.75f, r * 0.13f));
            p.setColor(argb(0.32f, 0, 0, 0));
            canvas.drawCircle(0, 0, r * 0.94f, p);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(0.75f, r * 0.22f));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(argb(0.55f * gloss, 255, 255, 255));
            RectF inner = new RectF(-r * 0.74f, -r * 0.74f, r * 0.74f, r * 0.74f);
            canvas.drawArc(inner, 28f, 92f, false, p);
        }

        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(argb(Math.min(1f, 0.92f * gloss), 255, 255, 255));
        float gx = -r * 0.34f, gy = -r * 0.34f;
        canvas.drawCircle(gx, gy, Math.max(0.8f, r * (detailed ? 0.24f : 0.30f)), p);

        if (detailed) {
            p.setColor(argb(0.55f * gloss, 255, 255, 255));
            canvas.drawCircle(r * 0.26f, r * 0.30f, Math.max(0.6f, r * 0.12f), p);
        }
        canvas.restore();
    }

    private static void boxBlur(float[] data, float[] tmp, int w, int h, int radius) {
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
                int remove = Math.max(0, x - radius);
                int add = Math.min(w - 1, x + radius + 1);
                sum += data[row + add] - data[row + remove];
            }
        }
        for (int x = 0; x < w; x++) {
            float sum = 0f;
            for (int y = -radius; y <= radius; y++) {
                sum += tmp[Math.max(0, Math.min(h - 1, y)) * w + x];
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

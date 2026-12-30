package com.liquidglass.launcher.glass;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;

/**
 * Dedicated high-craft renderers for the 2 added icon themes:
 * 1) THEME_CHROME_3D_COIN (3D extruded glossy metallic coin with raised brushed-silver emblem
 *    and gleaming mirror-chrome cylindrical side wall)
 * 2) THEME_MARBLE_CHROME_MEDALLION (Glossy veined dark marble dial framed by a double-ring
 *    mirror-polished chrome bezel with crisp brushed-silver emblem)
 *
 * Pure zero-background transparent PNG output, universal 32/64-bit Java Canvas rendering.
 */
final class ExtraIconThemes {

    private ExtraIconThemes() {}

    private static final class ExtractedIcon {
        final Bitmap glyphMask;     // Crisp centered monochrome/silhouette emblem (white where glyph is)
        final Bitmap colorGlyph;    // Original colored foreground emblem (if multi-color)
        final boolean isMultiColor; // True for icons like Chrome, Play Store, Maps, Photos
        final int brandColor;       // Vibrant dominant brand color for coin/marble base

        ExtractedIcon(Bitmap glyphMask, Bitmap colorGlyph, boolean isMultiColor, int brandColor) {
            this.glyphMask = glyphMask;
            this.colorGlyph = colorGlyph;
            this.isMultiColor = isMultiColor;
            this.brandColor = brandColor;
        }

        void recycle() {
            if (glyphMask != null && !glyphMask.isRecycled()) glyphMask.recycle();
            if (colorGlyph != null && !colorGlyph.isRecycled()) colorGlyph.recycle();
        }
    }

    /**
     * THEME 8: 3D Chrome Metallic Coin (mirrors reference Twitter 3D metallic puck photo).
     */
    static Bitmap renderChrome3DCoin(Drawable drawable, int size, int seed, boolean stripFlatBg) {
        if (drawable == null || size <= 0) return null;
        ExtractedIcon ex = null;
        try {
            ex = extractEmblemAndColor(drawable, size, seed, stripFlatBg);
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

            // Slight natural 3D cylindrical coin perspective (matches reference photo!)
            float cx = size * 0.50f;
            float rx = size * 0.455f;
            float ry = rx * 0.80f;
            float extrudeH = size * 0.145f;
            float topCy = size * 0.435f;

            int brand = ensureVibrantBrand(ex.brandColor);
            int brandLight = shiftBrightness(brand, 1.32f, 0.12f);
            int brandDark = shiftBrightness(brand, 0.44f, 0f);
            int brandDeep = shiftBrightness(brand, 0.24f, 0f);

            // 1. Thick cylindrical mirror-polished silver/chrome side wall (drawn bottom-to-top)
            int steps = Math.max(12, Math.round(extrudeH));
            for (int i = steps; i >= 0; i--) {
                float t = i / (float) steps; // 1 = bottom, 0 = top
                float cy = topCy + t * extrudeH;
                RectF sideOval = new RectF(cx - rx, cy - ry, cx + rx, cy + ry);

                // Realistic horizontal chrome horizon reflections wrapping around the cylinder
                p.setStyle(Paint.Style.FILL);
                if (i == steps) {
                    p.setColor(0xFF1A1F26);
                } else {
                    p.setShader(new LinearGradient(cx - rx, cy, cx + rx, cy,
                            new int[]{
                                    0xFFEFF3F8, // Far left bright sky reflection
                                    0xFF7D8590, // Left steel midtone
                                    0xFFFFFFFF, // Mirror white highlight
                                    0xFF282E36, // Dark studio horizon band
                                    0xFFD6DCE4, // Center-right metallic bounce
                                    0xFF1B2028, // Deep charcoal reflection
                                    0xFFF5F8FC, // Right bright rim highlight
                                    0xFF4A525E  // Far right edge
                            },
                            new float[]{0.0f, 0.12f, 0.26f, 0.42f, 0.60f, 0.76f, 0.90f, 1.0f},
                            Shader.TileMode.CLAMP));
                }
                c.drawOval(sideOval, p);
                p.setShader(null);
            }

            // Crisp thin dark horizon line halfway down the chrome wall for realistic metallic curve
            RectF midGroove = new RectF(cx - rx, topCy + extrudeH * 0.56f - ry,
                    cx + rx, topCy + extrudeH * 0.56f + ry);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, size * 0.012f));
            p.setColor(0x55000000);
            c.drawArc(midGroove, 12f, 156f, false, p);

            // Bright silver bottom lip catchlight
            RectF botLip = new RectF(cx - rx * 0.99f, topCy + extrudeH * 0.93f - ry,
                    cx + rx * 0.99f, topCy + extrudeH * 0.93f + ry);
            p.setStrokeWidth(Math.max(1f, size * 0.014f));
            p.setShader(new LinearGradient(cx - rx, topCy + extrudeH, cx + rx, topCy + extrudeH,
                    new int[]{0x33FFFFFF, 0xEEFFFFFF, 0x55FFFFFF, 0xCCFFFFFF, 0x22FFFFFF},
                    new float[]{0f, 0.25f, 0.5f, 0.78f, 1f}, Shader.TileMode.CLAMP));
            c.drawArc(botLip, 15f, 150f, false, p);
            p.setShader(null);

            // 2. Outer polished chrome bezel lip around the top face
            p.setStyle(Paint.Style.FILL);
            RectF outerTop = new RectF(cx - rx, topCy - ry, cx + rx, topCy + ry);
            p.setShader(new LinearGradient(cx - rx, topCy - ry, cx + rx, topCy + ry,
                    new int[]{0xFFFFFFFF, 0xFF6B737E, 0xFFEAF0F6, 0xFF2D333B, 0xFFD9DFE7},
                    new float[]{0f, 0.25f, 0.52f, 0.78f, 1f}, Shader.TileMode.CLAMP));
            c.drawOval(outerTop, p);
            p.setShader(null);

            // 3. Recessed vibrant metallic brand-colored top disc face
            float innerRx = rx * 0.93f;
            float innerRy = ry * 0.92f;
            RectF innerTop = new RectF(cx - innerRx, topCy - innerRy, cx + innerRx, topCy + innerRy);
            p.setShader(new RadialGradient(
                    cx - innerRx * 0.26f, topCy - innerRy * 0.30f, innerRx * 1.25f,
                    new int[]{brandLight, brand, brandDark, brandDeep},
                    new float[]{0f, 0.42f, 0.80f, 1f}, Shader.TileMode.CLAMP));
            c.drawOval(innerTop, p);
            p.setShader(null);

            // Diagonal metallic reflection streak across the colored disc face
            c.save();
            Path topClip = new Path();
            topClip.addOval(innerTop, Path.Direction.CW);
            c.clipPath(topClip);
            p.setShader(new LinearGradient(
                    cx - innerRx, topCy - innerRy * 0.9f,
                    cx + innerRx * 0.8f, topCy + innerRy * 0.9f,
                    new int[]{0x48FFFFFF, 0x08FFFFFF, 0x00000000, 0x35FFFFFF, 0x00000000},
                    new float[]{0.0f, 0.22f, 0.44f, 0.62f, 0.85f}, Shader.TileMode.CLAMP));
            c.drawOval(innerTop, p);
            p.setShader(null);
            c.restore();

            // Crisp bright inner metallic ring chamfer
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, size * 0.015f));
            p.setShader(new LinearGradient(cx - innerRx, topCy - innerRy, cx + innerRx, topCy + innerRy,
                    new int[]{0xEEFFFFFF, 0x44000000, 0xAAFFFFFF, 0x66000000},
                    new float[]{0f, 0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            c.drawOval(innerTop, p);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);

            // 4. Raised 3D extruded brushed-silver app emblem perched on top of the coin!
            float gW = innerRx * 1.38f;
            float gH = innerRy * 1.38f;
            float gx = cx - gW * 0.5f;
            float gyBase = topCy - gH * 0.5f - size * 0.022f;
            int gExtrude = Math.max(5, Math.round(size * 0.068f));

            Bitmap srcMask = ex.glyphMask;
            if (srcMask != null && !srcMask.isRecycled()) {
                // Contact shadow directly on the metallic disc beneath extruded emblem
                Bitmap shadowTint = tintBitmap(srcMask, Color.argb(125, 0, 0, 0));
                RectF shDst = new RectF(gx + size * 0.01f, gyBase + gExtrude + size * 0.020f,
                        gx + gW + size * 0.01f, gyBase + gH + gExtrude + size * 0.020f);
                c.drawBitmap(shadowTint, null, shDst, p);
                shadowTint.recycle();

                // Colored glossy 3D metallic extrusion wall directly beneath the raised silver emblem!
                for (int e = gExtrude; e >= 1; e--) {
                    float f = e / (float) gExtrude;
                    // Alternating gleaming metallic blue/brand reflection bands like the Twitter bird edge!
                    int edgeCol = (f > 0.72f) ? brandDeep
                            : (f > 0.45f) ? shiftBrightness(brand, 0.72f, 0f)
                            : (f > 0.22f) ? brandLight
                            : brandDark;
                    Bitmap layer = tintBitmap(srcMask, edgeCol);
                    RectF dst = new RectF(gx, gyBase + e, gx + gW, gyBase + gH + e);
                    c.drawBitmap(layer, null, dst, p);
                    layer.recycle();
                }

                // Top face of the raised emblem: crisp brushed-silver / satin-chrome!
                RectF topDst = new RectF(gx, gyBase, gx + gW, gyBase + gH);
                if (ex.isMultiColor && ex.colorGlyph != null && !ex.colorGlyph.isRecycled()) {
                    // Preserve recognizable multi-color logo (e.g., Chrome, Maps, Play Store)
                    // framed cleanly with a glossy silver metallic rim highlight!
                    Bitmap rimSilver = createMetallicSilverGlyph(srcMask, size);
                    float rimPad = size * 0.014f;
                    c.drawBitmap(rimSilver, null, new RectF(
                            topDst.left - rimPad, topDst.top - rimPad,
                            topDst.right + rimPad, topDst.bottom + rimPad), p);
                    rimSilver.recycle();
                    c.drawBitmap(ex.colorGlyph, null, topDst, p);

                    // Subtle metallic specular gloss pass across the top face
                    Bitmap sheenMask = tintBitmap(srcMask, Color.WHITE);
                    Bitmap sheen = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                    Canvas sc = new Canvas(sheen);
                    sc.drawBitmap(sheenMask, null, topDst, p);
                    Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    sp.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
                    sp.setShader(new LinearGradient(topDst.left, topDst.top, topDst.right, topDst.bottom,
                            new int[]{0x55FFFFFF, 0x05FFFFFF, 0x28FFFFFF, 0x00000000},
                            new float[]{0f, 0.4f, 0.65f, 1f}, Shader.TileMode.CLAMP));
                    sc.drawRect(topDst, sp);
                    c.drawBitmap(sheen, 0, 0, p);
                    sheen.recycle();
                    sheenMask.recycle();
                } else {
                    // Pure brushed-silver / satin-aluminum raised top face (matches Twitter photo!)
                    Bitmap silverTop = createMetallicSilverGlyph(srcMask, size);
                    c.drawBitmap(silverTop, null, topDst, p);
                    silverTop.recycle();
                }
            }

            return out;
        } catch (OutOfMemoryError oom) {
            return null;
        } catch (Throwable t) {
            return null;
        } finally {
            if (ex != null) ex.recycle();
        }
    }

    /**
     * THEME 9: Marble Chrome Medallion (mirrors reference WhatsApp emerald marble + chrome bezel photo).
     */
    static Bitmap renderMarbleChromeMedallion(Drawable drawable, int size, int seed, boolean stripFlatBg) {
        if (drawable == null || size <= 0) return null;
        ExtractedIcon ex = null;
        try {
            ex = extractEmblemAndColor(drawable, size, seed, stripFlatBg);
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

            float cx = size * 0.50f;
            float cy = size * 0.50f;
            float outerR = size * 0.465f;

            // 1. Double-ring mirror-polished chrome/silver bezel (pure transparent outside!)
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF2B3036);
            c.drawCircle(cx, cy, outerR, p);

            // Outer chrome ring with realistic studio wrap-around reflections
            p.setShader(new LinearGradient(cx - outerR, cy - outerR, cx + outerR, cy + outerR,
                    new int[]{
                            0xFFFFFFFF, 0xFF7B828A, 0xFFF4F7FB, 0xFF1F242A,
                            0xFFD8DEE6, 0xFF3E454D, 0xFFF5F8FC
                    },
                    new float[]{0.0f, 0.18f, 0.36f, 0.54f, 0.72f, 0.86f, 1.0f},
                    Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, outerR * 0.985f, p);
            p.setShader(null);

            // Dark recessed bezel groove separating outer & inner chrome rings
            p.setColor(0xFF1D2228);
            c.drawCircle(cx, cy, outerR * 0.918f, p);

            // Secondary crisp inner chrome bevel ring
            p.setShader(new LinearGradient(cx + outerR * 0.8f, cy - outerR * 0.9f,
                    cx - outerR * 0.8f, cy + outerR * 0.9f,
                    new int[]{0xFFE6ECF2, 0xFF555D66, 0xFFFFFFFF, 0xFF293038, 0xFFCFD6DF},
                    new float[]{0f, 0.25f, 0.5f, 0.78f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, outerR * 0.892f, p);
            p.setShader(null);

            // Fine dark inner rim line right where chrome meets marble
            float marbleR = outerR * 0.842f;
            p.setColor(0xFF11181C);
            c.drawCircle(cx, cy, marbleR + Math.max(1f, size * 0.008f), p);

            // 2. Procedural glossy veined marble dial tinted richly to each app's dominant brand color!
            int brand = ensureVibrantBrand(ex.brandColor);
            Bitmap marbleBmp = generateVeinedMarble(size, brand, seed);
            c.save();
            Path marbleClip = new Path();
            marbleClip.addCircle(cx, cy, marbleR, Path.Direction.CW);
            c.clipPath(marbleClip);
            c.drawBitmap(marbleBmp, 0, 0, p);
            marbleBmp.recycle();

            // Subtle inner bezel ambient occlusion shadow around marble edge
            p.setShader(new RadialGradient(cx, cy, marbleR,
                    new int[]{0x00000000, 0x00000000, 0x66000000},
                    new float[]{0f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, marbleR, p);
            p.setShader(null);

            // 3. Centered brushed-silver metallic app emblem resting on the marble stone!
            Bitmap srcMask = ex.glyphMask;
            if (srcMask != null && !srcMask.isRecycled()) {
                float eSize = marbleR * 1.38f;
                float exL = cx - eSize * 0.5f;
                float exT = cy - eSize * 0.5f;
                RectF dst = new RectF(exL, exT, exL + eSize, exT + eSize);

                // Subtle soft drop shadow beneath emblem on the marble stone
                Bitmap sh = tintBitmap(srcMask, Color.argb(135, 0, 0, 0));
                float shOff = size * 0.018f;
                c.drawBitmap(sh, null, new RectF(dst.left + shOff * 0.5f, dst.top + shOff,
                        dst.right + shOff * 0.5f, dst.bottom + shOff), p);
                sh.recycle();

                if (ex.isMultiColor && ex.colorGlyph != null && !ex.colorGlyph.isRecycled()) {
                    // Multi-color app emblem framed with crisp brushed-silver border
                    Bitmap silverRing = createMetallicSilverGlyph(srcMask, size);
                    float pad = size * 0.022f;
                    c.drawBitmap(silverRing, null, new RectF(
                            dst.left - pad, dst.top - pad, dst.right + pad, dst.bottom + pad), p);
                    silverRing.recycle();
                    c.drawBitmap(ex.colorGlyph, null, dst, p);
                } else {
                    // Brushed satin-silver metallic emblem (matches WhatsApp silver ring & handset!)
                    Bitmap silver = createMetallicSilverGlyph(srcMask, size);
                    c.drawBitmap(silver, null, dst, p);
                    silver.recycle();
                }
            }

            // 4. Glossy domed glass reflection cap over the marble dial (upper-left crystal glare!)
            c.save();
            c.rotate(-34f, cx, cy);
            RectF glare = new RectF(cx - marbleR * 0.78f, cy - marbleR * 0.96f,
                    cx + marbleR * 0.78f, cy - marbleR * 0.14f);
            p.setShader(new RadialGradient(cx, cy - marbleR * 0.78f, marbleR * 0.75f,
                    new int[]{0x7AFFFFFF, 0x26FFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            c.drawOval(glare, p);
            p.setShader(null);
            c.restore();

            // Crisp curved lower-right glass rim catchlight
            RectF rimOv = new RectF(cx - marbleR * 0.92f, cy - marbleR * 0.92f,
                    cx + marbleR * 0.92f, cy + marbleR * 0.92f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, size * 0.022f));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setShader(new LinearGradient(cx + marbleR, cy + marbleR, cx, cy,
                    new int[]{0x66FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            c.drawArc(rimOv, 18f, 68f, false, p);
            p.setShader(null);

            c.restore();
            return out;
        } catch (OutOfMemoryError oom) {
            return null;
        } catch (Throwable t) {
            return null;
        } finally {
            if (ex != null) ex.recycle();
        }
    }

    /**
     * Generates rich dark polished marble veined with crisp white & tinted quartz fissures,
     * deterministic per app seed! Pure integer value-noise (fast even on 2GB RAM phones).
     */
    private static Bitmap generateVeinedMarble(int size, int brandColor, int seed) {
        int[] px = new int[size * size];
        float[] hsv = new float[3];
        Color.colorToHSV(brandColor, hsv);

        // Deep luxury mineral base tone in the app's exact hue (matches photo's deep emerald marble!)
        hsv[1] = Math.min(0.88f, Math.max(0.28f, hsv[1] * 0.95f));
        float brBase = Color.red(Color.HSVToColor(new float[]{hsv[0], hsv[1], 0.11f})) / 255f;
        float bgBase = Color.green(Color.HSVToColor(new float[]{hsv[0], hsv[1], 0.11f})) / 255f;
        float bbBase = Color.blue(Color.HSVToColor(new float[]{hsv[0], hsv[1], 0.11f})) / 255f;

        int midCol = Color.HSVToColor(new float[]{hsv[0], Math.min(0.90f, hsv[1]), 0.34f});
        float brMid = Color.red(midCol) / 255f;
        float bgMid = Color.green(midCol) / 255f;
        float bbMid = Color.blue(midCol) / 255f;

        int veinCol = Color.HSVToColor(new float[]{hsv[0], Math.max(0.06f, hsv[1] * 0.16f), 0.95f});
        float vr = Color.red(veinCol) / 255f;
        float vg = Color.green(veinCol) / 255f;
        float vb = Color.blue(veinCol) / 255f;

        float ox = ((seed & 0xFF) / 255f) * 17.3f;
        float oy = (((seed >>> 8) & 0xFF) / 255f) * 19.7f;
        float invS = 1f / size;

        for (int y = 0; y < size; y++) {
            float fy = y * invS * 4.2f + oy;
            for (int x = 0; x < size; x++) {
                float fx = x * invS * 4.2f + ox;

                // Domain-warped fBm turbulence
                float n1 = valueNoise(fx, fy, seed);
                float n2 = valueNoise(fx * 2.1f + 3.7f, fy * 2.1f + 1.9f, seed ^ 0x4F);
                float n3 = valueNoise(fx * 4.3f + n1 * 1.6f, fy * 4.3f + n2 * 1.6f, seed ^ 0x91);
                float turb = n1 * 0.52f + n2 * 0.30f + n3 * 0.18f;

                // Primary mineral fracture veins
                float vWave = (float) Math.abs(Math.sin((fx * 1.15f + fy * 0.85f + turb * 5.2f) * Math.PI));
                float veinSharp = (float) Math.pow(Math.max(0f, 1f - vWave), 12.0);
                // Secondary softer translucent marble clouds
                float cloud = clamp01((turb - 0.34f) * 1.95f);

                // Secondary fine cross-vein
                float v2 = (float) Math.abs(Math.sin((fx * 0.65f - fy * 1.35f + turb * 3.8f) * Math.PI));
                float vein2 = (float) Math.pow(Math.max(0f, 1f - v2), 18.0) * 0.72f;

                float r = brBase + (brMid - brBase) * cloud;
                float g = bgBase + (bgMid - bgBase) * cloud;
                float b = bbBase + (bbMid - bbBase) * cloud;

                float vMix = Math.min(1f, veinSharp * 0.92f + vein2);
                r = clamp01(r + (vr - r) * vMix);
                g = clamp01(g + (vg - g) * vMix);
                b = clamp01(b + (vb - b) * vMix);

                px[y * size + x] = 0xFF000000
                        | (Math.round(r * 255f) << 16)
                        | (Math.round(g * 255f) << 8)
                        | Math.round(b * 255f);
            }
        }
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        bmp.setPixels(px, 0, size, 0, 0, size, size);
        return bmp;
    }

    private static float valueNoise(float x, float y, int seed) {
        int ix = (int) Math.floor(x);
        int iy = (int) Math.floor(y);
        float fx = x - ix;
        float fy = y - iy;
        // Smoothstep
        fx = fx * fx * (3f - 2f * fx);
        fy = fy * fy * (3f - 2f * fy);

        float a = hash2(ix, iy, seed);
        float b = hash2(ix + 1, iy, seed);
        float c = hash2(ix, iy + 1, seed);
        float d = hash2(ix + 1, iy + 1, seed);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }

    private static float hash2(int x, int y, int seed) {
        int n = x * 374761393 + y * 668265263 + seed * 1442695041;
        n = (n ^ (n >>> 13)) * 1274126177;
        return ((n ^ (n >>> 16)) & 0x7FFF) / 32767f;
    }

    /** Creates a satin brushed-silver metallic version of the given alpha mask. */
    private static Bitmap createMetallicSilverGlyph(Bitmap mask, int size) {
        int w = mask.getWidth();
        int h = mask.getHeight();
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        c.drawBitmap(mask, 0, 0, p);

        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        p.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFFF4F7FB, 0xFFC6CCD4, 0xFFEAEEF3, 0xFFA2AAB4, 0xFFE3E8EF},
                new float[]{0f, 0.28f, 0.52f, 0.78f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        p.setXfermode(null);
        return out;
    }

    private static Bitmap tintBitmap(Bitmap src, int color) {
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        c.drawBitmap(src, 0, 0, p);
        return out;
    }

    /**
     * Extracts:
     * 1) Crisp dominant vibrant brand color from any app icon
     * 2) Clean centered foreground glyph silhouette (works for BOTH white-on-color icons like
     *    WhatsApp/YouTube/Twitter AND color-on-white icons like Chrome/Maps/Settings!)
     */
    private static ExtractedIcon extractEmblemAndColor(Drawable drawable, int size, int seed, boolean stripFlatBg) {
        Bitmap full = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas fc = new Canvas(full);
        int fgSize = size;

        Bitmap fgOnly = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable ad = (AdaptiveIconDrawable) drawable;
            int inset = Math.round(-size * 0.20f);
            if (ad.getBackground() != null) {
                ad.getBackground().setBounds(inset, inset, size - inset, size - inset);
                ad.getBackground().draw(fc);
            }
            if (ad.getForeground() != null) {
                int fgInset = Math.round(-size * 0.16f);
                ad.getForeground().setBounds(fgInset, fgInset, size - fgInset, size - fgInset);
                ad.getForeground().draw(fc);

                fgOnly = Bitmap.createBitmap(fgSize, fgSize, Bitmap.Config.ARGB_8888);
                Canvas fgc = new Canvas(fgOnly);
                ad.getForeground().draw(fgc);
            }
        } else if (drawable instanceof BitmapDrawable && ((BitmapDrawable) drawable).getBitmap() != null) {
            Bitmap b = ((BitmapDrawable) drawable).getBitmap();
            if (!b.isRecycled()) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                fc.drawBitmap(b, null, new RectF(size * 0.04f, size * 0.04f, size * 0.96f, size * 0.96f), p);
            }
        } else {
            int pad = Math.round(size * 0.05f);
            drawable.setBounds(pad, pad, size - pad, size - pad);
            drawable.draw(fc);
        }

        // Compute dominant vibrant brand color from the full icon
        int brand = findDominantBrandColor(full, seed);

        // Decide clean glyph mask & whether icon is colorful multi-tone
        Bitmap sourceForGlyph = fgOnly != null ? fgOnly : full;
        int[] px = new int[size * size];
        sourceForGlyph.getPixels(px, 0, size, 0, 0, size, size);

        if (fgOnly == null && stripFlatBg) {
            // Strip white outer plate on legacy icons
            stripOuterWhiteLight(px, size, size);
        }

        // Detect if sourceForGlyph is a solid colored badge with a white inner glyph (e.g. WhatsApp/YouTube)
        boolean extractedWhiteGlyph = false;
        if (fgOnly == null && isSolidColorBadgeWithWhiteCenter(px, size, size, brand)) {
            extractWhiteCenterGlyph(px, size, size, brand);
            extractedWhiteGlyph = true;
        }

        // Check if remaining emblem is multi-color (like Chrome / Play Store / Google Maps)
        boolean multiColor = !extractedWhiteGlyph && isMultiColorEmblem(px);

        // Build crisp white alpha mask cropped tightly around the glyph
        Bitmap colorTight = tightenAndCenter(px, size, size, size, 0.05f);
        Bitmap maskBmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas mc = new Canvas(maskBmp);
        Paint mp = new Paint(Paint.ANTI_ALIAS_FLAG);
        mp.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
        mc.drawBitmap(colorTight, 0, 0, mp);

        if (fgOnly != null) fgOnly.recycle();
        full.recycle();
        return new ExtractedIcon(maskBmp, colorTight, multiColor, brand);
    }

    private static int findDominantBrandColor(Bitmap bmp, int seed) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        // 12 hue buckets weighted by saturation & brightness
        float[] bucketW = new float[12];
        float[] bucketR = new float[12];
        float[] bucketG = new float[12];
        float[] bucketB = new float[12];
        float[] hsv = new float[3];

        for (int y = 4; y < h - 4; y += 3) {
            for (int x = 4; x < w - 4; x += 3) {
                int col = bmp.getPixel(x, y);
                if (Color.alpha(col) < 120) continue;
                Color.colorToHSV(col, hsv);
                if (hsv[1] < 0.22f || hsv[2] < 0.18f) continue;
                int b = ((int) (hsv[0] / 30f)) % 12;
                float weight = hsv[1] * hsv[2];
                bucketW[b] += weight;
                bucketR[b] += Color.red(col) * weight;
                bucketG[b] += Color.green(col) * weight;
                bucketB[b] += Color.blue(col) * weight;
            }
        }

        int best = -1;
        float bestW = 0f;
        for (int i = 0; i < 12; i++) {
            if (bucketW[i] > bestW) {
                bestW = bucketW[i];
                best = i;
            }
        }
        if (best >= 0 && bestW > 2f) {
            int r = Math.round(bucketR[best] / bestW);
            int g = Math.round(bucketG[best] / bestW);
            int b = Math.round(bucketB[best] / bestW);
            return Color.rgb(r, g, b);
        }
        // Fallback: tasteful steel-sapphire accent for purely monochrome apps (Settings, Notes, etc.)
        int[] fallbacks = {0xFF1E88E5, 0xFF00897B, 0xFF3949AB, 0xFF546E7A};
        return fallbacks[Math.abs(seed) % fallbacks.length];
    }

    private static boolean isSolidColorBadgeWithWhiteCenter(int[] px, int w, int h, int brand) {
        int whiteCount = 0, brandCount = 0, total = 0;
        int br = Color.red(brand), bg = Color.green(brand), bb = Color.blue(brand);
        float[] hsv = new float[3];
        for (int y = h / 6; y < (h * 5) / 6; y += 2) {
            for (int x = w / 6; x < (w * 5) / 6; x += 2) {
                int c = px[y * w + x];
                if (((c >>> 24) & 0xFF) < 120) continue;
                total++;
                Color.colorToHSV(c, hsv);
                if (hsv[1] < 0.16f && hsv[2] > 0.84f) whiteCount++;
                int diff = Math.abs(((c >>> 16) & 0xFF) - br)
                        + Math.abs(((c >>> 8) & 0xFF) - bg)
                        + Math.abs((c & 0xFF) - bb);
                if (diff < 120) brandCount++;
            }
        }
        return total > 20 && whiteCount > total * 0.12f && brandCount > total * 0.30f;
    }

    private static void extractWhiteCenterGlyph(int[] px, int w, int h, int brand) {
        float[] hsv = new float[3];
        int count = 0;
        int[] copy = px.clone();
        for (int i = 0; i < px.length; i++) {
            int c = copy[i];
            int a = (c >>> 24) & 0xFF;
            if (a < 80) {
                px[i] = 0;
                continue;
            }
            Color.colorToHSV(c, hsv);
            if (hsv[1] < 0.24f && hsv[2] > 0.72f) {
                int ga = Math.round(a * clamp01((hsv[2] - 0.68f) / 0.22f));
                px[i] = (ga << 24) | 0x00FFFFFF;
                if (ga > 120) count++;
            } else {
                px[i] = 0;
            }
        }
        if (count < px.length * 0.03f) {
            System.arraycopy(copy, 0, px, 0, px.length);
        }
    }

    private static boolean isMultiColorEmblem(int[] px) {
        boolean[] seenHue = new boolean[6];
        int distinct = 0;
        float[] hsv = new float[3];
        for (int i = 0; i < px.length; i += 5) {
            int c = px[i];
            if (((c >>> 24) & 0xFF) < 120) continue;
            Color.colorToHSV(c, hsv);
            if (hsv[1] > 0.35f && hsv[2] > 0.25f) {
                int bin = ((int) (hsv[0] / 60f)) % 6;
                if (!seenHue[bin]) {
                    seenHue[bin] = true;
                    distinct++;
                }
            }
        }
        return distinct >= 3;
    }

    private static void stripOuterWhiteLight(int[] px, int w, int h) {
        int total = w * h;
        boolean[] vis = new boolean[total];
        int[] q = new int[total];
        int head = 0, tail = 0;
        for (int x = 0; x < w; x++) {
            for (int y : new int[]{0, h - 1}) {
                int i = y * w + x;
                if (!vis[i] && isLightVoid(px[i])) { vis[i] = true; q[tail++] = i; }
            }
        }
        for (int y = 0; y < h; y++) {
            for (int x : new int[]{0, w - 1}) {
                int i = y * w + x;
                if (!vis[i] && isLightVoid(px[i])) { vis[i] = true; q[tail++] = i; }
            }
        }
        while (head < tail) {
            int idx = q[head++];
            int x = idx % w, y = idx / w;
            if (x > 0 && !vis[idx - 1] && isLightVoid(px[idx - 1])) { vis[idx - 1] = true; q[tail++] = idx - 1; }
            if (x < w - 1 && !vis[idx + 1] && isLightVoid(px[idx + 1])) { vis[idx + 1] = true; q[tail++] = idx + 1; }
            if (y > 0 && !vis[idx - w] && isLightVoid(px[idx - w])) { vis[idx - w] = true; q[tail++] = idx - w; }
            if (y < h - 1 && !vis[idx + w] && isLightVoid(px[idx + w])) { vis[idx + w] = true; q[tail++] = idx + w; }
        }
        int left = 0;
        for (int i = 0; i < total; i++) {
            if (!vis[i] && ((px[i] >>> 24) & 0xFF) > 90) left++;
        }
        if (left < total * 0.04f) return;
        for (int i = 0; i < total; i++) {
            if (vis[i]) px[i] = 0;
        }
    }

    private static boolean isLightVoid(int col) {
        int a = (col >>> 24) & 0xFF;
        if (a < 32) return true;
        int r = (col >>> 16) & 0xFF, g = (col >>> 8) & 0xFF, b = col & 0xFF;
        int maxC = Math.max(r, Math.max(g, b)), minC = Math.min(r, Math.min(g, b));
        return ((r + g + b) / 3) >= 210 && (maxC - minC) <= 30;
    }

    private static Bitmap tightenAndCenter(int[] pixels, int w, int h, int outputSize, float padFraction) {
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (((pixels[y * w + x] >>> 24) & 0xFF) > 24) {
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

        int bw = maxX - minX + 1, bh = maxY - minY + 1;
        float target = outputSize * (1f - padFraction * 2f);
        float scale = Math.min(target / bw, target / bh);
        float dw = bw * scale, dh = bh * scale;
        float left = (outputSize - dw) * 0.5f, top = (outputSize - dh) * 0.5f;

        Bitmap out = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(tmp, new Rect(minX, minY, maxX + 1, maxY + 1),
                new RectF(left, top, left + dw, top + dh), p);
        tmp.recycle();
        return out;
    }

    private static int ensureVibrantBrand(int col) {
        float[] hsv = new float[3];
        Color.colorToHSV(col, hsv);
        hsv[1] = Math.max(0.45f, Math.min(0.96f, hsv[1] * 1.15f));
        hsv[2] = Math.max(0.55f, Math.min(0.94f, hsv[2]));
        return Color.HSVToColor(hsv);
    }

    private static int shiftBrightness(int col, float factor, float whiteMix) {
        int r = Math.min(255, Math.round(Color.red(col) * factor + 255f * whiteMix));
        int g = Math.min(255, Math.round(Color.green(col) * factor + 255f * whiteMix));
        int b = Math.min(255, Math.round(Color.blue(col) * factor + 255f * whiteMix));
        return Color.rgb(r, g, b);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }
}

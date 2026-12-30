package com.liquidglass.launcher.core;

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.net.Uri;
import android.util.DisplayMetrics;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Random;

/**
 * Handles custom gallery wallpapers (safely downsampled for 2GB+ RAM),
 * 4 built-in high-craft liquid depth preset wallpapers, fast stack blur,
 * and applying a custom wallpaper to the Android system wallpaper.
 */
public final class WallpaperHelper {
    private static final String CUSTOM_WP_FILE = "custom_depth_wallpaper.jpg";
    private static final String CUSTOM_LOCK_WP_FILE = "custom_lock_depth_wallpaper.jpg";

    private WallpaperHelper() {}

    public static File getCustomWallpaperFile(Context context) {
        return new File(context.getFilesDir(), CUSTOM_WP_FILE);
    }

    public static File getCustomLockWallpaperFile(Context context) {
        return new File(context.getFilesDir(), CUSTOM_LOCK_WP_FILE);
    }

    public static boolean saveCustomWallpaperFromUri(Context context, Uri uri, int maxSide) {
        return saveUriToFile(context, uri, getCustomWallpaperFile(context), maxSide);
    }

    public static boolean saveCustomLockWallpaperFromUri(Context context, Uri uri, int maxSide) {
        return saveUriToFile(context, uri, getCustomLockWallpaperFile(context), maxSide);
    }

    private static boolean saveUriToFile(Context context, Uri uri, File out, int maxSide) {
        if (uri == null) return false;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = context.getContentResolver().openInputStream(uri)) {
                if (is == null) return false;
                BitmapFactory.decodeStream(is, null, bounds);
            }

            int sample = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sample > maxSide * 1.4f) {
                sample *= 2;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = Math.max(1, sample);
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap decoded;
            try (InputStream is = context.getContentResolver().openInputStream(uri)) {
                if (is == null) return false;
                decoded = BitmapFactory.decodeStream(is, null, opts);
            }
            if (decoded == null) return false;

            try (FileOutputStream fos = new FileOutputStream(out)) {
                decoded.compress(Bitmap.CompressFormat.JPEG, 92, fos);
            }
            decoded.recycle();
            return true;
        } catch (Throwable t) {
            CrashGuard.logSoftError("SaveWallpaper", t);
            return false;
        }
    }

    public static Bitmap loadWallpaperBitmap(Context context, LauncherPrefs prefs, DeviceOptimizer opt) {
        int mode = prefs.getWallpaperMode();
        if (mode == LauncherPrefs.WP_SYSTEM) {
            return null;
        }

        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int targetW = Math.max(360, dm.widthPixels);
        int targetH = Math.max(640, dm.heightPixels);

        int tier = opt.getActiveTier(prefs);
        float overScale = tier == DeviceOptimizer.TIER_2GB ? 1.08f : 1.18f;
        int w = Math.round(Math.min(targetW, tier == DeviceOptimizer.TIER_2GB ? 720 : 1080) * overScale);
        int h = Math.round((w * (float) targetH) / Math.max(1, targetW));

        Bitmap base = null;
        if (mode == LauncherPrefs.WP_CUSTOM_PHOTO) {
            File f = getCustomWallpaperFile(context);
            if (f.exists() && f.length() > 0) {
                base = decodeSampledFile(f.getAbsolutePath(), w, h);
            }
            if (base == null) {
                base = generatePreset(w, h, LauncherPrefs.WP_PRESET_OCEAN);
            }
        } else {
            base = generatePreset(w, h, mode);
        }

        int blurPct = prefs.getBlurStrength();
        if (base != null && blurPct > 2) {
            int div = opt.getWallpaperBlurScaleDivisor(tier);
            int sw = Math.max(64, base.getWidth() / div);
            int sh = Math.max(96, base.getHeight() / div);
            Bitmap small = Bitmap.createScaledBitmap(base, sw, sh, true);
            int radius = Math.max(1, Math.round((blurPct / 100f) * 10f));
            Bitmap blurred = fastBoxBlur(small, radius);
            if (blurred != small) small.recycle();
            base.recycle();
            return blurred;
        }
        return base;
    }

    public static Bitmap loadLockWallpaperBitmap(Context context, LauncherPrefs prefs, DeviceOptimizer opt) {
        int lockMode = prefs.getLockWallpaperMode();
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int targetW = Math.max(360, dm.widthPixels);
        int targetH = Math.max(640, dm.heightPixels);
        int tier = opt.getActiveTier(prefs);
        int w = Math.min(targetW, tier == DeviceOptimizer.TIER_2GB ? 720 : 1080);
        int h = Math.round((w * (float) targetH) / Math.max(1, targetW));

        Bitmap base = null;
        if (lockMode == LauncherPrefs.LOCK_WP_CUSTOM_PHOTO) {
            File f = getCustomLockWallpaperFile(context);
            if (f.exists() && f.length() > 0) {
                base = decodeSampledFile(f.getAbsolutePath(), w, h);
            }
        } else if (lockMode >= LauncherPrefs.LOCK_WP_PRESET_OCEAN) {
            base = generatePreset(w, h, lockMode);
        } else {
            // Same as Home wallpaper
            int homeMode = prefs.getWallpaperMode();
            if (homeMode == LauncherPrefs.WP_CUSTOM_PHOTO) {
                File f = getCustomWallpaperFile(context);
                if (f.exists() && f.length() > 0) {
                    base = decodeSampledFile(f.getAbsolutePath(), w, h);
                }
            } else if (homeMode >= LauncherPrefs.WP_PRESET_OCEAN) {
                base = generatePreset(w, h, homeMode);
            }
        }
        if (base == null) {
            base = generatePreset(w, h, LauncherPrefs.WP_PRESET_OCEAN);
        }

        int blurPct = prefs.getLockBlur();
        if (blurPct > 2) {
            int div = opt.getWallpaperBlurScaleDivisor(tier);
            int sw = Math.max(64, base.getWidth() / div);
            int sh = Math.max(96, base.getHeight() / div);
            Bitmap small = Bitmap.createScaledBitmap(base, sw, sh, true);
            int radius = Math.max(1, Math.round((blurPct / 100f) * 10f));
            Bitmap blurred = fastBoxBlur(small, radius);
            if (blurred != small) small.recycle();
            base.recycle();
            base = Bitmap.createScaledBitmap(blurred, w, h, true);
            if (base != blurred) blurred.recycle();
        }
        return base;
    }

    public static boolean applyAsSystemWallpaper(Context context, LauncherPrefs prefs, DeviceOptimizer opt) {
        try {
            Bitmap bmp = loadWallpaperBitmap(context, prefs, opt);
            if (bmp == null) return false;
            WallpaperManager wm = WallpaperManager.getInstance(context);
            wm.setBitmap(bmp);
            bmp.recycle();
            return true;
        } catch (Throwable t) {
            CrashGuard.logSoftError("SetSystemWp", t);
            return false;
        }
    }

    public static boolean applyLockDepthWallpaper(Context context, LauncherPrefs prefs, DeviceOptimizer opt) {
        try {
            Bitmap base = loadLockWallpaperBitmap(context, prefs, opt);
            if (base == null) return false;
            // Ensure mutable ARGB canvas so we can bake subtle depth vignette & water-droplet gloss
            Bitmap out = base.copy(Bitmap.Config.ARGB_8888, true);
            if (base != out) base.recycle();

            Canvas c = new Canvas(out);
            int w = out.getWidth(), h = out.getHeight();
            int dim = Math.round(prefs.getLockDim() * 2.55f);
            if (dim > 0) c.drawColor(Color.argb(dim, 2, 6, 18));

            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new RadialGradient(w * 0.5f, h * 0.45f, Math.max(w, h) * 0.72f,
                    new int[]{0x00000000, 0x38020612},
                    new float[]{0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);

            if (prefs.isLockDroplets()) {
                Random rng = new Random(4042L);
                for (int i = 0; i < 24; i++) {
                    float bx = rng.nextFloat() * w;
                    float by = rng.nextFloat() * h;
                    float br = w * (0.012f + rng.nextFloat() * 0.032f);
                    p.setShader(new RadialGradient(bx - br * 0.3f, by - br * 0.3f, br,
                            new int[]{0x55FFFFFF, 0x18B8ECFF, 0x00FFFFFF},
                            new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                    c.drawCircle(bx, by, br, p);
                }
            }

            WallpaperManager wm = WallpaperManager.getInstance(context);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                wm.setBitmap(out, null, true, WallpaperManager.FLAG_LOCK);
            } else {
                wm.setBitmap(out);
            }
            out.recycle();
            return true;
        } catch (Throwable t) {
            CrashGuard.logSoftError("SetLockWp", t);
            return false;
        }
    }

    private static Bitmap decodeSampledFile(String path, int reqW, int reqH) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            int sample = 1;
            while ((o.outWidth / sample) > reqW * 1.6f && (o.outHeight / sample) > reqH * 1.6f) {
                sample *= 2;
            }
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = Math.max(1, sample);
            o2.inPreferredConfig = Bitmap.Config.RGB_565; // Half RAM for wallpaper!
            return BitmapFactory.decodeFile(path, o2);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Generates lush layered abstract liquid-glass depth wallpapers completely offline.
     * Optimized so borders between liquid colors create gorgeous depth behind transparent icons!
     */
    public static Bitmap generatePreset(int w, int h, int preset) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        int[] bgColors;
        int[][] orbs;
        switch (preset) {
            case LauncherPrefs.WP_PRESET_AURORA:
                bgColors = new int[]{0xFF03141E, 0xFF062C38, 0xFF0A1D3D};
                orbs = new int[][]{
                        {0xCC00F5D4, 22, 24, 58},
                        {0xBB00BBF9, 82, 42, 62},
                        {0x997B2CBF, 30, 78, 66},
                        {0x8838EF7D, 78, 86, 48}
                };
                break;
            case LauncherPrefs.WP_PRESET_SUNSET:
                bgColors = new int[]{0xFF140922, 0xFF3A1038, 0xFF1D0E30};
                orbs = new int[][]{
                        {0xCCFF5E7E, 20, 28, 60},
                        {0xBBFFBE0B, 86, 36, 54},
                        {0xAA8338EC, 40, 72, 68},
                        {0x99FF006E, 80, 82, 50}
                };
                break;
            case LauncherPrefs.WP_PRESET_OBSIDIAN:
                bgColors = new int[]{0xFF06090F, 0xFF0E1522, 0xFF05080D};
                orbs = new int[][]{
                        {0x884CC9F0, 24, 26, 54},
                        {0x668338EC, 78, 52, 62},
                        {0x6672EFDD, 30, 82, 52},
                        {0x44FFFFFF, 50, 14, 34}
                };
                break;
            case LauncherPrefs.WP_PRESET_OCEAN:
            default:
                bgColors = new int[]{0xFF041024, 0xFF0A2A52, 0xFF071B36};
                orbs = new int[][]{
                        {0xDD00D4FF, 18, 22, 62},
                        {0xCC4361EE, 82, 34, 68},
                        {0xAA4CC9F0, 52, 62, 58},
                        {0x997209B7, 22, 86, 62},
                        {0x8806D6A0, 84, 84, 48}
                };
                break;
        }

        // Base deep gradient
        p.setShader(new LinearGradient(0, 0, w * 0.45f, h, bgColors,
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // Soft glowing liquid depth orbs
        for (int[] orb : orbs) {
            int col = orb[0];
            float cx = w * (orb[1] / 100f);
            float cy = h * (orb[2] / 100f);
            float r = Math.max(w, h) * (orb[3] / 100f);
            int transparent = col & 0x00FFFFFF;
            p.setShader(new RadialGradient(cx, cy, r,
                    new int[]{col, transparent},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, p);
        }

        // Translucent sweeping glass wave ribbons
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 3; i++) {
            float y = h * (0.28f + i * 0.24f);
            p.setStrokeWidth(w * (0.14f - i * 0.025f));
            p.setShader(new LinearGradient(0, y - 80, w, y + 80,
                    new int[]{0x00FFFFFF, 0x1EFFFFFF, 0x08B8F2FF, 0x00FFFFFF},
                    new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            android.graphics.Path path = new android.graphics.Path();
            path.moveTo(-w * 0.1f, y + h * 0.05f);
            path.cubicTo(w * 0.28f, y - h * 0.08f, w * 0.65f, y + h * 0.10f, w * 1.1f, y - h * 0.04f);
            c.drawPath(path, p);
        }

        // Subtle suspended liquid glass dew bubbles for deep parallax feel
        Random rng = new Random(preset * 1337L + 42L);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 16; i++) {
            float bx = rng.nextFloat() * w;
            float by = rng.nextFloat() * h;
            float br = w * (0.015f + rng.nextFloat() * 0.055f);
            p.setShader(new RadialGradient(bx - br * 0.28f, by - br * 0.28f, br,
                    new int[]{0x38FFFFFF, 0x0FFFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.58f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(bx, by, br, p);
        }

        // Subtle fine specular sparkle dots
        p.setShader(null);
        for (int i = 0; i < 28; i++) {
            float sx = rng.nextFloat() * w;
            float sy = rng.nextFloat() * h;
            float sr = Math.max(1f, w * (0.002f + rng.nextFloat() * 0.004f));
            p.setColor(Color.argb(45 + rng.nextInt(70), 220, 248, 255));
            c.drawCircle(sx, sy, sr, p);
        }

        return bmp;
    }

    private static Bitmap fastBoxBlur(Bitmap src, int radius) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] pix = new int[w * h];
        int[] tmp = new int[w * h];
        src.getPixels(pix, 0, w, 0, 0, w, h);

        int r = Math.max(1, Math.min(18, radius));
        int div = r * 2 + 1;

        for (int pass = 0; pass < 2; pass++) {
            // Horizontal
            for (int y = 0; y < h; y++) {
                int row = y * w;
                int sr = 0, sg = 0, sb = 0;
                for (int x = -r; x <= r; x++) {
                    int c = pix[row + Math.max(0, Math.min(w - 1, x))];
                    sr += (c >>> 16) & 0xFF;
                    sg += (c >>> 8) & 0xFF;
                    sb += c & 0xFF;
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
            // Vertical
            for (int x = 0; x < w; x++) {
                int sr = 0, sg = 0, sb = 0;
                for (int y = -r; y <= r; y++) {
                    int c = tmp[Math.max(0, Math.min(h - 1, y)) * w + x];
                    sr += (c >>> 16) & 0xFF;
                    sg += (c >>> 8) & 0xFF;
                    sb += c & 0xFF;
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
}

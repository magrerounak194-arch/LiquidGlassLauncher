package com.liquidglass.launcher.core;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;

import java.util.Locale;

/**
 * Automatically tunes bitmap sizes, droplet detail, blur passes, cache budget,
 * and 5D particle count for 2GB, 4GB, 6GB, and 8GB+ RAM phones.
 */
public final class DeviceOptimizer {
    public static final int TIER_AUTO = 0;
    public static final int TIER_2GB = 1;
    public static final int TIER_4GB = 2;
    public static final int TIER_6GB = 3;
    public static final int TIER_8GB = 4;

    private final long totalRamBytes;
    private final boolean isLowRamFlag;
    private final int detectedTier;

    public DeviceOptimizer(Context context) {
        long total = 0L;
        boolean lowRam = false;
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                total = mi.totalMem;
                lowRam = am.isLowRamDevice();
            }
        } catch (Throwable ignored) {}

        if (total <= 0L) {
            total = Runtime.getRuntime().maxMemory() * 12L;
        }
        this.totalRamBytes = total;
        this.isLowRamFlag = lowRam;

        double gb = total / (1024.0 * 1024.0 * 1024.0);
        if (lowRam || gb <= 2.6) {
            detectedTier = TIER_2GB;
        } else if (gb <= 4.9) {
            detectedTier = TIER_4GB;
        } else if (gb <= 7.2) {
            detectedTier = TIER_6GB;
        } else {
            detectedTier = TIER_8GB;
        }
    }

    public int getActiveTier(LauncherPrefs prefs) {
        int override = prefs != null ? prefs.getRamTierOverride() : TIER_AUTO;
        if (override >= TIER_2GB && override <= TIER_8GB) return override;
        return detectedTier;
    }

    public int getDetectedTier() {
        return detectedTier;
    }

    public double getTotalRamGb() {
        return totalRamBytes / (1024.0 * 1024.0 * 1024.0);
    }

    public String getDetectedRamSummary() {
        String tierName = getTierName(detectedTier);
        return String.format(Locale.US, "%.1f GB RAM • %s", getTotalRamGb(), tierName);
    }

    public static String getTierName(int tier) {
        switch (tier) {
            case TIER_2GB: return "2GB Lite";
            case TIER_4GB: return "4GB Balanced";
            case TIER_6GB: return "6GB Smooth";
            case TIER_8GB: return "8GB+ Ultra";
            default: return "Auto Detect";
        }
    }

    /** Resolution (px) for rendered borderless liquid-glass icon bitmaps */
    public int getIconRenderSizePx(int tier) {
        switch (tier) {
            case TIER_2GB: return 112;
            case TIER_4GB: return 144;
            case TIER_6GB: return 168;
            case TIER_8GB: return 192;
            default: return 144;
        }
    }

    /** Maximum LRU bitmap cache budget in bytes */
    public int getIconCacheBytes(int tier) {
        switch (tier) {
            case TIER_2GB: return 6 * 1024 * 1024;
            case TIER_4GB: return 14 * 1024 * 1024;
            case TIER_6GB: return 24 * 1024 * 1024;
            case TIER_8GB: return 40 * 1024 * 1024;
            default: return 14 * 1024 * 1024;
        }
    }

    /** Worker threads for async icon liquid-glass rendering */
    public int getWorkerThreadCount(int tier) {
        int cores = Math.max(1, Runtime.getRuntime().availableProcessors());
        switch (tier) {
            case TIER_2GB: return 1;
            case TIER_4GB: return Math.min(2, cores);
            case TIER_6GB: return Math.min(3, cores);
            case TIER_8GB: return Math.min(4, cores);
            default: return 2;
        }
    }

    /** Max ambient 5D floating glass bokeh particles */
    public int getParticleCount(int tier) {
        switch (tier) {
            case TIER_2GB: return 10;
            case TIER_4GB: return 18;
            case TIER_6GB: return 28;
            case TIER_8GB: return 38;
            default: return 18;
        }
    }

    /** Multiplier for micro-droplets on each icon */
    public float getDropletDensityMultiplier(int tier) {
        switch (tier) {
            case TIER_2GB: return 0.55f;
            case TIER_4GB: return 0.85f;
            case TIER_6GB: return 1.0f;
            case TIER_8GB: return 1.25f;
            default: return 0.85f;
        }
    }

    /** Wallpaper downsample factor before blur pass */
    public int getWallpaperBlurScaleDivisor(int tier) {
        switch (tier) {
            case TIER_2GB: return 8;
            case TIER_4GB: return 6;
            case TIER_6GB: return 4;
            case TIER_8GB: return 3;
            default: return 6;
        }
    }

    public boolean is64BitProcess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return android.os.Process.is64Bit();
        }
        String abi = Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0
                ? Build.SUPPORTED_ABIS[0] : "";
        return abi.contains("64");
    }

    public String getAbiSupportLabel() {
        return "Universal 32-bit & 64-bit (ARMv7, ARM64, x86, x86_64)";
    }
}

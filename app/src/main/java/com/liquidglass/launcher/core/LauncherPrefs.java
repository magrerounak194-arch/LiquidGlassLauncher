package com.liquidglass.launcher.core;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Type-safe persistent preferences for Liquid Glass Launcher.
 */
public class LauncherPrefs {
    public static final String PREF_NAME = "liquid_glass_prefs";

    // Icon shape modes
    public static final int SHAPE_PURE_SILHOUETTE = 0; // Zero BG, exact contour (default!)
    public static final int SHAPE_LIQUID_SPHERE = 1;   // Round liquid glass sphere like Chrome photo
    public static final int SHAPE_NATURAL_CRYSTAL = 2; // Soft rounded crystal without outer plate

    // Droplet presets
    public static final int DROPLETS_OFF = 0;
    public static final int DROPLETS_SUBTLE = 1;
    public static final int DROPLETS_EXACT_PHOTO = 2;
    public static final int DROPLETS_HEAVY_RAIN = 3;

    // Depth modes
    public static final int DEPTH_OFF = 0;
    public static final int DEPTH_3D = 1;
    public static final int DEPTH_4D = 2;
    public static final int DEPTH_5D = 3;

    // Page animations
    public static final int ANIM_LIQUID_DEPTH_5D = 0;
    public static final int ANIM_3D_CUBE = 1;
    public static final int ANIM_CAROUSEL = 2;
    public static final int ANIM_STACK = 3;
    public static final int ANIM_ZOOM_FLIP = 4;
    public static final int ANIM_ACCORDION = 5;
    public static final int ANIM_CLASSIC = 6;

    // App launch animations
    public static final int LAUNCH_ANIM_SPRING_ZOOM = 0;
    public static final int LAUNCH_ANIM_GLASS_FADE = 1;
    public static final int LAUNCH_ANIM_3D_POP = 2;
    public static final int LAUNCH_ANIM_MINIMAL = 3;

    // Clock styles
    public static final int CLOCK_LIQUID_DIGITAL = 0;
    public static final int CLOCK_MINIMAL_THIN = 1;
    public static final int CLOCK_BOLD_CRYSTAL = 2;
    public static final int CLOCK_ANALOG_ORB = 3;
    public static final int CLOCK_HIDDEN = 4;

    // Clock format
    public static final int CLOCK_FMT_AUTO = 0;
    public static final int CLOCK_FMT_12H = 1;
    public static final int CLOCK_FMT_24H = 2;

    // Wallpaper modes
    public static final int WP_SYSTEM = 0;
    public static final int WP_CUSTOM_PHOTO = 1;
    public static final int WP_PRESET_OCEAN = 2;
    public static final int WP_PRESET_AURORA = 3;
    public static final int WP_PRESET_SUNSET = 4;
    public static final int WP_PRESET_OBSIDIAN = 5;

    // Sort modes
    public static final int SORT_CUSTOM = 0;
    public static final int SORT_AZ = 1;
    public static final int SORT_SYSTEM_LAST = 2;
    public static final int SORT_RECENT = 3;

    // Icon Themes (transforms every system & installed app icon style!)
    public static final int THEME_CRYSTAL_CLEAR = 0;    // Exact reference photo liquid glass
    public static final int THEME_AQUA_FROST = 1;       // Cool icy cyan frosted glass
    public static final int THEME_OBSIDIAN_DARK = 2;    // Sleek smoked dark AMOLED glass
    public static final int THEME_NEON_PRISM = 3;       // Iridescent cyan/magenta neon rim
    public static final int THEME_ROSE_GOLD = 4;        // Warm champagne rose-gold crystal
    public static final int THEME_EMERALD_DEW = 5;      // Lush emerald/jade translucent glass
    public static final int THEME_PURE_TRANSPARENT = 6;      // Ultra-see-through ghost glass
    public static final int THEME_CHROME_3D_COIN = 7;        // 3D extruded chrome metallic coin
    public static final int THEME_MARBLE_CHROME_MEDALLION = 8; // Glossy veined marble + chrome bezel

    public static final String[] ICON_THEME_NAMES = new String[]{
            "Crystal Clear (Photo Style)",
            "Aqua Frost Glass",
            "Obsidian Dark Glass",
            "Neon Prism 5D",
            "Rose Gold Liquid",
            "Emerald Dew",
            "Pure Transparent Ghost",
            "3D Chrome Metallic Coin",
            "Marble Chrome Medallion"
    };

    // Lock screen wallpaper source
    public static final int LOCK_WP_SAME_AS_HOME = 0;
    public static final int LOCK_WP_CUSTOM_PHOTO = 1;
    public static final int LOCK_WP_PRESET_OCEAN = 2;
    public static final int LOCK_WP_PRESET_AURORA = 3;
    public static final int LOCK_WP_PRESET_SUNSET = 4;
    public static final int LOCK_WP_PRESET_OBSIDIAN = 5;

    // Bump when icon shader changes so old cached icons auto-rebuild cleanly on upgrade!
    public static final int ICON_ENGINE_VERSION = 3;

    private final SharedPreferences sp;

    public LauncherPrefs(Context context) {
        this.sp = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        ensureIconEngineMigrated();
    }

    private void ensureIconEngineMigrated() {
        int saved = sp.getInt("icon_engine_ver", 1);
        if (saved < ICON_ENGINE_VERSION) {
            sp.edit()
                    .putInt("icon_engine_ver", ICON_ENGINE_VERSION)
                    .putBoolean("strip_flat_bg", true)
                    .putInt("icon_cache_ver", sp.getInt("icon_cache_ver", 1) + 1)
                    .apply();
        }
    }

    public SharedPreferences raw() {
        return sp;
    }

    // --- Icon settings ---
    public int getIconTheme() { return clamp(sp.getInt("icon_theme", THEME_CRYSTAL_CLEAR), 0, 8); }
    public void setIconTheme(int v) { sp.edit().putInt("icon_theme", clamp(v, 0, 8)).apply(); bumpIconVersion(); }

    public int getIconShape() { return sp.getInt("icon_shape", SHAPE_PURE_SILHOUETTE); }
    public void setIconShape(int v) { sp.edit().putInt("icon_shape", v).apply(); bumpIconVersion(); }

    public boolean isStripFlatBg() { return sp.getBoolean("strip_flat_bg", true); }
    public void setStripFlatBg(boolean v) { sp.edit().putBoolean("strip_flat_bg", v).apply(); bumpIconVersion(); }

    public int getDropletStyle() { return sp.getInt("droplet_style", DROPLETS_EXACT_PHOTO); }
    public void setDropletStyle(int v) { sp.edit().putInt("droplet_style", v).apply(); bumpIconVersion(); }

    /** 0..100 glass transparency level (default 14 = rich translucent crystal like reference photo) */
    public int getGlassTransparency() { return sp.getInt("glass_transparency", 14); }
    public void setGlassTransparency(int v) { sp.edit().putInt("glass_transparency", clamp(v, 0, 55)).apply(); bumpIconVersion(); }

    /** 0..100 glossy specular reflection intensity */
    public int getGlassGloss() { return sp.getInt("glass_gloss", 92); }
    public void setGlassGloss(int v) { sp.edit().putInt("glass_gloss", clamp(v, 20, 100)).apply(); bumpIconVersion(); }

    /** 48..76 dp logical icon size */
    public int getIconSizeDp() { return sp.getInt("icon_size_dp", 60); }
    public void setIconSizeDp(int v) { sp.edit().putInt("icon_size_dp", clamp(v, 44, 78)).apply(); }

    public int getGridCols() { return clamp(sp.getInt("grid_cols", 4), 3, 6); }
    public void setGridCols(int v) { sp.edit().putInt("grid_cols", clamp(v, 3, 6)).apply(); }

    public int getGridRows() { return clamp(sp.getInt("grid_rows", 5), 3, 7); }
    public void setGridRows(int v) { sp.edit().putInt("grid_rows", clamp(v, 3, 7)).apply(); }

    public boolean isShowLabels() { return sp.getBoolean("show_labels", true); }
    public void setShowLabels(boolean v) { sp.edit().putBoolean("show_labels", v).apply(); }

    public boolean isShowDock() { return sp.getBoolean("show_dock", true); }
    public void setShowDock(boolean v) { sp.edit().putBoolean("show_dock", v).apply(); }

    public int getSortMode() { return sp.getInt("sort_mode", SORT_CUSTOM); }
    public void setSortMode(int v) { sp.edit().putInt("sort_mode", v).apply(); }

    public int getIconCacheVersion() { return sp.getInt("icon_cache_ver", 1); }
    public void bumpIconVersion() {
        sp.edit().putInt("icon_cache_ver", getIconCacheVersion() + 1).apply();
    }

    // --- Depth settings (3D / 4D / 5D) ---
    public int getDepthMode() { return sp.getInt("depth_mode", DEPTH_5D); }
    public void setDepthMode(int v) { sp.edit().putInt("depth_mode", clamp(v, 0, 3)).apply(); }

    public int getDepthStrength() { return sp.getInt("depth_strength", 72); }
    public void setDepthStrength(int v) { sp.edit().putInt("depth_strength", clamp(v, 0, 100)).apply(); }

    public boolean isSheenEnabled() { return sp.getBoolean("sheen_enabled", true); }
    public void setSheenEnabled(boolean v) { sp.edit().putBoolean("sheen_enabled", v).apply(); }

    public boolean isParticlesEnabled() { return sp.getBoolean("particles_enabled", true); }
    public void setParticlesEnabled(boolean v) { sp.edit().putBoolean("particles_enabled", v).apply(); }

    public boolean isScrollDepthEnabled() { return sp.getBoolean("scroll_depth_enabled", true); }
    public void setScrollDepthEnabled(boolean v) { sp.edit().putBoolean("scroll_depth_enabled", v).apply(); }

    // --- Animations ---
    public int getPageAnimation() { return sp.getInt("page_anim", ANIM_LIQUID_DEPTH_5D); }
    public void setPageAnimation(int v) { sp.edit().putInt("page_anim", clamp(v, 0, 6)).apply(); }

    public int getLaunchAnimation() { return sp.getInt("launch_anim", LAUNCH_ANIM_SPRING_ZOOM); }
    public void setLaunchAnimation(int v) { sp.edit().putInt("launch_anim", clamp(v, 0, 3)).apply(); }

    public boolean isHapticEnabled() { return sp.getBoolean("haptic_enabled", true); }
    public void setHapticEnabled(boolean v) { sp.edit().putBoolean("haptic_enabled", v).apply(); }

    // --- Clock ---
    public int getClockStyle() { return sp.getInt("clock_style", CLOCK_LIQUID_DIGITAL); }
    public void setClockStyle(int v) { sp.edit().putInt("clock_style", clamp(v, 0, 4)).apply(); }

    public int getClockSizePct() { return sp.getInt("clock_size_pct", 100); }
    public void setClockSizePct(int v) { sp.edit().putInt("clock_size_pct", clamp(v, 65, 140)).apply(); }

    public int getClockFormat() { return sp.getInt("clock_format", CLOCK_FMT_AUTO); }
    public void setClockFormat(int v) { sp.edit().putInt("clock_format", clamp(v, 0, 2)).apply(); }

    public boolean isClockDroplets() { return sp.getBoolean("clock_droplets", true); }
    public void setClockDroplets(boolean v) { sp.edit().putBoolean("clock_droplets", v).apply(); }

    public boolean isClockShowDatePill() { return sp.getBoolean("clock_date_pill", true); }
    public void setClockShowDatePill(boolean v) { sp.edit().putBoolean("clock_date_pill", v).apply(); }

    /** 0..100 frosted glass blur inside liquid-glass water-drop clock numerals */
    public int getClockBlur() { return sp.getInt("clock_blur", 75); }
    public void setClockBlur(int v) { sp.edit().putInt("clock_blur", clamp(v, 0, 100)).apply(); }

    // --- Home Wallpaper & Depth ---
    public int getWallpaperMode() { return sp.getInt("wp_mode", WP_PRESET_OCEAN); }
    public void setWallpaperMode(int v) { sp.edit().putInt("wp_mode", clamp(v, 0, 5)).apply(); }

    public int getWallpaperParallax() { return sp.getInt("wp_parallax", 70); }
    public void setWallpaperParallax(int v) { sp.edit().putInt("wp_parallax", clamp(v, 0, 100)).apply(); }

    public int getBlurStrength() { return sp.getInt("wp_blur", 12); }
    public void setBlurStrength(int v) { sp.edit().putInt("wp_blur", clamp(v, 0, 100)).apply(); }

    public int getWallpaperDim() { return sp.getInt("wp_dim", 12); }
    public void setWallpaperDim(int v) { sp.edit().putInt("wp_dim", clamp(v, 0, 65)).apply(); }

    public String getCustomWallpaperPath() { return sp.getString("wp_custom_path", ""); }
    public void setCustomWallpaperPath(String path) { sp.edit().putString("wp_custom_path", path != null ? path : "").apply(); }

    public int getWallpaperVersion() { return sp.getInt("wp_ver", 1); }
    public void bumpWallpaperVersion() {
        sp.edit().putInt("wp_ver", getWallpaperVersion() + 1).apply();
    }

    // --- Lock Screen Custom Depth Wallpaper ---
    public int getLockWallpaperMode() { return clamp(sp.getInt("lock_wp_mode", LOCK_WP_SAME_AS_HOME), 0, 5); }
    public void setLockWallpaperMode(int v) { sp.edit().putInt("lock_wp_mode", clamp(v, 0, 5)).apply(); bumpLockWallpaperVersion(); }

    public int getLockParallax() { return clamp(sp.getInt("lock_wp_parallax", 80), 0, 100); }
    public void setLockParallax(int v) { sp.edit().putInt("lock_wp_parallax", clamp(v, 0, 100)).apply(); bumpLockWallpaperVersion(); }

    public int getLockBlur() { return clamp(sp.getInt("lock_wp_blur", 18), 0, 100); }
    public void setLockBlur(int v) { sp.edit().putInt("lock_wp_blur", clamp(v, 0, 100)).apply(); bumpLockWallpaperVersion(); }

    public int getLockDim() { return clamp(sp.getInt("lock_wp_dim", 14), 0, 65); }
    public void setLockDim(int v) { sp.edit().putInt("lock_wp_dim", clamp(v, 0, 65)).apply(); bumpLockWallpaperVersion(); }

    public boolean isLockDroplets() { return sp.getBoolean("lock_wp_droplets", true); }
    public void setLockDroplets(boolean v) { sp.edit().putBoolean("lock_wp_droplets", v).apply(); bumpLockWallpaperVersion(); }

    public int getLockWallpaperVersion() { return sp.getInt("lock_wp_ver", 1); }
    public void bumpLockWallpaperVersion() {
        sp.edit().putInt("lock_wp_ver", getLockWallpaperVersion() + 1).apply();
    }

    // --- RAM / Optimization ---
    public int getRamTierOverride() { return sp.getInt("ram_tier_override", DeviceOptimizer.TIER_AUTO); }
    public void setRamTierOverride(int v) { sp.edit().putInt("ram_tier_override", clamp(v, 0, 4)).apply(); bumpIconVersion(); }

    // --- Hidden apps ---
    public Set<String> getHiddenApps() {
        Set<String> s = sp.getStringSet("hidden_apps", null);
        return s != null ? new HashSet<>(s) : new HashSet<String>();
    }
    public void setHiddenApps(Set<String> set) {
        sp.edit().putStringSet("hidden_apps", set != null ? new HashSet<>(set) : Collections.<String>emptySet()).apply();
    }

    // --- Custom app order & dock ---
    public String getCustomOrderCsv() { return sp.getString("custom_order_csv", ""); }
    public void setCustomOrderCsv(String csv) { sp.edit().putString("custom_order_csv", csv != null ? csv : "").apply(); }

    public String getDockOrderCsv() { return sp.getString("dock_order_csv", ""); }
    public void setDockOrderCsv(String csv) { sp.edit().putString("dock_order_csv", csv != null ? csv : "").apply(); }

    public void resetLayoutOnly() {
        sp.edit().remove("custom_order_csv").remove("dock_order_csv").apply();
    }

    public void resetAll() {
        sp.edit().clear().apply();
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}

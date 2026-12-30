package com.liquidglass.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.liquidglass.launcher.core.AppRepository;
import com.liquidglass.launcher.core.CrashGuard;
import com.liquidglass.launcher.core.DeviceOptimizer;
import com.liquidglass.launcher.core.LauncherPrefs;
import com.liquidglass.launcher.core.WallpaperHelper;
import com.liquidglass.launcher.model.AppInfo;
import com.liquidglass.launcher.wallpaper.LiquidDepthWallpaperService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;

/**
 * Sleek translucent Liquid Glass Settings screen covering every launcher feature:
 * 7 Icon Themes, White-BG Removal, Water Droplets, 3D/4D/5D Depth, Blurred Water-Drop Clock,
 * Custom Home & Lock Screen Live Depth Wallpapers, Animations, RAM Optimizer, and Hidden Apps.
 */
public class SettingsActivity extends Activity {
    private static final int REQ_PICK_WALLPAPER = 401;
    private static final int REQ_SET_HOME_ROLE = 402;
    private static final int REQ_PICK_LOCK_WALLPAPER = 403;

    private LauncherPrefs prefs;
    private DeviceOptimizer optimizer;
    private AppRepository repository;
    private LinearLayout contentColumn;
    private float d;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashGuard.install(this);
        d = getResources().getDisplayMetrics().density;

        LauncherApp app = LauncherApp.get();
        prefs = app != null ? app.getPrefs() : new LauncherPrefs(this);
        optimizer = app != null ? app.getOptimizer() : new DeviceOptimizer(this);
        repository = app != null ? app.getRepository() : new AppRepository(this, prefs, optimizer);

        try {
            Window w = getWindow();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                w.setStatusBarColor(0xE6050B16);
                w.setNavigationBarColor(0xF2050B16);
            }
        } catch (Throwable ignored) {}

        rebuildSettingsUi();
    }

    private void rebuildSettingsUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF060D1B);

        contentColumn = new LinearLayout(this);
        contentColumn.setOrientation(LinearLayout.VERTICAL);
        contentColumn.setPadding(dp(16), dp(22), dp(16), dp(42));

        // Top Header Bar
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(2), dp(4), dp(2), dp(16));

        TextView backBtn = new TextView(this);
        backBtn.setText("←");
        backBtn.setTextColor(0xFFFFFFFF);
        backBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        backBtn.setPadding(dp(4), dp(4), dp(14), dp(4));
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        header.addView(backBtn);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("Liquid Glass Settings");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        TextView sub = new TextView(this);
        sub.setText("5D Crystal Depth • Borderless • No App Drawer");
        sub.setTextColor(0xAA7CE8FF);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        titleCol.addView(title);
        titleCol.addView(sub);
        header.addView(titleCol);
        contentColumn.addView(header);

        // --- QUICK STATUS & DEFAULT LAUNCHER ---
        LinearLayout statusCard = makeGlassCard();
        addActionRow(statusCard, "Set as Default Home Launcher",
                "Tap to make Liquid Glass your permanent Home screen",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        promptDefaultLauncher();
                    }
                });
        addDivider(statusCard);
        String activeTierLabel = DeviceOptimizer.getTierName(optimizer.getActiveTier(prefs));
        addInfoRow(statusCard, "RAM Optimizer",
                optimizer.getDetectedRamSummary() + "  •  Active: " + activeTierLabel);
        addDivider(statusCard);
        addChoiceRow(statusCard, "Performance Profile (RAM Tier)",
                new String[]{"Auto Detect", "2GB Lite", "4GB Balanced", "6GB Smooth", "8GB+ Ultra"},
                prefs.getRamTierOverride(),
                new OnChoiceListener() {
                    @Override
                    public void onSelected(int idx) {
                        prefs.setRamTierOverride(idx);
                        repository.rebuildCacheAndPoolIfNeeded();
                        repository.clearIconCache();
                        rebuildSettingsUi();
                    }
                });
        contentColumn.addView(statusCard);

        // --- LIQUID GLASS ICONS ---
        addSectionTitle("LIQUID GLASS ICONS & THEMES (ZERO BG)");
        LinearLayout iconCard = makeGlassCard();
        addChoiceRow(iconCard, "Icon Theme (7 Styles)",
                LauncherPrefs.ICON_THEME_NAMES,
                prefs.getIconTheme(),
                new OnChoiceListener() {
                    @Override
                    public void onSelected(int idx) {
                        prefs.setIconTheme(idx);
                        repository.clearIconCache();
                        Toast.makeText(SettingsActivity.this,
                                "Theme applied: " + LauncherPrefs.ICON_THEME_NAMES[idx],
                                Toast.LENGTH_SHORT).show();
                        rebuildSettingsUi();
                    }
                });
        addDivider(iconCard);
        addChoiceRow(iconCard, "Icon Glass Shape",
                new String[]{"Pure Silhouette (Zero BG)", "Liquid Sphere (Chrome Style)", "Natural Crystal"},
                prefs.getIconShape(),
                new OnChoiceListener() {
                    @Override
                    public void onSelected(int idx) {
                        prefs.setIconShape(idx);
                        rebuildSettingsUi();
                    }
                });
        addDivider(iconCard);
        addSwitchRow(iconCard, "Remove Flat White/Solid BG",
                "Strips plain outer plates so icons float cleanly",
                prefs.isStripFlatBg(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        prefs.setStripFlatBg(isChecked);
                    }
                });
        addDivider(iconCard);
        addChoiceRow(iconCard, "Water Droplets Style",
                new String[]{"Off (Clean Glass)", "Subtle Dew", "Exact Photo Droplets", "Heavy Rain"},
                prefs.getDropletStyle(),
                new OnChoiceListener() {
                    @Override
                    public void onSelected(int idx) {
                        prefs.setDropletStyle(idx);
                        rebuildSettingsUi();
                    }
                });
        addDivider(iconCard);
        addSliderRow(iconCard, "Glass Transparency", prefs.getGlassTransparency(), 0, 50, "%",
                new OnSliderListener() {
                    @Override
                    public void onFinalValue(int v) {
                        prefs.setGlassTransparency(v);
                    }
                });
        addDivider(iconCard);
        addSliderRow(iconCard, "3D Dome Gloss & Specular Sheen", prefs.getGlassGloss(), 20, 100, "%",
                new OnSliderListener() {
                    @Override
                    public void onFinalValue(int v) {
                        prefs.setGlassGloss(v);
                    }
                });
        addDivider(iconCard);
        addSliderRow(iconCard, "Icon Size", prefs.getIconSizeDp(), 46, 76, " dp",
                new OnSliderListener() {
                    @Override
                    public void onFinalValue(int v) {
                        prefs.setIconSizeDp(v);
                    }
                });
        addDivider(iconCard);
        String[] gridLabels = {"4 × 5", "4 × 6", "5 × 5", "5 × 6", "3 × 5"};
        int curGridIdx = gridIndex(prefs.getGridCols(), prefs.getGridRows());
        addChoiceRow(iconCard, "Home Grid Layout", gridLabels, curGridIdx,
                new OnChoiceListener() {
                    @Override
                    public void onSelected(int idx) {
                        int[][] opts = {{4, 5}, {4, 6}, {5, 5}, {5, 6}, {3, 5}};
                        prefs.setGridCols(opts[idx][0]);
                        prefs.setGridRows(opts[idx][1]);
                        rebuildSettingsUi();
                    }
                });
        addDivider(iconCard);
        addChoiceRow(iconCard, "Home App Order / Sort",
                new String[]{"Custom Order", "A – Z", "Installed First", "Recently Updated"},
                prefs.getSortMode(),
                new OnChoiceListener() {
                    @Override
                    public void onSelected(int idx) {
                        prefs.setSortMode(idx);
                        rebuildSettingsUi();
                    }
                });
        addDivider(iconCard);
        addSwitchRow(iconCard, "Show App Names", "Clean text labels beneath floating icons",
                prefs.isShowLabels(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        prefs.setShowLabels(checked);
                    }
                });
        addDivider(iconCard);
        addSwitchRow(iconCard, "Show Bottom Dock", "Borderless floating dock for favorite apps",
                prefs.isShowDock(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        prefs.setShowDock(checked);
                    }
                });
        contentColumn.addView(iconCard);

        // --- 3D / 4D / 5D DEPTH EFFECTS ---
        addSectionTitle("3D / 4D / 5D DEPTH EFFECTS");
        LinearLayout depthCard = makeGlassCard();
        addChoiceRow(depthCard, "Depth Mode",
                new String[]{"Off", "3D Perspective Tilt", "4D Multi-Plane Parallax", "5D Full Depth + Caustics"},
                prefs.getDepthMode(),
                new OnChoiceListener() {
                    @Override
                    public void onSelected(int idx) {
                        prefs.setDepthMode(idx);
                        rebuildSettingsUi();
                    }
                });
        addDivider(depthCard);
        addSliderRow(depthCard, "Depth Tilt Strength", prefs.getDepthStrength(), 0, 100, "%",
                new OnSliderListener() {
                    @Override
                    public void onFinalValue(int v) {
                        prefs.setDepthStrength(v);
                    }
                });
        addDivider(depthCard);
        addSwitchRow(depthCard, "5D Dynamic Light Sheen", "Moving light reflection reacts to tilt & swipe",
                prefs.isSheenEnabled(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        prefs.setSheenEnabled(checked);
                    }
                });
        addDivider(depthCard);
        addSwitchRow(depthCard, "5D Floating Dew Particles", "Translucent ambient glass bokeh bubbles",
                prefs.isParticlesEnabled(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        prefs.setParticlesEnabled(checked);
                    }
                });
        addDivider(depthCard);
        addSwitchRow(depthCard, "Scroll-Linked Depth", "Parallax shifts smoothly while sliding pages",
                prefs.isScrollDepthEnabled(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        prefs.setScrollDepthEnabled(checked);
                    }
                });
        contentColumn.addView(depthCard);

        // --- ANIMATIONS & TOUCH ---
        addSectionTitle("ANIMATIONS & EFFECTS");
        LinearLayout animCard = makeGlassCard();
        addChoiceRow(animCard, "Page Sliding Animation",
                new String[]{"Liquid Depth 5D", "3D Glass Cube", "Carousel Arc", "Stack Depth", "Zoom Flip", "Accordion", "Classic Smooth"},
                prefs.getPageAnimation(),
                new OnChoiceListener() {
                    @Override
                    public void onSelected(int idx) {
                        prefs.setPageAnimation(idx);
                        rebuildSettingsUi();
                    }
                });
        addDivider(animCard);
        addChoiceRow(animCard, "App Open / Close Animation",
                new String[]{"Liquid Zoom Spring", "Glass Fade", "3D Pop", "Instant / Minimal"},
                prefs.getLaunchAnimation(),
                new OnChoiceListener() {
                    @Override
                    public void onSelected(int idx) {
                        prefs.setLaunchAnimation(idx);
                        rebuildSettingsUi();
                    }
                });
        addDivider(animCard);
        addSwitchRow(animCard, "Haptic Feedback", "Crisp vibration on icon press & long-press",
                prefs.isHapticEnabled(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        prefs.setHapticEnabled(checked);
                    }
                });
        contentColumn.addView(animCard);

        // --- TRANSPARENT LIQUID GLASS CLOCK ---
        addSectionTitle("TRANSPARENT LIQUID GLASS CLOCK");
        LinearLayout clockCard = makeGlassCard();
        addChoiceRow(clockCard, "Clock Style",
                new String[]{"Liquid Glass Digital", "Minimal Thin Glass", "Bold Crystal Glass", "Liquid Analog Orb", "Hidden"},
                prefs.getClockStyle(),
                new OnChoiceListener() {
                    @Override
                    public void onSelected(int idx) {
                        prefs.setClockStyle(idx);
                        rebuildSettingsUi();
                    }
                });
        addDivider(clockCard);
        addSliderRow(clockCard, "Clock Size", prefs.getClockSizePct(), 65, 135, "%",
                new OnSliderListener() {
                    @Override
                    public void onFinalValue(int v) {
                        prefs.setClockSizePct(v);
                    }
                });
        addDivider(clockCard);
        addSliderRow(clockCard, "Water-Drop Glass Blur", prefs.getClockBlur(), 0, 100, "%",
                new OnSliderListener() {
                    @Override
                    public void onFinalValue(int v) {
                        prefs.setClockBlur(v);
                    }
                });
        addDivider(clockCard);
        addChoiceRow(clockCard, "Time Format",
                new String[]{"System Auto", "12-Hour", "24-Hour"},
                prefs.getClockFormat(),
                new OnChoiceListener() {
                    @Override
                    public void onSelected(int idx) {
                        prefs.setClockFormat(idx);
                        rebuildSettingsUi();
                    }
                });
        addDivider(clockCard);
        addSwitchRow(clockCard, "Clock Water Droplets", "Dew glints & curved glass shine on digits",
                prefs.isClockDroplets(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        prefs.setClockDroplets(checked);
                    }
                });
        addDivider(clockCard);
        addSwitchRow(clockCard, "Date & Battery Glass Pill", "Minimal translucent pill below the clock",
                prefs.isClockShowDatePill(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        prefs.setClockShowDatePill(checked);
                    }
                });
        contentColumn.addView(clockCard);

        // --- CUSTOM WALLPAPER & DEPTH ---
        addSectionTitle("CUSTOM WALLPAPER & DEPTH EFFECTS");
        LinearLayout wpCard = makeGlassCard();
        addChoiceRow(wpCard, "Wallpaper Source",
                new String[]{
                        "System Live / Current Wallpaper",
                        "Custom Photo (Gallery)",
                        "Preset: Midnight Ocean Glass",
                        "Preset: Emerald Aurora",
                        "Preset: Sunset Prism",
                        "Preset: Obsidian Crystal"
                },
                prefs.getWallpaperMode(),
                new OnChoiceListener() {
                    @Override
                    public void onSelected(int idx) {
                        if (idx == LauncherPrefs.WP_CUSTOM_PHOTO) {
                            openWallpaperPicker();
                        } else {
                            prefs.setWallpaperMode(idx);
                            prefs.bumpWallpaperVersion();
                            rebuildSettingsUi();
                        }
                    }
                });
        addDivider(wpCard);
        addActionRow(wpCard, "Pick Custom Photo from Gallery",
                "Apply any image with 3D/4D/5D depth & parallax",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openWallpaperPicker();
                    }
                });
        addDivider(wpCard);
        addSliderRow(wpCard, "Wallpaper Depth Parallax", prefs.getWallpaperParallax(), 0, 100, "%",
                new OnSliderListener() {
                    @Override
                    public void onFinalValue(int v) {
                        prefs.setWallpaperParallax(v);
                    }
                });
        addDivider(wpCard);
        addSliderRow(wpCard, "Wallpaper Glass Blur", prefs.getBlurStrength(), 0, 100, "%",
                new OnSliderListener() {
                    @Override
                    public void onFinalValue(int v) {
                        prefs.setBlurStrength(v);
                        prefs.bumpWallpaperVersion();
                    }
                });
        addDivider(wpCard);
        addSliderRow(wpCard, "Wallpaper Dim / Contrast", prefs.getWallpaperDim(), 0, 60, "%",
                new OnSliderListener() {
                    @Override
                    public void onFinalValue(int v) {
                        prefs.setWallpaperDim(v);
                    }
                });
        addDivider(wpCard);
        addActionRow(wpCard, "Set as System Lock/Home Wallpaper",
                "Saves current preset/custom wallpaper to Android system",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        applyToSystemWallpaper();
                    }
                });
        contentColumn.addView(wpCard);

        // --- LOCK SCREEN CUSTOM DEPTH WALLPAPER ---
        addSectionTitle("LOCK SCREEN CUSTOM DEPTH WALLPAPER");
        LinearLayout lockCard = makeGlassCard();
        addChoiceRow(lockCard, "Lock Wallpaper Source",
                new String[]{
                        "Same as Home Wallpaper",
                        "Custom Lock Screen Photo (Gallery)",
                        "Preset: Midnight Ocean Glass",
                        "Preset: Emerald Aurora",
                        "Preset: Sunset Prism",
                        "Preset: Obsidian Crystal"
                },
                prefs.getLockWallpaperMode(),
                new OnChoiceListener() {
                    @Override
                    public void onSelected(int idx) {
                        if (idx == LauncherPrefs.LOCK_WP_CUSTOM_PHOTO) {
                            openLockWallpaperPicker();
                        } else {
                            prefs.setLockWallpaperMode(idx);
                            rebuildSettingsUi();
                        }
                    }
                });
        addDivider(lockCard);
        addActionRow(lockCard, "Pick Custom Lock Screen Photo",
                "Use a separate photo for Lock Screen with live depth",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openLockWallpaperPicker();
                    }
                });
        addDivider(lockCard);
        addSliderRow(lockCard, "Lock Depth Parallax", prefs.getLockParallax(), 0, 100, "%",
                new OnSliderListener() {
                    @Override
                    public void onFinalValue(int v) {
                        prefs.setLockParallax(v);
                    }
                });
        addDivider(lockCard);
        addSliderRow(lockCard, "Lock Glass Blur", prefs.getLockBlur(), 0, 100, "%",
                new OnSliderListener() {
                    @Override
                    public void onFinalValue(int v) {
                        prefs.setLockBlur(v);
                    }
                });
        addDivider(lockCard);
        addSliderRow(lockCard, "Lock Dim / Contrast", prefs.getLockDim(), 0, 60, "%",
                new OnSliderListener() {
                    @Override
                    public void onFinalValue(int v) {
                        prefs.setLockDim(v);
                    }
                });
        addDivider(lockCard);
        addSwitchRow(lockCard, "Lock Screen Water Droplets", "Floating translucent dew & depth sheen",
                prefs.isLockDroplets(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        prefs.setLockDroplets(checked);
                    }
                });
        addDivider(lockCard);
        addActionRow(lockCard, "Preview Live Lock Screen",
                "Test blurred water-drop clock & live tilt depth effect",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(SettingsActivity.this, LockPreviewActivity.class));
                    }
                });
        addDivider(lockCard);
        addActionRow(lockCard, "Set Live Depth Wallpaper (Home + Lock)",
                "Activates real tilt-reactive 5D depth wallpaper on Lock Screen",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openLiveWallpaperPicker();
                    }
                });
        addDivider(lockCard);
        addActionRow(lockCard, "Apply Custom Depth to Lock Screen Only",
                "Sets depth-blurred droplet photo directly as Lock Screen wallpaper",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        applyLockWallpaperStatic();
                    }
                });
        contentColumn.addView(lockCard);

        // --- APPS & MAINTENANCE ---
        addSectionTitle("APPS, CACHE & DIAGNOSTICS");
        LinearLayout sysCard = makeGlassCard();
        addActionRow(sysCard, "Manage Hidden Apps",
                prefs.getHiddenApps().size() + " app(s) hidden from home screen",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showHiddenAppsDialog();
                    }
                });
        addDivider(sysCard);
        addActionRow(sysCard, "Clear & Rebuild Icon Cache",
                repository.getCachedIconCount() + " liquid glass icon(s) cached in memory",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        repository.clearIconCache();
                        prefs.bumpIconVersion();
                        Toast.makeText(SettingsActivity.this, "Icon cache cleared! Rebuilding...", Toast.LENGTH_SHORT).show();
                        rebuildSettingsUi();
                    }
                });
        addDivider(sysCard);
        addActionRow(sysCard, "Reset Home Layout & Dock",
                "Restores default icon arrangement without losing settings",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        prefs.resetLayoutOnly();
                        prefs.setSortMode(LauncherPrefs.SORT_CUSTOM);
                        Toast.makeText(SettingsActivity.this, "Home layout reset!", Toast.LENGTH_SHORT).show();
                    }
                });
        addDivider(sysCard);
        addActionRow(sysCard, "Reset All Settings to Default",
                "Restores original liquid glass defaults",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        new AlertDialog.Builder(SettingsActivity.this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                                .setTitle("Reset All Settings?")
                                .setMessage("All preferences will return to optimal liquid glass defaults.")
                                .setPositiveButton("Reset", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        prefs.resetAll();
                                        repository.clearIconCache();
                                        prefs.bumpIconVersion();
                                        prefs.bumpWallpaperVersion();
                                        rebuildSettingsUi();
                                    }
                                })
                                .setNegativeButton("Cancel", null)
                                .show();
                    }
                });
        addDivider(sysCard);
        addActionRow(sysCard, "Crash Guard & Diagnostic Log",
                "Check stability report",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String log = CrashGuard.readLog(SettingsActivity.this);
                        new AlertDialog.Builder(SettingsActivity.this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                                .setTitle("Crash Guard Log")
                                .setMessage(log)
                                .setPositiveButton("OK", null)
                                .setNeutralButton("Clear", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        CrashGuard.clearLog(SettingsActivity.this);
                                    }
                                })
                                .show();
                    }
                });
        addDivider(sysCard);
        addInfoRow(sysCard, "Liquid Glass Launcher v1.1.0",
                optimizer.getAbiSupportLabel() + "\nAndroid 5.0 (API 21) – Android 16 (API 36) • Process: "
                        + (optimizer.is64BitProcess() ? "64-bit" : "32-bit"));
        contentColumn.addView(sysCard);

        scroll.addView(contentColumn);
        setContentView(scroll);
    }

    private void promptDefaultLauncher() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                RoleManager rm = (RoleManager) getSystemService(ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                    Intent intent = rm.createRequestRoleIntent(RoleManager.ROLE_HOME);
                    startActivityForResult(intent, REQ_SET_HOME_ROLE);
                    return;
                }
            }
            Intent intent = new Intent(Settings.ACTION_HOME_SETTINGS);
            startActivity(intent);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Intent.ACTION_MAIN);
                i.addCategory(Intent.CATEGORY_HOME);
                startActivity(i);
            } catch (Throwable ignored) {
                Toast.makeText(this, "Open Android Settings > Apps > Default Home App", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void openWallpaperPicker() {
        try {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("image/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(intent, "Choose Custom Depth Wallpaper"), REQ_PICK_WALLPAPER);
        } catch (Throwable t) {
            Toast.makeText(this, "No gallery app found", Toast.LENGTH_SHORT).show();
        }
    }

    private void openLockWallpaperPicker() {
        try {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("image/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(intent, "Choose Lock Screen Depth Photo"), REQ_PICK_LOCK_WALLPAPER);
        } catch (Throwable t) {
            Toast.makeText(this, "No gallery app found", Toast.LENGTH_SHORT).show();
        }
    }

    private void openLiveWallpaperPicker() {
        try {
            Intent i = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
            i.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    new ComponentName(this, LiquidDepthWallpaperService.class));
            startActivity(i);
            Toast.makeText(this, "Tap 'Set wallpaper' > 'Home and lock screen'", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "Live wallpaper picker unavailable — use 'Apply Custom Depth to Lock Screen Only'", Toast.LENGTH_LONG).show();
        }
    }

    private void applyLockWallpaperStatic() {
        Toast.makeText(this, "Applying depth lock screen wallpaper...", Toast.LENGTH_SHORT).show();
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                final boolean ok = WallpaperHelper.applyLockDepthWallpaper(SettingsActivity.this, prefs, optimizer);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(SettingsActivity.this,
                                ok ? "Lock screen wallpaper updated!" : "Could not update lock wallpaper",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void applyToSystemWallpaper() {
        if (prefs.getWallpaperMode() == LauncherPrefs.WP_SYSTEM) {
            Toast.makeText(this, "Select a preset or custom photo first!", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, "Applying wallpaper...", Toast.LENGTH_SHORT).show();
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                final boolean ok = WallpaperHelper.applyAsSystemWallpaper(SettingsActivity.this, prefs, optimizer);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(SettingsActivity.this,
                                ok ? "System wallpaper updated!" : "Could not update wallpaper",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void showHiddenAppsDialog() {
        List<AppInfo> all = repository.getLastAllApps();
        if (all.isEmpty()) {
            Toast.makeText(this, "No apps loaded yet — visit Home first", Toast.LENGTH_SHORT).show();
            return;
        }
        Collections.sort(all, new Comparator<AppInfo>() {
            @Override
            public int compare(AppInfo a, AppInfo b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        final Set<String> hidden = new HashSet<>(prefs.getHiddenApps());
        final String[] names = new String[all.size()];
        final String[] keys = new String[all.size()];
        final boolean[] checked = new boolean[all.size()];
        for (int i = 0; i < all.size(); i++) {
            names[i] = all.get(i).label;
            keys[i] = all.get(i).key;
            checked[i] = hidden.contains(keys[i]);
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Hidden Apps (checked = hidden)")
                .setMultiChoiceItems(names, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        if (isChecked) hidden.add(keys[which]);
                        else hidden.remove(keys[which]);
                    }
                })
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        prefs.setHiddenApps(hidden);
                        rebuildSettingsUi();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        final int maxSide = optimizer.getActiveTier(prefs) == DeviceOptimizer.TIER_2GB ? 960 : 1440;
        if (requestCode == REQ_PICK_WALLPAPER) {
            Toast.makeText(this, "Processing depth wallpaper...", Toast.LENGTH_SHORT).show();
            Executors.newSingleThreadExecutor().execute(new Runnable() {
                @Override
                public void run() {
                    final boolean ok = WallpaperHelper.saveCustomWallpaperFromUri(SettingsActivity.this, uri, maxSide);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (ok) {
                                prefs.setWallpaperMode(LauncherPrefs.WP_CUSTOM_PHOTO);
                                prefs.bumpWallpaperVersion();
                                Toast.makeText(SettingsActivity.this, "Custom depth wallpaper applied!", Toast.LENGTH_SHORT).show();
                                rebuildSettingsUi();
                            } else {
                                Toast.makeText(SettingsActivity.this, "Failed to load image", Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                }
            });
        } else if (requestCode == REQ_PICK_LOCK_WALLPAPER) {
            Toast.makeText(this, "Processing lock screen photo...", Toast.LENGTH_SHORT).show();
            Executors.newSingleThreadExecutor().execute(new Runnable() {
                @Override
                public void run() {
                    final boolean ok = WallpaperHelper.saveCustomLockWallpaperFromUri(SettingsActivity.this, uri, maxSide);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (ok) {
                                prefs.setLockWallpaperMode(LauncherPrefs.LOCK_WP_CUSTOM_PHOTO);
                                Toast.makeText(SettingsActivity.this, "Lock screen photo saved! Preview or Apply below.", Toast.LENGTH_LONG).show();
                                rebuildSettingsUi();
                            } else {
                                Toast.makeText(SettingsActivity.this, "Failed to load lock image", Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                }
            });
        }
    }

    // --- UI Builder Helpers (pure crystal translucent cards) ---
    private LinearLayout makeGlassCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x281B2C4A);
        bg.setCornerRadius(dp(18));
        bg.setStroke(Math.max(1, dp(1)), 0x389CE4FF);
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        card.setLayoutParams(lp);
        card.setPadding(dp(14), dp(6), dp(14), dp(6));
        return card;
    }

    private void addSectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(0xFF72E2FF);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setLetterSpacing(0.08f);
        tv.setPadding(dp(6), dp(8), dp(6), dp(6));
        contentColumn.addView(tv);
    }

    private void addDivider(LinearLayout parent) {
        View v = new View(this);
        v.setBackgroundColor(0x1EFFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        parent.addView(v, lp);
    }

    private void addInfoRow(LinearLayout parent, String title, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        TextView t = makeTitleText(title);
        TextView v = makeSubText(value);
        row.addView(t);
        row.addView(v);
        parent.addView(row);
    }

    private void addActionRow(LinearLayout parent, String title, String subtitle, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(11));
        row.setOnClickListener(click);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.addView(makeTitleText(title));
        textCol.addView(makeSubText(subtitle));
        row.addView(textCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextColor(0xAA7CE8FF);
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        chevron.setPadding(dp(10), 0, dp(2), 0);
        row.addView(chevron);
        parent.addView(row);
    }

    private void addChoiceRow(LinearLayout parent, final String title, final String[] options,
                              final int currentIdx, final OnChoiceListener listener) {
        String safeLabel = (currentIdx >= 0 && currentIdx < options.length) ? options[currentIdx] : options[0];
        addActionRow(parent, title, safeLabel, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(SettingsActivity.this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(title)
                        .setSingleChoiceItems(options, Math.max(0, Math.min(options.length - 1, currentIdx)),
                                new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        dialog.dismiss();
                                        listener.onSelected(which);
                                    }
                                })
                        .show();
            }
        });
    }

    private void addSwitchRow(LinearLayout parent, String title, String subtitle, boolean checked,
                              CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.addView(makeTitleText(title));
        textCol.addView(makeSubText(subtitle));
        row.addView(textCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final Switch sw = new Switch(this);
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener(listener);
        row.addView(sw);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.setChecked(!sw.isChecked());
            }
        });
        parent.addView(row);
    }

    private void addSliderRow(LinearLayout parent, String title, int value, final int min, int max,
                              final String suffix, final OnSliderListener listener) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(10), 0, dp(8));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(makeTitleText(title), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final TextView valTv = new TextView(this);
        valTv.setText(value + suffix);
        valTv.setTextColor(0xFF72E2FF);
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        valTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        top.addView(valTv);
        box.addView(top);

        SeekBar sb = new SeekBar(this);
        sb.setMax(Math.max(1, max - min));
        sb.setProgress(Math.max(0, value - min));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                valTv.setText((min + progress) + suffix);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                listener.onFinalValue(min + seekBar.getProgress());
            }
        });
        box.addView(sb);
        parent.addView(box);
    }

    private TextView makeTitleText(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(0xF5FFFFFF);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private TextView makeSubText(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(0xA6D2E4F5);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        t.setPadding(0, dp(2), 0, 0);
        return t;
    }

    private int gridIndex(int cols, int rows) {
        if (cols == 4 && rows == 6) return 1;
        if (cols == 5 && rows == 5) return 2;
        if (cols == 5 && rows == 6) return 3;
        if (cols == 3 && rows == 5) return 4;
        return 0;
    }

    private int dp(int v) {
        return Math.round(v * d);
    }

    private interface OnChoiceListener {
        void onSelected(int idx);
    }

    private interface OnSliderListener {
        void onFinalValue(int v);
    }
}

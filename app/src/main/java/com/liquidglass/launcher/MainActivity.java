package com.liquidglass.launcher;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.liquidglass.launcher.core.AppRepository;
import com.liquidglass.launcher.core.CrashGuard;
import com.liquidglass.launcher.core.DeviceOptimizer;
import com.liquidglass.launcher.core.LauncherPrefs;
import com.liquidglass.launcher.core.WallpaperHelper;
import com.liquidglass.launcher.depth.DepthSensorController;
import com.liquidglass.launcher.model.AppInfo;
import com.liquidglass.launcher.ui.DepthWallpaperView;
import com.liquidglass.launcher.ui.DockView;
import com.liquidglass.launcher.ui.HomePagerView;
import com.liquidglass.launcher.ui.LiquidGlassClockView;
import com.liquidglass.launcher.ui.LiquidGlassIconView;
import com.liquidglass.launcher.ui.PageIndicatorView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;

/**
 * Liquid Glass 5D Launcher Home Screen.
 * - ZERO app drawer: all system & installed apps live directly on home screen pages.
 * - Borderless liquid glass icons with water droplets (NO background box/layer).
 * - Transparent liquid glass clock widget.
 * - 3D / 4D / 5D depth effects everywhere (tilt + scroll parallax + dynamic sheen + bokeh).
 * - Crash-safe & RAM-adaptive across 2GB, 4GB, 6GB, and 8GB+ phones.
 */
public class MainActivity extends Activity implements DepthSensorController.Listener {
    private LauncherPrefs prefs;
    private DeviceOptimizer optimizer;
    private AppRepository repository;
    private DepthSensorController sensorController;

    private FrameLayout rootLayout;
    private DepthWallpaperView wallpaperView;
    private LinearLayout foregroundColumn;
    private LiquidGlassClockView clockView;
    private HomePagerView pagerView;
    private PageIndicatorView indicatorView;
    private DockView dockView;

    private final List<AppInfo> currentHomeApps = new ArrayList<>();
    private final List<AppInfo> currentDockApps = new ArrayList<>();
    private final Map<String, List<LiquidGlassIconView>> iconViewMap = new HashMap<>();
    private final List<LiquidGlassIconView> allVisibleIcons = new ArrayList<>();

    private int lastIconVersion = -1;
    private int lastWallpaperVersion = -1;
    private int lastLayoutHash = 0;
    private boolean pkgReceiverRegistered = false;
    private boolean returningFromApp = false;

    private GestureDetector emptyGestureDetector;

    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            reloadApps(false);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashGuard.install(this);

        LauncherApp app = LauncherApp.get();
        prefs = app != null ? app.getPrefs() : new LauncherPrefs(this);
        optimizer = app != null ? app.getOptimizer() : new DeviceOptimizer(this);
        repository = app != null ? app.getRepository() : new AppRepository(this, prefs, optimizer);
        sensorController = new DepthSensorController(this);
        sensorController.setListener(this);

        setupEdgeToEdgeWindow();
        buildUi();
        registerPackageReceiver();

        lastIconVersion = prefs.getIconCacheVersion();
        lastWallpaperVersion = prefs.getWallpaperVersion();
        lastLayoutHash = computeLayoutHash();

        loadWallpaperAsync();
        reloadApps(true);
    }

    private void setupEdgeToEdgeWindow() {
        try {
            Window w = getWindow();
            w.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                w.setStatusBarColor(Color.TRANSPARENT);
                w.setNavigationBarColor(Color.TRANSPARENT);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                w.setNavigationBarContrastEnforced(false);
                w.setStatusBarContrastEnforced(false);
            }
            View decor = w.getDecorView();
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            decor.setSystemUiVisibility(flags);
        } catch (Throwable ignored) {}
    }

    private void buildUi() {
        float d = getResources().getDisplayMetrics().density;
        int statusH = getSystemBarHeight("status_bar_height", Math.round(28 * d));
        int navH = getSystemBarHeight("navigation_bar_height", Math.round(24 * d));

        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(Color.TRANSPARENT);
        rootLayout.setClipChildren(false);
        rootLayout.setClipToPadding(false);

        // Plane 0: Depth Wallpaper + 5D Caustic + Ambient Glass Particles
        wallpaperView = new DepthWallpaperView(this);
        rootLayout.addView(wallpaperView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        // Foreground vertical column (transparent everywhere!)
        foregroundColumn = new LinearLayout(this);
        foregroundColumn.setOrientation(LinearLayout.VERTICAL);
        foregroundColumn.setBackgroundColor(Color.TRANSPARENT);
        foregroundColumn.setClipChildren(false);
        foregroundColumn.setClipToPadding(false);
        foregroundColumn.setPadding(0, statusH + Math.round(10 * d), 0, navH + Math.round(6 * d));

        // Plane 2: Transparent Liquid Glass Clock Widget
        clockView = new LiquidGlassClockView(this);
        clockView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSystemClock();
            }
        });
        clockView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                haptic(v);
                openSettings();
                return true;
            }
        });
        LinearLayout.LayoutParams clockLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clockLp.topMargin = Math.round(4 * d);
        clockLp.bottomMargin = Math.round(6 * d);
        foregroundColumn.addView(clockView, clockLp);

        // Plane 3: Swipeable Home Screen Pages (NO APP DRAWER — ALL apps right here!)
        pagerView = new HomePagerView(this);
        pagerView.setPageListener(new HomePagerView.OnPageListener() {
            @Override
            public void onPageScrolled(int currentPage, float fraction, float totalFraction) {
                indicatorView.setPosition(currentPage, fraction);
                wallpaperView.setScrollFraction(totalFraction);
            }

            @Override
            public void onPageSelected(int page) {
                indicatorView.setPosition(page, 0f);
            }
        });
        LinearLayout.LayoutParams pagerLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        foregroundColumn.addView(pagerView, pagerLp);

        // Minimal Liquid Glass Page Indicator Droplets
        indicatorView = new PageIndicatorView(this);
        LinearLayout.LayoutParams indLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        indLp.topMargin = Math.round(2 * d);
        indLp.bottomMargin = Math.round(4 * d);
        foregroundColumn.addView(indicatorView, indLp);

        // Plane 4: Pure Borderless Floating Dock
        dockView = new DockView(this);
        LinearLayout.LayoutParams dockLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dockLp.bottomMargin = Math.round(4 * d);
        foregroundColumn.addView(dockView, dockLp);

        rootLayout.addView(foregroundColumn, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        // Gesture detector for empty-space double tap (Settings), long press (Quick Menu), swipe down (Notifications)
        emptyGestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                openSettings();
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                haptic(rootLayout);
                showHomeQuickMenu();
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 != null && e2 != null && (e2.getY() - e1.getY()) > 120 * getResources().getDisplayMetrics().density
                        && Math.abs(vy) > Math.abs(vx) * 1.4f) {
                    expandNotifications();
                    return true;
                }
                return false;
            }
        });

        applyPreferencesToViews();
        setContentView(rootLayout);
    }

    private void applyPreferencesToViews() {
        int tier = optimizer.getActiveTier(prefs);
        int wpMode = prefs.getWallpaperMode();
        if (wpMode == LauncherPrefs.WP_SYSTEM) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            wallpaperView.setWallpaperBitmap(null);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
        }

        boolean depthOn = prefs.getDepthMode() != LauncherPrefs.DEPTH_OFF;
        wallpaperView.configure(
                depthOn ? prefs.getWallpaperParallax() / 100f : 0f,
                prefs.getWallpaperDim(),
                prefs.isParticlesEnabled() && prefs.getDepthMode() >= LauncherPrefs.DEPTH_5D,
                prefs.isSheenEnabled() && prefs.getDepthMode() >= LauncherPrefs.DEPTH_5D,
                prefs.isScrollDepthEnabled(),
                optimizer.getParticleCount(tier));

        clockView.configure(
                prefs.getClockStyle(),
                prefs.getClockSizePct(),
                prefs.getClockFormat(),
                prefs.isClockDroplets(),
                prefs.isClockShowDatePill(),
                prefs.getClockBlur());

        pagerView.setPageAnimationMode(prefs.getPageAnimation());
        dockView.setVisibility(prefs.isShowDock() ? View.VISIBLE : View.GONE);
    }

    private void loadWallpaperAsync() {
        final int wpMode = prefs.getWallpaperMode();
        if (wpMode == LauncherPrefs.WP_SYSTEM) {
            wallpaperView.setWallpaperBitmap(null);
            clockView.setBackdropBitmap(null);
            return;
        }
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bmp = WallpaperHelper.loadWallpaperBitmap(MainActivity.this, prefs, optimizer);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing()) {
                            wallpaperView.setWallpaperBitmap(bmp);
                            clockView.setBackdropBitmap(bmp);
                        } else if (bmp != null && !bmp.isRecycled()) {
                            bmp.recycle();
                        }
                    }
                });
            }
        });
    }

    private void reloadApps(final boolean animateEntrance) {
        repository.loadAllAppsAsync(new AppRepository.AppsLoadedCallback() {
            @Override
            public void onAppsLoaded(List<AppInfo> homeApps, List<AppInfo> dockApps, List<AppInfo> allApps) {
                if (isFinishing()) return;
                currentHomeApps.clear();
                currentHomeApps.addAll(homeApps);
                currentDockApps.clear();
                currentDockApps.addAll(dockApps);
                rebuildHomePagesAndDock(animateEntrance);
            }
        });
    }

    private void rebuildHomePagesAndDock(boolean animateEntrance) {
        int savedPage = pagerView.getCurrentPage();
        pagerView.removeAllViews();
        iconViewMap.clear();
        allVisibleIcons.clear();

        int cols = prefs.getGridCols();
        int rows = prefs.getGridRows();
        int perPage = Math.max(1, cols * rows);
        int iconSizeDp = prefs.getIconSizeDp();
        boolean showLabels = prefs.isShowLabels();
        float d = getResources().getDisplayMetrics().density;

        int totalPages = Math.max(1, (int) Math.ceil(currentHomeApps.size() / (double) perPage));
        int appIdx = 0;

        for (int p = 0; p < totalPages; p++) {
            LinearLayout pageLayout = new LinearLayout(this);
            pageLayout.setOrientation(LinearLayout.VERTICAL);
            pageLayout.setBackgroundColor(Color.TRANSPARENT);
            pageLayout.setClipChildren(false);
            pageLayout.setClipToPadding(false);
            pageLayout.setPadding(Math.round(10 * d), Math.round(6 * d), Math.round(10 * d), Math.round(2 * d));
            pageLayout.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    return emptyGestureDetector.onTouchEvent(event);
                }
            });
            pageLayout.setClickable(true);

            for (int r = 0; r < rows; r++) {
                LinearLayout rowLayout = new LinearLayout(this);
                rowLayout.setOrientation(LinearLayout.HORIZONTAL);
                rowLayout.setBackgroundColor(Color.TRANSPARENT);
                rowLayout.setClipChildren(false);
                rowLayout.setClipToPadding(false);
                rowLayout.setGravity(Gravity.CENTER_VERTICAL);

                // Subtle per-row 4D differential parallax depth
                float rowDepth = 0.72f + (r / (float) Math.max(1, rows - 1)) * 0.45f;

                for (int c = 0; c < cols; c++) {
                    LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    cellLp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;

                    if (appIdx < currentHomeApps.size()) {
                        AppInfo info = currentHomeApps.get(appIdx++);
                        LiquidGlassIconView iv = createBoundIconView(info, iconSizeDp, showLabels, rowDepth, false);
                        rowLayout.addView(iv, cellLp);
                        if (animateEntrance && p == 0) {
                            iv.playEntranceSpring(Math.min(260, (r * cols + c) * 14));
                        }
                    } else {
                        View spacer = new View(this);
                        spacer.setBackgroundColor(Color.TRANSPARENT);
                        rowLayout.addView(spacer, cellLp);
                    }
                }
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
                pageLayout.addView(rowLayout, rowLp);
            }
            pagerView.addView(pageLayout);
        }

        // Dock icons (pure borderless floating liquid glass icons)
        List<LiquidGlassIconView> dockViews = new ArrayList<>();
        if (prefs.isShowDock()) {
            for (AppInfo info : currentDockApps) {
                LiquidGlassIconView iv = createBoundIconView(info, Math.min(64, iconSizeDp), false, 1.15f, true);
                dockViews.add(iv);
            }
        }
        dockView.setIcons(dockViews);

        indicatorView.setPageCount(totalPages);
        pagerView.snapToPage(Math.min(savedPage, totalPages - 1), false);
    }

    private LiquidGlassIconView createBoundIconView(final AppInfo info, int sizeDp,
                                                    boolean showLabel, float depthMult, final boolean isDock) {
        final LiquidGlassIconView iv = new LiquidGlassIconView(this, info, sizeDp, showLabel, depthMult);
        allVisibleIcons.add(iv);
        List<LiquidGlassIconView> list = iconViewMap.get(info.key);
        if (list == null) {
            list = new ArrayList<>();
            iconViewMap.put(info.key, list);
        }
        list.add(iv);

        // Immediately bind cached liquid-glass bitmap OR render async in background!
        Bitmap cached = repository.getCachedIcon(info);
        if (cached != null) {
            iv.setIconBitmapInstant(cached);
        } else {
            repository.loadIconAsync(info, new AppRepository.IconCallback() {
                @Override
                public void onIconReady(String appKey, Bitmap bitmap) {
                    List<LiquidGlassIconView> targets = iconViewMap.get(appKey);
                    if (targets != null) {
                        for (LiquidGlassIconView tv : targets) {
                            tv.setIconBitmap(bitmap);
                        }
                    }
                }
            });
        }

        iv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                launchApp(info, iv);
            }
        });
        iv.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                haptic(v);
                iv.setDraggingState(true);
                showAppOptionsDialog(info, iv, isDock);
                return true;
            }
        });
        return iv;
    }

    private void launchApp(final AppInfo info, final LiquidGlassIconView sourceView) {
        haptic(sourceView);
        final int animMode = prefs.getLaunchAnimation();
        final Runnable doLaunch = new Runnable() {
            @Override
            public void run() {
                try {
                    Intent intent = new Intent(Intent.ACTION_MAIN);
                    intent.addCategory(Intent.CATEGORY_LAUNCHER);
                    intent.setComponent(info.getComponentName());
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);

                    returningFromApp = true;
                    if (animMode == LauncherPrefs.LAUNCH_ANIM_SPRING_ZOOM && sourceView != null) {
                        ActivityOptions opts = ActivityOptions.makeScaleUpAnimation(
                                sourceView, sourceView.getWidth() / 2, sourceView.getHeight() / 2,
                                Math.max(1, sourceView.getWidth()), Math.max(1, sourceView.getHeight()));
                        startActivity(intent, opts.toBundle());
                    } else if (animMode == LauncherPrefs.LAUNCH_ANIM_GLASS_FADE) {
                        ActivityOptions opts = ActivityOptions.makeCustomAnimation(
                                MainActivity.this, android.R.anim.fade_in, android.R.anim.fade_out);
                        startActivity(intent, opts.toBundle());
                    } else {
                        startActivity(intent);
                        if (animMode == LauncherPrefs.LAUNCH_ANIM_3D_POP) {
                            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                        }
                    }
                } catch (Throwable t) {
                    returningFromApp = false;
                    Toast.makeText(MainActivity.this, "Cannot open " + info.label, Toast.LENGTH_SHORT).show();
                    CrashGuard.logSoftError("LaunchApp", t);
                }
            }
        };

        if (sourceView != null && animMode != LauncherPrefs.LAUNCH_ANIM_MINIMAL) {
            sourceView.playLaunchPopAnimation(doLaunch);
        } else {
            doLaunch.run();
        }
    }

    private void showAppOptionsDialog(final AppInfo info, final LiquidGlassIconView iv, final boolean isDock) {
        final List<String> items = new ArrayList<>();
        items.add("Open " + info.label);
        if (!isDock) {
            items.add("Move Left");
            items.add("Move Right");
            items.add(currentDockApps.size() < 5 ? "Pin to Dock" : "Swap into Dock");
        } else {
            items.add("Remove from Dock");
        }
        items.add("App Info");
        items.add("Hide App");
        if (!info.isSystemApp) {
            items.add("Uninstall");
        }

        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        b.setTitle(info.label);
        b.setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                String choice = items.get(which);
                if (choice.startsWith("Open ")) {
                    launchApp(info, iv);
                } else if ("Move Left".equals(choice)) {
                    moveAppInHome(info, -1);
                } else if ("Move Right".equals(choice)) {
                    moveAppInHome(info, 1);
                } else if ("Pin to Dock".equals(choice) || "Swap into Dock".equals(choice)) {
                    pinToDock(info);
                } else if ("Remove from Dock".equals(choice)) {
                    unpinFromDock(info);
                } else if ("App Info".equals(choice)) {
                    openAppInfo(info.packageName);
                } else if ("Hide App".equals(choice)) {
                    hideApp(info);
                } else if ("Uninstall".equals(choice)) {
                    uninstallApp(info.packageName);
                }
            }
        });
        b.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface dialog) {
                if (iv != null) iv.setDraggingState(false);
            }
        });
        b.show();
    }

    private void showHomeQuickMenu() {
        String[] options = new String[]{
                "Change Icon Theme (7 Styles)",
                "Lock Screen Depth Wallpaper",
                "Wallpaper & Depth Effects",
                "All Settings",
                "Refresh All App Icons"
        };
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Liquid Glass Launcher")
                .setItems(options, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            showQuickThemePicker();
                        } else if (which == 1) {
                            startActivity(new Intent(MainActivity.this, LockPreviewActivity.class));
                        } else if (which == 4) {
                            repository.clearIconCache();
                            prefs.bumpIconVersion();
                            reloadApps(true);
                            Toast.makeText(MainActivity.this, "Refreshing liquid glass icons...", Toast.LENGTH_SHORT).show();
                        } else {
                            openSettings();
                        }
                    }
                }).show();
    }

    private void showQuickThemePicker() {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Choose Liquid Glass Icon Theme")
                .setSingleChoiceItems(LauncherPrefs.ICON_THEME_NAMES, prefs.getIconTheme(),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                dialog.dismiss();
                                prefs.setIconTheme(which);
                                lastIconVersion = prefs.getIconCacheVersion();
                                repository.clearIconCache();
                                reloadApps(true);
                                Toast.makeText(MainActivity.this,
                                        "Theme: " + LauncherPrefs.ICON_THEME_NAMES[which],
                                        Toast.LENGTH_SHORT).show();
                            }
                        })
                .show();
    }

    private void moveAppInHome(AppInfo info, int delta) {
        int idx = currentHomeApps.indexOf(info);
        int target = idx + delta;
        if (idx < 0 || target < 0 || target >= currentHomeApps.size()) return;
        currentHomeApps.remove(idx);
        currentHomeApps.add(target, info);
        repository.saveHomeOrder(currentHomeApps);
        rebuildHomePagesAndDock(false);
    }

    private void pinToDock(AppInfo info) {
        currentHomeApps.remove(info);
        if (currentDockApps.size() >= 5) {
            AppInfo removed = currentDockApps.remove(currentDockApps.size() - 1);
            removed.inDock = false;
            currentHomeApps.add(0, removed);
        }
        info.inDock = true;
        currentDockApps.add(info);
        repository.saveDockOrder(currentDockApps);
        repository.saveHomeOrder(currentHomeApps);
        rebuildHomePagesAndDock(false);
    }

    private void unpinFromDock(AppInfo info) {
        currentDockApps.remove(info);
        info.inDock = false;
        currentHomeApps.add(0, info);
        repository.saveDockOrder(currentDockApps);
        repository.saveHomeOrder(currentHomeApps);
        rebuildHomePagesAndDock(false);
    }

    private void hideApp(AppInfo info) {
        Set<String> hidden = prefs.getHiddenApps();
        hidden.add(info.key);
        prefs.setHiddenApps(hidden);
        currentHomeApps.remove(info);
        currentDockApps.remove(info);
        rebuildHomePagesAndDock(false);
        Toast.makeText(this, info.label + " hidden (restore in Settings)", Toast.LENGTH_SHORT).show();
    }

    private void openAppInfo(String pkg) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable ignored) {}
    }

    private void uninstallApp(String pkg) {
        try {
            Intent i = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable ignored) {}
    }

    private void openSystemClock() {
        try {
            Intent i = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            openSettings();
        }
    }

    private void openSettings() {
        try {
            startActivity(new Intent(this, SettingsActivity.class));
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        } catch (Throwable ignored) {}
    }

    private void expandNotifications() {
        try {
            Object service = getSystemService("statusbar");
            Class<?> statusBarManager = Class.forName("android.app.StatusBarManager");
            Method expand = statusBarManager.getMethod(
                    Build.VERSION.SDK_INT >= 17 ? "expandNotificationsPanel" : "expand");
            expand.invoke(service);
        } catch (Throwable ignored) {}
    }

    private void haptic(View v) {
        if (prefs.isHapticEnabled() && v != null) {
            try {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            } catch (Throwable ignored) {}
        }
    }

    private int getSystemBarHeight(String resName, int fallback) {
        try {
            int resId = getResources().getIdentifier(resName, "dimen", "android");
            if (resId > 0) return getResources().getDimensionPixelSize(resId);
        } catch (Throwable ignored) {}
        return fallback;
    }

    private int computeLayoutHash() {
        return prefs.getGridCols() * 31
                + prefs.getGridRows() * 17
                + prefs.getIconSizeDp() * 13
                + (prefs.isShowLabels() ? 3 : 0)
                + (prefs.isShowDock() ? 7 : 0)
                + prefs.getSortMode() * 19
                + prefs.getHiddenApps().hashCode();
    }

    private void registerPackageReceiver() {
        if (pkgReceiverRegistered) return;
        try {
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_PACKAGE_ADDED);
            f.addAction(Intent.ACTION_PACKAGE_REMOVED);
            f.addAction(Intent.ACTION_PACKAGE_CHANGED);
            f.addAction(Intent.ACTION_PACKAGE_REPLACED);
            f.addDataScheme("package");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(packageReceiver, f, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(packageReceiver, f);
            }
            pkgReceiverRegistered = true;
        } catch (Throwable ignored) {}
    }

    @Override
    public void onDepthChanged(float tiltX, float tiltY) {
        int mode = prefs.getDepthMode();
        if (mode == LauncherPrefs.DEPTH_OFF) return;
        float strength = prefs.getDepthStrength() / 100f;
        boolean do3d = mode >= LauncherPrefs.DEPTH_3D;
        boolean do4d = mode >= LauncherPrefs.DEPTH_4D;

        wallpaperView.setDepth(tiltX, tiltY);
        clockView.setDepth(tiltX, tiltY, mode, strength);
        for (int i = 0; i < allVisibleIcons.size(); i++) {
            allVisibleIcons.get(i).applyDepth(tiltX, tiltY, do3d, do4d, strength);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyPreferencesToViews();
        wallpaperView.setActive(true);
        sensorController.recenter();
        sensorController.start(prefs.getDepthMode() != LauncherPrefs.DEPTH_OFF);

        int iconVer = prefs.getIconCacheVersion();
        int wpVer = prefs.getWallpaperVersion();
        int layoutHash = computeLayoutHash();

        if (wpVer != lastWallpaperVersion) {
            lastWallpaperVersion = wpVer;
            loadWallpaperAsync();
        }
        if (iconVer != lastIconVersion) {
            lastIconVersion = iconVer;
            repository.clearIconCache();
            reloadApps(false);
        } else if (layoutHash != lastLayoutHash) {
            lastLayoutHash = layoutHash;
            reloadApps(false);
        } else if (returningFromApp) {
            returningFromApp = false;
            // Subtle liquid spring return animation when closing any app!
            foregroundColumn.setScaleX(0.95f);
            foregroundColumn.setScaleY(0.95f);
            foregroundColumn.setAlpha(0.85f);
            foregroundColumn.animate()
                    .scaleX(1f).scaleY(1f).alpha(1f)
                    .setDuration(240L)
                    .start();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensorController.stop();
        wallpaperView.setActive(false);
    }

    @Override
    protected void onDestroy() {
        sensorController.stop();
        if (pkgReceiverRegistered) {
            try {
                unregisterReceiver(packageReceiver);
            } catch (Throwable ignored) {}
            pkgReceiverRegistered = false;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // Never close the Home Launcher — return smoothly to first page!
        if (pagerView != null && pagerView.getCurrentPage() > 0) {
            pagerView.snapToPage(0, true);
        }
    }
}

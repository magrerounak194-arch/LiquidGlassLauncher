package com.liquidglass.launcher.core;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.LruCache;

import com.liquidglass.launcher.glass.LiquidGlassIconProcessor;
import com.liquidglass.launcher.model.AppInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Loads ALL launchable system and user-installed apps, manages the RAM-adaptive
 * LRU cache of rendered liquid-glass icons, persists custom home & dock order,
 * and ensures safe zero-crash execution across Android 5.0–16.
 */
public class AppRepository {
    public interface IconCallback {
        void onIconReady(String appKey, Bitmap bitmap);
    }

    public interface AppsLoadedCallback {
        void onAppsLoaded(List<AppInfo> homeApps, List<AppInfo> dockApps, List<AppInfo> allApps);
    }

    private final Context context;
    private final LauncherPrefs prefs;
    private final DeviceOptimizer optimizer;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<AppInfo> allApps = new ArrayList<>();
    private final Set<String> inFlightKeys = Collections.synchronizedSet(new HashSet<String>());

    private LruCache<String, Bitmap> iconCache;
    private ExecutorService iconPool;
    private int currentPoolThreads = 0;
    private int currentCacheMaxBytes = 0;

    public AppRepository(Context context, LauncherPrefs prefs, DeviceOptimizer optimizer) {
        this.context = context.getApplicationContext();
        this.prefs = prefs;
        this.optimizer = optimizer;
        rebuildCacheAndPoolIfNeeded();
    }

    public synchronized void rebuildCacheAndPoolIfNeeded() {
        int tier = optimizer.getActiveTier(prefs);
        int wantCache = optimizer.getIconCacheBytes(tier);
        int wantThreads = optimizer.getWorkerThreadCount(tier);

        if (iconCache == null || wantCache != currentCacheMaxBytes) {
            currentCacheMaxBytes = wantCache;
            iconCache = new LruCache<String, Bitmap>(wantCache) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value != null && !value.isRecycled() ? value.getByteCount() : 1;
                }
            };
        }

        if (iconPool == null || wantThreads != currentPoolThreads) {
            if (iconPool != null) {
                iconPool.shutdownNow();
            }
            currentPoolThreads = wantThreads;
            iconPool = Executors.newFixedThreadPool(wantThreads);
        }
    }

    public void clearIconCache() {
        synchronized (this) {
            if (iconCache != null) iconCache.evictAll();
        }
        synchronized (allApps) {
            for (AppInfo info : allApps) {
                info.glassIcon = null;
                info.cacheVersion = -1;
            }
        }
    }

    public void trimCache(int maxSizeBytes) {
        synchronized (this) {
            if (iconCache != null) {
                if (maxSizeBytes <= 0) {
                    iconCache.evictAll();
                } else {
                    iconCache.trimToSize(maxSizeBytes);
                }
            }
        }
    }

    public int getMaxCacheSize() {
        return currentCacheMaxBytes;
    }

    public int getCachedIconCount() {
        synchronized (this) {
            return iconCache != null ? iconCache.snapshot().size() : 0;
        }
    }

    public Bitmap getCachedIcon(AppInfo app) {
        if (app == null) return null;
        int ver = prefs.getIconCacheVersion();
        String cacheKey = app.key + "@v" + ver;
        synchronized (this) {
            Bitmap b = iconCache != null ? iconCache.get(cacheKey) : null;
            if (b != null && !b.isRecycled()) {
                return b;
            }
        }
        if (app.glassIcon != null && !app.glassIcon.isRecycled() && app.cacheVersion == ver) {
            return app.glassIcon;
        }
        return null;
    }

    public void loadIconAsync(final AppInfo app, final IconCallback callback) {
        if (app == null) return;
        rebuildCacheAndPoolIfNeeded();
        final int ver = prefs.getIconCacheVersion();
        final String cacheKey = app.key + "@v" + ver;

        Bitmap cached = getCachedIcon(app);
        if (cached != null) {
            if (callback != null) callback.onIconReady(app.key, cached);
            return;
        }

        if (!inFlightKeys.add(cacheKey)) {
            return;
        }

        final int tier = optimizer.getActiveTier(prefs);
        final int renderSize = optimizer.getIconRenderSizePx(tier);
        final int shape = prefs.getIconShape();
        final boolean stripBg = prefs.isStripFlatBg();
        final int droplets = prefs.getDropletStyle();
        final int trans = prefs.getGlassTransparency();
        final int gloss = prefs.getGlassGloss();
        final int theme = prefs.getIconTheme();
        final float dropDensity = optimizer.getDropletDensityMultiplier(tier);

        try {
            iconPool.execute(new Runnable() {
                @Override
                public void run() {
                    Bitmap result = null;
                    try {
                        PackageManager pm = context.getPackageManager();
                        Intent intent = new Intent(Intent.ACTION_MAIN);
                        intent.addCategory(Intent.CATEGORY_LAUNCHER);
                        intent.setComponent(app.getComponentName());
                        Drawable raw = null;
                        try {
                            raw = pm.getActivityIcon(app.getComponentName());
                        } catch (Throwable ignored) {}
                        if (raw == null) {
                            try {
                                raw = pm.getApplicationIcon(app.packageName);
                            } catch (Throwable ignored) {}
                        }
                        if (raw != null) {
                            result = LiquidGlassIconProcessor.render(
                                    raw, renderSize, app.getStableSeed(),
                                    shape, stripBg, droplets, trans, gloss, dropDensity, theme);
                        }
                    } catch (Throwable t) {
                        CrashGuard.logSoftError("IconRender", t);
                    } finally {
                        inFlightKeys.remove(cacheKey);
                    }

                    if (result != null && !result.isRecycled()) {
                        synchronized (AppRepository.this) {
                            if (iconCache != null) iconCache.put(cacheKey, result);
                        }
                        app.glassIcon = result;
                        app.cacheVersion = ver;
                        final Bitmap finalBmp = result;
                        if (callback != null) {
                            mainHandler.post(new Runnable() {
                                @Override
                                public void run() {
                                    callback.onIconReady(app.key, finalBmp);
                                }
                            });
                        }
                    }
                }
            });
        } catch (Throwable t) {
            inFlightKeys.remove(cacheKey);
            CrashGuard.logSoftError("IconPool", t);
        }
    }

    public void loadAllAppsAsync(final AppsLoadedCallback callback) {
        rebuildCacheAndPoolIfNeeded();
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                final List<AppInfo> loaded = queryAllLaunchableApps();
                synchronized (allApps) {
                    allApps.clear();
                    allApps.addAll(loaded);
                }
                final List<AppInfo> dockApps = new ArrayList<>();
                final List<AppInfo> homeApps = new ArrayList<>();
                partitionAndSort(loaded, homeApps, dockApps);

                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (callback != null) {
                            callback.onAppsLoaded(homeApps, dockApps, new ArrayList<>(loaded));
                        }
                    }
                });
            }
        });
    }

    public List<AppInfo> getLastAllApps() {
        synchronized (allApps) {
            return new ArrayList<>(allApps);
        }
    }

    private List<AppInfo> queryAllLaunchableApps() {
        List<AppInfo> list = new ArrayList<>();
        String selfPkg = context.getPackageName();
        PackageManager pm = context.getPackageManager();
        Set<String> seenKeys = new HashSet<>();

        try {
            Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
            mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> resolved = pm.queryIntentActivities(mainIntent, 0);
            if (resolved != null) {
                for (ResolveInfo ri : resolved) {
                    try {
                        if (ri.activityInfo == null) continue;
                        String pkg = ri.activityInfo.packageName;
                        String act = ri.activityInfo.name;
                        if (pkg == null || act == null) continue;
                        if (selfPkg.equals(pkg)) continue; // Don't clutter home with launcher itself

                        String key = pkg + "/" + act;
                        if (!seenKeys.add(key)) continue;

                        CharSequence cs = ri.loadLabel(pm);
                        String label = cs != null ? cs.toString().trim() : pkg;
                        if (label.isEmpty()) label = pkg;

                        boolean isSys = false;
                        long updated = 0L;
                        try {
                            ApplicationInfo ai = ri.activityInfo.applicationInfo;
                            if (ai != null) {
                                isSys = (ai.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
                            }
                            PackageInfo pi = pm.getPackageInfo(pkg, 0);
                            if (pi != null) updated = pi.lastUpdateTime;
                        } catch (Throwable ignored) {}

                        list.add(new AppInfo(pkg, act, label, isSys, updated));
                    } catch (Throwable t) {
                        CrashGuard.logSoftError("AppItem", t);
                    }
                }
            }
        } catch (Throwable t) {
            CrashGuard.logSoftError("QueryApps", t);
        }
        return list;
    }

    private void partitionAndSort(List<AppInfo> source, List<AppInfo> homeOut, List<AppInfo> dockOut) {
        Set<String> hidden = prefs.getHiddenApps();
        boolean showDock = prefs.isShowDock();

        Map<String, AppInfo> byKey = new HashMap<>();
        for (AppInfo a : source) {
            a.inDock = false;
            a.dockSlot = -1;
            a.orderIndex = Integer.MAX_VALUE;
            if (!hidden.contains(a.key) && !hidden.contains(a.packageName)) {
                byKey.put(a.key, a);
            }
        }

        // Load or auto-pick dock apps (up to 4–5 iconic essentials: Phone, Messages, Chrome/Browser, Camera)
        List<String> dockKeys = parseCsv(prefs.getDockOrderCsv());
        if (showDock) {
            if (dockKeys.isEmpty()) {
                dockKeys = autoSelectDockKeys(byKey.values());
                if (!dockKeys.isEmpty()) {
                    prefs.setDockOrderCsv(TextUtils.join(",", dockKeys));
                }
            }
            int slot = 0;
            for (String k : dockKeys) {
                if (slot >= 5) break;
                AppInfo a = byKey.get(k);
                if (a != null && !a.inDock) {
                    a.inDock = true;
                    a.dockSlot = slot++;
                    dockOut.add(a);
                }
            }
        }

        // Apply custom home ordering
        List<String> customOrder = parseCsv(prefs.getCustomOrderCsv());
        Map<String, Integer> orderMap = new HashMap<>();
        for (int i = 0; i < customOrder.size(); i++) {
            orderMap.put(customOrder.get(i), i);
        }

        for (AppInfo a : byKey.values()) {
            if (a.inDock) continue;
            Integer idx = orderMap.get(a.key);
            a.orderIndex = idx != null ? idx : Integer.MAX_VALUE;
            homeOut.add(a);
        }

        final int sortMode = prefs.getSortMode();
        Collections.sort(homeOut, new Comparator<AppInfo>() {
            @Override
            public int compare(AppInfo a, AppInfo b) {
                switch (sortMode) {
                    case LauncherPrefs.SORT_AZ:
                        return a.label.compareToIgnoreCase(b.label);
                    case LauncherPrefs.SORT_SYSTEM_LAST:
                        if (a.isSystemApp != b.isSystemApp) return a.isSystemApp ? 1 : -1;
                        return a.label.compareToIgnoreCase(b.label);
                    case LauncherPrefs.SORT_RECENT:
                        int c = Long.compare(b.lastUpdateTime, a.lastUpdateTime);
                        return c != 0 ? c : a.label.compareToIgnoreCase(b.label);
                    case LauncherPrefs.SORT_CUSTOM:
                    default:
                        if (a.orderIndex != b.orderIndex) {
                            return Integer.compare(a.orderIndex, b.orderIndex);
                        }
                        if (a.isSystemApp != b.isSystemApp) return a.isSystemApp ? 1 : -1;
                        return a.label.compareToIgnoreCase(b.label);
                }
            }
        });
    }

    private List<String> autoSelectDockKeys(Iterable<AppInfo> apps) {
        String[] patterns = {"dialer|phone|telecom", "messaging|mms|sms|messages", "chrome|browser", "camera"};
        List<String> chosen = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (String pat : patterns) {
            AppInfo match = null;
            for (AppInfo a : apps) {
                if (used.contains(a.key)) continue;
                String lowPkg = a.packageName.toLowerCase(Locale.US);
                String lowLbl = a.label.toLowerCase(Locale.US);
                for (String token : pat.split("\\|")) {
                    if (lowPkg.contains(token) || lowLbl.equals(token)) {
                        match = a;
                        break;
                    }
                }
                if (match != null) break;
            }
            if (match != null) {
                chosen.add(match.key);
                used.add(match.key);
            }
        }
        return chosen;
    }

    public void saveHomeOrder(List<AppInfo> homeApps) {
        List<String> keys = new ArrayList<>(homeApps.size());
        for (int i = 0; i < homeApps.size(); i++) {
            AppInfo a = homeApps.get(i);
            a.orderIndex = i;
            keys.add(a.key);
        }
        prefs.setSortMode(LauncherPrefs.SORT_CUSTOM);
        prefs.setCustomOrderCsv(TextUtils.join(",", keys));
    }

    public void saveDockOrder(List<AppInfo> dockApps) {
        List<String> keys = new ArrayList<>(dockApps.size());
        for (int i = 0; i < dockApps.size(); i++) {
            AppInfo a = dockApps.get(i);
            a.inDock = true;
            a.dockSlot = i;
            keys.add(a.key);
        }
        prefs.setDockOrderCsv(TextUtils.join(",", keys));
    }

    private List<String> parseCsv(String csv) {
        List<String> out = new ArrayList<>();
        if (csv == null || csv.trim().isEmpty()) return out;
        String[] parts = csv.split(",");
        for (String p : parts) {
            String t = p.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }
}

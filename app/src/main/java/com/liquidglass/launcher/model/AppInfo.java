package com.liquidglass.launcher.model;

import android.content.ComponentName;
import android.graphics.Bitmap;

public class AppInfo {
    public final String packageName;
    public final String activityName;
    public final String label;
    public final boolean isSystemApp;
    public final long lastUpdateTime;
    public final String key;

    // Runtime cached liquid-glass bitmap (managed by LRU cache + soft ref)
    public volatile Bitmap glassIcon;
    public int cacheVersion = -1;

    // Persistent layout slot (order index in home pages, -1 if unassigned)
    public int orderIndex = Integer.MAX_VALUE;
    public boolean inDock = false;
    public int dockSlot = -1;

    public AppInfo(String packageName, String activityName, String label,
                   boolean isSystemApp, long lastUpdateTime) {
        this.packageName = packageName;
        this.activityName = activityName;
        this.label = label != null ? label : packageName;
        this.isSystemApp = isSystemApp;
        this.lastUpdateTime = lastUpdateTime;
        this.key = packageName + "/" + activityName;
    }

    public ComponentName getComponentName() {
        return new ComponentName(packageName, activityName);
    }

    public int getStableSeed() {
        int h = key.hashCode();
        h ^= (h >>> 16);
        return h;
    }
}

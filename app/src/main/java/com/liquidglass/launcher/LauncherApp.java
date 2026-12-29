package com.liquidglass.launcher;

import android.app.Application;
import android.content.ComponentCallbacks2;

import com.liquidglass.launcher.core.AppRepository;
import com.liquidglass.launcher.core.CrashGuard;
import com.liquidglass.launcher.core.DeviceOptimizer;
import com.liquidglass.launcher.core.LauncherPrefs;

public class LauncherApp extends Application {
    private static LauncherApp instance;
    private LauncherPrefs prefs;
    private DeviceOptimizer optimizer;
    private AppRepository repository;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        CrashGuard.install(this);
        prefs = new LauncherPrefs(this);
        CrashGuard.checkAndApplySafeRecovery(this);
        optimizer = new DeviceOptimizer(this);
        repository = new AppRepository(this, prefs, optimizer);
    }

    public static LauncherApp get() {
        return instance;
    }

    public LauncherPrefs getPrefs() {
        return prefs;
    }

    public DeviceOptimizer getOptimizer() {
        return optimizer;
    }

    public AppRepository getRepository() {
        return repository;
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (repository == null) return;
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
                || level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
            repository.trimCache(0);
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
                || level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE) {
            repository.trimCache(repository.getMaxCacheSize() / 2);
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (repository != null) {
            repository.trimCache(0);
        }
    }
}

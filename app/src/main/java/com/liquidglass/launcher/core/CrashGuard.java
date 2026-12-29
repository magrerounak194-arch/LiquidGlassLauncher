package com.liquidglass.launcher.core;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Global crash protection & diagnostic logger.
 * Ensures the launcher degrades gracefully and never gets stuck in crash loops.
 */
public final class CrashGuard {
    private static final String TAG = "LiquidGlassCrash";
    private static final String LOG_FILE = "crash_guard.log";
    private static final String FLAG_PREFS = "crash_guard_state";
    private static final String KEY_LAST_CRASH_MS = "last_crash_ms";
    private static final String KEY_CRASH_COUNT = "crash_count";
    private static final int MAX_LOG_BYTES = 24 * 1024;

    private static volatile boolean installed = false;
    private static Context appContext;

    private CrashGuard() {}

    public static void install(Context context) {
        if (installed) return;
        appContext = context.getApplicationContext();
        installed = true;

        final Thread.UncaughtExceptionHandler defaultHandler =
                Thread.getDefaultUncaughtExceptionHandler();

        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable throwable) {
                try {
                    recordCrash(thread, throwable);
                } catch (Throwable ignored) {}
                if (defaultHandler != null) {
                    defaultHandler.uncaughtException(thread, throwable);
                }
            }
        });
    }

    /**
     * Checks if launcher crashed repeatedly within 15 seconds.
     * If so, enables safe lite profile automatically to prevent crash loops.
     */
    public static boolean checkAndApplySafeRecovery(Context context) {
        try {
            android.content.SharedPreferences sp =
                    context.getSharedPreferences(FLAG_PREFS, Context.MODE_PRIVATE);
            long last = sp.getLong(KEY_LAST_CRASH_MS, 0L);
            int count = sp.getInt(KEY_CRASH_COUNT, 0);
            long now = System.currentTimeMillis();
            if (count >= 2 && (now - last) < 15000L) {
                sp.edit().putInt(KEY_CRASH_COUNT, 0).apply();
                LauncherPrefs prefs = new LauncherPrefs(context);
                prefs.setRamTierOverride(DeviceOptimizer.TIER_2GB);
                prefs.setBlurStrength(0);
                prefs.setParticlesEnabled(false);
                return true;
            }
            if ((now - last) > 60000L && count > 0) {
                sp.edit().putInt(KEY_CRASH_COUNT, 0).apply();
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static void recordCrash(Thread thread, Throwable t) {
        if (appContext == null) return;
        try {
            android.content.SharedPreferences sp =
                    appContext.getSharedPreferences(FLAG_PREFS, Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            long last = sp.getLong(KEY_LAST_CRASH_MS, 0L);
            int count = (now - last < 30000L) ? (sp.getInt(KEY_CRASH_COUNT, 0) + 1) : 1;
            sp.edit().putLong(KEY_LAST_CRASH_MS, now).putInt(KEY_CRASH_COUNT, count).apply();

            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date(now));
            pw.println("[" + ts + "] Thread: " + (thread != null ? thread.getName() : "unknown"));
            if (t != null) t.printStackTrace(pw);
            pw.println("----------------------------------------");
            pw.flush();

            File f = new File(appContext.getFilesDir(), LOG_FILE);
            boolean append = f.exists() && f.length() < MAX_LOG_BYTES;
            try (FileOutputStream fos = new FileOutputStream(f, append)) {
                fos.write(sw.toString().getBytes(StandardCharsets.UTF_8));
            }
            Log.e(TAG, sw.toString());
        } catch (Throwable ignored) {}
    }

    public static String readLog(Context context) {
        try {
            File f = new File(context.getFilesDir(), LOG_FILE);
            if (!f.exists() || f.length() == 0) {
                return "No crashes recorded. Running smoothly!";
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
            return sb.toString().trim();
        } catch (Throwable t) {
            return "Unable to read log.";
        }
    }

    public static void clearLog(Context context) {
        try {
            File f = new File(context.getFilesDir(), LOG_FILE);
            if (f.exists()) f.delete();
            context.getSharedPreferences(FLAG_PREFS, Context.MODE_PRIVATE).edit().clear().apply();
        } catch (Throwable ignored) {}
    }

    public static void logSoftError(String tag, Throwable t) {
        try {
            Log.w(TAG + "/" + tag, t != null ? t.getMessage() : "unknown");
        } catch (Throwable ignored) {}
    }
}

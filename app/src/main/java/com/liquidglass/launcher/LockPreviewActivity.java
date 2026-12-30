package com.liquidglass.launcher;

import android.app.Activity;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.liquidglass.launcher.core.DeviceOptimizer;
import com.liquidglass.launcher.core.LauncherPrefs;
import com.liquidglass.launcher.core.WallpaperHelper;
import com.liquidglass.launcher.depth.DepthSensorController;
import com.liquidglass.launcher.ui.DepthWallpaperView;
import com.liquidglass.launcher.ui.LiquidGlassClockView;
import com.liquidglass.launcher.wallpaper.LiquidDepthWallpaperService;

import java.util.concurrent.Executors;

/**
 * Interactive Lock Screen Live Depth Preview:
 * Lets the user preview their custom lock wallpaper with full 3D/4D/5D parallax,
 * blurred water-drop liquid glass clock, and dew droplets, then apply it directly
 * to Android Lock Screen (static FLAG_LOCK) or as a TRUE Live Wallpaper (Home + Lock).
 */
public class LockPreviewActivity extends Activity implements DepthSensorController.Listener {
    private LauncherPrefs prefs;
    private DeviceOptimizer optimizer;
    private DepthWallpaperView wpView;
    private LiquidGlassClockView clockView;
    private DepthSensorController sensor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LauncherApp app = LauncherApp.get();
        prefs = app != null ? app.getPrefs() : new LauncherPrefs(this);
        optimizer = app != null ? app.getOptimizer() : new DeviceOptimizer(this);
        sensor = new DepthSensorController(this);
        sensor.setListener(this);

        try {
            Window w = getWindow();
            w.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                w.setStatusBarColor(Color.TRANSPARENT);
                w.setNavigationBarColor(Color.TRANSPARENT);
            }
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        } catch (Throwable ignored) {}

        float d = getResources().getDisplayMetrics().density;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF041024);

        wpView = new DepthWallpaperView(this);
        wpView.configure(prefs.getLockParallax() / 100f, prefs.getLockDim(),
                prefs.isLockDroplets(), true, false,
                optimizer.getParticleCount(optimizer.getActiveTier(prefs)));
        root.addView(wpView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout overlay = new LinearLayout(this);
        overlay.setOrientation(LinearLayout.VERTICAL);
        overlay.setGravity(Gravity.CENTER_HORIZONTAL);
        overlay.setPadding(Math.round(18 * d), Math.round(76 * d), Math.round(18 * d), Math.round(44 * d));

        TextView badge = new TextView(this);
        badge.setText("LOCK SCREEN DEPTH PREVIEW");
        badge.setTextColor(0xCCFFFFFF);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        badge.setLetterSpacing(0.14f);
        overlay.addView(badge);

        clockView = new LiquidGlassClockView(this);
        clockView.configure(prefs.getClockStyle() == LauncherPrefs.CLOCK_HIDDEN
                        ? LauncherPrefs.CLOCK_LIQUID_DIGITAL : prefs.getClockStyle(),
                Math.min(125, prefs.getClockSizePct() + 12),
                prefs.getClockFormat(), true, true, prefs.getClockBlur());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Math.round(12 * d);
        overlay.addView(clockView, clp);

        View spacer = new View(this);
        overlay.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));

        // Action buttons
        overlay.addView(makeGlassButton("Apply Live Depth (Home + Lock)", 0x5534C6F4, d,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openLiveWallpaperPicker();
                    }
                }));

        overlay.addView(makeGlassButton("Set Custom Lock Screen Wallpaper", 0x38FFFFFF, d,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        applyStaticLock();
                    }
                }));

        overlay.addView(makeGlassButton("Close Preview", 0x20FFFFFF, d,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        finish();
                    }
                }));

        root.addView(overlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(root);
        loadLockBitmap();
    }

    private View makeGlassButton(String label, int bgColor, float d, View.OnClickListener click) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextColor(0xFFFFFFFF);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(Math.round(20 * d), Math.round(13 * d), Math.round(20 * d), Math.round(13 * d));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(Math.round(24 * d));
        bg.setStroke(Math.max(1, Math.round(1 * d)), 0x66FFFFFF);
        btn.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(10 * d);
        btn.setLayoutParams(lp);
        btn.setOnClickListener(click);
        return btn;
    }

    private void loadLockBitmap() {
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bmp = WallpaperHelper.loadLockWallpaperBitmap(
                        LockPreviewActivity.this, prefs, optimizer);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing()) {
                            wpView.setWallpaperBitmap(bmp);
                            clockView.setBackdropBitmap(bmp);
                        } else if (bmp != null && !bmp.isRecycled()) {
                            bmp.recycle();
                        }
                    }
                });
            }
        });
    }

    private void openLiveWallpaperPicker() {
        try {
            Intent i = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
            i.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    new ComponentName(this, LiquidDepthWallpaperService.class));
            startActivity(i);
            Toast.makeText(this, "Tap 'Set wallpaper' > 'Home and lock screen'", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "Live wallpaper picker unavailable — use 'Set Custom Lock Screen Wallpaper'", Toast.LENGTH_LONG).show();
        }
    }

    private void applyStaticLock() {
        Toast.makeText(this, "Applying depth lock screen wallpaper...", Toast.LENGTH_SHORT).show();
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                final boolean ok = WallpaperHelper.applyLockDepthWallpaper(
                        LockPreviewActivity.this, prefs, optimizer);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(LockPreviewActivity.this,
                                ok ? "Lock screen wallpaper updated!" : "Unable to update lock wallpaper",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    @Override
    public void onDepthChanged(float tiltX, float tiltY) {
        float s = Math.max(0.2f, prefs.getLockParallax() / 100f);
        wpView.setDepth(tiltX, tiltY);
        clockView.setDepth(tiltX, tiltY, LauncherPrefs.DEPTH_5D, s);
    }

    @Override
    protected void onResume() {
        super.onResume();
        wpView.setActive(true);
        sensor.recenter();
        sensor.start(true);
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensor.stop();
        wpView.setActive(false);
    }
}

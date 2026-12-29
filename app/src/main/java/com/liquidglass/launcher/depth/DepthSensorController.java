package com.liquidglass.launcher.depth;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/**
 * Smooth hardware-sensor controller powering 3D tilt, 4D multi-plane parallax,
 * and 5D dynamic specular sheen across the entire launcher.
 * Uses graceful fallbacks so even budget 2GB phones without gyroscopes work smoothly!
 */
public class DepthSensorController implements SensorEventListener {
    public interface Listener {
        /** Normalized tilt values in [-1f, +1f] */
        void onDepthChanged(float tiltX, float tiltY);
    }

    private final SensorManager sensorManager;
    private final Sensor activeSensor;
    private Listener listener;
    private boolean registered = false;

    private float smoothX = 0f;
    private float smoothY = 0f;
    private float baseX = Float.NaN;
    private float baseY = Float.NaN;
    private long lastNotifyMs = 0L;

    public DepthSensorController(Context context) {
        SensorManager sm = null;
        Sensor s = null;
        try {
            sm = (SensorManager) context.getApplicationContext().getSystemService(Context.SENSOR_SERVICE);
            if (sm != null) {
                // Prefer gravity/accelerometer for rock-steady, drift-free tilt everywhere
                s = sm.getDefaultSensor(Sensor.TYPE_GRAVITY);
                if (s == null) {
                    s = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                }
            }
        } catch (Throwable ignored) {}
        this.sensorManager = sm;
        this.activeSensor = s;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void start(boolean enabled) {
        if (!enabled || sensorManager == null || activeSensor == null || registered) return;
        try {
            registered = sensorManager.registerListener(this, activeSensor, SensorManager.SENSOR_DELAY_GAME);
        } catch (Throwable ignored) {
            registered = false;
        }
    }

    public void stop() {
        if (sensorManager != null && registered) {
            try {
                sensorManager.unregisterListener(this);
            } catch (Throwable ignored) {}
            registered = false;
        }
    }

    public void recenter() {
        baseX = Float.NaN;
        baseY = Float.NaN;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event == null || event.values == null || event.values.length < 3 || listener == null) return;

        float rawX = event.values[0] / 9.81f;
        float rawY = event.values[1] / 9.81f;

        if (Float.isNaN(baseX)) {
            baseX = rawX;
            baseY = rawY;
        } else {
            // Very slow auto-recentering so holding phone at any comfortable angle feels natural!
            baseX = baseX * 0.996f + rawX * 0.004f;
            baseY = baseY * 0.996f + rawY * 0.004f;
        }

        float targetX = clamp((rawX - baseX) * 2.25f, -1f, 1f);
        float targetY = clamp((rawY - baseY) * 2.25f, -1f, 1f);

        // Butter-smooth exponential low-pass damping (zero jitter!)
        smoothX += (targetX - smoothX) * 0.14f;
        smoothY += (targetY - smoothY) * 0.14f;

        long now = System.currentTimeMillis();
        if (now - lastNotifyMs >= 16L) { // ~60Hz cap
            lastNotifyMs = now;
            listener.onDepthChanged(smoothX, smoothY);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private static float clamp(float v, float min, float max) {
        return v < min ? min : (v > max ? max : v);
    }
}

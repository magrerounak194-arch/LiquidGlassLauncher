package com.liquidglass.launcher.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure borderless floating dock at the bottom of the home screen.
 * Zero opaque panel or background layer behind or beside icons!
 */
public class DockView extends LinearLayout {
    private final List<LiquidGlassIconView> iconViews = new ArrayList<>();

    public DockView(Context context) {
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER);
        setClipChildren(false);
        setClipToPadding(false);
        // Completely transparent — zero background layer around dock icons!
        setBackgroundColor(Color.TRANSPARENT);
        float d = getResources().getDisplayMetrics().density;
        setPadding(Math.round(14f * d), Math.round(4f * d), Math.round(14f * d), Math.round(10f * d));
    }

    public void setIcons(List<LiquidGlassIconView> views) {
        removeAllViews();
        iconViews.clear();
        for (LiquidGlassIconView v : views) {
            LayoutParams lp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            lp.gravity = Gravity.CENTER;
            addView(v, lp);
            iconViews.add(v);
        }
    }

    public List<LiquidGlassIconView> getIconViews() {
        return iconViews;
    }

    public void applyDepth(float tiltX, float tiltY, boolean do3d, boolean do4d, float strength) {
        for (LiquidGlassIconView v : iconViews) {
            // Dock is closest depth plane (Plane 4) for crisp 4D parallax pop
            v.applyDepth(tiltX, tiltY, do3d, do4d, strength * 1.15f);
        }
    }
}

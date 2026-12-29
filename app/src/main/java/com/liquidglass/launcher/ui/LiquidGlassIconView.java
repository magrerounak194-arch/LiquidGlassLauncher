package com.liquidglass.launcher.ui;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liquidglass.launcher.model.AppInfo;

/**
 * Pure borderless floating icon view: ZERO background box, ZERO container card,
 * ZERO opaque layer around or behind the icon!
 * Supports smooth 3D touch tilt, spring press/release, and 4D/5D depth parallax.
 */
public class LiquidGlassIconView extends LinearLayout {
    public final AppInfo appInfo;
    public final ImageView iconImage;
    public final TextView labelView;

    private final float density;
    private float baseTiltDepth = 1f;
    private boolean dragging = false;

    public LiquidGlassIconView(Context context, AppInfo appInfo, int iconSizeDp,
                               boolean showLabel, float depthMultiplier) {
        super(context);
        this.appInfo = appInfo;
        this.density = getResources().getDisplayMetrics().density;
        this.baseTiltDepth = depthMultiplier;

        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        setClipChildren(false);
        setClipToPadding(false);
        // Strictly NO background layer whatsoever!
        setBackgroundColor(Color.TRANSPARENT);
        setCameraDistance(density * 6000f);

        int iconPx = Math.round(iconSizeDp * density);
        iconImage = new ImageView(context);
        iconImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconImage.setBackgroundColor(Color.TRANSPARENT);
        iconImage.setAdjustViewBounds(false);
        LayoutParams imgLp = new LayoutParams(iconPx, iconPx);
        imgLp.gravity = Gravity.CENTER_HORIZONTAL;
        addView(iconImage, imgLp);

        labelView = new TextView(context);
        labelView.setText(appInfo != null ? appInfo.label : "");
        labelView.setTextColor(0xF5FFFFFF);
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
        labelView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        labelView.setSingleLine(true);
        labelView.setEllipsize(TextUtils.TruncateAt.END);
        labelView.setGravity(Gravity.CENTER);
        labelView.setShadowLayer(4f * density, 0f, 1.4f * density, 0xCC000000);
        labelView.setBackgroundColor(Color.TRANSPARENT);
        labelView.setVisibility(showLabel ? View.VISIBLE : View.GONE);

        LayoutParams lblLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lblLp.topMargin = Math.round(3f * density);
        lblLp.leftMargin = Math.round(2f * density);
        lblLp.rightMargin = Math.round(2f * density);
        addView(labelView, lblLp);

        setPadding(0, Math.round(2f * density), 0, Math.round(2f * density));
    }

    public void setIconBitmap(Bitmap bmp) {
        if (bmp != null && !bmp.isRecycled()) {
            iconImage.setImageBitmap(bmp);
            iconImage.setAlpha(0f);
            iconImage.animate().alpha(1f).setDuration(220L).start();
        }
    }

    public void setIconBitmapInstant(Bitmap bmp) {
        if (bmp != null && !bmp.isRecycled()) {
            iconImage.setImageBitmap(bmp);
            iconImage.setAlpha(1f);
        }
    }

    public void applyDepth(float tiltX, float tiltY, boolean do3d, boolean do4d, float strength) {
        if (dragging) return;
        float s = strength * baseTiltDepth;
        if (do3d) {
            iconImage.setRotationY(tiltX * 13f * s);
            iconImage.setRotationX(-tiltY * 13f * s);
        } else {
            iconImage.setRotationX(0f);
            iconImage.setRotationY(0f);
        }
        if (do4d) {
            setTranslationX(tiltX * 9f * density * s);
            setTranslationY(-tiltY * 7f * density * s);
        } else {
            setTranslationX(0f);
            setTranslationY(0f);
        }
    }

    public void setDraggingState(boolean dragging) {
        this.dragging = dragging;
        if (dragging) {
            animate().scaleX(1.18f).scaleY(1.18f).alpha(0.92f).setDuration(140L).start();
        } else {
            animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(180L)
                    .setInterpolator(new OvershootInterpolator(1.6f)).start();
        }
    }

    public void playPressFeedback(boolean pressed) {
        if (dragging) return;
        animate().cancel();
        if (pressed) {
            animate().scaleX(0.88f).scaleY(0.88f).alpha(0.90f).setDuration(95L).start();
        } else {
            animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(240L)
                    .setInterpolator(new OvershootInterpolator(1.8f)).start();
        }
    }

    public void playLaunchPopAnimation(Runnable after) {
        AnimatorSet set = new AnimatorSet();
        ObjectAnimator sx = ObjectAnimator.ofFloat(this, "scaleX", 0.90f, 1.24f, 1f);
        ObjectAnimator sy = ObjectAnimator.ofFloat(this, "scaleY", 0.90f, 1.24f, 1f);
        set.playTogether(sx, sy);
        set.setDuration(220L);
        set.start();
        if (after != null) {
            postDelayed(after, 70L);
        }
    }

    public void playEntranceSpring(int delayMs) {
        setScaleX(0.84f);
        setScaleY(0.84f);
        setAlpha(0f);
        animate().scaleX(1f).scaleY(1f).alpha(1f)
                .setStartDelay(delayMs)
                .setDuration(300L)
                .setInterpolator(new OvershootInterpolator(1.15f))
                .start();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            playPressFeedback(true);
        } else if (event.getAction() == MotionEvent.ACTION_UP
                || event.getAction() == MotionEvent.ACTION_CANCEL) {
            playPressFeedback(false);
        }
        return super.onTouchEvent(event);
    }
}

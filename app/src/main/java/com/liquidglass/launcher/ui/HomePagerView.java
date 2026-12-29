package com.liquidglass.launcher.ui;

import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Scroller;

import com.liquidglass.launcher.core.LauncherPrefs;

/**
 * Ultra-smooth, zero-bloat horizontal home screen pager with 7 selectable
 * sliding/3D/depth transition animations and elastic spring snapping.
 */
public class HomePagerView extends ViewGroup {
    public interface OnPageListener {
        void onPageScrolled(int currentPage, float fraction, float totalFraction);
        void onPageSelected(int page);
    }

    private final Scroller scroller;
    private final int touchSlop;
    private final int minFlingVelocity;
    private VelocityTracker velocityTracker;

    private float lastX;
    private float downX;
    private float downY;
    private boolean dragging = false;
    private boolean lockedForReorder = false;

    private int currentPage = 0;
    private int pageAnimMode = LauncherPrefs.ANIM_LIQUID_DEPTH_5D;
    private OnPageListener pageListener;

    public HomePagerView(Context context) {
        super(context);
        scroller = new Scroller(context, new DecelerateInterpolator(1.9f));
        ViewConfiguration vc = ViewConfiguration.get(context);
        touchSlop = vc.getScaledTouchSlop();
        minFlingVelocity = vc.getScaledMinimumFlingVelocity() * 2;
        setClipChildren(false);
        setClipToPadding(false);
    }

    public void setPageAnimationMode(int mode) {
        this.pageAnimMode = mode;
        applyPageTransforms();
    }

    public void setPageListener(OnPageListener listener) {
        this.pageListener = listener;
    }

    public void setLockedForReorder(boolean locked) {
        this.lockedForReorder = locked;
    }

    public int getCurrentPage() {
        return currentPage;
    }

    public int getPageCount() {
        return getChildCount();
    }

    public void snapToPage(int page, boolean animate) {
        int count = getChildCount();
        if (count == 0) return;
        page = Math.max(0, Math.min(count - 1, page));
        int targetX = page * getWidth();
        int dx = targetX - getScrollX();
        currentPage = page;
        if (!animate || getWidth() == 0) {
            scroller.abortAnimation();
            scrollTo(targetX, 0);
            applyPageTransforms();
            if (pageListener != null) pageListener.onPageSelected(currentPage);
        } else {
            int dur = Math.max(240, Math.min(440, Math.abs(dx) * 380 / Math.max(1, getWidth())));
            scroller.startScroll(getScrollX(), 0, dx, 0, dur);
            invalidate();
            if (pageListener != null) pageListener.onPageSelected(currentPage);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        int childW = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY);
        int childH = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(childW, childH);
        }
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        int h = b - t;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            child.layout(i * w, 0, (i + 1) * w, h);
        }
        if (currentPage >= getChildCount()) {
            currentPage = Math.max(0, getChildCount() - 1);
        }
        scrollTo(currentPage * w, 0);
        applyPageTransforms();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (lockedForReorder || getChildCount() <= 1) return false;
        int action = ev.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                lastX = downX;
                dragging = !scroller.isFinished();
                if (dragging) scroller.abortAnimation();
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = Math.abs(ev.getX() - downX);
                float dy = Math.abs(ev.getY() - downY);
                if (dx > touchSlop && dx > dy * 1.15f) {
                    dragging = true;
                    lastX = ev.getX();
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                break;
        }
        return dragging;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (lockedForReorder || getChildCount() == 0) return false;
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
        velocityTracker.addMovement(ev);

        int action = ev.getActionMasked();
        float x = ev.getX();
        int maxScroll = Math.max(0, (getChildCount() - 1) * getWidth());

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                if (!scroller.isFinished()) scroller.abortAnimation();
                lastX = x;
                return true;
            case MotionEvent.ACTION_MOVE:
                float deltaX = lastX - x;
                lastX = x;
                int target = getScrollX() + Math.round(deltaX);
                // Elastic rubber-band resistance at first/last page edges
                if (target < 0) {
                    target = Math.round(getScrollX() + deltaX * 0.28f);
                } else if (target > maxScroll) {
                    target = Math.round(getScrollX() + deltaX * 0.28f);
                }
                scrollTo(target, 0);
                applyPageTransforms();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                velocityTracker.computeCurrentVelocity(1000);
                float vx = velocityTracker.getXVelocity();
                int w = Math.max(1, getWidth());
                int dest;
                if (vx < -minFlingVelocity) {
                    dest = currentPage + 1;
                } else if (vx > minFlingVelocity) {
                    dest = currentPage - 1;
                } else {
                    dest = (getScrollX() + w / 2) / w;
                }
                snapToPage(dest, true);
                if (velocityTracker != null) {
                    velocityTracker.recycle();
                    velocityTracker = null;
                }
                dragging = false;
                return true;
        }
        return super.onTouchEvent(ev);
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.getCurrX(), scroller.getCurrY());
            applyPageTransforms();
            postInvalidateOnAnimation();
        }
    }

    private void applyPageTransforms() {
        int w = getWidth();
        int count = getChildCount();
        if (w <= 0 || count == 0) return;

        int scrollX = getScrollX();
        float d = getResources().getDisplayMetrics().density;
        float maxScroll = Math.max(1, (count - 1) * w);
        float totalFrac = Math.max(0f, Math.min(1f, scrollX / maxScroll));

        if (pageListener != null) {
            float pageFloat = (float) scrollX / w;
            int idx = Math.max(0, Math.min(count - 1, (int) pageFloat));
            pageListener.onPageScrolled(idx, pageFloat - idx, totalFrac);
        }

        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            float pos = (i * w - scrollX) / (float) w; // 0 = centered, -1 = left, +1 = right
            float abs = Math.abs(pos);

            // Reset defaults cleanly
            child.setCameraDistance(d * 8500f);
            child.setPivotX(child.getWidth() * 0.5f);
            child.setPivotY(child.getHeight() * 0.5f);
            child.setTranslationX(0f);
            child.setTranslationY(0f);
            child.setRotation(0f);
            child.setRotationX(0f);
            child.setRotationY(0f);
            child.setScaleX(1f);
            child.setScaleY(1f);
            child.setAlpha(1f);

            if (abs > 1.5f) {
                child.setAlpha(0f);
                continue;
            }

            switch (pageAnimMode) {
                case LauncherPrefs.ANIM_3D_CUBE:
                    child.setPivotX(pos < 0 ? child.getWidth() : 0f);
                    child.setRotationY(pos * 46f);
                    child.setAlpha(1f - abs * 0.35f);
                    break;

                case LauncherPrefs.ANIM_CAROUSEL:
                    float cs = 1f - abs * 0.16f;
                    child.setScaleX(cs);
                    child.setScaleY(cs);
                    child.setRotationY(pos * -22f);
                    child.setTranslationY(abs * 18f * d);
                    child.setAlpha(1f - abs * 0.32f);
                    break;

                case LauncherPrefs.ANIM_STACK:
                    if (pos < 0) {
                        // Left page sinks gently into depth
                        float ss = 1f + pos * 0.18f;
                        child.setTranslationX(-pos * w * 0.72f);
                        child.setScaleX(Math.max(0.75f, ss));
                        child.setScaleY(Math.max(0.75f, ss));
                        child.setAlpha(Math.max(0f, 1f + pos * 0.9f));
                    } else {
                        child.setAlpha(1f);
                    }
                    break;

                case LauncherPrefs.ANIM_ZOOM_FLIP:
                    float zs = 1f - abs * 0.24f;
                    child.setScaleX(Math.max(0.7f, zs));
                    child.setScaleY(Math.max(0.7f, zs));
                    child.setRotationY(pos * 34f);
                    child.setAlpha(1f - abs * 0.55f);
                    break;

                case LauncherPrefs.ANIM_ACCORDION:
                    child.setPivotX(pos < 0 ? child.getWidth() : 0f);
                    child.setScaleX(Math.max(0.05f, 1f - abs * 0.85f));
                    child.setAlpha(1f - abs * 0.35f);
                    break;

                case LauncherPrefs.ANIM_CLASSIC:
                    // Pure silky horizontal slide
                    break;

                case LauncherPrefs.ANIM_LIQUID_DEPTH_5D:
                default:
                    float s = 1f - abs * 0.12f;
                    child.setScaleX(s);
                    child.setScaleY(s);
                    child.setRotationY(pos * -16f);
                    child.setTranslationY(abs * 8f * d);
                    child.setAlpha(Math.max(0f, 1f - abs * 0.38f));
                    break;
            }
        }
    }
}

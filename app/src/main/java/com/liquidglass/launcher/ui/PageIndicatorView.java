package com.liquidglass.launcher.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * Minimal liquid-glass water-droplet page indicator dots (zero opaque bar/background).
 */
public class PageIndicatorView extends View {
    private int pageCount = 1;
    private float currentPosition = 0f;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pill = new RectF();

    public PageIndicatorView(Context context) {
        super(context);
        strokePaint.setStyle(Paint.Style.STROKE);
    }

    public void setPageCount(int count) {
        this.pageCount = Math.max(1, count);
        setVisibility(this.pageCount > 1 ? VISIBLE : INVISIBLE);
        invalidate();
    }

    public void setPosition(int page, float fraction) {
        this.currentPosition = page + fraction;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float d = getResources().getDisplayMetrics().density;
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), Math.round(18f * d));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (pageCount <= 1) return;
        float d = getResources().getDisplayMetrics().density;
        float r = 3.2f * d;
        float activeExtra = 10f * d;
        float gap = 9f * d;

        float totalW = (pageCount - 1) * (r * 2f + gap) + r * 2f + activeExtra;
        float x = (getWidth() - totalW) * 0.5f;
        float cy = getHeight() * 0.5f;

        for (int i = 0; i < pageCount; i++) {
            float dist = Math.max(0f, 1f - Math.abs(i - currentPosition));
            float w = r * 2f + activeExtra * dist;
            pill.set(x, cy - r, x + w, cy + r);

            fillPaint.setShader(new LinearGradient(pill.left, pill.top, pill.right, pill.bottom,
                    new int[]{
                            dist > 0.2f ? 0xEEFFFFFF : 0x55FFFFFF,
                            dist > 0.2f ? 0xAAE0F7FF : 0x22FFFFFF
                    }, null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(pill, r, r, fillPaint);

            strokePaint.setStrokeWidth(0.9f * d);
            strokePaint.setColor(dist > 0.2f ? 0xAAFFFFFF : 0x44FFFFFF);
            canvas.drawRoundRect(pill, r, r, strokePaint);

            x += w + gap;
        }
    }
}

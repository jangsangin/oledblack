package com.leseraphim.oledblack;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** 동그란 체크 표시 */
final class CheckView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tick = new Path();
    private boolean checked;

    CheckView(Context context) {
        super(context);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    void setChecked(boolean value) {
        checked = value;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float s = Math.min(getWidth(), getHeight());
        if (!checked) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(s * 0.06f);
            paint.setColor(0xFF6E6E6E);
            canvas.drawCircle(s / 2, s / 2, s * 0.46f, paint);
            return;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(MainActivity.BLUE);
        canvas.drawCircle(s / 2, s / 2, s / 2, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(s * 0.1f);
        paint.setColor(0xFFFFFFFF);
        tick.rewind();
        tick.moveTo(s * 0.31f, s * 0.52f);
        tick.lineTo(s * 0.45f, s * 0.65f);
        tick.lineTo(s * 0.70f, s * 0.36f);
        canvas.drawPath(tick, paint);
    }
}

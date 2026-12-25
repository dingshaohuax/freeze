package dev.local.ramreturn;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.widget.*;

/** The caller owns the state. A click only requests a change, which it may reject. */
final class FrostSwitch extends CompoundButton {
    private final FrostUi ui;
    private final boolean master;
    private boolean multi;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mark = new Path();
    private ValueAnimator animator;
    private float progress;
    private final android.animation.ArgbEvaluator blend = new android.animation.ArgbEvaluator();

    FrostSwitch(FrostUi ui, boolean master, Runnable change) {
        super(ui.a);
        this.ui = ui;
        this.master = master;
        setButtonDrawable(null);
        setBackground(null);
        setPadding(0, 0, 0, 0);
        setMinHeight(ui.dp(48));
        setMinWidth(ui.dp(master ? 60 : 54));
        setOnClickListener(v -> change.run());
    }

    @Override
    public void toggle() {} // Do not announce unconfirmed changes.

    @Override
    public CharSequence getAccessibilityClassName() {
        return multi ? CheckBox.class.getName() : Switch.class.getName();
    }

    void bind(boolean on, boolean check, boolean smooth) {
        if (on == isChecked() && check == multi && smooth) return;
        if (animator != null) animator.cancel();
        multi = check;
        setChecked(on);
        float next = on ? 1f : 0f;
        if (smooth && isAttachedToWindow() && progress != next) {
            animator = ValueAnimator.ofFloat(progress, next);
            animator.setDuration(175);
            animator.addUpdateListener(
                    v -> {
                        progress = (Float) v.getAnimatedValue();
                        invalidate();
                    });
            animator.start();
        } else {
            progress = next;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float k = getResources().getDisplayMetrics().density;
        canvas.save();
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        canvas.scale(k, k);
        int on = ui.dark ? 0xff498dfb : 0xff2475ee;
        int off = ui.dark ? 0xff505d72 : master ? 0xffa5bad1 : 0xffced4df;
        int track = (int) blend.evaluate(progress, off, on);
        paint.setStyle(Paint.Style.FILL);
        if (multi) {
            paint.setColor(track);
            canvas.drawCircle(0, 0, 11, paint);
            if (progress < 1) {
                paint.setColor(ui.paper);
                canvas.drawCircle(0, 0, 9.4f * (1 - progress), paint);
            }
            if (isChecked()) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setStrokeWidth(2);
                mark.rewind();
                mark.moveTo(-5, 0);
                mark.lineTo(-1.5f, 3.5f);
                mark.lineTo(5.2f, -3.4f);
                paint.setColor(Color.WHITE);
                canvas.drawPath(mark, paint);
            }
        } else {
            float w = master ? 26 : 21, h = master ? 15.5f : 12.5f;
            paint.setColor(track);
            canvas.drawRoundRect(-w, -h, w, h, h, h, paint);
            float x = (w - h) * (progress * 2 - 1);
            float size = h - (isPressed() ? 1.3f : 2.2f);
            paint.setColor(0x20112244);
            canvas.drawCircle(x, .65f, size + .25f, paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x, 0, size, paint);
        }
        canvas.restore();
    }
}

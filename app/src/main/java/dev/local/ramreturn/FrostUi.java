package dev.local.ramreturn;

import android.animation.*;
import android.app.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.view.animation.*;
import android.widget.*;

final class FrostUi {
    final Activity a;
    final boolean dark;
    final int bg, paper, soft, ink, sub, blue, tint, line, red, sky, dim;
    private final float density;

    FrostUi(Activity a) {
        this.a = a;
        dark =
                (a.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                        == Configuration.UI_MODE_NIGHT_YES;
        density = a.getResources().getDisplayMetrics().density;
        bg = dark ? 0xff10141c : 0xfff4f6fa;
        paper = dark ? 0xff1a202b : 0xffffffff;
        soft = dark ? 0xff272f3d : 0xfff1f3f7;
        ink = dark ? 0xfff1f5ff : 0xff151e2d;
        sub = dark ? 0xffa9b6ca : 0xff657085;
        dim = dark ? 0xff8f9db2 : 0xff778399;
        blue = dark ? 0xff83b6ff : 0xff1766dd;
        tint = dark ? 0xff223d63 : 0xffeaf3ff;
        line = dark ? 0xff2a3341 : 0xffedf0f5;
        red = dark ? 0xffff9188 : 0xffc53a2d;
        sky = dark ? 0xff111e32 : 0xffedf6ff;
    }

    int dp(float n) {
        return Math.round(n * density);
    }

    void bars(int top, int bottom) {
        Window w = a.getWindow();
        w.setStatusBarColor(top);
        w.setNavigationBarColor(bottom);
        w.setNavigationBarDividerColor(bottom);
        w.getDecorView()
                .setSystemUiVisibility(
                        dark
                                ? 0
                                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                                        | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    TextView text(String s, float size, int color, boolean bold) {
        TextView v = new TextView(a);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setIncludeFontPadding(false);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return v;
    }

    LinearLayout group(boolean vertical) {
        LinearLayout v = new LinearLayout(a);
        v.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    Drawable hit(int base, float r) {
        return new RippleDrawable(
                ColorStateList.valueOf(dark ? 0x2288bbff : 0x161363c4),
                round(base, r),
                round(Color.WHITE, r));
    }

    void flex(LinearLayout parent, View v, int gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.leftMargin = dp(gap);
        parent.addView(v, p);
    }

    void put(LinearLayout parent, View v, int gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(gap);
        parent.addView(v, p);
    }

    void press(View v, Runnable r) {
        v.setFocusable(true);
        v.setOnClickListener(x -> r.run());
    }

    TextView button(String title, boolean primary, Runnable action) {
        TextView v = text(title, 16, primary ? Color.WHITE : ink, true);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(48));
        v.setPadding(dp(8), dp(8), dp(8), dp(8));
        v.setBackground(hit(primary ? 0xff1767e2 : soft, 24));
        press(v, action);
        return v;
    }

    View icon(String name, int color, int sizeDp) {
        return new Glyph(a, name, color, dp(sizeDp));
    }

    View tool(String name, String desc, Runnable action) {
        FrameLayout v = new FrameLayout(a);
        v.setBackground(hit(0, 24));
        v.setContentDescription(desc);
        v.addView(
                icon(name, ink, 22), new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        press(v, action);
        return v;
    }

    Dialog sheet(View content) {
        Dialog d =
                new Dialog(
                        a,
                        dark
                                ? android.R.style.Theme_Material_Dialog_NoActionBar
                                : android.R.style.Theme_Material_Light_Dialog_NoActionBar);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.getDecorView().setPadding(0, 0, 0, 0);
        w.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        w.setDimAmount(dark ? .58f : .36f);
        w.setWindowAnimations(R.style.FreezeSheet);
        w.setNavigationBarColor(paper);
        w.setNavigationBarDividerColor(paper);
        w.getDecorView().setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        FrameLayout outer = new FrameLayout(a);
        GradientDrawable skin = round(paper, 0);
        float r = dp(26);
        skin.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
        outer.setBackground(skin);
        ScrollView scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.addView(content, -1, -2);
        outer.addView(scroll, -1, -2);
        d.setContentView(outer);
        w.setLayout(
                Math.min(a.getResources().getDisplayMetrics().widthPixels, dp(560)),
                WindowManager.LayoutParams.WRAP_CONTENT);
        d.setCanceledOnTouchOutside(true);
        return d;
    }

    void confirm(String title, String message, String positive, boolean danger, Runnable action) {
        if (a.isFinishing() || a.isDestroyed()) return;
        LinearLayout box = group(true);
        box.setPadding(dp(22), dp(25), dp(22), dp(19));
        box.addView(text(title, 20, ink, true), -1, -2);
        TextView body = text(message, 15, sub, false);
        body.setLineSpacing(dp(4), 1);
        put(box, body, 12);
        Dialog d = sheet(box);
        LinearLayout buttons = group(false);
        flex(buttons, button("取消", false, d::dismiss), 0);
        TextView ok =
                button(
                        positive,
                        true,
                        () -> {
                            d.dismiss();
                            action.run();
                        });
        if (danger) ok.setBackground(hit(0xffcc4239, 24));
        flex(buttons, ok, 12);
        put(box, buttons, 24);
        d.show();
    }

    private static final class Glyph extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String name;
        private final int edge;
        private final Path path = new Path();

        Glyph(Activity a, String n, int color, int size) {
            super(a);
            name = n;
            edge = size;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            p.setColor(color);
            p.setStrokeWidth(1.85f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(resolveSize(edge, w), resolveSize(edge, h));
        }

        private void stroke(Canvas c, float... pair) {
            path.reset();
            path.moveTo(pair[0], pair[1]);
            for (int i = 2; i < pair.length; i += 2) path.lineTo(pair[i], pair[i + 1]);
            c.drawPath(path, p);
        }

        @Override
        protected void onDraw(Canvas c) {
            float k = Math.min(getWidth(), getHeight()) / 24f;
            c.translate((getWidth() - k * 24) / 2f, (getHeight() - k * 24) / 2f);
            c.scale(k, k);
            c.save();
            switch (name) {
                case "search":
                    c.drawCircle(10.3f, 10.3f, 7.6f, p);
                    c.drawLine(16, 16, 21, 21, p);
                    break;
                case "settings":
                    path.reset();
                    for (int i = 0; i < 6; i++) {
                        double angle = Math.toRadians(i * 60 - 90);
                        for (int j = 0; j < 4; j++) {
                            double at =
                                    angle
                                            + Math.toRadians(
                                                    j == 0 ? -17 : j == 1 ? -10 : j == 2 ? 10 : 17);
                            float len = (j == 1 || j == 2) ? 10.4f : 8.35f;
                            float x = 12 + (float) Math.cos(at) * len,
                                    y = 12 + (float) Math.sin(at) * len;
                            if (i == 0 && j == 0) path.moveTo(x, y);
                            else path.lineTo(x, y);
                        }
                    }
                    path.close();
                    c.drawPath(path, p);
                    c.drawCircle(12, 12, 3.5f, p);
                    break;
                case "back":
                    stroke(c, 14, 4, 6, 12, 14, 20);
                    break;
                case "next":
                    stroke(c, 9, 5, 16, 12, 9, 19);
                    break;
                case "close":
                    c.drawLine(6, 6, 18, 18, p);
                    c.drawLine(6, 18, 18, 6, p);
                    break;
                case "check":
                    stroke(c, 4, 12, 9.5f, 17.5f, 20, 6.5f);
                    break;
                case "batch":
                    c.drawRoundRect(3, 3, 21, 21, 4, 4, p);
                    stroke(c, 7.4f, 12, 10.6f, 15.3f, 16.8f, 8.9f);
                    break;
                case "refresh":
                    c.drawArc(3, 3, 21, 21, -201, 153, false, p);
                    stroke(c, 18, 2, 18.7f, 6.6f, 14, 6.7f);
                    c.rotate(180, 12, 12);
                    c.drawArc(3, 3, 21, 21, -201, 153, false, p);
                    stroke(c, 18, 2, 18.7f, 6.6f, 14, 6.7f);
                    break;
                case "repair":
                    c.drawRoundRect(2.5f, 2.5f, 9.7f, 9.7f, 1.65f, 1.65f, p);
                    c.drawRoundRect(14, 2.5f, 21.2f, 9.7f, 1.65f, 1.65f, p);
                    c.drawRoundRect(2.5f, 14, 9.7f, 21.2f, 1.65f, 1.65f, p);
                    c.drawLine(13.8f, 17.6f, 21.4f, 17.6f, p);
                    c.drawLine(17.6f, 13.8f, 17.6f, 21.4f, p);
                    break;
                case "apps":
                    for (int i = 0; i < 4; i++) {
                        c.drawRoundRect(2.8f, 2.8f, 10.1f, 10.1f, 2, 2, p);
                        c.rotate(90, 12, 12);
                    }
                    break;
                case "clock":
                    c.drawCircle(12, 12, 9.4f, p);
                    stroke(c, 12, 6.5f, 12, 12, 16, 14);
                    break;
                case "shield":
                    path.reset();
                    path.moveTo(12, 2);
                    path.lineTo(21, 5);
                    path.lineTo(21, 10);
                    path.quadTo(21, 18, 12, 22);
                    path.quadTo(3, 18, 3, 10);
                    path.lineTo(3, 5);
                    path.close();
                    c.drawPath(path, p);
                    stroke(c, 8, 11.5f, 11, 14.5f, 16, 9);
                    break;
                case "info":
                    c.drawCircle(12, 12, 9.5f, p);
                    c.drawLine(12, 11, 12, 16.7f, p);
                    c.drawPoint(12, 7.5f, p);
                    break;
                case "help":
                    c.drawCircle(12, 12, 9.5f, p);
                    path.reset();
                    path.moveTo(9.2f, 9.3f);
                    path.cubicTo(9.4f, 5.8f, 15, 5.8f, 15, 9.2f);
                    path.cubicTo(15, 11.5f, 12, 11.7f, 12, 13.8f);
                    c.drawPath(path, p);
                    c.drawPoint(12, 17, p);
                    break;
                case "snow":
                default:
                    for (int i = 0; i < 6; i++) {
                        c.drawLine(12, 12, 12, 1.6f, p);
                        stroke(c, 9, 4, 12, 7, 15, 4);
                        c.rotate(60, 12, 12);
                    }
            }
            c.restore();
        }
    }
}

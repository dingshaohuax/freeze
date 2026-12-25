package dev.local.ramreturn;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Normalize legacy square and inset launcher artwork without modifying desktop shortcuts. */
final class AppBadge {
    private AppBadge() {}

    static Bitmap render(Drawable source, int size) {
        Bitmap raster = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Rect before = new Rect(source.getBounds());
        source.setBounds(0, 0, size, size);
        source.draw(new Canvas(raster));
        source.setBounds(before);
        int[] pixels = new int[size * size];
        raster.getPixels(pixels, 0, size, 0, 0, size, size);
        int inset = size / 7;
        for (int i = 0; i < pixels.length && inset > 0; i++) {
            if (Color.alpha(pixels[i]) < 42) continue;
            int x = i % size, y = i / size;
            inset = Math.min(inset, Math.min(Math.min(x, y), size - 1 - Math.max(x, y)));
        }
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float radius = size * .24f;
        RectF rect = new RectF(0, 0, size, size);
        p.setColor(Color.WHITE);
        c.drawRoundRect(rect, radius, radius, p);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        int pad = inset > 0 ? (int) (inset * .64f) : 0;
        c.drawBitmap(raster, new Rect(pad, pad, size - pad, size - pad), rect, p);
        p.setXfermode(null);
        p.setColor(0x100c294c);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(size / 78f);
        rect.inset(size / 156f, size / 156f);
        c.drawRoundRect(rect, radius, radius, p);
        return out;
    }
}

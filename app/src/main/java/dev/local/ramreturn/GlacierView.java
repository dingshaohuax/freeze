package dev.local.ramreturn;

import android.graphics.*;
import android.view.View;

/**
 * Original, static ice panorama. Let Android cache the display list instead of allocating a
 * full-size bitmap.
 */
final class GlacierView extends View {
    private final FrostUi ui;
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RadialGradient light;
    private Canvas c;

    GlacierView(FrostUi ui) {
        super(ui.a);
        this.ui = ui;
        light = new RadialGradient(63, 102, 190, color(0xc5ffffff, 0x221773c4),
                0x00ffffff, Shader.TileMode.CLAMP);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private int color(int light, int night) {
        return ui.dark ? night : light;
    }

    private void shape(int fill, float... xy) {
        path.rewind();
        path.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
        path.close();
        brush.setShader(null);
        brush.setColor(fill);
        c.drawPath(path, brush);
    }

    private void mist(float top, float end, int start, int stop) {
        brush.setColor(Color.WHITE);
        brush.setShader(new LinearGradient(0, top, 0, end, start, stop, Shader.TileMode.CLAMP));
        c.drawRect(0, top, 360, end, brush);
        brush.setShader(null);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        c = canvas;
        c.save();
        c.scale(getWidth() / 360f, getHeight() / 225f);
        mist(0, 225, ui.sky, color(0xffc6e4ff, 0xff1e446e));
        brush.setShader(light);
        c.drawRect(0, 0, 360, 225, brush);
        int snow = color(0xfffafdff, 0xff8eafe3), pale = color(0xffe4f3ff, 0xff6d90bc);
        int ice = color(0xffcbebff, 0xff507aaf), shadow = color(0xff9bc6f3, 0xff345f98);
        int shade = color(0xff77a9e4, 0xff234d85), blue = color(0xff538ed8, 0xff173766);
        int cliff = color(0xff326fc1, 0xff122d56);
        shape(
                color(0x7fffffff, 0x1babc9ff),
                168,
                120,
                238,
                112,
                306,
                112,
                360,
                109,
                360,
                110,
                277,
                115,
                213,
                116);
        shape(color(0x88ffffff, 0x26abc9ff), 292, 123, 360, 116, 360, 119);
        shape(color(0x66ffffff, 0x15abc9ff), 0, 144, 64, 141, 136, 145, 85, 144, 0, 147);
        // Distant snow fields.
        shape(
                pale, 0, 145, 17, 149, 39, 141, 48, 144, 71, 138, 88, 143, 109, 140, 137, 149, 154,
                142, 164, 143, 182, 135, 194, 139, 211, 134, 237, 143, 260, 145, 288, 140, 317, 136,
                326, 131, 346, 137, 360, 126, 360, 225, 0, 225);
        shape(
                snow, 87, 160, 139, 149, 154, 142, 170, 144, 182, 135, 195, 139, 211, 134, 238, 148,
                202, 168);
        shape(
                ice, 182, 135, 192, 146, 198, 146, 201, 151, 218, 155, 200, 168, 173, 166, 183, 150,
                178, 152, 183, 144);
        shape(ice, 137, 149, 154, 142, 143, 151, 156, 148, 112, 173, 56, 173);
        shape(ice, 211, 134, 222, 141, 245, 150, 215, 150, 213, 143, 208, 144);
        shape(
                ice, 0, 157, 19, 151, 36, 152, 71, 141, 74, 144, 81, 143, 104, 151, 122, 161, 165,
                175, 177, 216, 0, 225);
        // Western ridge.
        shape(
                snow, 0, 149, 18, 151, 37, 145, 48, 146, 63, 141, 82, 151, 93, 154, 108, 160, 122,
                160, 155, 172, 205, 178, 182, 210, 0, 192);
        shape(
                shadow, 0, 149, 22, 156, 37, 145, 30, 156, 48, 146, 44, 154, 63, 141, 54, 158, 64,
                153, 50, 171, 15, 180, 0, 183);
        shape(
                ice, 63, 141, 67, 153, 74, 154, 84, 164, 79, 153, 93, 158, 102, 165, 138, 173, 164,
                183, 139, 187, 101, 181, 85, 175, 62, 174);
        shape(pale, 72, 149, 97, 155, 118, 166, 130, 166, 165, 180, 106, 163, 86, 158);
        shape(shade, 0, 154, 21, 159, 42, 166, 61, 169, 83, 180, 129, 185, 180, 198, 0, 225);
        shape(
                shadow, 0, 158, 11, 166, 30, 167, 49, 176, 76, 177, 104, 185, 128, 191, 100, 192,
                66, 183, 45, 183);
        // East summit.
        shape(
                snow, 119, 194, 157, 175, 176, 170, 186, 163, 196, 161, 214, 148, 226, 146, 243,
                135, 251, 136, 266, 126, 273, 124, 283, 116, 289, 119, 298, 128, 303, 129, 318, 142,
                328, 145, 338, 154, 360, 159, 360, 225, 165, 224);
        shape(
                pale, 134, 187, 188, 165, 196, 165, 207, 156, 219, 156, 239, 143, 246, 142, 262,
                132, 269, 131, 283, 116, 277, 131, 266, 140, 257, 142, 221, 169, 179, 182);
        shape(
                ice, 283, 116, 270, 133, 247, 148, 235, 159, 218, 169, 223, 163, 241, 149, 257, 141,
                270, 131);
        shape(
                shadow, 283, 116, 286, 126, 294, 139, 300, 143, 314, 163, 324, 168, 312, 149, 340,
                162, 360, 176, 360, 203, 269, 184, 220, 182, 240, 161, 250, 158, 258, 147, 270, 139,
                269, 135, 277, 131);
        shape(
                shade, 283, 116, 286, 131, 282, 138, 292, 146, 295, 156, 310, 164, 300, 161, 304,
                169, 288, 157, 277, 160, 234, 185, 270, 157, 276, 147, 271, 149, 280, 140, 277,
                136);
        shape(ice, 288, 124, 301, 135, 311, 151, 298, 140);
        shape(shade, 303, 129, 318, 142, 333, 150, 341, 160, 321, 154, 311, 141);
        shape(snow, 283, 116, 278, 131, 266, 137, 271, 133, 267, 133, 259, 140, 260, 136, 273, 128);
        shape(snow, 261, 140, 266, 140, 250, 151, 255, 150, 239, 160, 245, 154);
        shape(pale, 222, 175, 253, 156, 250, 161, 218, 181, 213, 180);
        shape(
                shadow, 170, 185, 190, 173, 205, 170, 227, 155, 241, 149, 202, 178, 184, 181, 162,
                194);
        shape(
                ice, 119, 196, 150, 184, 182, 179, 161, 187, 176, 184, 198, 181, 233, 173, 204, 192,
                146, 209);
        shape(
                blue, 360, 140, 336, 154, 320, 155, 302, 165, 278, 168, 263, 176, 237, 177, 206,
                191, 173, 199, 360, 216);
        shape(shade, 360, 144, 342, 157, 322, 158, 306, 167, 319, 157, 338, 153);
        shape(shadow, 360, 140, 337, 151, 317, 155, 297, 164, 298, 167, 312, 158, 338, 154);
        shape(shade, 286, 168, 271, 177, 233, 182, 186, 201, 207, 191, 242, 177);
        mist(144, 216, 0x00e8f6ff, color(0xd3ecf7ff, 0x99334966));
        shape(shade, 0, 174, 24, 179, 52, 181, 70, 186, 117, 194, 165, 207, 0, 224);
        shape(blue, 0, 178, 34, 186, 55, 188, 66, 193, 124, 204, 0, 216);
        shape(
                blue, 360, 167, 334, 175, 320, 175, 295, 184, 278, 185, 235, 196, 203, 206, 175,
                216, 360, 216);
        shape(
                cliff, 360, 176, 346, 182, 333, 183, 313, 190, 295, 191, 272, 199, 220, 209, 360,
                217);
        mist(176, 225, 0x00dfedff, color(0x9bd1e6ff, 0x8c16243c));
        c.restore();
        c = null;
    }
}

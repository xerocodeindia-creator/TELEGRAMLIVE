package com.aisha.team;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.PowerManager;
import android.os.SystemClock;

import java.util.Random;

/** v8.5: the page background of a look: a soft gradient with a quiet movement on it, about 30 pictures a second, only while it can be seen.
 *  With the battery saver on it stands still. */
final class Sky extends Drawable implements Runnable {
    static final String[] NAME = { "None", "Stars", "Snow", "Rain", "Bubbles", "Fireflies", "Aurora", "Waves", "Meteors", "Petals", "Rupees", "Confetti" };
    private static final int[] MANY = { 0, 60, 46, 40, 20, 24, 0, 0, 40, 20, 16, 30 };
    private final int look, move, light, soft, base; private final float d; private final boolean still; private final int[] mix;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Path path = new Path(); private final RectF r = new RectF(); private final Matrix m = new Matrix();
    private Shader page; private final RadialGradient[] glow = new RadialGradient[3];
    private final float[][] q; private final long born = SystemClock.uptimeMillis(); private boolean waiting; float test = -1;

    Sky(Context c, int look, int tone, int move, int base) {
        this.look = look; this.move = move; this.base = base; d = c.getResources().getDisplayMetrics().density;
        light = Skin.map(look, tone, 0xFF8DB4FF); soft = Skin.map(look, tone, 0xFF2F6BFF); mix = new int[]{ light, Looks.COLOR[look][(tone + 1) % 6], Looks.COLOR[look][(tone + 4) % 6], 0xFFFFD98A };
        PowerManager w = (PowerManager) c.getSystemService(Context.POWER_SERVICE); still = w != null && w.isPowerSaveMode();
        Random x = new Random(7); q = new float[MANY[move]][]; for (int i = 0; i < q.length; i++) q[i] = new float[]{ x.nextFloat(), x.nextFloat(), x.nextFloat(), x.nextFloat() };
        p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Glass.font(c, true));
    }
    @Override protected void onBoundsChange(Rect b) {
        page = look == 0 ? null : new LinearGradient(0, b.top, 0, b.bottom, Looks.PAGE[look][0], Looks.PAGE[look][1], Shader.TileMode.CLAMP);
        for (int i = 0; i < 3; i++) glow[i] = new RadialGradient(0, 0, 1, (i == 1 ? mix[1] : i == 2 ? mix[2] : soft) & 0xFFFFFF | 0x70000000, (i == 1 ? mix[1] : i == 2 ? mix[2] : soft) & 0xFFFFFF, Shader.TileMode.CLAMP);
    }
    private static int fade(int c, float a) { return c & 0xFFFFFF | Math.max(0, Math.min(255, (int) (a * 255))) << 24; }
    private static float part(float v) { return v - (float) Math.floor(v); }

    @Override public void draw(Canvas c) {
        Rect b = getBounds(); float w = b.width(), h = b.height(), t = test >= 0 ? test : still ? 8 : (SystemClock.uptimeMillis() - born) / 1000f + 8;
        p.setStyle(Paint.Style.FILL); p.setColor(base); p.setShader(page); c.drawRect(b, p); p.setShader(null);
        if (move == 0 || w <= 0 || h <= 0) return;
        c.save(); c.clipRect(b); c.translate(b.left, b.top);
        float k = Math.min(1, w / (300 * d)); // small samples have small things
        switch (move) {
            case 6: for (int i = 0; i < 3; i++) { float x = w * (.5f + .45f * (float) Math.sin(t * .22f + i * 2.1f)), y = h * (.2f + .3f * i + .1f * (float) Math.cos(t * .3f + i)), s = w * (.75f + .12f * (float) Math.sin(t * .4f + i)); m.setScale(s, s * .7f); m.postTranslate(x, y); glow[i].setLocalMatrix(m); p.setShader(glow[i]); p.setAlpha(255); c.drawRect(0, 0, w, h, p); } p.setShader(null); break;
            case 7: for (int i = 0; i < 4; i++) { float top = h * (.62f + i * .1f), a = 16 * d * k; path.reset(); path.moveTo(0, h); for (int s = 0; s <= 24; s++) path.lineTo(w * s / 24, top + a * (float) Math.sin(s * .42f + t * (.7f + i * .22f) + i * 1.7f)); path.lineTo(w, h); path.close(); p.setColor(fade(i % 2 == 0 ? soft : light, .16f)); c.drawPath(path, p); } break;
            default: for (int i = 0; i < q.length; i++) one(c, i, q[i], t, w, h, k);
        }
        c.restore();
        if (!still && test < 0 && isVisible() && getCallback() != null && !waiting) { waiting = true; scheduleSelf(this, SystemClock.uptimeMillis() + 33); }
    }
    private void one(Canvas c, int i, float[] v, float t, float w, float h, float k) {
        float x = v[0] * w, z = (1 + v[2] * 2) * d * Math.max(.6f, k), y;
        switch (move) {
            case 1: p.setColor(fade(i % 5 == 0 ? light : 0xFFFFFFFF, .25f + .65f * Math.abs((float) Math.sin(t * (.5f + v[3]) + v[0] * 9)))); c.drawCircle(x, v[1] * h, z * .62f, p); break;
            case 2: y = part(v[1] + t * (.03f + v[2] * .04f)) * (h + 20 * d) - 10 * d; p.setColor(fade(0xFFFFFFFF, .35f + v[3] * .5f)); c.drawCircle(x + 14 * d * k * (float) Math.sin(t * .7f + v[3] * 6), y, z * 1.15f, p); break;
            case 3: y = part(v[1] + t * (.55f + v[2] * .5f)) * (h + 60 * d) - 30 * d; p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(1.3f * d); p.setColor(fade(light, .18f + v[3] * .32f)); c.drawLine(x, y, x - 3 * d * k, y + (14 + v[2] * 12) * d * k, p); p.setStyle(Paint.Style.FILL); break;
            case 4: y = h + 30 * d - part(v[1] + t * (.03f + v[2] * .04f)) * (h + 60 * d); z = (5 + v[3] * 15) * d * k; x += 10 * d * k * (float) Math.sin(t * .8f + v[0] * 8); p.setColor(fade(soft, .2f)); c.drawCircle(x, y, z, p); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.2f * d); p.setColor(fade(light, .5f)); c.drawCircle(x, y, z, p); p.setStyle(Paint.Style.FILL); p.setColor(fade(0xFFFFFFFF, .5f)); c.drawCircle(x - z * .35f, y - z * .35f, z * .16f, p); break;
            case 5: x += 30 * d * k * (float) Math.sin(t * .4f + v[2] * 9); y = v[1] * h + 24 * d * k * (float) Math.cos(t * .5f + v[3] * 9); float g = .2f + .8f * Math.abs((float) Math.sin(t * .9f + v[3] * 7)); int f = i % 2 == 0 ? light : 0xFFFFE58A; p.setColor(fade(f, .16f * g)); c.drawCircle(x, y, z * 3.2f, p); p.setColor(fade(f, .9f * g)); c.drawCircle(x, y, z * .9f, p); break;
            case 8: if (i < 6) { float s = part(t * (.12f + v[2] * .07f) + v[1]); if (s > .35f) break; s /= .35f; float sx = w * (v[0] * .9f + .3f) - s * w * .6f, sy = h * v[3] * .6f + s * w * .6f, tail = 46 * d * k; p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(2 * d * k); p.setShader(new LinearGradient(sx, sy, sx + tail, sy - tail, fade(0xFFFFFFFF, 1 - s), 0x00FFFFFF, Shader.TileMode.CLAMP)); p.setColor(0xFFFFFFFF); c.drawLine(sx, sy, sx + tail, sy - tail, p); p.setShader(null); p.setStyle(Paint.Style.FILL); } else { p.setColor(fade(0xFFFFFFFF, .2f + .5f * Math.abs((float) Math.sin(t * .6f + v[3] * 9)))); c.drawCircle(x, v[1] * h, z * .5f, p); } break;
            case 9: case 11: y = part(v[1] + t * (.035f + v[2] * .04f)) * (h + 40 * d) - 20 * d; x += 24 * d * k * (float) Math.sin(t * .6f + v[3] * 7); c.save(); c.translate(x, y); c.rotate(t * (30 + v[3] * 50) + v[0] * 360); z = (5 + v[2] * 4) * d * k; p.setColor(fade(move == 9 ? i % 2 == 0 ? light : mix[1] : mix[i % 4], .72f)); if (move == 9) { r.set(-z, -z * .55f, z, z * .55f); c.drawOval(r, p); } else { r.set(-z * .7f, -z * .4f, z * .7f, z * .4f); c.drawRect(r, p); } c.restore(); break;
            case 10: y = h + 20 * d - part(v[1] + t * (.025f + v[2] * .03f)) * (h + 50 * d); p.setTextSize((14 + v[3] * 14) * d * Math.max(.5f, k)); p.setColor(fade(i % 3 == 0 ? 0xFFFFD98A : light, .22f + v[2] * .3f)); c.drawText("₹", x + 12 * d * k * (float) Math.sin(t * .7f + v[0] * 7), y, p); break;
        }
    }
    @Override public void run() { waiting = false; if (isVisible()) invalidateSelf(); }
    @Override public boolean setVisible(boolean on, boolean again) { boolean x = super.setVisible(on, again); if (!on) { unscheduleSelf(this); waiting = false; } else if (x) invalidateSelf(); return x; }
    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(android.graphics.ColorFilter f) { }
    @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
}

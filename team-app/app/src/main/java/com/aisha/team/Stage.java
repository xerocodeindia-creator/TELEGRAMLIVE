package com.aisha.team;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/** The awards stage of the leaderboard: light beams, gold dust, podium, rings, crown and laurel, all drawn as vectors.
 *  Every measure is in design units of a 390 wide phone, times u, so nothing can move into something else on another phone. */
final class Stage extends FrameLayout {
    static final int W = 390, H = 556;
    static final int[][] METAL = { { 0xFFFFF6D8, 0xFFEDCB78, 0xFFA97824, 0xFFF7E0A0 }, { 0xFFFFFFFF, 0xFFCBD4E1, 0xFF77839A, 0xFFEAF0F8 }, { 0xFFFFE6D2, 0xFFE09A67, 0xFF874A2B, 0xFFF4C29C } };
    private static final float[] STOPS = { 0, .35f, .72f, 1 };
    private static final int[][] FRONT = { { 0xFF3A2C12, 0xFF1A140C, 0xFF0B0A0C }, { 0xFF2A303D, 0xFF161A23, 0xFF0A0C12 }, { 0xFF352116, 0xFF1A120F, 0xFF0B0A0C } };
    // place: left, right, top of the block, photo size
    private static final float[][] AT = { { 131, 259, 326, 92 }, { 13, 129, 370, 70 }, { 261, 377, 392, 70 } };

    private final float u; private final Board b; private final Typeface bold, mid;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path(); private final RectF r = new RectF();
    private final View[] face = new View[3]; private final String empty;
    private float go = 1;

    Stage(Context c, Board b, float u, String empty) {
        super(c); this.b = b; this.u = u; this.empty = empty;
        bold = LeaderActivity.font(c, 800); mid = LeaderActivity.font(c, 600);
        setWillNotDraw(false); setClipChildren(false);
        for (int k = 0; k < 3; k++) {
            Board.Row x = b.place(k + 1); if (x == null) continue;
            FrameLayout f = LeaderActivity.photo(c, x.name, AT[k][3] * u, METAL[k][1]);
            f.setLayoutParams(new LayoutParams(Math.round(AT[k][3] * u), Math.round(AT[k][3] * u)));
            f.setX(cx(k) - AT[k][3] * u / 2); f.setContentDescription("Rank " + (k + 1) + ", " + x.name + ", total " + x.total());
            face[k] = f; addView(f);
        }
        set(1);
    }
    private float cx(int k) { return (AT[k][0] + AT[k][1]) / 2 * u; }
    /** How far down the block still is: third comes first, the winner last. */
    private float down(int k) { return (1 - part(k)) * 120 * u; }
    private float part(int k) { float s = k == 2 ? 0 : k == 1 ? .14f : .3f, x = Math.max(0, Math.min(1, (go - s) / .6f)); return 1 - (1 - x) * (1 - x) * (1 - x); }
    private float photoY(int k) { return AT[k][2] * u - 16 * u - 27 * u - AT[k][3] / 2 * u - 5 * u; }

    /** 0 = just opened, 1 = everything in place. */
    void set(float v) {
        go = v;
        for (int k = 0; k < 3; k++) if (face[k] != null) { face[k].setY(photoY(k) - AT[k][3] * u / 2 + down(k)); face[k].setAlpha(Math.min(1, part(k) * 1.4f)); }
        invalidate();
    }

    private static int a(int color, float a) { return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (color & 0xFFFFFF); }
    private Shader metal(int k, float x0, float y0, float x1, float y1) { return new LinearGradient(x0, y0, x1, y1, METAL[k], STOPS, Shader.TileMode.CLAMP); }
    private void plain() { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setAlpha(255); }

    private void glow(Canvas c, float x, float y, float rad, int color, float strong) {
        plain(); p.setColor(0xFFFFFFFF);
        p.setShader(new RadialGradient(x, y, rad, new int[]{ a(color, strong), a(color, strong * .35f), a(color, 0) }, new float[]{ 0, .45f, 1 }, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, rad, p); plain();
    }
    /** One soft beam: a few thin cones on each other, so its sides fade out. */
    private void beam(Canvas c, float x0, float x1, float half, float len, float strong) {
        plain();
        for (int i = 6; i >= 1; i--) {
            float h = half * i / 6f; path.reset();
            path.moveTo((x0 - 5 * i / 6f) * u, -10 * u); path.lineTo((x0 + 5 * i / 6f) * u, -10 * u); path.lineTo((x1 + h) * u, len * u); path.lineTo((x1 - h) * u, len * u); path.close();
            p.setColor(0xFFFFFFFF); p.setShader(new LinearGradient(0, 0, 0, len * u, new int[]{ a(0xFFE7AE, strong), a(0xFFE0A0, strong * .4f), a(0xFFE0A0, 0) }, new float[]{ 0, .5f, 1 }, Shader.TileMode.CLAMP));
            c.drawPath(path, p);
        }
        plain();
    }

    @Override protected void onDraw(Canvas c) {
        float w = W * u;
        glow(c, w / 2, 236 * u, 210 * u, 0xE2A63C, .34f);
        glow(c, w / 2, 250 * u, 330 * u, 0x8A5A18, .20f);
        beam(c, 46, 128, 62, 430, .050f); beam(c, 344, 262, 62, 430, .050f); beam(c, 195, 195, 78, 470, .062f);
        java.util.Random rnd = new java.util.Random(7); // the same dust every time
        for (int i = 0; i < 70; i++) {
            float x = (float) (195 + rnd.nextGaussian() * 105) * u, y = (96 + rnd.nextFloat() * 300) * u, s = (.5f + rnd.nextFloat() * rnd.nextFloat() * 1.7f) * u;
            p.setColor(a(rnd.nextInt(3) == 0 ? 0xFFF3CF : 0xEDCB78, .18f + rnd.nextFloat() * .6f)); c.drawCircle(x, y, s, p);
        }
        for (int k = 2; k >= 0; k--) { c.save(); c.translate(0, down(k)); block(c, k); c.restore(); }
        if (b.total() == 0) nobody(c);
    }

    private void block(Canvas c, int k) {
        Board.Row x = b.place(k + 1);
        float l = AT[k][0] * u, rr = AT[k][1] * u, top = AT[k][2] * u, h = 13 * u, in = 11 * u, bot = (H + 130) * u, m = (l + rr) / 2;
        if (x != null) glow(c, m, photoY(k), AT[k][3] * (k == 0 ? 1.15f : .95f) * u, METAL[k][1], k == 0 ? .42f : .24f);
        // front
        plain(); p.setShader(new LinearGradient(0, top + h, 0, (H - 20) * u, FRONT[k], new float[]{ 0, .45f, 1 }, Shader.TileMode.CLAMP));
        c.drawRect(l, top + h, rr, bot, p); plain();
        // faint shine across the front
        c.save(); c.clipRect(l, top + h, rr, bot);
        path.reset(); path.moveTo(l + (rr - l) * .10f, top + h); path.lineTo(l + (rr - l) * .42f, top + h); path.lineTo(l + (rr - l) * .06f, bot); path.lineTo(l - (rr - l) * .3f, bot); path.close();
        p.setShader(new LinearGradient(0, top, 0, top + 190 * u, a(METAL[k][0], .15f), a(METAL[k][0], 0), Shader.TileMode.CLAMP)); c.drawPath(path, p); plain(); c.restore();
        // light from the sides
        p.setStrokeWidth(Math.max(1, u)); p.setStyle(Paint.Style.STROKE);
        p.setShader(new LinearGradient(0, top + h, 0, top + 170 * u, a(METAL[k][1], .6f), a(METAL[k][1], .05f), Shader.TileMode.CLAMP));
        c.drawLine(l + u / 2, top + h, l + u / 2, bot, p); c.drawLine(rr - u / 2, top + h, rr - u / 2, bot, p); plain();
        // top face
        path.reset(); path.moveTo(l + in, top); path.lineTo(rr - in, top); path.lineTo(rr, top + h); path.lineTo(l, top + h); path.close();
        p.setShader(new LinearGradient(l, top, rr, top + h, new int[]{ a(METAL[k][2], 1), a(METAL[k][1], 1), a(METAL[k][2], 1) }, null, Shader.TileMode.CLAMP)); c.drawPath(path, p);
        p.setShader(new LinearGradient(0, top, 0, top + h, 0x66000000, 0x00000000, Shader.TileMode.CLAMP)); c.drawPath(path, p); plain();
        p.setShader(metal(k, l, 0, rr, 0)); c.drawRect(l, top + h - u, rr, top + h + 1.2f * u, p); plain();
        if (x == null) return;
        // ring, crown, laurel
        float y = photoY(k), ph = AT[k][3] / 2 * u, ring = (k == 0 ? 4.5f : 3.5f) * u;
        if (k == 0) { laurel(c, m, y, ph + 17 * u); crown(c, m, y - ph - ring - 3 * u); }
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(ring); p.setShader(metal(k, m - ph, y - ph, m + ph, y + ph)); c.drawCircle(m, y, ph + ring / 2 + .5f * u, p); plain();
        // name
        t.setTypeface(bold); t.setTextSize((k == 0 ? 17 : 15) * u); t.setTextAlign(Paint.Align.CENTER); t.setShader(null); t.setColor(LeaderActivity.INK);
        c.drawText(TextUtils.ellipsize(x.shown, t, rr - l - 4 * u, TextUtils.TruncateAt.END).toString(), m, top - 11 * u, t);
        // total
        float size = (k == 0 ? 54 : 42) * u, base = top + h + (k == 0 ? 54 : 43) * u;
        t.setTextSize(size); t.setLetterSpacing(-.03f);
        String all = LeaderActivity.num(Math.round(x.total() * go)); while (t.measureText(all) > rr - l - 16 * u && size > 12 * u) t.setTextSize(size -= u);
        t.setShader(new LinearGradient(0, base - size * .74f, 0, base, METAL[k], new float[]{ 0, .4f, .78f, 1 }, Shader.TileMode.CLAMP)); c.drawText(all, m, base, t); t.setShader(null); t.setLetterSpacing(0);
        // apps
        float gap = (k == 2 ? 18 : 20) * u, at = base + (k == 0 ? 26 : 22) * u, pad = (k == 0 ? 20 : 16) * u;
        for (int i = 0; i < Board.APPS.length; i++, at += gap) {
            p.setColor(LeaderActivity.APP[i]); c.drawCircle(l + pad + 3 * u, at - 4 * u, 3 * u, p);
            t.setTypeface(mid); t.setTextSize(12 * u); t.setTextAlign(Paint.Align.LEFT); t.setColor(LeaderActivity.MUTED); c.drawText(Board.TITLES[i], l + pad + 11 * u, at, t);
            t.setTypeface(bold); t.setTextSize(13 * u); t.setTextAlign(Paint.Align.RIGHT); t.setColor(LeaderActivity.INK); c.drawText(LeaderActivity.num(x.n[i]), rr - pad, at, t);
        }
    }

    /** Rank badges lie on the photos, so they are drawn after them. */
    @Override protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        for (int k = 0; k < 3; k++) {
            if (b.place(k + 1) == null) continue;
            float m = cx(k), y = photoY(k) + AT[k][3] / 2 * u + 3 * u + down(k), q = (k == 0 ? 13 : 11.5f) * u;
            plain(); p.setColor(LeaderActivity.BG); c.drawCircle(m, y, q + 2.5f * u, p);
            p.setShader(metal(k, m - q, y - q, m + q, y + q)); c.drawCircle(m, y, q, p); plain();
            t.setShader(null); t.setTypeface(bold); t.setTextAlign(Paint.Align.CENTER); t.setTextSize((k == 0 ? 15 : 13) * u); t.setColor(0xFF1A1408);
            c.drawText(String.valueOf(k + 1), m, y + (k == 0 ? 5.3f : 4.6f) * u, t);
        }
    }

    private void crown(Canvas c, float x, float base) {
        float w = 23 * u, h = 25 * u;
        path.reset(); path.moveTo(x - w * .78f, base); path.lineTo(x - w, base - h * .66f); path.lineTo(x - w * .46f, base - h * .36f); path.lineTo(x, base - h);
        path.lineTo(x + w * .46f, base - h * .36f); path.lineTo(x + w, base - h * .66f); path.lineTo(x + w * .78f, base); path.close();
        plain(); p.setPathEffect(new android.graphics.CornerPathEffect(2 * u)); p.setShader(metal(0, x - w, base - h, x + w, base)); c.drawPath(path, p); p.setPathEffect(null);
        c.drawCircle(x - w, base - h * .72f, 2.6f * u, p); c.drawCircle(x + w, base - h * .72f, 2.6f * u, p); c.drawCircle(x, base - h - 1.5f * u, 3 * u, p); plain();
        p.setColor(0x73402A06); r.set(x - w * .76f, base - 6.5f * u, x + w * .76f, base - 5 * u); c.drawRect(r, p);
        p.setColor(0xFF7A4E10); c.drawCircle(x, base - h * .42f, 2.2f * u, p); plain();
    }
    private void laurel(Canvas c, float x, float y, float rad) {
        plain();
        for (int side = -1; side <= 1; side += 2) {
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.3f * u); p.setColor(0xFFB88A35); r.set(x - rad, y - rad, x + rad, y + rad);
            c.drawArc(r, 90 - side * 28, -side * 100, false, p); plain();
            for (int i = 0; i < 8; i++) {
                double d = Math.toRadians(90 - side * (32 + i * 13.5)); float px = x + (float) Math.cos(d) * rad, py = y + (float) Math.sin(d) * rad;
                float along = (float) Math.toDegrees(d) - side * 90, len = (13.5f - i * .5f) * u;
                for (int o = -1; o <= 1; o += 2) { c.save(); c.translate(px, py); c.rotate(along + o * 34); leaf(c, len * (o == side ? .86f : 1)); c.restore(); }
            }
        }
        plain();
    }
    private void leaf(Canvas c, float len) {
        path.reset(); path.moveTo(0, 0); path.quadTo(len * .45f, -len * .3f, len, 0); path.quadTo(len * .45f, len * .3f, 0, 0); path.close();
        p.setShader(new LinearGradient(0, 0, len, 0, new int[]{ 0xFFA97824, 0xFFEDCB78, 0xFFFFF0C4 }, null, Shader.TileMode.CLAMP)); c.drawPath(path, p); p.setShader(null);
    }
    private void nobody(Canvas c) {
        crown(c, W / 2f * u, 206 * u);
        t.setShader(null); t.setTextAlign(Paint.Align.CENTER); t.setTypeface(bold); t.setTextSize(20 * u); t.setColor(LeaderActivity.INK); c.drawText(empty, W / 2f * u, 250 * u, t);
        t.setTypeface(mid); t.setTextSize(13 * u); t.setColor(LeaderActivity.MUTED); c.drawText("The first trade takes the top place", W / 2f * u, 274 * u, t);
    }
}

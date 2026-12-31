package com.aisha.team;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** ASHISH TEAM v7.3 (27 Dec 2026), "App Layers", the home graph he chose: the accounts of every app added up over the day, one coloured layer on
 *  the other, so the top line is all accounts. It draws itself once from left to right; new accounts float up as "+2 Choice". */
final class Layers extends View {
    private static final class App { String key, name; int[] v; int color; Bitmap logo; }
    private static String drawn = "";                              // which dates were already drawn once: no new run through on every refresh
    private static final Map<String, Integer> BEFORE = new HashMap<>(); // counts of today at the last look
    private final List<App> apps = new ArrayList<>();
    private final long from, to; private final boolean today;
    private int all, steps; private float grown = 1, beat, float_ = 1;
    private final List<App> plusApp = new ArrayList<>(); private final List<Integer> plusN = new ArrayList<>();
    private ValueAnimator pulse; private long last;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final List<Path> fills = new ArrayList<>(), lines = new ArrayList<>();
    private float left, right, top, base, endY;

    /** @param dates names the dates that are shown · @param today the graph ends now and new accounts are announced */
    Layers(Context c, JSONObject g, String dates, boolean today) {
        super(c); this.today = today; from = g.optLong("from"); to = g.optLong("to");
        JSONArray a = g.optJSONArray("apps");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i); JSONArray v = o.optJSONArray("v");
            if (v == null || v.length() < 2) continue;
            App x = new App(); x.key = Glass.appKey(o.optString("app")); x.name = o.optString("app").replace(" One", "").replace(" FinX", "");
            x.v = new int[v.length()]; for (int k = 0; k < x.v.length; k++) x.v[k] = v.optInt(k);
            x.color = MemberCard.color(x.key.equals("hdfcsky") ? "hdfc" : x.key);
            int id = c.getResources().getIdentifier("logo_" + x.key, "drawable", c.getPackageName()); if (id != 0) x.logo = BitmapFactory.decodeResource(c.getResources(), id);
            steps = x.v.length - 1; all += end(x); apps.add(x);
        }
        apps.sort((x, y) -> end(x) - end(y)); // the biggest layer on top
        StringBuilder say = new StringBuilder("Graph: " + all + " accounts"); for (App x : apps) say.append(", ").append(x.name).append(" ").append(end(x)); setContentDescription(say);
        if (today) {
            boolean known = BEFORE.containsKey("@" + dates);
            for (App x : apps) { Integer n = BEFORE.get(x.key); if (known && end(x) > (n == null ? 0 : n)) { plusApp.add(x); plusN.add(end(x) - (n == null ? 0 : n)); } }
            BEFORE.clear(); BEFORE.put("@" + dates, 1); for (App x : apps) BEFORE.put(x.key, end(x));
            if (!plusApp.isEmpty()) { float_ = 0; ValueAnimator f = ValueAnimator.ofFloat(0, 1); f.setDuration(3200); f.setInterpolator(new LinearInterpolator()); f.addUpdateListener(x -> { float_ = (float) x.getAnimatedValue(); invalidate(); }); f.start(); }
        }
        if (!drawn.equals(dates)) { drawn = dates; grown = 0; ValueAnimator r = ValueAnimator.ofFloat(0, 1); r.setDuration(1300); r.setInterpolator(new DecelerateInterpolator(1.6f)); r.addUpdateListener(x -> { grown = (float) x.getAnimatedValue(); invalidate(); }); r.start(); }
    }
    private static int end(App x) { return x.v[x.v.length - 1]; }
    private float d(float v) { return v * getResources().getDisplayMetrics().density; }
    private static int fade(int c, int a) { return (c & 0xFFFFFF) | (a << 24); }

    // The ring around the last point breathes only while the page can be seen.
    private void run(boolean on) {
        if (pulse != null) { pulse.cancel(); pulse = null; }
        if (!on || !today || all == 0) return;
        pulse = ValueAnimator.ofFloat(0, 1); pulse.setDuration(1800); pulse.setRepeatCount(ValueAnimator.INFINITE); pulse.setInterpolator(new LinearInterpolator());
        pulse.addUpdateListener(x -> { long t = android.os.SystemClock.uptimeMillis(); if (t - last < 40) return; last = t; beat = (float) x.getAnimatedValue(); postInvalidateOnAnimation(); });
        pulse.start();
    }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); run(getWindowVisibility() == VISIBLE); }
    @Override protected void onDetachedFromWindow() { run(false); super.onDetachedFromWindow(); }
    @Override protected void onWindowVisibilityChanged(int v) { super.onWindowVisibilityChanged(v); run(v == VISIBLE); }

    private float y(int n) { return base - (base - top) * n / Math.max(1f, all * 1.02f); }
    private float x(int i) { return left + (right - left) * i / steps; }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        left = d(2); right = w - d(all >= 1000 ? 84 : 72); top = d(16); base = h - d(19);
        fills.clear(); lines.clear();
        if (steps == 0) return;
        int[] under = new int[steps + 1];
        for (App a : apps) {
            int[] over = new int[steps + 1]; for (int i = 0; i <= steps; i++) over[i] = under[i] + a.v[i];
            Path l = new Path(), f = new Path(); l.moveTo(x(0), y(over[0])); curve(l, over, false);
            f.moveTo(x(0), y(over[0])); curve(f, over, false); f.lineTo(x(steps), y(under[steps])); curve(f, under, true); f.close();
            fills.add(f); lines.add(l); under = over;
        }
        endY = y(all);
    }
    /** Every second step is a point of the curve, which keeps it smooth, never below or above the real numbers. */
    private void curve(Path q, int[] v, boolean back) {
        int k = 2, n = steps / k + 1; float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) { xs[i] = x(i * k); ys[i] = y(v[i * k]); }
        smooth(q, xs, ys, back);
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth();
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1, d(.8f))); p.setColor(Skin.c(0x12FFFFFF));
        for (int i = 0; i <= 4; i++) { float q = base - (base - top) * i / 4; c.drawLine(left, q, w, q, p); }
        p.setStyle(Paint.Style.FILL); p.setTypeface(Glass.font(getContext(), false)); p.setTextSize(d(9.5f)); p.setColor(Skin.c(0xFF9DB0DA)); times(c);
        if (all == 0 || steps == 0) { p.setTypeface(Glass.font(getContext(), true)); p.setTextSize(d(13)); p.setTextAlign(Paint.Align.CENTER); c.drawText("No accounts yet", w / 2, (top + base) / 2, p); return; }

        c.save(); c.clipRect(0, 0, left + (right - left + d(6)) * grown, getHeight());
        for (int i = 0; i < apps.size(); i++) {
            int col = apps.get(i).color;
            p.setStyle(Paint.Style.FILL); p.setShader(new LinearGradient(0, top, 0, base, fade(col, 0xDC), fade(col, 0x40), Shader.TileMode.CLAMP)); c.drawPath(fills.get(i), p); p.setShader(null);
        }
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        for (int i = 0; i < apps.size(); i++) {
            int col = apps.get(i).color; boolean first = i == apps.size() - 1;
            float[][] s = first ? new float[][]{ { 11, 0x1E }, { 7, 0x3C }, { 3, 0xFF } } : new float[][]{ { 6, 0x26 }, { 2, 0xFF } };
            for (float[] z : s) { p.setStrokeWidth(d(z[0])); p.setColor(Skin.c(fade(col, (int) z[1]))); c.drawPath(lines.get(i), p); }
            if (first) { p.setStrokeWidth(d(1)); p.setColor(Skin.c(0x99FFFFFF)); c.drawPath(lines.get(i), p); }
        }
        c.restore();
        if (grown < 0.98f) return;

        labels(c);
        int col = apps.get(apps.size() - 1).color;
        if (today) for (int i = 0; i < 2; i++) { float q = (beat + i * .5f) % 1; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d(1.5f)); p.setColor(Skin.c(fade(col, (int) (150 * (1 - q))))); c.drawCircle(right, endY, d(5) + q * d(13), p); }
        p.setStyle(Paint.Style.FILL); p.setColor(Skin.c(fade(col, 0x55))); c.drawCircle(right, endY, d(8), p); p.setColor(Skin.c(0xFFFFFFFF)); c.drawCircle(right, endY, d(5), p); p.setColor(Skin.c(col)); c.drawCircle(right, endY, d(2.5f), p);
        for (int i = 0; i < plusApp.size() && float_ < 1; i++) {
            float q = Math.max(0, Math.min(1, float_ * (1 + .25f * (plusApp.size() - 1)) - i * .25f)); if (q <= 0 || q >= 1) continue;
            tag(c, "+" + plusN.get(i) + " " + plusApp.get(i).name, plusApp.get(i).color, right - d(20), Math.max(d(12), endY - d(14) - q * d(16) + i * d(24)), 1 - q * q * q);
        }
    }
    private void tag(Canvas c, String s, int col, float cx, float cy, float a) {
        p.setTypeface(Glass.font(getContext(), true)); p.setTextSize(d(11)); p.setTextAlign(Paint.Align.CENTER);
        float w = p.measureText(s) / 2 + d(9), h = d(10.5f); cx = Math.max(w, cx);
        p.setColor(Skin.c(fade(col, (int) (255 * a)))); c.drawRoundRect(new RectF(cx - w, cy - h, cx + w, cy + h), h, h, p);
        boolean dark = (((col >> 16) & 255) * 3 + ((col >> 8) & 255) * 6 + (col & 255)) / 10 > 140;
        p.setColor(Skin.c(fade(dark ? 0x1B1204 : 0xFFFFFF, (int) (255 * a)))); c.drawText(s, cx, cy + d(4), p);
    }
    /** Logo and number next to each layer, moved apart where the layers are thin. */
    private void labels(Canvas c) {
        int n = Math.min(6, apps.size()), first = apps.size() - n; float gap = d(n > 5 ? 21 : 25), low = base - d(4), under = 0; float[] at = new float[n];
        for (int i = 0; i < first; i++) under += end(apps.get(i));
        for (int i = 0; i < n; i++) { int e = end(apps.get(first + i)); at[i] = y(Math.round(under + e / 2f)); under += e; }
        for (int i = 0; i < n; i++) at[i] = Math.min(at[i], (i == 0 ? low : at[i - 1] - gap));
        for (int i = n - 1; i >= 0; i--) at[i] = Math.max(at[i], i == n - 1 ? top + d(4) : at[i + 1] + gap);
        for (int i = 0; i < n; i++) {
            App a = apps.get(first + i); float r = d(9), cx = right + d(23), cy = at[i];
            p.setStyle(Paint.Style.FILL); p.setColor(Skin.c(0xFFFFFFFF)); 
            if (a.logo != null) c.drawBitmap(a.logo, new Rect(0, 0, a.logo.getWidth(), a.logo.getHeight()), new RectF(cx - r, cy - r, cx + r, cy + r), p);
            else { c.drawCircle(cx, cy, r, p); p.setColor(Skin.c(0xFF1D4ED8)); p.setTypeface(Glass.font(getContext(), true)); p.setTextSize(d(10.5f)); p.setTextAlign(Paint.Align.CENTER); c.drawText(a.name.substring(0, 1), cx, cy + d(3.8f), p); }
            p.setColor(Skin.c(0xFFFFFFFF)); p.setTypeface(Glass.font(getContext(), true)); p.setTextSize(d(15)); p.setTextAlign(Paint.Align.LEFT); c.drawText(String.format(Locale.US, "%,d", end(a)), cx + r + d(5), cy + d(5.3f), p);
        }
    }
    private void times(Canvas c) {
        float y = getHeight() - d(4); long day = 86400000L, len = to - from;
        if (len <= day + 60000) {
            int hours = (int) Math.round(len / 3600000.0), step = hours > 16 ? 6 : hours > 8 ? 4 : 2; float lastX = -1000;
            String e = today ? "Now" : "12 AM"; p.setTextAlign(Paint.Align.CENTER); float limit = right - p.measureText(e) - d(12);
            for (int h = 0; h * 3600000L < len; h += step) { float q = left + (right - left) * h * 3600000f / len; if (q > limit || q - lastX < d(38)) continue; lastX = q; p.setTextAlign(h == 0 ? Paint.Align.LEFT : Paint.Align.CENTER); c.drawText((h % 12 == 0 ? 12 : h % 12) + (h < 12 ? " AM" : " PM"), q, y, p); }
            p.setTextAlign(Paint.Align.RIGHT); c.drawText(e, right + d(4), y, p); return;
        }
        p.setTextAlign(Paint.Align.LEFT); c.drawText(Ui.at("d MMM", from + 1000), left, y, p); p.setTextAlign(Paint.Align.CENTER); c.drawText(Ui.at("d MMM", from + len / 2), (left + right) / 2, y, p); p.setTextAlign(Paint.Align.RIGHT); c.drawText(Ui.at("d MMM", to - 1000), right + d(4), y, p);
    }
    /** A soft line through the points that never swings past them. The path already stands on the first point (or the last one, backwards). */
    static void smooth(Path q, float[] x, float[] y, boolean back) {
        int n = x.length; float[] m = new float[n];
        for (int i = 1; i < n - 1; i++) { float a = (y[i] - y[i - 1]) / (x[i] - x[i - 1]), b = (y[i + 1] - y[i]) / (x[i + 1] - x[i]); m[i] = a * b <= 0 ? 0 : 2 * a * b / (a + b); }
        if (n > 1) { m[0] = (y[1] - y[0]) / (x[1] - x[0]); m[n - 1] = (y[n - 1] - y[n - 2]) / (x[n - 1] - x[n - 2]); }
        if (!back) for (int i = 1; i < n; i++) { float h = (x[i] - x[i - 1]) / 3; q.cubicTo(x[i - 1] + h, y[i - 1] + h * m[i - 1], x[i] - h, y[i] - h * m[i], x[i], y[i]); }
        else for (int i = n - 1; i > 0; i--) { float h = (x[i] - x[i - 1]) / 3; q.cubicTo(x[i] - h, y[i] - h * m[i], x[i - 1] + h, y[i - 1] + h * m[i - 1], x[i - 1], y[i - 1]); }
    }
    static void forget() { drawn = ""; BEFORE.clear(); }
}

package com.aisha.team;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.util.SparseIntArray;
import android.view.View;

import java.util.Map;
import java.util.WeakHashMap;

/** ASHISH TEAM v8.5 (31 Dec 2026): everybody chooses his own look: style, colour and a moving background. It stays on this phone.
 *  The app is written in one blue palette; every colour goes through c() just before it is drawn. Blue surfaces get the colour of the style,
 *  bright blues the chosen colour, both as light as before, so every text stays readable. Green, red, yellow and the colours of the apps stay. */
final class Skin {
    static int look, tone, move; private static int kept = 0; // kept: what is saved, as one number
    /** Goes up when the look changed: open screens are built again. */
    static int ver; private static final Map<Activity, Integer> BUILT = new WeakHashMap<>();
    /** true while a picture is made that looks the same for everybody (salary slip). */
    static boolean plain;
    private static final SparseIntArray DONE = new SparseIntArray();
    /** Colours with a meaning of their own: 5paisa, HDFC, the round letters of the clients. */
    private static final int[] FIXED = { 0x4F8DFF, 0x7C8CFF, 0x65AADD, 0x6EC9CB };

    private static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("look", Context.MODE_PRIVATE); }
    static void load(Context c) { kept = prefs(c).getInt("look", 0); back(); }
    static int now() { return look * 10000 + tone * 100 + move; }
    private static void back() { set(kept / 10000, kept / 100 % 100, kept % 100); }
    /** Shown at once, not saved yet. */
    static void set(int l, int t, int m) { look = l >= 0 && l < Looks.NAME.length ? l : 0; tone = t >= 0 && t < 6 ? t : 0; move = m >= 0 && m < Sky.NAME.length ? m : 0; DONE.clear(); }
    static boolean changed() { return now() != kept; }
    static void save(Context c) { kept = now(); prefs(c).edit().putInt("look", kept).apply(); ver++; }
    static void undo() { if (changed()) back(); ver++; }

    static boolean original() { return look == 0 && tone == 0; }
    static int c(int color) {
        if (plain || look == 0 && tone == 0 || (color >>> 24) == 0) return color;
        int i = DONE.indexOfKey(color); if (i >= 0) return DONE.valueAt(i);
        int r = map(look, tone, color); DONE.put(color, r); return r;
    }
    static int[] all(int... l) { int[] o = new int[l.length]; for (int i = 0; i < l.length; i++) o[i] = c(l[i]); return o; }
    /** The fill of a card: a little see-through while the background moves. */
    static int s(int color) { int r = c(color); return move == 0 || plain || (color >>> 24) != 0xFF || light(color) > .06f ? r : r & 0xFFFFFF | 0xD9000000; }

    static int map(int look, int tone, int color) {
        if (look == 0 && tone == 0) return color;
        int rgb = color & 0xFFFFFF; for (int f : FIXED) if (f == rgb) return color;
        float r = (rgb >> 16) / 255f, g = (rgb >> 8 & 255) / 255f, b = (rgb & 255) / 255f, hi = Math.max(r, Math.max(g, b)), lo = Math.min(r, Math.min(g, b)), d = hi - lo;
        if (d < .015f) return color;
        float h = hi == r ? 60 * ((g - b) / d) : hi == g ? 60 * (2 + (b - r) / d) : 60 * (4 + (r - g) / d); if (h < 0) h += 360;
        if (h < 200 || h > 250) return color;
        float l = (hi + lo) / 2, s = d / (1 - Math.abs(2 * l - 1) + .0001f), y = light(color), hue;
        if (d >= .34f) { // a bright blue: the chosen colour
            if (look == 0 && tone == 0) return color;
            float[] a = hsl(Looks.COLOR[look][tone]); hue = a[0] + (h - 220) * .3f; s = Math.min(1, s * a[1]); if (y > .1f && y < .3f && (a[0] < 200 || a[0] > 250)) y *= 1.22f;
        } else { float[] k = Looks.SURFACE[look]; if (look == 0) return color; hue = k[0]; s = Math.min(1, s * k[1]); if (y < .06f) y *= k[2]; }
        return color & 0xFF000000 | like(hue, Math.min(1, s), y);
    }
    private static float[] hsl(int c) {
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f, hi = Math.max(r, Math.max(g, b)), lo = Math.min(r, Math.min(g, b)), d = hi - lo, l = (hi + lo) / 2;
        float h = d == 0 ? 0 : hi == r ? 60 * ((g - b) / d) : hi == g ? 60 * (2 + (b - r) / d) : 60 * (4 + (r - g) / d); return new float[]{ h < 0 ? h + 360 : h, d == 0 ? 0 : d / (1 - Math.abs(2 * l - 1) + .0001f), l };
    }
    private static float lin(float v) { return v <= .04045f ? v / 12.92f : (float) Math.pow((v + .055f) / 1.055f, 2.4f); }
    static float light(int c) { return .2126f * lin((c >> 16 & 255) / 255f) + .7152f * lin((c >> 8 & 255) / 255f) + .0722f * lin((c & 255) / 255f); }
    /** The colour of this hue that is exactly as light as wanted. */
    private static int like(float h, float s, float want) {
        float a = 0, b = 1; int o = 0; h = ((h % 360) + 360) % 360;
        for (int i = 0; i < 14; i++) { float l = (a + b) / 2; o = rgb(h, s, l); if (light(o) < want) a = l; else b = l; }
        return o;
    }
    private static int rgb(float h, float s, float l) {
        float c = (1 - Math.abs(2 * l - 1)) * s, x = c * (1 - Math.abs(h / 60 % 2 - 1)), m = l - c / 2, r = 0, g = 0, b = 0;
        if (h < 60) { r = c; g = x; } else if (h < 120) { r = x; g = c; } else if (h < 180) { g = c; b = x; } else if (h < 240) { g = x; b = c; } else if (h < 300) { r = x; b = c; } else { r = c; b = x; }
        return Math.round((r + m) * 255) << 16 | Math.round((g + m) * 255) << 8 | Math.round((b + m) * 255);
    }

    /** The page behind everything. base: its colour in the original look. */
    static void page(View v, int base) { if (look == 0 && move == 0) v.setBackgroundColor(base); else v.setBackground(new Sky(v.getContext(), look, tone, move, base)); }

    // ---------- screens ----------

    /** First thing of every screen: dialogs, switches and the bars of the phone in the same look. */
    static void dress(Activity a) {
        BUILT.put(a, ver); if (original()) return;
        int id = a.getResources().getIdentifier("Look_" + look + "_" + tone, "style", a.getPackageName()); if (id != 0) a.getTheme().applyStyle(id, true);
        if (look > 0) { a.getWindow().setStatusBarColor(Looks.PAGE[look][0]); a.getWindow().setNavigationBarColor(Looks.PAGE[look][1]); a.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Looks.PAGE[look][1])); }
    }
    /** true = this screen was built with an older look and starts again. */
    static boolean again(Activity a) { Integer v = BUILT.get(a); if (v == null || v == ver || a instanceof SkinActivity || a.isFinishing()) return false; BUILT.put(a, ver); a.recreate(); return true; }
}

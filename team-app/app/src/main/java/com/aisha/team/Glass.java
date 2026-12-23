package com.aisha.team;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** Ashish Team v3.0 (24 Dec 2026): teal glass look (gradient, see-through cards, Poppins), icons, bar chart, date range picker.
 *  Fonts and icons live in src/aarohi; without them (Team Dhruv) everything falls back to the system look. */
final class Glass {
    // v3.3 (24 Dec 2026): admin asked for the dark look (like Team Dhruv v2.7) — black page, dark tiles, blue accent. Names kept, colors changed.
    static final int INK = 0xFFFFFFFF, INK2 = 0xFF8E8E93, DEEP = 0xFF1E96FF;
    static final int CHOICE = 0xFF1E96FF, ANGEL = 0xFFF29A3B;

    private static Typeface reg, bold;
    static Typeface font(Context c, boolean b) {
        if (reg == null) {
            try { reg = Typeface.createFromAsset(c.getAssets(), "Poppins-Regular.ttf"); bold = Typeface.createFromAsset(c.getAssets(), "Poppins-SemiBold.ttf"); }
            catch (RuntimeException e) { reg = Typeface.DEFAULT; bold = Typeface.DEFAULT_BOLD; }
        }
        return b ? bold : reg;
    }

    static Drawable background() { return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{ 0xFF0E3A50, 0xFF000000, 0xFF000000, 0xFF000000 }); }

    /** Bright glass card (dark text on it). */
    static GradientDrawable light(float r) {
        GradientDrawable g = new GradientDrawable(); g.setColor(0xFF1C1C1E);
        g.setCornerRadius(r); g.setStroke(2, 0xFF2C2C2E);
        return g;
    }
    /** Faint glass (white text on it). */
    static GradientDrawable tint(float r) {
        GradientDrawable g = new GradientDrawable(); g.setColor(0xFF1C1C1E);
        g.setCornerRadius(r); g.setStroke(2, 0xFF2C2C2E);
        return g;
    }

    static ImageView icon(Context c, String name, int color, int sizeDp) {
        ImageView v = new ImageView(c);
        int id = c.getResources().getIdentifier("ic_" + name, "drawable", c.getPackageName());
        if (id != 0) { v.setImageResource(id); v.setColorFilter(color); }
        int s = Ui.dp(c, sizeDp);
        v.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return v;
    }

    /** Round button with an icon. */
    static LinearLayout circle(Context c, String icon, int bg, int fg, int sizeDp) {
        LinearLayout b = new LinearLayout(c);
        b.setGravity(Gravity.CENTER);
        GradientDrawable g = Ui.round(bg, Ui.dp(c, sizeDp / 2f));
        if (bg == 0x26FFFFFF) g.setStroke(2, 0x59FFFFFF);
        b.setBackground(g);
        b.addView(icon(c, icon, fg, 20));
        int s = Ui.dp(c, sizeDp);
        b.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return b;
    }

    // ---------- dates ----------

    private static String shortDay(String d) {
        String[] m = { "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec" };
        try { return Integer.parseInt(d.substring(8, 10)) + " " + m[Integer.parseInt(d.substring(5, 7)) - 1]; } catch (Exception e) { return d; }
    }
    static String span(String from, String to) { return from.equals(to) ? shortDay(from) : shortDay(from) + " – " + shortDay(to); }

    interface OnRange { void picked(String from, String to); }

    /** One dialog with From and To; Apply gives the two days (always from ≤ to). */
    static void pickRange(android.app.Activity a, String from, String to, OnRange done) {
        String today = Ui.day(System.currentTimeMillis());
        String[] v = { from.isEmpty() ? today : from, to.isEmpty() ? today : to };
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(a, 22), Ui.dp(a, 12), Ui.dp(a, 22), 0);
        String[] names = { "From", "To" };
        for (int i = 0; i < 2; i++) {
            final int k = i;
            TextView t = Ui.text(a, names[i] + ":  " + shortDay(v[i]) + " " + v[i].substring(0, 4), 16, Ui.TEXT, true);
            t.setPadding(Ui.dp(a, 16), Ui.dp(a, 13), Ui.dp(a, 16), Ui.dp(a, 13));
            t.setBackground(tint(Ui.dp(a, 16)));
            t.setOnClickListener(x -> {
                DatePickerDialog d = new DatePickerDialog(a, (p, y, m, day) -> {
                    v[k] = String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m + 1, day);
                    t.setText(names[k] + ":  " + shortDay(v[k]) + " " + y);
                }, Integer.parseInt(v[k].substring(0, 4)), Integer.parseInt(v[k].substring(5, 7)) - 1, Integer.parseInt(v[k].substring(8, 10)));
                d.getDatePicker().setMaxDate(System.currentTimeMillis());
                d.show();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = Ui.dp(a, 10);
            box.addView(t, lp);
        }
        new AlertDialog.Builder(a).setTitle("Choose dates").setView(box).setNegativeButton("Cancel", null)
            .setPositiveButton("Apply", (d, w) -> { if (v[0].compareTo(v[1]) <= 0) done.picked(v[0], v[1]); else done.picked(v[1], v[0]); })
            .show();
    }

    // ---------- small drawings ----------

    /** Thin progress bar, 0–1. */
    static class Bar extends View {
        final float f; final int color; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Bar(Context c, float f, int color) { super(c); this.f = Math.max(0, Math.min(1, f)); this.color = color; }
        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth();
            p.setColor(0x33FFFFFF); c.drawRoundRect(new RectF(0, 0, w, h), h / 2, h / 2, p);
            if (f > 0) { p.setColor(color); c.drawRoundRect(new RectF(0, 0, Math.max(h, w * f), h), h / 2, h / 2, p); }
        }
    }

    /** Trades done per day: two bars a day, Choice and Angel, with the number on top. */
    static class Chart extends View {
        final JSONArray days; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Chart(Context c, JSONArray days) { super(c); this.days = days; p.setTypeface(font(c, true)); p.setTextAlign(Paint.Align.CENTER); }
        @Override protected void onDraw(Canvas c) {
            int n = days.length(), max = 1;
            if (n == 0) return;
            for (int i = 0; i < n; i++) { JSONObject o = days.optJSONObject(i); max = Math.max(max, Math.max(o.optInt("choice"), o.optInt("angel"))); }
            float slot = getWidth() / (float) n, bw = Math.min(slot * 0.34f, Ui.dp(getContext(), 18)), gap = Ui.dp(getContext(), 2);
            float base = getHeight() - Ui.dp(getContext(), 20), topPad = Ui.dp(getContext(), 18), r = Ui.dp(getContext(), 5);
            p.setTextSize(Ui.dp(getContext(), 10));
            for (int i = 0; i < n; i++) {
                JSONObject o = days.optJSONObject(i);
                float cx = slot * i + slot / 2;
                int[] v = { o.optInt("choice"), o.optInt("angel") }, col = { CHOICE, ANGEL };
                for (int k = 0; k < 2; k++) {
                    float left = k == 0 ? cx - bw - gap / 2 : cx + gap / 2, h = v[k] == 0 ? gap : Math.max(gap * 2, (base - topPad) * v[k] / max);
                    p.setColor(v[k] == 0 ? 0x33FFFFFF : col[k]);
                    c.drawRoundRect(new RectF(left, base - h, left + bw, base), Math.min(r, h / 2), Math.min(r, h / 2), p);
                    if (v[k] > 0) { p.setColor(INK); c.drawText(String.valueOf(v[k]), left + bw / 2, base - h - Ui.dp(getContext(), 4), p); }
                }
                p.setColor(INK2);
                c.drawText(shortDay(o.optString("d")), cx, getHeight() - Ui.dp(getContext(), 4), p);
            }
        }
    }
}

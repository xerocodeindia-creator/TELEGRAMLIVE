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
    // v4.0 (25 Dec 2026): "Navy + Ocean" look chosen by the admin. Class name kept, but nothing is see-through any more.
    static final int NAVY = 0xFF07193D, CARD = 0xFF0F3160, LINE = 0xFF24508A, TEAL = 0xFF0B7F8C, GOLD = 0xFFFFC93C, SKY = 0xFF9CCBFF;
    static final int INK = 0xFFF3F8FB, INK2 = 0xFF9AB6D6, DEEP = TEAL;
    static final int CHOICE = 0xFF6FDCD3, ANGEL = 0xFFFF8F6B;

    private static Typeface reg, bold;
    static Typeface font(Context c, boolean b) {
        if (reg == null) {
            try { reg = Typeface.createFromAsset(c.getAssets(), "Poppins-Regular.ttf"); bold = Typeface.createFromAsset(c.getAssets(), "Poppins-SemiBold.ttf"); }
            catch (RuntimeException e) { reg = Typeface.DEFAULT; bold = Typeface.DEFAULT_BOLD; }
        }
        return b ? bold : reg;
    }

    static Drawable background() { return new android.graphics.drawable.ColorDrawable(NAVY); }

    /** Solid card. */
    static GradientDrawable light(float r) {
        GradientDrawable g = new GradientDrawable(); g.setColor(CARD);
        g.setCornerRadius(r);
        return g;
    }
    /** Solid quiet row or chip. */
    static GradientDrawable tint(float r) {
        GradientDrawable g = new GradientDrawable(); g.setColor(CARD);
        g.setCornerRadius(r);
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
        b.setBackground(Ui.round(bg == 0x26FFFFFF ? CARD : bg, Ui.dp(c, sizeDp / 2f)));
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

    interface OnQuery { void picked(String query, String label); }

    private static String dayAgo(int n) { return Ui.day(System.currentTimeMillis() - n * 86400000L); }
    private static String customQuery(String f, String t) { return "range=custom&from=" + f + "&to=" + t; }

    /** v4.0: which days should the Excel file have? Quick choices, one single day, or from – to. */
    static void pickExcel(android.app.Activity a, String title, OnQuery done) {
        java.util.Calendar m = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata"));
        m.set(java.util.Calendar.DAY_OF_MONTH, 1);
        String monthStart = Ui.day(m.getTimeInMillis());
        m.add(java.util.Calendar.DAY_OF_MONTH, -1); String lastEnd = Ui.day(m.getTimeInMillis());
        String lastStart = lastEnd.substring(0, 8) + "01", today = dayAgo(0);
        String[][] o = { { "Today", today, today }, { "Yesterday", dayAgo(1), dayAgo(1) }, { "Day before yesterday", dayAgo(2), dayAgo(2) },
            { "Last 7 days", dayAgo(6), today }, { "This month", monthStart, today }, { "Last month", lastStart, lastEnd }, { "Choose one day", "", "" }, { "Custom: from – to", "", "" } };
        String[] names = new String[o.length];
        for (int i = 0; i < o.length; i++) names[i] = o[i][1].isEmpty() ? o[i][0] : o[i][0] + "  (" + span(o[i][1], o[i][2]) + ")";
        new AlertDialog.Builder(a).setTitle(title).setItems(names, (d, i) -> {
            if (i == 6) {
                DatePickerDialog p = new DatePickerDialog(a, (v, y, mo, day) -> { String x = String.format(java.util.Locale.US, "%04d-%02d-%02d", y, mo + 1, day); done.picked(customQuery(x, x), shortDay(x)); },
                    Integer.parseInt(today.substring(0, 4)), Integer.parseInt(today.substring(5, 7)) - 1, Integer.parseInt(today.substring(8, 10)));
                p.getDatePicker().setMaxDate(System.currentTimeMillis());
                p.show();
            } else if (i == 7) pickRange(a, "", "", (f, t) -> done.picked(customQuery(f, t), span(f, t)));
            else done.picked(customQuery(o[i][1], o[i][2]), span(o[i][1], o[i][2]));
        }).setNegativeButton("Cancel", null).show();
    }

    /** Makes the Excel file and opens its download. extra = "&member=…" or "&kind=revenue". */
    static void excel(android.app.Activity a, String title, String extra) {
        pickExcel(a, title, (q, label) -> {
            android.widget.Toast.makeText(a, "Making Excel for " + label + "…", android.widget.Toast.LENGTH_SHORT).show();
            Api.get(a, "/api/admin/report-link?" + q + extra, new Api.Done<JSONObject>() {
                public void ok(JSONObject j) {
                    try { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(j.optString("url")))); }
                    catch (Exception e) { android.widget.Toast.makeText(a, "Could not open the browser", android.widget.Toast.LENGTH_LONG).show(); }
                }
                public void fail(Exception e) { android.widget.Toast.makeText(a, "Excel failed: " + (e instanceof Api.Unauthorized ? "please log in again" : e.getMessage()), android.widget.Toast.LENGTH_LONG).show(); }
            });
        });
    }

    // ---------- apps ----------

    static String appKey(String app) { String s = app.toLowerCase(java.util.Locale.ROOT); return s.startsWith("angel") ? "angel" : s.startsWith("choice") ? "choice" : s.replaceAll("[^a-z0-9]", ""); }
    static int appColor(String key) { return key.equals("angel") ? ANGEL : key.equals("choice") ? CHOICE : INK; }

    /** Small round mark of an app. Uses drawable logo_<key> when that picture is in the app, else its first letter. */
    static View badge(Context c, String key, String name, int sizeDp, boolean onColor) {
        int s = Ui.dp(c, sizeDp), id = c.getResources().getIdentifier("logo_" + key, "drawable", c.getPackageName());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s); lp.rightMargin = Ui.dp(c, 6);
        if (id != 0) { ImageView v = new ImageView(c); v.setImageResource(id); v.setLayoutParams(lp); return v; }
        TextView t = Ui.text(c, name.isEmpty() ? "?" : name.substring(0, 1), sizeDp * 0.52f, onColor ? appColor(key) : NAVY, true);
        t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false);
        t.setBackground(Ui.round(onColor ? NAVY : appColor(key), s / 2f));
        t.setLayoutParams(lp);
        return t;
    }

    // ---------- small drawings ----------

    /** The goal card: water rises with the accounts, full at the goal. */
    static class Water extends View {
        private float level; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final android.graphics.Path clip = new android.graphics.Path(), wave = new android.graphics.Path();
        Water(Context c, float from, float to) {
            super(c); level = to;
            if (Math.abs(from - to) < 0.002f) return;
            level = from;
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(from, to);
            a.setDuration(900); a.addUpdateListener(x -> { level = (float) x.getAnimatedValue(); invalidate(); }); a.start();
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = Ui.dp(getContext(), 26), a = Ui.dp(getContext(), 11);
            clip.reset(); clip.addRoundRect(new RectF(0, 0, w, h), r, r, android.graphics.Path.Direction.CW);
            p.setColor(0xFF12386F); c.drawPath(clip, p);
            if (level <= 0) return;
            c.save(); c.clipPath(clip); p.setColor(TEAL);
            if (level >= 1) c.drawRect(0, 0, w, h, p);
            else {
                float y = Math.max(a, h * (1 - level));
                wave.reset(); wave.moveTo(0, y);
                wave.cubicTo(w * .12f, y - a, w * .25f, y - a, w * .375f, y); wave.cubicTo(w * .5f, y + a, w * .62f, y + a, w * .75f, y); wave.cubicTo(w * .87f, y - a, w * .95f, y - a, w, y - a * .7f);
                wave.lineTo(w, h); wave.lineTo(0, h); wave.close(); c.drawPath(wave, p);
            }
            c.restore();
        }
    }

    /** Thin progress bar, 0–1. */
    static class Bar extends View {
        final float f; final int color; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Bar(Context c, float f, int color) { super(c); this.f = Math.max(0, Math.min(1, f)); this.color = color; }
        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth();
            p.setColor(LINE); c.drawRoundRect(new RectF(0, 0, w, h), h / 2, h / 2, p);
            if (f > 0) { p.setColor(color); c.drawRoundRect(new RectF(0, 0, Math.max(h, w * f), h), h / 2, h / 2, p); }
        }
    }

    /** Trades done per day: two bars a day, Angel and Choice, with the number on top. */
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
                int[] v = { o.optInt("angel"), o.optInt("choice") }, col = { ANGEL, CHOICE };
                for (int k = 0; k < 2; k++) {
                    float left = k == 0 ? cx - bw - gap / 2 : cx + gap / 2, h = v[k] == 0 ? gap : Math.max(gap * 2, (base - topPad) * v[k] / max);
                    p.setColor(v[k] == 0 ? LINE : col[k]);
                    c.drawRoundRect(new RectF(left, base - h, left + bw, base), Math.min(r, h / 2), Math.min(r, h / 2), p);
                    if (v[k] > 0) { p.setColor(INK); c.drawText(String.valueOf(v[k]), left + bw / 2, base - h - Ui.dp(getContext(), 4), p); }
                }
                p.setColor(INK2);
                c.drawText(shortDay(o.optString("d")), cx, getHeight() - Ui.dp(getContext(), 4), p);
            }
        }
    }
}

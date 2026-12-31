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
    // v5.0 (25 Dec 2026): blue-black look. One accent (blue), white for text, soft blue for icons and links, pink only for "not interested".
    static final int NAVY = 0xFF060912, CARD = 0xFF0E1424, RAISED = 0xFF172036, LINE = 0xFF1E2A47, ACCENT = 0xFF2F6BFF, SOFT = 0xFF8DB4FF;
    static final int TEAL = ACCENT, GOLD = SOFT, SKY = SOFT, DEEP = ACCENT, INK = 0xFFF5F8FF, INK2 = 0xFF93A2C2;
    static final int CHOICE = 0xFFC9DBFF, ANGEL = 0xFF3B82FF;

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
        GradientDrawable g = new GradientDrawable(); g.setColor(Skin.c(CARD));
        g.setCornerRadius(r);
        return g;
    }
    /** Solid quiet row or chip. */
    static GradientDrawable tint(float r) {
        GradientDrawable g = new GradientDrawable(); g.setColor(Skin.c(RAISED));
        g.setCornerRadius(r);
        return g;
    }

    static ImageView icon(Context c, String name, int color, int sizeDp) {
        ImageView v = new ImageView(c);
        int id = c.getResources().getIdentifier("ic_" + name, "drawable", c.getPackageName());
        if (id != 0) { v.setImageResource(id); v.setColorFilter(Skin.c(color)); }
        int s = Ui.dp(c, sizeDp);
        v.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return v;
    }

    /** Round button with an icon. */
    static LinearLayout circle(Context c, String icon, int bg, int fg, int sizeDp) {
        LinearLayout b = new LinearLayout(c);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.round(bg == 0x26FFFFFF ? RAISED : bg, Ui.dp(c, sizeDp / 2f)));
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

    /** Which days should the Excel file have? Quick choices, from – to, or one single day. */
    static void pickExcel(android.app.Activity a, String title, OnQuery done) {
        java.util.Calendar m = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata"));
        m.set(java.util.Calendar.DAY_OF_MONTH, 1);
        String monthStart = Ui.day(m.getTimeInMillis());
        m.add(java.util.Calendar.DAY_OF_MONTH, -1); String lastEnd = Ui.day(m.getTimeInMillis());
        String lastStart = lastEnd.substring(0, 8) + "01", today = dayAgo(0);
        String[][] o = { { "Today", today, today }, { "Yesterday", dayAgo(1), dayAgo(1) }, { "7 days", dayAgo(6), today }, { "This month", monthStart, today }, { "Last month", lastStart, lastEnd }, { "Customize", "", "" }, { "Choose one day", "", "" } };
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 18), Ui.dp(a, 20), Ui.dp(a, 18));
        TextView h = Ui.text(a, title, 17, INK, true); h.setPadding(0, 0, 0, Ui.dp(a, 12)); box.addView(h);
        AlertDialog dlg = new AlertDialog.Builder(a).setView(box).create();
        for (int i = 0; i < o.length; i++) {
            final int k = i;
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(Ui.dp(a, 14), Ui.dp(a, 11), Ui.dp(a, 14), Ui.dp(a, 11));
            r.setBackground(tint(Ui.dp(a, 13)));
            r.addView(Ui.text(a, o[i][0], 15, INK, true), new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(Ui.text(a, o[i][1].isEmpty() ? "›" : span(o[i][1], o[i][2]), 13, INK2, false));
            r.setContentDescription("Excel " + o[i][0]);
            r.setOnClickListener(v -> {
                dlg.dismiss();
                if (k == 5) pickRange(a, "", "", (f, t) -> done.picked(customQuery(f, t), span(f, t)));
                else if (k == 6) {
                    DatePickerDialog p = new DatePickerDialog(a, (vv, y, mo, day) -> { String x = String.format(java.util.Locale.US, "%04d-%02d-%02d", y, mo + 1, day); done.picked(customQuery(x, x), shortDay(x)); },
                        Integer.parseInt(today.substring(0, 4)), Integer.parseInt(today.substring(5, 7)) - 1, Integer.parseInt(today.substring(8, 10)));
                    p.getDatePicker().setMaxDate(System.currentTimeMillis());
                    p.show();
                } else done.picked(customQuery(o[k][1], o[k][2]), span(o[k][1], o[k][2]));
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); if (i > 0) lp.topMargin = Ui.dp(a, 7);
            box.addView(r, lp);
        }
        dlg.show();
    }

    /** Asks for the days, then downloads. extra = "&member=…", "&key=…&title=…" or "&kind=revenue"; "" = whole team trades. */
    static void excel(android.app.Activity a, String title, String extra) { pickExcel(a, title, (q, label) -> download(a, q + extra, label)); }

    static void download(android.app.Activity a, String query, String label) {
        android.widget.Toast.makeText(a, "Making Excel: " + label, android.widget.Toast.LENGTH_SHORT).show();
        Api.get(a, "/api/admin/report-link?" + query, new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                try { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(j.optString("url")))); }
                catch (Exception e) { android.widget.Toast.makeText(a, "Could not open the browser", android.widget.Toast.LENGTH_LONG).show(); }
            }
            public void fail(Exception e) { android.widget.Toast.makeText(a, "Excel not made: " + (e instanceof Api.Unauthorized ? "log in again" : e.getMessage()), android.widget.Toast.LENGTH_LONG).show(); }
        });
    }

    // ---------- apps ----------

    static String appKey(String app) { String s = app.toLowerCase(java.util.Locale.ROOT); return s.startsWith("angel") ? "angel" : s.startsWith("choice") ? "choice" : s.replaceAll("[^a-z0-9]", ""); }
    static int appColor(String key) { return key.equals("angel") ? ANGEL : key.equals("choice") ? CHOICE : INK; }

    /** Small round mark of an app. Uses drawable logo_<key> when that picture is in the app, else its first letter. */
    static View badge(Context c, String key, String name, int sizeDp) {
        int s = Ui.dp(c, sizeDp), id = c.getResources().getIdentifier("logo_" + key, "drawable", c.getPackageName());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s); lp.rightMargin = Ui.dp(c, sizeDp >= 22 ? 7 : 5);
        if (id != 0) { ImageView v = new ImageView(c); v.setImageResource(id); v.setLayoutParams(lp); return v; }
        TextView t = Ui.text(c, name.isEmpty() ? "?" : name.substring(0, 1), sizeDp * 0.52f, 0xFF1D4ED8, true);
        t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false);
        t.setBackground(Ui.round(0xFFFFFFFF, s / 2f));
        t.setLayoutParams(lp);
        return t;
    }

    // ---------- small drawings ----------

    /** Thin progress bar, 0–1. */
    static class Bar extends View {
        final float f; final int color, back; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Bar(Context c, float f, int color, int back) { super(c); this.f = Math.max(0, Math.min(1, f)); this.color = color; this.back = back; }
        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth();
            p.setColor(Skin.c(back)); c.drawRoundRect(new RectF(0, 0, w, h), h / 2, h / 2, p);
            if (f > 0) { p.setColor(Skin.c(color)); c.drawRoundRect(new RectF(0, 0, Math.max(h, w * f), h), h / 2, h / 2, p); }
        }
    }

    /** Trades done per day: one bar a day, Angel below and Choice on it, the day's total on top. */
    static class Chart extends View {
        final JSONArray days; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final android.graphics.Path clip = new android.graphics.Path();
        Chart(Context c, JSONArray days) { super(c); this.days = days; p.setTypeface(font(c, true)); p.setTextAlign(Paint.Align.CENTER); }
        private float d(float v) { return Ui.dp(getContext(), v); }
        @Override protected void onDraw(Canvas c) {
            int n = days.length(), max = 1;
            if (n == 0) return;
            for (int i = 0; i < n; i++) { JSONObject o = days.optJSONObject(i); max = Math.max(max, o.optInt("choice") + o.optInt("angel")); }
            float slot = getWidth() / (float) n, bw = Math.min(slot * 0.56f, d(28)), base = getHeight() - d(22), top = d(20), r = d(6);
            for (int i = 0; i < n; i++) {
                JSONObject o = days.optJSONObject(i);
                int a = o.optInt("angel"), ch = o.optInt("choice"), all = a + ch;
                float cx = slot * i + slot / 2, h = all == 0 ? d(3) : Math.max(d(6), (base - top) * all / max), ha = all == 0 ? 0 : h * a / all;
                RectF bar = new RectF(cx - bw / 2, base - h, cx + bw / 2, base);
                c.save(); clip.reset(); clip.addRoundRect(bar, Math.min(r, h / 2), Math.min(r, h / 2), android.graphics.Path.Direction.CW); c.clipPath(clip);
                p.setColor(Skin.c(all == 0 ? LINE : CHOICE)); c.drawRect(bar, p);
                if (ha > 0) { p.setColor(Skin.c(ANGEL)); c.drawRect(bar.left, base - ha, bar.right, base, p); if (ch > 0) { p.setColor(Skin.c(CARD)); c.drawRect(bar.left, base - ha - d(1), bar.right, base - ha + d(1), p); } }
                c.restore();
                p.setTextSize(d(11));
                if (all > 0) { p.setColor(Skin.c(INK)); c.drawText(String.valueOf(all), cx, base - h - d(5), p); }
                p.setTextSize(d(10)); p.setColor(Skin.c(INK2));
                c.drawText(shortDay(o.optString("d")), cx, getHeight() - d(5), p);
            }
        }
    }
}

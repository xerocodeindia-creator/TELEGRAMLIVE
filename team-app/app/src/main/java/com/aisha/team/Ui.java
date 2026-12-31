package com.aisha.team;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

final class Ui {
    /** Teal glass look, only for the Ashish Team admin (24 Dec 2026). Team members and Team Dhruv keep the dark blue look. */
    static boolean G;
    static int BG, CARD, TEXT, MUTED, ACCENT, GREEN, GREEN_TEXT, OUT, IN, SEL, SEL_TEXT; // SEL = chosen tab / chip
    static final int LINE = Color.parseColor("#243047");
    static { look(false); }

    static void look(boolean glass) {
        G = glass;
        // v5.0 (25 Dec 2026): Ashish Team admin = blue-black page, dark blue cards, one blue accent.
        BG = G ? Glass.NAVY : 0xFF0F141D;
        CARD = G ? Glass.CARD : 0xFF172030;
        TEXT = G ? Glass.INK : 0xFFE6ECF7;
        MUTED = G ? Glass.INK2 : 0xFF8A97AE;
        ACCENT = G ? Glass.SOFT : 0xFF5AA8F0;
        GREEN = G ? 0xFF1F9D5F : 0xFF2FBF71;
        GREEN_TEXT = G ? 0xFF5FE0A6 : GREEN;
        OUT = G ? Glass.TEAL : 0xFF2B5BB8;
        IN = G ? Glass.RAISED : 0xFF1E293B;
        SEL = G ? Glass.ACCENT : OUT;
        SEL_TEXT = 0xFFFFFFFF;
        A_BG = G ? Glass.NAVY : 0xFF000000;
        A_TILE = G ? Glass.CARD : 0xFF1C1C1E;
        A_TILE_LINE = G ? Glass.LINE : 0xFF2C2C2E;
        A_MUTED = G ? Glass.INK2 : 0xFF8E8E93;
        A_BLUE = G ? Glass.TEAL : 0xFF1E96FF;
        A_BLUE_DARK = G ? Glass.TEAL : 0xFF0A6FE0;
        A_HERO_TOP = G ? Glass.NAVY : 0xFF0E3A50;
    }

    /** Call first in every onCreate: picks the look for who is logged in. */
    static void use(android.app.Activity a) {
        look(BuildConfig.IS_AAROHI && Api.hasSession(a) && Api.isMaster(a));
        if (!G) return;
        int t = a.getResources().getIdentifier("GlassTheme", "style", a.getPackageName());
        if (t != 0) a.setTheme(t);
    }

    // Admin dashboard dark theme (24 Dec 2026, v2.7): black page, deep teal-blue header, dark rounded tiles, one blue accent.
    // Ashish Team v4.0 (25 Dec 2026): look() swaps these for the navy + ocean look; Team Dhruv keeps black.
    static int A_BG, A_TILE, A_TILE_LINE, A_MUTED, A_BLUE, A_BLUE_DARK, A_HERO_TOP;
    static final int A_TEXT = 0xFFFFFFFF;
    static final int A_HERO_BOTTOM = 0xFF0A1820;
    static final int A_HERO_LINE = 0xFF24506A;
    static final int A_GREEN = 0xFF34C77B;
    static final int A_RED = 0xFFFF6B6B;
    static final int A_AMBER = 0xFFF2B84B;

    static GradientDrawable tile(Context c, int fill, int line, float radiusDp) {
        GradientDrawable g = new GradientDrawable(); g.setColor(Skin.s(fill)); g.setCornerRadius(dp(c, radiusDp)); g.setStroke(Math.max(1, dp(c, 1)), Skin.c(line)); return g;
    }
    static GradientDrawable vgrad(Context c, int top, int bottom, int line, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, Skin.all(top, bottom)); g.setCornerRadius(dp(c, radiusDp));
        if (line != 0) g.setStroke(Math.max(1, dp(c, 1)), Skin.c(line));
        return g;
    }

    private static final int[] AVATARS = { 0xFFE17076, 0xFF7BC862, 0xFFE5A64E, 0xFF65AADD, 0xFFA695E7, 0xFFEE7AAE, 0xFF6EC9CB, 0xFFFAA774 };
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");

    static int dp(Context c, float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics())); }

    static GradientDrawable round(int color, float radiusPx) { GradientDrawable g = new GradientDrawable(); g.setColor(Skin.c(color)); g.setCornerRadius(radiusPx); return g; }

    /** Whole-screen background: gradient in the glass theme, one colour otherwise. */
    static void root(android.view.View v) { Skin.page(v, G ? Glass.NAVY : BG); }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(sp); t.setTextColor(Skin.c(color));
        if (G) t.setTypeface(Glass.font(c, bold)); else if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** Ashish Team (Aarohi) is in English since v2.0 (1 Dec 2026); Team Dhruv keeps its Hinglish text. */
    static String t(String en, String hi) { return BuildConfig.V2 ? en : hi; }

    static int avatarColor(String id) { long h = 0; for (char ch : id.toCharArray()) h = (h * 31 + ch) & 0xffffffffL; return AVATARS[(int) (h % AVATARS.length)]; }

    static String initials(String name) {
        String[] p = name.replaceAll("[^\\p{L}\\p{N} ]", " ").trim().split("\\s+");
        String a = p.length > 0 && !p[0].isEmpty() ? p[0].substring(0, 1) : "?";
        String b = p.length > 1 && !p[1].isEmpty() ? p[1].substring(0, 1) : "";
        return (a + b).toUpperCase(Locale.ROOT);
    }

    static long parse(String iso) {
        if (iso == null || iso.isEmpty()) return 0;
        try {
            SimpleDateFormat f = new SimpleDateFormat(iso.contains(".") ? "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'" : "yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date d = f.parse(iso);
            return d == null ? 0 : d.getTime();
        } catch (Exception e) { return 0; }
    }

    // v6.0: one formatter per pattern and thread (before: a new one for every row, thousands per refresh).
    private static final ThreadLocal<java.util.HashMap<String, SimpleDateFormat>> FMT = ThreadLocal.withInitial(java.util.HashMap::new);
    private static String fmt(String pattern, long t) {
        SimpleDateFormat f = FMT.get().get(pattern);
        if (f == null) { f = new SimpleDateFormat(pattern, new Locale("en", "IN")); f.setTimeZone(IST); FMT.get().put(pattern, f); }
        return f.format(new Date(t));
    }
    static String day(long t) { return fmt("yyyy-MM-dd", t); }
    static String at(String pattern, long t) { return fmt(pattern, t); }
    static String time(long t) { return t == 0 ? "" : fmt("h:mm a", t).toLowerCase(Locale.ROOT); }

    static String listTime(long t) {
        if (t == 0) return "";
        long now = System.currentTimeMillis();
        if (day(t).equals(day(now))) return time(t);
        if (day(t).equals(day(now - 86400000L))) return t("Yesterday", "Kal");
        return fmt("d MMM", t);
    }

    /** Ashish Team (2 Dec 2026): per-app trade tags, e.g. "⏳ Angel · 💰 Choice · ✅ HDFC" ("" when none). */
    static String tradeTags(String tradesJson) {
        if (tradesJson == null || tradesJson.isEmpty() || tradesJson.equals("{}")) return "";
        try {
            org.json.JSONObject o = new org.json.JSONObject(tradesJson);
            StringBuilder sb = new StringBuilder();
            for (String k : new String[]{ "choice", "angel", "5paisa", "stocko", "hdfc", "others" }) {
                String st = o.optString(k);
                if (st.isEmpty()) continue;
                if (BuildConfig.IS_AAROHI) {
                    // Ashish Team v2.7 (24 Dec 2026, admin): each app in its own bracket with the status in words.
                    if (sb.length() > 0) sb.append("  ");
                    sb.append(st.equals("done") ? "[✅ " : st.equals("payment_sent") ? "[💰 " : "[⏳ ").append(appName(k))
                      .append(st.equals("done") ? ": Done]" : st.equals("payment_sent") ? ": Payment sent]" : ": Pending]");
                    continue;
                }
                if (sb.length() > 0) sb.append(" · ");
                sb.append(st.equals("done") ? "✅ " : st.equals("payment_sent") ? "💰 " : "⏳ ").append(appName(k));
            }
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    /** Ashish Team v2.7: Done brackets green, the others keep the line's own colour. */
    static CharSequence colorTags(String s) {
        if (!BuildConfig.IS_AAROHI || !s.contains("[✅")) return s;
        android.text.SpannableString sp = new android.text.SpannableString(s);
        for (int i = s.indexOf("[✅"); i >= 0; i = s.indexOf("[✅", i + 1)) {
            int e = s.indexOf(']', i);
            if (e < 0) break;
            sp.setSpan(new android.text.style.ForegroundColorSpan(Skin.c(GREEN_TEXT)), i, e + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sp;
    }

    static String appName(String key) {
        switch (key) { case "choice": return "Choice"; case "angel": return "Angel"; case "hdfc": return "HDFC"; case "others": return "Others"; default: return key.isEmpty() ? key : Character.toUpperCase(key.charAt(0)) + key.substring(1); }
    }

    static String statusLabel(String status, String campaign) {
        switch (status) {
            case "payment_sent": return t("💰 Payment sent", "💰 Payment bheja") + (campaign == null || campaign.isEmpty() ? "" : " · " + appName(campaign));
            case "done": return "✅ Trade done";
            case "not_interested": return "🚫 Not interested";
            default: return "";
        }
    }

    static String dayLabel(long t) {
        long now = System.currentTimeMillis();
        if (day(t).equals(day(now))) return t("Today", "Aaj");
        if (day(t).equals(day(now - 86400000L))) return t("Yesterday", "Kal");
        return fmt("d MMM yyyy", t);
    }
}

package com.aisha.team;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** ASHISH TEAM v7.3 (27 Dec 2026), the design he chose: one member on the admin home. Small at first, five on a screen, with the graph
 *  of his trades of today; a tap opens the whole card: target meter in the colours of the apps, funds / done / not interested of every running
 *  campaign, his users, and how he works today. Gold = target reached, the flame = most trades of the last hour. */
final class MemberCard {
    interface List3 { void open(String key, String title, int n); }
    interface Act { void go(String what); }

    static final int FUNDS = 0xFF9CC3FF, DONE = 0xFF5BE3A8, NOT = 0xFFFF9DBB, ZERO = 0xFF5E6C8A;

    static int color(String app) {
        switch (app) {
            case "angel": return 0xFFFF8A3D; case "choice": return 0xFFF2DB2A; case "5paisa": return 0xFF4F8DFF; case "upstox": return 0xFFA06BFF;
            case "zerodha": return 0xFFFF6464; case "stocko": return 0xFF35C7B5; case "hdfc": return 0xFF7C8CFF; default: return 0xFF9AA6C6;
        }
    }
    private static String title(String app) { return app.equals("other") ? "Other" : Ui.appName(app); }
    private static String num(int n) { return String.format(Locale.US, "%,d", n); }
    private static int fade(int c, int alpha) { return (c & 0xFFFFFF) | (alpha << 24); }

    /** The campaigns of a member. A dashboard from before v7.3 has no "apps": then Angel, Choice and Other as before. */
    static List<JSONObject> apps(JSONObject m) {
        List<JSONObject> l = new ArrayList<>();
        JSONArray a = m.optJSONArray("apps");
        try {
            if (a != null) { for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); l.add(new JSONObject(o.toString()).put("list", "=" + o.optString("key"))); } return l; }
            JSONObject by = m.optJSONObject("byApp");
            for (String k : new String[]{ "angel", "choice", "hdfc", "other" }) {
                JSONObject o = by == null ? null : by.optJSONObject(k);
                if (o == null) o = new JSONObject();
                if (k.equals("angel") || k.equals("choice") || o.optInt("payment") + o.optInt("done") + o.optInt("notInt") > 0) l.add(new JSONObject(o.toString()).put("key", k).put("list", k));
            }
        } catch (Exception ignored) { }
        return l;
    }

    private static final java.util.Set<String> OPEN = new java.util.HashSet<>(); // cards he opened, until the app is closed
    static void toggle(String name) { String k = Fx.key(name); if (!OPEN.remove(k)) OPEN.add(k); }
    static void forget() { OPEN.clear(); }
    static final int WARN = 0xFFFFB47A, BAD = 0xFFFF8FA3, GOLD = 0xFFFFD98A;

    /** @param rank 1 = most trades, 0 = none yet · @param today the numbers are of today, so target and yesterday mean something · @param now what changes by the minute, null = not known */
    static View make(Context c, JSONObject m, int rank, boolean today, JSONObject now, List3 list, Act act) {
        final String name = m.optString("name");
        final int target = m.optInt("target"), done = m.optInt("todayDone");
        final List<JSONObject> apps = apps(m);
        int[] sum = new int[3];
        for (JSONObject o : apps) { sum[0] += o.optInt("payment"); sum[1] += o.optInt("done"); sum[2] += o.optInt("notInt"); }
        final boolean open = OPEN.contains(Fx.key(name)), goal = today && target > 0, gold = goal && done >= target, hot = today && now != null && now.optBoolean("hot");
        final int soft = gold ? 0xFFD2BE90 : Glass.INK2, fill = gold ? 0xFF1A1207 : 0xFF121B38;
        final boolean wide = c.getResources().getConfiguration().screenWidthDp >= 390;

        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 12), dp(c, 11), dp(c, 12), dp(c, 9));
        card.setBackground(new Back(c, gold ? 1 : hot ? 2 : 0));
        card.setContentDescription((open ? "Close " : "Open ") + name);
        card.setOnClickListener(v -> act.go("toggle"));

        // photo, name, buttons
        LinearLayout top = new LinearLayout(c); top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout face = new FrameLayout(c);
        View av = Fx.avatar(c, name, name, 42);
        FrameLayout.LayoutParams al = new FrameLayout.LayoutParams(dp(c, 42), dp(c, 42)); al.leftMargin = dp(c, 1); al.topMargin = dp(c, 1);
        face.addView(av, al);
        if (now != null) {
            View d = new View(c); boolean on = now.optBoolean("online");
            GradientDrawable g = Ui.round(on ? 0xFF3DDC84 : 0xFF5E6C8A, dp(c, 7)); g.setStroke(dp(c, 2), fill); d.setBackground(g);
            d.setContentDescription(name + (on ? " is online" : " is offline"));
            face.addView(d, new FrameLayout.LayoutParams(dp(c, 13), dp(c, 13), Gravity.START | Gravity.TOP));
        }
        if (rank > 0) {
            TextView t = Ui.text(c, String.valueOf(rank), 10.5f, rank > 3 ? 0xFFDCE7FF : 0xFF1D1504, true);
            t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false);
            GradientDrawable g = Ui.round(rank == 1 ? 0xFFF3C64F : rank == 2 ? 0xFFCDD3DC : rank == 3 ? 0xFFD08B56 : 0xFF2A3D6B, dp(c, 10)); g.setStroke(dp(c, 2), fill); t.setBackground(g);
            t.setContentDescription(name + " rank " + rank);
            face.addView(t, new FrameLayout.LayoutParams(dp(c, 20), dp(c, 20), Gravity.END | Gravity.BOTTOM));
        }
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(dp(c, 47), dp(c, 45)); fl.rightMargin = dp(c, 6);
        top.addView(face, fl);
        LinearLayout who = new LinearLayout(c); who.setOrientation(LinearLayout.VERTICAL);
        who.addView(one(Ui.text(c, name, wide ? 15.5f : 14.5f, Glass.INK, true)));
        SpannableStringBuilder s = new SpannableStringBuilder();
        paint(s, num(today ? done : sum[1]), DONE);
        s.append(goal ? " of " + num(target) : (today ? done : sum[1]) == 1 ? " trade" : " trades");
        if (today && m.has("yesterdayDone") && done != m.optInt("yesterdayDone")) { int up = done - m.optInt("yesterdayDone"); s.append("  "); paint(s, (up > 0 ? "▲" : "▼") + num(Math.abs(up)), up > 0 ? DONE : NOT); }
        int made = now == null ? 0 : now.optInt("made");
        String money = (made < 0 ? "−₹" : "₹") + num(Math.abs(made));
        if (made != 0 && wide && today) s.append("  ·  ").append(money);
        TextView sub = one(Ui.text(c, "", 11.5f, soft, false)); sub.setText(s); who.addView(sub);
        top.addView(who, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout bts = new LinearLayout(c); bts.setBackground(gold ? Ui.tile(c, 0xFF2F230D, 0xFF7A5C22, 14) : Ui.tile(c, 0xFF17244A, 0xFF31457F, 14));
        String[][] b = { { "chat", "Chats", "Chats of " }, { "swap", "Transfer", "Transfer from " }, { "excel", "Excel", "Excel for " }, { "heart", "Praise", "Praise " } };
        for (int i = 0; i < 4; i++) {
            final String w = b[i][1];
            if (i > 0) { View l = new View(c); l.setBackgroundColor(0x14FFFFFF); bts.addView(l, new LinearLayout.LayoutParams(Math.max(1, dp(c, 1)), dp(c, 42))); }
            LinearLayout x = new LinearLayout(c); x.setOrientation(LinearLayout.VERTICAL); x.setGravity(Gravity.CENTER);
            View ic = Glass.icon(c, b[i][0], i == 3 ? GOLD : gold ? 0xFFE9C77B : 0xFFA9C4FF, 17); x.addView(ic);
            TextView t = one(Ui.text(c, w, 9, i == 3 ? GOLD : gold ? 0xFFFFE0A0 : 0xFFD6E4FF, false)); t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false); t.setPadding(0, dp(c, 3), 0, 0); x.addView(t);
            x.setContentDescription(b[i][2] + name);
            x.setOnClickListener(v -> { if (w.equals("Praise")) { ic.setScaleX(1.7f); ic.setScaleY(1.7f); ic.animate().scaleX(1).scaleY(1).setDuration(450).start(); } act.go(w); });
            bts.addView(x, new LinearLayout.LayoutParams(dp(c, wide ? 41 : 38), dp(c, 42)));
        }
        FrameLayout bf = new FrameLayout(c);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, -2); bl.topMargin = dp(c, 4); bl.bottomMargin = dp(c, 3); bf.addView(bts, bl);
        int wait = now == null ? 0 : now.optInt("waiting");
        if (wait > 0) { // users who wrote and have no answer yet, on the corner of Chats
            TextView w = one(Ui.text(c, num(wait), 10, 0xFFFFFFFF, true)); w.setGravity(Gravity.CENTER); w.setIncludeFontPadding(false); w.setPadding(dp(c, 4), 0, dp(c, 4), 0); w.setMinWidth(dp(c, 18));
            GradientDrawable g = Ui.round(0xFFF0304F, dp(c, 9)); g.setStroke(dp(c, 1.5f), fill); w.setBackground(g); w.setContentDescription(wait + " users wait for " + name);
            FrameLayout.LayoutParams wl = new FrameLayout.LayoutParams(-2, dp(c, 18)); wl.leftMargin = dp(c, 22); bf.addView(w, wl);
        }
        top.addView(bf);
        card.addView(top);
        if (open) full(c, card, m, name, apps, sum, today, goal, gold, now, soft, money, made, list, act); else small(c, card, name, apps, sum, today, goal, gold, done, target, now, soft);

        if (!hot) return card;
        FrameLayout f = new FrameLayout(c); // the little flag stands on the upper edge
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-1, -2); cl.topMargin = dp(c, 9); f.addView(card, cl);
        TextView h = one(Ui.text(c, "\uD83D\uDD25 HOT  " + now.optInt("hour") + " trades in 1 hour", 10, 0xFFFFFFFF, true)); h.setIncludeFontPadding(false); h.setGravity(Gravity.CENTER); h.setPadding(dp(c, 9), 0, dp(c, 9), 0);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{ 0xFFFF4D3C, 0xFFFF9A3D }); g.setCornerRadius(dp(c, 9)); h.setBackground(g);
        FrameLayout.LayoutParams hl = new FrameLayout.LayoutParams(-2, dp(c, 18)); hl.leftMargin = dp(c, 62); f.addView(h, hl);
        return f;
    }
    private static void paint(SpannableStringBuilder s, String t, int color) { int at = s.length(); s.append(t); s.setSpan(new ForegroundColorSpan(color), at, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); }

    static String ago(long t) { long x = Math.max(0, System.currentTimeMillis() - t) / 60000; return x < 1 ? "now" : x < 60 ? x + " min ago" : x / 60 + "h " + x % 60 + "m ago"; }
    static String span(long ms) { long x = Math.round(ms / 60000.0); return x < 1 ? "1 min" : x < 60 ? x + " min" : x / 60 + "h " + x % 60 + "m"; }
    private static String clock(long t) { return Ui.at("h:mm", t) + " " + Ui.at("a", t).toUpperCase(Locale.ROOT); }
    /** What is said about the target: {text, color}. null = nothing to say. */
    private static Object[] aim(JSONObject now, boolean goal, boolean gold, int target, boolean full) {
        if (!goal || now == null) return gold ? new Object[]{ "Target done", DONE } : null;
        if (gold) return new Object[]{ full && now.has("doneAt") ? "Done " + clock(now.optLong("doneAt")) : "Target done", DONE };
        if (now.has("eta")) return new Object[]{ "By " + clock(now.optLong("eta")), DONE };
        if (now.has("only")) return new Object[]{ "Only " + now.optInt("only") + " of " + target, WARN };
        return null;
    }
    private static int late(long t) { long x = System.currentTimeMillis() - t; return x < 3600000L ? DONE : x < 2 * 3600000L ? WARN : BAD; }
    private static int slow(long ms) { return ms <= 10 * 60000L ? DONE : ms <= 30 * 60000L ? WARN : BAD; }

    /** The small card: progress, the apps, what needs attention, and the graph of today. */
    private static void small(Context c, LinearLayout card, String name, List<JSONObject> apps, int[] sum, boolean today, boolean goal, boolean gold, int done, int target, JSONObject now, int soft) {
        LinearLayout r = new LinearLayout(c); r.setGravity(Gravity.CENTER_VERTICAL);
        if (goal) {
            r.addView(new Glass.Bar(c, done / (float) target, gold ? 0xFFF3C64F : 0xFF4FA8F0, 0x1AFFFFFF), new LinearLayout.LayoutParams(0, dp(c, 7), 1));
            TextView p = one(Ui.text(c, Math.round(done * 100f / target) + "%", 13, 0xFFFFFFFF, true)); p.setPadding(dp(c, 8), 0, 0, 0); r.addView(p);
        } else r.addView(one(Ui.text(c, sum[0] + " funds sent", 12, soft, false)), new LinearLayout.LayoutParams(0, -2, 1));
        List<JSONObject> show = new ArrayList<>(apps); if (show.size() > 3) { show.sort((a, b) -> b.optInt("done") - a.optInt("done")); show = show.subList(0, 3); }
        for (JSONObject o : show) {
            String k = o.optString("key"); View b = Glass.badge(c, k, title(k), 18); LinearLayout.LayoutParams l = (LinearLayout.LayoutParams) b.getLayoutParams(); l.leftMargin = dp(c, 9); l.rightMargin = dp(c, 4); r.addView(b);
            r.addView(one(Ui.text(c, num(o.optInt("done")), 13.5f, o.optInt("done") == 0 ? 0xFF7D8BAC : 0xFFFFFFFF, true)));
        }
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, dp(c, 24)); rl.topMargin = dp(c, 5); card.addView(r, rl);

        // at most two notes, the worst first
        List<Object[]> notes = new ArrayList<>();
        if (today && now != null) {
            if (now.optBoolean("low")) notes.add(new Object[]{ "wallet", "₹" + num(now.optInt("wallet")) + " low", BAD });
            if (now.has("reply") && slow(now.optLong("reply")) != DONE) notes.add(new Object[]{ "bolt", "Reply " + span(now.optLong("reply")), slow(now.optLong("reply")) });
            Object[] a = aim(now, goal, gold, target, false); if (a != null) notes.add(new Object[]{ "target", a[0], a[1] });
            if (now.has("last")) notes.add(new Object[]{ "clock", "Trade " + ago(now.optLong("last")), late(now.optLong("last")) });
        }
        LinearLayout q = new LinearLayout(c); q.setGravity(Gravity.CENTER_VERTICAL);
        int chars = 0;
        for (int i = 0; i < Math.min(2, notes.size()); i++) { Object[] n = notes.get(i); String t = (String) n[1]; if (i > 0 && chars + t.length() > 21) break; chars += t.length(); View v = note(c, (String) n[0], t, (int) n[2]); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, dp(c, 23)); l.rightMargin = dp(c, 6); q.addView(v, l); }
        JSONArray line = today && now != null ? now.optJSONArray("line") : null;
        if (line != null && line.length() > 1) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, dp(c, 28), 1); l.leftMargin = dp(c, 4); q.addView(new Spark(c, line, gold ? 0xFFFFD35A : done == 0 ? 0xFF5E77B5 : late(now.optLong("last")) == DONE ? 0xFF5BF0B0 : 0xFF6FA8FF), l); }
        else q.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1));
        TextView o = one(Ui.text(c, "Open  ⌄", 11, gold ? GOLD : Glass.SOFT, true)); o.setPadding(dp(c, 8), 0, 0, 0); q.addView(o);
        LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(-1, dp(c, 30)); ql.topMargin = dp(c, 3); card.addView(q, ql);
    }
    private static View note(Context c, String icon, String text, int color) {
        LinearLayout n = new LinearLayout(c); n.setGravity(Gravity.CENTER_VERTICAL); n.setPadding(dp(c, 7), 0, dp(c, 8), 0); n.setBackground(Ui.round(0x14FFFFFF, dp(c, 9)));
        n.addView(Glass.icon(c, icon, color, 12)); TextView t = one(Ui.text(c, text, 11, color, true)); t.setPadding(dp(c, 4), 0, 0, 0); n.addView(t); return n;
    }

    /** Everything: target ring, funds / done / not interested of every campaign, his users, and how he works today. */
    private static void full(Context c, LinearLayout card, JSONObject m, String name, List<JSONObject> apps, int[] sum, boolean today, boolean goal, boolean gold, JSONObject now, int soft, String money, int made, List3 list, Act act) {
        final int target = m.optInt("target"), done = m.optInt("todayDone");
        LinearLayout mid = new LinearLayout(c); mid.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = new LinearLayout(c); left.setOrientation(LinearLayout.VERTICAL); left.setGravity(Gravity.CENTER_HORIZONTAL);
        float share = goal ? Math.min(1f, done / (float) target) : sum[1] > 0 ? 1f : 0f;
        FrameLayout ring = new FrameLayout(c);
        ring.addView(new Meter(c, apps, sum[1], share), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout in = new LinearLayout(c); in.setOrientation(LinearLayout.VERTICAL); in.setGravity(Gravity.CENTER);
        TextView big = one(Ui.text(c, goal ? Math.round(done * 100f / target) + "%" : num(sum[1]), 20, 0xFFFFFFFF, true)); big.setIncludeFontPadding(false); big.setGravity(Gravity.CENTER); in.addView(big);
        TextView tiny = one(Ui.text(c, !goal ? sum[1] == 1 ? "trade" : "trades" : gold ? "of target" : num(target - done) + " to go", 10, soft, false)); tiny.setIncludeFontPadding(false); tiny.setGravity(Gravity.CENTER); tiny.setPadding(0, dp(c, 3), 0, 0); in.addView(tiny);
        ring.addView(in, new FrameLayout.LayoutParams(-1, -1));
        ring.setContentDescription("Target of " + name); ring.setOnClickListener(v -> act.go("menu"));
        left.addView(ring, new LinearLayout.LayoutParams(dp(c, 90), dp(c, 90)));
        Object[] a = today ? aim(now, goal, gold, target, true) : null;
        if (a != null) { LinearLayout t = new LinearLayout(c); t.setGravity(Gravity.CENTER); t.setPadding(0, dp(c, 7), 0, 0); t.addView(Glass.icon(c, "target", (int) a[1], 12)); TextView x = one(Ui.text(c, (String) a[0], 10.5f, (int) a[1], true)); x.setIncludeFontPadding(false); x.setPadding(dp(c, 3), 0, 0, 0); t.addView(x); left.addView(t); }
        mid.addView(left, new LinearLayout.LayoutParams(dp(c, 94), -2));

        LinearLayout tb = new LinearLayout(c); tb.setOrientation(LinearLayout.VERTICAL);
        tb.setPadding(dp(c, 3), dp(c, 2), dp(c, 3), dp(c, 3));
        tb.setBackground(gold ? Ui.tile(c, 0xCC0A0703, 0xFF6B5220, 15) : Ui.tile(c, 0xCC080D1E, 0xFF2B3B6B, 15));
        LinearLayout h = new LinearLayout(c); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(dp(c, 8), 0, dp(c, 3), 0);
        h.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1.75f));
        String[] cols = { "Funds", "Done", "Not int" };
        for (int i = 0; i < 3; i++) { TextView t = one(Ui.text(c, cols[i], 10.5f, i == 1 ? 0xFFBFF3DC : soft, false)); t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false); h.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); }
        tb.addView(h, new LinearLayout.LayoutParams(-1, dp(c, 21)));
        int high = Math.max(25, Math.min(30, 130 / (apps.size() + 1))); // more campaigns make the lines a little lower
        tb.addView(row(c, name, "", "All apps", sum, list, "", gold), line(c, high, 0));
        for (JSONObject o : apps) { String k = o.optString("key"); tb.addView(row(c, name, k, title(k), new int[]{ o.optInt("payment"), o.optInt("done"), o.optInt("notInt") }, list, ":" + o.optString("list"), gold), line(c, high, 2)); }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1); tl.leftMargin = dp(c, 6);
        mid.addView(tb, tl);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, -2); ml.topMargin = dp(c, 7);
        card.addView(mid, ml);

        // users
        LinearLayout f = new LinearLayout(c); f.setGravity(Gravity.CENTER_VERTICAL);
        fact(c, f, "Open", m.optInt("assigned"), "member:" + name + ":assigned", name + ": open users", list, soft);
        if (m.has("given")) {
            fact(c, f, "Given", m.optInt("given"), "member:" + name + ":given", name + ": users given", list, soft);
            fact(c, f, "Replied", m.optInt("replied"), "member:" + name + ":replied", name + ": replied", list, soft);
            if (m.has("won") && m.optInt("replied") > 0) { int cv = Math.round(m.optInt("won") * 100f / m.optInt("replied")); View l = new View(c); l.setBackgroundColor(0x1CFFFFFF); f.addView(l, new LinearLayout.LayoutParams(Math.max(1, dp(c, 1)), dp(c, 18))); LinearLayout x = pair(c, "Traded", cv + "%", cv >= 40 ? DONE : WARN, soft); x.setContentDescription(name + ": " + cv + "% of the replied users traded"); f.addView(x, new LinearLayout.LayoutParams(0, -1, 1.1f)); }
        }
        card.addView(f, new LinearLayout.LayoutParams(-1, dp(c, 34)));

        // how he works today
        if (today && now != null) {
            LinearLayout w = new LinearLayout(c); w.setGravity(Gravity.CENTER_VERTICAL); w.setBackground(gold ? Ui.tile(c, 0xFF2A1F0C, 0xFF6B5220, 12) : Ui.tile(c, 0xFF16213F, 0xFF2F4278, 12));
            tell(c, w, "bolt", "Reply", now.has("reply") ? span(now.optLong("reply")) : "–", now.has("reply") ? slow(now.optLong("reply")) : 0xFFFFFFFF, 1, soft);
            tell(c, w, "clock", "Trade", now.has("last") ? ago(now.optLong("last")) : "–", now.has("last") ? late(now.optLong("last")) : 0xFFFFFFFF, 1.35f, soft);
            tell(c, w, "wallet", "", now.has("wallet") ? "₹" + num(now.optInt("wallet")) : "No wallet", now.optBoolean("low") ? BAD : 0xFFFFFFFF, 0.9f, soft);
            card.addView(w, new LinearLayout.LayoutParams(-1, dp(c, 30)));
            JSONArray line = now.optJSONArray("line");
            if (line != null && line.length() > 1 && done > 0) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, dp(c, 34)); l.topMargin = dp(c, 6); card.addView(new Spark(c, line, gold ? 0xFFFFD35A : 0xFF5BF0B0), l); }
        }
        LinearLayout e = new LinearLayout(c); e.setGravity(Gravity.CENTER_VERTICAL);
        TextView st = one(Ui.text(c, "Target and more  ›", 12, gold ? GOLD : Glass.SOFT, true)); st.setPadding(dp(c, 2), dp(c, 7), dp(c, 10), dp(c, 5)); st.setContentDescription("More for " + name); st.setOnClickListener(v -> act.go("menu")); e.addView(st);
        TextView mo = one(Ui.text(c, made != 0 && today ? "Earned " + money : "", 11.5f, soft, false)); mo.setGravity(Gravity.CENTER); e.addView(mo, new LinearLayout.LayoutParams(0, -2, 1));
        TextView cl = one(Ui.text(c, "Close  ⌃", 12, gold ? GOLD : Glass.SOFT, true)); cl.setPadding(dp(c, 10), dp(c, 7), dp(c, 2), dp(c, 5)); cl.setOnClickListener(v -> act.go("toggle")); e.addView(cl);
        card.addView(e);
    }
    private static LinearLayout pair(Context c, String label, String v, int color, int soft) {
        LinearLayout x = new LinearLayout(c); x.setGravity(Gravity.CENTER); x.addView(one(Ui.text(c, label, 11.5f, soft, false)));
        TextView t = one(Ui.text(c, v, 13.5f, color, true)); t.setPadding(dp(c, 4), 0, 0, 0); x.addView(t); return x;
    }
    private static void tell(Context c, LinearLayout w, String icon, String label, String v, int color, float part, int soft) {
        if (w.getChildCount() > 0) { View l = new View(c); l.setBackgroundColor(0x14FFFFFF); w.addView(l, new LinearLayout.LayoutParams(Math.max(1, dp(c, 1)), -1)); }
        LinearLayout x = new LinearLayout(c); x.setGravity(Gravity.CENTER); x.addView(Glass.icon(c, icon, color, 12));
        if (!label.isEmpty()) { TextView t = one(Ui.text(c, label, 10, soft, false)); t.setPadding(dp(c, 3), 0, 0, 0); x.addView(t); }
        TextView t = one(Ui.text(c, v, 11, color, true)); t.setPadding(dp(c, 4), 0, 0, 0); x.addView(t);
        x.setContentDescription((label.isEmpty() ? "Wallet" : label) + " " + v);
        w.addView(x, new LinearLayout.LayoutParams(0, -1, part));
    }

    private static int dp(Context c, float v) { return Ui.dp(c, v); }
    private static TextView one(TextView t) { t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END); return t; }
    private static LinearLayout.LayoutParams line(Context c, int h, int gap) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, dp(c, h)); l.topMargin = dp(c, gap); return l; }

    private static View row(Context c, String name, String app, String label, int[] v, List3 list, String suffix, boolean gold) {
        LinearLayout r = new LinearLayout(c); r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(c, 8), 0, dp(c, 3), dp(c, 2));
        r.setBackground(new Line(c, app.isEmpty() ? 0 : color(app), gold, v[0] > 0 ? Math.min(1f, v[1] / (float) v[0]) : v[1] > 0 ? 1f : 0f));
        LinearLayout n = new LinearLayout(c); n.setGravity(Gravity.CENTER_VERTICAL);
        if (!app.isEmpty()) n.addView(Glass.badge(c, app, label, 19));
        n.addView(one(Ui.text(c, label, app.isEmpty() ? 13 : 12, 0xFFFFFFFF, app.isEmpty())));
        r.addView(n, new LinearLayout.LayoutParams(0, -2, 1.75f));
        String[][] k = { { "payment", "funds sent" }, { "done", "trades done" }, { "notInt", "not interested" } };
        int[] col = { FUNDS, DONE, NOT };
        for (int i = 0; i < 3; i++) {
            final int x = v[i]; final String key = "member:" + name + ":" + k[i][0] + suffix, title = name + ": " + (app.isEmpty() ? "" : label + " ") + k[i][1];
            TextView t = one(Ui.text(c, num(x), app.isEmpty() ? 17 : 15, app.isEmpty() ? 0xFFFFFFFF : x == 0 ? ZERO : col[i], true));
            t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false);
            t.setOnClickListener(q -> list.open(key, title, x));
            r.addView(t, new LinearLayout.LayoutParams(0, -1, 1));
        }
        return r;
    }

    private static void fact(Context c, LinearLayout f, String label, int n, String key, String title, List3 list, int soft) {
        if (f.getChildCount() > 0) { View l = new View(c); l.setBackgroundColor(0x1CFFFFFF); f.addView(l, new LinearLayout.LayoutParams(Math.max(1, dp(c, 1)), dp(c, 18))); }
        LinearLayout x = pair(c, label, num(n), 0xFFFFFFFF, soft);
        x.setContentDescription(title); x.setOnClickListener(v -> list.open(key, title, n));
        f.addView(x, new LinearLayout.LayoutParams(0, -1, 1));
    }

    // ---------- drawings ----------

    private abstract static class Pic extends Drawable {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF r = new RectF();
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Dark card, a soft light in the upper corner and a thin bright edge. look: 0 = blue, 1 = gold (target done), 2 = hot, 3 = the big card of the home page. */
    static final class Back extends Pic {
        private static final int[][] L = { // fill, fill below, light, edge ×4
            { 0xFF141D3A, 0xFF090D1B, 0x99223A80, 0xFFA9C4FF, 0xFF4A67B8, 0xFF1F2C52, 0xFF3A549C }, { 0xFF231A0B, 0xFF0C0905, 0x997A581A, 0xFFFFF3CC, 0xFFD9A441, 0xFF7A5518, 0xFFFFE29A },
            { 0xFF141D3A, 0xFF090D1B, 0x99402A6E, 0xFFFFD0A8, 0xFFFF7A3D, 0xFF5A2A22, 0xFFFF9A3D }, { 0xFF0C1538, 0xFF080D20, 0xFF1C3A9A, 0xFF8FB6FF, 0xFF3F5FB4, 0xFF1B2C5C, 0xFF5B7FD6 } };
        final float round, w; final int[] l; Shader fill, glow, edge;
        Back(Context c, int look) { round = dp(c, look == 3 ? 25 : 21); w = Math.max(1, dp(c, 1.3f)); l = L[look]; }
        @Override protected void onBoundsChange(android.graphics.Rect b) {
            if (b.width() <= 0 || b.height() <= 0) return;
            fill = new LinearGradient(b.left, b.top, b.left + b.width() * 0.3f, b.bottom, l[0], l[1], Shader.TileMode.CLAMP);
            glow = new RadialGradient(b.left + b.width() * 0.08f, b.top, b.width() * 0.8f, l[2], l[2] & 0xFFFFFF, Shader.TileMode.CLAMP);
            edge = new LinearGradient(b.left, b.top, b.right, b.bottom, new int[]{ l[3], l[4], l[5], l[6] }, new float[]{ 0, 0.2f, 0.55f, 1 }, Shader.TileMode.CLAMP);
        }
        @Override public void draw(Canvas c) {
            r.set(getBounds()); r.inset(w / 2, w / 2);
            p.setStyle(Paint.Style.FILL); p.setShader(fill); c.drawRoundRect(r, round, round, p);
            p.setShader(glow); c.drawRoundRect(r, round, round, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); p.setShader(edge); c.drawRoundRect(r, round, round, p);
        }
    }

    /** The small graph on a card: his trades of today, added up. */
    static final class Spark extends View {
        final int[] v; final int color; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final Path l = new Path(), f = new Path(); float ex, ey;
        Spark(Context c, JSONArray a, int color) { super(c); this.color = color; v = new int[a.length()]; for (int i = 0; i < v.length; i++) v[i] = a.optInt(i); setContentDescription("Trades of today: " + v[v.length - 1]); }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            float d = getResources().getDisplayMetrics().density, top = 6 * d, base = h - 4 * d, right = w - 6 * d; int max = 1, n = v.length; for (int x : v) max = Math.max(max, x);
            float[] xs = new float[n], ys = new float[n]; for (int i = 0; i < n; i++) { xs[i] = 2 * d + (right - 2 * d) * i / (n - 1); ys[i] = base - (base - top) * v[i] / max; }
            l.reset(); f.reset(); l.moveTo(xs[0], ys[0]); Layers.smooth(l, xs, ys, false); f.addPath(l); f.lineTo(xs[n - 1], h); f.lineTo(xs[0], h); f.close(); ex = xs[n - 1]; ey = ys[n - 1];
        }
        @Override protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            p.setStyle(Paint.Style.FILL); p.setShader(new LinearGradient(0, 0, 0, getHeight(), fade(color, 0x80), fade(color, 0), Shader.TileMode.CLAMP)); c.drawPath(f, p); p.setShader(null);
            p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(5 * d); p.setColor(fade(color, 0x30)); c.drawPath(l, p); p.setStrokeWidth(2 * d); p.setColor(color); c.drawPath(l, p);
            p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawCircle(ex, ey, 4 * d, p); p.setColor(0xFFFFFFFF); c.drawCircle(ex, ey, 2.5f * d, p);
        }
    }

    /** One campaign: its colour on the left edge, and below how many of the funded users traded. color 0 = the blue line with the total. */
    private static final class Line extends Pic {
        final int color; final boolean gold; final float part, d; final Path clip = new Path();
        Line(Context c, int color, boolean gold, float part) { this.color = color; this.gold = gold; this.part = part; d = c.getResources().getDisplayMetrics().density; }
        @Override protected void onBoundsChange(android.graphics.Rect b) { clip.reset(); clip.addRoundRect(new RectF(b), 9 * d, 9 * d, Path.Direction.CW); }
        @Override public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            c.save(); c.clipPath(clip);
            p.setShader(new LinearGradient(b.left, 0, b.right, 0, color == 0 ? gold ? 0xFFB98A2E : 0xFF3558B8 : fade(color, 0x33), color == 0 ? gold ? 0xFF5F4716 : 0xFF1F3270 : fade(color, 0x08), Shader.TileMode.CLAMP));
            c.drawRect(b, p); p.setShader(null);
            if (color != 0) { p.setColor(color); c.drawRect(b.left, b.top, b.left + 3 * d, b.bottom, p); }
            c.restore();
            float x = b.left + 9 * d, e = b.right - 8 * d, y = b.bottom - 3.5f * d;
            r.set(x, y, e, y + 2 * d); p.setColor(0x14FFFFFF); c.drawRoundRect(r, d, d, p);
            if (part > 0) { r.set(x, y, x + Math.max(2 * d, (e - x) * part), y + 2 * d); p.setColor(color == 0 ? 0xE6FFFFFF : fade(color, 0xDD)); c.drawRoundRect(r, d, d, p); }
        }
    }

    /** Ring filled up to `share`, in the colours of the apps the trades came from. */
    private static final class Meter extends View {
        final List<JSONObject> apps; final int all; final float share; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF r = new RectF();
        Meter(Context c, List<JSONObject> apps, int all, float share) { super(c); this.apps = apps; this.all = all; this.share = share; p.setStyle(Paint.Style.STROKE); }
        @Override protected void onDraw(Canvas c) {
            float w = dp(getContext(), 9);
            p.setStrokeWidth(w); r.set(w / 2, w / 2, getWidth() - w / 2, getHeight() - w / 2);
            p.setColor(0x16FFFFFF); c.drawArc(r, 0, 360, false, p);
            float at = -90;
            if (all > 0 && share > 0) for (JSONObject o : apps) {
                float a = 360 * share * o.optInt("done") / all;
                if (a <= 0) continue;
                p.setColor(color(o.optString("key"))); c.drawArc(r, at, a, false, p); at += a;
            }
        }
    }
}

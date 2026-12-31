package com.aisha.team;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/** One chat of the list (v7.5, 27 Dec 2026, the admin's "Waiting Time" design): how long the user waits for a reply, and every app with its own state. */
final class ChatCard extends FrameLayout {
    static final int BG = 0xFF070B16, CARD = 0xFF0E1424, LINE = 0xFF182138, INK = 0xFFF5F8FF, MUTED = 0xFF93A2C2, BLUE = 0xFF2F6BFF;
    static final int GREEN = 0xFF3DD68C, AMBER = 0xFFF5B544, RED = 0xFFFF6B6B, SENT = 0xFF5EA2FF;
    private static final String[] APPS = { "angel", "choice", "5paisa", "stocko", "hdfc", "others" };

    // ---------- words ----------

    /** 46m, 3h 26m, and from 24 hours on only days. */
    static String waited(long ms) {
        long m = Math.max(0, ms / 60000L);
        if (m < 60) return Math.max(1, m) + "m";
        if (m < 1440) return m / 60 + "h " + m % 60 + "m";
        return m / 1440 + (m < 2880 ? " day" : " days");
    }
    static int waitColor(long ms) { return ms < 3600000L ? GREEN : ms < 3 * 3600000L ? AMBER : RED; }

    /** App → pending / payment_sent / done, always in the same order. */
    static Map<String, String> states(String trades) {
        Map<String, String> m = new LinkedHashMap<>();
        if (trades == null || trades.isEmpty()) return m;
        try { JSONObject o = new JSONObject(trades); for (String k : APPS) { String s = o.optString(k); if (!s.isEmpty()) m.put(k, s); } } catch (Exception ignored) { }
        return m;
    }

    // ---------- small parts, also for the top of the list ----------

    static TextView text(Context c, String s, float sp, int color, boolean bold) { TextView t = Ui.text(c, s, sp, color, bold); t.setTypeface(Glass.font(c, bold)); return t; }
    static GradientDrawable tile(Context c, int bg, int line, float r) { GradientDrawable g = Ui.round(bg, Ui.dp(c, r)); g.setStroke(Math.max(1, Ui.dp(c, 1)), Skin.c(line)); return g; }
    static View button(Context c, String icon, String what, View.OnClickListener go) {
        LinearLayout b = new LinearLayout(c); b.setGravity(Gravity.CENTER); b.setBackground(tile(c, CARD, LINE, 14)); b.addView(Glass.icon(c, icon, Glass.SOFT, 20)); b.setContentDescription(what); b.setOnClickListener(go);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40)); l.leftMargin = Ui.dp(c, 7); b.setLayoutParams(l); return b;
    }
    static Drawable logo(Context c, String key, int sizeDp) {
        int id = key.isEmpty() ? 0 : c.getResources().getIdentifier("logo_" + key, "drawable", c.getPackageName()); if (id == 0) return null;
        Drawable d = c.getDrawable(id); d.setBounds(0, 0, Ui.dp(c, sizeDp), Ui.dp(c, sizeDp)); return d;
    }
    private static Drawable mark(Context c, String icon, int color) {
        int id = c.getResources().getIdentifier("ic_" + icon, "drawable", c.getPackageName()); if (id == 0) return null;
        Drawable d = c.getDrawable(id).mutate(); d.setTint(Skin.c(color)); d.setBounds(0, 0, Ui.dp(c, 13), Ui.dp(c, 13)); return d;
    }
    private static int color(String s) { return s.equals("done") ? GREEN : s.equals("payment_sent") ? SENT : s.equals("not_interested") ? RED : AMBER; }
    private static String icon(String s) { return s.equals("done") ? "tick" : s.equals("payment_sent") ? "rupee" : s.equals("not_interested") ? "cross" : "clock"; }
    private static String word(String s) { return s.equals("done") ? "Done" : s.equals("payment_sent") ? "Payment sent" : s.equals("not_interested") ? "Not interested" : "Pending"; }

    static View legend(Context c) {
        LinearLayout r = new LinearLayout(c); r.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), Ui.dp(c, 8));
        for (String s : new String[]{ "pending", "payment_sent", "done" }) {
            TextView t = text(c, word(s), 11.5f, color(s), false); t.setSingleLine(true); t.setCompoundDrawables(mark(c, icon(s), color(s)), null, null, null); t.setCompoundDrawablePadding(Ui.dp(c, 5)); t.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.rightMargin = Ui.dp(c, 16); r.addView(t, l);
        }
        return r;
    }
    static void tab(Context c, TextView t, String name, int n, boolean on) {
        String a = String.valueOf(n); SpannableString s = new SpannableString(a + "\n" + name);
        s.setSpan(new RelativeSizeSpan(1.5f), 0, a.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); s.setSpan(new ForegroundColorSpan(Skin.c(on ? 0xFFDBE6FF : MUTED)), a.length(), s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        t.setTextSize(11.5f); t.setTextColor(Skin.c(INK)); t.setText(s); t.setSelected(on);
        if (on) { GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, Skin.all(0xFF3F7BFF, 0xFF1E4FD6)); g.setCornerRadius(Ui.dp(c, 14)); g.setStroke(Math.max(1, Ui.dp(c, 1)), Skin.c(0xFF5F92FF)); t.setBackground(g); }
        else t.setBackground(tile(c, CARD, LINE, 14));
    }

    // ---------- the card ----------

    private final TextView face, name, agentUp, preview, time, waiting, badge, agent; private final Flow chips; private final Edge back = new Edge(); private String had;
    private int dp(float v) { return Ui.dp(getContext(), v); }

    ChatCard(Context c) {
        super(c); setPadding(dp(12), 0, dp(12), dp(8));
        LinearLayout box = new LinearLayout(c); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(15), dp(11), dp(12), dp(10)); box.setBackground(back); addView(box, new LayoutParams(-1, -2));
        LinearLayout a = new LinearLayout(c); a.setGravity(Gravity.CENTER_VERTICAL); box.addView(a);
        face = text(c, "", 16, 0xFFFFFFFF, true); face.setGravity(Gravity.CENTER); face.setIncludeFontPadding(false); LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(dp(44), dp(44)); fl.rightMargin = dp(11); a.addView(face, fl);
        LinearLayout m = new LinearLayout(c); m.setOrientation(LinearLayout.VERTICAL); a.addView(m, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout nl = new LinearLayout(c); nl.setGravity(Gravity.CENTER_VERTICAL); m.addView(nl);
        name = one(text(c, "", 15.5f, INK, true)); nl.addView(name, new LinearLayout.LayoutParams(-2, -2, 0));
        agentUp = one(text(c, "", 11.5f, MUTED, false)); agentUp.setPadding(dp(6), 0, 0, 0); nl.addView(agentUp, new LinearLayout.LayoutParams(0, -2, 1));
        preview = one(text(c, "", 13, MUTED, false)); m.addView(preview);
        LinearLayout e = new LinearLayout(c); e.setOrientation(LinearLayout.VERTICAL); e.setGravity(Gravity.END); e.setPadding(dp(8), 0, 0, 0); a.addView(e);
        time = one(text(c, "", 16, INK, true)); time.setIncludeFontPadding(false); time.setGravity(Gravity.END); e.addView(time, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout w = new LinearLayout(c); w.setGravity(Gravity.CENTER_VERTICAL); LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2); wl.topMargin = dp(4); e.addView(w, wl);
        waiting = one(text(c, "waiting", 11.5f, MUTED, false)); w.addView(waiting);
        badge = one(text(c, "", 11.5f, 0xFFFFFFFF, true)); badge.setGravity(Gravity.CENTER); badge.setMinWidth(dp(22)); badge.setPadding(dp(6), dp(1), dp(6), dp(1)); badge.setBackground(Ui.round(BLUE, dp(11))); LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2); bl.leftMargin = dp(6); w.addView(badge, bl);
        LinearLayout z = new LinearLayout(c); z.setGravity(Gravity.CENTER_VERTICAL); LinearLayout.LayoutParams zl = new LinearLayout.LayoutParams(-1, -2); zl.topMargin = dp(8); box.addView(z, zl);
        chips = new Flow(c, dp(6)); z.addView(chips, new LinearLayout.LayoutParams(0, -2, 1));
        agent = one(text(c, "", 11.5f, MUTED, false)); agent.setPadding(dp(8), 0, 0, 0); z.addView(agent);
    }
    private static TextView one(TextView t) { t.setSingleLine(true); t.setHorizontallyScrolling(false); t.setEllipsize(TextUtils.TruncateAt.END); return t; }

    void show(ListActivity.User u, boolean oneMember) {
        int col = Ui.avatarColor(u.id); long left = u.unread > 0 && u.waitFrom > 0 ? System.currentTimeMillis() - u.waitFrom : -1;
        GradientDrawable f = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{ col, mix(col, 0xFF0A0E1C, .38f) }); f.setShape(GradientDrawable.OVAL); face.setBackground(f);
        face.setText(Ui.initials(u.name)); name.setText(u.name); preview.setText(u.locked ? "Trade done, chat closed" : u.preview.replace("📷 ", ""));
        preview.setCompoundDrawables(null, null, null, null);
        boolean w = left >= 0; back.edge(w ? waitColor(left) : 0xFF2A3654);
        time.setText(w ? waited(left) : Ui.listTime(u.lastTime)); time.setTextColor(Skin.c(w ? waitColor(left) : MUTED)); time.setTextSize(w ? 16 : 12); time.setTypeface(Glass.font(getContext(), w));
        waiting.setVisibility(w ? VISIBLE : GONE); badge.setVisibility(u.unread > 0 ? VISIBLE : GONE); badge.setText(u.unread > 99 ? "99+" : String.valueOf(u.unread));
        Map<String, String> s = states(u.trades); boolean no = "not_interested".equals(u.tradeStatus);
        if (s.isEmpty() && !no && !u.tradeStatus.isEmpty()) s.put(u.tradeCampaign.isEmpty() ? "others" : u.tradeCampaign, u.tradeStatus);
        String key = s + "|" + no;
        if (!key.equals(had)) {
            had = key; chips.removeAllViews();
            if (no) chips.addView(chip("", "not_interested"));
            for (Map.Entry<String, String> x : s.entrySet()) chips.addView(chip(x.getKey(), x.getValue()));
            if (chips.getChildCount() == 0) { TextView t = text(getContext(), "App not set", 11.5f, MUTED, true); t.setSingleLine(true); t.setPadding(dp(9), dp(3), dp(9), dp(3)); GradientDrawable g = Ui.round(0xFF151D33, dp(12)); g.setStroke(Math.max(1, dp(1)), Skin.c(0xFF3A4768), dp(4), dp(3)); t.setBackground(g); chips.addView(t); }
        }
        // Who looks after him; in Payment, Done and Not Int also when that was set.
        String who = !u.assignedTo.isEmpty() ? u.assignedTo : u.tradeBy; if (oneMember) who = "";
        String at = u.tradeStatus.isEmpty() || u.tradeAt == 0 ? "" : Ui.listTime(u.tradeAt), all = who + (who.isEmpty() || at.isEmpty() ? "" : " · ") + at;
        boolean up = chips.getChildCount() > 2; name.setMaxWidth(up ? dp(108) : Integer.MAX_VALUE); agentUp.setText(up ? all : ""); agent.setText(up ? "" : all); agent.setVisibility(up || all.isEmpty() ? GONE : VISIBLE);
        setContentDescription(u.name + (w ? ", waiting " + waited(left) : ""));
    }
    private TextView chip(String app, String state) {
        Context c = getContext(); int k = color(state); TextView t = text(c, app.isEmpty() ? word(state) : Ui.appName(app), 11.5f, k, true); t.setSingleLine(true); t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(app.isEmpty() ? 9 : 4), dp(3), dp(7), dp(3)); t.setCompoundDrawablePadding(dp(4)); t.setCompoundDrawables(logo(c, app, 17), null, mark(c, icon(state), k), null); if (logo(c, app, 17) == null) t.setPadding(dp(9), dp(3), dp(7), dp(3));
        t.setBackground(tile(c, (k & 0xFFFFFF) | 0x22000000, (k & 0xFFFFFF) | 0x73000000, 12)); t.setContentDescription((app.isEmpty() ? "" : Ui.appName(app) + ": ") + word(state)); return t;
    }
    private static int mix(int a, int b, float f) { int r = 0xFF; for (int s = 16; s >= 0; s -= 8) r = r << 8 | Math.round((a >> s & 255) * (1 - f) + (b >> s & 255) * f); return r; }

    /** Dark card with a coloured edge on the left. */
    private final class Edge extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Path q = new Path(); private int color;
        void edge(int c) { if (c != color) { color = c; invalidateSelf(); } }
        @Override public void draw(Canvas c) {
            float w = getBounds().width(), h = getBounds().height(), r = dp(16), s = Math.max(1, dp(1)); RectF b = new RectF(s / 2, s / 2, w - s / 2, h - s / 2);
            p.setStyle(Paint.Style.FILL); p.setColor(Skin.s(CARD)); c.drawRoundRect(b, r, r, p); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s); p.setColor(Skin.c(LINE)); c.drawRoundRect(b, r, r, p);
            q.reset(); q.addRoundRect(new RectF(0, 0, w, h), r, r, Path.Direction.CW); c.save(); c.clipPath(q); p.setStyle(Paint.Style.FILL); p.setColor(Skin.c(color)); c.drawRect(0, 0, dp(4), h, p); c.restore();
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Puts the tags next to each other and starts a new line when there is no room. */
    private static final class Flow extends ViewGroup {
        private final int gap; Flow(Context c, int gap) { super(c); this.gap = gap; }
        private int lay(int w, boolean set) {
            int x = 0, y = 0, line = 0;
            for (int i = 0; i < getChildCount(); i++) { View v = getChildAt(i); int a = v.getMeasuredWidth(), b = v.getMeasuredHeight(); if (x > 0 && x + a > w) { x = 0; y += line + gap; line = 0; } if (set) v.layout(x, y, x + a, y + b); x += a + gap; line = Math.max(line, b); }
            return y + line;
        }
        @Override protected void onMeasure(int ws, int hs) { int w = MeasureSpec.getSize(ws); for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)); setMeasuredDimension(w, lay(w, false)); }
        @Override protected void onLayout(boolean c, int l, int t, int r, int b) { lay(r - l, true); }
    }
}

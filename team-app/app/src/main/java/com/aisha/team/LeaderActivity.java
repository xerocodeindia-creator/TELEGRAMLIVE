package com.aisha.team;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Leaderboard in black and gold (27 Dec 2026, his design). The numbers are in Board, the podium is drawn by Stage. */
public class LeaderActivity extends Activity {
    static final int BG = 0xFF07080C, PANEL = 0xFF0A0C12, CARD = 0xFF10131B, LINE = 0xFF1F2430, INK = 0xFFF7F4EC, MUTED = 0xFFA2ABBC, GOLD = 0xFFF3D68C;
    static final int[] APP = { 0xFFF5A54A, 0xFF8FB0FF, 0xFFFF8FA8 };
    private static final int[] METAL = Stage.METAL[0];
    // tab: name, key in the answer, range of lists and Excel, words
    private static final String[][] TABS = { { "Today", "today", "today", "today" }, { "Week", "week", "7d", "this week" }, { "Month", "month", "month", "this month" } };

    private static JSONObject kept; static void forget() { kept = null; }
    private static final Typeface[] FONT = new Typeface[4];
    static Typeface font(Context c, int weight) {
        int i = weight / 100 - 5; String[] n = { "Medium", "SemiBold", "Bold", "ExtraBold" };
        if (FONT[i] == null) try { FONT[i] = Typeface.createFromAsset(c.getAssets(), "Manrope-" + n[i] + ".ttf"); } catch (RuntimeException e) { FONT[i] = Glass.font(c, i > 0); }
        return FONT[i];
    }
    static String num(int n) { return String.format(java.util.Locale.US, "%,d", n); }

    private float u; // one design unit (390 of them = the width of the screen)
    private int tab; private boolean opened, failed; private LinearLayout page; private FrameLayout root; private ValueAnimator anim;
    private final List<Runnable> steps = new ArrayList<>(); private float at = 1;
    private int d(float v) { return Math.round(v * u); }

    @Override protected void onResume() { super.onResume(); Ui.look(true); }
    @Override protected void onDestroy() { super.onDestroy(); if (anim != null) anim.cancel(); }
    @Override public void finish() { super.finish(); Fx.out(this); }

    @Override protected void onCreate(Bundle s) {
        int th = getResources().getIdentifier("GlassTheme", "style", getPackageName()); if (th != 0) setTheme(th);
        Ui.look(true); super.onCreate(s);
        if (!Api.hasSession(this) || !Api.isMaster(this)) { startActivity(new Intent(this, LoginActivity.class)); finish(); return; }
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(PANEL);
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        u = Math.min(m.widthPixels / (float) Stage.W, m.density * 1.25f); // tablets: not wider than a big phone
        ScrollView sc = new ScrollView(this); sc.setBackgroundColor(BG); sc.setVerticalScrollBarEnabled(false); sc.setOverScrollMode(View.OVER_SCROLL_NEVER); sc.setFillViewport(true);
        root = new FrameLayout(this); page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        root.addView(page, new FrameLayout.LayoutParams(d(Stage.W), -1, Gravity.CENTER_HORIZONTAL));
        sc.addView(root, new ScrollView.LayoutParams(-1, -2)); setContentView(sc);
        show(); load();
    }

    private void load() {
        failed = false;
        Api.get(this, "/api/admin/leaderboard", new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (isFinishing()) return; boolean same = kept != null && kept.toString().equals(j.toString()); kept = j; if (!same) show(); }
            public void fail(Exception e) { if (isFinishing()) return; failed = true; if (kept == null) show(); else android.widget.Toast.makeText(LeaderActivity.this, "Could not refresh. These are the last numbers.", android.widget.Toast.LENGTH_LONG).show(); }
        });
    }

    // ---------- the page ----------

    private void show() {
        if (anim != null) anim.cancel();
        steps.clear(); page.removeAllViews();
        boolean ready = kept != null;
        Board b = Board.of(ready ? kept.optJSONObject(TABS[tab][1]) : null);
        Stage st = new Stage(this, b, u, ready ? "No scores yet " + TABS[tab][3] : failed ? "Could not load" : "Loading…");
        header(st); page.addView(st, new LinearLayout.LayoutParams(-1, d(Stage.H)));
        steps.add(() -> st.set(at));
        LinearLayout pn = new LinearLayout(this); pn.setOrientation(LinearLayout.VERTICAL); pn.setPadding(d(14), d(18), d(14), d(28)); pn.setBackground(new Top());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1); lp.topMargin = -d(30); page.addView(pn, lp);
        if (!ready) { if (failed) { TextView a = text("Tap to try again", 15, 700, GOLD); a.setGravity(Gravity.CENTER); a.setPadding(0, d(24), 0, d(24)); a.setOnClickListener(v -> { failed = false; show(); load(); }); pn.addView(a, new LinearLayout.LayoutParams(-1, -2)); } go(false); return; }
        boolean more = false; for (Board.Row r : b.rows) more |= r.rank == 0 || r.rank > 3;
        if (b.total() > 0 && more) {
            columns(pn);
            for (Board.Row r : b.rows) if (r.rank == 0 || r.rank > 3) person(pn, b, r);
        }
        team(pn, b);
        go(true);
    }

    /** Light movement when it opens. Nothing moves when the phone has animations switched off. */
    private void go(boolean move) {
        boolean still = Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1) == 0;
        if (!move || still) { step(1); return; }
        step(0); anim = ValueAnimator.ofFloat(0, 1); anim.setDuration(opened ? 600 : 1100); opened = true; anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(x -> step((float) x.getAnimatedValue())); anim.start();
    }
    private void step(float v) { at = v; for (Runnable r : steps) r.run(); }
    private float soft() { return 1 - (1 - at) * (1 - at) * (1 - at); }
    private void counting(TextView t, int n, String after) { steps.add(() -> t.setText(num(Math.round(n * soft())) + after)); }

    private void header(FrameLayout st) {
        LinearLayout h = new LinearLayout(this); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(d(16), d(12), d(16), 0);
        View back = round("a_back", "Back"), ex = round("excel", "Leaderboard Excel");
        back.setOnClickListener(v -> finish()); ex.setOnClickListener(v -> Glass.download(this, "range=" + TABS[tab][2] + "&kind=board", "Leaderboard, " + TABS[tab][3]));
        TextView n = text("Leaderboard", 20, 800, INK); n.setGravity(Gravity.CENTER);
        h.addView(back); h.addView(n, new LinearLayout.LayoutParams(0, -2, 1)); h.addView(ex);
        st.addView(h, new FrameLayout.LayoutParams(-1, d(56)));
        LinearLayout pill = new LinearLayout(this); pill.setPadding(d(4), d(4), d(4), d(4)); GradientDrawable g = Ui.round(0xE610131B, d(22)); g.setStroke(Math.max(1, d(1)), LINE); pill.setBackground(g);
        for (int i = 0; i < TABS.length; i++) {
            final int k = i; boolean on = i == tab;
            TextView t = text(TABS[i][0], 14, on ? 800 : 600, on ? 0xFF1A1408 : MUTED); t.setGravity(Gravity.CENTER); t.setSelected(on);
            if (on) t.setBackground(gold(18));
            t.setOnClickListener(v -> { if (tab != k) { tab = k; show(); } });
            pill.addView(t, new LinearLayout.LayoutParams(0, -1, 1));
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(d(270), d(44), Gravity.CENTER_HORIZONTAL); lp.topMargin = d(68); st.addView(pill, lp);
    }
    private View round(String icon, String what) {
        LinearLayout b = new LinearLayout(this); b.setGravity(Gravity.CENTER); GradientDrawable g = Ui.round(0xE610131B, d(22)); g.setStroke(Math.max(1, d(1)), 0x99EDCB78); b.setBackground(g);
        View i = Glass.icon(this, icon, GOLD, 20); b.addView(i, new LinearLayout.LayoutParams(d(20), d(20))); b.setContentDescription(what);
        b.setLayoutParams(new LinearLayout.LayoutParams(d(44), d(44))); return b;
    }
    private GradientDrawable gold(float rad) { GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{ METAL[3], METAL[1], 0xFFC4943C, METAL[1] }); g.setCornerRadius(d(rad)); return g; }

    private TextView text(String s, float size, int weight, int color) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * u); t.setTypeface(font(this, weight)); t.setTextColor(color);
        t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END); t.setIncludeFontPadding(false); return t;
    }

    // rank 24 | photo 36 + 8 | name | 3 × 41 | total 48
    private void columns(LinearLayout to) {
        LinearLayout h = new LinearLayout(this); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(d(12), 0, d(10), d(10));
        h.addView(text("Member", 10.8f, 600, MUTED), new LinearLayout.LayoutParams(0, -2, 1));
        for (int i = 0; i < Board.APPS.length; i++) { TextView t = text(Board.TITLES[i], 10.8f, 700, APP[i]); t.setEllipsize(null); t.setGravity(Gravity.CENTER); h.addView(t, new LinearLayout.LayoutParams(d(41), -2)); }
        TextView t = text("Total", 10.8f, 700, GOLD); t.setGravity(Gravity.CENTER); h.addView(t, new LinearLayout.LayoutParams(d(48), -2)); to.addView(h);
    }

    private void person(LinearLayout to, Board b, Board.Row r) {
        boolean me = Fx.key(r.name).equals(Fx.key(Api.memberName(this)));
        LinearLayout c = new LinearLayout(this); c.setGravity(Gravity.CENTER_VERTICAL); c.setPadding(d(12), 0, d(10), 0);
        GradientDrawable g = me ? new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{ 0xFF2A2110, 0xFF17130C }) : Ui.round(CARD, 0);
        g.setCornerRadius(d(18)); g.setStroke(Math.max(1, d(me ? 1.4f : 1)), me ? METAL[1] : LINE); c.setBackground(g);
        TextView no = text(r.rank == 0 ? "–" : String.valueOf(r.rank), 15, 800, me ? GOLD : MUTED); no.setEllipsize(null); c.addView(no, new LinearLayout.LayoutParams(d(24), -2));
        FrameLayout ph = photo(this, r.name, 36 * u, me ? METAL[1] : 0xFF3A4255); LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(d(36), d(36)); pl.rightMargin = d(8); c.addView(ph, pl);
        LinearLayout who = new LinearLayout(this); who.setOrientation(LinearLayout.VERTICAL); who.setPadding(0, 0, d(4), 0);
        who.addView(text(r.shown, 14.5f, 700, INK));
        int up = r.was > 0 && r.rank > 0 ? r.was - r.rank : 0;
        String under = me && r.rank > 1 ? b.need(r) + " more for " + nth(b.above(r)) : r.rank == 0 || r.was == 0 ? "" : up > 0 ? "Up " + up : up < 0 ? "Down " + -up : "Same";
        if (!under.isEmpty()) { TextView t = text(under, 11, 600, me ? GOLD : up > 0 ? 0xFF5FD38D : up < 0 ? 0xFFFF7A7A : 0xFF8790A1); t.setPadding(0, d(4), 0, 0); who.addView(t); }
        c.addView(who, new LinearLayout.LayoutParams(0, -2, 1));
        for (int i = 0; i < Board.APPS.length; i++) {
            final int k = i; TextView t = text("0", 15, 700, r.n[i] == 0 ? 0xFF5C6474 : INK); t.setGravity(Gravity.CENTER); counting(t, r.n[i], "");
            if (r.n[i] > 0) t.setOnClickListener(v -> list(r, k));
            c.addView(t, new LinearLayout.LayoutParams(d(41), -1));
        }
        TextView all = text("0", 17, 800, me ? 0xFF1A1408 : INK); all.setGravity(Gravity.CENTER); all.setEllipsize(null); if (r.total() > 999) all.setTextSize(TypedValue.COMPLEX_UNIT_PX, 13 * u);
        if (me) all.setBackground(gold(12)); else { GradientDrawable q = Ui.round(0xFF191E2A, d(12)); q.setStroke(Math.max(1, d(1)), 0xFF2A3142); all.setBackground(q); }
        counting(all, r.total(), ""); LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(d(44), d(38)); al.leftMargin = d(4); c.addView(all, al);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, d(64)); lp.bottomMargin = d(8); to.addView(c, lp);
    }
    private static String nth(int n) { return n + (n % 100 >= 11 && n % 100 <= 13 ? "th" : n % 10 == 1 ? "st" : n % 10 == 2 ? "nd" : n % 10 == 3 ? "rd" : "th"); }
    /** The people behind a number, as on the home page. */
    private void list(Board.Row r, int app) { startActivity(new Intent(this, AdminListActivity.class).putExtra("key", "member:" + r.name + ":done:=" + Board.APPS[app]).putExtra("title", r.name + ": " + Board.TITLES[app] + " trade").putExtra("range", TABS[tab][2]).putExtra("count", r.n[app]).putExtra("query", "range=" + TABS[tab][2])); }

    private void team(LinearLayout to, Board b) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(d(16), d(16), d(16), d(16));
        GradientDrawable g = Ui.round(CARD, d(20)); g.setStroke(Math.max(1, d(1)), LINE); c.setBackground(g);
        c.addView(text("Team total " + TABS[tab][3], 13, 600, MUTED));
        LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.BOTTOM); l.setPadding(0, d(6), 0, d(12)); l.setBaselineAligned(true);
        TextView n = text("0", 32, 800, INK); counting(n, b.total(), ""); l.addView(n);
        TextView of = text(b.goal > 0 ? " of " + num(b.goal) : "", 16, 600, MUTED); l.addView(of, new LinearLayout.LayoutParams(0, -2, 1));
        if (b.goal > 0) { TextView pc = text("0%", 20, 800, GOLD); counting(pc, b.percent(), "%"); l.addView(pc); }
        c.addView(l);
        Bar bar = new Bar(this, b); steps.add(bar::invalidate); c.addView(bar, new LinearLayout.LayoutParams(-1, d(10)));
        LinearLayout f = new LinearLayout(this); f.setPadding(0, d(14), 0, 0);
        for (int i = 0; i < Board.APPS.length; i++) {
            LinearLayout x = new LinearLayout(this); x.setGravity(Gravity.CENTER_VERTICAL | (i == 0 ? Gravity.START : i == 1 ? Gravity.CENTER_HORIZONTAL : Gravity.END));
            View dot = new View(this); dot.setBackground(Ui.round(APP[i], d(4))); LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(d(8), d(8)); dl.rightMargin = d(6); x.addView(dot, dl);
            x.addView(text(Board.TITLES[i] + " ", 13, 600, MUTED)); TextView q = text("0", 14, 800, INK); counting(q, b.app(i), ""); x.addView(q);
            f.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
        }
        c.addView(f); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = d(6); to.addView(c, lp);
    }

    /** Three app colours on one bar, the rest up to the goal stays dark. */
    private final class Bar extends View {
        final Board b; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final Path clip = new Path();
        Bar(Context c, Board b) { super(c); this.b = b; }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), x = 0, whole = Math.max(1, Math.max(b.goal, b.total()));
            clip.reset(); clip.addRoundRect(new RectF(0, 0, w, h), h / 2, h / 2, Path.Direction.CW); c.save(); c.clipPath(clip); p.setColor(0xFF1C212D); c.drawRect(0, 0, w, h, p);
            for (int i = 0; i < Board.APPS.length; i++) { float s = w * b.app(i) / whole * soft(); if (s <= 0) continue; p.setColor(APP[i]); c.drawRect(x, 0, x + s, h, p); x += s; p.setColor(CARD); c.drawRect(x - u, 0, x + u * .5f, h, p); }
            c.restore();
        }
    }

    /** Panel with 30 round top corners and a thin gold line on top. */
    private final class Top extends android.graphics.drawable.Drawable {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final Path q = new Path();
        @Override public void draw(Canvas c) {
            float w = getBounds().width(), h = getBounds().height(), r = 30 * u;
            q.reset(); q.moveTo(0, h); q.lineTo(0, r); q.quadTo(0, 0, r, 0); q.lineTo(w - r, 0); q.quadTo(w, 0, w, r); q.lineTo(w, h); q.close();
            p.setStyle(Paint.Style.FILL); p.setShader(null); p.setColor(PANEL); c.drawPath(q, p);
            q.reset(); q.moveTo(u / 2, r); q.quadTo(u / 2, u / 2, r, u / 2); q.lineTo(w - r, u / 2); q.quadTo(w - u / 2, u / 2, w - u / 2, r);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1, 1.2f * u)); p.setShader(new LinearGradient(0, 0, w, 0, new int[]{ 0x00EDCB78, 0xCCEDCB78, 0xFFFFF6D8, 0xCCEDCB78, 0x00EDCB78 }, new float[]{ 0, .09f, .5f, .91f, 1 }, Shader.TileMode.CLAMP)); c.drawPath(q, p);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Round photo; without one the letters on dark metal. */
    static FrameLayout photo(Context c, String name, float px, int metal) {
        FrameLayout f = Fx.avatar(c, name, name, 40);
        TextView t = (TextView) f.getChildAt(0); t.setTypeface(font(c, 800)); t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px * .34f); t.setTextColor(metal == 0xFF3A4255 ? 0xFFD5DBE7 : metal);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{ 0xFF2A303E, 0xFF12151D }); g.setShape(GradientDrawable.OVAL); if (px < 80) g.setStroke(Math.max(1, Math.round(px / 30)), metal); t.setBackground(g);
        return f;
    }
}

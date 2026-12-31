package com.aisha.team;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** ASHISH TEAM v8.6 (1 Jan 2027): what the pages of the profile and of the telecallers have in common: header, cards, rows, buttons, sheets
 *  from below, and the choice of dates. Rule of the admin: wherever dates can be chosen, "Customize" is always one of them. */
abstract class Page extends Activity {
    static final int GREEN = 0xFF5BE3A8, RED = 0xFFFF9DBB, AMBER = 0xFFFFCF70, WHITE = 0xFFFFFFFF, SOFT = 0xFFB5C1DB;
    LinearLayout root, top, list, foot; TextView title, sub; private View turn;

    int dp(float v) { return Ui.dp(this, v); }
    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    static String num(int n) { return String.format(Locale.US, "%,d", n); }
    static String rs(int n) { return (n < 0 ? "−₹" : "₹") + num(Math.abs(n)); }
    static JSONObject body(Object... kv) { return Mine.body(kv); }

    @Override protected void onCreate(Bundle b) {
        int th = getResources().getIdentifier("GlassTheme", "style", getPackageName()); if (th != 0) setTheme(th);
        Ui.look(true); super.onCreate(b);
    }
    @Override protected void onResume() { super.onResume(); Ui.look(true); }
    @Override public void finish() { super.finish(); Fx.out(this); }
    void login() { startActivity(new Intent(this, LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)); finish(); }
    void go(Intent i) { startActivity(i); Fx.in(this); }

    /** Header with the title and the scrolling page below. back: with the arrow. */
    void shell(String name, boolean back) {
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setFocusableInTouchMode(true); Skin.page(root, Glass.NAVY);
        top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL); top.setPadding(dp(16), dp(14), dp(16), dp(12));
        if (back) { View x = Glass.circle(this, "a_back", Glass.RAISED, Glass.INK, 44); x.setContentDescription("Back"); x.setOnClickListener(v -> finish()); top.addView(x); }
        LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(dp(back ? 12 : 0), 0, dp(8), 0);
        title = Ui.text(this, name, 21, Glass.INK, true); title.setSingleLine(true); title.setEllipsize(TextUtils.TruncateAt.END); t.addView(title);
        sub = Ui.text(this, "", 13, Glass.INK2, false); sub.setVisibility(View.GONE); t.addView(sub); top.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); root.addView(top);
        ScrollView sv = new ScrollView(this); sv.setVerticalScrollBarEnabled(false); list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); list.setPadding(dp(16), dp(2), dp(16), dp(28)); sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1)); setContentView(root); root.requestFocus();
    }
    void sub(String s) { sub.setText(s); sub.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE); }
    LinearLayout round(String icon, String say, View.OnClickListener go) { LinearLayout x = Glass.circle(this, icon, Glass.RAISED, Glass.INK, 44); x.setContentDescription(say); x.setOnClickListener(go); if (top.getChildCount() > 1) ((LinearLayout.LayoutParams) params(x, 44, 44)).leftMargin = dp(8); top.addView(x); return x; }
    private LinearLayout.LayoutParams params(View v, int w, int h) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(w), dp(h)); v.setLayoutParams(l); return l; }
    void refresh(Runnable again) { turn = round("refresh", "Refresh", v -> again.run()).getChildAt(0); }
    void spin() { if (turn != null) Fx.spin(turn); }
    /** Buttons that stay at the bottom. */
    void foot(View... v) {
        if (foot == null) { foot = new LinearLayout(this); foot.setPadding(dp(16), dp(10), dp(16), dp(16)); root.addView(foot, new LinearLayout.LayoutParams(-1, -2)); }
        foot.removeAllViews(); foot.setVisibility(v.length == 0 ? View.GONE : View.VISIBLE);
        for (int i = 0; i < v.length; i++) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1); if (i > 0) l.leftMargin = dp(8); foot.addView(v[i], l); }
    }

    interface Go { void run(JSONObject j); }
    Api.Done<JSONObject> answer(Go go) {
        return new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (isFinishing()) return; if (turn != null) Fx.stop(turn); if (j.optJSONObject("pm") != null) pm = j.optJSONObject("pm"); go.run(j); }
            public void fail(Exception e) { if (isFinishing()) return; if (turn != null) Fx.stop(turn); if (e instanceof Api.Unauthorized) { login(); return; } failed(e); toast(String.valueOf(e.getMessage())); }
        };
    }
    void failed(Exception e) { }

    // ---------- pieces ----------

    LinearLayout.LayoutParams wide(int below) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.bottomMargin = dp(below); return l; }
    LinearLayout col() { LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); return c; }
    LinearLayout line() { LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); return r; }
    LinearLayout.LayoutParams part() { return new LinearLayout.LayoutParams(0, -2, 1); }
    TextView one(String s, float size, int color, boolean bold) { TextView t = Ui.text(this, s, size, color, bold); t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END); return t; }
    LinearLayout card() { LinearLayout c = col(); c.setPadding(dp(16), dp(14), dp(16), dp(14)); c.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 20)); list.addView(c, wide(12)); return c; }
    /** A card whose rows go to its edges. */
    LinearLayout group() { LinearLayout c = col(); c.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 20)); list.addView(c, wide(12)); return c; }
    void rule(LinearLayout to) { View l = new View(this); l.setBackgroundColor(Skin.c(Glass.LINE)); to.addView(l, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)))); }
    TextView head(String s) { TextView t = Ui.text(this, s, 15, SOFT, true); t.setPadding(dp(4), dp(6), 0, dp(8)); list.addView(t); return t; }
    TextView tip(String s) { TextView t = Ui.text(this, s, 13, Glass.INK2, false); t.setPadding(dp(4), dp(2), dp(4), dp(10)); list.addView(t); return t; }
    /** A small square with an icon. */
    LinearLayout square(String icon, int color, int size) { LinearLayout q = new LinearLayout(this); q.setGravity(Gravity.CENTER); q.setBackground(Ui.round(color & 0xFFFFFF | 0x2E000000, dp(12))); q.addView(Glass.icon(this, icon, color, size / 2)); q.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size))); return q; }
    /** One row of a group: something on the left, two lines, something on the right, an arrow when it opens something. */
    LinearLayout item(LinearLayout to, View left, String a, String b, View right, View.OnClickListener go) {
        if (to.getChildCount() > 0) rule(to);
        LinearLayout r = line(); r.setPadding(dp(14), dp(11), dp(12), dp(11)); r.setMinimumHeight(dp(64));
        if (left != null) { r.addView(left); ((LinearLayout.LayoutParams) left.getLayoutParams()).rightMargin = 0; }
        LinearLayout t = col(); t.setPadding(dp(left == null ? 2 : 13), 0, dp(8), 0); t.addView(one(a, 16, Glass.INK, true)); if (!b.isEmpty()) { TextView x = Ui.text(this, b, 13, Glass.INK2, false); x.setMaxLines(3); x.setEllipsize(TextUtils.TruncateAt.END); t.addView(x); } r.addView(t, part());
        if (right != null) r.addView(right);
        if (go != null) { TextView x = Ui.text(this, "›", 22, Glass.INK2, false); x.setIncludeFontPadding(false); x.setPadding(dp(10), 0, dp(4), 0); if (right == null) r.addView(x); r.setContentDescription(a); r.setOnClickListener(go); }
        to.addView(r); return r;
    }
    TextView tag(String s, int color, int fill) { TextView t = Ui.text(this, s, 12, color, true); t.setSingleLine(true); t.setPadding(dp(9), dp(4), dp(9), dp(3)); t.setBackground(Ui.round(fill, dp(9))); return t; }
    TextView big(String s, int color, View.OnClickListener go) { TextView t = Ui.text(this, s, 16, WHITE, true); t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setPadding(dp(8), dp(14), dp(8), dp(13)); t.setBackground(color == 0 ? Ui.tile(this, 0xFF13203F, 0xFF27407A, 16) : Ui.round(color, dp(16))); t.setOnClickListener(go); return t; }
    LinearLayout fact(String label, String v, int color, float size) { LinearLayout c = col(); c.addView(one(label, 12, SOFT, false)); c.addView(one(v, size, color, true)); return c; }
    void pair(LinearLayout to, String a, String b, int left, int right, float size) { LinearLayout r = line(); r.setPadding(0, dp(4), 0, dp(4)); r.addView(Ui.text(this, a, size, left, size > 15), part()); r.addView(Ui.text(this, b, size, right, true)); to.addView(r); }
    TextView chip(String s, boolean on) { TextView t = Ui.text(this, s, 13.5f, on ? WHITE : 0xFFDDE6F8, true); t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setPadding(dp(12), 0, dp(12), 0); t.setBackground(on ? Ui.round(Glass.ACCENT, dp(14)) : Ui.tile(this, Glass.CARD, 0xFF26365F, 14)); t.setSelected(on); return t; }
    /** Side by side, as many in a line as fit. */
    void wrap(LinearLayout to, List<View> v, int inside) {
        int max = getResources().getDisplayMetrics().widthPixels - dp(32 + inside), used = 0; LinearLayout r = null;
        for (View x : v) {
            x.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED); int w = Math.min(max, x.getMeasuredWidth());
            if (r == null || used + w > max) { r = new LinearLayout(this); to.addView(r, wide(8)); used = 0; }
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(w, dp(42)); l.rightMargin = dp(7); r.addView(x, l); used += w + dp(7);
        }
    }

    /** A sheet from the bottom of the screen; its content goes into the returned column. */
    static final class Sheet { Dialog d; LinearLayout b; }
    Sheet sheet(String icon, String name, String what) {
        Sheet s = new Sheet(); s.d = new Dialog(this); s.d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); s.b = col();
        GradientDrawable g = new GradientDrawable(); g.setColor(Skin.c(0xFF0E1530)); float q = dp(26); g.setCornerRadii(new float[]{ q, q, q, q, 0, 0, 0, 0 }); g.setStroke(dp(1), Skin.c(0xFF2C4474)); s.b.setBackground(g); s.b.setPadding(dp(18), dp(12), dp(18), dp(20));
        View bar = new View(this); bar.setBackground(Ui.round(0xFF3A4D7C, dp(3))); LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(44), dp(4)); bl.gravity = Gravity.CENTER_HORIZONTAL; bl.bottomMargin = dp(16); s.b.addView(bar, bl);
        LinearLayout r = line(); if (icon != null) r.addView(square(icon, 0xFF8DB4FF, 42)); LinearLayout t = col(); t.setPadding(dp(icon == null ? 0 : 12), 0, 0, 0); t.addView(Ui.text(this, name, 19, Glass.INK, true)); if (!what.isEmpty()) t.addView(Ui.text(this, what, 13, Glass.INK2, false)); r.addView(t, part()); s.b.addView(r, wide(14));
        ScrollView sv = new ScrollView(this); sv.addView(s.b); s.d.setContentView(sv); android.view.Window w = s.d.getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0)); w.setGravity(Gravity.BOTTOM); w.setLayout(-1, -2); w.setDimAmount(.75f); w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        return s;
    }
    /** A field with its name inside the box. */
    EditText field(LinearLayout to, String name, String hint, String now, int type) {
        LinearLayout c = col(); c.setPadding(dp(15), dp(9), dp(15), dp(5)); c.setBackground(Ui.tile(this, 0xFF141E3C, 0xFF26365F, 15)); c.addView(Ui.text(this, name, 12, Glass.INK2, false));
        EditText e = new EditText(this); e.setInputType(type); e.setHint(hint); e.setHintTextColor(Skin.c(0xFF5F6F92)); e.setTextColor(Skin.c(Glass.INK)); e.setTextSize(16); e.setTypeface(Glass.font(this, true)); e.setBackground(null); e.setPadding(0, dp(3), 0, dp(5)); e.setText(now); e.setContentDescription(name); e.setSaveEnabled(false);
        if ((type & InputType.TYPE_TEXT_FLAG_MULTI_LINE) == 0) e.setSingleLine(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        c.addView(e, new LinearLayout.LayoutParams(-1, -2)); c.setOnClickListener(v -> e.requestFocus()); to.addView(c, wide(10)); return e;
    }
    void ask(String s, String yes, Runnable go) { new AlertDialog.Builder(this).setMessage(s).setNegativeButton("No", null).setPositiveButton(yes, (d, w) -> go.run()).show(); }

    // ---------- dates ----------

    /** The months people are paid for, from the server: December may end on 5 January. */
    JSONObject pm;
    static final String[] MONTHS = { "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December" };
    static String month(String d) { return MONTHS[Integer.parseInt(d.substring(5, 7)) - 1]; }
    static final String[] PERIOD = { "Today", "Yesterday", "Last 7 days", "This month", "Last month", "Customize" };
    int day = 0; String from = "", to = "";
    JSONObject payOf(int back) { return pm == null ? null : pm.optJSONObject(back == 0 ? "cur" : "prev"); }
    String dates() { return dates(day); }
    String dates(int k) {
        long t = System.currentTimeMillis(); String now = Ui.day(t);
        if (k == 3 || k == 4) return "range=pay&from=" + (k - 3);
        String[] f = k == 1 ? new String[]{ Ui.day(t - 86400000L), Ui.day(t - 86400000L) } : k == 2 ? new String[]{ Ui.day(t - 6 * 86400000L), now } : k == 5 ? new String[]{ from, to } : new String[]{ now, now };
        return "range=custom&from=" + f[0] + "&to=" + f[1];
    }
    /** "Today", "December", "3 Dec – 9 Dec". */
    String when() { JSONObject m = day == 3 || day == 4 ? payOf(day - 3) : null; return m != null ? month(m.optString("month")) : day == 5 ? Glass.span(from, to) : PERIOD[day]; }
    /** The days of it, for the small line under the title. */
    String span() { long t = System.currentTimeMillis(); String n = Ui.day(t); JSONObject m = day == 3 || day == 4 ? payOf(day - 3) : null; if (m != null) return Glass.span(m.optString("from"), m.optString("to")); if (day == 3 || day == 4) return PERIOD[day]; return day == 5 ? Glass.span(from, to) : day == 2 ? Glass.span(Ui.day(t - 6 * 86400000L), n) : day == 1 ? Glass.span(Ui.day(t - 86400000L), Ui.day(t - 86400000L)) : Glass.span(n, n); }
    /** All dates as buttons, Customize last. */
    void periods(Runnable again) {
        List<View> v = new ArrayList<>();
        for (int i = 0; i < PERIOD.length; i++) { final int k = i; TextView c = chip(i == 5 && day == 5 ? Glass.span(from, to) : PERIOD[i], day == i); c.setContentDescription("Show " + PERIOD[i]); c.setOnClickListener(x -> pick(k, again)); v.add(c); }
        wrap(list, v, 0);
    }
    void pick(int k, Runnable again) { if (k == 5) Glass.pickRange(this, from, to, (f, t) -> { from = f; to = t; day = 5; again.run(); }); else { day = k; again.run(); } }
    /** The same choice behind one small button, for pages that already have other buttons. */
    TextView dateButton(Runnable again) {
        TextView t = chip(when() + "  ▾", false); t.setContentDescription("Choose dates");
        t.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Which days?").setItems(PERIOD, (d, i) -> pick(i, again)).setNegativeButton("Cancel", null).show()); return t;
    }
    void excel(String kind, String name, String label) { Glass.download(this, dates() + "&kind=" + kind + (name.isEmpty() ? "" : "&member=" + Api.enc(name)), label + ", " + when()); }

    // ---------- pictures of numbers ----------

    /** One bar per day, the amount on top, the day below. */
    static final class Bars extends View {
        private final JSONArray d; private final int max; private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        Bars(Activity a, JSONArray days) { super(a); d = days; int m = 1; StringBuilder s = new StringBuilder("Chart"); for (int i = 0; i < d.length(); i++) { m = Math.max(m, d.optJSONObject(i).optInt("n")); s.append(", ").append(d.optJSONObject(i).optString("day").substring(8)).append(": ").append(d.optJSONObject(i).optInt("n")); } max = m; setContentDescription(s); }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float k = getResources().getDisplayMetrics().density, w = getWidth() / (float) Math.max(1, d.length()), base = getHeight() - 22 * k, bar = Math.min(26 * k, w * .62f); p.setTextAlign(android.graphics.Paint.Align.CENTER);
            for (int i = 0; i < d.length(); i++) {
                JSONObject o = d.optJSONObject(i); int n = o.optInt("n"); float x = w * i + w / 2, h = Math.max(3 * k, (base - 22 * k) * Math.max(0, n) / max);
                p.setColor(0xFFFFFFFF); p.setShader(n > 0 ? new android.graphics.LinearGradient(0, base - h, 0, base, Skin.c(0xFF5B92FF), Skin.c(0xFF2459E8), android.graphics.Shader.TileMode.CLAMP) : null); if (n <= 0) p.setColor(Skin.c(Glass.LINE));
                float r = Math.min(6 * k, h / 2); c.drawRoundRect(new android.graphics.RectF(x - bar / 2, base - h, x + bar / 2, base), r, r, p); p.setShader(null);
                p.setTypeface(Glass.font(getContext(), false)); p.setTextSize(11 * k); p.setColor(Skin.c(Glass.INK2)); c.drawText(String.valueOf(Integer.parseInt(o.optString("day").substring(8))), x, getHeight() - 5 * k, p);
                if (n > 0) { p.setColor(Skin.c(0xFFDDE6F8)); c.drawText(num(n), x, base - h - 6 * k, p); }
            }
        }
    }
    /** The last days with a day of rest shown as empty, at most `most` bars. */
    static JSONArray bars(java.util.Map<String, Integer> by, int most) {
        JSONArray a = new JSONArray(); if (by.isEmpty()) return a; String first = null, last = null; for (String k : by.keySet()) { if (first == null || k.compareTo(first) < 0) first = k; if (last == null || k.compareTo(last) > 0) last = k; }
        long t = Ui.parse(last + "T06:30:00.000Z"); List<JSONObject> l = new ArrayList<>(); for (int i = 0; i < most; i++) { String k = Ui.day(t - i * 86400000L); if (k.compareTo(first) < 0) break; l.add(0, body("day", k, "n", by.containsKey(k) ? by.get(k) : 0)); }
        for (JSONObject o : l) a.put(o); return a;
    }
}

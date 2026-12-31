package com.aisha.team;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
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

/** Ashish Team v4.0 (25 Dec 2026), admin only: expected revenue. The 6-number password (v6.5: or the phone's own lock) is asked every time this screen opens;
 *  the server checks it (5 wrong tries = 10 min wait) and gives a short pass that is kept only while the screen is open. */
public class RevenueActivity extends Activity {
    private static final String[][] RANGES = { {"today", "Today"}, {"yesterday", "Yesterday"}, {"7d", "7 days"}, {"month", "Month"}, {"custom", "Customize"} };
    private String range = "today", from = "", to = "", pin = "";
    private LinearLayout root, body;
    private final List<View> dots = new ArrayList<>();
    private final List<TextView> chips = new ArrayList<>();
    private TextView msg, sub;
    private JSONArray rates;
    private boolean checking, asking; // asking = the phone's own lock is on the screen (v6.5)
    private boolean fromPhone; private android.os.CancellationSignal stop;
    private static final int GOLD = 0xFFEDCF92;

    private int dp(float v) { return Ui.dp(this, v); }

    @Override protected void onCreate(Bundle b) {
        Ui.use(this);
        super.onCreate(null); // never restore an open Revenue screen without the password
        if (!Ui.G) { finish(); return; }
        Api.revenueToken = "";
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.root(root);
        setContentView(root);
        askPin("");
        if (Unlock.on(this)) phoneLock();
    }
    /** Leaving the app (or opening an Excel file) closes Revenue: next time the password is asked again. */
    @Override protected void onStop() { super.onStop(); if (!isChangingConfigurations() && (!asking || !Api.revenueToken.isEmpty())) finish(); } // the phone's PIN page may cover this one
    @Override protected void onActivityResult(int q, int code, Intent d) { super.onActivityResult(q, code, d); if (q == Unlock.REQ) unlocked(code == RESULT_OK); }
    @Override protected void onDestroy() { super.onDestroy(); if (stop != null) stop.cancel(); Api.revenueToken = ""; }

    @Override public void finish() { super.finish(); Fx.out(this); }

    private LinearLayout header(String title, boolean tools) {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(16), dp(14), dp(16), 0);
        View back = Glass.circle(this, "a_back", Glass.CARD, Glass.INK, 44);
        back.setContentDescription("Back");
        back.setOnClickListener(v -> finish());
        h.addView(back);
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(12), 0, 0, 0);
        t.addView(Ui.text(this, title, 22, Ui.TEXT, true));
        if (tools) { sub = Ui.text(this, "", 13, Ui.MUTED, false); t.addView(sub); }
        h.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (tools) {
            View e = Glass.circle(this, "edit", Glass.CARD, Glass.INK, 44);
            e.setContentDescription("Edit rates or password");
            e.setOnClickListener(v -> new AlertDialog.Builder(this).setItems(new String[]{ "Edit rates (report %, trade %, ₹)", "Change revenue password", Unlock.on(this) ? "Turn off phone lock for Revenue" : "Open Revenue with phone lock" }, (d, i) -> { if (i == 0) editRates(); else if (i == 1) changePin(); else phoneSwitch(); }).show());
            h.addView(e);
            View x = Glass.circle(this, "excel", Glass.CARD, Glass.GOLD, 44);
            x.setContentDescription("Revenue Excel: which days?");
            ((LinearLayout.LayoutParams) x.getLayoutParams()).leftMargin = dp(8);
            x.setOnClickListener(v -> Glass.excel(this, "Revenue Excel", "&kind=revenue"));
            h.addView(x);
        }
        return h;
    }

    // ---------- password ----------

    private void askPin(String why) {
        pin = ""; checking = false; Api.revenueToken = "";
        root.removeAllViews(); dots.clear();
        root.addView(header("", false));
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(16), dp(8), dp(16), dp(24));
        c.addView(Glass.circle(this, "lock", Glass.CARD, Glass.GOLD, 64));
        TextView t = Ui.text(this, "Enter password", 22, Ui.TEXT, true); t.setPadding(0, dp(14), 0, dp(2));
        c.addView(t, new LinearLayout.LayoutParams(-2, -2));
        msg = Ui.text(this, why.isEmpty() ? Unlock.on(this) ? "Or use your phone lock" : Unlock.phone(this) && !Unlock.off(this) ? "Type it once. After that your phone lock opens Revenue" : "Needed every time you open Revenue" : why, 13, why.isEmpty() ? Ui.MUTED : 0xFFFFB3A0, false);
        msg.setGravity(Gravity.CENTER);
        c.addView(msg, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout d = new LinearLayout(this);
        d.setPadding(0, dp(22), 0, dp(24));
        for (int i = 0; i < 6; i++) { View v = new View(this); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(15), dp(15)); lp.setMargins(dp(8), 0, dp(8), 0); d.addView(v, lp); dots.add(v); }
        c.addView(d, new LinearLayout.LayoutParams(-2, -2));
        String[][] keys = { {"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"", "0", "⌫"} };
        for (String[] r : keys) {
            LinearLayout l = new LinearLayout(this);
            for (String k : r) {
                View v;
                if (k.equals("⌫")) { v = Glass.circle(this, "erase", 0x00000000, Glass.INK, 70); v.setContentDescription("Delete"); v.setOnClickListener(x -> { if (!checking && !pin.isEmpty()) { pin = pin.substring(0, pin.length() - 1); paintDots(); } }); }
                else {
                    TextView n = Ui.text(this, k, 27, Ui.TEXT, false); n.setGravity(Gravity.CENTER); n.setIncludeFontPadding(false);
                    if (!k.isEmpty()) { n.setBackground(Ui.round(Glass.CARD, dp(35))); n.setOnClickListener(x -> key(k)); }
                    v = n;
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(70), dp(70)); lp.setMargins(dp(12), dp(7), dp(12), dp(7));
                l.addView(v, lp);
            }
            c.addView(l, new LinearLayout.LayoutParams(-2, -2));
        }
        if (Unlock.on(this)) {
            TextView f = Ui.text(this, "Use fingerprint or phone lock", 15, Glass.GOLD, true);
            f.setPadding(dp(20), dp(13), dp(20), dp(12)); f.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 16)); f.setOnClickListener(v -> phoneLock());
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-2, -2); fl.topMargin = dp(14); c.addView(f, fl);
        }
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.addView(c);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        paintDots();
    }

    private void paintDots() { for (int i = 0; i < 6; i++) dots.get(i).setBackground(i < pin.length() ? Ui.round(Glass.GOLD, dp(8)) : Ui.tile(this, 0x00000000, Glass.INK2, 8)); }

    private void key(String k) {
        if (checking || pin.length() >= 6) return;
        pin += k; paintDots();
        if (pin.length() < 6) return;
        fromPhone = false; open();
    }

    // ---------- the phone's own lock (v6.5) ----------

    private void phoneLock() {
        if (checking || asking) return;
        asking = true;
        try { stop = Unlock.ask(this, this::unlocked); } catch (Exception e) { unlocked(false); }
    }
    private void unlocked(boolean ok) {
        if (!asking) return;
        asking = false; stop = null;
        if (!ok || isFinishing() || isDestroyed()) return;
        pin = Unlock.read(this);
        if (!pin.matches("\\d{6}")) { askPin("Type the password once more"); return; }
        paintDots(); fromPhone = true; open();
    }
    private void phoneSwitch() {
        if (Unlock.on(this)) { Unlock.off(this, true); Toast.makeText(this, "Off. Revenue asks for the password", Toast.LENGTH_LONG).show(); return; }
        if (!Unlock.phone(this)) { Toast.makeText(this, "First set a fingerprint or screen lock in your phone settings", Toast.LENGTH_LONG).show(); return; }
        Unlock.off(this, false); askPin("Type the password once to turn it on");
    }

    private void open() {
        final String typed = pin;
        checking = true;
        msg.setText("Checking…"); msg.setTextColor(Skin.c(Ui.MUTED));
        Api.post(this, "/api/admin/revenue", json("action", "open", "pin", pin), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (isFinishing()) return; checking = false; pin = ""; Api.revenueToken = j.optString("token"); if (!fromPhone && !Unlock.on(RevenueActivity.this) && Unlock.keep(RevenueActivity.this, typed)) Toast.makeText(RevenueActivity.this, "Next time your fingerprint or phone lock opens Revenue", Toast.LENGTH_LONG).show(); shell(); }
            public void fail(Exception e) { if (isFinishing()) return; checking = false; pin = ""; paintDots(); if (login(e)) return;
                // The password was changed on another phone: this one forgets the old one.
                if (fromPhone && String.valueOf(e.getMessage()).startsWith("Wrong password")) { Unlock.forget(RevenueActivity.this); askPin("The password was changed. Type the new one"); return; }
                msg.setText(e.getMessage()); msg.setTextColor(Skin.c(0xFFFFB3A0)); }
        });
    }

    private boolean login(Exception e) {
        if (!(e instanceof Api.Unauthorized)) return false;
        startActivity(new Intent(this, LoginActivity.class)); finish(); return true;
    }

    // ---------- revenue ----------

    private void shell() {
        root.removeAllViews(); chips.clear();
        root.addView(header("Revenue", true));
        LinearLayout row = new LinearLayout(this); // all five in one line, like the home screen
        row.setPadding(dp(4), dp(4), dp(4), dp(4));
        row.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 16));
        for (String[] r : RANGES) {
            TextView t = Ui.text(this, r[1], 13, Ui.TEXT, true);
            t.setGravity(android.view.Gravity.CENTER); t.setSingleLine(true); t.setPadding(0, dp(9), 0, dp(8));
            t.setOnClickListener(v -> { if (r[0].equals("custom")) Glass.pickRange(this, from, to, (f, e) -> { from = f; to = e; range = "custom"; load(); }); else { range = r[0]; load(); } });
            row.addView(t, new LinearLayout.LayoutParams(0, -2, r[0].equals("yesterday") ? 1.3f : 1)); chips.add(t);
        }
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2); rl.setMargins(dp(16), dp(16), dp(16), dp(4));
        root.addView(row, rl);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(10), dp(16), dp(32));
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        load();
    }

    private String query() { return "range=" + range + (range.equals("custom") ? "&from=" + from + "&to=" + to : ""); }

    private void load() {
        for (int i = 0; i < RANGES.length; i++) {
            boolean on = RANGES[i][0].equals(range);
            chips.get(i).setTextColor(Skin.c(on ? Ui.SEL_TEXT : Glass.INK2));
            chips.get(i).setBackground(on ? Ui.round(Ui.SEL, dp(12)) : null);
        }
        sub.setText("Loading…");
        final String q = query();
        Api.get(this, "/api/admin/revenue?" + q, new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (isFinishing() || !q.equals(query())) return; show(j); }
            public void fail(Exception e) { if (isFinishing()) return; if (login(e)) return; if (e instanceof Api.Locked) { askPin(e.getMessage()); return; } sub.setText("Could not load: " + e.getMessage()); }
        });
    }

    /** 74020 → ₹74,020 and 1234567 → ₹12,34,567. */
    static String rs(double v) {
        String s = String.valueOf(Math.round(v));
        if (s.length() <= 3) return "₹" + s;
        String end = s.substring(s.length() - 3), h = s.substring(0, s.length() - 3);
        StringBuilder o = new StringBuilder();
        while (h.length() > 2) { o.insert(0, "," + h.substring(h.length() - 2)); h = h.substring(0, h.length() - 2); }
        return "₹" + h + o + "," + end;
    }
    private static String n1(double v) { return v == Math.rint(v) ? String.valueOf((long) v) : String.format(java.util.Locale.US, "%.1f", v); }

    private void show(JSONObject j) {
        rates = j.optJSONArray("rates");
        body.removeAllViews();
        JSONObject r = j.optJSONObject("range");
        if (r != null) sub.setText(Glass.span(r.optString("from"), r.optString("to")));
        double total = j.optDouble("total", 0), tr = j.optDouble("tradeRs", 0);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(dp(20), dp(18), dp(20), dp(18));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BL_TR, Skin.all(0xFF0C1533, 0xFF0E1A3E, 0xFF24366F));
        bg.setCornerRadius(dp(24)); bg.setStroke(dp(1), Skin.c(0xFF6E5B33)); top.setBackground(bg);
        LinearLayout h1 = new LinearLayout(this);
        h1.addView(Ui.text(this, "Expected revenue", 15, 0xFFC9D4EC, false), new LinearLayout.LayoutParams(0, -2, 1));
        if (r != null) h1.addView(Ui.text(this, Glass.span(r.optString("from"), r.optString("to")), 14, 0xFFC9D4EC, false));
        top.addView(h1);
        TextView big = Ui.text(this, rs(total), 50, GOLD, true);
        big.setSingleLine(true); big.setIncludeFontPadding(false); big.setLetterSpacing(-0.03f);
        if (android.os.Build.VERSION.SDK_INT >= 26) big.setAutoSizeTextTypeUniformWithConfiguration(26, 50, 2, android.util.TypedValue.COMPLEX_UNIT_SP);
        top.addView(big, new LinearLayout.LayoutParams(-1, dp(62)));
        if (j.has("till")) top.addView(Ui.text(this, "Till 12 AM: about " + rs(j.optDouble("till", 0)), 16, Glass.INK, true));
        top.addView(Ui.text(this, "from " + j.optInt("opened") + " accounts opened", 13, Glass.INK2, false));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(8)); bl.topMargin = dp(16); bl.bottomMargin = dp(10);
        top.addView(new Glass.Bar(this, total > 0 ? (float) (tr / total) : 0, GOLD, total > 0 ? Glass.ACCENT : Glass.LINE), bl);
        LinearLayout h2 = new LinearLayout(this);
        for (int i = 0; i < 2; i++) {
            LinearLayout x = new LinearLayout(this); x.setOrientation(LinearLayout.VERTICAL); x.setGravity(i == 0 ? Gravity.START : Gravity.END);
            for (TextView t : new TextView[]{ Ui.text(this, i == 0 ? "Trade" : "Non-trade", 13, Glass.INK2, false), Ui.text(this, rs(i == 0 ? tr : total - tr), 18, Glass.INK, true) }) { t.setGravity(i == 0 ? Gravity.START : Gravity.END); x.addView(t, new LinearLayout.LayoutParams(-1, -2)); }
            h2.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
        }
        top.addView(h2);
        body.addView(top, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout c = card(dp(12));
        TextView ah = Ui.text(this, "App wise", 16, Ui.TEXT, true); ah.setPadding(0, dp(8), 0, dp(8)); c.addView(ah);
        JSONArray apps = j.optJSONArray("apps");
        if (apps == null || apps.length() == 0) c.addView(Ui.text(this, "No accounts in these dates.", 14, Ui.MUTED, false));
        for (int i = 0; apps != null && i < apps.length(); i++) {
            JSONObject a = apps.optJSONObject(i);
            String name = a.optString("app"), key = Glass.appKey(name);
            View ln = new View(this); ln.setBackgroundColor(Skin.c(Glass.LINE)); c.addView(ln, new LinearLayout.LayoutParams(-1, dp(1)));
            LinearLayout l = new LinearLayout(this);
            l.setGravity(Gravity.CENTER_VERTICAL);
            l.setPadding(0, dp(12), 0, dp(9));
            l.addView(Glass.badge(this, key, name, 34));
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setPadding(dp(5), 0, dp(6), 0);
            t.addView(Ui.text(this, name, 15, Ui.TEXT, true));
            t.addView(Ui.text(this, a.optInt("opened") + " accounts  ·  " + Math.round(a.optDouble("reported", 0)) + " in report  ·  " + Math.round(a.optDouble("traded", 0)) + " trade", 11.5f, Ui.MUTED, false));
            l.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            l.addView(Ui.text(this, rs(a.optDouble("rs", 0)), 18, Ui.TEXT, true));
            c.addView(l);
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, dp(5)); pl.bottomMargin = dp(13);
            c.addView(new Glass.Bar(this, total > 0 ? (float) (a.optDouble("rs", 0) / total) : 0, i % 3 == 2 ? Glass.ACCENT : GOLD, Glass.LINE), pl);
        }
        JSONArray days = j.optJSONArray("days");
        if (days != null && days.length() > 1) {
            LinearLayout dc = card(dp(12));
            TextView h = Ui.text(this, "Last " + days.length() + " days", 16, Ui.TEXT, true); h.setPadding(0, dp(8), 0, 0);
            dc.addView(h);
            dc.addView(new Bars(this, days), new LinearLayout.LayoutParams(-1, dp(170)));
        }
        TextView n = Ui.text(this, "Worked out from your rates. Client rewards and ad spend are not taken off.", 12, Ui.MUTED, false);
        n.setPadding(dp(2), dp(12), 0, 0);
        body.addView(n);
    }

    private LinearLayout card(int top) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(8), dp(16), dp(8));
        c.setBackground(Glass.light(dp(22)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = top;
        body.addView(c, lp);
        return c;
    }

    static class Bars extends View {
        final JSONArray d; final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        Bars(Activity a, JSONArray d) { super(a); this.d = d; p.setTypeface(Glass.font(a, true)); p.setTextAlign(android.graphics.Paint.Align.CENTER); }
        @Override protected void onDraw(android.graphics.Canvas c) {
            int n = d.length(); double max = 1;
            for (int i = 0; i < n; i++) max = Math.max(max, d.optJSONObject(i).optDouble("rs", 0));
            float slot = getWidth() / (float) n, w = Math.min(slot * 0.62f, Ui.dp(getContext(), 34)), base = getHeight() - Ui.dp(getContext(), 22), top = Ui.dp(getContext(), 24), r = Ui.dp(getContext(), 7);
            p.setTextSize(Ui.dp(getContext(), 10));
            for (int i = 0; i < n; i++) {
                JSONObject o = d.optJSONObject(i); double v = o.optDouble("rs", 0);
                float x = slot * i + slot / 2, h = (float) Math.max(Ui.dp(getContext(), 2), (base - top) * v / max);
                p.setColor(Skin.c(v <= 0 ? Glass.LINE : i == n - 1 ? GOLD : 0xFF2B4488));
                c.drawRoundRect(new android.graphics.RectF(x - w / 2, base - h, x + w / 2, base), Math.min(r, h / 2), Math.min(r, h / 2), p);
                if (v > 0) { p.setColor(Skin.c(Glass.INK)); c.drawText(v >= 100000 ? String.format(java.util.Locale.US, "%.1fL", v / 100000) : v >= 1000 ? Math.round(v / 1000) + "k" : String.valueOf(Math.round(v)), x, base - h - Ui.dp(getContext(), 5), p); }
                p.setColor(Skin.c(Glass.INK2)); c.drawText(Glass.span(o.optString("d"), o.optString("d")), x, getHeight() - Ui.dp(getContext(), 5), p);
            }
        }
    }

    // ---------- rates and password ----------

    private EditText field(LinearLayout box, String label, String value, int type) {
        TextView l = Ui.text(this, label, 13, Ui.MUTED, true); l.setPadding(dp(2), dp(10), 0, 0);
        box.addView(l);
        EditText e = new EditText(this);
        e.setInputType(type); e.setText(value); e.setSingleLine(true); e.setContentDescription(label);
        box.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }
    private LinearLayout box() { LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(dp(22), dp(4), dp(22), 0); return b; }

    private void editRates() {
        if (rates == null || rates.length() == 0) { Toast.makeText(this, "Rates are still loading", Toast.LENGTH_SHORT).show(); return; }
        String[] names = new String[rates.length()];
        for (int i = 0; i < names.length; i++) { JSONObject r = rates.optJSONObject(i); names[i] = r.optString("app") + "  (" + n1(r.optDouble("report", 0)) + "% report)"; }
        new AlertDialog.Builder(this).setTitle("Rates of which app?").setItems(names, (d, i) -> rate(rates.optJSONObject(i))).setNegativeButton("Cancel", null).show();
    }

    private void rate(JSONObject r) {
        LinearLayout b = box();
        int num = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
        String[] keys = { "report", "trade", "tradeRs", "nonTradeRs" }, labels = { "In report (% of opened)", "Trade (% of report)", "₹ per trade account", "₹ per non-trade account" };
        EditText[] e = new EditText[4];
        for (int i = 0; i < 4; i++) e[i] = field(b, labels[i], n1(r.optDouble(keys[i], 0)), num);
        ScrollView sv = new ScrollView(this); sv.addView(b);
        new AlertDialog.Builder(this).setTitle(r.optString("app")).setView(sv).setNegativeButton("Cancel", null).setPositiveButton("Save", (d, w) -> {
            try {
                JSONArray all = new JSONArray();
                for (int i = 0; i < rates.length(); i++) {
                    JSONObject o = new JSONObject(rates.optJSONObject(i).toString());
                    if (o.optString("app").equals(r.optString("app"))) for (int k = 0; k < 4; k++) o.put(keys[k], Double.parseDouble(e[k].getText().toString().trim()));
                    all.put(o);
                }
                send(json("action", "rates", "rates", all), "Rates saved ✓", true);
            } catch (Exception x) { Toast.makeText(this, "Write a number in every box", Toast.LENGTH_LONG).show(); }
        }).show();
    }

    private void changePin() {
        LinearLayout b = box();
        int t = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        EditText a = field(b, "Password now", "", t), n = field(b, "New password (6 numbers)", "", t), n2 = field(b, "New password again", "", t);
        new AlertDialog.Builder(this).setTitle("Change revenue password").setView(b).setNegativeButton("Cancel", null).setPositiveButton("Save", (d, w) -> {
            String x = n.getText().toString();
            if (!x.matches("\\d{6}")) { Toast.makeText(this, "New password must be 6 numbers", Toast.LENGTH_LONG).show(); return; }
            if (!x.equals(n2.getText().toString())) { Toast.makeText(this, "The two new passwords are not the same", Toast.LENGTH_LONG).show(); return; }
            send(json("action", "change", "pin", a.getText().toString(), "newPin", x), "Password changed ✓", false, () -> { if (Unlock.on(this)) Unlock.keep(this, x); });
        }).show();
    }

    private void send(JSONObject body, String ok, boolean reload) { send(body, ok, reload, null); }
    private void send(JSONObject body, String ok, boolean reload, Runnable then) {
        Api.post(this, "/api/admin/revenue", body, new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (then != null) then.run(); Toast.makeText(RevenueActivity.this, ok, Toast.LENGTH_SHORT).show(); if (reload && !isFinishing()) load(); }
            public void fail(Exception e) { if (isFinishing() || login(e)) return; if (e instanceof Api.Locked) { askPin(e.getMessage()); return; } Toast.makeText(RevenueActivity.this, "Not saved: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
        });
    }

    private static JSONObject json(Object... kv) { JSONObject o = new JSONObject(); try { for (int i = 0; i < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]); } catch (Exception ignored) { } return o; }
}

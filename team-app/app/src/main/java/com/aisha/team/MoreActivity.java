package com.aisha.team;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.Calendar;
import java.util.TimeZone;

/** Ashish Team v6.0 (25 Dec 2026). mode "profile" = my photo (admin and team), and for the admin: "compare" = accounts now against other
 *  days at the same time, "alerts" = phone alerts, "history" = whose chats went to whom. */
public class MoreActivity extends Activity {
    private String mode;
    private LinearLayout root, list;
    private TextView sub;
    private View turn;

    private int dp(float v) { return Ui.dp(this, v); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    /** This screen has the blue look for everybody; the team's other screens keep theirs. */
    private void look() { Ui.look(true); }
    @Override protected void onResume() { super.onResume(); look(); if (mode != null && seenPays != pays && (mode.equals("paid") || mode.equals("payof") || mode.equals("gallery"))) { seenPays = pays; reload(); } if (mode != null && mode.equals("agents")) { Api.MAIN.removeCallbacks(again); Api.MAIN.postDelayed(again, 10000); } }
    @Override protected void onPause() { super.onPause(); Api.MAIN.removeCallbacks(again); }
    /** All agents: looks again by itself every 10 seconds while open. */
    private final Runnable again = new Runnable() { public void run() { Api.get(MoreActivity.this, "/api/admin/agents", new Api.Done<JSONObject>() { public void ok(JSONObject j) { if (!isFinishing()) showAgents(j); } public void fail(Exception e) { } }); Api.MAIN.postDelayed(this, 10000); } };
    @Override public void finish() { super.finish(); Fx.out(this); }

    @Override protected void onCreate(Bundle b) {
        int th = getResources().getIdentifier("GlassTheme", "style", getPackageName()); if (th != 0) setTheme(th);
        look();
        super.onCreate(b);
        mode = String.valueOf(getIntent().getStringExtra("mode"));
        if (!Api.hasSession(this) || (!mode.equals("profile") && !mode.equals("mywallet") && !Api.isMaster(this))) { startActivity(new Intent(this, LoginActivity.class)); finish(); return; }
        pday = getIntent().getIntExtra("pday", mode.equals("paid") || mode.equals("gallery") ? 3 : 0); if (getIntent().hasExtra("from")) { xFrom = getIntent().getStringExtra("from"); xTo = getIntent().getStringExtra("to"); }
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Skin.page(root, Glass.NAVY);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(14), dp(16), dp(12));
        View back = Glass.circle(this, "a_back", Glass.RAISED, Glass.INK, 44);
        back.setContentDescription("Back"); back.setOnClickListener(v -> finish());
        top.addView(back);
        LinearLayout tc = new LinearLayout(this);
        tc.setOrientation(LinearLayout.VERTICAL); tc.setPadding(dp(12), 0, 0, 0);
        tc.addView(Ui.text(this, mode.equals("profile") ? (Mine.agent(this) ? "My profile" : "My photo") : mode.equals("breaks") ? "Breaks & fines" : mode.equals("earnings") ? "Team earnings" : mode.equals("compare") ? "Account open" : mode.equals("alerts") ? "Alerts" : mode.equals("agents") ? "Online / Offline" : mode.equals("excel") ? "Download Excel" : mode.equals("banks") ? "Bank accounts" : mode.equals("paid") ? "Paid to agents" : mode.equals("gallery") ? "Payment gallery" : mode.equals("paypick") ? "Send screenshot to" : mode.equals("payform") ? "Payment to " + getIntent().getStringExtra("name") : mode.endsWith("of") ? String.valueOf(getIntent().getStringExtra("name")) : mode.equals("wallet") ? "Agent wallet" : mode.equals("mywallet") ? "My wallet" : mode.equals("duty") ? "Duty & alarm" : "Transfer history", 21, Glass.INK, true));
        sub = Ui.text(this, "", 13, Glass.INK2, false); sub.setVisibility(View.GONE);
        tc.addView(sub);
        top.addView(tc, new LinearLayout.LayoutParams(0, -2, 1));
        if (!mode.equals("profile") && !mode.equals("excel") && !mode.equals("payform")) {
            LinearLayout rf = Glass.circle(this, "refresh", Glass.RAISED, Glass.INK, 44);
            rf.setContentDescription("Refresh"); turn = rf.getChildAt(0);
            rf.setOnClickListener(v -> reload());
            top.addView(rf);
        }
        root.addView(top);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(4), dp(16), dp(28));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        if (mode.equals("profile")) { profile(); if (Mine.agent(this)) loadPay(); } else if (mode.equals("excel")) excelPage(); else if (mode.equals("payform")) payForm(b); else reload();
    }

    private void sub(String s) { sub.setText(s); sub.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE); }
    private interface Go { void run(JSONObject j); }
    private Api.Done<JSONObject> answer(Go go) {
        return new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (isFinishing()) return; if (turn != null) Fx.stop(turn); if (j.optJSONObject("pm") != null) pm = j.optJSONObject("pm"); go.run(j); }
            public void fail(Exception e) {
                if (isFinishing()) return; if (turn != null) Fx.stop(turn);
                if (e instanceof Api.Unauthorized) { startActivity(new Intent(MoreActivity.this, LoginActivity.class)); finish(); return; }
                sub("Could not load. Press refresh."); toast("Failed: " + e.getMessage());
            }
        };
    }
    private void reload() {
        if (turn != null) Fx.spin(turn);
        if (mode.equals("compare")) Api.get(this, "/api/admin/compare?at=" + at + "&days=" + days, answer(this::showCompare));
        else if (mode.equals("alerts")) { if (list.getChildCount() == 0 && Alerts.last(this).has("set")) showAlerts(Alerts.last(this)); Api.get(this, "/api/admin/alerts", answer(j -> { Alerts.got(this, j); Alerts.read(this); showAlerts(j); })); }
        else if (mode.equals("agents")) Api.get(this, "/api/admin/agents", answer(this::showAgents));
        else if (mode.equals("wallet")) Api.get(this, "/api/admin/wallet?" + dates(), answer(this::showWallets));
        else if (mode.equals("walletof")) Api.get(this, "/api/wallet?name=" + Api.enc(getIntent().getStringExtra("name")) + "&" + dates(), answer(this::showWalletOf));
        else if (mode.equals("earnof")) Api.get(this, "/api/earnings?name=" + Api.enc(getIntent().getStringExtra("name")) + "&" + dates(), answer(this::showEarnOf));
        else if (mode.equals("breaks")) Api.get(this, "/api/admin/breaks", answer(this::showBreaks));
        else if (mode.equals("earnings")) Api.get(this, "/api/admin/earnings?" + dates(), answer(this::showTeamPay));
        else if (mode.equals("banks")) Api.get(this, "/api/bank", answer(this::showBanks));
        else if (mode.equals("paid") || mode.equals("paypick")) Api.get(this, "/api/payouts?" + dates(), answer(mode.equals("paid") ? this::showPaid : this::showPick));
        else if (mode.equals("gallery")) Api.get(this, "/api/payouts?" + dates(), answer(this::showGallery));
        else if (mode.equals("payof")) Api.get(this, "/api/payouts?name=" + Api.enc(getIntent().getStringExtra("name")), answer(this::showPayOf));
        else if (mode.equals("mywallet")) Api.get(this, "/api/wallet", answer(this::showMine));
        else if (mode.equals("duty")) Api.get(this, "/api/admin/duty?day=" + dutyDay, answer(this::showDuty));
        else Api.get(this, "/api/admin/transfers", answer(this::showHistory));
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10);
        list.addView(c, lp);
        return c;
    }
    private TextView button(String s, int color, View.OnClickListener go) {
        TextView t = Ui.text(this, s, 15, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setPadding(dp(10), dp(13), dp(10), dp(12));
        t.setBackground(color == 0 ? Ui.tile(this, 0xFF13203F, 0xFF27407A, 15) : Ui.round(color, dp(15)));
        t.setOnClickListener(go);
        return t;
    }
    private void row(View... v) {
        LinearLayout r = new LinearLayout(this);
        for (int i = 0; i < v.length; i++) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1); if (i > 0) l.leftMargin = dp(8); r.addView(v[i], l); }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(12);
        list.addView(r, lp);
    }
    private TextView head(String s) { TextView t = Ui.text(this, s, 17, Glass.INK, true); t.setPadding(dp(2), dp(12), 0, dp(9)); list.addView(t); return t; }
    private static String num(int n) { return String.format(java.util.Locale.US, "%,d", n); }

    // ---------- compare ----------

    private String at = "", days = "";

    private void showCompare(JSONObject j) {
        list.removeAllViews();
        long into = j.optLong("at");
        int h = (int) (into / 3600000), m = (int) (into / 60000 % 60);
        String till = (h % 12 == 0 ? 12 : h % 12) + ":" + String.format(java.util.Locale.US, "%02d", m) + (h < 12 ? " AM" : " PM");
        sub("Every day till " + till);
        row(button(at.isEmpty() ? "Time ▾" : "Till " + till, 0, v -> new TimePickerDialog(this, (p, hh, mm) -> { at = String.format(java.util.Locale.US, "%02d:%02d", hh, mm); reload(); }, h, m, false).show()),
            button("Date ▾", 0, v -> pickDay()), button("Now", at.isEmpty() && days.isEmpty() ? Glass.ACCENT : 0, v -> { at = ""; days = ""; reload(); }));
        JSONArray d = j.optJSONArray("days");
        int max = 1; for (int i = 0; d != null && i < d.length(); i++) max = Math.max(max, d.optJSONObject(i).optInt("accounts"));
        String today = Ui.day(System.currentTimeMillis()), yest = Ui.day(System.currentTimeMillis() - 86400000L);
        for (int i = 0; d != null && i < d.length(); i++) {
            JSONObject o = d.optJSONObject(i);
            String day = o.optString("day");
            int n = o.optInt("accounts"), leads = o.optInt("leads"), people = o.optInt("people");
            LinearLayout c = card();
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout l = new LinearLayout(this);
            l.setOrientation(LinearLayout.VERTICAL);
            l.addView(Ui.text(this, day.equals(today) ? "Today" : day.equals(yest) ? "Yesterday" : Glass.span(day, day), 16, Glass.INK, true));
            l.addView(Ui.text(this, day.equals(today) ? "till " + till : "till " + till + "  ·  full day " + num(o.optInt("full")), 12, Glass.INK2, false));
            r.addView(l, new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(Ui.text(this, num(n), 32, i == 0 ? 0xFFFFFFFF : Glass.SOFT, true));
            c.addView(r);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(7)); bl.topMargin = dp(9); bl.bottomMargin = dp(11);
            c.addView(new Glass.Bar(this, n / (float) max, Glass.ACCENT, Glass.LINE), bl);
            c.addView(Ui.text(this, num(leads) + " new leads, " + num(people) + " of them opened an account" + (leads > 0 ? " (" + Math.round(people * 100f / leads) + "%)" : ""), 13, Glass.INK, false));
            JSONObject by = o.optJSONObject("byApp");
            StringBuilder s = new StringBuilder();
            java.util.List<String> names = new java.util.ArrayList<>(); if (by != null) for (java.util.Iterator<String> it = by.keys(); it.hasNext(); ) names.add(it.next());
            java.util.Collections.sort(names, (x, y) -> by.optInt(y) - by.optInt(x));
            for (String k : names) s.append(s.length() == 0 ? "" : "   ").append(k.replace(" One", "").replace(" FinX", "")).append(" ").append(by.optInt(k));
            if (s.length() > 0) { TextView t = Ui.text(this, s.toString(), 13, Glass.INK2, false); t.setPadding(0, dp(4), 0, 0); c.addView(t); }
        }
        row(button("Full list", 0, v -> startActivity(new Intent(this, AdminListActivity.class).putExtra("key", "accounts").putExtra("title", "Account open").putExtra("range", "today").putExtra("count", 0).putExtra("query", "range=today"))),
            button("Excel", Glass.ACCENT, v -> Glass.excel(this, "Accounts Excel", "&key=accounts&title=Accounts")));
    }
    private void pickDay() {
        String t = Ui.day(System.currentTimeMillis());
        DatePickerDialog p = new DatePickerDialog(this, (v, y, m, d) -> { String x = String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m + 1, d); days = x.equals(t) ? "" : t + "," + x; reload(); },
            Integer.parseInt(t.substring(0, 4)), Integer.parseInt(t.substring(5, 7)) - 1, Integer.parseInt(t.substring(8, 10)));
        p.getDatePicker().setMaxDate(System.currentTimeMillis()); p.show();
    }

    // ---------- alerts ----------

    private JSONObject set = new JSONObject();

    private void showAlerts(JSONObject j) {
        if (j.optJSONObject("set") != null) set = j.optJSONObject("set");
        list.removeAllViews();
        LinearLayout c = card();
        c.addView(toggle("Goal complete", "When the daily goal is reached", "goal", true));
        c.addView(toggle("Link target complete", "When an Upstox link reaches its target", "links", true));
        c.addView(toggle("Agent offline", "When an agent on duty is away for over 5 minutes", "agents", true));
        LinearLayout wr = new LinearLayout(this); wr.setGravity(Gravity.CENTER_VERTICAL); wr.setPadding(0, dp(7), 0, dp(7));
        LinearLayout wx = new LinearLayout(this); wx.setOrientation(LinearLayout.VERTICAL);
        wx.addView(Ui.text(this, "Instant alarm", 15, Glass.INK, true)); wx.addView(Ui.text(this, "Rings when a wallet is empty or the OpenAI credit is over, even if the app is closed", 12, Glass.INK2, false));
        wr.addView(wx, new LinearLayout.LayoutParams(0, -2, 1));
        Switch ws = new Switch(this); ws.setChecked(Alerts.watching(this)); ws.setContentDescription("Instant alarm"); ws.setOnCheckedChangeListener((v, on) -> Alerts.watch(this, on)); wr.addView(ws);
        c.addView(wr);
        c.addView(toggle("Send to Telegram too", "The same alerts on your Telegram", "telegram", false));
        head("Time alerts");
        JSONArray t = set.optJSONArray("timed");
        for (int i = 0; t != null && i < t.length(); i++) {
            final int k = i; JSONObject o = t.optJSONObject(i);
            LinearLayout r = card(); r.setOrientation(LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout x = new LinearLayout(this); x.setOrientation(LinearLayout.VERTICAL);
            x.addView(Ui.text(this, clock(o.optString("time")), 20, Glass.INK, true));
            String what = o.optString("text");
            x.addView(Ui.text(this, (what.isEmpty() ? "Tell me the accounts" : what) + (o.optBoolean("daily", true) ? "  ·  daily" : "  ·  only once"), 13, Glass.INK2, false));
            r.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
            TextView del = Ui.text(this, "Delete", 13, 0xFFFF9DBB, true); del.setPadding(dp(10), dp(10), dp(12), dp(10));
            del.setContentDescription("Delete alert " + o.optString("time"));
            del.setOnClickListener(v -> { JSONArray n = new JSONArray(); for (int q = 0; q < t.length(); q++) if (q != k) n.put(t.optJSONObject(q)); put("timed", n); });
            r.addView(del);
            Switch s = new Switch(this); s.setChecked(o.optBoolean("on", true));
            s.setOnCheckedChangeListener((v, on) -> { try { o.put("on", on); } catch (Exception ignored) { } put("timed", t); });
            r.addView(s);
        }
        row(button("+  New alert", Glass.ACCENT, v -> newAlert()));
        JSONArray log = j.optJSONArray("log");
        if (log != null && log.length() > 0) head("Past alerts");
        for (int i = 0; log != null && i < Math.min(20, log.length()); i++) {
            JSONObject o = log.optJSONObject(i);
            LinearLayout r = card();
            r.addView(Ui.text(this, o.optString("title"), 15, Glass.INK, true));
            r.addView(Ui.text(this, o.optString("text"), 13, Glass.INK, false));
            r.addView(Ui.text(this, Ui.at("d MMM, h:mm a", o.optLong("t")), 12, Glass.INK2, false));
        }
    }
    private static String clock(String t) { try { int h = Integer.parseInt(t.substring(0, 2)); return (h % 12 == 0 ? 12 : h % 12) + ":" + t.substring(3) + (h < 12 ? " AM" : " PM"); } catch (Exception e) { return t; } }
    private View toggle(String title, String what, String key, boolean def) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, dp(7), 0, dp(7));
        LinearLayout x = new LinearLayout(this); x.setOrientation(LinearLayout.VERTICAL);
        x.addView(Ui.text(this, title, 15, Glass.INK, true)); x.addView(Ui.text(this, what, 12, Glass.INK2, false));
        r.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
        Switch s = new Switch(this); s.setChecked(set.optBoolean(key, def)); s.setContentDescription(title);
        s.setOnCheckedChangeListener((v, on) -> put(key, on));
        r.addView(s);
        return r;
    }
    private void put(String key, Object v) {
        try { set.put(key, v); Api.post(this, "/api/admin/alerts", new JSONObject().put("set", set), answer(j -> { JSONObject o = Alerts.last(this); try { o.put("set", j.optJSONObject("set")); } catch (Exception ignored) { } Alerts.got(this, o); showAlerts(o); })); } catch (Exception ignored) { }
    }
    private void newAlert() {
        Calendar k = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"));
        new TimePickerDialog(this, (p, h, m) -> {
            LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(dp(22), dp(8), dp(22), 0);
            EditText e = new EditText(this); e.setHint("Text (optional)"); e.setHintTextColor(Skin.c(Glass.INK2)); e.setTextColor(Skin.c(Glass.INK)); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            CheckBox c = new CheckBox(this); c.setText("Include the account count"); c.setChecked(true);
            CheckBox d = new CheckBox(this); d.setText("Every day at this time"); d.setChecked(true);
            b.addView(e, new LinearLayout.LayoutParams(-1, -2)); b.addView(c); b.addView(d);
            String t = String.format(java.util.Locale.US, "%02d:%02d", h, m);
            new AlertDialog.Builder(this).setTitle("Alert at " + clock(t)).setView(b).setNegativeButton("Cancel", null).setPositiveButton("Save", (x, w) -> {
                JSONArray n = set.optJSONArray("timed") == null ? new JSONArray() : set.optJSONArray("timed");
                try { n.put(new JSONObject().put("time", t).put("text", e.getText().toString().trim()).put("count", c.isChecked()).put("daily", d.isChecked()).put("on", true).put("day", day(h, m))); } catch (Exception ignored) { }
                put("timed", n);
            }).show();
        }, k.get(Calendar.HOUR_OF_DAY), k.get(Calendar.MINUTE), false).show();
    }
    /** A one-time alert for a time already gone today is meant for tomorrow. */
    private static String day(int h, int m) { long now = System.currentTimeMillis(); String t = String.format(java.util.Locale.US, "%02d:%02d", h, m); return Ui.day(Ui.at("HH:mm", now).compareTo(t) > 0 ? now + 86400000L : now); }

    // ---------- all agents ----------


    static String ago(long last, long now) {
        long m = Math.max(1, (now - last) / 60000);
        String day = Ui.day(last), t = Ui.time(last);
        if (m < 60) return "Last seen " + t;
        if (day.equals(Ui.day(now))) return "Last seen today " + t;
        if (day.equals(Ui.day(now - 86400000L))) return "Last seen yesterday " + t;
        return "Last seen " + Ui.at("d MMM", last) + ", " + t;
    }
    static String span(int min) { return min < 60 ? min + " min" : min / 60 + "h " + (min % 60) + "m"; }

    private String tab = "all"; private JSONObject agents;
    /** v8.0: online / offline, the message button, and today's times always open. The dashboard says offline only after 2 minutes away. */
    private void showAgents(JSONObject j) {
        agents = j;
        if (j.optJSONObject("photos") != null) Fx.versions(this, j.optJSONObject("photos"));
        JSONArray a = j.optJSONArray("agents"); long now = j.optLong("now", System.currentTimeMillis());
        int n = a == null ? 0 : a.length(), on = 0;
        for (int i = 0; i < n; i++) if (a.optJSONObject(i).optBoolean("online")) on++;
        sub("Offline shows after 2 minutes away");
        list.removeAllViews();
        row(tabButton("all", "All " + n), tabButton("on", "Online " + on), tabButton("off", "Offline " + (n - on)));
        for (int i = 0; i < n; i++) {
            JSONObject o = a.optJSONObject(i);
            String name = o.optString("name"); boolean live = o.optBoolean("online"), off = o.optBoolean("off"); long last = o.optLong("last");
            if (tab.equals("on") && !live || tab.equals("off") && live) continue;
            LinearLayout c = card(); if (!live && !off) c.setBackground(Ui.tile(this, Glass.CARD, 0xFF6B2A44, 20));
            LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout f = Fx.avatar(this, name, name, 48);
            View d = new View(this); android.graphics.drawable.GradientDrawable g = Ui.round(live ? 0xFF3DDC84 : off ? 0xFF5E6C8A : 0xFFFF6B7F, dp(8)); g.setStroke(dp(2.5f), Skin.c(Glass.CARD)); d.setBackground(g);
            f.addView(d, new FrameLayout.LayoutParams(dp(15), dp(15), Gravity.END | Gravity.BOTTOM));
            r.addView(f);
            LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(dp(12), 0, dp(6), 0);
            TextView nm = Ui.text(this, name, 16, Glass.INK, true); nm.setSingleLine(true); nm.setEllipsize(android.text.TextUtils.TruncateAt.END); t.addView(nm);
            t.addView(Ui.text(this, off ? "ID off" : live ? "Online now" : last > 0 ? away(last, now) : o.optLong("login") > 0 ? "Last login " + Ui.at("d MMM, h:mm a", o.optLong("login")) : "Not logged in yet", 13, live ? 0xFF5BE3A8 : off ? Glass.INK2 : 0xFFFF9DBB, true));
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            if (!off) {
                TextView b = Ui.text(this, live ? "Praise" : "Notify", 14, live ? 0xFFFFE0A0 : 0xFFFFFFFF, true); b.setGravity(Gravity.CENTER); b.setBackground(live ? Ui.tile(this, 0xFF2F230D, 0xFF7A5C22, 15) : Ui.round(0xFFC73A60, dp(15)));
                b.setContentDescription((live ? "Praise " : "Notify ") + name); b.setOnClickListener(v -> Tell.open(this, name, live)); r.addView(b, new LinearLayout.LayoutParams(dp(96), dp(46)));
            }
            c.addView(r);
            JSONArray times = o.optJSONArray("times"); int k = times == null ? 0 : times.length();
            if (k == 0) { if (!off) { TextView x = Ui.text(this, "Not online today", 12, Glass.INK2, false); x.setPadding(0, dp(10), 0, 0); c.addView(x); } continue; }
            StringBuilder s = new StringBuilder();
            for (int q = 0; q < k; q++) { JSONArray x = times.optJSONArray(q); if (q > 0) s.append(",  "); s.append(Ui.time(x.optLong(0))).append(" to ").append(live && q == k - 1 ? "now" : Ui.time(x.optLong(1))); }
            LinearLayout w = new LinearLayout(this); w.setPadding(0, dp(11), 0, 0);
            w.addView(Ui.text(this, s.toString(), 12, 0xFFB5C1DB, false), new LinearLayout.LayoutParams(0, -2, 1));
            TextView sum = Ui.text(this, span(o.optInt("minutes")) + " today", 12, Glass.INK, true); sum.setPadding(dp(12), 0, 0, 0); w.addView(sum);
            w.setContentDescription("Times of " + name); c.addView(w);
        }
    }
    /** "Offline for 14 min" today, else the day and time. */
    static String away(long last, long now) { long m = Math.max(0, now - last) / 60000; return Ui.day(last).equals(Ui.day(now)) ? "Offline for " + span((int) m) : "Offline  ·  " + ago(last, now); }
    private TextView tabButton(String id, String s) {
        TextView t = chip(s, tab.equals(id)); t.setMinHeight(dp(48)); t.setPadding(dp(4), 0, dp(4), 0);
        t.setOnClickListener(v -> { tab = id; if (agents != null) showAgents(agents); }); return t;
    }
    private TextView chip(String s, boolean on) {
        TextView t = Ui.text(this, s, 14, Glass.INK, true); t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setMinHeight(dp(44)); t.setPadding(dp(16), 0, dp(16), 0);
        t.setBackground(Ui.tile(this, on ? 0xFF1B3575 : Glass.CARD, on ? 0xFF5B92FF : 0xFF26365F, 22)); t.setSelected(on); return t;
    }

    // ---------- Excel (v8.0) ----------

    private static final String[][] KINDS = { { "angel", "All Angel trades", "Only Angel in the file", "Angel trades" }, { "choice", "All Choice trades", "Only Choice in the file", "Choice trades" }, { "split", "Angel and Choice, separate", "1 file, 2 sheets, each with its own total", "Angel + Choice, 2 sheets" }, { "all", "Everything together", "1 sheet, all apps, line by line", "All trades" } };
    private static final String[] DAYS = { "Today", "Yesterday", "Last 7 days", "This month", "Choose dates" };
    private String kind = "angel", who = null, xFrom = "", xTo = "", counted = ""; private int day = 0;
    private String query() {
        long t = System.currentTimeMillis(); String now = Ui.day(t), a = now, b = now;
        if (day == 1) a = b = Ui.day(t - 86400000L); else if (day == 2) a = Ui.day(t - 6 * 86400000L); else if (day == 3) a = now.substring(0, 8) + "01"; else if (day == 4) { a = xFrom; b = xTo; }
        return "range=custom&from=" + a + "&to=" + b + "&key=trades:" + kind + (who.isEmpty() ? "" : "&member=" + Api.enc(who));
    }
    private void excelPage() {
        if (who == null) { who = getIntent().getStringExtra("member"); if (who == null) who = ""; }
        list.removeAllViews();
        head("1. Which trades?");
        for (String[] k : KINDS) {
            boolean on = k[0].equals(kind);
            LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.setMinimumHeight(dp(60)); r.setPadding(dp(14), dp(8), dp(14), dp(8)); r.setBackground(Ui.tile(this, on ? 0xFF1B3575 : Glass.CARD, on ? 0xFF5B92FF : 0xFF26365F, 16));
            View d = new View(this); android.graphics.drawable.GradientDrawable g = Ui.round(on ? 0xFFFFFFFF : 0, dp(11)); g.setStroke(dp(on ? 6 : 2), Skin.c(on ? Glass.SOFT : 0xFF6E7FA8)); d.setBackground(g); LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(22), dp(22)); dl.rightMargin = dp(12); r.addView(d, dl);
            LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.addView(Ui.text(this, k[1], 15, Glass.INK, true)); t.addView(Ui.text(this, k[2], 12, 0xFFB5C1DB, false)); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            r.setContentDescription(k[1]); r.setSelected(on); r.setOnClickListener(v -> { kind = k[0]; excelPage(); });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.bottomMargin = dp(8); list.addView(r, l);
        }
        head("2. Whose trades?");
        java.util.List<View> v = new java.util.ArrayList<>();
        java.util.List<String> names = new java.util.ArrayList<>(); names.add(""); java.util.List<String> in = getIntent().getStringArrayListExtra("names"); if (in != null) names.addAll(in);
        for (String n : names) { TextView c = chip(n.isEmpty() ? "Everyone" : n, n.equals(who)); c.setContentDescription(n.isEmpty() ? "Everyone" : "Only " + n); c.setOnClickListener(x -> { who = n; excelPage(); }); v.add(c); }
        wrap(v);
        head("3. Which day?");
        v.clear();
        for (int i = 0; i < DAYS.length; i++) { final int k = i; TextView c = chip(i == 4 && day == 4 ? Glass.span(xFrom, xTo) : DAYS[i], day == i); c.setContentDescription(DAYS[i]); c.setOnClickListener(x -> { if (k == 4) Glass.pickRange(this, xFrom, xTo, (f, t) -> { xFrom = f; xTo = t; day = 4; excelPage(); }); else { day = k; excelPage(); } }); v.add(c); }
        wrap(v);
        String[] kd = KINDS[0]; for (String[] k : KINDS) if (k[0].equals(kind)) kd = k;
        String title = (day == 4 ? Glass.span(xFrom, xTo) : DAYS[day]) + ", " + (who.isEmpty() ? "Everyone" : who) + ", " + kd[3];
        View gap = new View(this); list.addView(gap, new LinearLayout.LayoutParams(-1, dp(14)));
        LinearLayout c = card();
        c.addView(Ui.text(this, "Your file", 12, 0xFFB5C1DB, false)); c.addView(Ui.text(this, title, 17, Glass.INK, true));
        TextView n = Ui.text(this, "Counting…", 13, 0xFF5BE3A8, true); n.setPadding(0, dp(4), 0, dp(13)); c.addView(n);
        final String q = query();
        TextView go = Ui.text(this, "Download Excel", 16, 0xFFFFFFFF, true); go.setGravity(Gravity.CENTER); go.setBackground(Ui.round(0xFF1F8A55, dp(17))); go.setOnClickListener(x -> Glass.download(this, q + "&title=" + Api.enc(title), title)); c.addView(go, new LinearLayout.LayoutParams(-1, dp(54)));
        counted = q;
        Api.get(this, "/api/admin/report-link?" + q + "&count=1", new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (isFinishing() || !q.equals(counted)) return; int all = j.optInt("n"); n.setText(kind.equals("split") ? "Angel " + num(j.optInt("angel")) + "  +  Choice " + num(j.optInt("choice")) + "  =  " + num(all) + " trades" : num(all) + (all == 1 ? " trade" : " trades")); }
            public void fail(Exception e) { if (isFinishing() || !q.equals(counted)) return; n.setText("Count not loaded. The file still works."); n.setTextColor(Skin.c(Glass.INK2)); }
        });
    }
    /** Buttons side by side, as many in a line as fit. */
    private void wrap(java.util.List<View> v) {
        int max = getResources().getDisplayMetrics().widthPixels - dp(32), used = 0; LinearLayout r = null;
        for (View x : v) {
            x.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED); int w = Math.min(max, x.getMeasuredWidth());
            if (r == null || used + w > max) { r = new LinearLayout(this); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.bottomMargin = dp(8); list.addView(r, l); used = 0; }
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(w, dp(44)); l.rightMargin = dp(8); r.addView(x, l); used += w + dp(8);
        }
    }

    // ---------- wallet ----------

    private static String rs(int n) { return (n < 0 ? "−₹" : "₹") + num(Math.abs(n)); }
    private View fact(String label, String v, int color) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        c.addView(Ui.text(this, label, 12, Glass.INK2, false)); TextView t = Ui.text(this, v, 17, color, true); t.setSingleLine(true); c.addView(t);
        return c;
    }
    private JSONObject body(Object... kv) { JSONObject o = new JSONObject(); try { for (int i = 0; i + 1 < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]); } catch (Exception ignored) { } return o; }
    private EditText number(LinearLayout box, String hint, String now) {
        EditText e = new EditText(this); e.setInputType(InputType.TYPE_CLASS_NUMBER); e.setHint(hint); e.setHintTextColor(Skin.c(Glass.INK2)); e.setTextColor(Skin.c(Glass.INK)); e.setText(now); e.setContentDescription(hint);
        box.addView(e, new LinearLayout.LayoutParams(-1, -2)); return e;
    }
    private LinearLayout box() { LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(dp(22), dp(8), dp(22), 0); return b; }
    private static int value(EditText e) { try { return Integer.parseInt(e.getText().toString().trim()); } catch (Exception x) { return 0; } }

    private void showWallets(JSONObject j) {
        list.removeAllViews();
        JSONArray a = j.optJSONArray("agents"), apps = j.optJSONArray("apps");
        int left = 0, spent = 0, given = 0, pays = 0;
        for (int i = 0; a != null && i < a.length(); i++) { JSONObject o = a.optJSONObject(i), p = o.optJSONObject("p"); left += o.optInt("balance"); if (p != null) { spent += p.optInt("spent"); given += p.optInt("given"); pays += p.optInt("n"); } }
        sub("Balance now " + rs(left));
        periods();
        total("Spent, " + when(), rs(spent), "Given " + rs(given), num(pays) + (pays == 1 ? " payment" : " payments"), () -> Glass.download(this, dates() + "&kind=wallet", "Agent wallet, " + when()));
        LinearLayout rc = card();
        LinearLayout rh = new LinearLayout(this); rh.setGravity(Gravity.CENTER_VERTICAL);
        rh.addView(Ui.text(this, "Amount per payment", 15, Glass.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView ed = Ui.text(this, "Edit", 14, Glass.SOFT, true); ed.setPadding(dp(14), dp(7), dp(14), dp(6)); ed.setBackground(Ui.tile(this, 0xFF13203F, 0xFF27407A, 12)); ed.setContentDescription("Edit rates"); ed.setOnClickListener(v -> editRates(apps)); rh.addView(ed);
        rc.addView(rh);
        LinearLayout chips = null;
        for (int i = 0; apps != null && i < apps.length(); i++) {
            JSONObject o = apps.optJSONObject(i);
            if (i % 3 == 0) { chips = new LinearLayout(this); LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2); cl.topMargin = dp(11); rc.addView(chips, cl); }
            chips.addView(fact(o.optString("name"), o.optInt("rs") > 0 ? rs(o.optInt("rs")) : "not fixed", o.optInt("rs") > 0 ? Glass.INK : Glass.INK2), new LinearLayout.LayoutParams(0, -2, 1));
        }
        final int limit = j.optInt("limit", 500);
        LinearLayout lr = new LinearLayout(this); lr.setGravity(Gravity.CENTER_VERTICAL); lr.setPadding(0, dp(13), 0, 0);
        LinearLayout lt = new LinearLayout(this); lt.setOrientation(LinearLayout.VERTICAL); lt.addView(Ui.text(this, "Alarm at " + rs(-limit), 15, Glass.INK, true)); lt.addView(Ui.text(this, "Your phone rings. The agent can still pay", 12, Glass.INK2, false)); lr.addView(lt, new LinearLayout.LayoutParams(0, -2, 1));
        TextView le = Ui.text(this, "Edit", 14, Glass.SOFT, true); le.setPadding(dp(14), dp(7), dp(14), dp(6)); le.setBackground(Ui.tile(this, 0xFF13203F, 0xFF27407A, 12)); le.setContentDescription("Edit alarm limit"); lr.addView(le); rc.addView(lr);
        le.setOnClickListener(v -> { LinearLayout b = box(); b.addView(Ui.text(this, "Ring when a wallet is this much below zero", 14, Glass.INK2, false)); EditText e = number(b, "Alarm limit ₹", String.valueOf(limit));
            new AlertDialog.Builder(this).setTitle("Minus alarm").setView(b).setNegativeButton("Cancel", null).setPositiveButton("Save", (d, w) -> Api.post(this, "/api/admin/wallet?" + dates(), body("limit", value(e)), answer(x -> { toast("Alarm saved ✓"); showWallets(x); }))).show(); });
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i); String name = o.optString("name"); boolean on = o.optBoolean("active"); int bal = o.optInt("balance");
            LinearLayout c = card();
            LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(Fx.avatar(this, name, name, 42));
            LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(dp(11), 0, dp(6), 0);
            TextView nm = Ui.text(this, name, 16, Glass.INK, true); nm.setSingleLine(true); nm.setEllipsize(android.text.TextUtils.TruncateAt.END); t.addView(nm);
            t.addView(Ui.text(this, !on ? "No money given, no payment yet" : bal < 0 ? "Below zero. Add money" : o.optBoolean("off") ? "ID off" : "Wallet balance now", 12, bal < 0 ? 0xFFFF9DBB : Glass.INK2, false));
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            if (on) r.addView(Ui.text(this, rs(bal), 25, bal < 20 ? 0xFFFF9DBB : 0xFF5BE3A8, true));
            c.addView(r);
            if (on) {
                LinearLayout f = new LinearLayout(this); LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2); fl.topMargin = dp(12);
                JSONObject p = o.optJSONObject("p"); if (p == null) p = new JSONObject();
                f.addView(fact("Given", rs(p.optInt("given")), Glass.INK), new LinearLayout.LayoutParams(0, -2, 1));
                f.addView(fact("Spent", rs(p.optInt("spent")), Glass.INK), new LinearLayout.LayoutParams(0, -2, 1));
                f.addView(fact("Payments", num(p.optInt("n")), Glass.INK), new LinearLayout.LayoutParams(0, -2, 1));
                c.addView(f, fl);
            }
            LinearLayout b = new LinearLayout(this); LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2); bl.topMargin = dp(13);
            TextView add = button(on ? "+ Add" : "+ Add money", Glass.ACCENT, v -> money(name, bal)); add.setContentDescription("Add money " + name); b.addView(add, new LinearLayout.LayoutParams(0, -2, 1.3f));
            if (on) {
                LinearLayout.LayoutParams g = new LinearLayout.LayoutParams(0, -2, 1); g.leftMargin = dp(8);
                TextView hs = button("Report", 0, v -> one("walletof", name)); hs.setContentDescription("Report " + name); b.addView(hs, g);
                LinearLayout.LayoutParams g2 = new LinearLayout.LayoutParams(0, -2, 1); g2.leftMargin = dp(8);
                TextView st = button("Set", 0, v -> set(name, bal)); st.setContentDescription("Set balance " + name); b.addView(st, g2);
            }
            c.addView(b, bl);
        }
        TextView tip = Ui.text(this, "This is only a record. You send the real money as before. Every payment is counted, also when the wallet is empty: it goes below zero, and money you add later fills that first. It is never taken from the agent's earnings.", 12, Glass.INK2, false); tip.setPadding(dp(4), dp(4), dp(4), 0); list.addView(tip);
    }
    /** v7.0: the new balance itself, no plus or minus. */
    private void set(String name, int bal) {
        LinearLayout b = box(); b.addView(Ui.text(this, "Now: " + rs(bal) + ". What should it be?", 14, Glass.INK2, false)); EditText e = number(b, "New balance ₹", "");
        new AlertDialog.Builder(this).setTitle(name + "'s balance").setView(b).setNegativeButton("Cancel", null)
            .setNeutralButton("Make it ₹0", (d, w) -> new AlertDialog.Builder(this).setTitle("Make " + name + "'s wallet ₹0?").setMessage("Now: " + rs(bal)).setNegativeButton("No", null).setPositiveButton("Yes", (d2, w2) -> setTo(name, 0)).show())
            .setPositiveButton("Save", (d, w) -> { if (e.getText().toString().trim().isEmpty()) { toast("Enter the new balance"); return; } setTo(name, value(e)); }).show();
    }
    private void setTo(String name, int n) { Api.post(this, "/api/admin/wallet?" + dates(), body("name", name, "set", n), answer(x -> { toast(name + "'s wallet is " + rs(n) + " ✓"); showWallets(x); })); }
    private void money(String name, int bal) {
        LinearLayout b = box(); b.addView(Ui.text(this, "Now: " + rs(bal), 14, bal < 0 ? 0xFFFF9DBB : Glass.INK2, true)); EditText e = number(b, "₹ amount", "");
        TextView after = Ui.text(this, bal < 0 ? rs(-bal) + " of it fills the minus" : "", 14, 0xFF5BE3A8, true); after.setPadding(0, dp(8), 0, 0); b.addView(after);
        e.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) { } public void onTextChanged(CharSequence s, int x, int y, int z) { }
            public void afterTextChanged(android.text.Editable s) { int n = value(e); after.setText(n < 1 ? "" : rs(bal) + "  +  " + rs(n) + "  =  " + rs(bal + n) + " new balance"); }
        });
        new AlertDialog.Builder(this).setTitle("Add money for " + name).setView(b).setNegativeButton("Cancel", null).setPositiveButton("Save", (d, w) -> {
            int n = value(e); if (n < 1) { toast("Enter the amount"); return; }
            Api.post(this, "/api/admin/wallet?" + dates(), body("name", name, "amount", n, "kind", "add"), answer(x -> { toast("Wallet update ✓"); showWallets(x); }));
        }).show();
    }
    private void editRates(JSONArray apps) {
        LinearLayout b = box(); java.util.List<EditText> f = new java.util.ArrayList<>();
        for (int i = 0; i < apps.length(); i++) { JSONObject o = apps.optJSONObject(i); TextView l = Ui.text(this, o.optString("name"), 13, Glass.INK2, true); l.setPadding(0, dp(8), 0, 0); b.addView(l); EditText e = number(b, "Empty = agent enters it", o.optInt("rs") > 0 ? String.valueOf(o.optInt("rs")) : ""); e.setContentDescription("Rate " + o.optString("name")); f.add(e); }
        ScrollView sv = new ScrollView(this); sv.addView(b);
        new AlertDialog.Builder(this).setTitle("Amount per payment (₹)").setView(sv).setNegativeButton("Cancel", null).setPositiveButton("Save", (d, w) -> {
            JSONObject r = new JSONObject(); try { for (int i = 0; i < f.size(); i++) r.put(apps.optJSONObject(i).optString("key"), value(f.get(i))); } catch (Exception ignored) { }
            Api.post(this, "/api/admin/wallet?" + dates(), body("rates", r), answer(x -> { toast("Rates save ✓"); showWallets(x); }));
        }).show();
    }
    private void moves(LinearLayout to, JSONArray m) {
        for (int i = 0; m != null && i < m.length(); i++) {
            JSONObject o = m.optJSONObject(i); int n = o.optInt("amount"); boolean pay = o.optString("kind").equals("pay");
            LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, dp(9), 0, dp(9));
            LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL);
            TextView a = Ui.text(this, pay ? (o.optString("user").isEmpty() ? "#" + o.optString("chatId") : o.optString("user")) + "  ·  " + Ui.appName(o.optString("app")) : o.optString("kind").equals("fix") ? "Balance corrected" : "Added by admin", 14, Glass.INK, true); a.setSingleLine(true); a.setEllipsize(android.text.TextUtils.TruncateAt.END); t.addView(a);
            t.addView(Ui.text(this, Ui.at("d MMM, h:mm a", o.optLong("t")), 12, Glass.INK2, false));
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(Ui.text(this, (n > 0 ? "+" : "") + rs(n), 17, n > 0 ? 0xFF5BE3A8 : 0xFFFF9DBB, true));
            to.addView(r);
            if (i < m.length() - 1) { View l = new View(this); l.setBackgroundColor(Skin.c(Glass.LINE)); to.addView(l, new LinearLayout.LayoutParams(-1, dp(1))); }
        }
        if (m == null || m.length() == 0) to.addView(Ui.text(this, "Nothing yet.", 14, Glass.INK2, false));
    }

    // ---------- v8.1: any day, month or dates; one agent's report; the salary slip ----------

    /** v8.5: the months the agents are paid for, from the server: December may end on 5 January. */
    private JSONObject pm;
    private JSONObject payOf(int back) { return pm == null ? null : pm.optJSONObject(back == 0 ? "cur" : "prev"); }
    /** "December", or "December (till 5 Jan)" when it does not end with the calendar. */
    private static String monthTill(JSONObject m) { String k = m.optString("month"), to = m.optString("to"), n = MONTHS[Integer.parseInt(k.substring(5, 7)) - 1]; Calendar c = Calendar.getInstance(); c.set(Integer.parseInt(k.substring(0, 4)), Integer.parseInt(k.substring(5, 7)) - 1, 1); return to.equals(String.format(java.util.Locale.US, "%s-%02d", k, c.getActualMaximum(Calendar.DAY_OF_MONTH))) ? n : n + " (till " + Glass.span(to, to) + ")"; }
    private int pday = 0; // 0 today, 1 yesterday, 2 the day before, 3 this month, 4 last month, 5 own dates
    private String[] fromTo() {
        long t = System.currentTimeMillis(), d = 86400000L; String now = Ui.day(t);
        if (pday == 1 || pday == 2) { String x = Ui.day(t - pday * d); return new String[]{ x, x }; }
        if (pday == 3) return new String[]{ now.substring(0, 8) + "01", now };
        if (pday == 4) { String x = Ui.day(t - Integer.parseInt(now.substring(8)) * d); return new String[]{ x.substring(0, 8) + "01", x }; }
        return pday == 5 ? new String[]{ xFrom, xTo } : new String[]{ now, now };
    }
    private String dates() { if (pday == 3 || pday == 4) return "range=pay&from=" + (pday - 3); String[] f = fromTo(); return "range=custom&from=" + f[0] + "&to=" + f[1]; }
    private String when() { if ((pday == 3 || pday == 4) && payOf(pday - 3) != null) return month(payOf(pday - 3).optString("month")); String[] f = fromTo(); return pday == 3 || pday == 4 ? month(f[0]) : Glass.span(f[0], f[1]); }
    private static final String[] MONTHS = { "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December" };
    private static String month(String d) { return MONTHS[Integer.parseInt(d.substring(5, 7)) - 1] + " " + d.substring(0, 4); }
    private void periods() {
        String before = Glass.span(Ui.day(System.currentTimeMillis() - 2 * 86400000L), Ui.day(System.currentTimeMillis() - 2 * 86400000L));
        String[] n = { "Today", "Yesterday", before, payOf(0) == null ? "This month" : monthTill(payOf(0)), payOf(1) == null ? "Last month" : monthTill(payOf(1)), pday == 5 ? Glass.span(xFrom, xTo) : "Custom date" }; java.util.List<View> v = new java.util.ArrayList<>();
        for (int i = 0; i < n.length; i++) { final int k = i; TextView c = chip(n[i], pday == i); c.setContentDescription("Show " + (i == 2 ? "day before" : i == 3 ? "This month" : i == 4 ? "Last month" : i == 5 ? "Custom date" : n[i])); c.setOnClickListener(x -> { if (k == 5) Glass.pickRange(this, xFrom, xTo, (f, t) -> { xFrom = f; xTo = t; pday = 5; reload(); }); else { pday = k; reload(); } }); v.add(c); }
        wrap(v);
    }
    /** The coloured card with the sum of these dates and the Excel button. */
    private LinearLayout total(String label, String sum, String a, String b, Runnable excel) {
        LinearLayout c = card(); c.setBackground(Ui.vgrad(this, 0xFF14939B, 0xFF0B565B, 0, 20));
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.addView(Ui.text(this, label, 13, 0xFFD9F5F6, false)); l.addView(Ui.text(this, sum, 30, 0xFFFFFFFF, true)); r.addView(l, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout e = new LinearLayout(this); e.setOrientation(LinearLayout.VERTICAL); for (String s : new String[]{ a, b }) { TextView t = Ui.text(this, s, 13, 0xFFD9F5F6, false); t.setGravity(Gravity.END); e.addView(t, new LinearLayout.LayoutParams(-1, -2)); } r.addView(e); c.addView(r);
        TextView x = Ui.text(this, "Download Excel", 15, 0xFFFFFFFF, true); x.setGravity(Gravity.CENTER); x.setBackground(Ui.round(0xFF1F8A55, dp(15))); x.setOnClickListener(v -> excel.run()); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(48)); p.topMargin = dp(10); c.addView(x, p);
        return c;
    }
    private void one(String m, String name) { Intent i = new Intent(this, MoreActivity.class).putExtra("mode", m).putExtra("name", name).putExtra("pday", pday); if (pday == 5) i.putExtra("from", xFrom).putExtra("to", xTo); startActivity(i); Fx.in(this); }
    /** A line of a table: the first column to the left, the others to the right. */
    private void cells(LinearLayout to, int color, boolean bold, String... v) {
        LinearLayout r = new LinearLayout(this); r.setPadding(0, dp(7), 0, dp(7));
        for (int i = 0; i < v.length; i++) { TextView t = Ui.text(this, v[i], 14, color, bold); t.setSingleLine(true); if (i > 0) t.setGravity(Gravity.END); r.addView(t, new LinearLayout.LayoutParams(0, -2, i == 0 ? 1.1f : 1)); }
        to.addView(r);
    }
    private void showWalletOf(JSONObject j) {
        list.removeAllViews(); String name = j.optString("name"); JSONObject p = j.optJSONObject("p"); if (p == null) p = new JSONObject(); JSONArray days = j.optJSONArray("days"), apps = j.optJSONArray("apps");
        sub("Wallet balance now " + rs(j.optInt("balance"))); periods();
        total("Spent, " + when(), rs(p.optInt("spent")), "Given " + rs(p.optInt("given")), num(p.optInt("n")) + (p.optInt("n") == 1 ? " payment" : " payments"), () -> Glass.download(this, dates() + "&kind=wallet&member=" + Api.enc(name), name + " wallet, " + when()));
        LinearLayout c = card(); cells(c, Glass.INK2, false, "Date", "Given", "Payments", "Spent");
        for (int i = 0; days != null && i < days.length(); i++) { JSONObject d = days.optJSONObject(i); cells(c, Glass.INK, false, Glass.span(d.optString("day"), d.optString("day")), rs(d.optInt("given")), num(d.optInt("n")), rs(d.optInt("spent"))); }
        cells(c, 0xFF5BE3A8, true, "Total", rs(p.optInt("given")), num(p.optInt("n")), rs(p.optInt("spent")));
        if (apps != null && apps.length() > 0) { head("By app"); c = card(); for (int i = 0; i < apps.length(); i++) { JSONObject d = apps.optJSONObject(i); cells(c, Glass.INK, false, Ui.appName(d.optString("app")), num(d.optInt("n")) + (d.optInt("n") == 1 ? " payment" : " payments"), rs(d.optInt("rs"))); } }
        head("Every payment"); moves(card(), j.optJSONArray("moves"));
    }
    /** 94 trades × ₹25 = ₹2,350, one line per amount. */
    private void made(LinearLayout to, JSONObject p, int left, int right, float size) {
        JSONArray a = p.optJSONArray("parts");
        for (int i = 0; a != null && i < a.length(); i++) { JSONObject o = a.optJSONObject(i); int n = o.optInt("n"), rs = o.optInt("rs"); pair(to, num(n) + (o.optBoolean("shared") ? " shared × ₹" : Math.abs(n) == 1 ? " trade × ₹" : " trades × ₹") + num(rs), "= " + rs(n * rs), left, right, size); }
        if (a == null || a.length() == 0) pair(to, "No trades", "₹0", left, right, size);
        if (p.optInt("cut") != 0) pair(to, "Cut (fine)", rs(-p.optInt("cut")), left, 0xFFE0567F, size);
    }
    private void pair(LinearLayout to, String a, String b, int left, int right, float size) { LinearLayout r = new LinearLayout(this); r.setPadding(0, dp(3), 0, dp(3)); r.addView(Ui.text(this, a, size, left, false), new LinearLayout.LayoutParams(0, -2, 1)); r.addView(Ui.text(this, b, size, right, true)); to.addView(r); }
    private LinearLayout inner(LinearLayout to) { LinearLayout f = new LinearLayout(this); f.setOrientation(LinearLayout.VERTICAL); f.setPadding(dp(12), dp(7), dp(12), dp(7)); f.setBackground(Ui.round(0xFF16213F, dp(13))); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = dp(10); to.addView(f, l); return f; }
    private void showEarnOf(JSONObject j) {
        list.removeAllViews(); String name = j.optString("name"); final JSONObject p = j.optJSONObject("p") == null ? new JSONObject() : j.optJSONObject("p"); JSONArray days = j.optJSONArray("days"); final int net = p.optInt("made") - p.optInt("cut"), adv = j.optInt("advance"), sal = j.optInt("salary"); try { p.put("advance", adv).put("salary", sal); } catch (Exception ignored) { }
        sub("Earnings"); periods();
        total("Total earning, " + when(), rs(net), num(p.optInt("trades")) + (p.optInt("trades") == 1 ? " trade" : " trades"), "Cut " + rs(p.optInt("cut")), () -> Glass.download(this, dates() + "&kind=earnings&member=" + Api.enc(name), name + " earnings, " + when()));
        final LinearLayout bk = card(); bk.addView(Ui.text(this, "Bank and UPI", 15, Glass.INK, true)); final TextView wait = Ui.text(this, "Loading…", 13, Glass.INK2, false); bk.addView(wait);
        Api.get(this, "/api/bank?name=" + Api.enc(name), new Api.Done<JSONObject>() {
            public void ok(JSONObject o) { if (isFinishing()) return; bk.removeView(wait); bankLines(bk, o.optJSONObject("bank"), true); }
            public void fail(Exception e) { wait.setText("Could not load. Press refresh."); }
        });
        TextView sl = button("Salary slip (photo)", Glass.ACCENT, v -> slip(name, p)); LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2); ll.bottomMargin = dp(12); list.addView(sl, ll);
        LinearLayout c = card(); c.addView(Ui.text(this, "How it is made", 15, Glass.INK, true)); LinearLayout f = inner(c); made(f, p, Glass.INK, Glass.INK, 14); pair(f, "Total earning", rs(net), Glass.INK, 0xFF5BE3A8, 15); pair(f, "Total advance", adv > 0 ? rs(-adv) : "₹0", Glass.INK, ADVANCE, 15); if (sal > 0) pair(f, "Salary paid", rs(-sal), Glass.INK, 0xFF8DB4FF, 15); pair(f, sal > 0 && net - adv - sal <= 0 ? "All paid ✓" : "Left to pay", rs(net - adv - sal), 0xFF5BE3A8, 0xFF5BE3A8, 17);
        TextView ps = button("Pay salary or advance", Glass.ACCENT, v -> go("payof", name)); LinearLayout.LayoutParams psl = new LinearLayout.LayoutParams(-1, -2); psl.topMargin = dp(12); c.addView(ps, psl);
        java.util.TreeMap<String, int[]> by = new java.util.TreeMap<>(java.util.Collections.reverseOrder()); JSONArray given = j.optJSONArray("sent"), all = new JSONArray();
        for (int i = 0; days != null && i < days.length(); i++) { JSONObject d = days.optJSONObject(i); by.put(d.optString("day"), new int[]{ d.optInt("trades"), d.optInt("made") - d.optInt("cut"), 0 }); }
        for (int i = 0; given != null && i < given.length(); i++) { String d = Ui.day(given.optJSONObject(i).optLong("t")); if (!by.containsKey(d)) by.put(d, new int[3]); by.get(d)[2] += given.optJSONObject(i).optInt("amount"); }
        for (java.util.Map.Entry<String, int[]> d : by.entrySet()) all.put(body("day", d.getKey(), "trades", d.getValue()[0], "earned", d.getValue()[1], "advance", d.getValue()[2]));
        head("Date by date"); dayTable(card(), all, p.optInt("trades"), net, adv, 400);
        head("Every trade"); earned(card(), j.optJSONArray("moves"));
        TextView tip = Ui.text(this, "Shared: one agent sent the payment, another one did the trade. Both get their part. The wallet is separate and is never taken from this.", 12, Glass.INK2, false); tip.setPadding(dp(4), dp(4), dp(4), 0); list.addView(tip);
    }
    /** The slip as a picture: light, so it is easy to read in WhatsApp. */
    Bitmap slipPhoto(String name, JSONObject p) { Skin.plain = true; try { return slipDrawn(name, p); } finally { Skin.plain = false; } }
    private Bitmap slipDrawn(String name, JSONObject p) {
        int ink = 0xFF14203A, soft = 0xFF5A6785; LinearLayout s = new LinearLayout(this); s.setOrientation(LinearLayout.VERTICAL); s.setBackgroundColor(Skin.c(0xFFFFFFFF));
        LinearLayout h = new LinearLayout(this); h.setOrientation(LinearLayout.VERTICAL); h.setPadding(dp(22), dp(18), dp(22), dp(16)); h.setBackgroundColor(Skin.c(0xFF1F55E0)); h.addView(Ui.text(this, BuildConfig.APP_TITLE, 20, 0xFFFFFFFF, true)); h.addView(Ui.text(this, "Salary slip, " + when(), 14, 0xFFDCE7FF, false)); s.addView(h);
        LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(dp(22), dp(16), dp(22), dp(20)); s.addView(b);
        b.addView(Ui.text(this, name, 22, ink, true)); TextView t = Ui.text(this, num(p.optInt("trades")) + (p.optInt("trades") == 1 ? " trade" : " trades"), 13, soft, false); t.setPadding(0, 0, 0, dp(10)); b.addView(t);
        made(b, p, ink, ink, 15); if (p.optInt("cut") == 0) pair(b, "Cut (fine)", "₹0", ink, ink, 15);
        View line = new View(this); line.setBackgroundColor(Skin.c(0xFFD5DCEB)); LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, dp(1)); ll.topMargin = ll.bottomMargin = dp(9); b.addView(line, ll);
        pair(b, "Total earning", rs(p.optInt("made") - p.optInt("cut")), ink, ink, 15); pair(b, "Advance payment", p.optInt("advance") > 0 ? rs(-p.optInt("advance")) : "₹0", ink, 0xFFB45309, 15);
        pair(b, "To pay", rs(p.optInt("made") - p.optInt("cut") - p.optInt("advance")), ink, 0xFF14804A, 21);
        TextView d = Ui.text(this, "Made on " + Ui.at("d MMM yyyy, h:mm a", System.currentTimeMillis()), 11, soft, false); d.setPadding(0, dp(8), 0, 0); b.addView(d);
        int w = dp(340); s.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED); s.layout(0, 0, w, s.getMeasuredHeight());
        Bitmap m = Bitmap.createBitmap(w, s.getMeasuredHeight(), Bitmap.Config.ARGB_8888); s.draw(new android.graphics.Canvas(m)); return m;
    }
    private void slip(String name, JSONObject p) {
        final Bitmap m = slipPhoto(name, p); android.widget.ImageView v = new android.widget.ImageView(this); v.setImageBitmap(m); v.setAdjustViewBounds(true); v.setPadding(dp(14), dp(10), dp(14), 0); v.setContentDescription("Salary slip of " + name);
        ScrollView sv = new ScrollView(this); sv.addView(v);
        new AlertDialog.Builder(this).setView(sv).setNegativeButton("Close", null).setPositiveButton("Share", (d, w) -> {
            Intent i = new Intent(Intent.ACTION_SEND); boolean photo = false;
            if (android.os.Build.VERSION.SDK_INT >= 29) try {
                ContentValues c = new ContentValues(); c.put(MediaStore.Images.Media.DISPLAY_NAME, "salary_" + name.replaceAll("[^A-Za-z0-9]+", "_") + "_" + System.currentTimeMillis() + ".png"); c.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                Uri u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c);
                try (java.io.OutputStream o = getContentResolver().openOutputStream(u)) { photo = m.compress(Bitmap.CompressFormat.PNG, 100, o); }
                i.setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); i.setClipData(android.content.ClipData.newRawUri("", u));
            } catch (Exception e) { photo = false; }
            if (!photo) i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, name + ", " + when() + "\n" + num(p.optInt("trades")) + " trades\nTotal " + rs(p.optInt("made") - p.optInt("cut")) + (p.optInt("advance") > 0 ? "\nAdvance given " + rs(p.optInt("advance")) + "\nLeft to pay " + rs(p.optInt("made") - p.optInt("cut") - p.optInt("advance")) : ""));
            try { startActivity(Intent.createChooser(i, "Send the salary slip")); } catch (Exception e) { toast("Could not open the share screen"); }
        }).show();
    }
    private void showMine(JSONObject j) {
        list.removeAllViews();
        LinearLayout c = card(); int bal = j.optInt("balance");
        c.setBackground(Ui.vgrad(this, 0xFF14939B, 0xFF0B565B, 0, 22));
        c.addView(Ui.text(this, "Wallet balance", 14, 0xFFD9F5F6, false)); c.addView(Ui.text(this, rs(bal), 44, 0xFFFFFFFF, true));
        LinearLayout f = new LinearLayout(this);
        f.addView(fact("Received today", rs(j.optInt("givenToday")), 0xFFFFFFFF), new LinearLayout.LayoutParams(0, -2, 1)); f.addView(fact("Spent today", rs(j.optInt("spentToday")), 0xFFFFFFFF), new LinearLayout.LayoutParams(0, -2, 1));
        c.addView(f);
        head("History"); moves(card(), j.optJSONArray("moves"));
    }

    // ---------- duty ----------

    private String dutyDay = "";
    /** Is the agent's phone able to ring? From what his app reported. */
    static String ready(String phone) {
        if (phone.isEmpty()) return "This agent must install and open the new app";
        String s = "";
        if (phone.contains("n=0")) s += ", notification"; if (phone.contains("e=0")) s += ", alarm"; if (phone.contains("b=0")) s += ", battery"; if (phone.contains("f=0")) s += ", alarm screen";
        return s.isEmpty() ? "" : "Not allowed on the phone yet: " + s.substring(2);
    }
    private void showDuty(JSONObject j) {
        list.removeAllViews();
        String day = j.optString("day"), today = j.optString("today"); dutyDay = day;
        String next = Ui.day(System.currentTimeMillis() + 86400000L); boolean isToday = day.equals(today), past = day.compareTo(today) < 0;
        JSONArray a = j.optJSONArray("agents"); int n = 0; for (int i = 0; a != null && i < a.length(); i++) if (a.optJSONObject(i).optBoolean("duty")) n++;
        String f = clock(j.optString("from")), t = clock(j.optString("to"));
        sub(n + (n == 1 ? " agent" : " agents") + " on duty  ·  " + (isToday ? "Today" : day.equals(next) ? "Tomorrow" : Glass.span(day, day)));
        row(button("Today", isToday ? Glass.ACCENT : 0, v -> { dutyDay = today; reload(); }), button("Tomorrow", day.equals(next) ? Glass.ACCENT : 0, v -> { dutyDay = next; reload(); }),
            button(isToday || day.equals(next) ? "Date ▾" : Glass.span(day, day), isToday || day.equals(next) ? 0 : Glass.ACCENT, v -> { DatePickerDialog p = new DatePickerDialog(this, (q, y, m, d) -> { dutyDay = String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m + 1, d); reload(); }, Integer.parseInt(day.substring(0, 4)), Integer.parseInt(day.substring(5, 7)) - 1, Integer.parseInt(day.substring(8, 10))); p.show(); }));
        LinearLayout tc = card(); tc.setOrientation(LinearLayout.HORIZONTAL); tc.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tx = new LinearLayout(this); tx.setOrientation(LinearLayout.VERTICAL); tx.addView(Ui.text(this, f + " – " + t, 18, Glass.INK, true)); tx.addView(Ui.text(this, "Duty time for all days", 12, Glass.INK2, false)); tc.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
        TextView ed = Ui.text(this, "Edit", 14, Glass.SOFT, true); ed.setPadding(dp(14), dp(7), dp(14), dp(6)); ed.setBackground(Ui.tile(this, 0xFF13203F, 0xFF27407A, 12)); ed.setContentDescription("Edit time"); ed.setOnClickListener(v -> time("Start time", j.optString("from"), x -> time("End time", j.optString("to"), y -> Api.post(this, "/api/admin/duty", body("day", day, "from", x, "to", y), answer(this::showDuty))))); tc.addView(ed);
        JSONObject sw = j.optJSONObject("switches");
        if (isToday && sw != null) {
            LinearLayout sc = card();
            sc.addView(rule(sw, "alarm", "5 minute alarm", "The agent's phone rings when he is away for over 5 minutes"));
            sc.addView(rule(sw, "fine", "Warning and fine", "For going offline without permission"));
            sc.addView(rule(sw, "chats", "Move waiting chats", "After 7 minutes offline they go to an agent who is online"));
        }
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i); String name = o.optString("name"); boolean duty = o.optBoolean("duty");
            LinearLayout c = card(); LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(Fx.avatar(this, name, name, 42));
            LinearLayout x = new LinearLayout(this); x.setOrientation(LinearLayout.VERTICAL); x.setPadding(dp(11), 0, dp(6), 0);
            TextView nm = Ui.text(this, name, 16, Glass.INK, true); nm.setSingleLine(true); nm.setEllipsize(android.text.TextUtils.TruncateAt.END); x.addView(nm);
            x.addView(Ui.text(this, duty ? "Duty  ·  " + f + " – " + t : isToday ? "Day off" : "No duty", 13, duty ? 0xFF5BE3A8 : Glass.INK2, false));
            r.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
            Switch s = new Switch(this); s.setChecked(duty); s.setEnabled(!past); s.setContentDescription("Duty " + name);
            s.setOnCheckedChangeListener((v, on) -> Api.post(this, "/api/admin/duty", body("day", day, "name", name, "on", on), answer(this::showDuty)));
            r.addView(s); c.addView(r);
            String no = duty ? ready(o.optString("phone")) : "";
            if (!no.isEmpty()) { TextView w = Ui.text(this, "⚠ " + no, 12, 0xFFFFD58A, false); w.setPadding(0, dp(9), 0, 0); c.addView(w); }
        }
        TextView tip = Ui.text(this, "Switch on = on duty that day. At " + f + " the agent's phone rings until 3 easy sums are solved. It rings again if the app is closed or the internet is off for over 5 minutes, while the 5 minute alarm is on.\n\nTo let an agent go offline, turn the switch off (day off). The alarm stops.", 12, Glass.INK2, false); tip.setPadding(dp(4), dp(4), dp(4), 0); list.addView(tip);
    }
    /** v8.2: one of the three rules, for all agents. Turning it off asks for how long. */
    private View rule(JSONObject sw, String key, String title, String what) {
        JSONObject o = sw.optJSONObject(key); boolean on = o != null && o.optBoolean("on"); long until = o == null ? 0 : o.optLong("until");
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, dp(7), 0, dp(7));
        LinearLayout x = new LinearLayout(this); x.setOrientation(LinearLayout.VERTICAL); x.setPadding(0, 0, dp(8), 0);
        x.addView(Ui.text(this, title, 15, Glass.INK, true)); x.addView(Ui.text(this, what, 12, Glass.INK2, false));
        x.addView(Ui.text(this, on ? "On for all agents" : until > 0 ? "Off today, on again tomorrow" : "Off until you turn it on", 12, on ? 0xFF5BE3A8 : 0xFFFFD58A, false));
        r.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
        Switch s = new Switch(this); s.setChecked(on); s.setContentDescription(title);
        final boolean[] back = { false };
        s.setOnCheckedChangeListener((v, now) -> {
            if (back[0]) return;
            if (now) { rule(key, true, false); return; }
            Runnable undo = () -> { back[0] = true; s.setChecked(true); back[0] = false; };
            new AlertDialog.Builder(this).setTitle("Turn off: " + title).setItems(new String[]{ "Only today", "Until I turn it on" }, (q, w) -> rule(key, false, w == 0))
                .setNegativeButton("Cancel", (q, w) -> undo.run()).setOnCancelListener(q -> undo.run()).show();
        });
        r.addView(s); return r;
    }
    private void rule(String key, boolean on, boolean today) { Api.post(this, "/api/admin/duty", body("switch", key, "on", on, "today", today), answer(j -> { toast("Saved ✓"); showDuty(j); })); }
    private interface Time { void at(String hm); }
    private void time(String title, String now, Time done) {
        TimePickerDialog p = new TimePickerDialog(this, (v, h, m) -> done.at(String.format(java.util.Locale.US, "%02d:%02d", h, m)), Integer.parseInt(now.substring(0, 2)), Integer.parseInt(now.substring(3, 5)), false);
        p.setTitle(title); p.show();
    }

    // ---------- v6.8: my earnings (on the profile), breaks & fines, team earnings ----------

    private LinearLayout pay; // the part of the profile that comes from the server
    private void loadPay() { Api.get(this, "/api/earnings", answer(this::showPay)); }
    /** An agent's profile: break, what he made and what was cut, his bank accounts. */
    private void showPay(JSONObject j) {
        if (pay == null) return;
        LinearLayout whole = list; list = pay; pay.removeAllViews();
        View b = Mine.offline(this, j.optJSONObject("duty"), this::loadPay); if (b != null) pay.addView(b);
        head("My earnings"); sums(card(), j); 
        head("My bank account"); final LinearLayout bc = card(); bc.addView(Ui.text(this, "Loading…", 14, Glass.INK2, false));
        head("My UPI ID"); final LinearLayout uc = card(); uc.addView(Ui.text(this, "Loading…", 14, Glass.INK2, false));
        Api.get(this, "/api/bank", new Api.Done<JSONObject>() {
            public void ok(JSONObject o) { if (isFinishing()) return; myBank(bc, o.optJSONObject("bank")); myUpi(uc, o.optJSONObject("bank")); }
            public void fail(Exception e) { if (isFinishing()) return; bc.removeAllViews(); bc.addView(Ui.text(MoreActivity.this, "Could not load: " + e.getMessage(), 14, Glass.INK2, false)); uc.removeAllViews(); uc.addView(Ui.text(MoreActivity.this, "Could not load", 14, Glass.INK2, false)); }
        });
        head("Received from admin"); final LinearLayout gc = card(); gc.addView(Ui.text(this, "Loading…", 14, Glass.INK2, false));
        Api.get(this, "/api/payouts", new Api.Done<JSONObject>() {
            public void ok(JSONObject o) { if (!isFinishing()) received(gc, o, 5); }
            public void fail(Exception e) { if (isFinishing()) return; gc.removeAllViews(); gc.addView(Ui.text(MoreActivity.this, "Could not load: " + e.getMessage(), 14, Glass.INK2, false)); }
        });
        head("Payments to users");
        JSONObject u = j.optJSONObject("upi"); int banks = u == null ? 0 : u.optInt("banks");
        LinearLayout c = card(); c.setOrientation(LinearLayout.HORIZONTAL); c.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL);
        t.addView(Ui.text(this, "UPI payments today: " + Mine.upiText(u), 15, Glass.INK, true)); t.addView(Ui.text(this, banks == 0 ? "How many bank accounts do you pay from?" : banks + (banks == 1 ? " bank account, " : " bank accounts, ") + "20 payments a day each", 12, Glass.INK2, false));
        c.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView ed = Mine.small(this, banks == 0 ? "Set" : "Edit", 0xFF27407A, v -> new AlertDialog.Builder(this).setTitle("Your bank accounts").setItems(new String[]{ "1 account (20 payments a day)", "2 accounts (40)", "3 accounts (60)", "4 accounts (80)", "No limit" }, (d, i) -> Mine.post(this, "/api/pay-help", body("banks", i < 4 ? i + 1 : 0), x -> loadPay())).show());
        ed.setContentDescription("Bank accounts"); c.addView(ed);
        head("Trades and cuts"); earned(card(), j.optJSONArray("moves"));
        list = whole;
    }
    private void sums(LinearLayout c, JSONObject j) {
        final JSONArray pays = j.optJSONArray("pays");
        for (String k : pays != null ? new String[]{ "today" } : new String[]{ "today", "month" }) {
            JSONObject o = j.optJSONObject(k); if (o == null) continue; int made = o.optInt("made"), cut = o.optInt("cut");
            LinearLayout r = new LinearLayout(this); r.setPadding(0, dp(k.equals("month") ? 13 : 0), 0, 0);
            r.addView(fact(k.equals("today") ? "Today" : "This month", rs(made - cut), 0xFFFFFFFF), new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(fact("Earned (" + o.optInt("trades") + ")", rs(made), 0xFF5BE3A8), new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(fact("Cut", cut > 0 ? "−₹" + num(cut) : "₹0", cut > 0 ? 0xFFFF9DBB : Glass.INK), new LinearLayout.LayoutParams(0, -2, 1));
            c.addView(r);
        }
        for (int i = 0; pays != null && i < pays.length(); i++) payBlock(c, pays.optJSONObject(i), true, true);
    }
    /** v8.5: total earning, minus total advance, minus salary already sent = what is left; below it every date with its earning and advance. */
    private void payBlock(LinearLayout c, JSONObject p, boolean own, boolean table) {
        if (p == null) return; String to = p.optString("to"); int salary = p.optInt("salary"), left = p.optInt("left");
        TextView h = Ui.text(this, month(p.optString("month")), 16, Glass.INK, true); h.setPadding(0, dp(15), 0, 0); c.addView(h); c.addView(Ui.text(this, Glass.span(p.optString("from"), to), 12, Glass.INK2, false));
        LinearLayout x = inner(c); pair(x, "Total earning (" + num(p.optInt("trades")) + (p.optInt("trades") == 1 ? " trade)" : " trades)"), rs(p.optInt("earned")), Glass.INK, 0xFF5BE3A8, 15);
        pair(x, "Total advance", p.optInt("advance") > 0 ? rs(-p.optInt("advance")) : "₹0", Glass.INK, ADVANCE, 15); if (salary > 0) pair(x, own ? "Salary received" : "Salary paid", rs(-salary), Glass.INK, 0xFF8DB4FF, 15);
        View l = new View(this); l.setBackgroundColor(Skin.c(Glass.LINE)); LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, dp(1)); ll.topMargin = ll.bottomMargin = dp(5); x.addView(l, ll);
        pair(x, salary > 0 && left <= 0 ? "All paid ✓" : own ? "Left to get" : "Left to pay", rs(left), left < 0 ? 0xFFFF9DBB : 0xFF5BE3A8, left < 0 ? 0xFFFF9DBB : 0xFF5BE3A8, 18);
        if (left < 0) x.addView(Ui.text(this, "The advance is more than the earning", 12, 0xFFFF9DBB, false));
        if (table) { LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(0, dp(8), 0, 0); c.addView(t); dayTable(t, p.optJSONArray("days"), p.optInt("trades"), p.optInt("earned"), p.optInt("advance"), 7); }
    }
    /** Date, trades, earning, advance: one line per date and the total below. */
    private void dayTable(LinearLayout t, JSONArray days, int trades, int earned, int advance, int most) {
        t.removeAllViews(); int n = days == null ? 0 : days.length(); if (n == 0) { t.addView(Ui.text(this, "Nothing yet. Every date will show here.", 13, Glass.INK2, false)); return; }
        cells(t, Glass.INK2, false, "Date", "Trades", "Earning", "Advance");
        for (int i = 0; i < Math.min(n, most); i++) { JSONObject d = days.optJSONObject(i); cells(t, Glass.INK, false, Glass.span(d.optString("day"), d.optString("day")), num(d.optInt("trades")), rs(d.optInt("earned")), d.optInt("advance") > 0 ? rs(d.optInt("advance")) : "–"); }
        if (n > most) { TextView a = Ui.text(this, "Show all " + n + " dates", 13, Glass.SOFT, true); a.setPadding(0, dp(8), dp(12), dp(8)); a.setOnClickListener(v -> dayTable(t, days, trades, earned, advance, 400)); t.addView(a); }
        cells(t, 0xFF5BE3A8, true, "Total", num(trades), rs(earned), rs(advance));
    }
    private void earned(LinearLayout to, JSONArray m) {
        for (int i = 0; m != null && i < m.length(); i++) {
            JSONObject o = m.optJSONObject(i); int n = o.optInt("amount"); boolean fine = o.optString("kind").equals("fine"); String note = o.optString("note");
            LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, dp(9), 0, dp(9));
            LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL);
            TextView a = Ui.text(this, fine ? "Fine" : (o.optString("user").isEmpty() ? "#" + o.optString("chatId") : o.optString("user")) + "  ·  " + Ui.appName(o.optString("app")), 14, Glass.INK, true); a.setSingleLine(true); a.setEllipsize(android.text.TextUtils.TruncateAt.END); t.addView(a);
            if (!note.isEmpty()) t.addView(Ui.text(this, note, 12, fine ? 0xFFFF9DBB : 0xFFFFD58A, false));
            t.addView(Ui.text(this, Ui.at("d MMM, h:mm a", o.optLong("t")), 12, Glass.INK2, false));
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(Ui.text(this, (n > 0 ? "+" : "") + rs(n), 17, n > 0 ? 0xFF5BE3A8 : 0xFFFF9DBB, true)); to.addView(r);
            if (i < m.length() - 1) { View l = new View(this); l.setBackgroundColor(Skin.c(Glass.LINE)); to.addView(l, new LinearLayout.LayoutParams(-1, dp(1))); }
        }
        if (m == null || m.length() == 0) to.addView(Ui.text(this, "Nothing yet. Every finished trade will show here.", 14, Glass.INK2, false));
    }

    /** One asked break with its two buttons; also on the admin's home. */
    static LinearLayout asked(Activity a, JSONObject o, Mine.Then then) {
        String id = o.optString("id"), name = o.optString("name");
        TextView no = Mine.small(a, "Reject", 0xFF962C49, v -> Mine.post(a, "/api/admin/breaks", Mine.body("break", id, "accept", false), then)), yes = Mine.small(a, "Accept", 0xFF2E9465, v -> Mine.post(a, "/api/admin/breaks", Mine.body("break", id, "accept", true), then));
        no.setContentDescription("Reject " + name); yes.setContentDescription("Accept " + name);
        return Mine.line(a, name + " wants " + span(o.optInt("mins")) + " off\nAsked at " + Ui.time(o.optLong("asked")), 0xFFFFFFFF, 0xFF3A2C10, 0xFFB7791F, no, yes);
    }
    static LinearLayout fine(Activity a, JSONObject o, Mine.Then then) {
        String id = o.optString("id"), name = o.optString("name");
        TextView no = Mine.small(a, "Forgive", 0xFF27407A, v -> Mine.post(a, "/api/admin/breaks", Mine.body("away", id, "apply", false), then)), yes = Mine.small(a, "Apply", 0xFFD0466A, v -> Mine.post(a, "/api/admin/breaks", Mine.body("away", id, "apply", true), then));
        no.setContentDescription("Forgive " + name); yes.setContentDescription("Apply " + name);
        return Mine.line(a, name + " was away " + span(gone(o)) + "\nFine ₹" + o.optInt("amount") + ", time " + o.optInt("no") + " that day", 0xFFFFFFFF, 0xFF3A1626, 0xFF7C2C48, no, yes);
    }
    private static int gone(JSONObject o) { return (int) Math.max(1, Math.round((o.optLong("to") - o.optLong("from")) / 60000.0)); }

    private void showBreaks(JSONObject j) {
        list.removeAllViews(); JSONArray b = j.optJSONArray("breaks"), a = j.optJSONArray("aways"); int open = 0;
        head("Wants to go offline");
        for (int i = 0; b != null && i < b.length(); i++) if (b.optJSONObject(i).optString("status").equals("pending")) { open++; list.addView(asked(this, b.optJSONObject(i), this::showBreaks)); }
        if (open == 0) list.addView(Ui.text(this, "Nobody is waiting for an answer.", 14, Glass.INK2, false));
        int fines = 0; for (int i = 0; a != null && i < a.length(); i++) if (a.optJSONObject(i).optString("status").equals("open")) { if (fines++ == 0) head("Fines to decide"); list.addView(fine(this, a.optJSONObject(i), this::showBreaks)); }
        sub(open + " waiting  ·  " + fines + (fines == 1 ? " fine" : " fines") + " to decide");
        rules(j.optJSONObject("rules"), "/api/admin/breaks", this::showBreaks);
        boolean first = true;
        for (int i = 0; b != null && i < b.length(); i++) {
            JSONObject o = b.optJSONObject(i); String s = o.optString("status"); if (s.equals("pending") || s.equals("cancelled")) continue;
            if (first) { head("Breaks today"); first = false; }
            old(o.optString("name"), span(o.optInt("mins")) + " asked at " + Ui.time(o.optLong("asked")), s.equals("rejected") ? "Rejected" : "Till " + Ui.time(o.optLong("until")), s.equals("rejected") ? 0xFFFF9DBB : 0xFF5BE3A8);
        }
        first = true;
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i); String s = o.optString("status"); if (s.equals("open")) continue;
            if (first) { head("Away without permission"); first = false; }
            boolean still = s.equals("away");
            old(o.optString("name"), still ? "Since " + Ui.time(o.optLong("from")) : Ui.at("d MMM, h:mm a", o.optLong("from")) + "  ·  " + span(gone(o)), still ? "Away now" : s.equals("warning") ? "Warning" : s.equals("applied") ? "Fine ₹" + o.optInt("amount") : "Forgiven", still || s.equals("applied") ? 0xFFFF9DBB : s.equals("warning") ? 0xFFFFD58A : Glass.INK2);
        }
        TextView tip = Ui.text(this, "During an accepted break the waiting replies go to an agent who is online.", 12, Glass.INK2, false); tip.setPadding(dp(4), dp(10), dp(4), 0); list.addView(tip);
    }
    private void old(String name, String what, String end, int color) {
        LinearLayout c = card(); c.setOrientation(LinearLayout.HORIZONTAL); c.setGravity(Gravity.CENTER_VERTICAL);
        c.addView(Fx.avatar(this, name, name, 38)); LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(dp(11), 0, dp(6), 0);
        t.addView(Ui.text(this, name, 15, Glass.INK, true)); t.addView(Ui.text(this, what, 12, Glass.INK2, false)); c.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); c.addView(Ui.text(this, end, 14, color, true));
    }
    private static final String[][] RULE = { { "trade", "Trade Done, per app" }, { "payer", "Share of the payer, if another agent does the trade" }, { "fine2", "Fine, 2nd time in a day" }, { "fine3", "Fine, 3rd time and more" }, { "fineMax", "Most fine in a day" } };
    private void rules(JSONObject r, String path, Go done) {
        if (r == null) return;
        head("Amounts"); LinearLayout c = card();
        for (String[] k : RULE) { LinearLayout x = new LinearLayout(this); x.setPadding(0, dp(5), 0, dp(5)); x.addView(Ui.text(this, k[1], 14, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, 1)); x.addView(Ui.text(this, "₹" + r.optInt(k[0]), 15, Glass.INK, true)); c.addView(x); }
        TextView ed = button("Edit", 0, v -> {
            LinearLayout b = box(); java.util.List<EditText> f = new java.util.ArrayList<>();
            for (String[] k : RULE) { TextView l = Ui.text(this, k[1], 13, Glass.INK2, true); l.setPadding(0, dp(8), 0, 0); b.addView(l); EditText e = number(b, "₹", String.valueOf(r.optInt(k[0]))); e.setContentDescription("Rule " + k[0]); f.add(e); }
            ScrollView sv = new ScrollView(this); sv.addView(b);
            new AlertDialog.Builder(this).setTitle("Amounts (₹)").setView(sv).setNegativeButton("Cancel", null).setPositiveButton("Save", (d, w) -> { JSONObject o = new JSONObject(); for (int i = 0; i < RULE.length; i++) try { o.put(RULE[i][0], f.get(i).getText().toString().trim()); } catch (Exception ignored) { } Api.post(this, path, body("rules", o), answer(done)); }).show();
        }); ed.setContentDescription("Edit amounts"); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = dp(8); c.addView(ed, l);
    }

    private void showTeamPay(JSONObject j) {
        list.removeAllViews(); JSONArray a = j.optJSONArray("agents"); int net = 0; for (int i = 0; a != null && i < a.length(); i++) { JSONObject o = a.optJSONObject(i), m = o.optJSONObject("month"), y = o.optJSONObject("pay"); net += y != null ? y.optInt("left") : m.optInt("made") - m.optInt("cut"); }
        sub((payOf(0) == null ? "This month" : month(payOf(0).optString("month"))) + ", left to pay: " + rs(net)); periods();
        int sum = 0, cut = 0, trades = 0; for (int i = 0; a != null && i < a.length(); i++) { JSONObject p = a.optJSONObject(i).optJSONObject("p"); if (p != null) { sum += p.optInt("made") - p.optInt("cut"); cut += p.optInt("cut"); trades += p.optInt("trades"); } }
        total("Team earning, " + when(), rs(sum), num(trades) + (trades == 1 ? " trade" : " trades"), "Cut " + rs(cut), () -> Glass.download(this, dates() + "&kind=earnings", "Team earnings, " + when()));
        TextView bb = button("Bank accounts", Glass.ACCENT, v -> startActivity(new Intent(this, MoreActivity.class).putExtra("mode", "banks"))); LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2); bl.bottomMargin = dp(12); list.addView(bb, bl);
        final JSONObject cm = payOf(0);
        if (cm != null) {
            LinearLayout mc = card(); mc.setOrientation(LinearLayout.HORIZONTAL); mc.setGravity(Gravity.CENTER_VERTICAL); LinearLayout mt = new LinearLayout(this); mt.setOrientation(LinearLayout.VERTICAL); mt.addView(Ui.text(this, month(cm.optString("month")) + " work", 15, Glass.INK, true)); mt.addView(Ui.text(this, Glass.span(cm.optString("from"), cm.optString("to")) + ". Trades and advance of these days count for it", 12, Glass.INK2, false)); mc.addView(mt, new LinearLayout.LayoutParams(0, -2, 1));
            TextView me = Mine.small(this, "Edit", 0xFF27407A, v -> { String e = cm.optString("to"); DatePickerDialog q = new DatePickerDialog(this, (w, y, mo, d) -> Api.post(this, "/api/admin/earnings", body("month", cm.optString("month"), "end", String.format(java.util.Locale.US, "%04d-%02d-%02d", y, mo + 1, d)), answer(x -> { toast("Saved ✓"); reload(); })), Integer.parseInt(e.substring(0, 4)), Integer.parseInt(e.substring(5, 7)) - 1, Integer.parseInt(e.substring(8, 10))); q.setTitle("Last day of " + month(cm.optString("month"))); q.show(); }); me.setContentDescription("Edit last day"); mc.addView(me);
        }
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i); String name = o.optString("name"); LinearLayout c = card();
            final JSONObject p = o.optJSONObject("p") == null ? new JSONObject() : o.optJSONObject("p"); JSONObject m = o.optJSONObject("month"); int got = p.optInt("made") - p.optInt("cut");
            LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.addView(Fx.avatar(this, name, name, 40));
            LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(dp(11), 0, dp(6), 0); TextView n = Ui.text(this, name, 16, Glass.INK, true); n.setSingleLine(true); n.setEllipsize(android.text.TextUtils.TruncateAt.END); t.addView(n);
            t.addView(Ui.text(this, pday == 0 ? "Today's earning" : pday == 1 ? "Yesterday's earning" : "Earning, " + when(), 12, Glass.INK2, false)); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(Ui.text(this, rs(got), 25, got < 0 ? 0xFFFF9DBB : 0xFF5BE3A8, true)); c.addView(r);
            made(inner(c), p, 0xFFC7D2E6, Glass.INK, 14);
            payBlock(c, o.optJSONObject("pay"), false, false);
            LinearLayout e = new LinearLayout(this); e.setPadding(0, dp(9), 0, 0); e.addView(Ui.text(this, o.optJSONObject("pay") != null ? "" : "This month " + rs(m == null ? 0 : m.optInt("made") - m.optInt("cut")), 13, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, 1)); e.addView(Ui.text(this, "Details  ›", 13, Glass.SOFT, true)); c.addView(e);
            c.setContentDescription("Earnings of " + name); c.setOnClickListener(v -> one("earnof", name));
        }
        TextView tip = Ui.text(this, "Only a record of what each agent made. It is separate from the wallet. Tap a name for every trade and the salary slip.", 12, Glass.INK2, false); tip.setPadding(dp(4), dp(4), dp(4), 0); list.addView(tip);
    }

    // ---------- v8.3: the bank account an agent gets his earnings on ----------

    private void bankLines(LinearLayout c, JSONObject b, boolean copy) {
        if (b == null || !copy && b.optString("account").isEmpty()) { TextView t = Ui.text(this, copy ? "Not added yet. The agent adds it on his profile." : "Add your bank account. Your earnings are sent to it.", 14, 0xFFFFD58A, false); t.setPadding(0, dp(6), 0, 0); c.addView(t); return; }
        for (String[] k : new String[][]{ { "holder", "Name" }, { "bank", "Bank" }, { "account", "Account number" }, { "ifsc", "IFSC" }, { "upi", "UPI ID" } }) {
            final String v = b.optString(k[0]), what = k[1]; if (v.isEmpty() || !copy && k[0].equals("upi")) continue;
            LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, dp(8), 0, 0);
            LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.addView(Ui.text(this, what, 12, Glass.INK2, false)); t.addView(Ui.text(this, v, 16, Glass.INK, true)); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            if (copy && !k[0].equals("bank")) { TextView x = Mine.small(this, "Copy", 0xFF27407A, q -> { ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText(what, v)); toast(what + " copied ✓"); }); x.setContentDescription("Copy " + what); r.addView(x); }
            c.addView(r);
        }
        if (b.optLong("at") > 0) { TextView t = Ui.text(this, "Saved " + Ui.at("d MMM yyyy, h:mm a", b.optLong("at")), 12, Glass.INK2, false); t.setPadding(0, dp(8), 0, 0); c.addView(t); }
    }
    private void showBanks(JSONObject j) {
        list.removeAllViews(); JSONArray a = j.optJSONArray("agents"); int n = a == null ? 0 : a.length(), have = 0; for (int i = 0; i < n; i++) if (a.optJSONObject(i).optJSONObject("bank") != null) have++;
        sub(have + " of " + n + " agents added");
        for (int i = 0; i < n; i++) {
            JSONObject o = a.optJSONObject(i); String name = o.optString("name"); LinearLayout c = card(), r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.addView(Fx.avatar(this, name, name, 38));
            TextView t = Ui.text(this, name, 16, Glass.INK, true); t.setPadding(dp(11), 0, 0, 0); r.addView(t); c.addView(r); bankLines(c, o.optJSONObject("bank"), true);
        }
    }
    private void myBank(LinearLayout c, JSONObject b) {
        if (b != null && b.optString("account").isEmpty()) b = null;
        c.removeAllViews(); bankLines(c, b, false);
        final JSONObject now = b; TextView t = button(b == null ? "Add bank account" : "Change bank account", Glass.ACCENT, v -> bankForm(c, now)); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = dp(12); c.addView(t, l);
    }
    private EditText line(LinearLayout box, String title, String hint, String now, int type) {
        TextView l = Ui.text(this, title, 13, Glass.INK2, true); l.setPadding(0, dp(8), 0, 0); box.addView(l);
        EditText e = new EditText(this); e.setInputType(type); e.setHint(hint); e.setHintTextColor(Skin.c(0xFF6B7A99)); e.setTextColor(Skin.c(Glass.INK)); e.setText(now); e.setSingleLine(true); e.setContentDescription(title); e.setSaveEnabled(false);
        if (android.os.Build.VERSION.SDK_INT >= 26) e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        box.addView(e); return e;
    }
    private void bankForm(LinearLayout c, JSONObject b) {
        int words = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, caps = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        JSONObject o = b == null ? new JSONObject() : b; LinearLayout x = box();
        final EditText holder = line(x, "Name in the bank", "As in the passbook", o.optString("holder"), words), bank = line(x, "Bank name", "e.g. State Bank of India", o.optString("bank"), words),
            acc = line(x, "Account number", "9 to 18 digits", "", InputType.TYPE_CLASS_NUMBER), acc2 = line(x, "Account number again", "Type it once more", "", InputType.TYPE_CLASS_NUMBER),
            ifsc = line(x, "IFSC code", "e.g. SBIN0001234", o.optString("ifsc"), caps);
        final TextView bad = Ui.text(this, "", 13, 0xFFFF9DBB, true); bad.setPadding(0, dp(8), 0, 0); x.addView(bad);
        ScrollView sv = new ScrollView(this); sv.addView(x);
        final AlertDialog d = new AlertDialog.Builder(this).setTitle("My bank account").setView(sv).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create(); d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = acc.getText().toString().trim();
            if (!n.equals(acc2.getText().toString().trim())) { bad.setText("The two account numbers are not the same"); return; }
            bad.setText("Saving…"); v.setEnabled(false);
            Api.post(this, "/api/bank", body("holder", holder.getText().toString(), "bank", bank.getText().toString(), "account", n, "ifsc", ifsc.getText().toString()), new Api.Done<JSONObject>() {
                public void ok(JSONObject j) { if (isFinishing()) return; d.dismiss(); toast("Bank account saved ✓"); myBank(c, j.optJSONObject("bank")); }
                public void fail(Exception e) { if (isFinishing()) return; v.setEnabled(true); bad.setText(e.getMessage()); }
            });
        });
    }

    // ---------- v8.4: UPI ID, and what the admin sent to an agent ----------

    private static final int FUNDS = 0xFF5BE3C0, ADVANCE = 0xFFFFCF70, SHOT = 13;
    /** Goes up with every saved or deleted payment, so the screens behind read again. */
    private static int pays = 0; private int seenPays = pays;

    private void myUpi(LinearLayout c, JSONObject b) {
        c.removeAllViews(); final String now = b == null ? "" : b.optString("upi");
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL);
        if (now.isEmpty()) t.addView(Ui.text(this, "Add your UPI ID. The admin can also pay you on it.", 14, 0xFFFFD58A, false));
        else { t.addView(Ui.text(this, now, 16, Glass.INK, true)); if (b.optLong("upiAt") > 0) t.addView(Ui.text(this, "Saved " + Ui.at("d MMM yyyy, h:mm a", b.optLong("upiAt")), 12, Glass.INK2, false)); }
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView ed = Mine.small(this, now.isEmpty() ? "Add" : "Edit", Glass.ACCENT, v -> upiForm(c, now)); ed.setContentDescription("Edit UPI ID"); r.addView(ed); c.addView(r);
    }
    private void upiForm(LinearLayout c, String now) {
        LinearLayout x = box(); final EditText e = line(x, "UPI ID", "e.g. name@okaxis", now, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        x.addView(Ui.text(this, "Check it well. The money goes to this UPI ID.", 12, Glass.INK2, false)); final TextView bad = Ui.text(this, "", 13, 0xFFFF9DBB, true); bad.setPadding(0, dp(8), 0, 0); x.addView(bad);
        final AlertDialog d = new AlertDialog.Builder(this).setTitle("My UPI ID").setView(x).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create(); d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            bad.setText("Saving…"); v.setEnabled(false);
            Api.post(this, "/api/bank", body("only", "upi", "upi", e.getText().toString()), new Api.Done<JSONObject>() {
                public void ok(JSONObject j) { if (isFinishing()) return; d.dismiss(); toast("UPI ID saved ✓"); myUpi(c, j.optJSONObject("bank")); }
                public void fail(Exception x) { if (isFinishing()) return; v.setEnabled(true); bad.setText(x.getMessage()); }
            });
        });
    }
    private TextView tag(String k) { boolean funds = k.equals("funds"), sal = k.equals("salary"); TextView t = Ui.text(this, funds ? "Funds" : sal ? "Salary" : "Advance", 12, funds ? FUNDS : sal ? 0xFFD6E4FF : ADVANCE, true); t.setSingleLine(true); t.setPadding(dp(9), dp(3), dp(9), dp(2)); t.setBackground(Ui.round(funds ? 0xFF0F3D38 : sal ? 0xFF2F5FD0 : 0xFF45330D, dp(8))); return t; }
    /** The screenshot of a payment; a tap shows it in full. */
    private View shot(JSONObject o, int side, int h, boolean crop) {
        FrameLayout f = new FrameLayout(this); f.setBackground(Ui.round(0xFF16213F, dp(12))); f.setClipToOutline(true); f.setMinimumHeight(dp(h));
        if (!o.optBoolean("shot")) { LinearLayout n = new LinearLayout(this); n.setOrientation(LinearLayout.VERTICAL); n.setGravity(Gravity.CENTER); n.addView(Glass.icon(this, "rupee", 0xFF6E7FA8, h > 60 ? 24 : 18)); if (h > 60) { TextView no = Ui.text(this, "No screenshot", 12, Glass.INK2, false); no.setGravity(Gravity.CENTER); n.addView(no, new LinearLayout.LayoutParams(-1, -2)); } f.addView(n, new FrameLayout.LayoutParams(-1, dp(h))); return f; }
        final android.widget.ImageView v = new android.widget.ImageView(this); v.setScaleType(crop ? android.widget.ImageView.ScaleType.CENTER_CROP : android.widget.ImageView.ScaleType.FIT_CENTER); f.addView(v, new FrameLayout.LayoutParams(-1, dp(h)));
        final String id = "pay:" + o.optString("id"); f.setContentDescription("Screenshot " + rs(o.optInt("amount")));
        Api.image(this, id, side, new Api.Done<Bitmap>() { public void ok(Bitmap b) { v.setImageBitmap(b); } public void fail(Exception e) { v.setScaleType(android.widget.ImageView.ScaleType.CENTER); v.setImageResource(getResources().getIdentifier("ic_image", "drawable", getPackageName())); } });
        f.setOnClickListener(q -> startActivity(new Intent(this, PhotoActivity.class).putExtra("fileId", id)));
        return f;
    }
    private LinearLayout two(int funds, int advance) {
        LinearLayout r = new LinearLayout(this); r.addView(fact("Funds, this month", rs(funds), FUNDS), new LinearLayout.LayoutParams(0, -2, 1)); r.addView(fact("Advance, this month", rs(advance), ADVANCE), new LinearLayout.LayoutParams(0, -2, 1)); return r;
    }
    /** The agent's own view. */
    private void received(LinearLayout c, JSONObject j, int most) {
        c.removeAllViews(); JSONObject m = j.optJSONObject("month"); if (m == null) m = new JSONObject(); JSONArray l = j.optJSONArray("list"); int n = l == null ? 0 : l.length();
        if (n == 0) { c.addView(Ui.text(this, "Nothing yet. Money the admin sends you will show here.", 14, Glass.INK2, false)); return; }
        c.addView(two(m.optInt("funds"), m.optInt("advance")));
        for (int i = 0; i < Math.min(n, most); i++) {
            JSONObject o = l.optJSONObject(i); LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, dp(11), 0, 0);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(dp(46), dp(54)); sl.rightMargin = dp(12); r.addView(shot(o, 200, 54, true), sl);
            LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.addView(Ui.text(this, rs(o.optInt("amount")), 17, Glass.INK, true)); t.addView(Ui.text(this, Ui.at("d MMM, h:mm a", o.optLong("t")) + (o.optString("month").isEmpty() ? "" : "\nFor " + month(o.optString("month"))) + (o.optString("note").isEmpty() ? "" : "\n" + o.optString("note")), 12, Glass.INK2, false));
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); r.addView(tag(o.optString("kind"))); c.addView(r);
        }
        if (n > most) { TextView a = button("Show all " + n, 0, v -> received(c, j, 100)); LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2); al.topMargin = dp(12); c.addView(a, al); }
    }

    private LinearLayout foot;
    /** Buttons that stay at the bottom of the screen. */
    private void foot(View... v) {
        if (foot == null) { foot = new LinearLayout(this); foot.setPadding(dp(16), dp(10), dp(16), dp(16)); root.addView(foot, new LinearLayout.LayoutParams(-1, -2)); }
        foot.removeAllViews();
        for (int i = 0; i < v.length; i++) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, i == 0 && v.length > 1 ? 1.7f : 1); if (i > 0) l.leftMargin = dp(8); foot.addView(v[i], l); }
    }
    private void go(String m, String name) { startActivity(new Intent(this, MoreActivity.class).putExtra("mode", m).putExtra("name", name)); Fx.in(this); }
    private LinearLayout sent(String label, int funds, int advance, int salary, int n, String member) {
        LinearLayout c = total(label, rs(funds + advance + salary), "Funds " + rs(funds), "Advance " + rs(advance) + (salary > 0 ? "\nSalary " + rs(salary) : ""), () -> Glass.download(this, dates() + "&kind=payouts" + (member.isEmpty() ? "" : "&member=" + Api.enc(member)), "Paid to " + (member.isEmpty() ? "agents" : member) + ", " + when()));
        c.setBackground(Ui.vgrad(this, 0xFF1A47C4, 0xFF12296B, 0, 20)); c.addView(Ui.text(this, num(n) + (n == 1 ? " payment" : " payments"), 12, 0xFFCFDCFF, false), 1); return c;
    }
    /** Every agent: how much funds, how much advance. */
    private void showPaid(JSONObject j) {
        list.removeAllViews(); JSONArray a = j.optJSONArray("agents"); JSONObject s = j.optJSONObject("sum"); if (s == null) s = new JSONObject();
        sub("Tap a name to pay"); periods(); sent("Total paid, " + when(), s.optInt("funds"), s.optInt("advance"), s.optInt("salary"), s.optInt("n"), "");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i); final String name = o.optString("name"), upi = o.optString("upi"); LinearLayout c = card(), r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.addView(Fx.avatar(this, name, name, 42));
            LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(dp(11), 0, dp(6), 0); TextView nm = Ui.text(this, name, 16, Glass.INK, true); nm.setSingleLine(true); nm.setEllipsize(android.text.TextUtils.TruncateAt.END); t.addView(nm);
            t.addView(Ui.text(this, o.optLong("last") > 0 ? "Last payment " + Ui.at("d MMM, h:mm a", o.optLong("last")) : upi.isEmpty() && !o.optBoolean("bank") ? "UPI and bank not added" : "No payment yet", 12, Glass.INK2, false)); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(Ui.text(this, "Open  ›", 13, Glass.SOFT, true)); c.addView(r);
            LinearLayout f = new LinearLayout(this); f.setPadding(0, dp(10), 0, 0); f.addView(fact("Funds", rs(o.optInt("funds")), FUNDS), new LinearLayout.LayoutParams(0, -2, 1)); f.addView(fact("Advance", rs(o.optInt("advance")), ADVANCE), new LinearLayout.LayoutParams(0, -2, 1)); f.addView(fact("Salary", rs(o.optInt("salary")), Glass.SOFT), new LinearLayout.LayoutParams(0, -2, 1)); c.addView(f);
            c.setContentDescription("Pay " + name); c.setOnClickListener(v -> go("payof", name));
        }
        TextView tip = Ui.text(this, "Funds: money for the users, added to the agent's wallet. Advance: his own money, his total earning stays the same. Salary: total earning minus advance. You send the real money yourself.", 12, Glass.INK2, false); tip.setPadding(dp(4), dp(4), dp(4), 0); list.addView(tip);
        foot(button("Open gallery", Glass.ACCENT, v -> go("gallery", "")));
    }
    /** One agent: his UPI ID and bank account, and every payment with its screenshot, the newest first. */
    private void showPayOf(JSONObject j) {
        list.removeAllViews(); final String name = j.optString("name"); JSONObject b = j.optJSONObject("bank"), m = j.optJSONObject("month"); if (m == null) m = new JSONObject(); JSONArray l = j.optJSONArray("list");
        final String upi = b == null ? "" : b.optString("upi"), acc = b == null ? "" : b.optString("account"), holder = b == null ? "" : b.optString("holder");
        sub(upi.isEmpty() && acc.isEmpty() ? "UPI and bank not added" : upi.isEmpty() ? "Only bank added" : acc.isEmpty() ? "Only UPI added" : "UPI and bank added");
        JSONArray ys = j.optJSONArray("pays"); LinearLayout yc = card(); yc.setPadding(dp(16), 0, dp(16), dp(14)); for (int i = 0; ys != null && i < ys.length(); i++) payBlock(yc, ys.optJSONObject(i), false, false);
        LinearLayout yf = new LinearLayout(this); yf.setPadding(0, dp(11), 0, 0); yf.addView(Ui.text(this, "Funds sent, this month", 14, Glass.INK, false), new LinearLayout.LayoutParams(0, -2, 1)); yf.addView(Ui.text(this, rs(m.optInt("funds")), 15, FUNDS, true)); yc.addView(yf);
        LinearLayout c = card(), r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL);
        t.addView(Ui.text(this, "UPI ID", 12, Glass.INK2, false)); t.addView(Ui.text(this, upi.isEmpty() ? "Not added yet" : upi, 16, upi.isEmpty() ? 0xFFFFD58A : Glass.INK, true)); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (!upi.isEmpty()) {
            TextView cp = Mine.small(this, "Copy", 0xFF27407A, v -> { ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("UPI ID", upi)); toast("UPI ID copied ✓"); }); cp.setContentDescription("Copy UPI ID"); r.addView(cp);
            TextView py = Mine.small(this, "Pay", Glass.ACCENT, v -> { try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW, new Uri.Builder().scheme("upi").authority("pay").appendQueryParameter("pa", upi).appendQueryParameter("pn", holder.isEmpty() ? name : holder).appendQueryParameter("cu", "INR").build()), "Pay with")); } catch (Exception e) { toast("No payment app found. Copy the UPI ID"); } }); py.setContentDescription("Pay with UPI"); r.addView(py);
        }
        c.addView(r);
        if (!acc.isEmpty()) try { bankLines(c, new JSONObject(b.toString()).put("upi", "").put("at", 0), true); } catch (Exception ignored) { }
        String last = ""; int n = l == null ? 0 : l.length();
        for (int i = 0; i < Math.min(n, 60); i++) {
            JSONObject o = l.optJSONObject(i); String day = Ui.day(o.optLong("t")); boolean funds = o.optString("kind").equals("funds");
            if (!day.equals(last)) { TextView d = Ui.text(this, Ui.dayLabel(o.optLong("t")), 12, Glass.INK2, true); d.setGravity(Gravity.CENTER); d.setPadding(0, dp(8), 0, dp(8)); list.addView(d, new LinearLayout.LayoutParams(-1, -2)); last = day; }
            LinearLayout u = new LinearLayout(this); u.setOrientation(LinearLayout.VERTICAL); u.setPadding(dp(8), dp(8), dp(8), dp(9)); u.setBackground(Ui.round(0xFF143067, dp(18)));
            if (o.optBoolean("shot")) u.addView(shot(o, 480, 210, false), new LinearLayout.LayoutParams(-1, dp(210)));
            LinearLayout h = new LinearLayout(this); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(dp(5), dp(8), dp(5), 0); h.addView(Ui.text(this, rs(o.optInt("amount")), 21, 0xFFFFFFFF, true), new LinearLayout.LayoutParams(0, -2, 1)); h.addView(tag(o.optString("kind"))); u.addView(h);
            if (!o.optString("month").isEmpty()) { TextView x = Ui.text(this, "For " + month(o.optString("month")), 13, Glass.INK, false); x.setPadding(dp(5), dp(2), dp(5), 0); u.addView(x); }
            if (!o.optString("note").isEmpty()) { TextView x = Ui.text(this, o.optString("note"), 13, Glass.INK, false); x.setPadding(dp(5), dp(2), dp(5), 0); u.addView(x); }
            LinearLayout e = new LinearLayout(this); e.setGravity(Gravity.CENTER_VERTICAL); e.setPadding(dp(5), dp(3), 0, 0); e.addView(Ui.text(this, Ui.time(o.optLong("t")), 12, 0xFFC4D3F3, false), new LinearLayout.LayoutParams(0, -2, 1));
            TextView dl = Ui.text(this, "Delete", 12, 0xFFFFB3C7, true); dl.setPadding(dp(10), dp(6), dp(6), dp(6)); dl.setContentDescription("Delete payment " + rs(o.optInt("amount"))); dl.setOnClickListener(v -> drop(o, name)); e.addView(dl); u.addView(e);
            LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-1, -2); ul.leftMargin = dp(84); ul.bottomMargin = dp(10); list.addView(u, ul);
        }
        if (n == 0) { TextView e = Ui.text(this, "No payment yet. After you pay, share the screenshot from your payment app to ASHISH TEAM, or press Add payment.", 14, Glass.INK2, false); e.setPadding(dp(4), dp(10), dp(4), 0); list.addView(e); }
        else if (n > 60) list.addView(Ui.text(this, "Older payments are in the gallery.", 12, Glass.INK2, false));
        foot(button("Add payment", Glass.ACCENT, v -> { ShareActivity.file(this).delete(); go("payform", name); }), button("Gallery", 0, v -> go("gallery", name)));
    }
    private void drop(JSONObject o, String name) {
        boolean funds = o.optString("kind").equals("funds");
        new AlertDialog.Builder(this).setTitle("Delete this entry of " + rs(o.optInt("amount")) + "?").setMessage(funds ? rs(o.optInt("amount")) + " also leaves " + name + "'s wallet in the app. The real money does not come back." : "The entry leaves " + name + "'s account. The real money does not come back.")
            .setNegativeButton("No", null).setPositiveButton("Delete", (d, w) -> Api.post(this, "/api/payouts", body("remove", o.optString("id")), answer(j -> { pays++; seenPays = pays; toast("Deleted ✓"); reload(); }))).show();
    }

    private String gWho, gKind = ""; private int gMost = 30;
    /** Only the admin: all screenshots with their sums. */
    private void showGallery(JSONObject j) {
        if (gWho == null) gWho = String.valueOf(getIntent().getStringExtra("name")).replace("null", "");
        list.removeAllViews(); sub("Only you can see this"); periods(); JSONArray l = j.optJSONArray("list"), a = j.optJSONArray("agents"); int f = 0, ad = 0, sa = 0, n = 0; java.util.List<JSONObject> show = new java.util.ArrayList<>();
        for (int i = 0; l != null && i < l.length(); i++) { JSONObject o = l.optJSONObject(i); if (!gWho.isEmpty() && !o.optString("member").equalsIgnoreCase(gWho)) continue; n++; if (o.optString("kind").equals("funds")) f += o.optInt("amount"); else if (o.optString("kind").equals("salary")) sa += o.optInt("amount"); else ad += o.optInt("amount"); if (gKind.isEmpty() || gKind.equals(o.optString("kind"))) show.add(o); }
        java.util.List<View> v = new java.util.ArrayList<>(); java.util.List<String> names = new java.util.ArrayList<>(); names.add(""); for (int i = 0; a != null && i < a.length(); i++) names.add(a.optJSONObject(i).optString("name"));
        for (String x : names) { TextView c = chip(x.isEmpty() ? "All agents" : x, x.equalsIgnoreCase(gWho)); c.setContentDescription(x.isEmpty() ? "All agents" : "Only " + x); c.setOnClickListener(q -> { gWho = x; gMost = 30; showGallery(j); }); v.add(c); } wrap(v);
        sent((gWho.isEmpty() ? "Total paid, " : gWho + ", ") + when(), f, ad, sa, n, gWho);
        v.clear(); for (String[] k : new String[][]{ { "", "All" }, { "funds", "Funds" }, { "advance", "Advance" }, { "salary", "Salary" } }) { TextView c = chip(k[1], gKind.equals(k[0])); c.setContentDescription("Type " + k[1]); c.setOnClickListener(q -> { gKind = k[0]; gMost = 30; showGallery(j); }); v.add(c); } wrap(v);
        LinearLayout r = null;
        for (int i = 0; i < Math.min(show.size(), gMost); i++) {
            JSONObject o = show.get(i); final String name = o.optString("member");
            if (i % 2 == 0) { r = new LinearLayout(this); LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2); rl.bottomMargin = dp(10); list.addView(r, rl); }
            LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(8), dp(8), dp(8), dp(9)); c.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 18)); c.addView(shot(o, 360, 170, true), new LinearLayout.LayoutParams(-1, dp(170)));
            LinearLayout h = new LinearLayout(this); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(dp(3), dp(8), 0, 0); h.addView(Ui.text(this, rs(o.optInt("amount")), 17, Glass.INK, true), new LinearLayout.LayoutParams(0, -2, 1)); h.addView(tag(o.optString("kind"))); c.addView(h);
            TextView t = Ui.text(this, name + "\n" + Ui.at("d MMM, h:mm a", o.optLong("t")), 12, Glass.INK2, false); t.setPadding(dp(3), dp(2), 0, 0); t.setOnClickListener(q -> go("payof", name)); c.addView(t);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1); if (i % 2 == 1) cl.leftMargin = dp(10); r.addView(c, cl);
        }
        if (r != null && r.getChildCount() == 1) { LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, 1, 1); cl.leftMargin = dp(10); r.addView(new View(this), cl); }
        if (show.isEmpty()) list.addView(Ui.text(this, "No payment in these dates.", 14, Glass.INK2, false));
        if (show.size() > gMost) row(button("Show more", 0, q -> { gMost += 30; showGallery(j); }));
    }

    /** After Share: for which agent is the screenshot? */
    private void showPick(JSONObject j) {
        list.removeAllViews(); sub("Choose the agent"); JSONArray a = j.optJSONArray("agents");
        LinearLayout p = card(); p.setOrientation(LinearLayout.HORIZONTAL); p.setGravity(Gravity.CENTER_VERTICAL); android.widget.ImageView v = new android.widget.ImageView(this); v.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER); v.setImageBitmap(waiting(2)); LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(dp(84), dp(120)); vl.rightMargin = dp(14); p.addView(v, vl);
        LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.addView(Ui.text(this, "Payment screenshot", 16, Glass.INK, true)); t.addView(Ui.text(this, "Shared just now", 12, Glass.INK2, false)); p.addView(t);
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i); final String name = o.optString("name"), upi = o.optString("upi"); LinearLayout c = card(); c.setOrientation(LinearLayout.HORIZONTAL); c.setGravity(Gravity.CENTER_VERTICAL); c.addView(Fx.avatar(this, name, name, 42));
            LinearLayout x = new LinearLayout(this); x.setOrientation(LinearLayout.VERTICAL); x.setPadding(dp(11), 0, dp(6), 0); x.addView(Ui.text(this, name, 16, Glass.INK, true)); x.addView(Ui.text(this, !upi.isEmpty() ? upi : o.optBoolean("bank") ? "Bank account only" : "UPI and bank not added", 12, Glass.INK2, false)); c.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
            c.addView(Ui.text(this, "›", 20, Glass.SOFT, true)); c.setContentDescription("Send to " + name); c.setOnClickListener(q -> { startActivity(new Intent(this, MoreActivity.class).putExtra("mode", "payform").putExtra("name", name).putExtra("shot", true)); finish(); });
        }
    }
    private Bitmap waiting(int sample) { BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = sample; return BitmapFactory.decodeFile(ShareActivity.file(this).getPath(), o); }

    private String payId; private boolean withShot; private String kindNow = ""; private FrameLayout shotBox; private EditText rsBox, noteBox;
    private void payForm(Bundle b) {
        final String name = getIntent().getStringExtra("name"); payId = b != null && b.getString("payId") != null ? b.getString("payId") : java.util.UUID.randomUUID().toString(); withShot = b != null ? b.getBoolean("withShot") : getIntent().getBooleanExtra("shot", false);
        sub(Ui.at("d MMM, h:mm a", System.currentTimeMillis()));
        shotBox = new FrameLayout(this); LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2); sl.bottomMargin = dp(8); list.addView(shotBox, sl); shotView();
        head("Amount"); LinearLayout c = card(); rsBox = number(c, "₹ amount", ""); rsBox.setTextSize(28); rsBox.setBackground(null); rsBox.setSaveEnabled(false);
        head("What is it for?"); kindBox = new LinearLayout(this); kindBox.setOrientation(LinearLayout.VERTICAL); final LinearLayout k = kindBox; LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-1, -2); kl.bottomMargin = dp(6); list.addView(k, kl); kinds(k);
        head("Note (optional)"); c = card(); noteBox = new EditText(this); noteBox.setHint("e.g. For today's Choice trades"); noteBox.setHintTextColor(Skin.c(0xFF6B7A99)); noteBox.setTextColor(Skin.c(Glass.INK)); noteBox.setTextSize(15); noteBox.setBackground(null); noteBox.setSaveEnabled(false); noteBox.setFilters(new android.text.InputFilter[]{ new android.text.InputFilter.LengthFilter(200) }); noteBox.setContentDescription("Note"); c.addView(noteBox);
        final TextView s = button("Save and send to " + name, Glass.ACCENT, null); s.setOnClickListener(v -> savePay(s, name)); foot(s);
    }
    private LinearLayout kindBox; private JSONArray payList; private String salMonth = "", autoRs = "";
    /** Salary: which month, and total earning minus advance worked out; the rest is written as the amount. */
    private void salary(LinearLayout k) {
        final LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(16), dp(2), dp(16), dp(14)); c.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 20)); LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2); cl.topMargin = dp(10); k.addView(c, cl);
        if (payList == null) {
            TextView w = Ui.text(this, "Working out the salary…", 14, Glass.INK2, false); w.setPadding(0, dp(12), 0, 0); c.addView(w);
            Api.get(this, "/api/payouts?name=" + Api.enc(getIntent().getStringExtra("name")), new Api.Done<JSONObject>() {
                public void ok(JSONObject j) { if (isFinishing()) return; payList = j.optJSONArray("pays"); if (payList == null) payList = new JSONArray(); kinds(kindBox); }
                public void fail(Exception e) { w.setText("Could not load. Tap Salary again."); }
            }); return;
        }
        if (salMonth.isEmpty() && payList.length() > 0) salMonth = payList.optJSONObject(payList.length() > 1 && payList.optJSONObject(1).optInt("left") > 0 ? 1 : 0).optString("month"); // an unpaid finished month first
        LinearLayout ch = new LinearLayout(this); ch.setPadding(0, dp(12), 0, 0); if (payList.length() > 1) c.addView(ch); JSONObject p = null;
        for (int i = payList.length() - 1; i >= 0; i--) { final JSONObject o = payList.optJSONObject(i); boolean on = o.optString("month").equals(salMonth); if (on) p = o; TextView t = chip(month(o.optString("month")), on); t.setContentDescription("Salary of " + o.optString("month")); t.setOnClickListener(v -> { salMonth = o.optString("month"); kinds(kindBox); }); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.rightMargin = dp(8); ch.addView(t, l); }
        payBlock(c, p, false, false); if (p == null) return;
        String now = rsBox.getText().toString().trim(); if (now.isEmpty() || now.equals(autoRs)) { autoRs = p.optInt("left") > 0 ? String.valueOf(p.optInt("left")) : ""; rsBox.setText(autoRs); }
    }
    private void kinds(LinearLayout box) {
        box.removeAllViews(); LinearLayout k = new LinearLayout(this); box.addView(k, new LinearLayout.LayoutParams(-1, -2)); String[][] o = { { "funds", "Funds", "For users' trades. Added to his wallet." }, { "advance", "Advance", "His own money, before the salary." }, { "salary", "Salary", "Total earning minus advance." } };
        if (!kindNow.equals("salary") && !autoRs.isEmpty() && rsBox.getText().toString().trim().equals(autoRs)) { rsBox.setText(""); autoRs = ""; }
        for (int i = 0; i < 3; i++) {
            final String id = o[i][0]; boolean on = kindNow.equals(id); LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(11), dp(12), dp(8), dp(12)); c.setBackground(Ui.tile(this, on ? i == 0 ? 0xFF0B3A35 : i == 2 ? 0xFF1B3575 : 0xFF3A2C10 : Glass.CARD, on ? i == 0 ? 0xFF22B795 : i == 2 ? 0xFF5B92FF : 0xFFE2A03A : Glass.LINE, 18));
            c.addView(Ui.text(this, o[i][1], 15.5f, i == 0 ? FUNDS : i == 2 ? 0xFFA9C4FF : ADVANCE, true)); c.addView(Ui.text(this, o[i][2], 11, 0xFFB5C1DB, false)); c.setContentDescription("Type " + o[i][1]); c.setSelected(on); c.setOnClickListener(v -> { kindNow = id; kinds(box); });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -1, 1); if (i > 0) l.leftMargin = dp(8); k.addView(c, l);
        }
        if (kindNow.equals("salary")) salary(box);
    }
    private void shotView() {
        if (shotBox == null) return; shotBox.removeAllViews(); Bitmap b = withShot ? waiting(1) : null; if (b == null) withShot = false;
        View.OnClickListener pick = v -> { try { startActivityForResult(Intent.createChooser(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), "Payment screenshot"), SHOT); } catch (Exception e) { toast("Could not open the gallery"); } };
        if (b != null) { android.widget.ImageView v = new android.widget.ImageView(this); v.setImageBitmap(b); v.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER); v.setContentDescription("Payment screenshot"); v.setOnClickListener(pick); shotBox.addView(v, new FrameLayout.LayoutParams(-1, dp(230))); }
        else { TextView t = button("+  Add screenshot", 0, pick); t.setPadding(dp(10), dp(26), dp(10), dp(26)); shotBox.addView(t, new FrameLayout.LayoutParams(-1, -2)); }
    }
    private void savePay(TextView s, String name) {
        final int n = value(rsBox); if (n < 1) { toast("Enter the amount"); return; } if (kindNow.isEmpty()) { toast("Choose Funds, Advance or Salary"); return; } if (kindNow.equals("salary") && salMonth.isEmpty()) { toast("Wait for the month of the salary"); return; }
        final String note = noteBox.getText().toString(), kind = kindNow; final boolean photo = withShot; s.setEnabled(false); s.setText("Saving…");
        Api.IO.execute(() -> {
            String img = ""; boolean bad = false;
            if (photo) try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(ShareActivity.file(this)))) { byte[] d = new byte[(int) ShareActivity.file(this).length()]; in.readFully(d); img = Base64.encodeToString(d, Base64.NO_WRAP); } catch (Exception e) { bad = true; }
            final JSONObject o = body("id", payId, "name", name, "kind", kind, "amount", n, "note", note, "month", kind.equals("salary") ? salMonth : "", "imageBase64", img); final boolean no = bad;
            Api.MAIN.post(() -> {
                if (isFinishing()) return;
                if (no) { s.setEnabled(true); s.setText("Save and send to " + name); withShot = false; shotView(); toast("The screenshot is gone. Add it again"); return; }
                Api.post(this, "/api/payouts", o, new Api.Done<JSONObject>() {
                    public void ok(JSONObject j) { pays++; ShareActivity.file(MoreActivity.this).delete(); if (isFinishing()) return; toast("Saved and sent to " + name + " ✓"); if (getIntent().getBooleanExtra("shot", false)) startActivity(new Intent(MoreActivity.this, MoreActivity.class).putExtra("mode", "payof").putExtra("name", name)); finish(); }
                    public void fail(Exception e) { if (isFinishing()) return; s.setEnabled(true); s.setText("Save and send to " + name); if (e instanceof Api.Unauthorized) { startActivity(new Intent(MoreActivity.this, LoginActivity.class)); finish(); return; } toast("Not saved: " + e.getMessage()); }
                });
            });
        });
    }

    // ---------- transfer history ----------

    private void showHistory(JSONObject j) {
        list.removeAllViews();
        JSONArray t = j.optJSONArray("transfers");
        int n = t == null ? 0 : t.length();
        sub(n == 0 ? "" : n + " transfers");
        if (n == 0) { TextView e = Ui.text(this, "No transfers yet. Every transfer will show here: from whom, to whom, how many and when.", 14, Glass.INK2, false); e.setPadding(dp(2), dp(8), dp(2), 0); list.addView(e); }
        String last = "";
        for (int i = 0; i < n; i++) {
            JSONObject o = t.optJSONObject(i);
            long at = Ui.parse(o.optString("at")); String day = Ui.day(at);
            if (!day.equals(last)) { head(Ui.dayLabel(at)); last = day; }
            LinearLayout c = card();
            LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL);
            String f = o.optString("from"), to = o.optString("to");
            r.addView(who(f.isEmpty() ? "New users" : f, f), new LinearLayout.LayoutParams(0, -2, 1));
            View a = Glass.icon(this, "send", Glass.SOFT, 18); r.addView(a);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1); tl.leftMargin = dp(12);
            r.addView(who(to.isEmpty() ? "Nobody" : to, to), tl);
            c.addView(r);
            TextView b = Ui.text(this, o.optInt("chats") + " chats  ·  " + Ui.time(at), 14, Glass.INK, true); b.setPadding(0, dp(10), 0, 0); c.addView(b);
            TextView nm = Ui.text(this, o.optString("names"), 12, Glass.INK2, false); nm.setMaxLines(2); nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            nm.setOnClickListener(v -> nm.setMaxLines(nm.getMaxLines() == 2 ? 40 : 2));
            c.addView(nm);
        }
    }
    private View who(String shown, String name) {
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(Fx.avatar(this, name, shown, 34));
        TextView t = Ui.text(this, shown, 15, Glass.INK, true); t.setSingleLine(true); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setPadding(dp(8), 0, dp(4), 0);
        r.addView(t);
        return r;
    }

    // ---------- my photo ----------

    private static final int GALLERY = 11, CAMERA = 12;
    private Uri shot;

    private void profile() {
        list.removeAllViews(); list.setGravity(Gravity.CENTER_HORIZONTAL);
        String me = Api.memberName(this).trim(), shown = me.isEmpty() ? "Admin" : me;
        FrameLayout a = Fx.avatar(this, Fx.mine(this), shown, 150);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(dp(150), dp(150)); al.topMargin = dp(18); al.gravity = Gravity.CENTER_HORIZONTAL;
        list.addView(a, al);
        TextView n = Ui.text(this, shown, 22, Glass.INK, true); n.setGravity(Gravity.CENTER); n.setPadding(0, dp(14), 0, dp(22));
        list.addView(n, new LinearLayout.LayoutParams(-1, -2));
        row(button("Gallery", Glass.ACCENT, v -> { try { startActivityForResult(Intent.createChooser(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), "Choose a photo"), GALLERY); } catch (Exception e) { toast("Could not open the gallery"); } }),
            button("Camera", Glass.ACCENT, v -> camera()));
        if (a.getChildCount() > 1) row(button("Remove photo", 0, v -> new AlertDialog.Builder(this).setMessage("Remove your photo?").setNegativeButton("No", null).setPositiveButton("Yes", (d, w) -> save("")).show()));
        if (Mine.agent(this)) { if (pay == null) { pay = new LinearLayout(this); pay.setOrientation(LinearLayout.VERTICAL); } LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2); pl.bottomMargin = dp(12); list.addView(pay, pl); }
        row(button("Log out", 0, v -> new AlertDialog.Builder(this).setMessage("Log out?").setNegativeButton("No", null).setPositiveButton("Yes", (d, w) -> {
            Api.clearSession(this); startActivity(new Intent(this, LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)); finish();
        }).show()));
    }
    private void camera() {
        try {
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE); shot = null;
            if (android.os.Build.VERSION.SDK_INT >= 29) { ContentValues v = new ContentValues(); v.put(MediaStore.Images.Media.DISPLAY_NAME, "team_photo_" + System.currentTimeMillis() + ".jpg"); v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg"); shot = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v); }
            if (shot != null) i.putExtra(MediaStore.EXTRA_OUTPUT, shot).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(i, CAMERA);
        } catch (Exception e) { dropShot(); toast("Could not open the camera"); }
    }
    private void dropShot() { if (shot != null) { try { getContentResolver().delete(shot, null, null); } catch (Exception ignored) { } shot = null; } }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); if (payId != null) { b.putString("payId", payId); b.putBoolean("withShot", withShot); } if (shot != null) b.putString("shot", shot.toString()); }
    @Override protected void onRestoreInstanceState(Bundle b) { super.onRestoreInstanceState(b); if (b.getString("shot") != null) shot = Uri.parse(b.getString("shot")); }

    @Override protected void onActivityResult(int req, int res, Intent d) {
        super.onActivityResult(req, res, d);
        if (req == SHOT) { if (res == RESULT_OK && d != null && d.getData() != null) { final Uri p = d.getData(); Api.IO.execute(() -> { try { ShareActivity.copy(this, p); Api.MAIN.post(() -> { if (!isFinishing()) { withShot = true; shotView(); } }); } catch (Exception | OutOfMemoryError e) { Api.MAIN.post(() -> toast("Could not open the photo")); } }); } return; }
        if (res != RESULT_OK) { if (req == CAMERA) dropShot(); return; }
        final Uri u = req == GALLERY ? (d == null ? null : d.getData()) : shot;
        final Bitmap small = req == CAMERA && u == null && d != null && d.getExtras() != null ? (Bitmap) d.getExtras().get("data") : null;
        if (u == null && small == null) return;
        Api.IO.execute(() -> {
            try {
                Bitmap b = small == null ? load(u) : small;
                Api.MAIN.post(() -> { if (req == CAMERA) dropShot(); if (!isFinishing()) crop(b); });
            } catch (Exception e) { Api.MAIN.post(() -> { if (req == CAMERA) dropShot(); toast("Could not open the photo"); }); }
        });
    }
    private Bitmap load(Uri u) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(in, null, o); }
        int s = 1; while (Math.min(o.outWidth, o.outHeight) / (s * 2) >= 700) s *= 2;
        o = new BitmapFactory.Options(); o.inSampleSize = s;
        Bitmap b; try (InputStream in = getContentResolver().openInputStream(u)) { b = BitmapFactory.decodeStream(in, null, o); }
        if (b == null) throw new Exception("no image");
        int turn = 0;
        try (InputStream in = getContentResolver().openInputStream(u)) {
            int r = new android.media.ExifInterface(in).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1);
            turn = r == 6 ? 90 : r == 3 ? 180 : r == 8 ? 270 : 0;
        } catch (Exception ignored) { }
        if (turn == 0) return b;
        Matrix m = new Matrix(); m.postRotate(turn);
        return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
    }
    private void crop(Bitmap b) {
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(18), dp(14), dp(18), 0);
        Crop c = new Crop(this, b);
        box.addView(c, new LinearLayout.LayoutParams(-1, dp(280)));
        TextView t = Ui.text(this, "Drag to move, pinch to zoom", 12, Glass.INK2, false); t.setGravity(Gravity.CENTER); t.setPadding(0, dp(8), 0, 0); box.addView(t);
        new AlertDialog.Builder(this).setTitle("Set photo").setView(box).setNegativeButton("Cancel", null).setPositiveButton("Save", (d, w) -> {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            c.result(320).compress(Bitmap.CompressFormat.JPEG, 85, o);
            save(Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP));
        }).show();
    }
    private void save(String b64) {
        sub("Saving…");
        try { Api.post(this, "/api/photo", new JSONObject().put("imageBase64", b64), answer(j -> { sub(""); Fx.versions(this, j.optJSONObject("photos")); profile(); toast(b64.isEmpty() ? "Photo removed ✓" : "Photo saved ✓"); })); } catch (Exception ignored) { }
    }

    /** Round crop: move with a finger, zoom with two; the circle is always full. */
    static final class Crop extends View {
        private final Bitmap b; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); private final Path hole = new Path();
        private float scale, least, x, y, lx, ly; private final ScaleGestureDetector zoom;
        Crop(Context c, Bitmap b) {
            super(c); this.b = b;
            zoom = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector d) { float n = Math.max(least, Math.min(least * 6, scale * d.getScaleFactor())), k = n / scale; x = cx() - (cx() - x) * k; y = cy() - (cy() - y) * k; scale = n; fit(); return true; }
            });
        }
        private float cx() { return getWidth() / 2f; } private float cy() { return getHeight() / 2f; }
        private float r() { return Math.min(getWidth(), getHeight()) / 2f - Ui.dp(getContext(), 4); }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { least = scale = 2 * r() / Math.min(b.getWidth(), b.getHeight()); x = cx() - b.getWidth() * scale / 2; y = cy() - b.getHeight() * scale / 2; hole.reset(); hole.addRect(0, 0, w, h, Path.Direction.CW); hole.addCircle(cx(), cy(), r(), Path.Direction.CCW); }
        private void fit() { float r = r(); x = Math.min(cx() - r, Math.max(cx() + r - b.getWidth() * scale, x)); y = Math.min(cy() - r, Math.max(cy() + r - b.getHeight() * scale, y)); invalidate(); }
        @Override public boolean onTouchEvent(MotionEvent e) {
            zoom.onTouchEvent(e);
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_MOVE && !zoom.isInProgress() && e.getPointerCount() == 1) { x += e.getX() - lx; y += e.getY() - ly; fit(); }
            int i = a == MotionEvent.ACTION_POINTER_UP && e.getActionIndex() == 0 && e.getPointerCount() > 1 ? 1 : 0;
            lx = e.getX(i); ly = e.getY(i);
            getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        }
        private Matrix m() { Matrix m = new Matrix(); m.setScale(scale, scale); m.postTranslate(x, y); return m; }
        @Override protected void onDraw(Canvas c) { c.save(); c.clipRect(0, 0, getWidth(), getHeight()); p.setColor(Skin.c(0xFF000000)); c.drawBitmap(b, m(), p); p.setColor(Skin.c(0xCC0E1424)); c.drawPath(hole, p); c.restore(); }
        Bitmap result(int size) {
            Bitmap o = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(o); c.drawColor(0xFFFFFFFF);
            Matrix m = m(); m.postTranslate(-(cx() - r()), -(cy() - r())); float k = size / (2 * r()); m.postScale(k, k); p.setColor(Skin.c(0xFF000000)); c.drawBitmap(b, m, p);
            return o;
        }
    }
}

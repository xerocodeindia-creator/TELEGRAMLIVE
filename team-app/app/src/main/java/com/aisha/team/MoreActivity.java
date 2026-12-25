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
    @Override protected void onResume() { super.onResume(); look(); if (mode != null && mode.equals("agents")) { Api.MAIN.removeCallbacks(again); Api.MAIN.postDelayed(again, 10000); } }
    @Override protected void onPause() { super.onPause(); Api.MAIN.removeCallbacks(again); }
    /** All agents: looks again by itself every 10 seconds while open. */
    private final Runnable again = new Runnable() { public void run() { Api.get(MoreActivity.this, "/api/admin/agents", new Api.Done<JSONObject>() { public void ok(JSONObject j) { if (!isFinishing()) showAgents(j); } public void fail(Exception e) { } }); Api.MAIN.postDelayed(this, 10000); } };
    @Override public void finish() { super.finish(); Fx.out(this); }

    @Override protected void onCreate(Bundle b) {
        int th = getResources().getIdentifier("GlassTheme", "style", getPackageName()); if (th != 0) setTheme(th);
        look();
        super.onCreate(b);
        mode = String.valueOf(getIntent().getStringExtra("mode"));
        if (!Api.hasSession(this) || (!mode.equals("profile") && !Api.isMaster(this))) { startActivity(new Intent(this, LoginActivity.class)); finish(); return; }
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Glass.NAVY);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(14), dp(16), dp(12));
        View back = Glass.circle(this, "a_back", Glass.RAISED, Glass.INK, 44);
        back.setContentDescription("Back"); back.setOnClickListener(v -> finish());
        top.addView(back);
        LinearLayout tc = new LinearLayout(this);
        tc.setOrientation(LinearLayout.VERTICAL); tc.setPadding(dp(12), 0, 0, 0);
        tc.addView(Ui.text(this, mode.equals("profile") ? "My photo" : mode.equals("compare") ? "Account open" : mode.equals("alerts") ? "Alerts" : mode.equals("agents") ? "All agents" : "Transfer history", 21, Glass.INK, true));
        sub = Ui.text(this, "", 13, Glass.INK2, false); sub.setVisibility(View.GONE);
        tc.addView(sub);
        top.addView(tc, new LinearLayout.LayoutParams(0, -2, 1));
        if (!mode.equals("profile")) {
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
        if (mode.equals("profile")) profile(); else reload();
    }

    private void sub(String s) { sub.setText(s); sub.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE); }
    private interface Go { void run(JSONObject j); }
    private Api.Done<JSONObject> answer(Go go) {
        return new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (isFinishing()) return; if (turn != null) Fx.stop(turn); go.run(j); }
            public void fail(Exception e) {
                if (isFinishing()) return; if (turn != null) Fx.stop(turn);
                if (e instanceof Api.Unauthorized) { startActivity(new Intent(MoreActivity.this, LoginActivity.class)); finish(); return; }
                sub("Could not load. Press refresh."); toast("Nahi hua: " + e.getMessage());
            }
        };
    }
    private void reload() {
        if (turn != null) Fx.spin(turn);
        if (mode.equals("compare")) Api.get(this, "/api/admin/compare?at=" + at + "&days=" + days, answer(this::showCompare));
        else if (mode.equals("alerts")) { if (list.getChildCount() == 0 && Alerts.last(this).has("set")) showAlerts(Alerts.last(this)); Api.get(this, "/api/admin/alerts", answer(j -> { Alerts.got(this, j); Alerts.read(this); showAlerts(j); })); }
        else if (mode.equals("agents")) Api.get(this, "/api/admin/agents", answer(this::showAgents));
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
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
            row(button("Phone par notification chalu karo", 0xFFB7791F, v -> requestPermissions(new String[]{ "android.permission.POST_NOTIFICATIONS" }, 5)));
        LinearLayout c = card();
        c.addView(toggle("Goal complete", "Din ka goal poora hote hi", "goal", true));
        c.addView(toggle("Link target complete", "Upstox ke kisi link ka target poora hote hi", "links", true));
        c.addView(toggle("Telegram par bhi bhejo", "Yahi alerts aapke Telegram par bhi", "telegram", false));
        head("Time alerts");
        JSONArray t = set.optJSONArray("timed");
        for (int i = 0; t != null && i < t.length(); i++) {
            final int k = i; JSONObject o = t.optJSONObject(i);
            LinearLayout r = card(); r.setOrientation(LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout x = new LinearLayout(this); x.setOrientation(LinearLayout.VERTICAL);
            x.addView(Ui.text(this, clock(o.optString("time")), 20, Glass.INK, true));
            String what = o.optString("text");
            x.addView(Ui.text(this, (what.isEmpty() ? "Accounts batao" : what) + (o.optBoolean("daily", true) ? "  ·  roz" : "  ·  sirf ek baar"), 13, Glass.INK2, false));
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
        if (log != null && log.length() > 0) head("Abhi tak ke alerts");
        for (int i = 0; log != null && i < Math.min(20, log.length()); i++) {
            JSONObject o = log.optJSONObject(i);
            LinearLayout r = card();
            r.addView(Ui.text(this, o.optString("title"), 15, Glass.INK, true));
            r.addView(Ui.text(this, o.optString("text"), 13, Glass.INK, false));
            r.addView(Ui.text(this, Ui.at("d MMM, h:mm a", o.optLong("t")), 12, Glass.INK2, false));
        }
    }
    @Override public void onRequestPermissionsResult(int q, String[] p, int[] r) { if (mode.equals("alerts")) showAlerts(Alerts.last(this)); }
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
            EditText e = new EditText(this); e.setHint("Kya likha aaye? (khali chhod sakte ho)"); e.setHintTextColor(Glass.INK2); e.setTextColor(Glass.INK); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            CheckBox c = new CheckBox(this); c.setText("Accounts ka count bhi batao"); c.setChecked(true);
            CheckBox d = new CheckBox(this); d.setText("Roz isi time par"); d.setChecked(true);
            b.addView(e, new LinearLayout.LayoutParams(-1, -2)); b.addView(c); b.addView(d);
            String t = String.format(java.util.Locale.US, "%02d:%02d", h, m);
            new AlertDialog.Builder(this).setTitle(clock(t) + " ka alert").setView(b).setNegativeButton("Cancel", null).setPositiveButton("Save", (x, w) -> {
                JSONArray n = set.optJSONArray("timed") == null ? new JSONArray() : set.optJSONArray("timed");
                try { n.put(new JSONObject().put("time", t).put("text", e.getText().toString().trim()).put("count", c.isChecked()).put("daily", d.isChecked()).put("on", true).put("day", day(h, m))); } catch (Exception ignored) { }
                put("timed", n);
            }).show();
        }, k.get(Calendar.HOUR_OF_DAY), k.get(Calendar.MINUTE), false).show();
    }
    /** A one-time alert for a time already gone today is meant for tomorrow. */
    private static String day(int h, int m) { long now = System.currentTimeMillis(); String t = String.format(java.util.Locale.US, "%02d:%02d", h, m); return Ui.day(Ui.at("HH:mm", now).compareTo(t) > 0 ? now + 86400000L : now); }

    // ---------- all agents ----------

    private final java.util.Set<String> opened = new java.util.HashSet<>();

    static String ago(long last, long now) {
        long m = Math.max(1, (now - last) / 60000);
        String day = Ui.day(last), t = Ui.time(last);
        if (m < 60) return "Last seen " + m + " min ago";
        if (day.equals(Ui.day(now))) return "Last seen today " + t;
        if (day.equals(Ui.day(now - 86400000L))) return "Last seen yesterday " + t;
        return "Last seen " + Ui.at("d MMM", last) + ", " + t;
    }
    static String span(int min) { return min < 60 ? min + " min" : min / 60 + "h " + (min % 60) + "m"; }

    private void showAgents(JSONObject j) {
        if (j.optJSONObject("photos") != null) Fx.versions(this, j.optJSONObject("photos"));
        JSONArray a = j.optJSONArray("agents"); long now = j.optLong("now", System.currentTimeMillis());
        int n = a == null ? 0 : a.length(), on = 0;
        for (int i = 0; i < n; i++) if (a.optJSONObject(i).optBoolean("online")) on++;
        sub(on + " online  ·  " + n + " agents");
        list.removeAllViews();
        for (int i = 0; i < n; i++) {
            JSONObject o = a.optJSONObject(i);
            String name = o.optString("name"); boolean live = o.optBoolean("online"); long last = o.optLong("last");
            LinearLayout c = card();
            LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout f = Fx.avatar(this, name, name, 48);
            View d = new View(this); android.graphics.drawable.GradientDrawable g = Ui.round(live ? 0xFF3DDC84 : 0xFF5E6C8A, dp(8)); g.setStroke(dp(2.5f), Glass.CARD); d.setBackground(g);
            f.addView(d, new FrameLayout.LayoutParams(dp(15), dp(15), Gravity.END | Gravity.BOTTOM));
            r.addView(f);
            LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(dp(12), 0, dp(6), 0);
            TextView nm = Ui.text(this, name, 16, Glass.INK, true); nm.setSingleLine(true); nm.setEllipsize(android.text.TextUtils.TruncateAt.END); t.addView(nm);
            t.addView(Ui.text(this, live ? "Online" : last > 0 ? ago(last, now) : o.optLong("login") > 0 ? "Last login " + Ui.at("d MMM, h:mm a", o.optLong("login")) : "Not logged in yet", 13, live ? 0xFF5BE3A8 : Glass.INK2, live));
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout w = new LinearLayout(this); w.setOrientation(LinearLayout.VERTICAL); w.setGravity(Gravity.END);
            if (o.optBoolean("off")) w.addView(Ui.text(this, "ID off", 13, 0xFFFF9DBB, true));
            else { w.addView(Ui.text(this, "Today", 12, Glass.INK2, false)); w.addView(Ui.text(this, span(o.optInt("minutes")), 16, Glass.INK, true)); }
            r.addView(w);
            c.addView(r);
            JSONArray times = o.optJSONArray("times");
            if (times == null || times.length() == 0) continue;
            LinearLayout all = new LinearLayout(this); all.setOrientation(LinearLayout.VERTICAL); all.setPadding(dp(60), dp(10), 0, 0);
            for (int k = times.length() - 1; k >= 0; k--) {
                JSONArray x = times.optJSONArray(k); long s = x.optLong(0), e = x.optLong(1); boolean still = live && k == times.length() - 1;
                all.addView(Ui.text(this, Ui.time(s) + "  –  " + (still ? "now" : Ui.time(e)), 13, still ? 0xFF5BE3A8 : Glass.INK, false));
            }
            all.setVisibility(opened.contains(name) ? View.VISIBLE : View.GONE);
            c.addView(all);
            c.setContentDescription("Times of " + name);
            c.setOnClickListener(v -> { if (!opened.remove(name)) opened.add(name); all.setVisibility(opened.contains(name) ? View.VISIBLE : View.GONE); });
        }
        TextView tip = Ui.text(this, "Naam dabao, aaj kab-kab online tha wo dikhega.", 12, Glass.INK2, false); tip.setPadding(dp(4), dp(4), 0, 0);
        list.addView(tip);
    }

    // ---------- transfer history ----------

    private void showHistory(JSONObject j) {
        list.removeAllViews();
        JSONArray t = j.optJSONArray("transfers");
        int n = t == null ? 0 : t.length();
        sub(n == 0 ? "" : n + " transfers");
        if (n == 0) { TextView e = Ui.text(this, "Abhi koi transfer nahi hua. Aaj se har transfer yahan dikhega: kiske chats, kisko, kitne aur kab.", 14, Glass.INK2, false); e.setPadding(dp(2), dp(8), dp(2), 0); list.addView(e); }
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
        row(button("Gallery", Glass.ACCENT, v -> { try { startActivityForResult(Intent.createChooser(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), "Choose a photo"), GALLERY); } catch (Exception e) { toast("Gallery nahi khuli"); } }),
            button("Camera", Glass.ACCENT, v -> camera()));
        if (a.getChildCount() > 1) row(button("Remove photo", 0, v -> new AlertDialog.Builder(this).setMessage("Remove your photo?").setNegativeButton("No", null).setPositiveButton("Yes", (d, w) -> save("")).show()));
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
        } catch (Exception e) { dropShot(); toast("Camera nahi khula"); }
    }
    private void dropShot() { if (shot != null) { try { getContentResolver().delete(shot, null, null); } catch (Exception ignored) { } shot = null; } }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); if (shot != null) b.putString("shot", shot.toString()); }
    @Override protected void onRestoreInstanceState(Bundle b) { super.onRestoreInstanceState(b); if (b.getString("shot") != null) shot = Uri.parse(b.getString("shot")); }

    @Override protected void onActivityResult(int req, int res, Intent d) {
        super.onActivityResult(req, res, d);
        if (res != RESULT_OK) { if (req == CAMERA) dropShot(); return; }
        final Uri u = req == GALLERY ? (d == null ? null : d.getData()) : shot;
        final Bitmap small = req == CAMERA && u == null && d != null && d.getExtras() != null ? (Bitmap) d.getExtras().get("data") : null;
        if (u == null && small == null) return;
        Api.IO.execute(() -> {
            try {
                Bitmap b = small == null ? load(u) : small;
                Api.MAIN.post(() -> { if (req == CAMERA) dropShot(); if (!isFinishing()) crop(b); });
            } catch (Exception e) { Api.MAIN.post(() -> { if (req == CAMERA) dropShot(); toast("Photo nahi khuli"); }); }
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
        TextView t = Ui.text(this, "Ungli se khisko, do ungli se zoom karo", 12, Glass.INK2, false); t.setGravity(Gravity.CENTER); t.setPadding(0, dp(8), 0, 0); box.addView(t);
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
        @Override protected void onDraw(Canvas c) { c.save(); c.clipRect(0, 0, getWidth(), getHeight()); p.setColor(0xFF000000); c.drawBitmap(b, m(), p); p.setColor(0xCC0E1424); c.drawPath(hole, p); c.restore(); }
        Bitmap result(int size) {
            Bitmap o = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(o); c.drawColor(0xFFFFFFFF);
            Matrix m = m(); m.postTranslate(-(cx() - r()), -(cy() - r())); float k = size / (2 * r()); m.postScale(k, k); p.setColor(0xFF000000); c.drawBitmap(b, m, p);
            return o;
        }
    }
}

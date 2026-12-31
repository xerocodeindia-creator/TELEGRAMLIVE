package com.aisha.team;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** ASHISH TEAM v8.6 (1 Jan 2027): the profile of an agent or a telecaller. One clear page, and behind its rows a page each: my earnings (chart
 *  and dates), history (every trade), received from the admin, bank and UPI, duty. page = which of them. */
public final class MeActivity extends Page {
    private String page; private JSONObject me, sum, bank; private boolean caller, locked;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Api.hasSession(this) || Api.isMaster(this)) { login(); return; }
        page = getIntent().getStringExtra("page"); if (page == null) page = "me"; caller = Api.isCaller(this);
        day = page.equals("me") ? getSharedPreferences("aisha_team", MODE_PRIVATE).getInt("me_total", 3) : page.equals("earn") ? getIntent().getIntExtra("day", 3) : 3;
        if (day == 5) { android.content.SharedPreferences p = getSharedPreferences("aisha_team", MODE_PRIVATE); from = getIntent().hasExtra("from") ? getIntent().getStringExtra("from") : p.getString("me_from", ""); to = getIntent().hasExtra("to") ? getIntent().getStringExtra("to") : p.getString("me_to", ""); if (from.isEmpty() || to.isEmpty()) day = 3; }
        shell(page.equals("me") ? "My profile" : page.equals("earn") ? "My earnings" : page.equals("history") ? "History" : page.equals("received") ? "Received" : page.equals("bank") ? "Bank and UPI" : page.equals("pays") ? "Payments to users" : "Duty and break", true);
        if (page.equals("me")) round("a_logout", "Log out", v -> ask("Log out?", "Yes", () -> { Api.clearSession(this); login(); })); else refresh(this::load);
        if (page.equals("bank")) sub("The admin pays you here");
        if (page.equals("me")) paint();
    }
    @Override protected void onResume() { super.onResume(); if (page == null || isFinishing()) return; if (locked && !page.equals("me") && Api.earnPin.isEmpty()) { finish(); return; } load(); }
    /** The profile is closed: the earnings are hidden again. */
    @Override protected void onDestroy() { if ("me".equals(page) && isFinishing()) Api.earnPin = ""; super.onDestroy(); }
    private void open(String p) { go(new Intent(this, MeActivity.class).putExtra("page", p)); }

    private void load() {
        spin();
        if (page.equals("bank")) { Api.get(this, "/api/bank", answer(j -> { bank = j.optJSONObject("bank"); banks(); })); return; }
        if (page.equals("received")) { Api.get(this, "/api/payouts?" + dates(), answer(this::received)); return; }
        if (page.equals("duty") || page.equals("pays")) { Api.get(this, "/api/earnings", answer(j -> { me = j; if (page.equals("duty")) duty(); else pays(); })); return; }
        if (page.equals("me")) {
            Api.get(this, "/api/earnings", answer(j -> { me = j; locked = j.optBoolean("locked"); paint(); }));
            Api.get(this, "/api/bank", answer(j -> { bank = j.optJSONObject("bank") == null ? new JSONObject() : j.optJSONObject("bank"); paint(); }));
        }
        Api.get(this, "/api/earnings?" + dates(), answer(j -> { if (page.equals("me")) { sum = j; paint(); return; } if (j.optBoolean("locked")) { locked = true; code(); return; } sum = j; if (!Api.earnPin.isEmpty()) locked = true; if (page.equals("earn")) earnings(); else history(); }));
    }
    @Override void failed(Exception e) { if (sum == null && !page.equals("me")) { list.removeAllViews(); tip("Could not load. Press refresh."); } }

    // ---------- the page ----------

    private void paint() {
        list.removeAllViews(); String name = Api.memberName(this).trim();
        LinearLayout r = line(); r.setPadding(0, dp(2), 0, dp(16)); FrameLayout f = new FrameLayout(this); f.addView(Fx.avatar(this, name, name, 72), new FrameLayout.LayoutParams(dp(72), dp(72)));
        LinearLayout cam = new LinearLayout(this); cam.setGravity(Gravity.CENTER); cam.setBackground(Ui.round(Glass.ACCENT, dp(14))); cam.addView(Glass.icon(this, "camera", WHITE, 15)); FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.END | Gravity.BOTTOM); f.addView(cam, cl);
        f.setContentDescription("Change my photo"); f.setOnClickListener(v -> go(new Intent(this, MoreActivity.class).putExtra("mode", "profile"))); r.addView(f, new LinearLayout.LayoutParams(dp(76), dp(76)));
        LinearLayout t = col(); t.setPadding(dp(14), 0, dp(8), 0); t.addView(one(name, 21, Glass.INK, true)); t.addView(one(caller ? "Telecaller, ASHISH TEAM" : "Agent, ASHISH TEAM", 13, Glass.INK2, false)); r.addView(t, part()); r.addView(tag("●  Online", GREEN, 0xFF0F3A2C)); list.addView(r);
        hero();
        head("Money"); LinearLayout g = group();
        item(g, square("bars", GREEN, 42), "My earnings", "Chart and date by date", null, v -> safe(() -> open("earn")));
        item(g, square("history", 0xFF8DB4FF, 42), "History", "Every trade and cut", null, v -> safe(() -> open("history")));
        item(g, square("download", AMBER, 42), "Received from admin", caller ? "Advance and salary" : "Funds, advance and salary", null, v -> open("received"));
        head("Get paid on"); LinearLayout w = new LinearLayout(this); w.addView(way("bank", "Bank account", bank == null ? null : bank.optString("account").isEmpty() ? "" : bank.optString("account")), part()); LinearLayout.LayoutParams ul = part(); ul.leftMargin = dp(10); w.addView(way("mobile", "UPI ID", bank == null ? null : bank.optString("upi")), ul); list.addView(w, wide(12));
        head("Work"); g = group();
        if (caller) { item(g, square("a_phone", 0xFFC9A3FF, 42), "My calls", "Calls, talked and trades by date", null, v -> go(new Intent(this, CallerActivity.class).putExtra("page", "report"))); return; }
        JSONObject d = me == null ? null : me.optJSONObject("duty"); long now = System.currentTimeMillis(); Duty.Day x = Duty.day(d, now); JSONObject br = d == null ? null : d.optJSONObject("break"); String st = br == null ? "" : br.optString("status");
        item(g, square("clock", 0xFFC9A3FF, 42), "Duty and break", d == null ? "Loading…" : st.equals("pending") && now - br.optLong("asked") < 3600000L ? "Break asked, waiting for the admin" : st.equals("accepted") && br.optLong("until") > now ? "On a break till " + Ui.time(br.optLong("until")) : !x.on ? "No duty today" : now >= x.end ? "Duty is over for today" : "On duty till " + Ui.time(x.end), null, v -> open("duty"));
        item(g, square("wallet", GREEN, 42), "My wallet", "Money for users", null, v -> go(new Intent(this, MoreActivity.class).putExtra("mode", "mywallet")));
        JSONObject u = me == null ? null : me.optJSONObject("upi"); item(g, square("send", 0xFF8DB4FF, 42), "Payments to users", "UPI payments today: " + Mine.upiText(u), null, v -> open("pays"));
    }
    private View way(String icon, String name, String now) {
        LinearLayout c = col(); c.setPadding(dp(15), dp(13), dp(13), dp(13)); c.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 20)); LinearLayout r = line(); r.addView(Glass.icon(this, icon, 0xFF8DB4FF, 22)); r.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        boolean have = now != null && !now.isEmpty(); if (now != null) r.addView(have ? tag("Added", GREEN, 0xFF0F3A2C) : tag("Add", AMBER, 0xFF3E2E0C)); c.addView(r);
        TextView t = one(name, 15, Glass.INK, true); t.setPadding(0, dp(9), 0, 0); c.addView(t); c.addView(one(now == null ? "Loading…" : have ? now : "Not added", 13, Glass.INK2, false));
        c.setContentDescription(name); c.setOnClickListener(v -> open("bank")); return c;
    }
    /** Today first, the total of the chosen days below it. */
    private void hero() {
        LinearLayout c = col(); c.setPadding(dp(18), dp(16), dp(18), dp(16)); c.setBackground(Ui.vgrad(this, 0xFF2A5CE0, 0xFF16307F, 0xFF5B92FF, 22)); list.addView(c, wide(14)); final int pale = 0xFFD6E4FF; boolean shut = me != null && me.optBoolean("locked");
        c.addView(Ui.text(this, "Today's earning", 14, pale, false));
        if (shut) {
            LinearLayout r = line(); r.addView(Ui.text(this, "₹ ••••", 34, WHITE, true), part()); r.addView(Glass.icon(this, "lock", WHITE, 26)); c.addView(r); TextView t = Ui.text(this, "Tap and enter the password to see it", 13, pale, false); t.setPadding(0, dp(4), 0, 0); c.addView(t); c.setContentDescription("Show my earnings"); c.setOnClickListener(v -> code()); return;
        }
        JSONObject d = me == null ? null : me.optJSONObject("today"); LinearLayout r = line(); TextView n = Ui.text(this, d == null ? "…" : rs(d.optInt("made") - d.optInt("cut")), 38, WHITE, true); n.setIncludeFontPadding(false); r.addView(n, part());
        if (d != null) { LinearLayout e = col(); TextView a = Ui.text(this, num(d.optInt("trades")) + (d.optInt("trades") == 1 ? " trade" : " trades"), 15, WHITE, true); a.setGravity(Gravity.END); e.addView(a); if (d.optInt("cut") > 0) { TextView x = Ui.text(this, "Cut " + rs(d.optInt("cut")), 12, 0xFFFFD0DE, true); x.setGravity(Gravity.END); e.addView(x); } r.addView(e); } c.addView(r);
        View l = new View(this); l.setBackgroundColor(0x40FFFFFF); LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))); ll.topMargin = dp(13); ll.bottomMargin = dp(12); c.addView(l, ll);
        JSONObject p = sum == null || sum.optBoolean("locked") ? null : sum.optJSONObject("p"); int net = p == null ? 0 : p.optInt("made") - p.optInt("cut");
        r = line(); LinearLayout f = col(); f.addView(one("Total, " + when(), 13, pale, false)); f.addView(one(p == null ? "…" : rs(net), 23, WHITE, true)); r.addView(f, part());
        TextView k = Ui.text(this, "Customize  ▾", 14, WHITE, true); k.setPadding(dp(14), dp(9), dp(14), dp(8)); k.setBackground(Ui.tile(this, 0x26FFFFFF, 0x59FFFFFF, 14)); k.setContentDescription("Choose the days of the total"); r.addView(k); c.addView(r);
        k.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Total of which days?").setItems(PERIOD, (x, i) -> pick(i, () -> { sum = null; getSharedPreferences("aisha_team", MODE_PRIVATE).edit().putInt("me_total", day).putString("me_from", from).putString("me_to", to).apply(); paint(); Api.get(this, "/api/earnings?" + dates(), answer(j -> { sum = j; paint(); })); })).setNegativeButton("Cancel", null).show());
        if (p != null) {
            boolean whole = day == 3 || day == 4; r = line(); r.setPadding(0, dp(10), 0, 0); r.addView(fact("Trades", num(p.optInt("trades")), WHITE, 16), part()); r.addView(fact("Advance", rs(sum.optInt("advance")), WHITE, 16), part());
            r.addView(whole ? fact("Left to get", rs(net - sum.optInt("advance") - sum.optInt("salary")), WHITE, 16) : fact("Cut", rs(p.optInt("cut")), WHITE, 16), part()); c.addView(r);
        }
        c.setContentDescription("Today's earning"); c.setOnClickListener(v -> go(new Intent(this, MeActivity.class).putExtra("page", "earn").putExtra("day", day).putExtra("from", from).putExtra("to", to)));
    }

    // ---------- the password of the one ID that hides its earnings ----------

    private Runnable after;
    private void safe(Runnable go) { if (me != null && me.optBoolean("locked")) { after = go; code(); } else go.run(); }
    private boolean asking;
    private void code() {
        if (asking) return; asking = true; final Sheet s = sheet("lock", "Enter the password", "4 digits, to see the earnings"); s.d.setOnDismissListener(d -> { asking = false; if (!page.equals("me") && sum == null && !isFinishing()) finish(); });
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER); final TextView[] box = new TextView[4]; for (int i = 0; i < 4; i++) { box[i] = Ui.text(this, "", 14, WHITE, true); box[i].setGravity(Gravity.CENTER); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(50), dp(52)); l.leftMargin = dp(i > 0 ? 13 : 0); r.addView(box[i], l); } s.b.addView(r, wide(6));
        final TextView say = Ui.text(this, " ", 13, RED, true); say.setGravity(Gravity.CENTER); s.b.addView(say, wide(8)); final StringBuilder in = new StringBuilder(); final boolean[] wait = { false };
        final Runnable paint = () -> { for (int i = 0; i < 4; i++) { boolean on = i < in.length(); box[i].setText(on ? "●" : ""); box[i].setBackground(Ui.tile(this, on ? 0xFF16244A : 0xFF0A1024, on ? 0xFF8DB4FF : 0xFF35509A, 15)); } }; paint.run();
        String[] keys = { "1", "2", "3", "4", "5", "6", "7", "8", "9", "Cancel", "0", "⌫" };
        for (int i = 0; i < 12; i += 3) {
            LinearLayout k = new LinearLayout(this); for (int x = i; x < i + 3; x++) {
                final String q = keys[x]; final boolean digit = q.length() == 1 && Character.isDigit(q.charAt(0)); TextView t = Ui.text(this, q, digit ? 21 : q.equals("Cancel") ? 14 : 20, digit ? WHITE : SOFT, digit); t.setGravity(Gravity.CENTER); t.setContentDescription(digit ? "Digit " + q : q.equals("Cancel") ? "Cancel" : "Remove digit"); if (digit) t.setBackground(Ui.vgrad(this, 0xFF1D2B59, 0xFF141E40, 0xFF33498A, 16));
                t.setOnClickListener(v -> {
                    if (wait[0]) return; if (q.equals("Cancel")) { after = null; s.d.dismiss(); return; } if (!digit) { if (in.length() > 0) in.setLength(in.length() - 1); paint.run(); return; } if (in.length() >= 4) return; in.append(q); say.setText(" "); paint.run(); if (in.length() < 4) return;
                    wait[0] = true; Api.earnPin = in.toString();
                    Api.get(this, "/api/earnings", new Api.Done<JSONObject>() {
                        public void ok(JSONObject j) { if (isFinishing()) return; me = j; sum = page.equals("me") ? null : sum; Runnable go = after; after = null; s.d.setOnDismissListener(null); asking = false; s.d.dismiss(); if (page.equals("me")) paint(); load(); if (go != null) go.run(); }
                        public void fail(Exception e) { if (isFinishing()) return; Api.earnPin = ""; if (e instanceof Api.Unauthorized) { login(); return; } wait[0] = false; in.setLength(0); paint.run(); say.setText(String.valueOf(e.getMessage())); }
                    });
                }); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, dp(52), 1); l.leftMargin = dp(x > i ? 9 : 0); k.addView(t, l);
            } s.b.addView(k, wide(9));
        } s.d.show();
    }

    // ---------- my earnings ----------

    private void earnings() {
        list.removeAllViews(); sub(span()); periods(this::load); JSONObject p = sum.optJSONObject("p"); if (p == null) p = new JSONObject(); JSONArray days = sum.optJSONArray("days"), sent = sum.optJSONArray("sent"); int net = p.optInt("made") - p.optInt("cut"), adv = sum.optInt("advance"), sal = sum.optInt("salary");
        TreeMap<String, int[]> by = new TreeMap<>(java.util.Collections.reverseOrder()); Map<String, Integer> bar = new TreeMap<>();
        for (int i = 0; days != null && i < days.length(); i++) { JSONObject d = days.optJSONObject(i); int n = d.optInt("made") - d.optInt("cut"); by.put(d.optString("day"), new int[]{ d.optInt("trades"), n, 0 }); bar.put(d.optString("day"), n); }
        for (int i = 0; sent != null && i < sent.length(); i++) { String d = Ui.day(sent.optJSONObject(i).optLong("t")); if (!by.containsKey(d)) by.put(d, new int[3]); by.get(d)[2] += sent.optJSONObject(i).optInt("amount"); }
        LinearLayout c = card(), r = line(); r.addView(fact("Total earning, " + when(), rs(net), GREEN, 28), part()); LinearLayout tr = fact("Trades", num(p.optInt("trades")), WHITE, 21); ((TextView) tr.getChildAt(0)).setGravity(Gravity.END); ((TextView) tr.getChildAt(1)).setGravity(Gravity.END); r.addView(tr); c.addView(r);
        JSONArray bars = bars(bar, 12); if (bars.length() > 0) { LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(160)); bl.topMargin = dp(10); c.addView(new Bars(this, bars), bl); } else { TextView t = Ui.text(this, "No trades on these days.", 14, Glass.INK2, false); t.setPadding(0, dp(8), 0, 0); c.addView(t); }
        c = card(); JSONArray parts = p.optJSONArray("parts");
        for (int i = 0; parts != null && i < parts.length(); i++) { JSONObject o = parts.optJSONObject(i); int n = o.optInt("n"), a = o.optInt("rs"); pair(c, num(n) + (o.optBoolean("shared") ? " shared × ₹" : Math.abs(n) == 1 ? " trade × ₹" : " trades × ₹") + num(a), rs(n * a), SOFT, Glass.INK, 14); }
        if (p.optInt("cut") > 0) pair(c, "Cut (fine)", rs(-p.optInt("cut")), SOFT, RED, 14); if (c.getChildCount() > 0) gap(c);
        pair(c, "Total earning", rs(net), Glass.INK, GREEN, 15); pair(c, "Total advance", rs(adv), Glass.INK, AMBER, 15); if (sal > 0) pair(c, "Salary received", rs(sal), Glass.INK, 0xFF8DB4FF, 15);
        if (day == 3 || day == 4) { gap(c); int left = net - adv - sal; pair(c, sal > 0 && left <= 0 ? "All paid ✓" : "Left to get", rs(left), left < 0 ? RED : GREEN, left < 0 ? RED : GREEN, 19); if (left < 0) c.addView(Ui.text(this, "The advance is more than the earning", 12, RED, false)); }
        if (by.isEmpty()) return;
        c = card(); cells(c, Glass.INK2, false, "Date", "Trades", "Earning", "Advance"); int nt = 0, ne = 0, na = 0;
        for (Map.Entry<String, int[]> d : by.entrySet()) { int[] v = d.getValue(); rule(c); cells(c, Glass.INK, false, Glass.span(d.getKey(), d.getKey()), num(v[0]), rs(v[1]), v[2] > 0 ? rs(v[2]) : "–"); nt += v[0]; ne += v[1]; na += v[2]; }
        rule(c); cells(c, GREEN, true, "Total", num(nt), rs(ne), rs(na));
    }
    private void gap(LinearLayout to) { View l = new View(this); l.setBackgroundColor(Skin.c(Glass.LINE)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))); p.topMargin = p.bottomMargin = dp(7); to.addView(l, p); }
    private void cells(LinearLayout to, int color, boolean bold, String... v) { LinearLayout r = new LinearLayout(this); r.setPadding(0, dp(9), 0, dp(9)); for (int i = 0; i < v.length; i++) { TextView t = one(v[i], 14, color, bold || i == 2 && color == Glass.INK); if (i > 0) t.setGravity(Gravity.END); r.addView(t, new LinearLayout.LayoutParams(0, -2, i == 0 ? 1.1f : 1)); } to.addView(r); }

    // ---------- history ----------

    private String kind = "All", find = ""; private String openDay = null; private boolean every, searching;
    private static boolean shared(JSONObject o) { return o.optString("note").startsWith("Payment by"); }
    private static boolean cut(JSONObject o) { return o.optInt("amount") < 0; }
    private void history() {
        list.removeAllViews(); JSONArray m = sum.optJSONArray("moves"); JSONObject p = sum.optJSONObject("p"); sub(num(p == null ? 0 : p.optInt("trades")) + " trades, " + when()); List<View> v = new ArrayList<>();
        for (String k : caller ? new String[]{ "All", "Trades", "Cuts" } : new String[]{ "All", "Trades", "Shared", "Cuts" }) { TextView c = chip(k, k.equals(kind)); c.setOnClickListener(x -> { kind = k; every = false; history(); }); v.add(c); } v.add(dateButton(() -> { openDay = null; every = false; load(); })); wrap(list, v, 0);
        final EditText q = field(list, "Search", "Name of the client", find, InputType.TYPE_CLASS_TEXT); q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH); final LinearLayout box = col(); list.addView(box);
        q.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence s, int a, int b, int c) { } public void onTextChanged(CharSequence s, int a, int b, int c) { } public void afterTextChanged(android.text.Editable s) { find = s.toString(); rows(box, m); } }); rows(box, m);
    }
    private void rows(LinearLayout to, JSONArray m) {
        LinearLayout whole = list; list = to; list.removeAllViews(); String q = find.trim().toLowerCase(java.util.Locale.ROOT); TreeMap<String, List<JSONObject>> by = new TreeMap<>(java.util.Collections.reverseOrder());
        for (int i = 0; m != null && i < m.length(); i++) { JSONObject o = m.optJSONObject(i); if (kind.equals("Trades") && cut(o) || kind.equals("Shared") && !shared(o) || kind.equals("Cuts") && !cut(o) || !q.isEmpty() && !(o.optString("user") + " " + o.optString("chatId")).toLowerCase(java.util.Locale.ROOT).contains(q)) continue; String d = Ui.day(o.optLong("t")); if (!by.containsKey(d)) by.put(d, new ArrayList<>()); by.get(d).add(o); }
        if (by.isEmpty()) tip(kind.equals("Cuts") ? "No cuts. Well done!" : q.isEmpty() ? "Nothing on these days. Every finished trade shows here." : "Nobody with this name."); boolean first = true;
        for (Map.Entry<String, List<JSONObject>> d : by.entrySet()) {
            final String k = d.getKey(); List<JSONObject> l = d.getValue(); int n = 0, t = 0; for (JSONObject o : l) { n += o.optInt("amount"); if (o.optString("kind").equals("trade")) t++; } boolean on = openDay == null ? first : openDay.equals(k); first = false; LinearLayout g = group(), e = line();
            e.addView(Ui.text(this, num(t) + (t == 1 ? " trade" : " trades"), 13, Glass.INK2, false)); TextView a = Ui.text(this, rs(n), 16, n < 0 ? RED : GREEN, true); a.setPadding(dp(10), 0, dp(8), 0); e.addView(a); e.addView(Ui.text(this, on ? "▴" : "▾", 14, Glass.INK2, false));
            item(g, null, Integer.parseInt(k.substring(8)) + " " + month(k), "", e, v -> { openDay = on ? "" : k; every = false; rows(to, m); }); if (!on) continue;
            int most = every || !q.isEmpty() ? 500 : 6; for (int i = 0; i < Math.min(most, l.size()); i++) { JSONObject o = l.get(i); int x = o.optInt("amount"); boolean fine = o.optString("kind").equals("fine"); String note = o.optString("note"), app = o.optString("app");
                item(g, fine ? square("clock", RED, 40) : Glass.badge(this, Glass.appKey(app), Ui.appName(app), 40), fine ? "Fine" : o.optString("user").isEmpty() ? "#" + o.optString("chatId") : o.optString("user"), (note.isEmpty() ? Ui.appName(app) : fine ? note : Ui.appName(app) + ", " + note) + "\n" + Ui.time(o.optLong("t")), Ui.text(this, (x > 0 ? "+" : "") + rs(x), 17, x > 0 ? GREEN : RED, true), null); }
            if (l.size() > most) { rule(g); TextView x = Ui.text(this, "Show all " + l.size(), 14, Glass.SOFT, true); x.setGravity(Gravity.CENTER); x.setPadding(0, dp(13), 0, dp(13)); x.setOnClickListener(v -> { every = true; openDay = k; rows(to, m); }); g.addView(x, new LinearLayout.LayoutParams(-1, -2)); }
        } list = whole;
    }

    // ---------- received ----------

    private String only = "All";
    private void received(JSONObject j) {
        list.removeAllViews(); sub(span()); JSONObject s = j.optJSONObject("sum"); if (s == null) s = new JSONObject(); periods(this::load); LinearLayout r = new LinearLayout(this); String[][] k = caller ? new String[][]{ { "advance", "Advance" }, { "salary", "Salary" } } : new String[][]{ { "funds", "Funds" }, { "advance", "Advance" }, { "salary", "Salary" } };
        for (int i = 0; i < k.length; i++) { LinearLayout c = fact(k[i][1], rs(s.optInt(k[i][0])), color(k[i][0]), 19); c.setPadding(dp(13), dp(10), dp(10), dp(9)); c.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 17)); LinearLayout.LayoutParams l = part(); if (i > 0) l.leftMargin = dp(8); r.addView(c, l); } list.addView(r, wide(12));
        List<View> v = new ArrayList<>(); TextView all = chip("All", only.equals("All")); all.setOnClickListener(x -> { only = "All"; received(j); }); v.add(all); for (String[] q : k) { TextView c = chip(q[1], only.equals(q[0])); c.setContentDescription("Only " + q[1]); c.setOnClickListener(x -> { only = q[0]; received(j); }); v.add(c); } wrap(list, v, 0);
        JSONArray l = j.optJSONArray("list"); String last = ""; LinearLayout g = null; int n = 0; boolean shots = false;
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONObject o = l.optJSONObject(i); String kd = o.optString("kind"), d = Ui.day(o.optLong("t")); if (!only.equals("All") && !only.equals(kd)) continue; if (!d.equals(last)) { head(Integer.parseInt(d.substring(8)) + " " + month(d)); g = group(); last = d; } n++; final boolean shot = o.optBoolean("shot"); shots |= shot; String note = o.optString("note");
            item(g, square(kd.equals("funds") ? "wallet" : kd.equals("salary") ? "rupee" : "download", color(kd), 42), kd.equals("funds") ? "Funds" : kd.equals("salary") ? "Salary" + (o.optString("month").isEmpty() ? "" : ", " + month(o.optString("month"))) : "Advance", (note.isEmpty() ? "" : note + ", ") + Ui.time(o.optLong("t")), Ui.text(this, rs(o.optInt("amount")), 17, Glass.INK, true), shot ? x -> startActivity(new Intent(this, PhotoActivity.class).putExtra("fileId", "pay:" + o.optString("id"))) : null);
        }
        if (n == 0) tip("Nothing on these days. Money the admin sends you shows here."); else if (shots) tip("Tap a payment to see its screenshot.");
    }
    private static int color(String k) { return k.equals("funds") ? 0xFF5BE3C0 : k.equals("salary") ? 0xFF8DB4FF : AMBER; }

    // ---------- bank and UPI ----------

    private void banks() {
        list.removeAllViews(); boolean have = bank != null && !bank.optString("account").isEmpty(); String upi = bank == null ? "" : bank.optString("upi");
        LinearLayout c = col(); c.setPadding(dp(18), dp(16), dp(16), dp(16)); c.setBackground(Ui.vgrad(this, 0xFF1D3B8E, 0xFF122049, 0xFF3E68D8, 22)); list.addView(c, wide(13)); LinearLayout r = line(); r.addView(Glass.icon(this, "bank", WHITE, 23)); TextView t = one(have ? bank.optString("bank") : "Bank account", 17, WHITE, true); t.setPadding(dp(11), 0, dp(8), 0); r.addView(t, part()); r.addView(edit(have ? "Edit" : "Add", "Edit bank account", v -> bankForm())); c.addView(r);
        if (have) {
            TextView n = Ui.text(this, "••••  " + bank.optString("account"), 22, WHITE, true); n.setLetterSpacing(.06f); n.setPadding(0, dp(16), 0, dp(14)); c.addView(n); r = line(); r.addView(fact("Name", bank.optString("holder"), WHITE, 15), part()); r.addView(fact("IFSC", bank.optString("ifsc"), WHITE, 15)); c.addView(r);
            if (bank.optLong("at") > 0) { t = Ui.text(this, "Saved " + Ui.at("d MMM, h:mm a", bank.optLong("at")), 12, 0xFFC7D2E6, false); t.setPadding(0, dp(9), 0, 0); c.addView(t); }
        } else { t = Ui.text(this, "Add your bank account. Your earnings are sent to it.", 14, 0xFFDDE6F8, false); t.setPadding(0, dp(10), 0, 0); c.addView(t); }
        c = col(); c.setPadding(dp(18), dp(16), dp(16), dp(16)); c.setBackground(Ui.vgrad(this, 0xFF14594A, 0xFF0D2A2A, 0xFF2E9A80, 22)); list.addView(c, wide(13)); r = line(); r.addView(Glass.icon(this, "mobile", WHITE, 23)); t = one("UPI ID", 17, WHITE, true); t.setPadding(dp(11), 0, dp(8), 0); r.addView(t, part()); r.addView(edit(upi.isEmpty() ? "Add" : "Edit", "Edit UPI ID", v -> upiForm(upi))); c.addView(r);
        t = Ui.text(this, upi.isEmpty() ? "Add your UPI ID. The admin can also pay you on it." : upi, upi.isEmpty() ? 14 : 21, upi.isEmpty() ? 0xFFDDE6F8 : WHITE, !upi.isEmpty()); t.setPadding(0, dp(11), 0, 0); c.addView(t); if (!upi.isEmpty() && bank.optLong("upiAt") > 0) c.addView(Ui.text(this, "Saved " + Ui.at("d MMM, h:mm a", bank.optLong("upiAt")), 12, 0xFFC7E6DD, false));
        r = line(); r.setPadding(dp(8), dp(2), dp(8), 0); r.addView(Glass.icon(this, "lock", Glass.INK2, 17)); t = Ui.text(this, "Only the admin sees the full account number. He gets a message when you change it.", 13, Glass.INK2, false); t.setPadding(dp(11), 0, 0, 0); r.addView(t, part()); list.addView(r);
    }
    private TextView edit(String s, String say, View.OnClickListener go) { TextView t = Ui.text(this, s, 14, WHITE, true); t.setPadding(dp(15), dp(8), dp(15), dp(7)); t.setBackground(Ui.tile(this, 0x33FFFFFF, 0x4DFFFFFF, 12)); t.setContentDescription(say); t.setOnClickListener(go); return t; }
    private void save(Sheet s, TextView bad, View b, JSONObject o, String ok) {
        bad.setText("Saving…"); b.setEnabled(false);
        Api.post(this, "/api/bank", o, new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (isFinishing()) return; s.d.dismiss(); toast(ok); bank = j.optJSONObject("bank"); banks(); }
            public void fail(Exception e) { if (isFinishing()) return; if (e instanceof Api.Unauthorized) { login(); return; } b.setEnabled(true); bad.setText(e.getMessage()); }
        });
    }
    private Sheet form;
    private void bankForm() {
        int words = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, caps = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS; JSONObject o = bank == null ? new JSONObject() : bank;
        final Sheet s = form = sheet("bank", "Bank account", "As in your passbook"); final EditText holder = field(s.b, "Account holder name", "As in the passbook", o.optString("holder"), words), name = field(s.b, "Bank name", "e.g. State Bank of India", o.optString("bank"), words), acc = field(s.b, "Account number", "9 to 18 digits", "", InputType.TYPE_CLASS_NUMBER), acc2 = field(s.b, "Account number again", "Type it once more", "", InputType.TYPE_CLASS_NUMBER), ifsc = field(s.b, "IFSC code", "e.g. SBIN0001234", o.optString("ifsc"), caps);
        final TextView bad = Ui.text(this, "", 13, RED, true); s.b.addView(bad, wide(6)); s.b.addView(big("Save", Glass.ACCENT, v -> { String n = acc.getText().toString().trim(); if (!n.equals(acc2.getText().toString().trim())) { bad.setText("The two account numbers are not the same"); return; } save(s, bad, v, body("holder", holder.getText().toString(), "bank", name.getText().toString(), "account", n, "ifsc", ifsc.getText().toString()), "Bank account saved ✓"); }), new LinearLayout.LayoutParams(-1, -2)); s.d.show();
    }
    private void upiForm(String now) {
        final Sheet s = form = sheet("mobile", "UPI ID", "Check it well. The money goes to this UPI ID."); final EditText e = field(s.b, "UPI ID", "e.g. name@okaxis", now, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS); final TextView bad = Ui.text(this, "", 13, RED, true); s.b.addView(bad, wide(6));
        s.b.addView(big("Save", Glass.ACCENT, v -> save(s, bad, v, body("only", "upi", "upi", e.getText().toString()), "UPI ID saved ✓")), new LinearLayout.LayoutParams(-1, -2)); s.d.show();
    }

    // ---------- duty, payments to users ----------

    private void duty() {
        list.removeAllViews(); JSONObject d = me.optJSONObject("duty"); long now = System.currentTimeMillis(); Duty.Day x = Duty.day(d, now), y = Duty.day(d, now + 86400000L); LinearLayout g = group();
        item(g, square("clock", 0xFFC9A3FF, 42), "Today", !x.on ? "No duty" : Ui.time(x.start) + " to " + Ui.time(x.end), null, null); item(g, square("calendar", 0xFF8DB4FF, 42), "Tomorrow", !y.known ? "Not decided yet" : !y.on ? "No duty" : Ui.time(x.start) + " to " + Ui.time(x.end), null, null);
        View b = Mine.offline(this, d, this::load); if (b != null) { head("Need a break?"); list.addView(b); tip("The admin has to accept it. Stay online until then."); }
    }
    private void pays() {
        list.removeAllViews(); JSONObject u = me.optJSONObject("upi"); int n = u == null ? 0 : u.optInt("banks"); LinearLayout c = card(); c.addView(fact("UPI payments today", Mine.upiText(u), WHITE, 28)); if (u != null && u.optInt("limit") > 0) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, dp(8)); l.topMargin = dp(10); c.addView(new Glass.Bar(this, Math.min(1, u.optInt("sent") / (float) u.optInt("limit")), Glass.ACCENT, Glass.LINE), l); }
        LinearLayout g = group(); item(g, square("bank", 0xFF8DB4FF, 42), n == 0 ? "How many bank accounts do you pay from?" : n + (n == 1 ? " bank account" : " bank accounts"), n == 0 ? "Tap to choose" : "20 payments a day from each", null, v -> new AlertDialog.Builder(this).setTitle("Your bank accounts").setItems(new String[]{ "1 account (20 payments a day)", "2 accounts (40)", "3 accounts (60)", "4 accounts (80)", "No limit" }, (d, i) -> Mine.post(this, "/api/pay-help", body("banks", i < 4 ? i + 1 : 0), j -> load())).show()).setContentDescription("Bank accounts");
        tip("When your UPI limit is used, ask a teammate from the chat to pay for you.");
    }
}

package com.aisha.team;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.net.Uri;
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
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/** ASHISH TEAM v8.6 (1 Jan 2027), telecallers: the numbers the admin gave him, one tap to call, then what came out of it. page: "home" = his
 *  list, "call" = one person, "report" = his calls by date. The admin opens "home" and "report" of one telecaller with name. */
public final class CallerActivity extends Page {
    static final String[][] TABS = { { "call", "To call" }, { "follow", "Follow up" }, { "interested", "Interested" }, { "done", "Done" }, { "closed", "Not interested" } };
    static final String[][] RESULT = { { "done", "Trade done" }, { "interested", "Interested" }, { "later", "Call later" }, { "noanswer", "No answer" }, { "notint", "Not interested" }, { "wrong", "Wrong number" } };
    private static final int[] RCOLOR = { 0xFF1F9D63, 0xFF2F6BFF, 0xFFB7791F, 0xFF4A5B80, 0xFFB23A5C, 0xFF5E6C8A };
    /** From the last list answer: who to call next, the script, the apps. */
    static JSONObject last;
    private String page, who = "", tab = "call", find = ""; private int most = 30; private JSONObject now; private String asked = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); boolean admin = Api.isMaster(this); who = getIntent().getStringExtra("name"); if (who == null) who = "";
        if (!Api.hasSession(this) || !(Api.isCaller(this) || admin && getIntent().hasExtra("name"))) { login(); return; }
        page = getIntent().getStringExtra("page"); if (page == null) page = "home"; if (getIntent().hasExtra("day")) { day = getIntent().getIntExtra("day", 0); from = String.valueOf(getIntent().getStringExtra("from")); to = String.valueOf(getIntent().getStringExtra("to")); }
        if (page.equals("call")) { try { lead = new JSONObject(b != null ? b.getString("lead", "{}") : getIntent().getStringExtra("lead")); } catch (Exception e) { finish(); return; } if (b != null) { dialled = b.getBoolean("dialled"); picked = b.getString("picked", ""); at = b.getLong("at"); app = b.getString("app", ""); note = b.getString("note", ""); } shell("", true); person(); return; }
        if (page.equals("report")) { shell(admin ? who + "'s calls" : "My calls", true); refresh(this::load); return; }
        if (admin) { shell(who.isEmpty() ? "Not given yet" : who, true); refresh(this::load); return; }
        shell(Api.memberName(this), false); FrameLayout f = Fx.avatar(this, Api.memberName(this), Api.memberName(this), 44); LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(dp(44), dp(44)); fl.rightMargin = dp(12); f.setLayoutParams(fl); f.setContentDescription("My profile"); f.setOnClickListener(v -> Mine.profile(this)); top.addView(f, 0); title.setOnClickListener(v -> Mine.profile(this)); sub("Telecaller");
        round("palette", "Change the look", v -> go(new Intent(this, SkinActivity.class))); refresh(this::load);
    }
    @Override protected void onResume() {
        super.onResume(); if (page == null || isFinishing()) return; if (!Api.hasSession(this)) { login(); return; }
        if (page.equals("call")) { if (dialled) person(); } else load();
    }
    private String q() { return "/api/calls?tab=" + tab + (find.trim().isEmpty() ? "" : "&q=" + Api.enc(find.trim())) + "&" + dates() + (Api.isMaster(this) ? "&name=" + Api.enc(who) : ""); }
    private void load() {
        spin(); if (page.equals("report")) { Api.get(this, "/api/calls?report=1&" + dates() + (Api.isMaster(this) ? "&name=" + Api.enc(who) : ""), answer(this::report)); return; }
        final String u = asked = q(); Api.get(this, u, answer(j -> { if (!u.equals(asked)) return; now = j; if (Api.isCaller(this)) { last = j; Recall.plan(this, j.optJSONArray("alarms")); Mine.told(this, j); } home(); }));
    }
    @Override void failed(Exception e) { if (list.getChildCount() == 0) tip("Could not load. Press refresh."); }

    // ---------- his list ----------

    private EditText search; private LinearLayout rows;
    private void home() {
        list.removeAllViews(); JSONObject n = now.optJSONObject("n"), p = now.optJSONObject("p"), t = now.optJSONObject("today"), set = now.optJSONObject("set"); if (n == null) n = new JSONObject(); if (p == null) p = new JSONObject(); boolean admin = Api.isMaster(this), free = admin && who.isEmpty(); int due = now.optInt("due"), aim = set == null ? 100 : set.optInt("target", 100), did = t == null ? 0 : t.optInt("calls");
        if (!free) {
            LinearLayout c = col(); c.setPadding(dp(18), dp(15), dp(16), dp(15)); c.setBackground(Ui.vgrad(this, 0xFF2A5CE0, 0xFF16307F, 0xFF5B92FF, 22)); list.addView(c, wide(12)); final int pale = 0xFFD6E4FF; LinearLayout r = line(); r.addView(Ui.text(this, "Calls, " + when(), 14, pale, false), part());
            TextView k = Ui.text(this, "Customize  ▾", 13, WHITE, true); k.setPadding(dp(12), dp(7), dp(12), dp(6)); k.setBackground(Ui.tile(this, 0x26FFFFFF, 0x59FFFFFF, 12)); k.setContentDescription("Choose dates"); k.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Which days?").setItems(PERIOD, (d, i) -> pick(i, this::load)).setNegativeButton("Cancel", null).show()); r.addView(k); c.addView(r);
            r = line(); TextView big = Ui.text(this, num(p.optInt("calls")), 36, WHITE, true); big.setIncludeFontPadding(false); r.addView(big); if (day == 0) { TextView a = Ui.text(this, "  of " + num(aim), 15, pale, true); r.addView(a, part()); int place = now.optInt("place"); if (place > 0 && now.optInt("of") > 1) r.addView(tag("No. " + place + " of " + now.optInt("of") + " today", WHITE, 0x33FFFFFF)); } c.addView(r);
            if (day == 0) { LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(8)); bl.topMargin = dp(8); c.addView(new Glass.Bar(this, Math.min(1, did / (float) Math.max(1, aim)), WHITE, 0x40FFFFFF), bl); }
            r = line(); r.setPadding(0, dp(12), 0, 0); r.addView(fact("Talked", num(p.optInt("talked")), WHITE, 18), part()); r.addView(fact("Interested", num(p.optInt("interested")), WHITE, 18), part()); r.addView(fact("Trades done", num(p.optInt("done")), WHITE, 18), part()); c.addView(r); c.setContentDescription("My calls"); c.setOnClickListener(v -> go(new Intent(this, CallerActivity.class).putExtra("page", "report").putExtra("name", who).putExtra("day", day).putExtra("from", from).putExtra("to", to)));
        }
        JSONArray next = now.optJSONArray("next"); final JSONObject first = next == null || next.length() == 0 ? null : next.optJSONObject(0);
        if (!admin) {
            if (first != null) { boolean back = first.optString("status").equals("later"); TextView s = big((back ? "Call back  " : "Start calling  ") + name(first), back ? 0xFFB7791F : 0xFF1F9D63, v -> open(first)); s.setContentDescription("Call next"); s.setPadding(dp(8), dp(16), dp(8), dp(15)); list.addView(s, wide(due > 0 ? 6 : 14)); if (due > 0) { TextView d = tip(due + (due == 1 ? " person is" : " people are") + " waiting for your call back"); d.setTextColor(Skin.c(AMBER)); } }
            else if (n.optInt("call") + n.optInt("follow") == 0) tip("No numbers to call. The admin gives you new ones.");
        }
        List<View> v = new ArrayList<>(); for (String[] k : TABS) { if (free && !k[0].equals("call")) continue; TextView c = chip(k[1] + "  " + num(n.optInt(k[0])), k[0].equals(tab) && find.trim().isEmpty()); c.setContentDescription("Tab " + k[1]); c.setOnClickListener(x -> { tab = k[0]; find = ""; most = 30; load(); }); v.add(c); } wrap(list, v, 0);
        search = field(list, "Search", "Name or number", find, InputType.TYPE_CLASS_TEXT); search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH); search.setOnEditorActionListener((x, i, e) -> { find = search.getText().toString(); most = 30; load(); return true; });
        rows = col(); list.addView(rows); people();
    }
    static String name(JSONObject o) { String s = o.optString("name").trim(); return s.isEmpty() ? pretty(o.optString("phone")) : s; }
    static String pretty(String p) { return p.length() == 10 ? p.substring(0, 5) + " " + p.substring(5) : p; }
    private static String label(String r) { for (String[] k : RESULT) if (k[0].equals(r)) return k[1]; return "New"; }
    private String under(JSONObject o) { String s = o.optString("status"), x = s.equals("new") ? "Not called yet" : s.equals("later") ? "Call at " + when(o.optLong("next")) : label(s) + ", " + when(o.optLong("last")) + (o.optInt("calls") > 1 ? ", " + o.optInt("calls") + " calls" : ""); String n = o.optString("note").trim(), i = o.optString("info").trim(); return x + (!n.isEmpty() ? "\n" + n : s.equals("new") && !i.isEmpty() ? "\n" + i : ""); }
    static String when(long t) { String d = Ui.day(t), n = Ui.day(System.currentTimeMillis()); return (d.equals(n) ? "" : Ui.at("d MMM", t) + " ") + Ui.time(t); }
    private void people() {
        rows.removeAllViews(); JSONArray l = now.optJSONArray("list"); int n = l == null ? 0 : l.length(); boolean admin = Api.isMaster(this); if (n == 0) { TextView t = Ui.text(this, find.trim().isEmpty() ? "Nobody here." : "Nobody found.", 14, Glass.INK2, false); t.setPadding(dp(4), dp(6), 0, 0); rows.addView(t); return; }
        LinearLayout g = col(); g.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 20)); rows.addView(g);
        for (int i = 0; i < Math.min(n, most); i++) {
            final JSONObject o = l.optJSONObject(i); boolean late = o.optString("status").equals("later") && o.optLong("next") <= System.currentTimeMillis(), done = o.optString("status").equals("done"); View right = null;
            if (admin) { if (done) right = Mine.small(this, "Reopen", 0xFF27407A, v -> ask("Reopen this trade? The ₹ of it is taken back from the earnings.", "Yes, reopen", () -> Api.post(this, "/api/admin/callers", body("reopen", o.optString("id")), answer(j -> { toast("Reopened ✓"); load(); })))); }
            else if (done) right = tag("Done ✓", GREEN, 0xFF0F3A2C); else { LinearLayout p = Glass.circle(this, "a_phone", late ? 0xFFB7791F : 0xFF1F9D63, WHITE, 42); p.setContentDescription("Call " + name(o)); p.setOnClickListener(v -> { open(o); }); right = p; }
            String app = o.optString("app"); LinearLayout r = item(g, app.isEmpty() ? square("person", 0xFF8DB4FF, 40) : Glass.badge(this, Glass.appKey(app), Ui.appName(app), 40), name(o), (o.optString("name").trim().isEmpty() ? "" : pretty(o.optString("phone")) + "\n") + under(o), right, null); ((TextView) ((LinearLayout) r.getChildAt(1)).getChildAt(1)).setMaxLines(3); if (late) ((TextView) ((LinearLayout) r.getChildAt(1)).getChildAt(1)).setTextColor(Skin.c(AMBER)); if (!admin && !done) r.setOnClickListener(v -> open(o));
        }
        int all = Math.max(n, now.optInt("found")); if (n > most) { TextView t = big("Show more (" + num(all - most) + ")", 0, v -> { most += 60; people(); }); LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2); tl.topMargin = dp(12); rows.addView(t, tl); } else if (all > n) { TextView t = Ui.text(this, "Only the first " + n + " are shown. Search for the others.", 13, Glass.INK2, false); t.setPadding(dp(4), dp(10), 0, 0); rows.addView(t); }
    }
    private void open(JSONObject o) { go(new Intent(this, CallerActivity.class).putExtra("page", "call").putExtra("lead", o.toString())); }

    // ---------- one person ----------

    private JSONObject lead; private boolean dialled, script; private String picked = "", app = "", note = ""; private long at; private EditText noteBox;
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); if (lead != null) { b.putString("lead", lead.toString()); b.putBoolean("dialled", dialled); b.putString("picked", picked); b.putLong("at", at); b.putString("app", app); b.putString("note", noteBox == null ? note : noteBox.getText().toString()); } }
    private JSONObject set() { JSONObject s = last == null ? null : last.optJSONObject("set"); return s == null ? new JSONObject() : s; }
    private JSONArray apps() { JSONArray a = last == null ? null : last.optJSONArray("apps"); return a == null ? new JSONArray() : a; }
    private String fill(String s) { String a = lead.optString("app"), n = lead.optString("name").trim(); return s.replace("{name}", n).replace("{caller}", Api.memberName(this)).replace("{app}", a.isEmpty() || a.equals("others") ? "" : Ui.appName(a)).replaceAll(" {2,}", " "); }
    private void person() {
        if (noteBox != null) note = noteBox.getText().toString(); list.removeAllViews(); String phone = lead.optString("phone"); title.setText(name(lead)); sub(lead.optInt("calls") == 0 ? "First call" : lead.optInt("calls") + (lead.optInt("calls") == 1 ? " call" : " calls") + " so far"); if (app.isEmpty()) app = lead.optString("app");
        LinearLayout c = card(); LinearLayout r = line(); r.addView(lead.optString("app").isEmpty() ? square("person", 0xFF8DB4FF, 46) : Glass.badge(this, Glass.appKey(lead.optString("app")), Ui.appName(lead.optString("app")), 46)); LinearLayout t = col(); t.setPadding(dp(12), 0, 0, 0); t.addView(one(pretty(phone), 23, WHITE, true)); if (!lead.optString("app").isEmpty()) t.addView(one("For " + Ui.appName(lead.optString("app")), 13, Glass.INK2, false)); r.addView(t, part()); c.addView(r);
        for (String k : new String[]{ "info", "note" }) if (!lead.optString(k).trim().isEmpty()) { TextView x = Ui.text(this, (k.equals("note") ? "Last note: " : "") + lead.optString(k), 14, k.equals("note") ? AMBER : SOFT, false); x.setPadding(0, dp(9), 0, 0); c.addView(x); }
        r = new LinearLayout(this); r.setPadding(0, dp(14), 0, 0); TextView call = big(dialled ? "Call again" : "Call now", 0xFF1F9D63, v -> dial(phone)); call.setContentDescription("Call now"); r.addView(call, new LinearLayout.LayoutParams(0, -2, 1.6f)); TextView wa = big("WhatsApp", 0, v -> whatsapp(phone)); LinearLayout.LayoutParams wl = part(); wl.leftMargin = dp(8); r.addView(wa, wl); c.addView(r);
        String say = fill(set().optString("script")).trim(); if (!say.isEmpty()) { LinearLayout s = card(); LinearLayout h = line(); h.addView(Ui.text(this, "What to say", 15, Glass.INK, true), part()); h.addView(Ui.text(this, script ? "Hide  ▴" : "Show  ▾", 13, Glass.SOFT, true)); s.addView(h); if (script) { TextView x = Ui.text(this, say, 15, 0xFFDDE6F8, false); x.setLineSpacing(dp(3), 1); x.setPadding(0, dp(9), 0, 0); s.addView(x); } s.setContentDescription("What to say"); s.setOnClickListener(v -> { script = !script; person(); }); }
        head(dialled ? "How did the call go?" : "After the call, tap what came out");
        for (int i = 0; i < RESULT.length; i += 2) { r = new LinearLayout(this); for (int k = i; k < i + 2; k++) { final String id = RESULT[k][0]; boolean on = id.equals(picked); TextView b = Ui.text(this, (on ? "✓  " : "") + RESULT[k][1], 15, WHITE, true); b.setGravity(Gravity.CENTER); b.setPadding(dp(6), dp(14), dp(6), dp(13)); b.setBackground(on ? Ui.round(RCOLOR[k], dp(15)) : Ui.tile(this, Glass.CARD, RCOLOR[k], 15)); b.setContentDescription("Result " + RESULT[k][1]); b.setSelected(on); b.setOnClickListener(v -> { picked = id; if (id.equals("later")) later(); person(); }); LinearLayout.LayoutParams l = part(); if (k > i) l.leftMargin = dp(8); r.addView(b, l); } list.addView(r, wide(8)); }
        if (picked.equals("later")) { TextView x = big(at > 0 ? "Call at " + when(at) + "  ▾" : "Choose the time  ▾", 0, v -> later()); x.setContentDescription("Call back time"); list.addView(x, wide(8)); }
        if (picked.equals("done")) { head("Trade in which app?"); List<View> v = new ArrayList<>(); JSONArray a = apps(); for (int i = 0; i < a.length(); i++) { final JSONObject o = a.optJSONObject(i); TextView x = chip(o.optString("name"), o.optString("key").equals(app)); x.setContentDescription("App " + o.optString("name")); x.setOnClickListener(q -> { app = o.optString("key"); person(); }); v.add(x); } wrap(list, v, 0); }
        noteBox = field(list, "Note (optional)", "e.g. free after 6 PM", note, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        TextView skip = big("Skip", 0, v -> next(false)), save = big("Save and next", picked.isEmpty() ? Glass.RAISED : Glass.ACCENT, null); save.setOnClickListener(v -> save(save)); foot(skip, save); ((LinearLayout.LayoutParams) save.getLayoutParams()).weight = 2;
    }
    private void dial(String p) { try { startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:+91" + p))); dialled = true; } catch (Exception e) { toast("This phone cannot call"); } }
    private void whatsapp(String p) { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/91" + p + "?text=" + Api.enc(fill(set().optString("message")))))); } catch (Exception e) { toast("WhatsApp could not be opened"); } }
    private void later() {
        Calendar k = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")); final long t = k.getTimeInMillis(); final List<String> n = new ArrayList<>(); final List<Long> v = new ArrayList<>(); n.add("In 30 minutes"); v.add(t + 1800000L); n.add("In 1 hour"); v.add(t + 3600000L); n.add("In 3 hours"); v.add(t + 3 * 3600000L);
        k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0); if (k.get(Calendar.HOUR_OF_DAY) < 17) { k.set(Calendar.HOUR_OF_DAY, 18); n.add("Today 6 PM"); v.add(k.getTimeInMillis()); } k.add(Calendar.DAY_OF_MONTH, 1); k.set(Calendar.HOUR_OF_DAY, 11); n.add("Tomorrow 11 AM"); v.add(k.getTimeInMillis()); k.set(Calendar.HOUR_OF_DAY, 18); n.add("Tomorrow 6 PM"); v.add(k.getTimeInMillis()); n.add("Customize");
        new AlertDialog.Builder(this).setTitle("When to call again?").setItems(n.toArray(new String[0]), (d, i) -> { if (i < v.size()) { at = v.get(i); person(); return; }
            Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")); DatePickerDialog p = new DatePickerDialog(this, (w, y, m, q) -> new TimePickerDialog(this, (z, h, mi) -> { Calendar o = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")); o.set(y, m, q, h, mi, 0); if (o.getTimeInMillis() <= System.currentTimeMillis()) { toast("Choose a time that is still to come"); return; } at = o.getTimeInMillis(); person(); }, 11, 0, false).show(), c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)); p.getDatePicker().setMinDate(System.currentTimeMillis() - 1000); p.show(); }).setNegativeButton("Cancel", null).show();
    }
    private void save(TextView b) {
        if (picked.isEmpty()) { toast("Tap what came out of the call"); return; } if (picked.equals("later") && at == 0) { later(); return; } if (picked.equals("done") && app.isEmpty()) { toast("Choose the app of the trade"); return; }
        final Runnable go = () -> { b.setEnabled(false); b.setText("Saving…"); Api.post(this, "/api/calls", body("id", lead.optString("id"), "result", picked, "app", app, "note", noteBox.getText().toString().trim(), "next", at), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (isFinishing()) return; toast(picked.equals("done") ? "Trade saved ✓ Added to your earning" : "Saved ✓"); next(true); }
            public void fail(Exception e) { if (isFinishing()) return; if (e instanceof Api.Unauthorized) { login(); return; } b.setEnabled(true); b.setText("Save and next"); toast("Not saved: " + e.getMessage()); }
        }); };
        if (picked.equals("done")) ask("Trade of " + name(lead) + " done in " + Ui.appName(app) + "?", "Yes, done", go); else go.run();
    }
    /** The next one of his list, without going back. */
    private void next(boolean saved) {
        String id = lead.optString("id"); JSONArray l = last == null ? null : last.optJSONArray("next"); JSONArray rest = new JSONArray(); boolean seen = false; JSONObject n = null;
        for (int i = 0; l != null && i < l.length(); i++) { JSONObject o = l.optJSONObject(i); if (o.optString("id").equals(id)) { seen = true; continue; } rest.put(o); }
        if (rest.length() > 0) n = rest.optJSONObject(0); if (!saved && seen) rest.put(lead); // skipped: he comes again at the end
        if (last != null) try { last.put("next", rest); } catch (Exception ignored) { }
        if (n == null) { toast("That was the last one"); finish(); return; } lead = n; dialled = false; picked = ""; app = ""; note = ""; at = 0; noteBox = null; person();
    }

    // ---------- his calls by date ----------

    private void report(JSONObject j) {
        list.removeAllViews(); sub(span()); periods(this::load); JSONObject p = j.optJSONObject("p"); if (p == null) p = new JSONObject(); JSONArray days = j.optJSONArray("days"), l = j.optJSONArray("list"); java.util.Map<String, Integer> bar = new java.util.TreeMap<>(); for (int i = 0; days != null && i < days.length(); i++) bar.put(days.optJSONObject(i).optString("day"), days.optJSONObject(i).optInt("calls"));
        LinearLayout c = card(), r = line(); r.addView(fact("Calls, " + when(), num(p.optInt("calls")), WHITE, 28), part()); r.addView(fact("Trades done", num(p.optInt("done")), GREEN, 28)); c.addView(r); JSONArray bars = bars(bar, 12); if (bars.length() > 1) { LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(150)); bl.topMargin = dp(10); c.addView(new Bars(this, bars), bl); }
        r = line(); r.setPadding(0, dp(11), 0, 0); r.addView(fact("Talked", num(p.optInt("talked")), WHITE, 18), part()); r.addView(fact("Interested", num(p.optInt("interested")), WHITE, 18), part()); int tk = p.optInt("talked"); r.addView(fact("Per 100 talks", tk == 0 ? "–" : String.valueOf(Math.round(p.optInt("done") * 100f / tk)), WHITE, 18), part()); c.addView(r);
        if (Api.isMaster(this)) { TextView x = big("Download Excel", 0xFF1F8A55, v -> excel("calls", who, who + " calls")); list.addView(x, wide(12)); }
        String d0 = ""; LinearLayout g = null; for (int i = 0; l != null && i < Math.min(l.length(), 200); i++) { JSONObject o = l.optJSONObject(i); String d = Ui.day(o.optLong("t")); if (!d.equals(d0)) { head(Integer.parseInt(d.substring(8)) + " " + month(d)); g = group(); d0 = d; } String res = o.optString("result"); int k = 0; while (k < RESULT.length - 1 && !RESULT[k][0].equals(res)) k++;
            item(g, null, name(o), pretty(o.optString("phone")) + ", " + Ui.time(o.optLong("t")) + (o.optString("note").isEmpty() ? "" : "\n" + o.optString("note")), tag(RESULT[k][1], WHITE, RCOLOR[k]), null); }
        if (l == null || l.length() == 0) tip("No calls on these days."); else if (j.optInt("all") > 200) tip("The newest 200 of " + num(j.optInt("all")) + " calls. The Excel file has all.");
    }
}

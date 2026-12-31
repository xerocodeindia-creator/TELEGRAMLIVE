package com.aisha.team;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** ASHISH TEAM v8.6 (1 Jan 2027), admin: the telecallers. Give names and numbers (pasted, Excel or CSV), see calls and trades of everybody for
 *  any dates, move numbers, the words to say and the daily target. page: "home" or "give". */
public final class CallersActivity extends Page {
    private String page; private static JSONObject now;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); if (!Api.hasSession(this) || !Api.isMaster(this)) { login(); return; }
        page = getIntent().getStringExtra("page"); if (page == null) page = "home"; shell(page.equals("give") ? "Give numbers" : "Telecallers", true);
        if (page.equals("give")) { give(); return; } round("edit", "Words and target", v -> words()); refresh(this::load);
    }
    @Override protected void onResume() { super.onResume(); if ("home".equals(page) && !isFinishing()) load(); }
    private void load() { spin(); Api.get(this, "/api/admin/callers?" + dates(), answer(this::home)); }
    @Override void failed(Exception e) { if (list.getChildCount() == 0) tip("Could not load. Press refresh."); }
    private void post(JSONObject o, Go then) { Api.post(this, "/api/admin/callers?" + dates(), o, answer(then)); }
    private static List<String> on() { List<String> l = new ArrayList<>(); JSONArray a = now == null ? null : now.optJSONArray("callers"); for (int i = 0; a != null && i < a.length(); i++) if (a.optJSONObject(i).optBoolean("active")) l.add(a.optJSONObject(i).optString("name")); return l; }

    private void home(JSONObject j) {
        now = j; list.removeAllViews(); JSONArray a = j.optJSONArray("callers"); int n = a == null ? 0 : a.length(), live = 0; for (int i = 0; i < n; i++) if (a.optJSONObject(i).optBoolean("online")) live++; sub(n == 0 ? "" : n + (n == 1 ? " telecaller, " : " telecallers, ") + live + " online");
        if (n == 0) { LinearLayout c = card(); c.addView(Ui.text(this, "No telecaller yet", 18, Glass.INK, true)); TextView t = Ui.text(this, "Make an ID and choose Telecaller. He logs in with it, sees only his numbers, calls from the app and saves what came out.", 14, SOFT, false); t.setPadding(0, dp(5), 0, dp(13)); c.addView(t); c.addView(big("Make a telecaller ID", Glass.ACCENT, v -> go(new Intent(this, TeamActivity.class).putExtra("mode", "ids").putExtra("new", "caller"))), new LinearLayout.LayoutParams(-1, -2)); }
        LinearLayout two = new LinearLayout(this); two.addView(big("Give numbers", Glass.ACCENT, v -> go(new Intent(this, CallersActivity.class).putExtra("page", "give"))), part()); if (n > 0) { LinearLayout.LayoutParams l = part(); l.leftMargin = dp(8); two.addView(big("Team IDs", 0, v -> go(new Intent(this, TeamActivity.class).putExtra("mode", "ids"))), l); } list.addView(two, wide(14));
        final int free = j.optInt("free"); if (free > 0) { LinearLayout g = group(); item(g, square("group", AMBER, 42), num(free) + " not given yet", "Numbers with nobody. Tap to see them", Mine.small(this, "Share", 0xFF2F6BFF, v -> share("", free)), null).setOnClickListener(v -> go(new Intent(this, CallerActivity.class).putExtra("name", ""))); }
        periods(this::load); JSONObject s = j.optJSONObject("sum"); if (s == null) s = new JSONObject(); int aim = j.optJSONObject("set") == null ? 100 : j.optJSONObject("set").optInt("target", 100);
        LinearLayout c = col(); c.setPadding(dp(18), dp(14), dp(16), dp(15)); c.setBackground(Ui.vgrad(this, 0xFF2A5CE0, 0xFF16307F, 0xFF5B92FF, 22)); list.addView(c, wide(12)); c.addView(Ui.text(this, "All telecallers, " + when(), 13, 0xFFD6E4FF, false)); LinearLayout r = line(); r.setPadding(0, dp(6), 0, dp(12)); for (String[] k : new String[][]{ { "Calls", "calls" }, { "Talked", "talked" }, { "Interested", "interested" }, { "Trades", "done" } }) r.addView(fact(k[0], num(s.optInt(k[1])), WHITE, 22), part()); c.addView(r); c.addView(big("Download Excel", 0xFF1F8A55, v -> excel("calls", "", "Telecaller calls")), new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < n; i++) {
            final JSONObject o = a.optJSONObject(i); final String name = o.optString("name"); JSONObject p = o.optJSONObject("p"), m = o.optJSONObject("n"); boolean live1 = o.optBoolean("online"); c = card(); r = line(); r.addView(Fx.avatar(this, name, name, 46)); LinearLayout t = col(); t.setPadding(dp(12), 0, dp(6), 0); t.addView(one(name, 17, Glass.INK, true));
            t.addView(one(!o.optBoolean("active") ? "ID off" : live1 ? "Online now" : o.optLong("last") > 0 ? "Last seen " + CallerActivity.when(o.optLong("last")) : "Not online today", 13, live1 ? GREEN : Glass.INK2, true)); r.addView(t, part()); r.addView(fact(day == 0 ? "Calls of " + aim : "Calls", num(p.optInt("calls")), WHITE, 22)); c.addView(r);
            if (day == 0) { LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(6)); bl.topMargin = dp(9); c.addView(new Glass.Bar(this, Math.min(1, p.optInt("calls") / (float) aim), Glass.ACCENT, Glass.LINE), bl); }
            r = line(); r.setPadding(0, dp(11), 0, 0); r.addView(fact("Talked", num(p.optInt("talked")), Glass.INK, 17), part()); r.addView(fact("Interested", num(p.optInt("interested")), 0xFF8DB4FF, 17), part()); r.addView(fact("Trades", num(p.optInt("done")), GREEN, 17), part()); c.addView(r);
            final int open = m.optInt("call") + m.optInt("follow") + m.optInt("interested"); TextView q = Ui.text(this, num(m.optInt("call")) + " to call, " + num(m.optInt("follow")) + " follow up, " + num(m.optInt("interested")) + " interested" + (o.optInt("due") > 0 ? ", " + o.optInt("due") + " late" : ""), 13, o.optInt("due") > 0 ? AMBER : Glass.INK2, false); q.setPadding(0, dp(9), 0, dp(11)); c.addView(q);
            r = new LinearLayout(this); String[] bn = { "List", "Calls", "Move" }; View.OnClickListener[] bg = { v -> go(new Intent(this, CallerActivity.class).putExtra("name", name)), v -> go(new Intent(this, CallerActivity.class).putExtra("page", "report").putExtra("name", name).putExtra("day", day).putExtra("from", from).putExtra("to", to)), v -> { if (open == 0) toast("No open numbers"); else share(name, open); } };
            for (int k = 0; k < 3; k++) { TextView b = Ui.text(this, bn[k], 14, Glass.INK, true); b.setGravity(Gravity.CENTER); b.setPadding(0, dp(10), 0, dp(9)); b.setBackground(Ui.tile(this, 0xFF13203F, 0xFF27407A, 13)); b.setContentDescription(bn[k] + " of " + name); b.setOnClickListener(bg[k]); LinearLayout.LayoutParams l = part(); if (k > 0) l.leftMargin = dp(8); r.addView(b, l); } c.addView(r);
        }
        JSONArray bs = j.optJSONArray("batches"); if (bs != null && bs.length() > 0) { head("Lists you gave"); LinearLayout g = group(); for (int i = 0; i < bs.length(); i++) { final JSONObject o = bs.optJSONObject(i); final int left = o.optInt("left"); String app = o.optString("app"); item(g, app.isEmpty() ? square("group", 0xFF8DB4FF, 40) : Glass.badge(this, Glass.appKey(app), Ui.appName(app), 40), num(o.optInt("all")) + " numbers", Ui.at("d MMM, h:mm a", o.optLong("t")) + "\n" + num(o.optInt("all") - left) + " called, " + num(o.optInt("done")) + " trades", left == 0 ? null : Mine.small(this, "Take back", 0xFF5E3246, v -> ask("Remove the " + num(left) + " numbers of this list nobody has called yet?", "Yes, remove", () -> post(body("drop", o.optString("id")), x -> { toast(x.optInt("removed") + " numbers removed ✓"); home(x.optJSONObject("view")); }))), null); } }
    }
    /** Numbers of one telecaller (or of nobody) go to others. */
    private void share(String who, int open) {
        final List<String> l = new ArrayList<>(on()); l.remove(who); if (l.isEmpty() && who.isEmpty()) { toast("Make a telecaller ID first"); return; } final Sheet s = sheet("swap", who.isEmpty() ? "Share numbers" : "Move " + who + "'s numbers", num(open) + " open numbers"); final Set<String> to = new LinkedHashSet<>(who.isEmpty() ? l : new ArrayList<>()); final boolean[] fresh = { false };
        final EditText n = field(s.b, "How many? (empty = all)", String.valueOf(open), "", InputType.TYPE_CLASS_NUMBER); s.b.addView(Ui.text(this, l.isEmpty() ? "They go back to nobody" : who.isEmpty() ? "To whom?" : "To whom? (nobody chosen = back to nobody)", 14, SOFT, true), wide(8)); final LinearLayout box = col(); s.b.addView(box); final Runnable[] paint = new Runnable[1];
        paint[0] = () -> { box.removeAllViews(); List<View> v = new ArrayList<>(); for (String x : l) { TextView c = chip(x, to.contains(x)); c.setContentDescription("To " + x); c.setOnClickListener(q -> { if (!to.remove(x)) to.add(x); paint[0].run(); }); v.add(c); } if (!who.isEmpty()) { TextView c = chip("Only not called yet", fresh[0]); c.setOnClickListener(q -> { fresh[0] = !fresh[0]; paint[0].run(); }); v.add(c); } wrap(box, v, 8); }; paint[0].run();
        TextView mv = big("Move", Glass.ACCENT, null); mv.setContentDescription("Move now"); s.b.addView(mv, new LinearLayout.LayoutParams(-1, -2)); mv.setOnClickListener(v -> { if (who.isEmpty() && to.isEmpty()) { toast("Choose who gets them"); return; } int k; try { k = Integer.parseInt(n.getText().toString().trim()); } catch (Exception e) { k = 0; } v.setEnabled(false); final JSONArray t = new JSONArray(); for (String x : to) t.put(x); Api.post(this, "/api/admin/callers?" + dates(), body("move", who, "to", t, "what", fresh[0] ? "new" : "open", "n", k), new Api.Done<JSONObject>() { public void ok(JSONObject j) { if (isFinishing()) return; s.d.dismiss(); toast(num(j.optInt("moved")) + " numbers moved ✓"); home(j.optJSONObject("view")); } public void fail(Exception e) { if (isFinishing()) return; v.setEnabled(true); toast(String.valueOf(e.getMessage())); } }); }); s.d.show();
    }
    private void words() {
        if (now == null) return; JSONObject o = now.optJSONObject("set"); if (o == null) o = new JSONObject(); final Sheet s = sheet("edit", "Words and target", "{name}, {caller} and {app} are filled in by the app"); int multi = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        final EditText a = field(s.b, "What to say on the call", "", o.optString("script"), multi), b = field(s.b, "WhatsApp message", "", o.optString("message"), multi), t = field(s.b, "Calls a day (target)", "100", String.valueOf(o.optInt("target", 100)), InputType.TYPE_CLASS_NUMBER); for (EditText e : new EditText[]{ a, b }) e.setTypeface(Glass.font(this, false));
        s.b.addView(big("Save", Glass.ACCENT, v -> post(body("set", body("script", a.getText().toString(), "message", b.getText().toString(), "target", t.getText().toString().trim())), j -> { s.d.dismiss(); toast("Saved ✓"); home(j.optJSONObject("view")); })), new LinearLayout.LayoutParams(-1, -2)); s.d.show();
    }

    // ---------- giving numbers ----------

    private static final int FILE = 21; private String file = "", fileName = "", app = ""; private EditText paste; private JSONObject seen; private final Set<String> gets = new LinkedHashSet<>(); private boolean chosen, busy;
    private void give() {
        String was = paste == null ? "" : paste.getText().toString(); list.removeAllViews(); if (now == null) { Api.get(this, "/api/admin/callers?range=today", answer(j -> { now = j; give(); })); tip("Loading…"); return; } if (!chosen) { gets.addAll(on()); chosen = true; }
        head("1. The list"); if (!file.isEmpty()) { LinearLayout g = group(); item(g, square("excel", GREEN, 42), fileName, "Tap to choose another file", null, v -> choose()); paste = null; }
        else { list.addView(big("Choose Excel or CSV file", 0xFF1F8A55, v -> choose()), wide(10)); paste = field(list, "or paste names and numbers", "Ramesh 9876543210\nSita 9876543211", was, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS); paste.setMinLines(4); paste.setMaxLines(9); paste.setGravity(Gravity.TOP); paste.setTypeface(Glass.font(this, false)); paste.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence s, int a, int b, int c) { } public void onTextChanged(CharSequence s, int a, int b, int c) { } public void afterTextChanged(android.text.Editable s) { if (seen != null) { seen = null; button(); } } }); }
        if (seen != null) { LinearLayout c = card(); c.addView(Ui.text(this, num(seen.optInt("fresh")) + " new numbers", 21, GREEN, true)); String x = (seen.optInt("old") > 0 ? num(seen.optInt("old")) + " are already here. " : "") + (seen.optInt("twice") > 0 ? num(seen.optInt("twice")) + " were twice in the list. " : "") + (seen.optInt("without") > 0 ? num(seen.optInt("without")) + (seen.optInt("without") == 1 ? " line has" : " lines have") + " no mobile number." : ""); if (!x.isEmpty()) c.addView(Ui.text(this, x.trim(), 13, Glass.INK2, false)); JSONArray s = seen.optJSONArray("sample"); for (int i = 0; s != null && i < s.length(); i++) { JSONObject o = s.optJSONObject(i); TextView t = one((o.optString("name").isEmpty() ? "(no name)" : o.optString("name")) + "   " + CallerActivity.pretty(o.optString("phone")) + (o.optString("info").isEmpty() ? "" : "   " + o.optString("info")), 14, SOFT, false); t.setPadding(0, dp(5), 0, 0); c.addView(t); } }
        head("2. For which app?"); List<View> v = new ArrayList<>(); TextView any = chip("Any", app.isEmpty()); any.setContentDescription("For any app"); any.setOnClickListener(x -> { app = ""; give(); }); v.add(any); JSONArray a = now.optJSONArray("apps"); for (int i = 0; a != null && i < a.length(); i++) { final JSONObject o = a.optJSONObject(i); if (o.optString("key").equals("others")) continue; TextView c = chip(o.optString("name"), o.optString("key").equals(app)); c.setContentDescription("For " + o.optString("name")); c.setOnClickListener(x -> { app = o.optString("key"); give(); }); v.add(c); } wrap(list, v, 0);
        head("3. To whom?"); v = new ArrayList<>(); for (String n : on()) { TextView c = chip((gets.contains(n) ? "✓  " : "") + n, gets.contains(n)); c.setContentDescription("To " + n); c.setOnClickListener(x -> { if (!gets.remove(n)) gets.add(n); give(); }); v.add(c); } wrap(list, v, 0); tip(on().isEmpty() ? "No telecaller yet. The numbers are kept, you share them later." : gets.isEmpty() ? "Nobody chosen: the numbers are kept, you share them later." : gets.size() == 1 ? "All numbers go to " + gets.iterator().next() + "." : "Everybody gets the same number of them."); button();
    }
    private void button() { boolean ready = seen != null && seen.optInt("fresh") > 0; TextView b = big(busy ? "Please wait…" : ready ? "Give " + num(seen.optInt("fresh")) + " numbers" : "Check the list", busy ? Glass.RAISED : ready ? 0xFF1F9D63 : Glass.ACCENT, v -> { if (!busy) send(ready); }); foot(b); }
    private void send(boolean add) {
        String text = paste == null ? "" : paste.getText().toString(); if (file.isEmpty() && text.trim().isEmpty()) { toast("Paste the list or choose a file"); return; } busy = true; button(); JSONArray t = new JSONArray(); for (String n : gets) t.put(n);
        Api.post(this, "/api/admin/callers", add ? body("add", true, "text", text, "file", file, "app", app, "to", t) : body("read", true, "text", text, "file", file), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (isFinishing()) return; busy = false; if (!add) { seen = j; give(); if (j.optInt("fresh") == 0) toast("All these numbers are already here"); return; }
                StringBuilder s = new StringBuilder(); JSONObject c = j.optJSONObject("counts"); if (c != null) for (java.util.Iterator<String> i = c.keys(); i.hasNext(); ) { String k = i.next(); s.append(k.isEmpty() ? "With nobody" : k).append(": ").append(num(c.optInt(k))).append("\n"); } new AlertDialog.Builder(CallersActivity.this).setTitle(num(j.optInt("added")) + " numbers given ✓").setMessage(s.toString().trim()).setCancelable(false).setPositiveButton("OK", (d, w) -> finish()).show(); }
            public void fail(Exception e) { if (isFinishing()) return; busy = false; if (e instanceof Api.Unauthorized) { login(); return; } button(); toast(String.valueOf(e.getMessage())); }
        });
    }
    private void choose() { try { startActivityForResult(Intent.createChooser(new Intent(Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), "Choose Excel or CSV"), FILE); } catch (Exception e) { toast("Could not open the files"); } }
    @Override protected void onActivityResult(int q, int r, Intent d) {
        super.onActivityResult(q, r, d); if (q != FILE || r != RESULT_OK || d == null || d.getData() == null) return; final Uri u = d.getData(); busy = true; button();
        Api.IO.execute(() -> { String b = "", n = "List"; try (InputStream in = getContentResolver().openInputStream(u)) { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] x = new byte[16384]; int k; while ((k = in.read(x)) > 0) { o.write(x, 0, k); if (o.size() > 5500000) throw new Exception("too big"); } b = Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP); } catch (Exception e) { final boolean big = "too big".equals(e.getMessage()); Api.MAIN.post(() -> { busy = false; if (isFinishing()) return; button(); toast(big ? "The file is too big (most 5 MB)" : "Could not read the file"); }); return; }
            try (android.database.Cursor c = getContentResolver().query(u, new String[]{ android.provider.OpenableColumns.DISPLAY_NAME }, null, null, null)) { if (c != null && c.moveToFirst() && c.getString(0) != null) n = c.getString(0); } catch (Exception ignored) { }
            final String f = b, m = n; Api.MAIN.post(() -> { busy = false; if (isFinishing()) return; file = f; fileName = m; seen = null; send(false); }); });
    }
}

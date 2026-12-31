package com.aisha.team;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

/** Ashish Team v6.8 (26 Dec 2026), an agent's own things on his screens: wallet, UPI payments of today, going offline with permission, and
 *  payments a teammate asks from him. */
final class Mine {
    private Mine() { }
    static JSONObject me; // from the last list answer
    private static final int GREEN = 0xFF5BE3A8, RED = 0xFFFF9DBB, AMBER = 0xFFFFD58A;

    static boolean agent(Context c) { return BuildConfig.IS_AAROHI && Api.isMember(c); }
    static boolean low() { return me != null && me.has("wallet") && me.optInt("wallet") < me.optInt("low", 20); }
    static void balance(int n) { if (me != null && me.has("wallet")) try { me.put("wallet", n); } catch (Exception ignored) { } }
    /** v8.1: a wallet can be below zero. */
    static String rs(int n) { return (n < 0 ? "−₹" : "₹") + String.format(java.util.Locale.US, "%,d", Math.abs(n)); }
    static JSONObject upi() { return me == null ? null : me.optJSONObject("upi"); }
    static boolean full() { JSONObject u = upi(); return u != null && u.optInt("limit") > 0 && u.optInt("sent") >= u.optInt("limit"); }
    static String upiText(JSONObject u) { return u == null ? "0" : u.optInt("limit") > 0 ? u.optInt("sent") + " / " + u.optInt("limit") : String.valueOf(u.optInt("sent")); }

    interface Then { void run(JSONObject j); }
    static void post(Activity a, String path, JSONObject b, Then then) {
        Api.post(a, path, b, new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (!a.isFinishing()) then.run(j); }
            public void fail(Exception e) {
                if (a.isFinishing()) return;
                if (e instanceof Api.Unauthorized) { a.startActivity(new Intent(a, LoginActivity.class)); a.finish(); return; }
                Toast.makeText(a, String.valueOf(e.getMessage()), Toast.LENGTH_LONG).show();
            }
        });
    }
    static JSONObject body(Object... kv) { JSONObject o = new JSONObject(); try { for (int i = 0; i + 1 < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]); } catch (Exception ignored) { } return o; }

    private static LinearLayout.LayoutParams part(Context c, int left) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1); l.leftMargin = Ui.dp(c, left); return l; }
    private static LinearLayout box(Context c, String label, String value, int color, int fill, int line) {
        LinearLayout b = new LinearLayout(c); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(Ui.dp(c, 14), Ui.dp(c, 8), Ui.dp(c, 12), Ui.dp(c, 7)); b.setBackground(Ui.tile(c, fill, line, 15));
        b.addView(Ui.text(c, label, 12, 0xFFC7D2E6, false));
        TextView v = Ui.text(c, value, 23, color, true); v.setSingleLine(true); v.setIncludeFontPadding(false); b.addView(v);
        return b;
    }
    static TextView small(Context c, String s, int fill, View.OnClickListener go) {
        TextView t = Ui.text(c, s, 13, 0xFFFFFFFF, true); t.setSingleLine(true); t.setGravity(Gravity.CENTER); t.setPadding(Ui.dp(c, 13), Ui.dp(c, 8), Ui.dp(c, 13), Ui.dp(c, 7)); t.setBackground(Ui.round(fill, Ui.dp(c, 11))); t.setOnClickListener(go);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.leftMargin = Ui.dp(c, 7); t.setLayoutParams(l);
        return t;
    }
    /** One line with a text and its buttons. */
    static LinearLayout line(Context c, String s, int color, int fill, int border, View... buttons) {
        LinearLayout r = new LinearLayout(c); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(Ui.dp(c, 14), Ui.dp(c, 7), Ui.dp(c, 8), Ui.dp(c, 7)); r.setBackground(Ui.tile(c, fill, border, 15));
        r.addView(Ui.text(c, s, 14, color, true), new LinearLayout.LayoutParams(0, -2, 1));
        for (View b : buttons) r.addView(b);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = Ui.dp(c, 7); r.setLayoutParams(l);
        return r;
    }

    /** Top of his list, always on the screen. */
    static void panel(Activity a, LinearLayout to, JSONObject now, Runnable again) {
        me = now; news(a);
        told(a, now);
        to.removeAllViews(); to.setVisibility(View.VISIBLE);
        LinearLayout r = new LinearLayout(a);
        if (now.has("wallet")) {
            LinearLayout w = box(a, now.optInt("wallet") < 0 ? "Wallet is below zero" : low() ? "Wallet is low" : "Wallet", rs(now.optInt("wallet")), low() ? RED : GREEN, low() ? 0xFF4A1626 : 0xFF0F3A35, low() ? 0xFFB03A5C : 0xFF1F6F60);
            w.setContentDescription("My wallet"); w.setOnClickListener(v -> { a.startActivity(new Intent(a, MoreActivity.class).putExtra("mode", "mywallet")); Fx.in(a); }); r.addView(w, part(a, 0));
        }
        if (now.optJSONObject("upi") != null) {
            LinearLayout u = box(a, full() ? "UPI limit used" : "UPI payments today", upiText(upi()), full() ? RED : 0xFFFFFFFF, 0xFF16233F, 0xFF2C4474);
            u.setContentDescription("My UPI payments"); u.setOnClickListener(v -> profile(a)); r.addView(u, part(a, r.getChildCount() > 0 ? 8 : 0));
        }
        if (r.getChildCount() > 0) to.addView(r);
        View b = offline(a, now.optJSONObject("duty"), again);
        if (b != null) to.addView(b);
        JSONObject h = now.optJSONObject("help"); JSONArray todo = h == null ? null : h.optJSONArray("todo"), mine = h == null ? null : h.optJSONArray("mine");
        for (int i = 0; todo != null && i < todo.length(); i++) {
            JSONObject o = todo.optJSONObject(i);
            to.addView(line(a, o.optString("from") + " asks you to pay\n" + what(o), 0xFFFFFFFF, 0xFF4B3510, 0xFFB7791F, small(a, "No", 0xFF5E6C8A, v -> post(a, "/api/pay-help", body("close", o.optString("id")), j -> again.run())), small(a, "Open", 0xFFB7791F, v -> open(a, o))));
        }
        for (int i = 0; mine != null && i < mine.length(); i++) {
            JSONObject o = mine.optJSONObject(i);
            if (o.optString("status").equals("refused")) to.addView(line(a, o.optString("to") + " cannot pay\n" + what(o) + ". Ask somebody else", RED, 0xFF3A1626, 0xFF7C2C48));
            else to.addView(line(a, o.optString("to") + " will pay\n" + what(o), AMBER, 0xFF16233F, 0xFF2C4474, small(a, "Cancel", 0xFF5E6C8A, v -> post(a, "/api/pay-help", body("close", o.optString("id")), j -> again.run()))));
        }
    }
    private static String what(JSONObject o) { return o.optString("user") + ", " + o.optString("appName") + (o.optInt("rs") > 0 ? " ₹" + o.optInt("rs") : ""); }
    static void profile(Activity a) { a.startActivity(Api.isMaster(a) ? new Intent(a, MoreActivity.class).putExtra("mode", "profile") : new Intent(a, MeActivity.class)); Fx.in(a); }
    private static void open(Activity a, JSONObject o) {
        a.startActivity(new Intent(a, ChatActivity.class).putExtra("id", o.optString("chatId")).putExtra("name", o.optString("user")).putExtra("helpFrom", o.optString("from")).putExtra("helpApp", o.optString("app"))); Fx.in(a);
    }

    /** The small line on top of a chat. */
    static void strip(TextView t) {
        if (me == null || (!me.has("wallet") && upi() == null)) { t.setVisibility(View.GONE); return; }
        String s = me.has("wallet") ? "Wallet " + rs(me.optInt("wallet")) : "";
        if (upi() != null) s += (s.isEmpty() ? "" : "    ·    ") + "UPI today " + upiText(upi());
        t.setText(s); t.setTextColor(Skin.c(low() || full() ? RED : GREEN)); t.setBackgroundColor(Skin.c(low() || full() ? 0xFF4A1626 : 0xFF0F3A35)); t.setVisibility(View.VISIBLE);
    }

    // ---------- going offline with permission ----------

    /** null = nothing to say (no work time now). */
    static View offline(Activity a, JSONObject duty, Runnable again) {
        long now = System.currentTimeMillis(); Duty.Day d = Duty.day(duty, now);
        if (!d.on || now >= d.end) return null;
        JSONObject b = duty.optJSONObject("break"); String st = b == null ? "" : b.optString("status"); long until = b == null ? 0 : b.optLong("until");
        View.OnClickListener end = v -> post(a, "/api/break", body("end", true), j -> { took(a, j); again.run(); });
        if (st.equals("pending") && now - b.optLong("asked") < 3600000L) return line(a, "Asked for " + MoreActivity.span(b.optInt("mins")) + " offline\nWaiting for the admin. Stay online", AMBER, 0xFF16233F, 0xFF2C4474, small(a, "Cancel", 0xFF5E6C8A, end));
        if (st.equals("accepted") && until > now) return line(a, Leave.till(b.optLong("back", until)) + (b.optString("note").isEmpty() ? "" : "\n" + b.optString("note")), GREEN, 0xFF0F3A35, 0xFF1F6F60, small(a, "I am back", 0xFF2E9465, end));
        String s = st.equals("rejected") && now - b.optLong("asked") < 3600000L ? "The admin said no to your break" : "Duty till " + Ui.time(d.end);
        return line(a, s, st.equals("rejected") && s.startsWith("The") ? RED : 0xFFFFFFFF, 0xFF16233F, 0xFF2C4474, small(a, "Go offline", 0xFFD0466A, v -> ask(a, again)));
    }
    private static void took(Context c, JSONObject j) { Duty.keep(c, j); Duty.plan(c); if (me != null) try { me.put("duty", j); } catch (Exception ignored) { } }
    static void ask(Activity a, Runnable again) {
        final int[] m = { 15, 30, 60, 120 };
        new AlertDialog.Builder(a).setTitle("How long will you be offline?").setItems(new String[]{ "15 minutes", "30 minutes", "1 hour", "2 hours", "Other time" }, (x, i) -> {
            if (i < m.length) { send(a, m[i], again); return; }
            EditText e = new EditText(a); e.setInputType(InputType.TYPE_CLASS_NUMBER); e.setHint("Minutes"); e.setContentDescription("Minutes offline");
            LinearLayout b = new LinearLayout(a); b.setPadding(Ui.dp(a, 22), Ui.dp(a, 8), Ui.dp(a, 22), 0); b.addView(e, new LinearLayout.LayoutParams(-1, -2));
            new AlertDialog.Builder(a).setTitle("How many minutes?").setView(b).setNegativeButton("Cancel", null).setPositiveButton("Ask the admin", (y, w) -> { int n; try { n = Integer.parseInt(e.getText().toString().trim()); } catch (Exception ex) { n = 0; } send(a, n, again); }).show();
        }).setNegativeButton("Cancel", null).show();
    }
    private static void send(Activity a, int mins, Runnable again) { post(a, "/api/break", body("mins", mins), j -> { took(a, j); Toast.makeText(a, "Sent to the admin. Stay online until he accepts", Toast.LENGTH_LONG).show(); again.run(); }); }

    // ---------- asking a teammate to pay ----------

    static void teammate(Activity a, String chatId, String user, JSONArray apps) {
        String[] n = new String[apps.length()]; for (int i = 0; i < n.length; i++) n[i] = apps.optJSONObject(i).optString("name");
        new AlertDialog.Builder(a).setTitle("Payment for which app?").setItems(n, (d, i) -> Api.get(a, "/api/pay-help?app=" + Api.enc(apps.optJSONObject(i).optString("key")), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                if (a.isFinishing()) return;
                JSONArray l = j.optJSONArray("agents");
                if (l == null || l.length() == 0) { new AlertDialog.Builder(a).setTitle("Nobody can pay now").setMessage("No teammate is online with UPI payments left.").setPositiveButton("OK", null).show(); return; }
                String[] who = new String[l.length()]; for (int k = 0; k < who.length; k++) who[k] = l.optJSONObject(k).optString("name") + "   (UPI today " + upiText(l.optJSONObject(k)) + ")";
                new AlertDialog.Builder(a).setTitle("Who should pay for " + user + "?").setItems(who, (d2, k) -> { String to = l.optJSONObject(k).optString("name");
                    post(a, "/api/pay-help", body("chatId", chatId, "app", apps.optJSONObject(i).optString("key"), "to", to), x -> { Api.needFresh = true; Toast.makeText(a, "Sent to " + to + ". The chat stays with you", Toast.LENGTH_LONG).show(); }); }).setNegativeButton("Cancel", null).show();
            }
            public void fail(Exception e) { if (!a.isFinishing()) Toast.makeText(a, String.valueOf(e.getMessage()), Toast.LENGTH_LONG).show(); }
        })).setNegativeButton("Cancel", null).show();
    }

    /** Messages of the admin, each shown once. */
    static void told(Activity a, JSONObject now) { praised(a, now.optJSONObject("praise")); noted(a, now.optJSONObject("notify")); }

    /** v7.3: the admin pressed the heart on his card. Shown once. */
    private static void praised(Activity a, JSONObject p) {
        if (p == null || a.isFinishing()) return;
        android.content.SharedPreferences s = a.getSharedPreferences("aisha_team", Context.MODE_PRIVATE); long t = p.optLong("t");
        if (t <= s.getLong("praise", 0)) return;
        s.edit().putLong("praise", t).apply();
        String by = p.optString("by").trim(), own = p.optString("text").trim(), text = !own.isEmpty() ? own : (by.isEmpty() ? "The admin" : by) + " likes your work today. Keep it up!";
        Alerts.tell(a, "praise", "Well done! \uD83D\uDC4F", text);
        new AlertDialog.Builder(a).setTitle("Well done! \uD83D\uDC4F").setMessage(text).setPositiveButton("Thank you", null).show();
    }

    /** v8.0: "come online" from the admin. Shown once, when he is back in the app. */
    private static void noted(Activity a, JSONObject p) {
        if (p == null || a.isFinishing()) return;
        android.content.SharedPreferences s = a.getSharedPreferences("aisha_team", Context.MODE_PRIVATE); long t = p.optLong("t");
        if (t <= s.getLong("notify", 0)) return;
        s.edit().putLong("notify", t).apply();
        new AlertDialog.Builder(a).setTitle("Message from " + (p.optString("by").trim().isEmpty() ? "the admin" : p.optString("by").trim())).setMessage(p.optString("text")).setPositiveButton("OK", null).show();
    }

    // ---------- a sound when something new is there ----------

    private static String known = null;
    private static void news(Context c) {
        StringBuilder all = new StringBuilder(); JSONObject h = me.optJSONObject("help"), d = me.optJSONObject("duty"), b = d == null ? null : d.optJSONObject("break");
        JSONArray t = h == null ? null : h.optJSONArray("todo"); java.util.List<String[]> say = new java.util.ArrayList<>();
        for (int i = 0; t != null && i < t.length(); i++) { JSONObject o = t.optJSONObject(i); all.append(o.optString("id")).append(','); say.add(new String[]{ o.optString("id"), o.optString("from") + " asks you to pay", what(o) }); }
        if (b != null) { String k = b.optLong("asked") + b.optString("status"); all.append(k).append(','); if (TextUtils.equals(b.optString("status"), "accepted")) say.add(new String[]{ k, "Your break is accepted", "You can be offline till " + Ui.time(b.optLong("until")) + "." }); else if (TextUtils.equals(b.optString("status"), "rejected")) say.add(new String[]{ k, "Your break is not accepted", "Please stay online." }); }
        if (known != null) for (String[] s : say) if (!known.contains(s[0])) Alerts.tell(c, s[0], s[1], s[2]);
        known = all.toString();
    }
}

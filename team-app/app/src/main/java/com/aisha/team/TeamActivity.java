package com.aisha.team;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Ashish Team v5.0 (25 Dec 2026), admin only. Three screens about the members, chosen by "mode":
 *  "transfer" = tick a member's chats and give them to another member, "give" = new users: how many to whom,
 *  "ids" = logins of the team. */
public class TeamActivity extends Activity {
    private String mode, member;
    private LinearLayout root, list;
    private TextView sub, main;
    private JSONArray members = new JSONArray();

    @Override protected void onResume() { super.onResume(); Ui.use(this); }
    @Override public void finish() { super.finish(); Fx.out(this); }
    private int dp(float v) { return Ui.dp(this, v); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    @Override protected void onCreate(Bundle b) {
        Ui.use(this);
        super.onCreate(b);
        if (!Api.hasSession(this) || !Api.isMaster(this)) { startActivity(new Intent(this, LoginActivity.class)); finish(); return; }
        mode = String.valueOf(getIntent().getStringExtra("mode"));
        member = getIntent().getStringExtra("member"); if (member == null) member = "";
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFocusableInTouchMode(true);
        Ui.root(root);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(14), dp(16), dp(10));
        View back = Glass.circle(this, "a_back", Glass.RAISED, Glass.INK, 44);
        back.setContentDescription("Back");
        back.setOnClickListener(v -> finish());
        top.addView(back);
        LinearLayout tc = new LinearLayout(this);
        tc.setOrientation(LinearLayout.VERTICAL); tc.setPadding(dp(12), 0, 0, 0);
        TextView title = Ui.text(this, mode.equals("transfer") ? "Transfer " + member + "'s chats" : mode.equals("give") ? "Give users" : "Team IDs", 20, Glass.INK, true);
        title.setSingleLine(true); title.setEllipsize(TextUtils.TruncateAt.END);
        tc.addView(title);
        sub = Ui.text(this, "Loading…", 13, Glass.INK2, false);
        tc.addView(sub);
        top.addView(tc, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(top);
        if (AdminActivity.now != null && AdminActivity.now.optJSONArray("members") != null) members = AdminActivity.now.optJSONArray("members");
        if (mode.equals("transfer")) transferShell(); else { scrollShell(); if (mode.equals("give")) giveShell(); }
        setContentView(root);
        reload();
    }

    private void reload() {
        if (mode.equals("ids")) {
            Api.get(this, "/api/admin/accounts", answer(j -> showIds(j.optJSONArray("accounts"))));
            return;
        }
        Api.get(this, "/api/admin/stats?range=today", answer(j -> {
            if (j.optJSONArray("members") != null) members = j.optJSONArray("members");
            if (mode.equals("give")) { JSONObject bo = j.optJSONObject("bonus"); free = bo == null ? 0 : bo.optInt("allUnassigned", bo.optInt("unassigned")); active = bo == null ? 0 : bo.optInt("allActive", bo.optInt("active")); showGive(); }
        }));
        if (mode.equals("transfer")) loadChats();
    }

    private interface Go { void run(JSONObject j); }
    private Api.Done<JSONObject> answer(Go go) {
        return new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (!isFinishing()) go.run(j); }
            public void fail(Exception e) {
                busy = false;
                if (isFinishing()) return;
                if (e instanceof Api.Unauthorized) { startActivity(new Intent(TeamActivity.this, LoginActivity.class)); finish(); return; }
                sub.setText("Failed: " + e.getMessage()); toast("Failed: " + e.getMessage()); paintMain();
            }
        };
    }
    private boolean busy;

    private void scrollShell() {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(4), dp(16), dp(20));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private void mainButton(View.OnClickListener go) {
        main = Ui.text(this, "", 15, 0xFFFFFFFF, true);
        main.setGravity(Gravity.CENTER);
        main.setPadding(dp(16), dp(15), dp(16), dp(14));
        main.setOnClickListener(go);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(16), dp(8), dp(16), dp(16));
        root.addView(main, lp);
    }
    private void paintMain() {
        if (main == null) return;
        int n = mode.equals("give") ? planned() : ticked.size();
        boolean on = n > 0 && !busy && (!mode.equals("give") || n <= free);
        main.setText(busy ? "Working…" : mode.equals("give") ? (n == 0 ? "Enter how many for each agent" : n > free ? "Only " + free + " users left" : "Give " + n + " users") : n == 0 ? "Select chats first" : "Transfer " + n + " chats");
        main.setBackground(Ui.round(on ? Glass.ACCENT : Glass.RAISED, dp(16)));
        main.setTextColor(on ? 0xFFFFFFFF : Glass.INK2);
        main.setEnabled(on);
    }

    private View avatar(String name) {
        View av = Fx.avatar(this, name, name, 40);
        ((LinearLayout.LayoutParams) av.getLayoutParams()).rightMargin = dp(12);
        return av;
    }
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(13), dp(14), dp(13));
        c.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10);
        list.addView(c, lp);
        return c;
    }
    private LinearLayout who(String name, String under) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(avatar(name));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        TextView n = Ui.text(this, name, 16, Glass.INK, true); n.setSingleLine(true); n.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(n); t.addView(Ui.text(this, under, 12, Glass.INK2, false));
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        return r;
    }
    private static int open(JSONObject m) { return m.optInt("openAll", m.optInt("assigned")); }
    private static JSONObject json(Object... kv) { JSONObject o = new JSONObject(); try { for (int i = 0; i + 1 < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]); } catch (Exception ignored) { } return o; }

    // ---------- transfer ----------

    static final class Chat { String id, name, last, time; boolean unread, replied, paid, today; }
    private final List<Chat> all = new ArrayList<>(), shown = new ArrayList<>();
    private final Set<String> ticked = new LinkedHashSet<>();
    private static final String[][] FILTERS = { {"all", "All"}, {"unread", "Unread"}, {"replied", "Replied"}, {"noreply", "No reply"}, {"paid", "Payment sent"}, {"nopaid", "No payment"}, {"today", "Active today"} };
    private String filter = "all";
    private LinearLayout chips;
    private TextView selectAll;
    private Chats chats;

    private void transferShell() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        chips = new LinearLayout(this);
        chips.setPadding(dp(16), dp(2), dp(8), dp(10));
        hs.addView(chips);
        root.addView(hs);
        selectAll = Ui.text(this, "", 14, Glass.SOFT, true);
        selectAll.setPadding(dp(18), dp(8), dp(18), dp(10));
        selectAll.setOnClickListener(v -> { if (allTicked()) for (Chat c : shown) ticked.remove(c.id); else for (Chat c : shown) ticked.add(c.id); paintChats(); });
        root.addView(selectAll);
        ListView lv = new ListView(this);
        lv.setDivider(null); lv.setDividerHeight(0);
        lv.setSelector(new android.graphics.drawable.ColorDrawable(0));
        lv.setPadding(dp(16), 0, dp(16), dp(8)); lv.setClipToPadding(false);
        chats = new Chats();
        lv.setAdapter(chats);
        root.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1));
        mainButton(v -> chooseTarget());
        paintChats();
    }

    private void loadChats() {
        Api.get(this, "/api/tq?bonusOnly=1&as=" + Api.enc(member), answer(j -> {
            JSONArray u = j.optJSONArray("users");
            String today = Ui.day(System.currentTimeMillis());
            all.clear();
            for (int i = 0; u != null && i < u.length(); i++) {
                JSONObject o = u.optJSONObject(i);
                String st = o.optString("tradeStatus");
                if (st.equals("done") || st.equals("not_interested")) continue; // finished ones stay with him: his trades are counted there
                Chat c = new Chat();
                c.id = o.optString("id"); c.name = o.optString("name");
                JSONObject l = o.optJSONObject("last");
                c.last = l == null ? "" : (l.optString("direction").equals("in") ? "" : "You: ") + l.optString("text").replace('\n', ' ');
                c.time = Ui.listTime(o.optLong("lastTime"));
                c.unread = o.optInt("unread") > 0;
                c.replied = o.optString("bonus").equals("step2");
                c.paid = st.equals("payment_sent") || String.valueOf(o.optJSONObject("trades")).contains("payment_sent");
                c.today = Ui.day(o.optLong("lastTime")).equals(today);
                all.add(c);
            }
            Set<String> ids = new LinkedHashSet<>(); for (Chat c : all) ids.add(c.id);
            ticked.retainAll(ids);
            boolean part = j.optBoolean("partial");
            sub.setText(all.size() + " open chats" + (part ? "  ·  loading replies…" : ""));
            if (part) Api.MAIN.postDelayed(() -> { if (!isFinishing() && !busy) loadChats(); }, 5000);
            paintChats();
        }));
    }

    private static boolean is(Chat c, String f) {
        switch (f) { case "unread": return c.unread; case "replied": return c.replied; case "noreply": return !c.replied; case "paid": return c.paid; case "nopaid": return !c.paid; case "today": return c.today; default: return true; }
    }
    private boolean allTicked() { if (shown.isEmpty()) return false; for (Chat c : shown) if (!ticked.contains(c.id)) return false; return true; }

    private void paintChats() {
        chips.removeAllViews();
        for (String[] f : FILTERS) {
            int n = 0; for (Chat c : all) if (is(c, f[0])) n++;
            boolean on = f[0].equals(filter);
            TextView t = Ui.text(this, f[1] + "  " + n, 13, on ? 0xFFFFFFFF : Glass.INK2, true);
            t.setPadding(dp(14), dp(9), dp(14), dp(8));
            t.setBackground(on ? Ui.round(Glass.ACCENT, dp(18)) : Ui.tile(this, Glass.CARD, Glass.LINE, 18));
            t.setContentDescription("Filter " + f[1]);
            t.setOnClickListener(v -> { filter = f[0]; paintChats(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.rightMargin = dp(8);
            chips.addView(t, lp);
        }
        shown.clear();
        for (Chat c : all) if (is(c, filter)) shown.add(c);
        selectAll.setText(shown.isEmpty() ? (all.isEmpty() ? "" : "No chats in this filter") : allTicked() ? "☑  Unselect these " + shown.size() : "☐  Select all " + shown.size());
        chats.notifyDataSetChanged();
        paintMain();
    }

    private final class Chats extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int p) { return shown.get(p); }
        public long getItemId(int p) { return p; }
        final class H { LinearLayout row; TextView box, name, last, time, tag; }
        public View getView(int p, View cv, ViewGroup parent) {
            H h;
            if (cv == null) {
                h = new H();
                h.row = new LinearLayout(TeamActivity.this);
                h.row.setGravity(Gravity.CENTER_VERTICAL);
                h.row.setPadding(dp(12), dp(11), dp(12), dp(11));
                h.box = Ui.text(TeamActivity.this, "", 14, 0xFFFFFFFF, true);
                h.box.setGravity(Gravity.CENTER); h.box.setIncludeFontPadding(false);
                LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(24), dp(24)); bl.rightMargin = dp(12);
                h.row.addView(h.box, bl);
                LinearLayout t = new LinearLayout(TeamActivity.this);
                t.setOrientation(LinearLayout.VERTICAL);
                h.name = Ui.text(TeamActivity.this, "", 15, Glass.INK, true); h.name.setSingleLine(true); h.name.setEllipsize(TextUtils.TruncateAt.END);
                h.last = Ui.text(TeamActivity.this, "", 12, Glass.INK2, false); h.last.setSingleLine(true); h.last.setEllipsize(TextUtils.TruncateAt.END);
                h.tag = Ui.text(TeamActivity.this, "", 11, Glass.SOFT, true); h.tag.setSingleLine(true);
                t.addView(h.name); t.addView(h.last); t.addView(h.tag);
                h.row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
                h.time = Ui.text(TeamActivity.this, "", 11, Glass.INK2, false); h.time.setPadding(dp(8), 0, 0, 0);
                h.row.addView(h.time);
                LinearLayout wrap = new LinearLayout(TeamActivity.this);
                wrap.setPadding(0, 0, 0, dp(7));
                wrap.addView(h.row, new LinearLayout.LayoutParams(-1, -2));
                wrap.setTag(h);
                cv = wrap;
            } else h = (H) cv.getTag();
            Chat c = shown.get(p);
            boolean on = ticked.contains(c.id);
            h.row.setBackground(Ui.tile(TeamActivity.this, on ? 0xFF13203F : Glass.CARD, on ? Glass.ACCENT : Glass.LINE, 16));
            h.box.setText(on ? "✓" : "");
            h.box.setBackground(on ? Ui.round(Glass.ACCENT, dp(8)) : Ui.tile(TeamActivity.this, 0, Glass.INK2, 8));
            h.name.setText(c.name); h.time.setText(c.time);
            h.last.setText(c.last); h.last.setVisibility(c.last.isEmpty() ? View.GONE : View.VISIBLE);
            h.tag.setText((c.unread ? "Unread · " : "") + (c.replied ? "Replied" : "No reply") + (c.paid ? " · Payment sent" : ""));
            View.OnClickListener go = v -> { if (!ticked.remove(c.id)) ticked.add(c.id); paintChats(); };
            cv.setOnClickListener(go); h.row.setOnClickListener(go); h.name.setOnClickListener(go);
            return cv;
        }
    }

    private void chooseTarget() {
        if (ticked.isEmpty() || busy) return;
        List<JSONObject> to = new ArrayList<>();
        for (int i = 0; i < members.length(); i++) { JSONObject m = members.optJSONObject(i); if (!m.optString("name").equalsIgnoreCase(member)) to.add(m); }
        if (to.isEmpty()) { toast("There is no other member"); return; }
        String[] names = new String[to.size()];
        for (int i = 0; i < names.length; i++) names[i] = to.get(i).optString("name") + "   (now " + open(to.get(i)) + " open)";
        new AlertDialog.Builder(this).setTitle("Give " + ticked.size() + " chats to?").setItems(names, (d, i) -> {
            String t = to.get(i).optString("name");
            new AlertDialog.Builder(this).setMessage("Give " + ticked.size() + " chats of " + member + " to " + t + "? They leave " + member + "'s list.")
                .setNegativeButton("No", null).setPositiveButton("Yes, transfer", (d2, w) -> {
                    JSONArray ids = new JSONArray(); for (String id : ticked) ids.put(id);
                    send(json("ids", ids, "to", t));
                }).show();
        }).setNegativeButton("Cancel", null).show();
    }

    private void send(JSONObject body) {
        busy = true; paintMain();
        Api.post(this, "/api/admin/assign", body, answer(j -> {
            busy = false; ticked.clear(); Api.needFresh = true;
            JSONObject c = j.optJSONObject("counts");
            StringBuilder s = new StringBuilder(j.optInt("changed") + " users given ✓");
            if (c != null) for (java.util.Iterator<String> it = c.keys(); it.hasNext(); ) { String k = it.next(); s.append("\n").append(k).append(": ").append(c.optInt(k)); }
            if (j.optInt("failed") > 0) s.append("\n").append(j.optInt("failed")).append(" failed, try again");
            new AlertDialog.Builder(this).setMessage(s.toString()).setPositiveButton("OK", null).show();
            plan.clear(); reload(); paintMain();
        }));
    }

    // ---------- give new users ----------

    private int free, active;
    private final Map<String, Integer> plan = new LinkedHashMap<>();
    private int planned() { int s = 0; for (int n : plan.values()) s += n; return s; }

    private void giveShell() {
        mainButton(v -> {
            StringBuilder s = new StringBuilder(); JSONArray give = new JSONArray();
            for (Map.Entry<String, Integer> e : plan.entrySet()) if (e.getValue() > 0) { s.append(e.getKey()).append(": ").append(e.getValue()).append("\n"); give.put(json("name", e.getKey(), "n", e.getValue())); }
            new AlertDialog.Builder(this).setTitle("Give " + planned() + " users?").setMessage(s.toString().trim()).setNegativeButton("No", null)
                .setPositiveButton("Yes, give", (d, w) -> send(json("give", give))).show();
        });
        showGive();
    }

    private void showGive() {
        list.removeAllViews();
        sub.setText(free + " users are with nobody yet");
        LinearLayout c = card();
        c.setBackground(Ui.vgrad(this, 0xFF2563EB, 0xFF123A9C, 0, 20));
        c.addView(Ui.text(this, String.valueOf(free), 40, 0xFFFFFFFF, true));
        c.addView(Ui.text(this, "new users left to give", 13, 0xFFD6E4FF, false));
        TextView even = Ui.text(this, "Share equally", 14, 0xFF1D4ED8, true);
        even.setGravity(Gravity.CENTER); even.setPadding(dp(14), dp(11), dp(14), dp(10));
        even.setBackground(Ui.round(0xFFFFFFFF, dp(14)));
        even.setOnClickListener(v -> { int k = members.length(); for (int i = 0; i < k; i++) plan.put(members.optJSONObject(i).optString("name"), free / k + (i < free % k ? 1 : 0)); showGive(); });
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, -2); el.topMargin = dp(12);
        c.addView(even, el);
        for (int i = 0; i < members.length(); i++) {
            JSONObject m = members.optJSONObject(i);
            String name = m.optString("name");
            LinearLayout r = who(name, "Now " + open(m) + " open users");
            EditText et = new EditText(this);
            et.setInputType(InputType.TYPE_CLASS_NUMBER);
            et.setTypeface(Glass.font(this, true)); et.setTextSize(17); et.setTextColor(Glass.INK); et.setHint("0"); et.setHintTextColor(Glass.INK2);
            et.setGravity(Gravity.CENTER); et.setBackground(Ui.tile(this, Glass.RAISED, 0xFF27407A, 12)); et.setPadding(0, dp(9), 0, dp(8));
            et.setContentDescription("Users for " + name);
            int now = plan.containsKey(name) ? plan.get(name) : 0;
            if (now > 0) et.setText(String.valueOf(now));
            et.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int d) { }
                public void onTextChanged(CharSequence s, int a, int b, int d) { }
                public void afterTextChanged(android.text.Editable s) { int n; try { n = Math.min(5000, Integer.parseInt(s.toString().trim())); } catch (Exception e) { n = 0; } plan.put(name, n); paintMain(); }
            });
            r.addView(et, new LinearLayout.LayoutParams(dp(76), -2));
            card().addView(r);
        }
        if (active > 0 && members.length() > 0) {
            TextView again = Ui.text(this, "Share all " + active + " open users again  ›", 13, Glass.SOFT, true);
            again.setPadding(dp(6), dp(10), dp(6), dp(10));
            again.setOnClickListener(v -> again());
            list.addView(again);
        }
        paintMain();
    }

    /** Everyone's open users are mixed and shared again between the members he ticks. */
    private void again() {
        String[] names = new String[members.length()]; boolean[] on = new boolean[names.length];
        for (int i = 0; i < names.length; i++) names[i] = members.optJSONObject(i).optString("name");
        new AlertDialog.Builder(this).setTitle("Between which members?").setMultiChoiceItems(names, on, (d, i, x) -> on[i] = x).setNegativeButton("Cancel", null).setPositiveButton("Next", (d, w) -> {
            JSONArray pick = new JSONArray(); for (int i = 0; i < names.length; i++) if (on[i]) pick.put(names[i]);
            if (pick.length() == 0) { toast("No member selected"); return; }
            new AlertDialog.Builder(this).setTitle("Are you sure?").setMessage("All " + active + " open users will be shared equally between " + pick.length() + " members. Done and Not interested do not change.")
                .setNegativeButton("No", null).setPositiveButton("Yes, share", (d2, w2) -> send(json("members", pick, "scope", "active"))).show();
        }).show();
    }

    // ---------- team IDs ----------

    private void showIds(JSONArray arr) {
        list.removeAllViews();
        int n = arr == null ? 0 : arr.length(), on = 0;
        for (int i = 0; i < n; i++) if (arr.optJSONObject(i).optBoolean("active")) on++;
        sub.setText(on + " active" + (n > on ? "  ·  " + (n - on) + " off" : ""));
        TextView add = Ui.text(this, "+  Add new member", 15, 0xFFFFFFFF, true);
        add.setGravity(Gravity.CENTER); add.setPadding(dp(14), dp(14), dp(14), dp(13));
        add.setBackground(Ui.round(Glass.ACCENT, dp(16)));
        add.setOnClickListener(v -> newId());
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2); al.bottomMargin = dp(12);
        list.addView(add, al);
        JSONObject tr = null; for (int i = 0; i < n; i++) if (arr.optJSONObject(i).optString("name").toLowerCase(Locale.US).startsWith("training")) { tr = arr.optJSONObject(i); break; }
        if (BuildConfig.IS_AAROHI && tr == null) { // v7.1: one ID for everybody who learns, with invented users only
            TextView t = small("Make a training ID (demo users)", v -> create("Training", "", ""));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2); tl.bottomMargin = dp(12); list.addView(t, tl);
        }
        for (int i = 0; i < n; i++) {
            JSONObject a = arr.optJSONObject(i);
            boolean live = a.optBoolean("active");
            LinearLayout c = card();
            LinearLayout r = who(a.optString("name"), "ID: " + a.optString("id"));
            TextView st = Ui.text(this, live ? "Active" : "Off", 12, live ? 0xFF5BE3A8 : 0xFFFF9DBB, true);
            st.setPadding(dp(11), dp(5), dp(11), dp(4)); st.setBackground(Ui.round(live ? 0x245BE3A8 : 0x24FF9DBB, dp(12)));
            r.addView(st);
            c.addView(r);
            LinearLayout b = new LinearLayout(this);
            b.addView(small("Change password", v -> password(a)), new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, -2, 1); sl.leftMargin = dp(8);
            b.addView(small(live ? "Turn ID off" : "Turn ID on", v -> new AlertDialog.Builder(this).setMessage(live ? "Turn off the ID of " + a.optString("name") + "? They will be logged out." : "Turn on the ID of " + a.optString("name") + "?")
                .setNegativeButton("No", null).setPositiveButton("Yes", (d, w) -> account(json("action", live ? "disable" : "enable", "id", a.optString("id")), live ? "ID off ✓" : "ID on ✓")).show()), sl);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2); bl.topMargin = dp(12);
            c.addView(b, bl);
        }
    }
    private TextView small(String s, View.OnClickListener go) {
        TextView t = Ui.text(this, s, 13, Glass.INK, true);
        t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setPadding(dp(6), dp(10), dp(6), dp(9));
        t.setBackground(Ui.tile(this, 0xFF13203F, 0xFF27407A, 13));
        t.setOnClickListener(go);
        return t;
    }
    private EditText field(LinearLayout box, String hint) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setHintTextColor(Glass.INK2); e.setSingleLine(true); e.setTextColor(Glass.INK); e.setTextSize(15); e.setTypeface(Glass.font(this, false));
        box.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }
    private LinearLayout box() { LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(dp(22), dp(8), dp(22), 0); return b; }

    private void newId() { newId("", "", "", ""); }
    /** v7.1: only the name is needed. After an error the form comes back with what was written. */
    private void newId(String n0, String i0, String p0, String error) {
        LinearLayout b = box();
        if (!error.isEmpty()) b.addView(Ui.text(this, error, 14, 0xFFFF9DBB, true));
        EditText name = field(b, "Name (e.g. Rahul)"), id = field(b, "Login ID (leave empty: made for you)"), pw = field(b, "Password (leave empty: made for you)");
        name.setText(n0); id.setText(i0); pw.setText(p0);
        TextView tip = Ui.text(this, "Write only the name. For an old member use the same name, so the users stay with them.", 12, Glass.INK2, false); tip.setPadding(0, dp(8), 0, 0);
        b.addView(tip);
        new AlertDialog.Builder(this).setTitle("New member").setView(b).setNegativeButton("Cancel", null)
            .setPositiveButton("Create", (d, w) -> create(name.getText().toString().trim(), id.getText().toString().trim(), pw.getText().toString())).show();
    }
    private void create(String name, String id, String pw) {
        if (name.isEmpty()) { newId(name, id, pw, "Write the name"); return; }
        Api.post(this, "/api/admin/accounts", json("action", "create", "name", name, "id", id, "password", pw), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (isFinishing()) return; showIds(j.optJSONArray("accounts")); login(j.optJSONObject("login")); }
            public void fail(Exception e) { if (isFinishing()) return; if (e instanceof Api.Unauthorized) { startActivity(new Intent(TeamActivity.this, LoginActivity.class)); finish(); return; } newId(name, id, pw, String.valueOf(e.getMessage())); }
        });
    }
    /** The new login, ready to send. The password is shown only now. */
    private void login(JSONObject o) {
        if (o == null) { toast("Saved ✓"); return; }
        String s = "ASHISH TEAM login\n\n" + (o.optString("link").isEmpty() ? "" : "App: " + o.optString("link") + "\n") + "ID: " + o.optString("id") + "\nPassword: " + o.optString("password");
        LinearLayout b = box(); b.addView(Ui.text(this, "ID: " + o.optString("id"), 18, Glass.INK, true)); b.addView(Ui.text(this, "Password: " + o.optString("password"), 18, Glass.INK, true));
        TextView tip = Ui.text(this, "Send it now. The password is not shown again.", 12, Glass.INK2, false); tip.setPadding(0, dp(10), 0, 0); b.addView(tip);
        new AlertDialog.Builder(this).setTitle(o.optString("name") + " can log in ✓").setView(b).setCancelable(false).setNegativeButton("Done", null)
            .setNeutralButton("Copy", (d, w) -> { ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Login", s)); toast("Copied ✓"); })
            .setPositiveButton("Share", (d, w) -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s), "Send login"))).show();
    }
    private void password(JSONObject a) {
        LinearLayout b = box();
        EditText pw = field(b, "New password (leave empty: made for you)");
        new AlertDialog.Builder(this).setTitle("New password for " + a.optString("name")).setView(b).setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, w) -> Api.post(this, "/api/admin/accounts", json("action", "password", "id", a.optString("id"), "password", pw.getText().toString()), answer(j -> { showIds(j.optJSONArray("accounts")); login(j.optJSONObject("login")); }))).show();
    }
    private void account(JSONObject body, String ok) {
        Api.post(this, "/api/admin/accounts", body, answer(j -> { toast(ok); showIds(j.optJSONArray("accounts")); }));
    }
}

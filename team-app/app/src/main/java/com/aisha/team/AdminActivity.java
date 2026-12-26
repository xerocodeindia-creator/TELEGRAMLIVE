package com.aisha.team;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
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

/** Ashish Team master admin (Aarohi only, 27 Nov 2026): numbers by date, team member counts, Excel report,
 *  giving bonus users to members, and the full chat list. Opens only for the admin password login. */
public class AdminActivity extends Activity {
    private static final String[][] RANGES = { {"today", Ui.t("Today", "Aaj")}, {"yesterday", Ui.t("Yesterday", "Kal")}, {"7d", Ui.t("7 days", "7 din")}, {"month", Ui.t("Month", "Mahina")} };
    private String range = "today", from = "", to = ""; // "custom" (Ashish Team v3.0) uses from – to
    private final List<TextView> rangeChips = new ArrayList<>();
    private LinearLayout body;
    private TextView status;
    private boolean loading;
    private JSONObject last;
    private final Runnable tick = new Runnable() { public void run() { load(); if (face != null) Alerts.check(AdminActivity.this, () -> { if (front) paintFace(); }); Api.MAIN.postDelayed(this, 60000); } };

    @Override
    protected void onCreate(Bundle b) {
        Ui.use(this);
        super.onCreate(b);
        if (!Api.hasSession(this) || !Api.isMaster(this)) { startActivity(new Intent(this, LoginActivity.class)); finish(); return; }
        if (Ui.G) { glassShell(); return; }
        getWindow().setStatusBarColor(Ui.A_HERO_TOP);
        getWindow().setNavigationBarColor(Ui.A_BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.A_BG);

        // v2.7 (24 Dec 2026): dark header like the reference — deep teal-blue fading into black.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{ Ui.A_HERO_TOP, Ui.A_BG }));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(18), dp(16), dp(14), dp(10));
        LinearLayout tcol = new LinearLayout(this);
        tcol.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, BuildConfig.APP_TITLE, 26, Ui.A_TEXT, true);
        tcol.addView(title);
        tcol.addView(Ui.text(this, "Admin", 13, Ui.A_MUTED, false));
        top.addView(tcol, new LinearLayout.LayoutParams(0, -2, 1));
        TextView chats = pill("Chats", 0);
        chats.setOnClickListener(v -> startActivity(new Intent(this, ListActivity.class).putExtra("fromAdmin", true)));
        top.addView(chats);
        android.widget.ImageView logout = new android.widget.ImageView(this);
        logout.setImageResource(R.drawable.ic_a_logout);
        logout.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.A_TEXT));
        logout.setPadding(dp(10), dp(10), dp(10), dp(10));
        logout.setContentDescription("Log out");
        logout.setBackground(Ui.tile(this, 0x33FFFFFF, 0x33FFFFFF, 20));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(dp(40), dp(40)); llp.leftMargin = dp(8);
        logout.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage(Ui.t("Log out?", "Logout karein?")).setNegativeButton(Ui.t("No", "Nahi"), null)
            .setPositiveButton(Ui.t("Yes", "Haan"), (d, w) -> { Api.clearSession(this); startActivity(new Intent(this, LoginActivity.class)); finish(); }).show());
        top.addView(logout, llp);
        header.addView(top);

        LinearLayout chipsRow = new LinearLayout(this);
        chipsRow.setBackground(Ui.tile(this, 0x26FFFFFF, 0x1FFFFFFF, 22));
        chipsRow.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (String[] r : RANGES) {
            TextView tv = Ui.text(this, r[1], 13, Ui.A_TEXT, true);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(4), dp(8), dp(4), dp(8));
            String key = r[0];
            tv.setOnClickListener(v -> { range = key; paintChips(); if (!showCached(key)) body.setAlpha(0.5f); load(); });
            rangeChips.add(tv);
            chipsRow.addView(tv, new LinearLayout.LayoutParams(0, -2, 1));
        }
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.setMargins(dp(16), 0, dp(16), dp(6));
        header.addView(chipsRow, clp);
        root.addView(header);

        status = Ui.text(this, "Loading…", 12, Ui.A_MUTED, false);
        status.setPadding(dp(20), dp(2), dp(20), dp(6));
        root.addView(status);

        ScrollView sv = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), 0, dp(16), dp(32));
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        paintChips();
        showCached("today");
    }

    /** Ashish Team v2.0 (1 Dec 2026): every range is kept on the phone, so switching Today / Yesterday / 7 days / Month is instant. */
    private boolean showCached(String key) {
        if (Ui.G) { JSONObject k = keptFor(key); if (k == null) return false; render(k); return true; }
        try {
            String c = getSharedPreferences("aisha_team", MODE_PRIVATE).getString(BuildConfig.V2 ? "admin_" + key : (key.equals("today") ? "admin_today" : ""), "");
            if (!c.isEmpty()) { render(new JSONObject(c)); return true; }
        } catch (Exception ignored) { }
        return false;
    }

    /** After the first answer, fetch the other ranges in the background so they open at once. */
    private boolean preloaded;
    private void preloadOthers() {
        if (preloaded || !BuildConfig.V2) return;
        preloaded = true;
        for (String[] r : RANGES) {
            if (r[0].equals(range)) continue;
            String k = r[0];
            Api.get(this, "/api/admin/stats?range=" + k, new Api.Done<JSONObject>() {
                public void ok(JSONObject j) { getSharedPreferences("aisha_team", MODE_PRIVATE).edit().putString("admin_" + k, j.toString()).apply(); }
                public void fail(Exception e) { }
            });
        }
    }

    @Override protected void onResume() { super.onResume(); front = true; if (BuildConfig.IS_AAROHI) Ui.use(this); Api.MAIN.removeCallbacks(tick); tick.run();
        if (face == null) return;
        Api.MAIN.removeCallbacks(second); second.run(); paintFace(); Alerts.start(this); Api.MAIN.removeCallbacks(asks); asks.run();
    }
    @Override protected void onPause() { super.onPause(); front = false; Api.MAIN.removeCallbacks(tick); Api.MAIN.removeCallbacks(second); Api.MAIN.removeCallbacks(asks); }

    private boolean front; // answers that come while a chat is open are only kept, not drawn (the chat has its own colours)
    private int dp(float v) { return Ui.dp(this, v); }

    /** v2.7: color 0 = glass pill on the header, else a solid button; Ui.A_TILE = quiet dark button. */
    private TextView pill(String s, int color) {
        TextView t = Ui.text(this, s, 14, Ui.A_TEXT, true);
        t.setPadding(dp(16), dp(10), dp(16), dp(10));
        if (color == 0) t.setBackground(Ui.tile(this, 0x33FFFFFF, 0x33FFFFFF, 20));
        else if (color == Ui.A_TILE) t.setBackground(Ui.tile(this, Ui.A_TILE, Ui.A_TILE_LINE, 16));
        else t.setBackground(Ui.vgrad(this, color, color == Ui.A_BLUE ? Ui.A_BLUE_DARK : color, 0, 16));
        return t;
    }

    private void paintChips() {
        for (int i = 0; i < RANGES.length; i++) {
            boolean on = RANGES[i][0].equals(range);
            rangeChips.get(i).setTextColor(on ? 0xFF000000 : 0xCCFFFFFF);
            rangeChips.get(i).setBackground(on ? Ui.round(0xFFFFFFFF, dp(18)) : null);
        }
    }

    /** range=today … or range=custom&from=…&to=… */
    private String rangeQuery() { return "range=" + range + (range.equals("custom") ? "&from=" + from + "&to=" + to : ""); }

    private void load() {
        if (Ui.G) { loadGlass(); return; }
        if (loading) return;
        loading = true;
        final String asked = range, query = rangeQuery();
        Api.get(this, "/api/admin/stats?" + query, new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                loading = false;
                if (asked.equals("custom")) { /* own dates are not kept on the phone */ }
                else if (BuildConfig.V2) getSharedPreferences("aisha_team", MODE_PRIVATE).edit().putString("admin_" + asked, j.toString()).apply();
                else if (asked.equals("today")) getSharedPreferences("aisha_team", MODE_PRIVATE).edit().putString("admin_today", j.toString()).apply();
                if (!query.equals(rangeQuery())) { load(); return; }
                render(j);
                preloadOthers();
            }
            public void fail(Exception e) {
                loading = false;
                body.setAlpha(1f); Fx.stop(turn); live.setText("Offline"); live.setTextColor(NOT);
                if (e instanceof Api.Unauthorized) { startActivity(new Intent(AdminActivity.this, LoginActivity.class)); finish(); return; }
                status.setText(Ui.t("Could not load: ", "Could not load: ") + e.getMessage());
            }
        });
    }

    // ---------- screen ----------

    private void render(JSONObject j) {
        last = j;
        body.setAlpha(1f);
        if (Ui.G) { renderGlass(j); return; }
        body.removeAllViews();
        JSONObject r = j.optJSONObject("range");
        String label = r == null ? "" : r.optString("label");
        status.setText((r == null ? "" : r.optString("from") + (r.optString("from").equals(r.optString("to")) ? "" : Ui.t(" to ", " se ") + r.optString("to")) + "  ·  ") + Ui.t("updated ", "") + Ui.time(System.currentTimeMillis()) + Ui.t("", " update"));
        JSONObject acc = j.optJSONObject("accounts"), app = acc == null ? null : acc.optJSONObject("byApp");
        JSONArray task = acc == null ? null : acc.optJSONArray("byTask");
        JSONObject tr = j.optJSONObject("trade"), bo = j.optJSONObject("bonus");

        // v2.7 (24 Dec 2026): hero card — the big number is accounts, the three tiles under it are tasks 1–3.
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(16), dp(18), dp(16), dp(16));
        hero.setBackground(Ui.vgrad(this, Ui.A_HERO_TOP, Ui.A_HERO_BOTTOM, Ui.A_HERO_LINE, 26));
        LinearLayout big = new LinearLayout(this);
        big.setGravity(Gravity.CENTER_VERTICAL);
        int total = acc == null ? 0 : acc.optInt("total");
        TextView bigN = Ui.text(this, String.valueOf(total), 54, Ui.A_TEXT, true);
        bigN.setIncludeFontPadding(false);
        big.addView(bigN);
        TextView bigL = Ui.text(this, "Accounts\n" + (label.isEmpty() ? "" : label.toLowerCase(java.util.Locale.ROOT)) + "  ›", 18, Ui.A_TEXT, true);
        bigL.setLineSpacing(0, 0.95f);
        bigL.setPadding(dp(12), 0, 0, 0);
        big.addView(bigL);
        if (BuildConfig.V2) { View.OnClickListener open = v -> showList("accounts", "Accounts", total); big.setOnClickListener(open); bigN.setOnClickListener(open); bigL.setOnClickListener(open); }
        hero.addView(big);
        LinearLayout heroTiles = new LinearLayout(this);
        heroTiles.setPadding(0, dp(14), 0, 0);
        for (int t = 0; t < 3; t++) {
            int n = task == null ? 0 : task.optInt(t);
            View tl = tile("Task " + (t + 1), n, Ui.A_TEXT, "task:" + (t + 1), 0xCC0B141B, 0xFF1F3A4A);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (t < 2) lp.rightMargin = dp(8);
            heroTiles.addView(tl, lp);
        }
        hero.addView(heroTiles);
        body.addView(hero);

        section(Ui.t("Overview", "Overview"));
        JSONArray names = acc == null ? null : acc.optJSONArray("apps");
        if (names == null || names.length() == 0) names = new JSONArray().put("Angel One").put("Choice FinX").put("HDFC SKY");
        List<View> ov = new ArrayList<>();
        ov.add(highlight(Ui.t("New leads", "Naye leads"), j.optInt("leads"), "leads"));
        for (int i = 0; i < names.length(); i++) ov.add(tile(names.optString(i), app == null ? 0 : app.optInt(names.optString(i)), Ui.A_TEXT, "app:" + names.optString(i)));
        grid(ov);

        section("Trade / Funds");
        row(tile(Ui.t("Funds sent", "Funds bheja"), tr == null ? 0 : tr.optInt("payment"), Ui.A_AMBER, "payment"), tile(Ui.t("Trade done", "Trade done"), tr == null ? 0 : tr.optInt("done"), Ui.A_GREEN, "done"), tile(Ui.t("Not interested", "Not int"), tr == null ? 0 : tr.optInt("notInt"), Ui.A_RED, "notInt"));

        section(Ui.t("Bonus users", "Bonus users"));
        List<View> bv = new ArrayList<>();
        bv.add(tile(Ui.t("Sent", "Bheje"), bo == null ? 0 : bo.optInt("total"), Ui.A_TEXT, "bonus:sent"));
        bv.add(tile(Ui.t("Replied", "Reply aaya"), bo == null ? 0 : bo.optInt("replied"), Ui.A_GREEN, "bonus:replied"));
        bv.add(tile(Ui.t("No reply", "Reply nahi"), bo == null ? 0 : bo.optInt("noReply"), Ui.A_AMBER, "bonus:noReply"));
        bv.add(tile(Ui.t("Open", "Open"), bo == null ? 0 : bo.optInt("active"), Ui.A_TEXT, "bonus:open"));
        bv.add(tile(Ui.t("Not given to anyone", "Kisi ko nahi diye"), bo == null ? 0 : bo.optInt("unassigned"), Ui.A_BLUE, "bonus:unassigned"));
        grid(bv);

        section(Ui.t("Actions", "Actions"));
        LinearLayout actions = new LinearLayout(this);
        TextView excel = pill("Excel report", Ui.A_BLUE);
        excel.setGravity(Gravity.CENTER);
        excel.setOnClickListener(v -> openReport());
        TextView split = pill(Ui.t("Give users", "Give users"), Ui.A_TILE);
        split.setGravity(Gravity.CENTER);
        split.setOnClickListener(v -> splitDialog());
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, -2, 1); a1.rightMargin = dp(8);
        actions.addView(excel, a1);
        actions.addView(split, new LinearLayout.LayoutParams(0, -2, 1));
        body.addView(actions);
        actionRow(Ui.t("Send bonus / custom message", "Bonus message bhejo"), v -> bonusDialog(""));
        if (BuildConfig.V24) {
            // 2 Dec 2026: the message that goes after the payment screenshot — one per app, changed here.
            actionRow(Ui.t("Payment messages", "Payment messages"), v -> paymentMessages());
            // 2 Dec 2026: each team member gets his own ID + password from here.
            actionRow(Ui.t("Team IDs", "Team IDs"), v -> teamIds());
        }

        section(Ui.t("Team members", "Team members"));
        JSONArray ms = j.optJSONArray("members");
        if (ms == null || ms.length() == 0) body.addView(Ui.text(this, Ui.t("No team members yet. Anyone who logs in to the app with a name shows here.", "Abhi koi team member nahi. Jo bhi app mein naam se login karega, yahan aa jayega."), 13, Ui.A_MUTED, false));
        LinearLayout head = memberRow(Ui.t("Name", "Naam"), Ui.t("Open", "Users"), "Funds", "Done", "N.I.", Ui.t("Today", "Aaj"), true, null);
        body.addView(head);
        for (int i = 0; ms != null && i < ms.length(); i++) {
            JSONObject m = ms.optJSONObject(i);
            int tg = m.optInt("target");
            LinearLayout rw = memberRow(m.optString("name"), String.valueOf(m.optInt("assigned")), String.valueOf(m.optInt("payment")), String.valueOf(m.optInt("done")),
                String.valueOf(m.optInt("notInt")), m.optInt("todayDone") + "/" + (tg > 0 ? tg : "–"), false, m);
            rw.setOnClickListener(v -> memberDialog(m));
            body.addView(rw);
        }
        TextView hint = Ui.text(this, Ui.t("Tap a name for target / users. Tap a number to see those people.", "Member pe tap karo: target set karo, users dusre ko do ya wapas lo."), 12, Ui.A_MUTED, false);
        hint.setPadding(dp(4), dp(8), dp(4), 0);
        body.addView(hint);
    }

    // ---------- Ashish Team v5.0 (25 Dec 2026): blue-black admin home ----------
    // v6.0 order: name + buttons, clock, dates, accounts (water), three facts, trade messages, quick actions, members, leaderboard.

    private TextView customChip;
    private ScrollView page;
    private TextView when, clock, live;
    private View liveDot;
    private android.widget.FrameLayout face, bell;
    private View bellDot, turn;
    private int online;
    private JSONObject pace; // now against the last days, and the forecast
    private static float waterAt = 0; private static int shownAccounts = -1;
    private static final int DONE = 0xFF5BE3A8, FUNDS = 0xFF9CC3FF, NOT = 0xFFFF9DBB;
    /** The answers of the four buttons, kept in memory: a change of dates never waits. */
    private final java.util.Map<String, JSONObject> kept = new java.util.HashMap<>();
    static JSONObject now; // last "today" answer, used at once by the member screens
    private String shownText = "";
    private long loadedAt;

    private void glassShell() {
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        Ui.root(frame);
        page = new ScrollView(this);
        page.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(14), dp(16), dp(28));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        face = new android.widget.FrameLayout(this);
        top.addView(face);
        LinearLayout hello = new LinearLayout(this);
        hello.setOrientation(LinearLayout.VERTICAL); hello.setPadding(dp(10), 0, dp(4), 0);
        String me = Api.memberName(this).trim();
        TextView hi = Ui.text(this, "Hi, " + (me.isEmpty() ? "Admin" : me), 19, Ui.TEXT, true);
        hi.setSingleLine(true); hi.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hello.addView(hi);
        hello.addView(Ui.text(this, "Admin", 12, Ui.MUTED, false));
        top.addView(hello, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout rf = Glass.circle(this, "refresh", Glass.RAISED, Glass.INK, 41);
        turn = rf.getChildAt(0);
        head(top, rf, "Refresh", () -> { Fx.spin(turn); loading = false; load(); });
        bell = new android.widget.FrameLayout(this);
        bell.addView(Glass.circle(this, "bell", Glass.RAISED, Glass.INK, 41), new android.widget.FrameLayout.LayoutParams(dp(41), dp(41)));
        bellDot = new View(this); bellDot.setBackground(Ui.round(0xFFFF5D7A, dp(5)));
        android.widget.FrameLayout.LayoutParams dl = new android.widget.FrameLayout.LayoutParams(dp(9), dp(9), Gravity.END); dl.topMargin = dp(8); dl.rightMargin = dp(9);
        bell.addView(bellDot, dl);
        bell.setLayoutParams(new LinearLayout.LayoutParams(dp(41), dp(41)));
        head(top, bell, "Alerts", () -> more("alerts"));
        head(top, Glass.circle(this, "rupee", Glass.RAISED, Glass.INK, 41), "Revenue", () -> { startActivity(new Intent(this, RevenueActivity.class)); Fx.in(this); });
        head(top, Glass.circle(this, "chat", Glass.ACCENT, 0xFFFFFFFF, 41), "Chats", () -> { startActivity(new Intent(this, ListActivity.class).putExtra("fromAdmin", true)); Fx.in(this); });
        col.addView(top);
        ask = new LinearLayout(this); ask.setOrientation(LinearLayout.VERTICAL); col.addView(ask, new LinearLayout.LayoutParams(-1, -2)); // v6.8: breaks and fines that wait for him

        // Live clock with seconds.
        LinearLayout ck = new LinearLayout(this);
        ck.setGravity(Gravity.CENTER_VERTICAL);
        ck.setPadding(dp(14), dp(10), dp(14), dp(9));
        ck.setBackground(Ui.tile(this, 0xFF111B3B, 0xFF27407A, 18));
        View ci = Glass.icon(this, "clock", Glass.SOFT, 20); ((LinearLayout.LayoutParams) ci.getLayoutParams()).rightMargin = dp(10); ck.addView(ci);
        clock = Ui.text(this, "", 21, 0xFFFFFFFF, true); clock.setSingleLine(true); clock.setIncludeFontPadding(false); clock.setFontFeatureSettings("tnum");
        ck.addView(clock, new LinearLayout.LayoutParams(0, -2, 1));
        when = Ui.text(this, "", 13, Glass.INK2, false); when.setSingleLine(true); ck.addView(when);
        View ld = new View(this); ld.setBackground(Ui.round(DONE, dp(4))); LinearLayout.LayoutParams lp0 = new LinearLayout.LayoutParams(dp(8), dp(8)); lp0.leftMargin = dp(10); lp0.rightMargin = dp(5); ck.addView(ld, lp0); liveDot = ld;
        live = Ui.text(this, "Live", 13, DONE, true); ck.addView(live);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2); cl.topMargin = dp(14);
        col.addView(ck, cl);

        // All five in one line, no side scrolling.
        LinearLayout seg = new LinearLayout(this);
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        seg.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 16));
        for (String[] r : RANGES) {
            TextView tv = segment(r[1]);
            String key = r[0];
            tv.setOnClickListener(v -> { range = key; paintGlassChips(); if (!showCached(key)) body.setAlpha(0.5f); load(); });
            rangeChips.add(tv);
            seg.addView(tv, new LinearLayout.LayoutParams(0, -2, r[0].equals("yesterday") ? 1.3f : 1));
        }
        customChip = segment("Custom");
        customChip.setOnClickListener(v -> pickCustom());
        seg.addView(customChip, new LinearLayout.LayoutParams(0, -2, 1.1f));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2); sl.topMargin = dp(12);
        col.addView(seg, sl);

        status = Ui.text(this, "Loading…", 12, Ui.MUTED, false);
        status.setPadding(dp(4), dp(8), 0, dp(8));
        col.addView(status);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        col.addView(body);
        page.addView(col);
        frame.addView(page, new android.widget.FrameLayout.LayoutParams(-1, -1));

        setContentView(frame);
        paintGlassChips();
        showCached("today");
    }

    private void head(LinearLayout top, View b, String name, Runnable go) {
        ((LinearLayout.LayoutParams) b.getLayoutParams()).leftMargin = dp(7);
        b.setContentDescription(name); b.setOnClickListener(v -> go.run());
        top.addView(b);
    }
    private void more(String mode) { startActivity(new Intent(this, MoreActivity.class).putExtra("mode", mode)); Fx.in(this); }
    private void paintFace() {
        if (face == null) return;
        String me = Api.memberName(this).trim();
        face.removeAllViews(); face.addView(Fx.avatar(this, Fx.ADMIN, me.isEmpty() ? "Admin" : me, 44));
        face.setContentDescription("My photo"); face.setOnClickListener(v -> more("profile"));
        bellDot.setVisibility(Alerts.unread(this) ? View.VISIBLE : View.GONE);
    }
    private final Runnable second = new Runnable() { public void run() {
        long t = System.currentTimeMillis();
        clock.setText(Ui.at("h:mm:ss", t) + " " + Ui.at("a", t).toUpperCase(java.util.Locale.ROOT));
        when.setText(Ui.at("EEE, d MMM", t));
        Api.MAIN.postDelayed(this, 1000 - t % 1000 + 5);
    } };

    private LinearLayout ask;
    private final Runnable asks = new Runnable() { public void run() {
        Api.get(AdminActivity.this, "/api/admin/breaks", new Api.Done<JSONObject>() { public void ok(JSONObject j) { if (front && !isFinishing()) paintAsks(j); } public void fail(Exception e) { } });
        Api.MAIN.postDelayed(this, 10000);
    } };
    private void paintAsks(JSONObject j) {
        ask.removeAllViews(); JSONArray b = j.optJSONArray("breaks"), a = j.optJSONArray("aways"); int n = 0;
        for (int i = 0; b != null && i < b.length(); i++) if (b.optJSONObject(i).optString("status").equals("pending")) ask.addView(MoreActivity.asked(this, b.optJSONObject(i), this::paintAsks));
        for (int i = 0; a != null && i < a.length() && n < 3; i++) if (a.optJSONObject(i).optString("status").equals("open")) { n++; ask.addView(MoreActivity.fine(this, a.optJSONObject(i), this::paintAsks)); }
    }

    private void team(String mode, String member) { startActivity(new Intent(this, TeamActivity.class).putExtra("mode", mode).putExtra("member", member)); Fx.in(this); }

    private TextView segment(String s) {
        TextView t = Ui.text(this, s, 13, Ui.TEXT, true);
        t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setPadding(0, dp(9), 0, dp(8));
        return t;
    }
    private void paintSegment(TextView t, boolean on) {
        t.setTextColor(on ? Ui.SEL_TEXT : Glass.INK2);
        t.setBackground(on ? Ui.round(Ui.SEL, dp(12)) : null);
    }
    private void paintGlassChips() {
        for (int i = 0; i < RANGES.length; i++) paintSegment(rangeChips.get(i), RANGES[i][0].equals(range));
        paintSegment(customChip, range.equals("custom"));
    }

    private void pickCustom() {
        Glass.pickRange(this, from, to, (f, t) -> { from = f; to = t; range = "custom"; paintGlassChips(); body.setAlpha(0.5f); status.setText(Glass.span(f, t) + " loading…"); load(); });
    }

    /** Dates a button means right now; a kept answer of an older day is not shown. */
    private static boolean fresh(String key, JSONObject j) {
        JSONObject r = j.optJSONObject("range");
        String want = Ui.day(System.currentTimeMillis() - (key.equals("yesterday") ? 86400000L : 0));
        return r != null && want.equals(r.optString("to"));
    }

    private void keep(JSONObject all, Object goal) {
        android.content.SharedPreferences.Editor ed = getSharedPreferences("aisha_team", MODE_PRIVATE).edit();
        for (String[] r : RANGES) {
            JSONObject o = all.optJSONObject(r[0]);
            if (o == null) continue;
            try { if (goal != null) o.put("goal", goal); } catch (Exception ignored) { }
            kept.put(r[0], o);
            ed.putString("admin_" + r[0], o.toString());
        }
        ed.putLong("admin_at", System.currentTimeMillis()).apply();
        now = kept.get("today");
    }

    private JSONObject keptFor(String key) {
        JSONObject j = kept.get(key);
        if (j == null) try {
            String c = getSharedPreferences("aisha_team", MODE_PRIVATE).getString("admin_" + key, "");
            if (!c.isEmpty()) { j = new JSONObject(c); kept.put(key, j); }
        } catch (Exception ignored) { }
        if (j == null || (!fresh(key, j) && loadedAt == 0)) return null;
        if (key.equals("today")) now = j;
        return j;
    }

    private void loadGlass() {
        if (loading) return;
        loading = true;
        final String query = rangeQuery();
        final boolean own = range.equals("custom");
        Api.get(this, "/api/admin/stats?" + (own ? query : "range=all"), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                loading = false;
                JSONObject all = j.optJSONObject("all");
                Fx.stop(turn); live.setText("Live"); live.setTextColor(DONE); if (liveDot != null) liveDot.setBackground(Ui.round(DONE, dp(4)));
                if (all != null) online = j.optInt("online");
                if (j.optJSONObject("pace") != null) pace = j.optJSONObject("pace");
                if (j.optJSONObject("photos") != null) { Fx.versions(AdminActivity.this, j.optJSONObject("photos")); paintFace(); }
                if (all != null) keep(all, j.opt("goal"));
                if (own != range.equals("custom") || (own && !query.equals(rangeQuery()))) { loadGlass(); return; }
                JSONObject show = own ? j : all == null ? j : all.optJSONObject(range);
                loadedAt = System.currentTimeMillis();
                if (show != null && front) render(show);
            }
            public void fail(Exception e) {
                loading = false;
                body.setAlpha(1f);
                if (e instanceof Api.Unauthorized) { startActivity(new Intent(AdminActivity.this, LoginActivity.class)); finish(); return; }
                // v7.1: say that the numbers are old, and try again soon instead of after a minute
                long at = loadedAt > 0 ? loadedAt : getSharedPreferences("aisha_team", MODE_PRIVATE).getLong("admin_at", 0);
                status.setText(e.getMessage() + ". Trying again" + (at > 0 ? ".\nOld numbers from " + (Ui.day(at).equals(Ui.day(System.currentTimeMillis())) ? Ui.time(at) : Ui.at("d MMM, h:mm a", at)) : ""));
                Fx.stop(turn); live.setText("Offline"); live.setTextColor(0xFFFF9DBB); if (liveDot != null) liveDot.setBackground(Ui.round(0xFFFF9DBB, dp(4)));
                Api.MAIN.postDelayed(() -> { if (front && !isFinishing()) loadGlass(); }, 10000);
            }
        });
    }

    private void renderGlass(JSONObject j) {
        JSONObject r = j.optJSONObject("range");
        String f = r == null ? "" : r.optString("from"), t = r == null ? "" : r.optString("to");
        status.setText((f.isEmpty() || range.equals("today") ? "" : Glass.span(f, t) + "  ·  ") + (loadedAt == 0 ? "Loading…" : "Updated " + Ui.time(loadedAt)));
        // Same numbers as on the screen: nothing is drawn again (before: the whole page, every minute).
        String text = range + online + j + (range.equals("today") ? pace : "") + getSharedPreferences("aisha_team", MODE_PRIVATE).getString("photos", "");
        if (text.equals(shownText) && body.getChildCount() > 0) return;
        shownText = text;
        body.removeAllViews();

        JSONObject acc = j.optJSONObject("accounts");
        accountsCard(j, acc == null ? new JSONObject() : acc, days(f, t));
        messages(j);
        quick(j);

        head("Team members", "Give users", v -> team("give", ""));
        JSONArray ms = j.optJSONArray("members");
        if (ms == null || ms.length() == 0) body.addView(Ui.text(this, "No members yet. Add one from Team IDs.", 13, Ui.MUTED, false));
        for (JSONObject m : byDone(ms)) memberCard(m);
        leaderboard(j);
    }

    /** One line per app the message was about; a new campaign gets its line by itself. */
    private void messages(JSONObject j) {
        JSONObject ma = j.optJSONObject("msgApps");
        if (ma == null) return;
        headExcel("Trade message", "Trade message Excel", v -> Glass.excel(this, "Trade message Excel", "&key=msg:sent&title=" + Api.enc("Trade message")));
        LinearLayout c = glassCard();
        LinearLayout h = new LinearLayout(this);
        h.setPadding(0, 0, 0, dp(8));
        h.addView(Ui.text(this, "App", 13, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, 1.6f));
        for (String t : new String[]{ "Sent", "Replied", "Not int" }) h.addView(mid(t, 13, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, 1));
        c.addView(h);
        for (java.util.Iterator<String> it = ma.keys(); it.hasNext(); ) {
            String a = it.next(), name = a.equals("5paisa") ? "5paisa" : a.isEmpty() ? "Other" : a.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + a.substring(1);
            JSONObject o = ma.optJSONObject(a);
            line(c, 1, Glass.LINE);
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout n = new LinearLayout(this); n.setGravity(Gravity.CENTER_VERTICAL);
            n.addView(Glass.badge(this, a, name, 28));
            TextView t = Ui.text(this, name, 15, Glass.INK, true); t.setSingleLine(true); n.addView(t);
            r.addView(n, new LinearLayout.LayoutParams(0, -2, 1.6f));
            String[][] k = { { "sent", "messages sent" }, { "replied", "replied" }, { "notInt", "not interested" } };
            int[] col = { Glass.INK, DONE, NOT };
            for (int i = 0; i < 3; i++) {
                int v = o.optInt(k[i][0]); String key = "msg:" + k[i][0] + ":" + a, title = name + ": " + k[i][1];
                TextView x = mid(num(v), 18, v == 0 ? 0xFF5E6C8A : col[i], true); x.setPadding(0, dp(13), 0, dp(12));
                x.setOnClickListener(q -> showList(key, title, v));
                r.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
            }
            c.addView(r);
        }
    }

    private void quick(JSONObject j) {
        head("Quick actions", null, null);
        LinearLayout r = new LinearLayout(this);
        r.addView(big("swap", "Transfer chats", 0xFF3B7BFF, 0xFF2456D6, v -> menu("Transfer chats", new String[]{ "Transfer chats", "Give users", "Transfer history" }, i -> { if (i == 0) fromWhom(j); else if (i == 1) team("give", ""); else more("history"); })), third(0));
        r.addView(big("send", "Messages", 0xFFC98A25, 0xFF95610F, v -> menu("Messages", new String[]{ "Bonus message", "Custom message", "Payment messages" }, i -> { if (i == 2) { paymentMessages(); return; } bonusMode = i == 0 ? "step1" : "custom"; bonusDialog(""); })), third(8));
        r.addView(big("person", "Team IDs", 0xFF2E9465, 0xFF1D6B47, v -> team("ids", "")), third(8));
        body.addView(r, new LinearLayout.LayoutParams(-1, -2));
        // v6.1: everybody of the team with online / last seen.
        LinearLayout ag = new LinearLayout(this);
        ag.setGravity(Gravity.CENTER_VERTICAL); ag.setPadding(dp(16), dp(13), dp(16), dp(12));
        ag.setBackground(Ui.vgrad(this, 0xFF6A4BE0, 0xFF4A2FB0, 0, 18));
        ag.addView(Glass.icon(this, "group", 0xFFFFFFFF, 22));
        TextView at = Ui.text(this, "All agents", 15, 0xFFFFFFFF, true); at.setPadding(dp(11), 0, 0, 0); ag.addView(at, new LinearLayout.LayoutParams(0, -2, 1));
        View gd = new View(this); gd.setBackground(Ui.round(online > 0 ? 0xFF3DDC84 : 0xFFB5A8E8, dp(5))); LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(9), dp(9)); gl.rightMargin = dp(7); ag.addView(gd, gl);
        ag.addView(Ui.text(this, online + " online  ›", 14, 0xFFFFFFFF, true));
        ag.setContentDescription("All agents"); ag.setOnClickListener(v -> more("agents"));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2); al.topMargin = dp(8);
        body.addView(ag, al);
        LinearLayout r2 = new LinearLayout(this);
        r2.addView(big("wallet", "Agent wallet", 0xFF14939B, 0xFF0C666C, v -> more("wallet")), third(0));
        r2.addView(big("alarm", "Duty & alarm", 0xFFD0466A, 0xFF962C49, v -> more("duty")), third(8));
        LinearLayout.LayoutParams r2l = new LinearLayout.LayoutParams(-1, -2); r2l.topMargin = dp(8);
        body.addView(r2, r2l);
        LinearLayout r3 = new LinearLayout(this);
        r3.addView(big("clock", "Breaks & fines", 0xFFC98A25, 0xFF95610F, v -> more("breaks")), third(0));
        r3.addView(big("rupee", "Team earnings", 0xFF2E9465, 0xFF1D6B47, v -> more("earnings")), third(8));
        LinearLayout.LayoutParams r3l = new LinearLayout.LayoutParams(-1, -2); r3l.topMargin = dp(8);
        body.addView(r3, r3l);
    }
    private interface Pick { void at(int i); }
    private void menu(String title, String[] items, Pick p) { new AlertDialog.Builder(this).setTitle(title).setItems(items, (d, i) -> p.at(i)).setNegativeButton("Cancel", null).show(); }
    private void fromWhom(JSONObject j) {
        List<JSONObject> l = byDone(j.optJSONArray("members"));
        String[] n = new String[l.size()];
        for (int i = 0; i < n.length; i++) n[i] = l.get(i).optString("name") + "   (" + l.get(i).optInt("openAll", l.get(i).optInt("assigned")) + " open)";
        menu("Transfer chats from which agent?", n, i -> team("transfer", l.get(i).optString("name")));
    }
    private View big(String icon, String label, int top, int bottom, View.OnClickListener go) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL); b.setGravity(Gravity.CENTER);
        b.setPadding(dp(4), dp(13), dp(4), dp(11));
        b.setBackground(Ui.vgrad(this, top, bottom, 0, 18));
        b.addView(Glass.icon(this, icon, 0xFFFFFFFF, 22));
        TextView t = Ui.text(this, label, 12.5f, 0xFFFFFFFF, true); t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setPadding(0, dp(6), 0, 0);
        b.addView(t);
        b.setContentDescription(label); b.setOnClickListener(go); t.setOnClickListener(go);
        return b;
    }
    private void headExcel(String s, String desc, View.OnClickListener go) {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(2), dp(18), 0, dp(9));
        h.addView(Ui.text(this, s, 17, Ui.TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout x = excelButton(false); x.setContentDescription(desc); x.setOnClickListener(go);
        h.addView(x);
        body.addView(h);
    }

    /** All apps together, always equal to the app numbers next to it. */
    static int sum(JSONObject m, String k) { return m.optJSONObject("byApp") == null ? m.optInt(k) : app(m, "angel", k) + app(m, "choice", k) + app(m, "hdfc", k) + app(m, "other", k); }
    private static int app(JSONObject m, String a, String k) { JSONObject by = m.optJSONObject("byApp"), o = by == null ? null : by.optJSONObject(a); return o == null ? 0 : o.optInt(k); }

    /** Members, most trades done first. */
    static List<JSONObject> byDone(JSONArray ms) {
        List<JSONObject> l = new ArrayList<>();
        for (int i = 0; ms != null && i < ms.length(); i++) if (ms.optJSONObject(i) != null) l.add(ms.optJSONObject(i));
        java.util.Collections.sort(l, (a, b) -> sum(b, "done") - sum(a, "done"));
        return l;
    }

    private static int days(String f, String t) {
        try {
            java.text.SimpleDateFormat d = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US); d.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            return (int) Math.max(1, (d.parse(t).getTime() - d.parse(f).getTime()) / 86400000L + 1);
        } catch (Exception e) { return 1; }
    }
    private static String num(int n) { return String.format(java.util.Locale.US, "%,d", n); }

    /** Blue card with water: the level is accounts against the goal. Tap = today against other days at the same time. */
    private void accountsCard(JSONObject j, JSONObject acc, int days) {
        int n = acc.optInt("total"), perDay = j.optInt("goal", 700), goal = Math.max(1, perDay * days);
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        float level = n / (float) goal;
        f.addView(new Fx.Water(this, waterAt, level), new android.widget.FrameLayout.LayoutParams(-1, -1)); waterAt = level;
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(15), dp(16), dp(16));
        f.addView(c, new android.widget.FrameLayout.LayoutParams(-1, -2));
        LinearLayout a = new LinearLayout(this);
        a.setGravity(Gravity.CENTER_VERTICAL);
        a.addView(Ui.text(this, "Account open", 16, 0xFFFFFFFF, true), new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout x = excelButton(true);
        x.setContentDescription("Accounts Excel");
        x.setOnClickListener(v -> Glass.excel(this, "Accounts Excel", "&key=accounts&title=" + Api.enc("Accounts")));
        a.addView(x);
        c.addView(a);
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.BOTTOM);
        TextView big = Ui.text(this, num(n), 58, 0xFFFFFFFF, true);
        big.setIncludeFontPadding(false); big.setSingleLine(true); big.setLetterSpacing(-0.03f);
        if (range.equals("today")) { if (loadedAt > 0) Fx.count(big, shownAccounts, n); shownAccounts = n; }
        b.addView(big);
        TextView g = Ui.text(this, " / " + num(goal), 19, 0xFFD6E4FF, false);
        g.setPadding(dp(4), dp(8), dp(12), dp(7)); g.setContentDescription("Change goal"); g.setOnClickListener(v -> goalDialog(perDay));
        b.addView(g);
        b.setPadding(0, dp(2), 0, dp(10));
        c.addView(b);
        View.OnClickListener open = v -> more("compare");
        if (range.equals("today")) { big.setOnClickListener(open); f.setOnClickListener(open); }
        else { View.OnClickListener l = v -> showList("accounts", "Account open", n); big.setOnClickListener(l); f.setOnClickListener(l); }
        if (range.equals("today") && pace != null && Ui.day(pace.optLong("at")).equals(Ui.day(System.currentTimeMillis()))) {
            LinearLayout two = new LinearLayout(this);
            JSONObject y = pace.optJSONObject("yesterday");
            two.addView(small("Yesterday till " + Ui.time(pace.optLong("at")).toUpperCase(java.util.Locale.ROOT), y == null ? "–" : num(y.optInt("accounts")), 0xFFFFFFFF), third(0));
            two.addView(small("Expected till 12 AM", num(Math.max(n, pace.optInt("expected"))), 0xFFFFE2A0), third(9));
            c.addView(two);
        }

        // Angel and Choice always; then the task that is live now and every app with accounts in these dates.
        LinearLayout jr = new LinearLayout(this);
        jr.setOrientation(LinearLayout.VERTICAL);
        jr.setPadding(dp(12), dp(11), dp(12), dp(12));
        jr.setBackground(Ui.tile(this, 0x4D0A1C5C, 0x336F9BFF, 18));
        TextView jt = Ui.text(this, range.equals("today") ? "Today account opening journey" : "Account opening journey", 14, 0xFFFFFFFF, true); jt.setPadding(dp(2), 0, 0, dp(9)); jr.addView(jt);
        JSONObject byApp = acc.optJSONObject("byApp");
        JSONArray names = acc.optJSONArray("apps");
        if (names == null || names.length() == 0) names = byApp == null || byApp.names() == null ? new JSONArray() : byApp.names();
        List<View> apps = new ArrayList<>();
        for (int i = 0; i < names.length(); i++) {
            String nm = names.optString(i), k = Glass.appKey(nm);
            int cnt = byApp == null ? 0 : byApp.optInt(nm);
            if (cnt > 0 || k.equals("angel") || k.equals("choice") || nm.equals(acc.optString("liveApp"))) apps.add(k.equals("angel") ? 0 : apps.size(), appTile(nm, k, cnt));
        }
        for (int i = 0; i < apps.size(); i += 2) {
            LinearLayout r = new LinearLayout(this);
            for (int k = i; k < i + 2; k++) r.addView(k < apps.size() ? apps.get(k) : new View(this), third(k > i ? 8 : 0));
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2); if (i > 0) rl.topMargin = dp(8);
            jr.addView(r, rl);
        }
        LinearLayout.LayoutParams jl = new LinearLayout.LayoutParams(-1, -2); jl.topMargin = dp(12);
        c.addView(jr, jl);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(12);
        body.addView(f, lp);

        int leads = j.optInt("leads"), phone = j.optInt("leadsWithPhone"), opened = j.optInt("leadsOpened");
        LinearLayout s = glassCard();
        s.setOrientation(LinearLayout.HORIZONTAL); s.setBaselineAligned(false);
        s.addView(fact("New leads", leads, "joined the bot", Glass.INK, "leads"), third(0));
        s.addView(fact("Number given", phone, leads > 0 ? Math.round(phone * 100f / leads) + "%" : "", Glass.INK, "leads:phone"), third(8));
        s.addView(fact("Opened a/c", opened, "new people", DONE, "leads:opened"), third(8));
    }
    private View small(String label, String v, int color) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(12), dp(9), dp(6), dp(9));
        c.setBackground(Ui.round(0x660A1746, dp(15)));
        TextView l = Ui.text(this, label, 11.5f, 0xFFD6E4FF, false); l.setSingleLine(true); l.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView n = Ui.text(this, v, 23, color, true); n.setIncludeFontPadding(false); n.setPadding(0, dp(3), 0, 0); n.setSingleLine(true);
        c.addView(l); c.addView(n);
        return c;
    }
    private View fact(String label, int n, String under, int color, String key) {
        LinearLayout c = number(label, n, 22, color, key, label);
        c.addView(Ui.text(this, under, 12, Glass.INK2, false));
        return c;
    }

    private LinearLayout excelButton(boolean solid) {
        LinearLayout x = new LinearLayout(this);
        x.setGravity(Gravity.CENTER_VERTICAL);
        x.setPadding(dp(12), dp(8), dp(14), dp(8));
        x.setBackground(solid ? Ui.round(0xFFFFFFFF, dp(18)) : Ui.tile(this, Glass.RAISED, Glass.ACCENT, 18));
        x.addView(Glass.icon(this, "excel", solid ? 0xFF1D4ED8 : Glass.SOFT, 17));
        TextView t = Ui.text(this, "Excel", 13, solid ? 0xFF1D4ED8 : Glass.INK, true); t.setPadding(dp(6), dp(1), 0, 0); t.setSingleLine(true);
        x.addView(t);
        return x;
    }

    private void goalDialog(int now) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(8), dp(22), 0);
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setText(String.valueOf(now));
        box.addView(et, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this).setTitle("Accounts goal per day").setView(box).setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, w) -> {
                int g; try { g = Integer.parseInt(et.getText().toString().trim()); } catch (Exception e) { g = 0; }
                if (g < 1) { Toast.makeText(this, "Enter a number above 0", Toast.LENGTH_LONG).show(); return; }
                Api.post(this, "/api/admin/goal", json("goal", g), done("Goal saved ✓"));
            }).show();
    }

    private View appTile(String name, String key, int n) {
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(9), dp(9), dp(10), dp(9));
        c.setBackground(Ui.tile(this, 0x800B1950, 0x336F9BFF, 14));
        String shown = name.replace(" One", "").replace(" FinX", "");
        c.addView(Glass.badge(this, key, shown, 27));
        TextView l = Ui.text(this, shown, 13, 0xFFFFFFFF, true); l.setSingleLine(true); l.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(l, new LinearLayout.LayoutParams(0, -2, 1));
        TextView v = Ui.text(this, num(n), 20, 0xFFFFFFFF, true); v.setSingleLine(true); v.setIncludeFontPadding(false);
        c.addView(v);
        View.OnClickListener open = x -> showList("app:" + name, name + " accounts", n);
        c.setOnClickListener(open); l.setOnClickListener(open); v.setOnClickListener(open);
        return c;
    }

    // ---------- leaderboard ----------

    private void leaderboard(JSONObject shown) {
        headExcel("Leaderboard", "Team trade Excel", v -> Glass.excel(this, "Team trade Excel", ""));
        LinearLayout c = glassCard();
        final JSONObject j = shown; final String at = range;
        List<JSONObject> l = byDone(j.optJSONArray("members"));
        int more = 0;
        for (JSONObject m : l) more += app(m, "hdfc", "done") + app(m, "other", "done");
        boolean other = more > 0;
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(0, 0, 0, dp(8));
        h.addView(Ui.text(this, "Member", 12, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, 2.5f));
        for (String a : new String[]{ "angel", "choice" }) {
            LinearLayout y = new LinearLayout(this);
            y.setGravity(Gravity.CENTER);
            y.addView(Glass.badge(this, a, appTitle(a), 24)); y.setContentDescription(appTitle(a));
            h.addView(y, new LinearLayout.LayoutParams(0, -2, 0.9f));
        }
        if (other) h.addView(mid("Other", 12, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, 0.9f));
        h.addView(mid("Total", 12, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, 0.9f));
        c.addView(h);
        int rank = 0;
        for (JSONObject m : l) {
            rank++;
            String n = m.optString("name");
            int a = app(m, "angel", "done"), ch = app(m, "choice", "done"), ot = app(m, "hdfc", "done") + app(m, "other", "done"), all = sum(m, "done");
            boolean first = rank == 1 && all > 0;
            if (!first) line(c, 1, Glass.LINE);
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, dp(3), 0, dp(3));
            if (first) r.setBackground(Ui.round(0xFF15275A, dp(12)));
            LinearLayout who = new LinearLayout(this);
            who.setGravity(Gravity.CENTER_VERTICAL);
            TextView no = Ui.text(this, String.valueOf(rank), 12, all > 0 && rank <= 3 ? 0xFFFFFFFF : Glass.INK2, true);
            no.setGravity(Gravity.CENTER); no.setIncludeFontPadding(false);
            no.setBackground(Ui.round(all > 0 && rank == 1 ? Glass.ACCENT : all > 0 && rank <= 3 ? 0xFF2A3D6B : Glass.RAISED, dp(12)));
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(dp(24), dp(24)); nl.rightMargin = dp(8); nl.leftMargin = dp(first ? 6 : 0);
            who.addView(no, nl);
            View dpv = Fx.avatar(this, n, n, 30); ((LinearLayout.LayoutParams) dpv.getLayoutParams()).rightMargin = dp(8); who.addView(dpv);
            TextView nm = Ui.text(this, n, 14, Glass.INK, true); nm.setSingleLine(true); nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            nm.setPadding(0, dp(8), dp(4), dp(7));
            who.addView(nm);
            r.addView(who, new LinearLayout.LayoutParams(0, -2, 2.5f));
            r.addView(cell(a, "member:" + n + ":done:angel", n + ": Angel trade", false, at), new LinearLayout.LayoutParams(0, -2, 0.9f));
            r.addView(cell(ch, "member:" + n + ":done:choice", n + ": Choice trade", false, at), new LinearLayout.LayoutParams(0, -2, 0.9f));
            if (other) r.addView(mid(String.valueOf(ot), 15, Glass.INK, false), new LinearLayout.LayoutParams(0, -2, 0.9f));
            r.addView(cell(all, "member:" + n + ":done", n + ": all trades", true, at), new LinearLayout.LayoutParams(0, -2, 0.9f));
            c.addView(r);
        }
    }
    private TextView mid(String s, int size, int color, boolean bold) { TextView t = Ui.text(this, s, size, color, bold); t.setGravity(Gravity.CENTER); t.setSingleLine(true); return t; }
    private TextView cell(int n, String key, String title, boolean total, String days) {
        TextView t = mid(String.valueOf(n), total ? 18 : 15, n == 0 ? 0xFF5E6C8A : total ? DONE : Glass.INK, true);
        t.setPadding(0, dp(8), 0, dp(7));
        t.setOnClickListener(v -> startList(key, title, n, days, rangeQuery()));
        return t;
    }
    private void line(LinearLayout c, int h, int color) { View v = new View(this); v.setBackgroundColor(color); c.addView(v, new LinearLayout.LayoutParams(-1, dp(h))); }

    private void head(String s, String link, View.OnClickListener go) {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(2), dp(18), dp(2), dp(9));
        h.addView(Ui.text(this, s, 17, Ui.TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
        if (link != null) { TextView l = Ui.text(this, link + "  ›", 13, Glass.SOFT, true); l.setPadding(dp(10), dp(6), dp(4), dp(6)); l.setOnClickListener(go); h.addView(l); }
        body.addView(h);
    }

    private LinearLayout glassCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        c.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 22));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10);
        body.addView(c, lp);
        return c;
    }

    private LinearLayout number(String label, int n, int size, int color, String key, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        TextView l = Ui.text(this, label, 12, Glass.INK2, false); l.setSingleLine(true); l.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView v = Ui.text(this, num(n), size, color, true); v.setSingleLine(true); v.setIncludeFontPadding(false); v.setPadding(0, dp(3), 0, 0);
        c.addView(l); c.addView(v);
        View.OnClickListener open = x -> showList(key, title, n);
        c.setOnClickListener(open); l.setOnClickListener(open); v.setOnClickListener(open);
        return c;
    }

    private static String suffix(String a) { return a.isEmpty() ? "" : ":" + a; }
    private static String appTitle(String a) { return a.isEmpty() ? "All apps" : a.equals("other") ? "Other" : Ui.appName(a); }

    /** One line: app on the left, then the three columns Funds, Done, Not int. */
    private LinearLayout line3(String a, JSONObject o, String key, String title) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(10), dp(9), 0, dp(9));
        LinearLayout n = new LinearLayout(this);
        n.setGravity(Gravity.CENTER_VERTICAL);
        if (a.isEmpty() || a.equals("other")) {
            View d = new View(this); d.setBackground(Ui.round(Glass.ACCENT, dp(5)));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(9), dp(9)); dl.rightMargin = dp(8);
            n.addView(d, dl);
        } else n.addView(Glass.badge(this, a, appTitle(a), 24));
        TextView t = Ui.text(this, appTitle(a), 15, Glass.INK, true); t.setSingleLine(true);
        n.addView(t);
        r.addView(n, new LinearLayout.LayoutParams(0, -2, 1.5f));
        r.addView(number("Funds", o.optInt("payment"), 20, FUNDS, key + "payment" + suffix(a), title + "funds bheje"), new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(number("Done", o.optInt("done"), 20, DONE, key + "done" + suffix(a), title + "trade done"), new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(number("Not int", o.optInt("notInt"), 20, NOT, key + "notInt" + suffix(a), title + "not interested"), new LinearLayout.LayoutParams(0, -2, 0.9f));
        return r;
    }

    // ---------- members ----------

    /** Same card as before v4 (his photo of 25 Dec): round letters, name, today, open users, bar, and the Funds / Done / Not int box. */
    private void memberCard(JSONObject m) {
        String name = m.optString("name");
        int tg = m.optInt("target"), today = m.optInt("todayDone"), open = m.optInt("assigned");
        LinearLayout c = glassCard();
        c.setOnClickListener(v -> memberDialog(m));
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        View av = Fx.avatar(this, name, name, 42);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(dp(42), dp(42)); al.rightMargin = dp(10);
        h.addView(av, al);
        LinearLayout who = new LinearLayout(this);
        who.setOrientation(LinearLayout.VERTICAL);
        TextView nm = Ui.text(this, name, 16, Glass.INK, true); nm.setSingleLine(true); nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nm.setOnClickListener(v -> memberDialog(m));
        who.addView(nm);
        who.addView(Ui.text(this, "Today " + today + (tg > 0 ? " of " + tg + (today >= tg ? "  🎯" : "") : " done"), 12, Glass.INK2, false));
        h.addView(who, new LinearLayout.LayoutParams(0, -2, 1));
        h.addView(number("Open users", open, 20, Glass.INK, "member:" + name + ":assigned", name + ": open users"));
        c.addView(h);
        if (tg > 0) { LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, dp(6)); pl.topMargin = dp(12); c.addView(new Glass.Bar(this, today / (float) tg, Glass.ACCENT, Glass.LINE), pl); }
        JSONObject o = json("payment", sum(m, "payment"), "done", sum(m, "done"), "notInt", sum(m, "notInt"));
        LinearLayout box = line3("", o, "member:" + name + ":", name + ": ");
        box.setBackground(Ui.round(Glass.RAISED, dp(14)));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2); bl.topMargin = dp(10);
        c.addView(box, bl);
        if (m.has("given")) {
            int given = m.optInt("given"), rep = m.optInt("replied");
            LinearLayout g = new LinearLayout(this);
            g.setPadding(dp(10), dp(9), dp(4), 0);
            TextView a = Ui.text(this, "Users given  " + num(given), 13, Glass.INK, false), b = Ui.text(this, "Replied  " + num(rep), 13, Glass.INK, false);
            a.setOnClickListener(v -> showList("member:" + name + ":given", name + ": users given", given));
            b.setOnClickListener(v -> showList("member:" + name + ":replied", name + ": replied", rep));
            g.addView(a, new LinearLayout.LayoutParams(0, -2, 1)); g.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
            c.addView(g);
        }
        LinearLayout b = new LinearLayout(this);
        b.addView(action("chat", "Chats", "Chats of " + name, v -> { startActivity(new Intent(this, ListActivity.class).putExtra("fromAdmin", true).putExtra("asMember", name)); Fx.in(this); }), third(0));
        b.addView(action("swap", "Transfer", "Transfer from " + name, v -> team("transfer", name)), third(8));
        b.addView(action("excel", "Excel", "Excel for " + name, v -> Glass.excel(this, name + " trades Excel: which days?", "&member=" + Api.enc(name))), third(8));
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2); fl.topMargin = dp(11);
        c.addView(b, fl);
    }
    private LinearLayout.LayoutParams third(int left) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1); lp.leftMargin = dp(left); return lp; }
    private View action(String icon, String label, String desc, View.OnClickListener go) {
        LinearLayout x = new LinearLayout(this);
        x.setGravity(Gravity.CENTER);
        x.setPadding(dp(4), dp(10), dp(4), dp(10));
        x.setBackground(Ui.tile(this, 0xFF13203F, 0xFF27407A, 13));
        x.addView(Glass.icon(this, icon, Glass.SOFT, 16));
        TextView t = Ui.text(this, label, 13, Glass.INK, true); t.setPadding(dp(6), dp(1), 0, 0); t.setSingleLine(true);
        x.addView(t);
        x.setContentDescription(desc);
        x.setOnClickListener(go);
        return x;
    }

    private void section(String s) {
        TextView t = Ui.text(this, s, 16, Ui.A_TEXT, true);
        t.setPadding(dp(4), dp(22), 0, dp(10));
        body.addView(t);
    }

    /** One full-width quiet row in the Actions section. */
    private void actionRow(String label, View.OnClickListener l) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(14), dp(16), dp(14));
        r.setBackground(Ui.tile(this, Ui.A_TILE, Ui.A_TILE_LINE, 16));
        TextView tl = Ui.text(this, label, 14, Ui.A_TEXT, true);
        tl.setOnClickListener(l);
        r.addView(tl, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(Ui.text(this, "›", 18, Ui.A_MUTED, false));
        r.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(8);
        body.addView(r, lp);
    }

    private View tile(String label, int n, int color, String key) { return tile(label, n, color, key, Ui.A_TILE, Ui.A_TILE_LINE); }

    /** v2.7: a dark number tile — label on top, big number under it. With a list key a tap opens those people. */
    private View tile(String label, int n, int color, String key, int fill, int line) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(12), dp(14));
        c.setBackground(Ui.tile(this, fill, line, 20));
        TextView l = Ui.text(this, label, 12, Ui.A_MUTED, false);
        l.setSingleLine(true);
        l.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(l);
        TextView num = Ui.text(this, String.valueOf(n), 26, color, true);
        num.setPadding(0, dp(4), 0, 0);
        c.addView(num);
        if (key != null && BuildConfig.V2) { View.OnClickListener open = v -> showList(key, label, n); c.setOnClickListener(open); num.setOnClickListener(open); l.setOnClickListener(open); }
        return c;
    }

    /** v2.7: the one bright blue tile (like "Training Load" in the reference). */
    private View highlight(String label, int n, String key) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(12), dp(14));
        c.setBackground(Ui.vgrad(this, 0xFF3AA6FF, Ui.A_BLUE_DARK, 0, 20));
        TextView l = Ui.text(this, label, 12, 0xE6FFFFFF, true);
        l.setSingleLine(true);
        c.addView(l);
        TextView num = Ui.text(this, String.valueOf(n), 26, Ui.A_TEXT, true);
        num.setPadding(0, dp(4), 0, 0);
        c.addView(num);
        if (key != null && BuildConfig.V2) { View.OnClickListener open = v -> showList(key, label, n); c.setOnClickListener(open); num.setOnClickListener(open); l.setOnClickListener(open); }
        return c;
    }

    /** Tiles two per row. */
    private void grid(List<View> tiles) {
        for (int i = 0; i < tiles.size(); i += 2) {
            if (i + 1 < tiles.size()) row(tiles.get(i), tiles.get(i + 1));
            else { View sp = new View(this); row(tiles.get(i), sp); }
        }
    }

    private void row(View... cards) {
        LinearLayout r = new LinearLayout(this);
        for (int i = 0; i < cards.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i < cards.length - 1) lp.rightMargin = dp(8);
            r.addView(cards[i], lp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(8);
        body.addView(r, lp);
    }

    private LinearLayout memberRow(String name, String users, String funds, String done, String ni, String tgt, boolean head, JSONObject m) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(14), dp(head ? 4 : 13), dp(10), dp(head ? 6 : 13));
        if (!head) r.setBackground(Ui.tile(this, Ui.A_TILE, Ui.A_TILE_LINE, 16));
        int col = head ? Ui.A_MUTED : Ui.A_TEXT;
        float sz = head ? 11 : 14;
        TextView n = Ui.text(this, name, sz, col, !head); n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(n, new LinearLayout.LayoutParams(0, -2, 2.2f));
        String[] vals = { users, funds, done, ni, tgt };
        float[] w = { 1, 1, 1, 0.9f, 1.5f };
        String[] keys = { "assigned", "payment", "done", "notInt", null };
        String[] what = { Ui.t("open users", "users"), Ui.t("funds sent", "funds"), Ui.t("trades done", "done"), Ui.t("not interested", "not int"), null };
        for (int i = 0; i < vals.length; i++) {
            TextView t = Ui.text(this, vals[i], sz, head ? col : i == 2 ? Ui.A_GREEN : col, i == 2 && !head);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            if (m != null && keys[i] != null && BuildConfig.V2) {
                String k = "member:" + m.optString("name") + ":" + keys[i], ttl = m.optString("name") + " — " + what[i];
                int cnt = Integer.parseInt(vals[i]);
                t.setOnClickListener(v -> showList(k, ttl, cnt));
            }
            r.addView(t, new LinearLayout.LayoutParams(0, -2, w[i]));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(6);
        r.setLayoutParams(lp);
        return r;
    }

    private List<String> memberNames() {
        List<String> out = new ArrayList<>();
        JSONArray ms = last == null ? null : last.optJSONArray("members");
        for (int i = 0; ms != null && i < ms.length(); i++) out.add(ms.optJSONObject(i).optString("name"));
        return out;
    }

    // ---------- actions ----------

    private void openReport() {
        Toast.makeText(this, Ui.t("Making the report…", "Report ban rahi hai…"), Toast.LENGTH_SHORT).show();
        Api.get(this, "/api/admin/report-link?" + rangeQuery(), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(j.optString("url")))); }
                catch (Exception e) { Toast.makeText(AdminActivity.this, Ui.t("Could not open the browser", "Browser nahi khula"), Toast.LENGTH_LONG).show(); }
            }
            public void fail(Exception e) { Toast.makeText(AdminActivity.this, Ui.t("Report failed: ", "Report nahi bani: ") + e.getMessage(), Toast.LENGTH_LONG).show(); }
        });
    }

    /** Choose members, then who gets split: only users not given to anyone, or everyone still open (fresh split). */
    private void splitDialog() {
        List<String> names = memberNames();
        if (names.isEmpty()) { Toast.makeText(this, Ui.t("Team members must log in to the app with their name first", "Pehle team members app mein naam se login karein"), Toast.LENGTH_LONG).show(); return; }
        String[] arr = names.toArray(new String[0]);
        boolean[] on = new boolean[arr.length];
        new AlertDialog.Builder(this).setTitle(Ui.t("Give users to which members?", "Kin members mein baantna hai?"))
            .setMultiChoiceItems(arr, on, (d, w, c) -> on[w] = c)
            .setNegativeButton("Cancel", null)
            .setPositiveButton(Ui.t("Next", "Aage"), (d, w) -> {
                JSONArray pick = new JSONArray();
                for (int i = 0; i < arr.length; i++) if (on[i]) pick.put(arr[i]);
                if (pick.length() == 0) { Toast.makeText(this, Ui.t("No member chosen", "Koi member nahi chuna"), Toast.LENGTH_SHORT).show(); return; }
                JSONObject bo = last == null ? null : last.optJSONObject("bonus");
                int un = bo == null ? 0 : bo.optInt("allUnassigned", bo.optInt("unassigned")), act = bo == null ? 0 : bo.optInt("allActive", bo.optInt("active"));
                String[] scopes = { Ui.t("Only users not given to anyone (", "Sirf jo kisi ko nahi diye (") + un + ")", Ui.t("All open users again (", "Sab open users dobara baanto (") + act + ")" };
                new AlertDialog.Builder(this).setTitle(Ui.t("Which users?", "Kaun se users?"))
                    .setItems(scopes, (d2, which) -> {
                        String scope = which == 0 ? "unassigned" : "active";
                        int n = which == 0 ? un : act;
                        new AlertDialog.Builder(this).setTitle(Ui.t("Sure?", "Pakka?"))
                            .setMessage(BuildConfig.V2 ? n + " users will be shared equally between " + pick.length() + " members. Done / Not int users do not change." : n + " users " + pick.length() + " members mein barabar baante jayenge. Done / Not int wale nahi badlenge.")
                            .setNegativeButton(Ui.t("No", "Nahi"), null)
                            .setPositiveButton(Ui.t("Yes, give", "Haan, baanto"), (d3, w3) -> assign(json("members", pick, "scope", scope)))
                            .show();
                    }).show();
            }).show();
    }

    private void memberDialog(JSONObject m) {
        String name = m.optString("name");
        int open = m.optInt("openAll", m.optInt("assigned")); // every open user of his: that is what Give / Take back changes
        if (Ui.G) {
            new AlertDialog.Builder(this).setTitle(name + " · " + open + " open users")
                .setItems(new String[]{ "View chats", "Transfer chats", "Change daily target (now " + m.optInt("target") + ")", "Take back all open users" }, (d, w) -> {
                    if (w == 0) startActivity(new Intent(this, ListActivity.class).putExtra("fromAdmin", true).putExtra("asMember", name));
                    else if (w == 1) team("transfer", name);
                    else if (w == 2) targetDialog(name, m.optInt("target"));
                    else new AlertDialog.Builder(this).setMessage("Take back " + open + " open users from " + name + "? Then all members can see them.").setNegativeButton("No", null)
                        .setPositiveButton("Yes, take back", (d2, w2) -> assign(json("clear", true, "members", new JSONArray().put(name)))).show();
                }).show();
            return;
        }
        String[] opts = BuildConfig.V2
            ? new String[] { "🎯 Set daily target (now " + m.optInt("target") + ")", "➡ Give these users to another member", "↩ Take these users back (everyone sees them)" }
            : new String[] { "🎯 Daily target set karo (abhi " + m.optInt("target") + ")", "➡ Iske users dusre member ko do", "↩ Iske users wapas lo (sab dekh payenge)" };
        if (BuildConfig.V24) { opts = java.util.Arrays.copyOf(opts, opts.length + 1); opts[opts.length - 1] = "👁 See " + name + "'s chats"; }
        new AlertDialog.Builder(this).setTitle(name + " · " + open + " open users")
            .setItems(opts, (d, which) -> {
                if (which == 3) { startActivity(new Intent(this, ListActivity.class).putExtra("fromAdmin", true).putExtra("asMember", name)); return; }
                if (which == 0) targetDialog(name, m.optInt("target"));
                else if (which == 1) moveDialog(name, open);
                else new AlertDialog.Builder(this).setMessage(BuildConfig.V2 ? "Take back " + name + "'s " + open + " open users? Everyone will see them." : name + " ke " + open + " open users wapas lein? Woh sab members ko dikhenge.")
                    .setNegativeButton(Ui.t("No", "Nahi"), null)
                    .setPositiveButton(Ui.t("Yes", "Haan"), (d2, w2) -> assign(json("clear", true, "members", new JSONArray().put(name)))).show();
            }).show();
    }

    private void targetDialog(String name, int now) {
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setText(now > 0 ? String.valueOf(now) : "");
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(et, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this).setTitle(name + (Ui.G ? ": trades per day?" : Ui.t(" — trades done per day?", " — roz kitne trade done?"))).setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, w) -> {
                int t; try { t = Integer.parseInt(et.getText().toString().trim()); } catch (Exception e) { t = 0; }
                Api.post(this, "/api/admin/members", json("name", name, "target", t), done(Ui.t("Target saved ✓", "Target save ho gaya ✓")));
            }).show();
    }

    private void moveDialog(String from, int n) {
        List<String> others = new ArrayList<>();
        for (String s : memberNames()) if (!s.equalsIgnoreCase(from)) others.add(s);
        if (others.isEmpty()) { Toast.makeText(this, Ui.t("There is no other member", "Koi dusra member nahi hai"), Toast.LENGTH_SHORT).show(); return; }
        String[] arr = others.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle(BuildConfig.V2 ? "Give " + from + "'s " + n + " users to?" : from + " ke " + n + " users kisko dein?")
            .setItems(arr, (d, which) -> new AlertDialog.Builder(this).setMessage(BuildConfig.V2 ? "Give " + from + "'s " + n + " open users to " + arr[which] + "?" : from + " ke " + n + " open users " + arr[which] + " ko de dein?")
                .setNegativeButton(Ui.t("No", "Nahi"), null)
                .setPositiveButton(Ui.t("Yes", "Haan"), (d2, w2) -> assign(json("from", from, "to", arr[which]))).show())
            .show();
    }

    private void assign(JSONObject body) {
        status.setText(Ui.t("Giving users…", "Users baante ja rahe hain…"));
        Api.post(this, "/api/admin/assign", body, new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                JSONObject c = j.optJSONObject("counts");
                StringBuilder sb = new StringBuilder(j.optInt("changed") + " users update ✓");
                if (c != null) for (java.util.Iterator<String> it = c.keys(); it.hasNext(); ) { String k = it.next(); sb.append("\n").append(k).append(": ").append(c.optInt(k)); }
                if (j.optInt("failed") > 0) sb.append("\n").append(j.optInt("failed")).append(Ui.t(" failed — press again", " fail hue — dobara dabao"));
                new AlertDialog.Builder(AdminActivity.this).setMessage(sb.toString()).setPositiveButton("OK", null).show();
                Api.needFresh = true;
                load();
            }
            public void fail(Exception e) { status.setText(""); Toast.makeText(AdminActivity.this, Ui.t("Failed: ", "Nahi hua: ") + e.getMessage(), Toast.LENGTH_LONG).show(); }
        });
    }

    // ---------- Number lists (Ashish Team v2.0, 1 Dec 2026) ----------
    // Tap any number → the same users the number counts, with phone numbers. Tap a user → open the chat.

    /** v2.7 (24 Dec 2026): the list opens on its own clean screen (search, app chips, call / WhatsApp / copy). */
    private void showList(String key, String title, int n) {
        // v2.7 / v3.3 (24 Dec 2026): both apps open the clean dark list screen (Ashish Team passes its custom dates too).
        startList(key, title, n, range, Ui.G ? rangeQuery() : "");
    }
    private void startList(String key, String title, int n, String days, String query) {
        startActivity(new Intent(this, AdminListActivity.class).putExtra("key", key).putExtra("title", title).putExtra("range", days).putExtra("count", n).putExtra("query", query));
    }

    // ---------- Bonus campaign (28 Nov 2026) + custom message (Ashish Team v2.0, 1 Dec 2026) ----------
    // Paste numbers → Check (dry run, nothing sent) → optional test to admin → Sure? → Send. Report comes on Telegram.

    private String bonusMode = "step1";
    private String customText = "";
    private boolean resend = false;
    // Ashish Team (2 Dec 2026): which app trade this message is for → tag on the user's row ("" = no tag).
    static final String[] TRADE_APP_KEYS = BuildConfig.IS_AAROHI ? new String[]{ "", "choice", "angel", "5paisa", "stocko", "hdfc", "others" } : new String[]{ "", "choice", "angel", "hdfc", "others" };
    static final String[] TRADE_APP_LABELS = BuildConfig.IS_AAROHI ? new String[]{ "No tag", "Choice", "Angel", "5paisa", "Stocko", "HDFC", "Others" } : new String[]{ "No tag", "Choice", "Angel", "HDFC", "Others" };
    private int tradeApp = 0;

    private void bonusDialog(String prefill) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText et = new EditText(this);
        et.setHint(Ui.t("Paste numbers here (with or without 91, one per line)", "Numbers yahan paste karo (91 ke saath ya bina, ek line mein ek)"));
        et.setMinLines(4);
        et.setMaxLines(8);
        et.setGravity(Gravity.TOP);
        et.setText(prefill);
        box.addView(et, new LinearLayout.LayoutParams(-1, -2));
        android.widget.RadioGroup rg = new android.widget.RadioGroup(this);
        android.widget.RadioButton r1 = new android.widget.RadioButton(this); r1.setId(1); r1.setText(Ui.t("Bonus Ready (Choice message)", "Bonus Ready (naya message)"));
        android.widget.RadioButton r2 = new android.widget.RadioButton(this); r2.setId(2); r2.setText(Ui.t("Follow-up (users who got it before)", "Follow-up (jinhe pehle bheja tha)"));
        rg.addView(r1); rg.addView(r2);
        EditText msg = new EditText(this);
        android.widget.CheckBox again = new android.widget.CheckBox(this);
        if (BuildConfig.V2) {
            android.widget.RadioButton r3 = new android.widget.RadioButton(this); r3.setId(3); r3.setText("✍ Custom message (write your own)");
            rg.addView(r3);
            msg.setHint("Your message (goes exactly as written)");
            msg.setMinLines(3);
            msg.setMaxLines(8);
            msg.setGravity(Gravity.TOP);
            msg.setText(customText);
            again.setText("Also send to users who already got it");
            again.setChecked(resend);
        }
        rg.check(bonusMode.equals("followup") ? 2 : bonusMode.equals("custom") ? 3 : 1);
        box.addView(rg);
        if (BuildConfig.V2) {
            box.addView(msg, new LinearLayout.LayoutParams(-1, -2));
            box.addView(again);
            Runnable sync = () -> { boolean custom = rg.getCheckedRadioButtonId() == 3; msg.setVisibility(custom ? View.VISIBLE : View.GONE); again.setVisibility(custom ? View.GONE : View.VISIBLE); };
            rg.setOnCheckedChangeListener((g, id) -> sync.run());
            sync.run();
        }
        android.widget.Spinner appPick = new android.widget.Spinner(this);
        if (BuildConfig.V24) {
            TextView lab = Ui.text(this, "Trade for which app? (tag on the user)", 13, Ui.MUTED, true);
            lab.setPadding(0, dp(10), 0, 0);
            box.addView(lab);
            android.widget.ArrayAdapter<String> ad = new android.widget.ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, TRADE_APP_LABELS);
            appPick.setAdapter(ad);
            appPick.setSelection(tradeApp);
            box.addView(appPick, new LinearLayout.LayoutParams(-1, -2));
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new AlertDialog.Builder(this).setTitle(Ui.t("📣 Send message", "📣 Bonus message")).setView(sv)
            .setNegativeButton("Cancel", null)
            .setPositiveButton(Ui.t("Check", "Check karo"), (d, w) -> {
                int id = rg.getCheckedRadioButtonId();
                bonusMode = id == 2 ? "followup" : id == 3 ? "custom" : "step1";
                customText = msg.getText().toString();
                resend = again.isChecked();
                if (BuildConfig.V24) tradeApp = Math.max(0, appPick.getSelectedItemPosition());
                if (bonusMode.equals("custom") && customText.trim().isEmpty()) { Toast.makeText(this, "Write the message first", Toast.LENGTH_LONG).show(); bonusDialog(et.getText().toString()); return; }
                bonusDry(et.getText().toString());
            }).show();
    }

    private JSONObject bonusBody(String numbers, String step) {
        JSONObject o = json("numbers", numbers, "mode", bonusMode, "step", step);
        try {
            if (bonusMode.equals("custom")) o.put("text", customText); else if (resend) o.put("resend", true);
            if (BuildConfig.V24 && tradeApp > 0 && !step.equals("test")) o.put("app", TRADE_APP_KEYS[tradeApp]);
        } catch (Exception ignored) { }
        return o;
    }

    private void bonusDry(String numbers) {
        status.setText(Ui.t("Checking numbers… (nothing is being sent)", "Numbers check ho rahe hain… (kuch bheja nahi ja raha)"));
        Api.post(this, "/api/admin/bonus", bonusBody(numbers, "dry"), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                status.setText("");
                int will = j.optInt("willSend");
                JSONArray nf = j.optJSONArray("notFound"), sk = j.optJSONArray("skipped"), list = j.optJSONArray("list");
                boolean en = BuildConfig.V2;
                StringBuilder sb = new StringBuilder();
                if (bonusMode.equals("custom")) sb.append("Message:\n").append(customText.trim()).append("\n\n");
                if (BuildConfig.V24) sb.append(tradeApp > 0 ? "🏷 Tag: " + TRADE_APP_LABELS[tradeApp] + " trade pending\n" : "🏷 No app tag\n");
                sb.append(en ? "Pasted: " : "Paste kiye: ").append(j.optInt("parsed")).append(" numbers\n");
                sb.append(en ? "✅ Will get it: " : "✅ Jayega: ").append(will).append("\n");
                sb.append("⏭ Skip: ").append(sk == null ? 0 : sk.length()).append("\n");
                sb.append(en ? "❓ Not in bot: " : "❓ Bot mein nahi mile: ").append(j.has("notFoundCount") ? j.optInt("notFoundCount") : nf == null ? 0 : nf.length()).append("\n");
                if (list != null && list.length() > 0) {
                    sb.append(en ? "\nWho gets it:\n" : "\nJinko jayega:\n");
                    for (int i = 0; i < Math.min(list.length(), 30); i++) { JSONObject o = list.optJSONObject(i); sb.append("• ").append(o.optString("name")).append(" (..").append(o.optString("last4")).append(")\n"); }
                    if (list.length() > 30) sb.append(en ? "… and " : "… aur ").append(list.length() - 30).append("\n");
                }
                if (sk != null && sk.length() > 0) {
                    sb.append(en ? "\nSkipped (why):\n" : "\nSkip (kyon):\n");
                    for (int i = 0; i < Math.min(sk.length(), 15); i++) { JSONObject o = sk.optJSONObject(i); sb.append("• ").append(o.optString("name")).append(" (..").append(o.optString("last4")).append(") — ").append(en ? whyEn(o.optString("why")) : o.optString("why")).append("\n"); }
                    if (sk.length() > 15) sb.append(en ? "… and " : "… aur ").append(sk.length() - 15).append("\n");
                    if (en && !bonusMode.equals("custom")) sb.append("(To include them, tick \"Also send to users who already got it\")\n");
                }
                if (nf != null && nf.length() > 0) {
                    sb.append(en ? "\nNot found:\n" : "\nNahi mile:\n");
                    for (int i = 0; i < Math.min(nf.length(), 20); i++) sb.append(nf.optString(i)).append(i < Math.min(nf.length(), 20) - 1 ? ", " : "\n");
                    if (nf.length() > 20) sb.append(en ? "… and " : "… aur ").append(nf.length() - 20).append("\n");
                }
                TextView tv = Ui.text(AdminActivity.this, sb.toString(), 14, Ui.TEXT, false);
                tv.setPadding(dp(20), dp(10), dp(20), dp(4));
                tv.setTextIsSelectable(true);
                ScrollView sv = new ScrollView(AdminActivity.this);
                sv.addView(tv);
                AlertDialog.Builder ab = new AlertDialog.Builder(AdminActivity.this).setTitle(Ui.t("Dry run — nothing sent yet", "Dry run — abhi kuch nahi gaya")).setView(sv)
                    .setNegativeButton("Cancel", null)
                    .setNeutralButton(Ui.t("Test to me", "Mujhe test"), (d, w) -> bonusTest(numbers));
                if (will > 0) ab.setPositiveButton(Ui.t("Send (", "Bhejo (") + will + ")", (d, w) -> new AlertDialog.Builder(AdminActivity.this).setTitle(Ui.t("Send now?", "Pakka bhejna hai?"))
                    .setMessage(en ? will + " users will get this message on Telegram. It cannot be undone." : will + " users ko Telegram pe message jayega. Wapas nahi hoga.")
                    .setNegativeButton(Ui.t("No", "Nahi"), null)
                    .setPositiveButton(Ui.t("Yes, send", "Haan, bhejo"), (d2, w2) -> bonusSend(numbers, will)).show());
                ab.show();
            }
            public void fail(Exception e) { status.setText(""); Toast.makeText(AdminActivity.this, Ui.t("Check failed: ", "Check nahi hua: ") + e.getMessage(), Toast.LENGTH_LONG).show(); }
        });
    }

    private static String whyEn(String why) {
        if (why.contains("pehle se")) return "already got it";
        if (why.contains("trade")) return "trade already marked";
        return why;
    }

    private void bonusTest(String numbers) {
        Api.post(this, "/api/admin/bonus", bonusBody("", "test"), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                Toast.makeText(AdminActivity.this, j.optBoolean("ok") ? Ui.t("Test message sent to your Telegram ✓", "Test message aapke Telegram pe gaya ✓") : Ui.t("Test not sent", "Test nahi gaya"), Toast.LENGTH_LONG).show();
                bonusDialog(numbers);
            }
            public void fail(Exception e) { Toast.makeText(AdminActivity.this, Ui.t("Test not sent: ", "Test nahi gaya: ") + e.getMessage(), Toast.LENGTH_LONG).show(); }
        });
    }

    private void bonusSend(String numbers, int will) {
        status.setText(Ui.t("Starting to send…", "Bhejna shuru ho raha hai…"));
        Api.post(this, "/api/admin/bonus", bonusBody(numbers, "send"), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                status.setText("");
                new AlertDialog.Builder(AdminActivity.this).setTitle(Ui.t("📣 Sending ✓", "📣 Bhejna shuru ✓"))
                    .setMessage(BuildConfig.V2
                        ? will + " users are getting the message. The full report comes to your Telegram in 1–3 minutes." + (bonusMode.equals("custom") ? "" : "\n\nThese users show in the Activate list — then use 👥 Give users to share them with the team.")
                        : will + " users ko message ja raha hai. 1–3 minute mein poori report aapke Telegram pe aayegi.\n\nYe users app mein Activate list mein aa jayenge — phir 👥 Users baanto se team ko de do.")
                    .setPositiveButton("OK", null).show();
                Api.needFresh = true;
                Api.MAIN.postDelayed(() -> load(), 60000);
            }
            public void fail(Exception e) { status.setText(""); Toast.makeText(AdminActivity.this, Ui.t("Not sent: ", "Nahi gaya: ") + e.getMessage(), Toast.LENGTH_LONG).show(); }
        });
    }

    // ---------- Team member IDs (Ashish Team, 2 Dec 2026) ----------
    private void teamIds() {
        Api.get(this, "/api/admin/accounts", new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { showIds(j.optJSONArray("accounts")); }
            public void fail(Exception e) { Toast.makeText(AdminActivity.this, "Could not load: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
        });
    }

    private void showIds(JSONArray arr) {
        int n = arr == null ? 0 : arr.length();
        String[] items = new String[n + 1];
        items[0] = "➕ New member ID";
        for (int i = 0; i < n; i++) { JSONObject a = arr.optJSONObject(i); items[i + 1] = (a.optBoolean("active") ? "✅ " : "⛔ ") + a.optString("name") + "  ·  ID: " + a.optString("id"); }
        new AlertDialog.Builder(this).setTitle("👤 Team IDs" + (n == 0 ? " — none yet (old login still works)" : ""))
            .setItems(items, (d, w) -> { if (w == 0) newIdDialog(); else idOptions(arr.optJSONObject(w - 1)); })
            .setNegativeButton("Close", null).show();
    }

    private EditText field(LinearLayout box, String hint, boolean password) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        if (password) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        box.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    private void newIdDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText name = field(box, "Member name (shown in the app, e.g. Rahul)", false);
        EditText id = field(box, "Login ID (e.g. rahul01, no spaces)", false);
        EditText pw = field(box, "Password (at least 6 characters)", true);
        box.addView(Ui.text(this, "Tip: for an old member use the same name as before — his users stay with him.", 12, Ui.MUTED, false));
        new AlertDialog.Builder(this).setTitle("➕ New member ID").setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Create", (d, w) -> accountAction(json("action", "create", "name", name.getText().toString().trim(), "id", id.getText().toString().trim(), "password", pw.getText().toString()),
                "ID created ✓ Give the member his ID + password."))
            .show();
    }

    private void idOptions(JSONObject a) {
        boolean on = a.optBoolean("active");
        String[] opts = { "🔑 Change password", on ? "⛔ Disable (logs him out)" : "✅ Enable again" };
        new AlertDialog.Builder(this).setTitle(a.optString("name") + " · ID: " + a.optString("id"))
            .setItems(opts, (d, w) -> {
                if (w == 1) { accountAction(json("action", on ? "disable" : "enable", "id", a.optString("id")), on ? "Disabled ✓" : "Enabled ✓"); return; }
                LinearLayout box = new LinearLayout(this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setPadding(dp(20), dp(8), dp(20), 0);
                EditText pw = field(box, "New password (at least 6 characters)", true);
                new AlertDialog.Builder(this).setTitle("🔑 New password — " + a.optString("name")).setView(box)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Save", (d2, w2) -> accountAction(json("action", "password", "id", a.optString("id"), "password", pw.getText().toString()), "Password changed ✓"))
                    .show();
            }).show();
    }

    private void accountAction(JSONObject body, String okMsg) {
        Api.post(this, "/api/admin/accounts", body, new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { Toast.makeText(AdminActivity.this, okMsg, Toast.LENGTH_LONG).show(); showIds(j.optJSONArray("accounts")); }
            public void fail(Exception e) { Toast.makeText(AdminActivity.this, "Not saved: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
        });
    }

    // ---------- Payment messages per app (Ashish Team, 2 Dec 2026) ----------
    private void paymentMessages() {
        Api.get(this, "/api/admin/trade-messages", new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                JSONArray arr = j.optJSONArray("templates");
                if (arr == null || arr.length() == 0) { Toast.makeText(AdminActivity.this, "No apps found", Toast.LENGTH_LONG).show(); return; }
                String[] names = new String[arr.length()];
                for (int i = 0; i < arr.length(); i++) names[i] = arr.optJSONObject(i).optString("name");
                new AlertDialog.Builder(AdminActivity.this).setTitle("⚙️ Change the payment message for")
                    .setItems(names, (d, w) -> editPaymentMessage(arr.optJSONObject(w))).show();
            }
            public void fail(Exception e) { Toast.makeText(AdminActivity.this, "Could not load: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
        });
    }

    private void editPaymentMessage(JSONObject t) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(Ui.text(this, "This message goes to the user after the payment screenshot (" + t.optString("name") + "):", 13, Ui.MUTED, true));
        EditText et = new EditText(this);
        et.setMinLines(4);
        et.setMaxLines(10);
        et.setGravity(Gravity.TOP);
        et.setText(t.optString("message"));
        box.addView(et, new LinearLayout.LayoutParams(-1, -2));
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new AlertDialog.Builder(this).setTitle("💰 " + t.optString("name") + " payment message").setView(sv)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, w) -> {
                String msg = et.getText().toString().trim();
                if (msg.isEmpty()) { Toast.makeText(this, "Write the message first", Toast.LENGTH_LONG).show(); editPaymentMessage(t); return; }
                Api.post(this, "/api/admin/trade-messages", json("app", t.optString("key"), "message", msg), new Api.Done<JSONObject>() {
                    public void ok(JSONObject j) { Toast.makeText(AdminActivity.this, t.optString("name") + " message saved ✓", Toast.LENGTH_SHORT).show(); }
                    public void fail(Exception e) { Toast.makeText(AdminActivity.this, "Not saved: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
                });
            }).show();
    }

    private Api.Done<JSONObject> done(String msg) {
        return new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { Toast.makeText(AdminActivity.this, msg, Toast.LENGTH_SHORT).show(); load(); }
            public void fail(Exception e) { Toast.makeText(AdminActivity.this, Ui.t("Failed: ", "Nahi hua: ") + e.getMessage(), Toast.LENGTH_LONG).show(); }
        };
    }

    private static JSONObject json(Object... kv) {
        JSONObject o = new JSONObject();
        try { for (int i = 0; i + 1 < kv.length; i += 2) o.put(String.valueOf(kv[i]), kv[i + 1]); } catch (Exception ignored) { }
        return o;
    }
}

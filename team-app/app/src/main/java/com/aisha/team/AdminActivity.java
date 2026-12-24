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
    private final Runnable tick = new Runnable() { public void run() { load(); Api.MAIN.postDelayed(this, 60000); } };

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

    @Override protected void onResume() { super.onResume(); Api.MAIN.removeCallbacks(tick); tick.run(); }
    @Override protected void onPause() { super.onPause(); Api.MAIN.removeCallbacks(tick); }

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
                body.setAlpha(1f);
                if (e instanceof Api.Unauthorized) { startActivity(new Intent(AdminActivity.this, LoginActivity.class)); finish(); return; }
                status.setText(Ui.t("Could not load: ", "Load nahi hua: ") + e.getMessage());
            }
        });
    }

    // ---------- screen ----------

    private void render(JSONObject j) {
        last = j;
        body.setAlpha(1f);
        body.removeAllViews();
        if (Ui.G) { renderGlass(j); return; }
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
        TextView split = pill(Ui.t("Give users", "Users baanto"), Ui.A_TILE);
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

    // ---------- Ashish Team v3.0 (24 Dec 2026): glass admin screen ----------
    // Choice and Angel are never mixed: own card for funds / done / not interested, and own box for each team member.

    private TextView customChip;

    private void glassShell() {
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        Ui.root(frame);
        page = new ScrollView(this);
        page.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(14), dp(16), dp(108));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout hello = new LinearLayout(this);
        hello.setOrientation(LinearLayout.VERTICAL);
        String me = Api.memberName(this).trim();
        TextView hi = Ui.text(this, "Hi, " + (me.isEmpty() ? "Admin" : me), 22, Ui.TEXT, true);
        hi.setSingleLine(true); hi.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hello.addView(hi);
        when = Ui.text(this, Ui.dayLabel(System.currentTimeMillis()), 13, Ui.MUTED, false);
        hello.addView(when);
        top.addView(hello, new LinearLayout.LayoutParams(0, -2, 1));
        // v4.0: Revenue (own password every time), then dates, then log out.
        View rev = Glass.circle(this, "rupee", Glass.ANGEL, Glass.NAVY, 44);
        rev.setContentDescription("Revenue");
        rev.setOnClickListener(v -> startActivity(new Intent(this, RevenueActivity.class)));
        top.addView(rev);
        View cal = Glass.circle(this, "calendar", Glass.CARD, Glass.INK, 44);
        cal.setContentDescription("Custom dates");
        ((LinearLayout.LayoutParams) cal.getLayoutParams()).leftMargin = dp(8);
        cal.setOnClickListener(v -> pickCustom());
        top.addView(cal);
        View out = Glass.circle(this, "power", Glass.CARD, Glass.INK, 44);
        out.setContentDescription("Log out");
        ((LinearLayout.LayoutParams) out.getLayoutParams()).leftMargin = dp(8);
        out.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("Log out?").setNegativeButton("No", null)
            .setPositiveButton("Yes", (d, w) -> { Api.clearSession(this); startActivity(new Intent(this, LoginActivity.class)); finish(); }).show());
        top.addView(out);
        col.addView(top);

        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setPadding(0, dp(16), 0, dp(4));
        for (String[] r : RANGES) {
            TextView tv = chip(r[1]);
            String key = r[0];
            tv.setOnClickListener(v -> { range = key; paintGlassChips(); if (!showCached(key)) body.setAlpha(0.5f); load(); });
            rangeChips.add(tv);
            chips.addView(tv);
        }
        customChip = chip("Custom");
        customChip.setOnClickListener(v -> pickCustom());
        chips.addView(customChip, 2); // after Yesterday, so it is seen without scrolling
        hs.addView(chips);
        col.addView(hs);

        status = Ui.text(this, "Loading…", 12, Ui.MUTED, false);
        status.setPadding(dp(2), dp(6), 0, dp(8));
        col.addView(status);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        col.addView(body);
        page.addView(col);
        frame.addView(page, new android.widget.FrameLayout.LayoutParams(-1, -1));

        // Bar at the bottom: dark like the cards, soft blue icons, gold for the page that is open.
        nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(dp(8), dp(6), dp(8), dp(6));
        nav.setBackground(Ui.tile(this, 0xFF133B72, Glass.LINE, 31));
        nav.setElevation(dp(8));
        android.widget.FrameLayout.LayoutParams nlp = new android.widget.FrameLayout.LayoutParams(-1, dp(62), Gravity.BOTTOM);
        nlp.setMargins(dp(16), 0, dp(16), dp(16));
        frame.addView(nav, nlp);
        paintNav();
        setContentView(frame);
        paintGlassChips();
        showCached("today");
    }

    private ScrollView page;
    private LinearLayout nav;
    private TextView when;
    private boolean teamTab; // false = Home, true = Team

    private void paintNav() {
        nav.removeAllViews();
        navItem("home", "Home", !teamTab, () -> openTab(false));
        navItem("group", "Team", teamTab, () -> openTab(true));
        navItem("chat", "Chats", false, () -> startActivity(new Intent(this, ListActivity.class).putExtra("fromAdmin", true)));
        navItem("send", "Bonus message", false, () -> bonusDialog(""));
        navItem("excel", "Excel report", false, this::openReport);
    }

    private void navItem(String icon, String label, boolean on, Runnable go) {
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER);
        b.setContentDescription(label);
        b.addView(Glass.icon(this, icon, on ? Glass.GOLD : Glass.SKY, 22));
        if (on) {
            TextView t = Ui.text(this, label, 14, Glass.GOLD, true); t.setPadding(dp(8), dp(2), 0, 0); t.setSingleLine(true);
            b.addView(t);
            b.setBackground(Ui.round(Glass.NAVY, dp(25)));
        }
        b.setOnClickListener(v -> go.run());
        nav.addView(b, new LinearLayout.LayoutParams(0, dp(48), on ? 1.9f : 1));
    }

    private void openTab(boolean team) {
        page.smoothScrollTo(0, 0);
        if (teamTab == team) return;
        teamTab = team;
        paintNav();
        page.scrollTo(0, 0);
        if (last != null) render(last);
    }

    private TextView chip(String s) {
        TextView t = Ui.text(this, s, 13, Ui.TEXT, true);
        t.setPadding(dp(15), dp(9), dp(15), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.rightMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    private void paintGlassChips() {
        for (int i = 0; i < RANGES.length; i++) paintChip(rangeChips.get(i), RANGES[i][0].equals(range));
        customChip.setText(range.equals("custom") ? Glass.span(from, to) : "Custom");
        paintChip(customChip, range.equals("custom"));
    }
    private void paintChip(TextView t, boolean on) {
        t.setTextColor(on ? Ui.SEL_TEXT : Ui.TEXT);
        t.setBackground(on ? Ui.round(Ui.SEL, dp(20)) : Glass.tint(dp(20)));
    }

    private void pickCustom() {
        Glass.pickRange(this, from, to, (f, t) -> { from = f; to = t; range = "custom"; paintGlassChips(); body.setAlpha(0.5f); status.setText("Loading " + Glass.span(f, t) + "…"); load(); });
    }

    private void renderGlass(JSONObject j) {
        JSONObject r = j.optJSONObject("range");
        String f = r == null ? "" : r.optString("from"), t = r == null ? "" : r.optString("to");
        if (!f.isEmpty()) when.setText(Glass.span(f, t));
        status.setText("Updated " + Ui.time(System.currentTimeMillis()) + "  ·  tap a number for its list");
        if (teamTab) { teamPage(j); return; }

        JSONObject acc = j.optJSONObject("accounts"), byApp = acc == null ? null : acc.optJSONObject("byApp");
        JSONArray task = acc == null ? null : acc.optJSONArray("byTask"), names = acc == null ? null : acc.optJSONArray("apps");
        if (names == null || names.length() == 0) names = byApp == null || byApp.names() == null ? new JSONArray() : byApp.names();
        goalCard(j, acc == null ? 0 : acc.optInt("total"), days(f, t));
        // Apps that got accounts, plus Angel and Choice always: a row of zeros for old apps only confuses.
        List<View> apps = new ArrayList<>();
        for (int i = 0; i < names.length(); i++) {
            String n = names.optString(i), k = Glass.appKey(n);
            int c = byApp == null ? 0 : byApp.optInt(n);
            if (c > 0 || k.equals("angel") || k.equals("choice")) apps.add(k.equals("angel") ? 0 : apps.size(), appTile(n, k, c)); // Angel first everywhere
        }
        for (int i = 0; i < apps.size(); i += 3) row(apps.subList(i, Math.min(apps.size(), i + 3)).toArray(new View[0]));

        whoDid(j.optJSONArray("members"));

        head("Trade / Funds", null, null);
        JSONObject split = j.optJSONObject("tradeByApp");
        // An older dashboard does not send the split yet: show its joint numbers as "All apps", never a wrong 0.
        if (split == null) { JSONObject all = j.optJSONObject("trade"); tradeCard("", all == null ? new JSONObject() : all); }
        else for (String a : new String[]{ "angel", "choice", "hdfc", "other" }) {
            JSONObject o = split.optJSONObject(a);
            boolean main = a.equals("choice") || a.equals("angel");
            if (!main && (o == null || o.optInt("payment") + o.optInt("done") + o.optInt("notInt") == 0)) continue; // HDFC / Other only when used
            tradeCard(a, o == null ? new JSONObject() : o);
        }

        JSONArray daily = j.optJSONArray("daily");
        if (daily != null && daily.length() > 1) {
            head("Trades done per day", null, null);
            LinearLayout c = glassCard();
            LinearLayout legend = new LinearLayout(this);
            legend.setGravity(Gravity.CENTER_VERTICAL);
            dot(legend, "Angel", Glass.ANGEL); dot(legend, "Choice", Glass.CHOICE);
            c.addView(legend);
            c.addView(new Glass.Chart(this, daily), new LinearLayout.LayoutParams(-1, dp(150)));
        }

        head("Accounts by task", null, null);
        row(stat("Task 1", task == null ? 0 : task.optInt(0), 20, "task:1"), stat("Task 2", task == null ? 0 : task.optInt(1), 20, "task:2"), stat("Task 3", task == null ? 0 : task.optInt(2), 20, "task:3"));

        JSONObject bo = j.optJSONObject("bonus"); if (bo == null) bo = new JSONObject();
        head("Bonus users", null, null);
        row(stat("Sent", bo.optInt("total"), 20, "bonus:sent"), stat("Replied", bo.optInt("replied"), 20, "bonus:replied"), stat("No reply", bo.optInt("noReply"), 20, "bonus:noReply"));
        row(stat("Open", bo.optInt("active"), 20, "bonus:open"), stat("Not given to anyone", bo.optInt("unassigned"), 20, "bonus:unassigned"));

        head("Tools", null, null);
        tool("send", "Send bonus or custom message", v -> bonusDialog(""));
        tool("group", "Give users to members", v -> splitDialog());
        tool("chat", "Payment messages", v -> paymentMessages());
        tool("person", "Team IDs", v -> teamIds());
        tool("excel", "Excel report", v -> openReport());
    }

    private void teamPage(JSONObject j) {
        JSONArray ms = j.optJSONArray("members");
        head("Team members", "Give users", v -> splitDialog());
        if (ms == null || ms.length() == 0) body.addView(Ui.text(this, "No team members yet. Anyone who logs in to the app with a name shows here.", 13, Ui.MUTED, false));
        for (JSONObject m : byDone(ms)) memberCard(m);
        head("Tools", null, null);
        tool("group", "Give users to members", v -> splitDialog());
        tool("person", "Team IDs", v -> teamIds());
        tool("excel", "Excel report of the whole team", v -> openReport());
    }

    /** All apps together, always equal to the app blocks next to it. */
    private static int sum(JSONObject m, String k) { return m.optJSONObject("byApp") == null ? m.optInt(k) : app(m, "angel", k) + app(m, "choice", k) + app(m, "hdfc", k) + app(m, "other", k); }

    /** Members, most trades done first. */
    private static List<JSONObject> byDone(JSONArray ms) {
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

    private static float waterAt; // where the water stood last time, so a refresh only moves the difference
    private static String num(int n) { return String.format(java.util.Locale.US, "%,d", n); }

    /** Accounts opened against the goal: the water rises with every account. Several days = goal per day × days. */
    private void goalCard(JSONObject j, int n, int days) {
        int perDay = j.optInt("goal", 700), goal = Math.max(1, perDay * days), left = goal - n;
        float level = Math.min(1f, n / (float) goal);
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        f.addView(new Glass.Water(this, waterAt, level), new android.widget.FrameLayout.LayoutParams(-1, -1));
        waterAt = level;
        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        in.setPadding(dp(18), dp(12), dp(10), dp(16));
        LinearLayout a = new LinearLayout(this);
        a.setGravity(Gravity.CENTER_VERTICAL);
        a.addView(Ui.text(this, "Accounts opened", 14, 0xFFFFFFFF, false), new LinearLayout.LayoutParams(0, -2, 1));
        TextView g = Ui.text(this, "Goal " + num(goal) + "  ✎", 13, 0xFFFFFFFF, true);
        g.setPadding(dp(12), dp(8), dp(8), dp(8));
        g.setContentDescription("Change goal");
        g.setOnClickListener(v -> goalDialog(perDay));
        a.addView(g);
        in.addView(a);
        TextView big = Ui.text(this, num(n), 72, 0xFFFFFFFF, true);
        big.setIncludeFontPadding(false); big.setSingleLine(true); big.setLetterSpacing(-0.04f);
        if (android.os.Build.VERSION.SDK_INT >= 26) big.setAutoSizeTextTypeUniformWithConfiguration(30, 72, 2, android.util.TypedValue.COMPLEX_UNIT_SP);
        in.addView(big, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER_VERTICAL); b.setPadding(0, 0, dp(8), 0);
        b.addView(Ui.text(this, left > 0 ? num(left) + (range.equals("yesterday") ? " short of goal" : " more to go") : left == 0 ? "Goal done 🎯" : "Goal done 🎯  +" + num(-left), 15, 0xFFFFFFFF, true), new LinearLayout.LayoutParams(0, -2, 1));
        int leads = j.optInt("leads"), phone = j.optInt("leadsWithPhone", -1);
        TextView l = Ui.text(this, num(leads) + " leads" + (phone < 0 ? "" : "\n" + num(phone) + " gave number"), 12, 0xFFFFFFFF, false);
        l.setGravity(Gravity.END); l.setPadding(dp(8), dp(4), 0, 0);
        l.setOnClickListener(v -> showList("leads", "New leads", leads));
        b.addView(l);
        in.addView(b);
        View.OnClickListener open = v -> showList("accounts", "Accounts opened", n);
        in.setOnClickListener(open); big.setOnClickListener(open);
        f.addView(in, new android.widget.FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(206)); lp.bottomMargin = dp(10);
        body.addView(f, lp);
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
                if (g < 1) { Toast.makeText(this, "Write a number above 0", Toast.LENGTH_LONG).show(); return; }
                Api.post(this, "/api/admin/goal", json("goal", g), done("Goal saved ✓"));
            }).show();
    }

    private View appTile(String name, String key, int n) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(12), dp(11), dp(8), dp(9));
        c.setBackground(Ui.round(Glass.appColor(key), dp(20)));
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        String shown = name.replace(" One", "").replace(" FinX", "");
        h.addView(Glass.badge(this, key, shown, 22, true));
        TextView l = Ui.text(this, shown, 13, Glass.NAVY, true); l.setSingleLine(true); l.setEllipsize(android.text.TextUtils.TruncateAt.END);
        h.addView(l);
        TextView v = Ui.text(this, num(n), 25, Glass.NAVY, true); v.setPadding(dp(2), dp(3), 0, 0); v.setSingleLine(true); v.setIncludeFontPadding(false);
        c.addView(h); c.addView(v);
        View.OnClickListener open = x -> showList("app:" + name, name, n);
        c.setOnClickListener(open); l.setOnClickListener(open); v.setOnClickListener(open);
        return c;
    }

    private static int app(JSONObject m, String a, String k) { JSONObject by = m.optJSONObject("byApp"), o = by == null ? null : by.optJSONObject(a); return o == null ? 0 : o.optInt(k); }

    /** v4.0: "Abhay — Angel 10, Choice 10, Total 20" for everyone who did a trade in these dates. */
    private void whoDid(JSONArray ms) {
        List<JSONObject> l = new ArrayList<>();
        boolean split = false; int more = 0;
        for (JSONObject m : byDone(ms)) { if (m.optJSONObject("byApp") != null) split = true; if (sum(m, "done") > 0) { l.add(m); more += app(m, "hdfc", "done") + app(m, "other", "done"); } }
        if (!split) return; // older dashboard
        head("Who did how many trades", "Excel", v -> openReport());
        LinearLayout c = glassCard();
        if (l.isEmpty()) { c.addView(Ui.text(this, "No trades done in these dates.", 14, Glass.INK2, false)); return; }
        boolean other = more > 0;
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(Ui.text(this, "Name", 12, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, 1.5f));
        for (String a : new String[]{ "angel", "choice" }) {
            LinearLayout x = new LinearLayout(this);
            x.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            x.addView(Glass.badge(this, a, appTitle(a), 18, false));
            x.addView(Ui.text(this, appTitle(a), 12, Glass.INK2, false));
            h.addView(x, new LinearLayout.LayoutParams(0, -2, 1.25f));
        }
        if (other) h.addView(right("Other", 12, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, 0.9f));
        h.addView(right("Total", 12, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, 0.9f));
        h.setPadding(0, 0, 0, dp(6));
        c.addView(h);
        int sa = 0, sc = 0, so = 0;
        for (JSONObject m : l) {
            String n = m.optString("name");
            int a = app(m, "angel", "done"), ch = app(m, "choice", "done"), o = app(m, "hdfc", "done") + app(m, "other", "done");
            sa += a; sc += ch; so += o;
            line(c, 1, Glass.LINE);
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            TextView nm = Ui.text(this, n, 15, Glass.INK, true); nm.setSingleLine(true); nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            nm.setPadding(0, dp(9), dp(4), dp(8));
            nm.setOnClickListener(v -> memberDialog(m));
            r.addView(nm, new LinearLayout.LayoutParams(0, -2, 1.5f));
            r.addView(cell(a, "member:" + n + ":done:angel", n + " — Angel trade done", false), new LinearLayout.LayoutParams(0, -2, 1.25f));
            r.addView(cell(ch, "member:" + n + ":done:choice", n + " — Choice trade done", false), new LinearLayout.LayoutParams(0, -2, 1.25f));
            if (other) r.addView(right(String.valueOf(o), 16, Glass.INK, false), new LinearLayout.LayoutParams(0, -2, 0.9f));
            r.addView(cell(a + ch + o, "member:" + n + ":done", n + " — trades done", true), new LinearLayout.LayoutParams(0, -2, 0.9f));
            c.addView(r);
        }
        line(c, 2, Glass.INK2);
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(Ui.text(this, "All", 15, Glass.INK, true), new LinearLayout.LayoutParams(0, -2, 1.5f));
        r.addView(cell(sa, "done:angel", "Angel — trade done", false), new LinearLayout.LayoutParams(0, -2, 1.25f));
        r.addView(cell(sc, "done:choice", "Choice — trade done", false), new LinearLayout.LayoutParams(0, -2, 1.25f));
        if (other) r.addView(right(String.valueOf(so), 16, Glass.INK, true), new LinearLayout.LayoutParams(0, -2, 0.9f));
        r.addView(cell(sa + sc + so, "done", "Trades done", true), new LinearLayout.LayoutParams(0, -2, 0.9f));
        c.addView(r);
    }
    private TextView right(String s, int size, int color, boolean bold) { TextView t = Ui.text(this, s, size, color, bold); t.setGravity(Gravity.END); t.setSingleLine(true); return t; }
    private TextView cell(int n, String key, String title, boolean total) {
        TextView t = right(String.valueOf(n), total ? 18 : 16, total ? Glass.GOLD : Glass.INK, true);
        t.setPadding(dp(8), dp(9), 0, dp(8));
        t.setOnClickListener(v -> showList(key, title, n));
        return t;
    }
    private void line(LinearLayout c, int h, int color) { View v = new View(this); v.setBackgroundColor(color); c.addView(v, new LinearLayout.LayoutParams(-1, dp(h))); }

    private void head(String s, String link, View.OnClickListener go) {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(2), dp(18), dp(2), dp(8));
        h.addView(Ui.text(this, s, 17, Ui.TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
        if (link != null) { TextView l = Ui.text(this, link, 13, Ui.ACCENT, true); l.setPadding(dp(10), dp(6), dp(4), dp(6)); l.setOnClickListener(go); h.addView(l); }
        body.addView(h);
    }

    private LinearLayout glassCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(Glass.light(dp(22)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10);
        body.addView(c, lp);
        return c;
    }

    /** Light card with a label and a number; a tap opens the people behind it. */
    private View stat(String label, int n, int size, String key) {
        LinearLayout c = number(label, n, size, Glass.INK, key, label);
        c.setPadding(dp(14), dp(12), dp(10), dp(10));
        c.setBackground(Glass.light(dp(20)));
        return c;
    }

    private LinearLayout number(String label, int n, int size, int color, String key, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        TextView l = Ui.text(this, label, 12, Glass.INK2, false); l.setSingleLine(true); l.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView v = Ui.text(this, String.valueOf(n), size, color, true); v.setSingleLine(true); v.setIncludeFontPadding(false);
        c.addView(l); c.addView(v);
        View.OnClickListener open = x -> showList(key, title, n);
        c.setOnClickListener(open); l.setOnClickListener(open); v.setOnClickListener(open);
        return c;
    }

    private static final int DONE = 0xFF5FE0A6, FUNDS = Glass.GOLD, NOT = 0xFFFF9C9C; // on the navy cards

    private static String suffix(String a) { return a.isEmpty() ? "" : ":" + a; }
    private static String appTitle(String a) { return a.isEmpty() ? "All apps" : a.equals("other") ? "Other" : Ui.appName(a); }

    private void tradeCard(String a, JSONObject o) {
        LinearLayout c = glassCard();
        int pay = o.optInt("payment"), done = o.optInt("done");
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(Glass.badge(this, a, appTitle(a), 24, false));
        h.addView(Ui.text(this, appTitle(a), 17, Glass.INK, true), new LinearLayout.LayoutParams(0, -2, 1));
        if (pay > 0) {
            TextView b = Ui.text(this, Math.min(100, Math.round(done * 100f / pay)) + "% done", 12, 0xFFFFFFFF, true);
            b.setPadding(dp(11), dp(5), dp(11), dp(4));
            b.setBackground(Ui.round(Glass.DEEP, dp(14)));
            h.addView(b);
        }
        c.addView(h);
        LinearLayout n = new LinearLayout(this);
        n.setPadding(0, dp(10), 0, dp(10));
        String t = appTitle(a) + " — ";
        n.addView(number("Funds sent", pay, 24, FUNDS, "payment" + suffix(a), t + "funds sent"), new LinearLayout.LayoutParams(0, -2, 1));
        n.addView(number("Trade done", done, 24, DONE, "done" + suffix(a), t + "trade done"), new LinearLayout.LayoutParams(0, -2, 1));
        n.addView(number("Not interested", o.optInt("notInt"), 24, NOT, "notInt" + suffix(a), t + "not interested"), new LinearLayout.LayoutParams(0, -2, 1));
        c.addView(n);
        c.addView(new Glass.Bar(this, pay == 0 ? 0 : done / (float) pay, a.equals("angel") ? Glass.ANGEL : Glass.CHOICE), new LinearLayout.LayoutParams(-1, dp(7)));
    }

    private void memberCard(JSONObject m) {
        String name = m.optString("name");
        int tg = m.optInt("target"), today = m.optInt("todayDone"), open = m.optInt("assigned");
        LinearLayout c = glassCard();
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        c.setOnClickListener(v -> memberDialog(m));
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        TextView av = Ui.text(this, Ui.initials(name), 15, Glass.NAVY, true);
        av.setGravity(Gravity.CENTER);
        av.setBackground(Ui.round(Glass.INK, dp(21)));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(dp(42), dp(42)); al.rightMargin = dp(10);
        h.addView(av, al);
        LinearLayout who = new LinearLayout(this);
        who.setOrientation(LinearLayout.VERTICAL);
        TextView nm = Ui.text(this, name, 16, Glass.INK, true); nm.setSingleLine(true); nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nm.setOnClickListener(v -> memberDialog(m));
        who.addView(nm);
        who.addView(Ui.text(this, "Today " + today + (tg > 0 ? " of " + tg + (today >= tg ? "  🎯" : "") : " done"), 12, Glass.INK2, false));
        h.addView(who, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout x = new LinearLayout(this);
        x.setGravity(Gravity.CENTER_VERTICAL);
        x.setPadding(dp(12), dp(9), dp(14), dp(9));
        x.setBackground(Ui.tile(this, 0xFF1A4176, Glass.LINE, 20));
        x.addView(Glass.icon(this, "excel", Glass.GOLD, 17));
        TextView xt = Ui.text(this, "Excel", 13, Glass.INK, true); xt.setPadding(dp(5), dp(1), 0, 0);
        x.addView(xt);
        x.setContentDescription("Excel for " + name);
        x.setOnClickListener(v -> Glass.excel(this, "Excel for " + name, "&member=" + Api.enc(name)));
        h.addView(x);
        c.addView(h);
        if (tg > 0) { LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, dp(6)); pl.topMargin = dp(10); c.addView(new Glass.Bar(this, today / (float) tg, Glass.GOLD), pl); }
        boolean split = m.optJSONObject("byApp") != null;
        LinearLayout b = new LinearLayout(this);
        if (split) for (String a : new String[]{ "angel", "choice" }) b.addView(block(name, a, app(m, a, "done"), app(m, a, "payment"), app(m, a, "notInt")), gap());
        LinearLayout.LayoutParams tl = gap(); tl.rightMargin = 0;
        b.addView(block(name, "", sum(m, "done"), sum(m, "payment"), sum(m, "notInt")), tl);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2); bl.topMargin = dp(12);
        c.addView(b, bl);
        for (String a : new String[]{ "hdfc", "other" }) if (split && app(m, a, "done") + app(m, a, "payment") + app(m, a, "notInt") > 0) {
            TextView o = Ui.text(this, appTitle(a) + ": done " + app(m, a, "done") + ", funds " + app(m, a, "payment") + ", not int " + app(m, a, "notInt"), 12, Glass.INK2, false);
            o.setPadding(dp(2), dp(8), 0, 0);
            o.setOnClickListener(v -> showList("member:" + name + ":done:" + a, name + " — " + appTitle(a) + " trade done", app(m, a, "done")));
            c.addView(o);
        }
        TextView op = Ui.text(this, "Open users  " + open + "  ›", 13, Glass.SKY, true);
        op.setPadding(dp(2), dp(11), dp(10), 0);
        op.setOnClickListener(v -> showList("member:" + name + ":assigned", name + " — open users", open));
        c.addView(op, new LinearLayout.LayoutParams(-2, -2));
    }
    private LinearLayout.LayoutParams gap() { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1); lp.rightMargin = dp(8); return lp; }

    /** One coloured block: app, trades done in big, funds and not interested under it. a = "" → total of all apps. */
    private View block(String name, String a, int done, int funds, int not) {
        boolean total = a.isEmpty();
        int ink = total ? Glass.INK : Glass.NAVY;
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(11), dp(10), dp(6), dp(9));
        c.setBackground(Ui.round(total ? Glass.LINE : Glass.appColor(a), dp(16)));
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setMinimumHeight(dp(20));
        if (!total) h.addView(Glass.badge(this, a, appTitle(a), 20, true));
        TextView l = Ui.text(this, total ? "Total" : appTitle(a), 13, ink, true); l.setSingleLine(true);
        h.addView(l);
        c.addView(h);
        TextView big = Ui.text(this, String.valueOf(done), 25, ink, true); big.setIncludeFontPadding(false); big.setPadding(dp(1), dp(4), 0, dp(3)); big.setSingleLine(true);
        c.addView(big);
        String k = "member:" + name + ":", t = name + " — " + (total ? "" : appTitle(a) + " ");
        View.OnClickListener open = v -> showList(k + "done" + suffix(a), t + "trade done", done);
        c.setOnClickListener(open); big.setOnClickListener(open); l.setOnClickListener(open);
        TextView f = Ui.text(this, "Funds " + funds, 12, ink, false), n = Ui.text(this, "Not int " + not, 12, ink, false);
        f.setSingleLine(true); n.setSingleLine(true); f.setPadding(dp(1), dp(1), 0, dp(1)); n.setPadding(dp(1), dp(1), 0, dp(1));
        f.setOnClickListener(v -> showList(k + "payment" + suffix(a), t + "funds sent", funds));
        n.setOnClickListener(v -> showList(k + "notInt" + suffix(a), t + "not interested", not));
        c.addView(f); c.addView(n);
        return c;
    }

    private void dot(LinearLayout row, String label, int color) {
        View d = new View(this); d.setBackground(Ui.round(color, dp(5)));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(10), dp(10)); dl.rightMargin = dp(6);
        row.addView(d, dl);
        TextView t = Ui.text(this, label, 12, Glass.INK, true); t.setPadding(0, 0, dp(16), 0);
        row.addView(t);
    }

    private void tool(String icon, String label, View.OnClickListener go) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(7), dp(7), dp(16), dp(7));
        r.setBackground(Glass.tint(dp(26)));
        r.addView(Glass.circle(this, icon, 0xFF1A4176, Glass.SKY, 38));
        TextView t = Ui.text(this, label, 14, Ui.TEXT, true);
        t.setPadding(dp(12), 0, 0, 0);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(Ui.text(this, "›", 20, Ui.MUTED, false));
        r.setOnClickListener(go); t.setOnClickListener(go);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(8);
        body.addView(r, lp);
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
        if (Ui.G) { Glass.excel(this, "Excel report — which days?", ""); return; }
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
        new AlertDialog.Builder(this).setTitle(name + Ui.t(" — trades done per day?", " — roz kitne trade done?")).setView(box)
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
        startActivity(new Intent(this, AdminListActivity.class).putExtra("key", key).putExtra("title", title).putExtra("range", range).putExtra("count", n).putExtra("query", Ui.G ? rangeQuery() : ""));
    }

    // ---------- Bonus campaign (28 Nov 2026) + custom message (Ashish Team v2.0, 1 Dec 2026) ----------
    // Paste numbers → Check (dry run, nothing sent) → optional test to admin → Sure? → Send. Report comes on Telegram.

    private String bonusMode = "step1";
    private String customText = "";
    private boolean resend = false;
    // Ashish Team (2 Dec 2026): which app trade this message is for → tag on the user's row ("" = no tag).
    static final String[] TRADE_APP_KEYS = { "", "choice", "angel", "hdfc", "others" };
    static final String[] TRADE_APP_LABELS = { "No tag", "Choice", "Angel", "HDFC", "Others" };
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

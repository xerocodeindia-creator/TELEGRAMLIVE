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
        ShareActivity.ready(this, true);
        if (Ui.G) { glassShell(); return; }
        getWindow().setStatusBarColor(Ui.A_HERO_TOP);
        getWindow().setNavigationBarColor(Ui.A_BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Skin.page(root, Ui.A_BG);

        // v2.7 (24 Dec 2026): dark header like the reference — deep teal-blue fading into black.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, Ui.G && Skin.look > 0 ? new int[]{ 0, 0 } : new int[]{ Ui.A_HERO_TOP, Ui.A_BG }));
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
        Api.MAIN.removeCallbacks(second); second.run(); paintFace(); Alerts.start(this); Api.MAIN.removeCallbacks(asks); asks.run(); listen();
    }
    @Override protected void onPause() { super.onPause(); front = false; Api.MAIN.removeCallbacks(tick); Api.MAIN.removeCallbacks(second); Api.MAIN.removeCallbacks(asks); if (trades != null) trades.stop(); }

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
            rangeChips.get(i).setTextColor(Skin.c(on ? 0xFF000000 : 0xCCFFFFFF));
            rangeChips.get(i).setBackground(on ? Ui.round(0xFFFFFFFF, dp(18)) : null);
        }
    }

    /** range=today … or range=custom&from=…&to=… */
    private String rangeQuery() { if (range.equals("lastmonth")) { String[] d = lastMonth(System.currentTimeMillis()); return "range=custom&from=" + d[0] + "&to=" + d[1]; } return "range=" + range + (range.equals("custom") ? "&from=" + from + "&to=" + to : ""); }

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
                body.setAlpha(1f);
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

    /** v8.7 (1 Jan 2027): the same six dates over the page and over the leaderboard. Both rows are one choice: a tap on either changes both. */
    static final String[][] DATES = { { "today", "Today" }, { "yesterday", "Yesterday" }, { "7d", "7 days" }, { "month", "Month" }, { "lastmonth", "Last month" }, { "custom", "Customize" } };
    private final List<TextView> topDates = new ArrayList<>(), boardDates = new ArrayList<>();
    private LinearLayout boardSeg;
    private LinearLayout dates(List<TextView> to, String where) {
        LinearLayout seg = new LinearLayout(this);
        seg.setPadding(dp(4), dp(4), dp(4), dp(4)); seg.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 16));
        to.clear();
        // One line on every phone: each word gets the room it needs, and all of them get smaller together when the screen is narrow.
        float room = dp(getResources().getConfiguration().screenWidthDp - 40), all = 0; float[] w = new float[DATES.length];
        for (int i = 0; i < w.length; i++) { w[i] = segment(DATES[i][1]).getPaint().measureText(DATES[i][1]); all += w[i]; }
        float k = Math.min(1, (room - w.length * dp(7)) / all);
        for (int i = 0; i < DATES.length; i++) {
            final String key = DATES[i][0]; TextView t = segment(DATES[i][1]); t.setContentDescription(where + DATES[i][1]);
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, t.getTextSize() * k); t.setMinHeight(dp(36));
            t.setOnClickListener(v -> { if (key.equals("custom")) { pickCustom(); return; } range = key; paintGlassChips(); if (!showCached(key)) loadingDates(key); load(); });
            to.add(t); seg.addView(t, new LinearLayout.LayoutParams(0, -2, w[i] * k + (room - all * k) / w.length));
        }
        return seg;
    }
    private void loadingDates(String key) { body.setAlpha(0.5f); for (String[] x : DATES) if (x[0].equals(key)) { status.setText(x[1] + " loading…"); status.setVisibility(View.VISIBLE); } }
    /** These two are asked with their dates; the other four come together in one answer. */
    private boolean own() { return range.equals("custom") || range.equals("lastmonth"); }
    static String[] lastMonth(long now) {
        java.util.Calendar m = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")); m.setTimeInMillis(now);
        m.set(java.util.Calendar.DAY_OF_MONTH, 1); m.add(java.util.Calendar.DAY_OF_MONTH, -1); String end = Ui.day(m.getTimeInMillis());
        return new String[]{ end.substring(0, 8) + "01", end };
    }
    /** The page is drawn again: the dates over the leaderboard stay where the finger is. */
    private void holdBoard() {
        final LinearLayout old = boardSeg; if (old == null || page == null || page.getScrollY() == 0 || old.getHeight() == 0) return;
        final int[] a = new int[2], p = new int[2]; old.getLocationInWindow(a); page.getLocationInWindow(p); final int y = a[1] - p[1];
        if (y < -old.getHeight() || y > page.getHeight()) return;
        page.addOnLayoutChangeListener(new View.OnLayoutChangeListener() { public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
            page.removeOnLayoutChangeListener(this); if (boardSeg == null || boardSeg == old) return;
            android.graphics.Rect q = new android.graphics.Rect(); page.offsetDescendantRectToMyCoords(boardSeg, q); page.scrollTo(0, Math.max(0, q.top - y));
        } });
    }
    private ScrollView page;
    private TextView clock, live; // live: the small mark next to "Account open"
    private boolean offline;
    private android.widget.FrameLayout face, bell;
    private View bellDot, turn;
    private int online;
    private JSONObject agentsNow; // name → online, made today (v7.3)
    private JSONObject pace; // now against the last days, and the forecast
    private static int shownAccounts = -1;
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
        hello.setOrientation(LinearLayout.VERTICAL); hello.setPadding(dp(9), 0, 0, 0);
        String me = Api.memberName(this).trim();
        TextView hi = Ui.text(this, (narrow() && me.length() > 4 ? "" : "Hi, ") + (me.isEmpty() ? "Admin" : me), narrow() ? 17 : 19, Ui.TEXT, true);
        hi.setSingleLine(true); hi.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hello.addView(hi);
        clock = Ui.text(this, "", 11.5f, Glass.INK2, false); clock.setSingleLine(true); clock.setFontFeatureSettings("tnum"); hello.addView(clock); // v7.3: the date and clock moved here
        top.addView(hello, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout rf = Glass.circle(this, "refresh", Glass.RAISED, Glass.INK, 35);
        turn = rf.getChildAt(0);
        head(top, rf, "Refresh", () -> { Fx.spin(turn); loading = false; load(); });
        bell = new android.widget.FrameLayout(this);
        bell.addView(Glass.circle(this, "bell", Glass.RAISED, Glass.INK, 35), new android.widget.FrameLayout.LayoutParams(dp(35), dp(35)));
        bellDot = new View(this); bellDot.setBackground(Ui.round(0xFFFF5D7A, dp(5)));
        android.widget.FrameLayout.LayoutParams dl = new android.widget.FrameLayout.LayoutParams(dp(9), dp(9), Gravity.END); dl.topMargin = dp(8); dl.rightMargin = dp(9);
        bell.addView(bellDot, dl);
        bell.setLayoutParams(new LinearLayout.LayoutParams(dp(35), dp(35)));
        head(top, bell, "Alerts", () -> more("alerts"));
        head(top, Glass.circle(this, "palette", Glass.RAISED, Glass.INK, 35), "Change the look", () -> { startActivity(new Intent(this, SkinActivity.class)); Fx.in(this); });
        head(top, Glass.circle(this, "rupee", Glass.RAISED, Glass.INK, 35), "Revenue", () -> { startActivity(new Intent(this, RevenueActivity.class)); Fx.in(this); });
        head(top, Glass.circle(this, "chat", Glass.ACCENT, 0xFFFFFFFF, 35), "Chats", () -> { startActivity(new Intent(this, ListActivity.class).putExtra("fromAdmin", true)); Fx.in(this); }); // v8.1: small again, as he wants it
        col.addView(top);
        ask = new LinearLayout(this); ask.setOrientation(LinearLayout.VERTICAL); col.addView(ask, new LinearLayout.LayoutParams(-1, -2)); // v6.8: breaks and fines that wait for him

        LinearLayout seg = dates(topDates, "");
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2); sl.topMargin = dp(12); sl.bottomMargin = dp(9);
        col.addView(seg, sl);

        status = Ui.text(this, "Loading…", 12, Ui.MUTED, false);
        status.setPadding(dp(4), 0, 0, dp(8));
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

    private boolean narrow() { return getResources().getConfiguration().screenWidthDp < 385; }
    private void head(LinearLayout top, View b, String name, Runnable go) {
        ((LinearLayout.LayoutParams) b.getLayoutParams()).leftMargin = dp(5);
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
        clock.setText((narrow() ? "" : Ui.at("d MMM", t) + "  ·  ") + Ui.at("h:mm:ss", t) + " " + Ui.at("a", t).toUpperCase(java.util.Locale.ROOT));
        Api.MAIN.postDelayed(this, 1000 - t % 1000 + 5);
    } };

    private LinearLayout ask;
    private final Runnable asks = new Runnable() { public void run() {
        Api.get(AdminActivity.this, "/api/admin/breaks", new Api.Done<JSONObject>() { public void ok(JSONObject j) { if (front && !isFinishing()) paintAsks(j); } public void fail(Exception e) { } });
        Api.MAIN.postDelayed(this, 10000);
    } };
    private void paintAsks(JSONObject j) {
        ask.removeAllViews(); JSONArray b = j.optJSONArray("breaks"), a = j.optJSONArray("aways"); int n = 0;
        for (int i = 0; b != null && i < b.length(); i++) if (b.optJSONObject(i).optString("status").equals("pending")) ask.addView(Leave.asked(this, b.optJSONObject(i), this::paintAsks));
        JSONArray of = j.optJSONArray("off"), lv = j.optJSONArray("leave");
        for (int i = 0; of != null && i < of.length(); i++) ask.addView(Leave.off(this, of.optJSONObject(i)));
        for (int i = 0; lv != null && i < lv.length(); i++) ask.addView(Leave.on(this, lv.optJSONObject(i), this::paintAsks));
        for (int i = 0; a != null && i < a.length() && n < 3; i++) if (a.optJSONObject(i).optString("status").equals("open")) { n++; ask.addView(MoreActivity.fine(this, a.optJSONObject(i), this::paintAsks)); }
    }

    private void team(String mode, String member) { startActivity(new Intent(this, TeamActivity.class).putExtra("mode", mode).putExtra("member", member)); Fx.in(this); }

    private TextView segment(String s) {
        TextView t = Ui.text(this, s, 13, Ui.TEXT, true);
        t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setPadding(0, dp(9), 0, dp(8));
        return t;
    }
    private void paintSegment(TextView t, boolean on) {
        t.setTextColor(Skin.c(on ? Ui.SEL_TEXT : Glass.INK2));
        t.setBackground(on ? Ui.vgrad(this, 0xFF4A85FF, 0xFF2459E8, 0, 12) : null);
    }
    private void paintGlassChips() {
        for (int i = 0; i < DATES.length; i++) { boolean on = DATES[i][0].equals(range); if (i < topDates.size()) paintSegment(topDates.get(i), on); if (i < boardDates.size()) paintSegment(boardDates.get(i), on); }
    }

    private void pickCustom() {
        Glass.pickRange(this, from, to, (f, t) -> { from = f; to = t; range = "custom"; paintGlassChips(); body.setAlpha(0.5f); status.setText(Glass.span(f, t) + " loading…"); load(); });
    }

    /** Dates a button means right now; a kept answer of an older day is not shown. */
    private static boolean fresh(String key, JSONObject j) {
        JSONObject r = j.optJSONObject("range");
        String want = key.equals("lastmonth") ? lastMonth(System.currentTimeMillis())[1] : Ui.day(System.currentTimeMillis() - (key.equals("yesterday") ? 86400000L : 0));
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

    // v7.9 (29 Dec 2026): a trade of an agent shows in the leaderboard a second after he saved it, without waiting for the next minute.
    private Api.Live trades; private volatile String mark = ""; private boolean moreTrades;
    private void listen() {
        if (!BuildConfig.IS_AAROHI) return;
        if (trades == null) trades = new Api.Live(this) {
            String path() { return "/api/admin/live?since=" + mark; }
            void got(JSONObject j) { String m = j.optString("mark"); boolean other = !mark.isEmpty() && !m.equals(mark); mark = m; if (other) Api.MAIN.post(() -> loadTrades()); }
            void refused() { }
        };
        trades.start();
    }
    /** Only the dates on the screen; the other buttons follow with the next minute. */
    private void loadTrades() {
        if (!front || isFinishing() || range.equals("yesterday") || range.equals("lastmonth")) return;
        if (loading) { moreTrades = true; return; }
        loading = true; moreTrades = false;
        final String query = rangeQuery(), key = range;
        Api.get(this, "/api/admin/stats?" + query, new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                loading = false;
                if (j.optJSONObject("live") != null) agentsNow = j.optJSONObject("live");
                if (!key.equals("custom")) { kept.put(key, j); if (key.equals("today")) now = j; }
                if (front && query.equals(rangeQuery())) { loadedAt = System.currentTimeMillis(); render(j); }
                if (moreTrades) loadTrades();
            }
            public void fail(Exception e) { loading = false; } // the page asks again by itself every minute
        });
    }

    private void loadGlass() {
        if (loading) return;
        loading = true;
        final String query = rangeQuery();
        final boolean own = own();
        Api.get(this, "/api/admin/stats?" + (own ? query : "range=all"), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                loading = false;
                JSONObject all = j.optJSONObject("all");
                Fx.stop(turn); offline = false; paintLive();
                if (all != null) online = j.optInt("online");
                if (j.optJSONObject("live") != null) agentsNow = j.optJSONObject("live");
                if (j.optJSONObject("pace") != null) pace = j.optJSONObject("pace");
                if (j.optJSONObject("photos") != null) { Fx.versions(AdminActivity.this, j.optJSONObject("photos")); paintFace(); }
                if (all != null) keep(all, j.opt("goal"));
                if (own && query.equals(rangeQuery()) && range.equals("lastmonth")) kept.put("lastmonth", j);
                if (own != own() || (own && !query.equals(rangeQuery()))) { loadGlass(); return; }
                JSONObject show = own ? j : all == null ? j : all.optJSONObject(range);
                loadedAt = System.currentTimeMillis();
                if (show != null && front) render(show);
                if (moreTrades) loadTrades();
            }
            public void fail(Exception e) {
                loading = false;
                body.setAlpha(1f);
                if (e instanceof Api.Unauthorized) { startActivity(new Intent(AdminActivity.this, LoginActivity.class)); finish(); return; }
                // v7.1: say that the numbers are old, and try again soon instead of after a minute
                long at = loadedAt > 0 ? loadedAt : getSharedPreferences("aisha_team", MODE_PRIVATE).getLong("admin_at", 0);
                status.setText(e.getMessage() + ". Trying again" + (at > 0 ? ".\nOld numbers from " + (Ui.day(at).equals(Ui.day(System.currentTimeMillis())) ? Ui.time(at) : Ui.at("d MMM, h:mm a", at)) : ""));
                Fx.stop(turn); offline = true; status.setVisibility(View.VISIBLE); paintLive();
                Api.MAIN.postDelayed(() -> { if (front && !isFinishing()) loadGlass(); }, 10000);
            }
        });
    }

    private void paintLive() {
        if (live == null) return;
        live.setText(offline ? "●  OFFLINE" : "●  LIVE"); live.setTextColor(Skin.c(offline ? 0xFFFFC27A : 0xFFFF9DAE)); live.setBackground(Ui.round(offline ? 0x33FFA63D : 0x33FF4D6A, dp(9)));
    }

    private void renderGlass(JSONObject j) {
        JSONObject r = j.optJSONObject("range");
        String f = r == null ? "" : r.optString("from"), t = r == null ? "" : r.optString("to");
        status.setText((f.isEmpty() || range.equals("today") ? "" : Glass.span(f, t) + "  ·  ") + (loadedAt == 0 ? "Loading…" : "Updated " + Ui.time(loadedAt)));
        status.setVisibility(offline || loadedAt == 0 || !range.equals("today") ? View.VISIBLE : View.GONE);
        // Same numbers as on the screen: nothing is drawn again (before: the whole page, every minute).
        String text = range + online + agentsNow + j + (range.equals("today") ? pace : "") + getSharedPreferences("aisha_team", MODE_PRIVATE).getString("photos", "");
        if (text.equals(shownText) && body.getChildCount() > 0) return;
        shownText = text;
        holdBoard();
        body.removeAllViews();

        JSONObject acc = j.optJSONObject("accounts");
        accountsCard(j, acc == null ? new JSONObject() : acc, days(f, t));
        messages(j);
        quick(j);

        head("Team members", "Give users", v -> team("give", ""));
        JSONArray ms = j.optJSONArray("members");
        if (ms == null || ms.length() == 0) body.addView(Ui.text(this, "No members yet. Add one from Team IDs.", 13, Ui.MUTED, false));
        int rank = 0;
        for (JSONObject m : byDone(ms)) memberCard(m, sum(m, "done") > 0 ? ++rank : 0);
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
        h.addView(Ui.text(this, "App", 13, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, 1.5f));
        for (String t : new String[]{ "Sent", "Replied", "Not int" }) h.addView(mid(t, 13, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, t.equals("Replied") ? 1.45f : 0.85f));
        c.addView(h);
        for (java.util.Iterator<String> it = ma.keys(); it.hasNext(); ) {
            String a = it.next(), name = a.equals("5paisa") ? "5paisa" : a.isEmpty() ? "Other" : a.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + a.substring(1);
            JSONObject o = ma.optJSONObject(a);
            line(c, 1, Glass.LINE);
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout n = new LinearLayout(this); n.setGravity(Gravity.CENTER_VERTICAL);
            n.addView(Glass.badge(this, a, name, 24));
            TextView t = Ui.text(this, name, 15, Glass.INK, true); t.setSingleLine(true); n.addView(t);
            r.addView(n, new LinearLayout.LayoutParams(0, -2, 1.5f));
            String[][] k = { { "sent", "messages sent" }, { "replied", "replied" }, { "notInt", "not interested" } };
            int[] col = { Glass.INK, DONE, NOT };
            for (int i = 0; i < 3; i++) {
                int v = o.optInt(k[i][0]); String key = "msg:" + k[i][0] + ":" + a, title = name + ": " + k[i][1];
                TextView x = mid(num(v), 18, v == 0 ? 0xFF5E6C8A : col[i], true);
                if (i == 1 && o.optInt("sent") > 0) { // v8.0: how many of the sent ones replied
                    android.text.SpannableString q = new android.text.SpannableString(num(v) + " (" + percent(v, o.optInt("sent")) + ")");
                    q.setSpan(new android.text.style.RelativeSizeSpan(.78f), num(v).length(), q.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); x.setText(q);
                } x.setPadding(0, dp(9), 0, dp(8));
                x.setOnClickListener(y -> showList(key, title, v));
                r.addView(x, new LinearLayout.LayoutParams(0, -2, i == 1 ? 1.45f : 0.85f));
            }
            c.addView(r);
        }
    }
    /** 452 of 823 = 55%. Never 100% while one is missing, never 0% when somebody did. */
    static String percent(int part, int all) { if (all <= 0) return "0%"; int p = Math.round(part * 100f / all); return (part > 0 && p == 0 ? "<1" : part < all && p == 100 ? "99" : String.valueOf(p)) + "%"; }

    /** v7.3 (27 Dec 2026): the eight buttons in one card, sorted by what they are about. */
    private void quick(JSONObject j) {
        LinearLayout w = new LinearLayout(this); w.setGravity(Gravity.CENTER_VERTICAL); w.setPadding(dp(16), dp(15), dp(14), dp(15)); w.setBackground(new MemberCard.Back(this, 0));
        View dot = new View(this); dot.setBackground(Ui.round(online > 0 ? 0xFF3DDC84 : 0xFFFF6B7F, dp(6))); LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(12), dp(12)); dl.rightMargin = dp(11); w.addView(dot, dl);
        TextView wt = Ui.text(this, "Online / Offline", 16, Glass.INK, true); wt.setSingleLine(true); w.addView(wt, new LinearLayout.LayoutParams(0, -2, 1));
        w.addView(Ui.text(this, (online > 0 ? online + " online now" : "See who is working") + "  ›", 13, Glass.SOFT, true));
        w.setContentDescription("Online / Offline"); w.setOnClickListener(v -> more("agents")); body.addView(w, below(9));
        LinearLayout c = new LinearLayout(this);
        c.setPadding(0, dp(11), 0, dp(9)); c.setBackground(new MemberCard.Back(this, 0));
        LinearLayout[] g = new LinearLayout[4]; String[] t = { "Chats", "Team", "Time", "Money" };
        for (int i = 0; i < 4; i++) {
            if (i > 0) { View l = new View(this); l.setBackgroundColor(Skin.c(0x14FFFFFF)); c.addView(l, new LinearLayout.LayoutParams(Math.max(1, dp(1)), -1)); }
            g[i] = new LinearLayout(this); g[i].setOrientation(LinearLayout.VERTICAL); g[i].setGravity(Gravity.CENTER_HORIZONTAL);
            TextView h = mid(t[i], 11.5f, Glass.SOFT, true); h.setPadding(0, 0, 0, dp(3)); g[i].addView(h);
            c.addView(g[i], new LinearLayout.LayoutParams(0, -2, 1));
        }
        g[0].addView(act("swap", "Transfer", "Transfer chats", 0xFF3B7BFF, 0, v -> menu("Transfer chats", new String[]{ "Transfer chats", "Give users", "Auto transfer record", "Transfer history" }, i -> { if (i == 0) fromWhom(j); else if (i == 1) team("give", ""); else more(i == 2 ? "moves" : "history"); })));
        g[0].addView(act("send", "Messages", "Messages", 0xFFE2A03A, 0, v -> menu("Messages", new String[]{ "Bonus message", "Custom message", "Payment messages" }, i -> { if (i == 2) { paymentMessages(); return; } bonusMode = i == 0 ? "step1" : "custom"; bonusDialog(""); })));
        g[1].addView(act("group", "Give users", "Give users", 0xFF8A63F5, 0, v -> team("give", "")));
        g[1].addView(act("person", "Team IDs", "Team IDs", 0xFF35B378, 0, v -> team("ids", "")));
        g[2].addView(act("alarm", "Duty", "Duty & alarm", 0xFFEC5479, 0, v -> more("duty")));
        g[2].addView(act("clock", "Breaks", "Breaks & fines", 0xFFF0873C, 0, v -> more("breaks")));
        g[3].addView(act("wallet", "Wallet", "Agent wallet", 0xFF1FB0B8, 0, v -> more("wallet")));
        g[3].addView(act("rupee", "Earnings", "Team earnings", 0xFF4CC38A, 0, v -> more("earnings")));
        body.addView(c, below(2));
        if (BuildConfig.IS_AAROHI) { // v8.4
            LinearLayout pr = new LinearLayout(this); pr.setGravity(Gravity.CENTER_VERTICAL); pr.setPadding(dp(15), dp(12), dp(15), dp(12)); pr.setBackground(new MemberCard.Back(this, 0));
            android.widget.ImageView pi = Glass.icon(this, "image", Glass.SOFT, 20); ((LinearLayout.LayoutParams) pi.getLayoutParams()).rightMargin = dp(11); pr.addView(pi);
            TextView pt = Ui.text(this, "Paid to agents", 16, Glass.INK, true); pt.setSingleLine(true); pr.addView(pt, new LinearLayout.LayoutParams(0, -2, 1));
            pr.addView(Ui.text(this, "Funds, advance  ›", 13, Glass.SOFT, true)); pr.setContentDescription("Paid to agents"); pr.setOnClickListener(v -> more("paid")); body.addView(pr, below(9));
            LinearLayout tr = new LinearLayout(this); tr.setGravity(Gravity.CENTER_VERTICAL); tr.setPadding(dp(15), dp(12), dp(15), dp(12)); tr.setBackground(new MemberCard.Back(this, 0)); // v8.6
            android.widget.ImageView ti = Glass.icon(this, "headset", Glass.SOFT, 20); ((LinearLayout.LayoutParams) ti.getLayoutParams()).rightMargin = dp(11); tr.addView(ti);
            TextView tt = Ui.text(this, "Telecallers", 16, Glass.INK, true); tt.setSingleLine(true); tr.addView(tt, new LinearLayout.LayoutParams(0, -2, 1));
            tr.addView(Ui.text(this, "Numbers, calls  ›", 13, Glass.SOFT, true)); tr.setContentDescription("Telecallers"); tr.setOnClickListener(v -> { startActivity(new Intent(this, CallersActivity.class)); Fx.in(this); }); body.addView(tr, below(9));
        }
    }
    private static int mix(int c, int with, float part) { int o = 0xFF; for (int i = 16; i >= 0; i -= 8) o = o << 8 | Math.round(((c >> i) & 255) * (1 - part) + ((with >> i) & 255) * part); return o; }
    /** One button: a coloured square with its icon, the name below. count = the green number (agents online now). */
    private View act(String icon, String label, String say, int color, int count, View.OnClickListener go) {
        LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setGravity(Gravity.CENTER_HORIZONTAL); b.setPadding(0, dp(6), 0, dp(4));
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        LinearLayout sq = new LinearLayout(this); sq.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{ mix(color, 0xFFFFFF, .22f), mix(color, 0, .24f) }); d.setCornerRadius(dp(13)); d.setStroke(Math.max(1, dp(1)), Skin.c(0x40FFFFFF)); sq.setBackground(d);
        sq.addView(Glass.icon(this, icon, 0xFFFFFFFF, 20));
        android.widget.FrameLayout.LayoutParams sl = new android.widget.FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER); f.addView(sq, sl);
        if (count > 0) { TextView n = mid(String.valueOf(count), 10, 0xFF04231A, true); n.setIncludeFontPadding(false); n.setPadding(dp(5), dp(1), dp(5), dp(1)); n.setBackground(Ui.round(DONE, dp(8))); f.addView(n, new android.widget.FrameLayout.LayoutParams(-2, dp(16), Gravity.END | Gravity.TOP)); }
        b.addView(f, new LinearLayout.LayoutParams(dp(54), dp(44)));
        TextView t = mid(label, 11.5f, Glass.INK, true); t.setPadding(0, dp(1), 0, 0); b.addView(t);
        b.setContentDescription(say); b.setOnClickListener(go); t.setOnClickListener(go);
        return b;
    }
    private interface Pick { void at(int i); }
    private void menu(String title, String[] items, Pick p) { new AlertDialog.Builder(this).setTitle(title).setItems(items, (d, i) -> p.at(i)).setNegativeButton("Cancel", null).show(); }
    private void fromWhom(JSONObject j) {
        List<JSONObject> l = byDone(j.optJSONArray("members"));
        String[] n = new String[l.size()];
        for (int i = 0; i < n.length; i++) n[i] = l.get(i).optString("name") + "   (" + l.get(i).optInt("openAll", l.get(i).optInt("assigned")) + " open)";
        menu("Transfer chats from which agent?", n, i -> team("transfer", l.get(i).optString("name")));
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

    /** v7.3 (27 Dec 2026): "App Layers": number, goal, the live graph with one layer per app, and the apps below. Tap = today against other days at the same time. */
    private void accountsCard(JSONObject j, JSONObject acc, int days) {
        int n = acc.optInt("total"), perDay = j.optInt("goal", 700), goal = Math.max(1, perDay * days); boolean today = range.equals("today");
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(15), dp(13), dp(15), dp(14)); c.setBackground(new MemberCard.Back(this, 3));
        LinearLayout a = new LinearLayout(this); a.setGravity(Gravity.CENTER_VERTICAL);
        a.addView(Ui.text(this, "Account open", 16, 0xFFFFFFFF, true));
        live = Ui.text(this, "", 9.5f, 0xFFFF9DAE, true); live.setPadding(dp(7), dp(2), dp(8), dp(2)); live.setSingleLine(true); live.setVisibility(today ? View.VISIBLE : View.GONE); paintLive();
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2); ll.leftMargin = dp(8); a.addView(live, ll);
        a.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        LinearLayout x = excelButton(true);
        x.setContentDescription("Accounts Excel");
        x.setOnClickListener(v -> Glass.excel(this, "Accounts Excel", "&key=accounts&title=" + Api.enc("Accounts")));
        a.addView(x); c.addView(a);
        LinearLayout b = new LinearLayout(this); b.setGravity(Gravity.BOTTOM);
        TextView big = Ui.text(this, num(n), 52, 0xFFFFFFFF, true);
        big.setIncludeFontPadding(false); big.setSingleLine(true); big.setLetterSpacing(-0.03f);
        if (today) { if (loadedAt > 0) Fx.count(big, shownAccounts, n); shownAccounts = n; }
        b.addView(big);
        TextView g = Ui.text(this, " / " + num(goal), 17, 0xFFC5D3F7, false);
        g.setPadding(dp(4), dp(8), dp(12), dp(6)); g.setContentDescription("Change goal"); g.setOnClickListener(v -> goalDialog(perDay));
        b.addView(g);
        b.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        TextView pc = Ui.text(this, Math.round(n * 100f / goal) + "%", 15, n >= goal ? DONE : 0xFFFFFFFF, true); pc.setPadding(0, 0, dp(2), dp(7)); pc.setContentDescription("Part of the goal"); b.addView(pc);
        c.addView(b);
        View.OnClickListener open = today ? v -> more("compare") : v -> showList("accounts", "Account open", n);
        big.setOnClickListener(open); c.setOnClickListener(open);
        JSONObject gr = j.optJSONObject("graph");
        if (gr != null) {
            JSONObject rg = j.optJSONObject("range");
            Layers l = new Layers(this, gr, rg == null ? range : rg.optString("from") + rg.optString("to"), today); l.setOnClickListener(open);
            LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, dp(176)); gl.topMargin = dp(2); c.addView(l, gl);
        }
        if (today && pace != null && Ui.day(pace.optLong("at")).equals(Ui.day(System.currentTimeMillis()))) {
            LinearLayout two = new LinearLayout(this);
            JSONObject y = pace.optJSONObject("yesterday"); int was = y == null ? 0 : y.optInt("accounts"), up = n - was;
            two.addView(small("Yesterday till now", y == null ? "–" : num(was), y == null || up == 0 ? "" : (up > 0 ? "▲ " : "▼ ") + num(Math.abs(up)), 0xFFFFFFFF, up > 0 ? DONE : NOT), new LinearLayout.LayoutParams(0, -2, 1.24f));
            LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(0, -2, 0.78f); m.leftMargin = dp(6); m.rightMargin = dp(6);
            if (pace.has("hour")) two.addView(small("Last hour", num(pace.optInt("hour")), "", 0xFFFFFFFF, 0), m);
            LinearLayout.LayoutParams e = new LinearLayout.LayoutParams(0, -2, 1.32f); if (!pace.has("hour")) e.leftMargin = dp(6);
            two.addView(small("Expected by 12 AM", num(Math.max(n, pace.optInt("expected"))), "", 0xFFFFE2A0, 0), e);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2); tl.topMargin = dp(8); c.addView(two, tl);
        }

        // Angel and Choice always; then the task that is live now and every app with accounts in these dates.
        JSONObject byApp = acc.optJSONObject("byApp");
        JSONArray names = acc.optJSONArray("apps");
        if (names == null || names.length() == 0) names = byApp == null || byApp.names() == null ? new JSONArray() : byApp.names();
        List<View> apps = new ArrayList<>(); boolean wide = false;
        for (int i = 0; i < names.length(); i++) if (byApp != null && byApp.optInt(names.optString(i)) >= 1000) wide = true;
        for (int i = 0; i < names.length(); i++) {
            String nm = names.optString(i), k = Glass.appKey(nm);
            int cnt = byApp == null ? 0 : byApp.optInt(nm);
            if (cnt > 0 || k.equals("angel") || k.equals("choice") || nm.equals(acc.optString("liveApp"))) apps.add(k.equals("angel") ? 0 : apps.size(), appTile(nm, k, cnt));
        }
        int per = apps.size() == 4 ? wide ? 2 : 4 : apps.size() < 3 ? 2 : 3;
        for (int i = 0; i < apps.size(); i += per) {
            LinearLayout r = new LinearLayout(this);
            for (int k = i; k < i + per; k++) r.addView(k < apps.size() ? apps.get(k) : new View(this), third(k > i ? 6 : 0));
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2); rl.topMargin = dp(i > 0 ? 6 : 8);
            c.addView(r, rl);
        }
        body.addView(c, below(10));

        int leads = j.optInt("leads"), phone = j.optInt("leadsWithPhone"), opened = j.optInt("leadsOpened");
        LinearLayout s = glassCard(); s.setPadding(dp(14), dp(10), dp(8), dp(9));
        s.setOrientation(LinearLayout.HORIZONTAL); s.setBaselineAligned(false);
        s.addView(fact("New leads", leads, "joined the bot", Glass.INK, "leads"), third(0));
        s.addView(fact("Number given", phone, leads > 0 ? Math.round(phone * 100f / leads) + "%" : "", Glass.INK, "leads:phone"), third(8));
        s.addView(fact("Opened a/c", opened, "new people", DONE, "leads:opened"), third(8));
    }
    private View small(String label, String v, String more, int color, int moreColor) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(9), dp(6), dp(4), dp(6));
        c.setBackground(Ui.tile(this, 0x80050A1E, 0x16FFFFFF, 13));
        TextView l = Ui.text(this, label, 10, 0xFFB4C3E8, false); l.setSingleLine(true); l.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.BOTTOM);
        TextView n = Ui.text(this, v, 18, color, true); n.setIncludeFontPadding(false); n.setPadding(0, dp(3), 0, 0); n.setSingleLine(true); r.addView(n);
        if (!more.isEmpty()) { TextView m = Ui.text(this, more, 11, moreColor, true); m.setSingleLine(true); m.setIncludeFontPadding(false); m.setPadding(dp(5), 0, 0, dp(1)); r.addView(m); }
        c.addView(l); c.addView(r);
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
        int col = MemberCard.color(key.equals("hdfcsky") ? "hdfc" : key);
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(7), dp(6), dp(3), dp(6));
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[]{ col & 0xFFFFFF | 0x44000000, 0x80050A1E }); d.setCornerRadius(dp(13)); d.setStroke(Math.max(1, dp(1)), Skin.c(col & 0xFFFFFF | 0x66000000)); c.setBackground(d);
        String shown = name.replace(" One", "").replace(" FinX", "");
        View bd = Glass.badge(this, key, shown, 21); ((LinearLayout.LayoutParams) bd.getLayoutParams()).rightMargin = dp(6); c.addView(bd);
        LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL);
        TextView v = Ui.text(this, num(n), 16, 0xFFFFFFFF, true); v.setSingleLine(true); v.setIncludeFontPadding(false);
        TextView l = Ui.text(this, shown, 10, 0xFFC3D0F2, false); l.setSingleLine(true); l.setIncludeFontPadding(false); l.setPadding(0, dp(1), 0, 0);
        t.addView(v); t.addView(l); c.addView(t);
        View.OnClickListener open = x -> showList("app:" + name, name + " accounts", n);
        c.setContentDescription(name + " accounts"); c.setOnClickListener(open); v.setOnClickListener(open);
        return c;
    }

    // ---------- leaderboard ----------

    private void leaderboard(JSONObject shown) {
        final JSONObject j0 = shown;
        headExcel("Leaderboard", "Team trade Excel", v -> excelPage(j0, ""));
        boardSeg = dates(boardDates, "Leaderboard "); body.addView(boardSeg, below(9)); paintGlassChips();
        List<JSONObject> l0 = byDone(shown.optJSONArray("members"));
        int ta = 0, tc = 0, tf = 0, more = 0; for (JSONObject m : l0) { ta += app(m, "angel", "done"); tc += app(m, "choice", "done"); tf += five(m); more += rest(m); }
        LinearLayout top = new LinearLayout(this);
        top.addView(big("angel", "All Angel", ta, Glass.INK), third(0)); top.addView(big("choice", "All Choice", tc, Glass.INK), third(8)); top.addView(big("", "Angel + Choice", ta + tc, DONE), third(8));
        body.addView(top, below(9));
        LinearLayout c = glassCard();
        final JSONObject j = shown; final String at = range;
        List<JSONObject> l = byDone(j.optJSONArray("members"));
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(6), 0, 0, dp(8));
        h.addView(Ui.text(this, "Member", 12, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, 2.7f));
        for (String a : new String[]{ "angel", "choice", "5paisa" }) {
            LinearLayout y = new LinearLayout(this);
            y.setGravity(Gravity.CENTER);
            y.addView(plainBadge(a)); y.setContentDescription(appTitle(a));
            h.addView(y, new LinearLayout.LayoutParams(0, -2, 0.76f));
        }
        h.addView(mid("Total", 12, Glass.INK2, false), new LinearLayout.LayoutParams(0, -2, 0.76f));
        c.addView(h);
        int rank = 0;
        for (JSONObject m : l) {
            rank++;
            String n = m.optString("name");
            int a = app(m, "angel", "done"), ch = app(m, "choice", "done"), fp = five(m), all = sum(m, "done");
            boolean first = rank == 1 && all > 0;
            if (rank > 2 || rank == 2 && all == 0) line(c, 1, Glass.LINE);
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
                        r.setPadding(dp(6), dp(3), 0, dp(3)); if (first) r.setBackground(winner());
            LinearLayout who = new LinearLayout(this);
            who.setGravity(Gravity.CENTER_VERTICAL);
            TextView no = Ui.text(this, String.valueOf(rank), 12, all > 0 && rank <= 3 ? 0xFF1A1408 : Glass.INK2, true);
            no.setGravity(Gravity.CENTER); no.setIncludeFontPadding(false);
            no.setBackground(all > 0 && rank <= 3 ? metal(rank) : Ui.round(Glass.RAISED, dp(12)));
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(dp(24), dp(24)); nl.rightMargin = dp(8); 
            who.addView(no, nl);
            View dpv = Fx.avatar(this, n, n, 30);
            { // the same place for every photo; the first three get a thin metal ring
                android.widget.FrameLayout ring = new android.widget.FrameLayout(this); if (all > 0 && rank <= 3) ring.setBackground(metal(rank));
                ring.addView(dpv, new android.widget.FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
                ring.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(34))); dpv = ring;
            }
            ((LinearLayout.LayoutParams) dpv.getLayoutParams()).rightMargin = dp(8); who.addView(dpv);
            TextView nm = Ui.text(this, shortName(l, n), 14, Glass.INK, true); nm.setSingleLine(true); nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            nm.setPadding(0, dp(8), dp(4), dp(7));
            who.addView(nm);
            r.addView(who, new LinearLayout.LayoutParams(0, -2, 2.7f));
            r.addView(cell(a, "member:" + n + ":done:angel", n + ": Angel trade", false, at), new LinearLayout.LayoutParams(0, -2, 0.76f));
            r.addView(cell(ch, "member:" + n + ":done:choice", n + ": Choice trade", false, at), new LinearLayout.LayoutParams(0, -2, 0.76f));
            r.addView(cell(fp, "member:" + n + ":done:=5paisa", n + ": 5paisa trade", false, at), new LinearLayout.LayoutParams(0, -2, 0.76f));
            TextView sum = cell(all, "member:" + n + ":done", n + ": all trades", true, at); if (first) sum.setTextColor(Skin.c(0xFFF3D68C));
            r.addView(sum, new LinearLayout.LayoutParams(0, -2, 0.76f));
            c.addView(r);
        }
        // v8.0: everybody together, the last line
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(dp(10), dp(6), 0, dp(6)); r.setBackground(Ui.tile(this, 0xFF1B3575, 0xFF4A6FD0, 13)); r.setContentDescription("Team total");
        TextView tt = Ui.text(this, "Team total", 14, Glass.INK, true); tt.setSingleLine(true); r.addView(tt, new LinearLayout.LayoutParams(0, -2, 2.6f));
        int[] n = { ta, tc, tf, ta + tc + tf + more };
        for (int i = 0; i < 4; i++) { TextView x = mid(num(n[i]), i == 3 ? 18 : 16, i == 3 ? DONE : Glass.INK, true); x.setPadding(0, dp(5), 0, dp(4)); r.addView(x, new LinearLayout.LayoutParams(0, -2, 0.76f)); }
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2); rl.topMargin = dp(8); c.addView(r, rl);
        if (more > 0) { TextView x = Ui.text(this, "Total also has " + num(more) + (more == 1 ? " trade" : " trades") + " of other apps.", 12, Glass.INK2, false); x.setPadding(dp(4), dp(8), 0, 0); c.addView(x); }
    }
    /** One number over the leaderboard. */
    private View big(String app, String label, int n, int color) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(12), dp(11), dp(8), dp(10)); c.setBackground(new MemberCard.Back(this, 0));
        LinearLayout h = new LinearLayout(this); h.setGravity(Gravity.CENTER_VERTICAL); h.setMinimumHeight(dp(20)); if (!app.isEmpty()) h.addView(Glass.badge(this, app, label, 18));
        TextView l = Ui.text(this, label, 12, Glass.INK2, false); l.setSingleLine(true); h.addView(l); c.addView(h);
        TextView v = Ui.text(this, num(n), 24, color, true); v.setSingleLine(true); v.setIncludeFontPadding(false); v.setPadding(0, dp(5), 0, 0); c.addView(v);
        c.setContentDescription(label + " " + n); return c;
    }
    /** v8.0: which trades, whose, which day. */
    private void excelPage(JSONObject j, String who) {
        java.util.ArrayList<String> n = new java.util.ArrayList<>(); for (JSONObject m : byDone(j == null ? null : j.optJSONArray("members"))) n.add(m.optString("name"));
        if (!who.isEmpty() && !n.contains(who)) n.add(0, who);
        startActivity(new Intent(this, MoreActivity.class).putExtra("mode", "excel").putExtra("member", who).putStringArrayListExtra("names", n)); Fx.in(this);
    }
    /** First name; the full name when two members share it. */
    private static String shortName(List<JSONObject> l, String n) {
        String f = n.trim().split(" ")[0]; int same = 0;
        for (JSONObject m : l) if (m.optString("name").trim().split(" ")[0].equalsIgnoreCase(f)) same++;
        return same > 1 ? n : f;
    }
    /** 5paisa has its own column; the rest is what is in none of the three. */
    private static int five(JSONObject m) { JSONArray a = m.optJSONArray("apps"); for (int i = 0; a != null && i < a.length(); i++) if ("5paisa".equals(a.optJSONObject(i).optString("key"))) return a.optJSONObject(i).optInt("done"); return 0; }
    private static int rest(JSONObject m) { return Math.max(0, app(m, "hdfc", "done") + app(m, "other", "done") - five(m)); }
    private View plainBadge(String a) { View v = Glass.badge(this, a, appTitle(a), 24); ((LinearLayout.LayoutParams) v.getLayoutParams()).rightMargin = 0; return v; }
    /** Gold, silver, bronze for the first three. */
    private android.graphics.drawable.GradientDrawable metal(int rank) {
        int[] k = rank == 1 ? new int[]{ 0xFFFFF1C2, 0xFFEDCB78, 0xFFB98732 } : rank == 2 ? new int[]{ 0xFFFFFFFF, 0xFFCBD4E1, 0xFF8792A8 } : new int[]{ 0xFFFFDCC0, 0xFFE09A67, 0xFF9A5733 };
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, k); g.setShape(android.graphics.drawable.GradientDrawable.OVAL); return g;
    }
    private android.graphics.drawable.GradientDrawable winner() {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, Skin.all(0xFF3A2E14, 0xFF1C2036, 0xFF15275A));
        g.setCornerRadius(dp(14)); g.setStroke(Math.max(1, dp(1)), Skin.c(0x99EDCB78)); return g;
    }
    private TextView mid(String s, float size, int color, boolean bold) { TextView t = Ui.text(this, s, size, color, bold); t.setGravity(Gravity.CENTER); t.setSingleLine(true); return t; }
    private TextView cell(int n, String key, String title, boolean total, String days) {
        TextView t = mid(String.valueOf(n), total ? 18 : 15, n == 0 ? 0xFF5E6C8A : total ? DONE : Glass.INK, true);
        t.setPadding(0, dp(8), 0, dp(7));
        t.setOnClickListener(v -> startList(key, title, n, days, rangeQuery()));
        return t;
    }
    private void line(LinearLayout c, int h, int color) { View v = new View(this); v.setBackgroundColor(Skin.c(color)); c.addView(v, new LinearLayout.LayoutParams(-1, dp(h))); }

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
        c.setBackground(new MemberCard.Back(this, 0));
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

    private static String appTitle(String a) { return a.isEmpty() ? "All apps" : a.equals("other") ? "Other" : Ui.appName(a); }


    // ---------- members ----------

    /** Drawn in MemberCard, always the whole card (v8.0). */
    private void memberCard(JSONObject m, int rank) { body.addView(member(m, rank), below(9)); }
    private LinearLayout.LayoutParams below(int gap) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(gap); return lp; }
    private View member(JSONObject m, int rank) {
        String name = m.optString("name"); View[] me = new View[1];
        me[0] = MemberCard.make(this, m, rank, range.equals("today"), agentsNow == null ? null : agentsNow.optJSONObject(Fx.key(name)), this::showList, what -> {
            if (what.equals("Chats")) { startActivity(new Intent(this, ListActivity.class).putExtra("fromAdmin", true).putExtra("asMember", name)); Fx.in(this); }
            else if (what.equals("Transfer")) team("transfer", name);
            else if (what.equals("Excel")) excelPage(now, name);
            else if (what.equals("Praise")) praise(name);
            else memberDialog(m);
        });
        return me[0];
    }
    private void praise(String name) {
        Api.post(this, "/api/admin/praise", json("name", name), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (!isFinishing()) Toast.makeText(AdminActivity.this, "Praise sent to " + name + " ✓", Toast.LENGTH_SHORT).show(); }
            public void fail(Exception e) { if (!isFinishing()) Toast.makeText(AdminActivity.this, "Not sent: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
        });
    }
    private LinearLayout.LayoutParams third(int left) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1); lp.leftMargin = dp(left); return lp; }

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

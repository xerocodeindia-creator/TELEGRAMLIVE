package com.aisha.team;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Trade Qualified users (same list as the dashboard filter), unread first. */
public class ListActivity extends Activity {
    static class User { String id, name, phone, apps, bonus, preview, tradeStatus, tradeBy, tradeCampaign, trades = "", tradeTags = ""; long lastTime, tradeAt, waitFrom; int unread; boolean lastIn, locked; String assignedTo = ""; }

    private final List<User> all = new ArrayList<>();
    private final List<User> shown = new ArrayList<>();
    private TextView header, status;
    private EditText search;
    private Adapter adapter;
    private boolean loading;
    private int asked;
    private Fx.Refresh refresh;
    private FrameLayout face;
    private ListView list;
    /** The list as last shown, kept in memory: the screen is never empty when it is opened again. */
    static List<User> lastUsers;
    private String lastText = "";
    private final java.util.Map<String, Long> ready = new java.util.HashMap<>(); // chats whose newest messages are on the phone
    private final Runnable preloadRun = this::preload;
    // Filter chips: key → label. "all" clears the filter.
    private static final String[][] FILTERS = BuildConfig.TEAM_ADMIN
        ? new String[][] { {"all", Ui.t("All", "Sab")}, {"unread", "Unread"}, {"bonus1", Ui.t("No reply", "Reply nahi")}, {"bonus2", Ui.t("Replied", "Reply aaya")}, {"angel", "Angel One"}, {"choice", "Choice FinX"}, {"hdfc", "HDFC SKY"} }
        : new String[][] { {"all", "Sab"}, {"unread", "Unread"}, {"bonus1", "Bonus 1"}, {"bonus2", "Bonus 2"}, {"choice", "Choice"}, {"hdfc", "HDFC"}, {"bajaj", "Bajaj"} };
    private String filterKey = "all";
    private final List<TextView> chips = new ArrayList<>();
    // Tabs: Trade Qualified (no status) / Trade Done / Trade Not Interested.
    // Ashish Team (27 Nov 2026): only bonus-campaign users; first tab "Activate" (no status yet) instead of TQ.
    // The website dashboard still shows the full Trade Qualified list.
    private static final String[][] TABS = BuildConfig.TEAM_ADMIN
        ? new String[][] { {"", "🚀 Activate"}, {"payment_sent", "Payment"}, {"done", "Done"}, {"not_interested", "Not Int"} }
        : new String[][] { {"", "TQ"}, {"payment_sent", "Payment"}, {"done", "Done"}, {"not_interested", "Not Int"} };
    private String tab = "";
    private final List<TextView> tabViews = new ArrayList<>();
    // Date filter on the last message (IST day).
    // Activate tab: date of the last message. Payment / Done / Not Int tabs: date the status was set (1 Dec 2026).
    private static final String[][] DATES = { {"any", Ui.t("All dates", "Sab dates")}, {"today", Ui.t("Today", "Aaj")}, {"yday", Ui.t("Yesterday", "Kal")}, {"3d", Ui.t("Last 3 days", "3 din")}, {"month", Ui.t("This month", "Is mahine")}, {"custom", "Customize"} };
    // Ashish Team v3.0: own from – to dates (yyyy-MM-dd, IST) for the "custom" choice.
    private String from = "", to = "";
    // Ashish Team (2 Dec 2026): opens on All dates; Team Dhruv keeps This month (tests may change it).
    static String DEFAULT_DATE = BuildConfig.V24 ? "any" : "month";
    private String dateKey = DEFAULT_DATE;
    private final List<TextView> dateChips = new ArrayList<>();
    private TextView filterBtn, clearBtn;
    // Ashish Team member strip: "Aapne N trade karwaye" + today's target (from the admin).
    private TextView banner;
    private String asMember; // admin viewing one member's chats
    private int target = 0;
    private List<User> currentBase = new ArrayList<>();
    /** v7.5 (27 Dec 2026): cards with the waiting time, first only for the admin; v7.6: for every agent too. */
    private boolean cards; private String appKey = ""; private final java.util.Map<String, TextView> appChips = new java.util.LinkedHashMap<>();
    private View filterBox; private TextView what; private LinearLayout infoRow; private long drawn;
    private final Runnable tick = new Runnable() { public void run() { if (cards && System.currentTimeMillis() - drawn > 20000) { drawn = System.currentTimeMillis(); adapter.notifyDataSetChanged(); } if (live == null || !live.works || System.currentTimeMillis() - loadedAt > 60000) load(); Api.MAIN.postDelayed(this, 4000); } };
    // v7.7 (28 Dec 2026): only the chats that changed, the moment they change. The whole list is read again once a minute.
    private long loadedAt; private Api.Live live;
    private volatile String since = "", meSig = ""; private final Object raw0 = new Object();
    private List<User> raw = new ArrayList<>(); // the list exactly as the server said it
    private void listen() {
        if (!BuildConfig.IS_AAROHI) return;
        live = new Api.Live(this) {
            private String from = "";
            String path() { from = since; return from.isEmpty() ? "" : "/api/live?since=" + Api.enc(from) + "&me=" + meSig + "&bonusOnly=1" + (asMember == null ? "" : "&as=" + android.net.Uri.encode(asMember)); }
            void got(JSONObject j) {
                if (j.optBoolean("reset")) { synchronized (raw0) { since = ""; } Api.MAIN.post(() -> { if (!isFinishing()) { loading = false; load(); } }); return; }
                final List<User> l = parse(j); final java.util.Set<String> out = new java.util.HashSet<>();
                JSONArray g = j.optJSONArray("gone"); for (int i = 0; g != null && i < g.length(); i++) out.add(g.optString(i));
                final JSONObject me = j.optJSONObject("me");
                // The whole list came in between: this answer belongs to the older one, ask again from there.
                synchronized (raw0) { if (!since.equals(from)) return; since = j.optString("live"); }
                meSig = j.optString("meSig");
                Api.MAIN.post(() -> { if (!isFinishing()) change(l, out, me); });
            }
            void refused() { Api.MAIN.post(() -> { if (!isFinishing()) load(); }); }
        };
    }
    private void change(List<User> l, java.util.Set<String> out, JSONObject me) {
        if (me != null) { if (me.has("target")) target = me.optInt("target", 0); paintMine(me); }
        boolean known = false;
        if (l.isEmpty()) for (User u : raw) if (out.contains(u.id)) { known = true; break; }
        if (l.isEmpty() && !known) return; // only other agents' users
        for (User u : l) out.add(u.id);
        List<User> next = new ArrayList<>(raw.size() + l.size());
        next.addAll(l); for (User u : raw) if (!out.contains(u.id)) next.add(u);
        raw = next; lastText = "";
        showUsers(new ArrayList<>(next), false);
    }

    @Override
    protected void onCreate(Bundle b) {
        Ui.look(false); // 25 Dec 2026 (admin): the chats look the same for the admin and the team; only the admin panel is blue
        super.onCreate(b);
        if (!Api.hasSession(this)) { startActivity(new Intent(this, LoginActivity.class)); finish(); return; }
        if (Api.isCaller(this)) { startActivity(new Intent(this, CallerActivity.class)); finish(); return; } // v8.6
        if (Api.isMaster(this) && !getIntent().getBooleanExtra("fromAdmin", false)) { startActivity(new Intent(this, AdminActivity.class)); finish(); return; }
        asMember = Api.isMaster(this) ? getIntent().getStringExtra("asMember") : null;
        cards = BuildConfig.IS_AAROHI;
        int p = Ui.dp(this, 14);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.root(root); if (cards) Skin.page(root, ChatCard.BG);

        if (BuildConfig.IS_AAROHI) {
            root.addView(nameRow()); // v6.0: photo, name and the big Refresh button at the very top
            mine = new LinearLayout(this); mine.setOrientation(LinearLayout.VERTICAL); mine.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), 0); mine.setVisibility(View.GONE); root.addView(mine, new LinearLayout.LayoutParams(-1, -2));
        }

        // Row 1: search + Filter + logout (compact).
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 6));
        if (cards) { top.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 8)); top.setFocusableInTouchMode(true); top.requestFocus(); }
        header = Ui.text(this, "", 1, Ui.TEXT, false);
        search = new EditText(this);
        search.setHint(Ui.t("🔍  Name, phone or ID", "🔍  Naam, phone ya ID"));
        search.setHintTextColor(Skin.c(Ui.MUTED));
        search.setTextColor(Skin.c(Ui.TEXT));
        search.setTextSize(14);
        search.setSingleLine(true);
        search.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 10)));
        search.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        if (cards) {
            search.setHint("Name, phone or ID"); search.setTypeface(Glass.font(this, false)); search.setHintTextColor(Skin.c(ChatCard.MUTED)); search.setTextColor(Skin.c(ChatCard.INK)); search.setBackground(null); search.setPadding(Ui.dp(this, 9), 0, Ui.dp(this, 8), 0);
            LinearLayout box = new LinearLayout(this); box.setGravity(Gravity.CENTER_VERTICAL); box.setPadding(Ui.dp(this, 13), 0, 0, 0); box.setBackground(ChatCard.tile(this, ChatCard.CARD, ChatCard.LINE, 14));
            box.addView(Glass.icon(this, "a_search", ChatCard.MUTED, 18)); box.addView(search, new LinearLayout.LayoutParams(0, -1, 1)); top.addView(box, new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1));
        } else top.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) { }
            public void onTextChanged(CharSequence s, int a, int b2, int c) { filter(); }
            public void afterTextChanged(Editable e) { }
        });
        filterBtn = Ui.text(this, "Filter", 13, Ui.TEXT, true);
        filterBtn.setGravity(Gravity.CENTER);
        filterBtn.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-2, -2); flp.leftMargin = Ui.dp(this, 8);
        filterBtn.setOnClickListener(v -> openFilters());
        if (cards) { filterBox = ChatCard.button(this, "filter", "Filter", v -> openFilters()); top.addView(filterBox); } else top.addView(filterBtn, flp);
        TextView logout = Ui.text(this, "⏻", 18, Ui.MUTED, false);
        logout.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        View.OnClickListener bye = v -> new android.app.AlertDialog.Builder(this).setMessage(Ui.t("Log out?", "Logout karein?")).setNegativeButton(Ui.t("No", "Nahi"), null)
            .setPositiveButton(Ui.t("Yes", "Haan"), (d, w) -> { Api.clearSession(this); startActivity(new Intent(this, LoginActivity.class)); finish(); }).show();
        logout.setOnClickListener(bye);
        if (cards) { leave.setOnClickListener(bye); } else if (Api.isMaster(this)) {
            TextView adm = Ui.text(this, "📊", 18, Ui.TEXT, false);
            adm.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
            adm.setOnClickListener(v -> startActivity(new Intent(this, AdminActivity.class)));
            top.addView(adm);
        }
        if (cards) { } else if (Ui.G) {
            View out = Glass.circle(this, "power", 0x26FFFFFF, 0xFFFFFFFF, 40);
            out.setContentDescription("Log out");
            ((LinearLayout.LayoutParams) out.getLayoutParams()).leftMargin = Ui.dp(this, 8);
            out.setOnClickListener(bye);
            top.addView(out);
        } else top.addView(logout);
        root.addView(top);

        banner = Ui.text(this, "", 13, 0xFFFFFFFF, true);
        banner.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 12), Ui.dp(this, 7));
        banner.setBackground(Ui.round(0xFF1F6F4A, Ui.dp(this, 10)));
        banner.setVisibility(View.GONE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.setMargins(Ui.dp(this, 10), 0, Ui.dp(this, 10), Ui.dp(this, 6));
        root.addView(banner, blp);

        // Row 2: the three lists as one thin segmented bar.
        LinearLayout tabRow = new LinearLayout(this);
        if (!cards) tabRow.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 10)));
        if (!cards) tabRow.setPadding(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
        for (String[] t : TABS) {
            TextView tv = Ui.text(this, t[1], 13, Ui.TEXT, true);
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(true);
            tv.setPadding(Ui.dp(this, BuildConfig.V24 ? 2 : 4), Ui.dp(this, 6), Ui.dp(this, BuildConfig.V24 ? 2 : 4), Ui.dp(this, 6));
            String key = t[0];
            tv.setOnClickListener(v -> { tab = key; filter(); });
            tabViews.add(tv);
            if (cards) { tv.setSingleLine(false); tv.setPadding(0, Ui.dp(this, 7), 0, Ui.dp(this, 5)); tv.setTypeface(Glass.font(this, true)); tv.setIncludeFontPadding(false); LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1); if (tabViews.size() > 1) cl.leftMargin = Ui.dp(this, 7); tabRow.addView(tv, cl); continue; }
            // 2 Dec 2026: width follows the text (+ shared extra space) so "Activate 103" is never cut to "10".
            tabRow.addView(tv, new LinearLayout.LayoutParams(BuildConfig.V24 ? -2 : 0, -2, 1));
        }
        LinearLayout.LayoutParams trp = new LinearLayout.LayoutParams(-1, -2);
        trp.setMargins(Ui.dp(this, 10), 0, Ui.dp(this, 10), Ui.dp(this, 4));
        if (cards) trp.setMargins(Ui.dp(this, 14), Ui.dp(this, 2), Ui.dp(this, 14), Ui.dp(this, 8));
        root.addView(tabRow, trp);
        if (cards) appRow(root);

        // Row 3: one small line — count + active filters (✕ clears them).
        LinearLayout info = new LinearLayout(this);
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.setPadding(Ui.dp(this, 12), Ui.dp(this, 2), Ui.dp(this, 12), Ui.dp(this, 4));
        status = Ui.text(this, "Loading…", 12, Ui.MUTED, false);
        status.setSingleLine(true);
        status.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        clearBtn = Ui.text(this, Ui.t("✕ Clear", "✕ hatao"), 12, Ui.ACCENT, true);
        clearBtn.setPadding(Ui.dp(this, 8), Ui.dp(this, 2), 0, Ui.dp(this, 2));
        clearBtn.setOnClickListener(v -> { appKey = ""; filterKey = "all"; dateKey = DEFAULT_DATE; filter(); });
        info.addView(clearBtn);
        if (cards) { // the numbers stand under the title; this line is only there while a filter is on
            info.removeView(status); what = ChatCard.text(this, "", 12, ChatCard.MUTED, false); what.setSingleLine(true); what.setEllipsize(TextUtils.TruncateAt.END); info.addView(what, 0, new LinearLayout.LayoutParams(0, -2, 1));
            status.setTypeface(Glass.font(this, false)); status.setTextColor(Skin.c(ChatCard.MUTED)); status.setTextSize(11.5f); titleBox.addView(status, new LinearLayout.LayoutParams(-1, -2)); infoRow = info; info.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 14), Ui.dp(this, 6)); clearBtn.setTypeface(Glass.font(this, true));
        }
        root.addView(info);

        list = new ListView(this);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, pos, id) -> {
            User u = shown.get(pos);
            if (u.locked) { Toast.makeText(this, Ui.t("🔒 Trade done — this chat is closed", "🔒 Trade Done — ye chat band hai"), Toast.LENGTH_SHORT).show(); return; }
            Intent i = new Intent(this, ChatActivity.class);
            i.putExtra("id", u.id); i.putExtra("name", u.name); i.putExtra("phone", u.phone); i.putExtra("apps", u.apps);
            i.putExtra("tradeStatus", u.tradeStatus); i.putExtra("tradeBy", u.tradeBy); i.putExtra("tradeAt", u.tradeAt); i.putExtra("tradeCampaign", u.tradeCampaign); i.putExtra("trades", u.trades);
            startActivity(i); Fx.in(this);
        });
        if (BuildConfig.IS_AAROHI) list.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
            public void onScrollStateChanged(android.widget.AbsListView v, int st) { if (st == SCROLL_STATE_IDLE) preloadSoon(); }
            public void onScroll(android.widget.AbsListView v, int a, int b2, int n) { }
        });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        // Show the last list at once (memory, else the saved file); the live list replaces it a moment later.
        if (lastUsers != null) showUsers(new ArrayList<>(lastUsers), true);
        else {
            final android.content.Context app = getApplicationContext();
            Api.IO.execute(() -> { try {
                String c = Api.cachedList(app); if (c.isEmpty()) return;
                List<User> l = parse(new JSONObject(c));
                Api.MAIN.post(() -> { if (all.isEmpty() && !isFinishing()) showUsers(l, true); });
            } catch (Exception ignored) { } });
        }
        if (asMember != null) { status.setText("👁 " + asMember + "'s chats — loading…"); if (!cards) search.setHint("👁 " + asMember + "'s chats · search"); }
        filter();
        if (Api.memberName(this).isEmpty()) askMemberName();
    }

    @Override protected void onResume() {
        super.onResume();
        Ui.look(false);
        if (!Api.hasSession(this)) { if (!isFinishing()) { startActivity(new Intent(this, LoginActivity.class)); finish(); } return; }
        boolean moved = false;
        for (User u : all) {
            Object[] sent = Api.lastSent.get(u.id);
            if (sent != null && (Long) sent[0] > u.lastTime) { u.lastTime = (Long) sent[0]; u.preview = "You: " + sent[1]; u.unread = 0; moved = true; }
        }
        if (moved) { java.util.Collections.sort(all, (x, y) -> Long.compare(y.lastTime, x.lastTime)); filter(); }
        Api.MAIN.removeCallbacks(tick); if (live == null) listen(); loadedAt = 0; tick.run(); if (live != null) live.start();
    }
    @Override protected void onPause() { super.onPause(); if (live != null) live.stop(); Api.MAIN.removeCallbacks(tick); Api.MAIN.removeCallbacks(preloadRun); }

    private LinearLayout nameRow() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 10), 0);
        face = new FrameLayout(this);
        r.addView(face);
        String me = Api.memberName(this).trim();
        TextView n = Ui.text(this, asMember != null ? asMember + "'s chats" : Api.isMaster(this) ? "All chats" : me, 19, Ui.TEXT, true);
        n.setSingleLine(true); n.setEllipsize(TextUtils.TruncateAt.END); n.setPadding(Ui.dp(this, 11), 0, Ui.dp(this, 8), 0);
        LinearLayout nc = new LinearLayout(this); nc.setOrientation(LinearLayout.VERTICAL); nc.addView(n);
        r.addView(nc, new LinearLayout.LayoutParams(0, -2, 1));
        if (cards) {
            r.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), 0); titleBox = nc; n.setTypeface(Glass.font(this, true)); n.setIncludeFontPadding(false); n.setPadding(0, 0, 0, 0); n.setTextColor(Skin.c(ChatCard.INK)); nc.setPadding(Ui.dp(this, 10), 0, 0, 0);
            if (Api.isMaster(this)) r.addView(ChatCard.button(this, "bars", "Admin home", v -> startActivity(new Intent(this, AdminActivity.class))));
            if (asMember == null) r.addView(ChatCard.button(this, "palette", "Change the look", v -> { startActivity(new Intent(this, SkinActivity.class)); Fx.in(this); }));
            leave = ChatCard.button(this, "power", "Log out", null); r.addView(leave);
        }
        refresh = new Fx.Refresh(this, 0xFF2563EB, () -> { Api.needFresh = true; loading = false; ready.clear(); lastText = ""; load(); loadPhotos(); });
        if (cards) { // only the turning arrow, as in his design
            refresh.label.setVisibility(View.GONE); refresh.setContentDescription("Refresh"); refresh.setPadding(0, 0, 0, 0); refresh.setBackground(Ui.round(ChatCard.BLUE, Ui.dp(this, 14)));
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)); rl.leftMargin = Ui.dp(this, 7); r.addView(refresh, rl);
        } else r.addView(refresh);
        paintFace(); loadPhotos();
        return r;
    }
    private LinearLayout titleBox; private View leave;
    /** One tap: only the people of one app. In Activate a finished trade of that app does not count any more. */
    private void appRow(LinearLayout root) {
        LinearLayout r = new LinearLayout(this); r.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 8));
        for (String k : new String[]{ "", "angel", "choice", "5paisa" }) {
            TextView t = ChatCard.text(this, k.isEmpty() ? "All apps" : Ui.appName(k), 12, ChatCard.INK, true); t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setPadding(Ui.dp(this, k.isEmpty() ? 10 : 6), 0, Ui.dp(this, k.isEmpty() ? 10 : 9), 0);
            android.graphics.drawable.Drawable g = ChatCard.logo(this, k, 18); if (g != null) { t.setCompoundDrawables(g, null, null, null); t.setCompoundDrawablePadding(Ui.dp(this, 4)); }
            t.setOnClickListener(v -> { appKey = k; filter(); }); appChips.put(k, t);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, Ui.dp(this, 32)); if (!k.equals("5paisa")) l.rightMargin = Ui.dp(this, 5); r.addView(t, l);
        }
        root.addView(r); root.addView(ChatCard.legend(this));
    }
    private boolean ofApp(User u) { if (appKey.isEmpty()) return true; String s = ChatCard.states(u.trades).get(appKey); return s != null && !(u.tradeStatus.isEmpty() && s.equals("done")); }

    /** v6.8: wallet, UPI payments, going offline and payments for teammates, always on the screen. */
    private LinearLayout mine;
    private void paintMine(JSONObject me) {
        if (mine == null || me == null || asMember != null || Api.isMaster(this)) return;
        Duty.fresh(this, me.optJSONObject("duty"));
        Mine.panel(this, mine, me, () -> { Api.needFresh = true; loading = false; load(); });
        if (!setupAsked) { setupAsked = true; Alerts.start(this); }
    }
    private static boolean setupAsked;

    private void paintFace() {
        if (face == null) return;
        String me = Api.memberName(this).trim();
        face.removeAllViews();
        face.addView(asMember != null ? Fx.avatar(this, asMember, asMember, 44) : Fx.avatar(this, Fx.mine(this), me.isEmpty() ? "Admin" : me, 44));
        face.setContentDescription("My photo");
        if (asMember == null) face.setOnClickListener(v -> Mine.profile(this));
    }
    private void loadPhotos() {
        Api.get(this, "/api/photo", new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (isFinishing() || j.optJSONObject("photos") == null) return; Fx.versions(ListActivity.this, j.optJSONObject("photos")); paintFace(); }
            public void fail(Exception e) { }
        });
    }

    private void preloadSoon() { if (!BuildConfig.IS_AAROHI) return; Api.MAIN.removeCallbacks(preloadRun); Api.MAIN.postDelayed(preloadRun, 120); }
    /** Brings the last messages of the chats on the screen (and the next ones) to the phone before he taps them. */
    private void preload() {
        List<String> ids = new ArrayList<>();
        int from = Math.max(0, list.getFirstVisiblePosition() - 10), to = Math.min(shown.size(), Math.max(from + 45, list.getLastVisiblePosition() + 25));
        for (int i = from; i < to && ids.size() < 50; i++) {
            User u = shown.get(i); Long at = ready.get(u.id);
            if (u.locked || (at != null && at >= u.lastTime)) continue;
            ready.put(u.id, u.lastTime); ids.add(u.id);
        }
        if (!ids.isEmpty()) Api.preload(this, ids);
    }

    private void load() {
        if (loading) return;
        loading = true;
        // Ashish Team: ask the server for bonus users only (the app shows nothing else) — smaller and faster.
        String q = BuildConfig.V2 ? "bonusOnly=1" : "";
        // Admin "👁 See chats" of one team member (2 Dec 2026): the same list that member sees (his users only).
        if (asMember != null) q += "&as=" + android.net.Uri.encode(asMember);
        String path = Api.needFresh ? "/api/tq?fresh=1" + (q.isEmpty() ? "" : "&" + q) : "/api/tq" + (q.isEmpty() ? "" : "?" + q);
        Api.needFresh = false;
        final int mine = ++asked;
        final String before = lastText;
        final android.content.Context app = getApplicationContext();
        // Read, compare and prepare away from the screen thread; when nothing changed nothing is drawn (v6.0).
        Api.work(this, path, j -> {
            JSONObject me = j.optJSONObject("me");
            Loaded l = new Loaded(); l.target = me == null ? -1 : me.optInt("target", 0); l.me = me;
            l.live = j.optString("live");
            j.remove("serverTime"); j.remove("readAt"); j.remove("live");
            l.text = j.toString();
            if (l.text.equals(before)) return l;
            if (asMember == null) Api.saveList(app, l.text);
            l.users = parse(j);
            return l;
        }, new Api.Done<Loaded>() {
            public void ok(Loaded l) {
                if (mine != asked || isFinishing()) return;
                loading = false;
                if (refresh != null) refresh.done(true);
                if (l.target >= 0) target = l.target;
                paintMine(l.me);
                loadedAt = System.currentTimeMillis();
                if (l.users == null) { filterStatus(); synchronized (raw0) { if (since.isEmpty()) since = l.live; } return; }
                synchronized (raw0) { since = l.live; } raw = new ArrayList<>(l.users);
                lastText = l.text;
                showUsers(l.users, false);
            }
            public void fail(Exception e) {
                if (mine != asked) return;
                loading = false;
                if (refresh != null) refresh.done(false);
                if (e instanceof Api.Unauthorized) { startActivity(new Intent(ListActivity.this, LoginActivity.class)); finish(); return; }
                status.setText(Ui.t("Could not load: ", "Load nahi hua: ") + e.getMessage() + Ui.t(" — retrying", " — dobara try ho raha hai"));
            }
        });
    }
    private static class Loaded { String text, live = ""; List<User> users; int target; JSONObject me; }
    private void filterStatus() { if (status.getText().toString().startsWith("Could not load") || status.getText().toString().startsWith("Load nahi")) filter(); }

    private void showUsers(List<User> l, boolean saved) {
        all.clear();
        for (User u : l) {
            if (saved && asMember != null && !u.assignedTo.equalsIgnoreCase(asMember)) continue; // his users from the full list
            Object[] sent = Api.lastSent.get(u.id);
            if (sent != null) { // a reply just sent from this phone counts at once, even before the server has it
                long t = (Long) sent[0];
                if (t > u.lastTime) { u.lastTime = t; u.preview = "You: " + sent[1]; u.unread = 0; } else if (!saved) Api.lastSent.remove(u.id);
            }
            all.add(u);
        }
        if (BuildConfig.IS_AAROHI && asMember == null && !saved) News.tidy(this, all);
        if (asMember == null && !saved) lastUsers = new ArrayList<>(l);
        // Same order as the web dashboard: most recent message first.
        java.util.Collections.sort(all, (x, y) -> Long.compare(y.lastTime, x.lastTime));
        filter();
    }

    private List<User> parse(JSONObject j) {
                List<User> all = new ArrayList<>();
                JSONArray arr = j.optJSONArray("users");
                for (int i = 0; arr != null && i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    User u = new User();
                    u.id = o.optString("id"); u.name = o.optString("name"); u.phone = o.optString("phone");
                    JSONArray apps = o.optJSONArray("apps");
                    List<String> a = new ArrayList<>();
                    for (int k = 0; apps != null && k < apps.length(); k++) a.add(apps.optString(k));
                    u.apps = TextUtils.join(" · ", a);
                    u.bonus = o.optString("bonus");
                    if (BuildConfig.TEAM_ADMIN && u.bonus.isEmpty()) continue; // Ashish Team: bonus-campaign users only
                    u.unread = o.optInt("unread");
                    u.lastTime = o.optLong("lastTime"); u.waitFrom = u.unread == 0 ? 0 : o.optLong("waitFrom") > 0 ? o.optLong("waitFrom") : u.lastTime;
                    JSONObject last = o.optJSONObject("last");
                    u.preview = last == null ? Ui.t("No new message", "Koi naya message nahi (3 din)") : (last.optString("direction").equals("in") ? "" : "You: ") + last.optString("text").replace('\n', ' ');
                    u.lastIn = last != null && last.optString("direction").equals("in");
                    u.tradeStatus = o.optString("tradeStatus");
                    u.tradeBy = o.optString("tradeStatusBy");
                    u.tradeCampaign = o.optString("tradeCampaign");
                    JSONObject tr = o.optJSONObject("trades");
                    u.trades = tr == null ? "" : tr.toString();
                    u.tradeTags = Ui.tradeTags(u.trades);
                    u.tradeAt = Ui.parse(o.optString("tradeStatusAt"));
                    u.locked = o.optBoolean("locked") && Api.isMember(this);
                    u.assignedTo = o.optString("assignedTo");
                    all.add(u);
                }
                return all;
    }

    private boolean matches(User u, String key) {
        switch (key) {
            case "unread": return u.unread > 0;
            case "bonus1": return u.bonus.equals("step1");
            case "bonus2": return u.bonus.equals("step2");
            case "choice": return u.apps.contains("Choice");
            case "hdfc": return u.apps.contains("HDFC");
            case "angel": return u.apps.contains("Angel One");
            case "bajaj": return u.apps.contains("Bajaj");
            default: return true;
        }
    }

    private boolean inDate(User u, String key) {
        if (key.equals("any")) return true;
        // Ashish Team (1 Dec 2026): users in Payment / Done / Not Int are dated by when that status was set.
        long t = BuildConfig.V2 && u.tradeStatus != null && !u.tradeStatus.isEmpty() && u.tradeAt > 0 ? u.tradeAt : u.lastTime;
        if (t == 0) return false;
        long now = System.currentTimeMillis();
        String d = Ui.day(t);
        switch (key) {
            case "today": return d.equals(Ui.day(now));
            case "yday": return d.equals(Ui.day(now - 86400000L));
            case "3d": return d.compareTo(Ui.day(now - 2 * 86400000L)) >= 0;
            case "month": return d.startsWith(Ui.day(now).substring(0, 8));
            case "custom": return !from.isEmpty() && d.compareTo(from) >= 0 && d.compareTo(to) <= 0;
            default: return true;
        }
    }

    /** Team member name (saved on the phone) — shown as "by" on Trade done / Not interested. */
    private void askMemberName() {
        EditText et = new EditText(this);
        et.setHint(Ui.t("Your name", "Aapka naam"));
        et.setSingleLine(true);
        int pad = Ui.dp(this, 20);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);
        box.addView(et, new LinearLayout.LayoutParams(-1, -2));
        new android.app.AlertDialog.Builder(this)
            .setTitle(Ui.t("What is your name?", "Aapka naam kya hai?"))
            .setMessage(Ui.t("Your name is shown on Trade done / Not interested.", "Trade done / Not interested pe aapka naam dikhega."))
            .setView(box)
            .setCancelable(false)
            .setPositiveButton("Save", (d, w) -> {
                String n = et.getText().toString().trim();
                if (n.isEmpty()) askMemberName(); else Api.setMemberName(this, n);
            })
            .show();
    }

    /** One dialog with both choices: what (Unread, Bonus, app) and when (date). */
    private void openFilters() {
        int pad = Ui.dp(this, 18);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);
        android.widget.RadioGroup what = new android.widget.RadioGroup(this);
        android.widget.RadioGroup when = new android.widget.RadioGroup(this);
        box.addView(Ui.text(this, Ui.t("Who", "Kaun"), 13, Ui.ACCENT, true));
        for (int i = 0; i < FILTERS.length; i++) {
            int n = 0; for (User u : currentBase) if (matches(u, FILTERS[i][0])) n++;
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setId(100 + i); rb.setText(FILTERS[i][1] + "  (" + n + ")"); rb.setChecked(FILTERS[i][0].equals(filterKey));
            what.addView(rb);
        }
        box.addView(what);
        TextView wh = Ui.text(this, tab.isEmpty() ? Ui.t("When (last message)", "Kab (aakhri message)") : Ui.t("When (status date)", "Kab (status ki date)"), 13, Ui.ACCENT, true);
        wh.setPadding(0, Ui.dp(this, 10), 0, 0);
        box.addView(wh);
        for (int i = 0; i < DATES.length; i++) {
            if (DATES[i][0].equals("custom") && !Ui.G) continue;
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            int n = 0; for (User u : all) if (tab.equals(u.tradeStatus) && inDate(u, DATES[i][0]) && matches(u, filterKey)) n++;
            rb.setId(200 + i); rb.setText(DATES[i][0].equals("custom") ? (from.isEmpty() ? "Customize…" : Glass.span(from, to) + "  (" + n + ")") : BuildConfig.V2 ? DATES[i][1] + "  (" + n + ")" : DATES[i][1]); rb.setChecked(DATES[i][0].equals(dateKey));
            when.addView(rb);
        }
        box.addView(when);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(box);
        new android.app.AlertDialog.Builder(this)
            .setTitle("Filter")
            .setView(sv)
            .setNeutralButton("Clear", (d, w) -> { appKey = ""; filterKey = "all"; dateKey = DEFAULT_DATE; filter(); })
            .setPositiveButton(Ui.t("Apply", "Lagao"), (d, w) -> {
                int a = what.getCheckedRadioButtonId(), b2 = when.getCheckedRadioButtonId();
                if (a >= 100 && a < 100 + FILTERS.length) filterKey = FILTERS[a - 100][0];
                if (b2 >= 200 && b2 < 200 + DATES.length) {
                    if (DATES[b2 - 200][0].equals("custom")) { Glass.pickRange(this, from, to, (f, t) -> { from = f; to = t; dateKey = "custom"; filter(); }); return; }
                    dateKey = DATES[b2 - 200][0];
                }
                filter();
            })
            .show();
    }

    private void filter() {
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        int[] tabCount = new int[TABS.length];
        // Ashish Team: every tab number follows the chosen filters (date, who, search). Team Dhruv: all users.
        for (User u : all) for (int i = 0; i < TABS.length; i++) {
            if (!TABS[i][0].equals(u.tradeStatus) || !ofApp(u)) continue;
            if (BuildConfig.V2 && !(inDate(u, dateKey) && matches(u, filterKey) && (q.isEmpty() || u.name.toLowerCase(Locale.ROOT).contains(q) || u.id.contains(q) || u.phone.contains(q)))) continue;
            tabCount[i]++;
        }
        for (int i = 0; i < TABS.length; i++) {
            boolean on = TABS[i][0].equals(tab);
            if (cards) { ChatCard.tab(this, tabViews.get(i), TABS[i][1].replace("🚀 ", ""), tabCount[i], on); continue; }
            tabViews.get(i).setText(TABS[i][1] + "  " + tabCount[i]);
            tabViews.get(i).setTextColor(Skin.c(on ? Ui.SEL_TEXT : Ui.MUTED));
            tabViews.get(i).setBackground(on ? Ui.round(Ui.SEL, Ui.dp(this, 8)) : null);
        }
        for (int i = 0; i < dateChips.size(); i++) {
            boolean on = DATES[i][0].equals(dateKey);
            dateChips.get(i).setTextColor(Skin.c(on ? 0xFFFFFFFF : Ui.TEXT));
            dateChips.get(i).setBackground(Ui.round(on ? Ui.ACCENT : Ui.CARD, Ui.dp(this, 14)));
        }
        List<User> base = new ArrayList<>();
        for (User u : all) if (tab.equals(u.tradeStatus) && inDate(u, dateKey) && ofApp(u)) base.add(u);
        int unread = 0; for (User u : base) if (u.unread > 0) unread++;
        String tabName = tab.isEmpty() ? (BuildConfig.TEAM_ADMIN ? Ui.t("Activate — bonus users (to send funds)", "Activate — bonus users (funds bhejne wale)") : "Trade Qualified") : tab.equals("payment_sent") ? Ui.t("Payment sent", "Payment bheja") : tab.equals("done") ? "Trade Done" : "Trade Not Interested";
        header.setText(tabName);
        currentBase = base;
        for (User u : base) {
            if (!matches(u, filterKey)) continue;
            if (q.isEmpty() || u.name.toLowerCase(Locale.ROOT).contains(q) || u.id.contains(q) || u.phone.contains(q)) shown.add(u);
        }
        // Summary line + Filter button state.
        // "Is mahine" is the default, so only other choices count as an active filter.
        boolean active = !filterKey.equals("all") || !dateKey.equals(DEFAULT_DATE);
        String label = "";
        if (!dateKey.equals(DEFAULT_DATE)) for (String[] d : DATES) if (d[0].equals(dateKey)) label = d[0].equals("custom") ? Glass.span(from, to) : d[1];
        if (!filterKey.equals("all")) for (String[] f : FILTERS) if (f[0].equals(filterKey)) label = label.isEmpty() ? f[1] : label + " · " + f[1];
        int unreadShown = 0; for (User u : shown) if (u.unread > 0) unreadShown++;
        status.setText((asMember != null ? "👁 " + asMember + "  ·  " : "") + (active ? label + "  —  " : "") + shown.size() + " users" + (unreadShown > 0 ? "  ·  " + unreadShown + " unread" : ""));
        if (cards) {
            for (java.util.Map.Entry<String, TextView> e : appChips.entrySet()) { boolean on = e.getKey().equals(appKey); e.getValue().setBackground(ChatCard.tile(this, on ? ChatCard.BLUE : ChatCard.CARD, on ? ChatCard.BLUE : ChatCard.LINE, 16)); e.getValue().setSelected(on); }
            status.setText(shown.size() + " users" + (unreadShown > 0 ? " · " + unreadShown + " unread" : ""));
            what.setText("Filter: " + label); infoRow.setVisibility(active ? View.VISIBLE : View.GONE);
            filterBox.setBackground(ChatCard.tile(this, active ? ChatCard.BLUE : ChatCard.CARD, active ? ChatCard.BLUE : ChatCard.LINE, 14));
        }
        clearBtn.setVisibility(active ? View.VISIBLE : View.GONE);
        int nActive = (filterKey.equals("all") ? 0 : 1) + (dateKey.equals(DEFAULT_DATE) ? 0 : 1);
        filterBtn.setText(nActive > 0 ? "Filter " + nActive : "Filter");
        filterBtn.setTextColor(Skin.c(nActive > 0 ? Ui.SEL_TEXT : Ui.TEXT));
        filterBtn.setBackground(Ui.round(nActive > 0 ? Ui.SEL : Ui.CARD, Ui.dp(this, 10)));
        for (int i = 0; i < chips.size(); i++) {
            String key = FILTERS[i][0];
            int n = 0; for (User u : base) if (matches(u, key)) n++;
            boolean on = key.equals(filterKey);
            chips.get(i).setText(FILTERS[i][1] + "  " + n);
            chips.get(i).setTextColor(Skin.c(on ? 0xFFFFFFFF : Ui.TEXT));
            chips.get(i).setBackground(on ? Ui.round(Ui.OUT, Ui.dp(this, 16)) : Ui.round(Ui.CARD, Ui.dp(this, 16)));
        }
        updateBanner();
        drawn = System.currentTimeMillis(); adapter.notifyDataSetChanged();
        preloadSoon();
    }

    /** Member's own score for the chosen date filter (counted on the Done time), plus today vs target. */
    private void updateBanner() {
        if (banner == null) return;
        if (!BuildConfig.TEAM_ADMIN || Api.isMaster(this)) { banner.setVisibility(View.GONE); return; }
        String me = Api.memberName(this).trim();
        if (me.isEmpty()) { banner.setVisibility(View.GONE); return; }
        long now = System.currentTimeMillis();
        int n = 0, today = 0;
        for (User u : all) {
            if (!"done".equals(u.tradeStatus) || !u.tradeBy.trim().equalsIgnoreCase(me) || u.tradeAt == 0) continue;
            if (Ui.day(u.tradeAt).equals(Ui.day(now))) today++;
            if (inDay(u.tradeAt, dateKey)) n++;
        }
        String when = "";
        for (String[] d : DATES) if (d[0].equals(dateKey)) when = d[0].equals("custom") ? Glass.span(from, to) : d[1];
        String t = BuildConfig.V2 ? "🏆 Your trades done: " + n + " (" + when + ")" : "🏆 Aapne " + n + " trade karwaye (" + when + ")";
        if (target > 0) t += Ui.t("   ·   Today ", "   ·   Aaj ") + today + "/" + target + (today >= target ? " 🎯" : "");
        banner.setText(t);
        banner.setBackground(Ui.round(target > 0 && today >= target ? 0xFF1F6F4A : Ui.G ? Ui.OUT : 0xFF2A3B5C, Ui.dp(this, 10)));
        banner.setVisibility(View.VISIBLE);
    }

    private boolean inDay(long t, String key) {
        if (key.equals("any")) return true;
        long now = System.currentTimeMillis();
        String d = Ui.day(t);
        switch (key) {
            case "today": return d.equals(Ui.day(now));
            case "yday": return d.equals(Ui.day(now - 86400000L));
            case "3d": return d.compareTo(Ui.day(now - 2 * 86400000L)) >= 0;
            case "month": return d.startsWith(Ui.day(now).substring(0, 8));
            case "custom": return !from.isEmpty() && d.compareTo(from) >= 0 && d.compareTo(to) <= 0;
            default: return true;
        }
    }

    private class Adapter extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int i) { return shown.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int pos, View convert, ViewGroup parent) {
            if (cards) { ChatCard c = convert instanceof ChatCard ? (ChatCard) convert : new ChatCard(ListActivity.this); c.show(shown.get(pos), asMember != null || !Api.isMaster(ListActivity.this)); return c; }
            Holder h;
            if (convert == null) { h = new Holder(); convert = h.build(); convert.setTag(h); } else h = (Holder) convert.getTag();
            User u = shown.get(pos);
            ((GradientDrawable) h.avatar.getBackground()).setColor(Skin.c(Ui.avatarColor(u.id)));
            h.avatar.setText(Ui.initials(u.name));
            h.name.setText(u.name);
            h.time.setText(Ui.listTime(u.lastTime));
            h.time.setTextColor(Skin.c(u.unread > 0 ? Ui.GREEN_TEXT : Ui.MUTED));
            if (BuildConfig.V24) {
                // Ashish Team (2 Dec 2026): last message always visible; app trade tags + status on their own line.
                // Only what this user's message / trade is for — no app list, no reply status (2 Dec 2026, admin: keep it simple).
                h.preview.setText(u.locked ? "🔒 Chat closed" : u.preview);
                String st = u.tradeTags;
                String who = (u.tradeBy.isEmpty() ? "" : " · " + u.tradeBy) + (u.tradeAt > 0 ? " · " + Ui.listTime(u.tradeAt) : "");
                if ("not_interested".equals(u.tradeStatus)) st = "🚫 Not interested" + who;
                else if ("done".equals(u.tradeStatus)) st = (st.isEmpty() ? "✅ Trade done" + (u.tradeCampaign.isEmpty() ? "" : " · " + Ui.appName(u.tradeCampaign)) : st) + who;
                else if ("payment_sent".equals(u.tradeStatus)) st = (st.isEmpty() ? Ui.statusLabel(u.tradeStatus, u.tradeCampaign) : st) + who;
                if (Api.isMaster(ListActivity.this) && !u.assignedTo.isEmpty()) st = (st.isEmpty() ? "" : st + " · ") + "👤 " + u.assignedTo;
                h.trade.setText(Ui.colorTags(st));
                h.trade.setVisibility(st.isEmpty() ? View.GONE : View.VISIBLE);
                h.tags.setVisibility(View.GONE);
            } else if (u.locked) h.preview.setText("🔒 " + Ui.statusLabel(u.tradeStatus, u.tradeCampaign) + (u.tradeAt > 0 ? " · " + Ui.listTime(u.tradeAt) : "") + " · chat band");
            else if (u.tradeStatus != null && !u.tradeStatus.isEmpty())
                h.preview.setText(Ui.statusLabel(u.tradeStatus, u.tradeCampaign) + (u.tradeBy.isEmpty() ? "" : " · " + u.tradeBy) + (u.tradeAt > 0 ? " · " + Ui.listTime(u.tradeAt) : ""));
            else h.preview.setText(u.preview);
            String tags = u.apps;
            if (!u.bonus.isEmpty()) tags = (tags.isEmpty() ? "" : tags + " · ") + (BuildConfig.TEAM_ADMIN ? (u.bonus.equals("step2") ? Ui.t("Replied", "Reply aaya") : Ui.t("No reply", "Reply nahi")) : "Bonus " + (u.bonus.equals("step2") ? "2" : "1"));
            if (Api.isMaster(ListActivity.this) && !u.assignedTo.isEmpty()) tags = (tags.isEmpty() ? "" : tags + " · ") + "👤 " + u.assignedTo;
            h.tags.setText(tags);
            h.badge.setVisibility(u.unread > 0 ? View.VISIBLE : View.GONE);
            h.badge.setText(u.unread > 99 ? "99+" : String.valueOf(u.unread));
            return convert;
        }
    }

    private class Holder {
        TextView avatar, name, time, preview, tags, badge, trade;
        View build() {
            int p = Ui.dp(ListActivity.this, 12);
            LinearLayout row = new LinearLayout(ListActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(p, p, p, p);
            if (Ui.G) row.setBackground(Glass.tint(Ui.dp(ListActivity.this, 20)));
            avatar = Ui.text(ListActivity.this, "", 16, 0xFFFFFFFF, true);
            avatar.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable(); circle.setShape(GradientDrawable.OVAL); avatar.setBackground(circle);
            int s = Ui.dp(ListActivity.this, 46);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(s, s); alp.rightMargin = p;
            row.addView(avatar, alp);

            LinearLayout body = new LinearLayout(ListActivity.this);
            body.setOrientation(LinearLayout.VERTICAL);
            LinearLayout line1 = new LinearLayout(ListActivity.this);
            name = Ui.text(ListActivity.this, "", 16, Ui.TEXT, true); name.setSingleLine(true); name.setEllipsize(TextUtils.TruncateAt.END);
            time = Ui.text(ListActivity.this, "", 12, Ui.MUTED, false);
            line1.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            line1.addView(time);
            LinearLayout line2 = new LinearLayout(ListActivity.this);
            line2.setGravity(Gravity.CENTER_VERTICAL);
            preview = Ui.text(ListActivity.this, "", 14, Ui.MUTED, false); preview.setSingleLine(true); preview.setEllipsize(TextUtils.TruncateAt.END);
            badge = Ui.text(ListActivity.this, "", 12, 0xFFFFFFFF, true);
            badge.setGravity(Gravity.CENTER);
            badge.setMinWidth(Ui.dp(ListActivity.this, 22));
            badge.setPadding(Ui.dp(ListActivity.this, 6), Ui.dp(ListActivity.this, 2), Ui.dp(ListActivity.this, 6), Ui.dp(ListActivity.this, 2));
            badge.setBackground(Ui.round(Ui.GREEN, Ui.dp(ListActivity.this, 11)));
            line2.addView(preview, new LinearLayout.LayoutParams(0, -2, 1));
            line2.addView(badge);
            tags = Ui.text(ListActivity.this, "", 12, Ui.ACCENT, false);
            trade = Ui.text(ListActivity.this, "", 12, Ui.G ? 0xFFFFD58A : 0xFFF2B84B, true); if (BuildConfig.IS_AAROHI) trade.setMaxLines(2); else trade.setSingleLine(true); trade.setEllipsize(TextUtils.TruncateAt.END); trade.setVisibility(View.GONE);
            body.addView(line1); body.addView(line2); body.addView(trade); body.addView(tags);
            row.addView(body, new LinearLayout.LayoutParams(0, -2, 1));
            FrameLayout wrap = new FrameLayout(ListActivity.this);
            wrap.addView(row);
            if (Ui.G) wrap.setPadding(Ui.dp(ListActivity.this, 10), Ui.dp(ListActivity.this, 4), Ui.dp(ListActivity.this, 10), Ui.dp(ListActivity.this, 4));
            return wrap;
        }
    }
}

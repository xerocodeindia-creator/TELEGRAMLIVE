package com.aisha.team;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** v2.7 (24 Dec 2026): the people behind one admin number, on a clean dark screen —
 *  search, app chips, one card per person with call / WhatsApp / copy, and "copy all numbers". Tap a card → chat. */
public class AdminListActivity extends Activity {
    private static final int[] APP_COLORS = { 0xFF34C77B, 0xFFA78BFA, 0xFF1E96FF, 0xFFF2B84B, 0xFFFF8FB1, 0xFF5EEAD4 };

    static final class Row { JSONObject o; String name, phone, app, extra; long t; }

    private final List<Row> all = new ArrayList<>();
    private final List<Row> shown = new ArrayList<>();
    private final Map<String, Integer> appColor = new LinkedHashMap<>();
    private String appFilter = "", query = "", range = "today";
    private LinearLayout chips;
    private TextView sub, empty, copyAll;
    private Adapter adapter;

    @Override protected void onResume() { super.onResume(); if (BuildConfig.IS_AAROHI) Ui.use(this); }
    private int dp(float v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(Bundle b) {
        if (BuildConfig.IS_AAROHI) Ui.use(this);
        super.onCreate(b);
        if (!Api.hasSession(this) || !Api.isMaster(this)) { startActivity(new Intent(this, LoginActivity.class)); finish(); return; }
        getWindow().setStatusBarColor(Ui.A_HERO_TOP);
        getWindow().setNavigationBarColor(Ui.A_BG);
        String key = getIntent().getStringExtra("key");
        String title = getIntent().getStringExtra("title");
        range = getIntent().getStringExtra("range");
        if (range == null) range = "today";

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Skin.page(root, Ui.A_BG);
        root.setFocusableInTouchMode(true); // the keyboard opens only when the search box is tapped

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, Ui.G && Skin.look > 0 ? new int[]{ 0, 0 } : new int[]{ Ui.A_HERO_TOP, Ui.A_BG }));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(8), dp(12), dp(16), dp(8));
        ImageView back = icon(R.drawable.ic_a_back, Ui.A_TEXT, 24);
        back.setPadding(dp(10), dp(10), dp(10), dp(10));
        back.setOnClickListener(v -> finish());
        top.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        // v5.0: which list this is must be seen at once: logo of the app + big title, and an Excel of exactly this list.
        String ak = key == null ? "" : key.startsWith("app:") ? Glass.appKey(key.substring(4)) : key.endsWith(":angel") ? "angel" : key.endsWith(":choice") ? "choice" : "";
        if (Ui.G && !ak.isEmpty()) { View bg = Glass.badge(this, ak, title == null ? "" : title, 40); ((LinearLayout.LayoutParams) bg.getLayoutParams()).leftMargin = dp(2); top.addView(bg); }
        LinearLayout tcol = new LinearLayout(this);
        tcol.setOrientation(LinearLayout.VERTICAL);
        tcol.setPadding(dp(4), 0, 0, 0);
        TextView t = Ui.text(this, title == null ? "" : title, Ui.G ? 17 : 22, Ui.A_TEXT, true);
        if (Ui.G) t.setMaxLines(2); else t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        tcol.addView(t);
        sub = Ui.text(this, "Loading…", 13, Ui.A_MUTED, false);
        tcol.addView(sub);
        top.addView(tcol, new LinearLayout.LayoutParams(0, -2, 1));
        String own = getIntent().getStringExtra("query"), days = own != null && !own.isEmpty() ? own : "range=" + range;
        if (Ui.G) {
            LinearLayout x = new LinearLayout(this);
            x.setGravity(Gravity.CENTER_VERTICAL);
            x.setPadding(dp(12), dp(9), dp(14), dp(9));
            x.setBackground(Ui.round(Glass.ACCENT, dp(18)));
            x.addView(Glass.icon(this, "excel", 0xFFFFFFFF, 17));
            TextView xt = Ui.text(this, "Excel", 13, 0xFFFFFFFF, true); xt.setPadding(dp(6), dp(1), 0, 0); xt.setSingleLine(true);
            x.addView(xt);
            x.setContentDescription("Excel of this list");
            x.setOnClickListener(v -> Glass.download(this, days + "&key=" + Api.enc(key == null ? "" : key) + "&title=" + Api.enc(title == null ? "List" : title), title == null ? "List" : title));
            top.addView(x);
        }
        header.addView(top);

        LinearLayout search = new LinearLayout(this);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setPadding(dp(12), 0, dp(12), 0);
        search.setBackground(Ui.tile(this, 0x26FFFFFF, 0x1FFFFFFF, 14));
        search.addView(icon(R.drawable.ic_a_search, Ui.A_MUTED, 18), new LinearLayout.LayoutParams(dp(18), dp(18)));
        EditText et = new EditText(this);
        et.setHint(Ui.t("Search name or number", "Naam ya number search karo"));
        et.setHintTextColor(Skin.c(Ui.A_MUTED));
        et.setTextColor(Skin.c(Ui.A_TEXT));
        et.setTextSize(14);
        et.setSingleLine(true);
        et.setBackground(null);
        et.setPadding(dp(10), dp(11), dp(4), dp(11));
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            public void onTextChanged(CharSequence s, int a, int c, int d) { }
            public void afterTextChanged(Editable s) { query = s.toString().trim().toLowerCase(Locale.ROOT); apply(); }
        });
        search.addView(et, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.setMargins(dp(16), dp(4), dp(16), dp(10));
        header.addView(search, slp);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        chips = new LinearLayout(this);
        chips.setPadding(dp(16), 0, dp(16), dp(10));
        hs.addView(chips);
        header.addView(hs);
        root.addView(header);

        ListView lv = new ListView(this);
        lv.setDivider(null);
        lv.setDividerHeight(0);
        lv.setSelector(new android.graphics.drawable.ColorDrawable(0));
        lv.setClipToPadding(false);
        lv.setPadding(dp(16), dp(2), dp(16), dp(12));
        adapter = new Adapter();
        lv.setAdapter(adapter);
        lv.setOnItemClickListener((p, v, pos, id) -> openChat(shown.get(pos)));
        empty = Ui.text(this, "", 14, Ui.A_MUTED, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(24), dp(40), dp(24), dp(40));
        root.addView(empty, new LinearLayout.LayoutParams(-1, -2));
        root.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1));

        copyAll = Ui.text(this, "", 15, Ui.A_TEXT, true);
        copyAll.setGravity(Gravity.CENTER);
        copyAll.setPadding(dp(16), dp(14), dp(16), dp(14));
        copyAll.setBackground(Ui.G ? Ui.tile(this, Glass.RAISED, Glass.ACCENT, 16) : Ui.vgrad(this, 0xFF3AA6FF, Ui.A_BLUE_DARK, 0, 16));
        copyAll.setOnClickListener(v -> copyNumbers());
        copyAll.setVisibility(View.GONE);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.setMargins(dp(16), dp(6), dp(16), dp(16));
        root.addView(copyAll, clp);
        setContentView(root);

        String q = getIntent().getStringExtra("query");
        String rq = q != null && !q.isEmpty() ? q : "range=" + range;
        Api.get(this, "/api/admin/list?" + rq + "&key=" + Api.enc(key == null ? "" : key), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (BuildConfig.IS_AAROHI) Ui.use(AdminListActivity.this); fill(j); }
            public void fail(Exception e) {
                if (e instanceof Api.Unauthorized) { startActivity(new Intent(AdminListActivity.this, LoginActivity.class)); finish(); return; }
                sub.setText("");
                empty.setText(Ui.t("Could not load: ", "Load nahi hua: ") + e.getMessage());
            }
        });
    }

    private ImageView icon(int res, int color, int sizeDp) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(res);
        iv.setImageTintList(ColorStateList.valueOf(color));
        return iv;
    }

    private void fill(JSONObject j) {
        JSONArray rows = j.optJSONArray("rows");
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject o = rows.optJSONObject(i);
            Row r = new Row();
            r.o = o;
            r.name = o.optString("name").trim();
            if (r.name.isEmpty()) r.name = "—";
            r.phone = o.optString("phone").trim();
            r.t = o.optLong("t");
            // info is "App · Task N" (or similar). The first part is the app; the rest stays as a quiet extra line.
            String info = o.optString("info").trim();
            String[] parts = info.split("\\s*·\\s*");
            r.app = parts.length > 0 ? parts[0].trim() : "";
            StringBuilder ex = new StringBuilder();
            for (int k = 1; k < parts.length; k++) {
                String p = parts[k].trim();
                if (p.isEmpty() || p.matches("(?i)task\\s*\\d")) continue; // the screen title already says which task
                if (ex.length() > 0) ex.append(" · ");
                ex.append(p);
            }
            r.extra = ex.toString();
            if (!r.app.isEmpty() && !appColor.containsKey(r.app)) appColor.put(r.app, APP_COLORS[appColor.size() % APP_COLORS.length]);
            all.add(r);
        }
        JSONObject rg = j.optJSONObject("range");
        String label = rg == null ? "" : rg.optString("label");
        sub.setText(all.size() + (all.size() == 1 ? Ui.t(" person", " log") : Ui.t(" people", " log")) + (label.isEmpty() ? "" : "  ·  " + label));
        buildChips();
        apply();
    }

    private void buildChips() {
        chips.removeAllViews();
        if (appColor.size() < 2) return; // one app only: chips add nothing
        chips.addView(chip("", Ui.t("All", "Sab") + "  " + all.size(), 0));
        for (Map.Entry<String, Integer> e : appColor.entrySet()) {
            int n = 0;
            for (Row r : all) if (r.app.equals(e.getKey())) n++;
            chips.addView(chip(e.getKey(), e.getKey() + "  " + n, e.getValue()));
        }
        paintChips();
    }

    private TextView chip(String app, String label, int color) {
        TextView c = Ui.text(this, label, 13, Ui.A_TEXT, true);
        c.setTag(new Object[]{ app, color });
        c.setPadding(dp(14), dp(8), dp(14), dp(8));
        c.setOnClickListener(v -> { appFilter = app; paintChips(); apply(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(8);
        c.setLayoutParams(lp);
        return c;
    }

    private void paintChips() {
        for (int i = 0; i < chips.getChildCount(); i++) {
            TextView c = (TextView) chips.getChildAt(i);
            Object[] tag = (Object[]) c.getTag();
            boolean on = tag[0].equals(appFilter);
            int color = Ui.G ? 0 : (Integer) tag[1];
            if (on && Ui.G) { c.setBackground(Ui.round(Ui.SEL, dp(18))); c.setTextColor(Skin.c(0xFFFFFFFF)); continue; }
            if (on) { c.setBackground(Ui.round(0xFFFFFFFF, dp(18))); c.setTextColor(Skin.c(0xFF000000)); }
            else { c.setBackground(Ui.tile(this, 0x1FFFFFFF, 0x1FFFFFFF, 18)); c.setTextColor(Skin.c(color == 0 ? Ui.A_TEXT : color)); }
        }
    }

    private void apply() {
        shown.clear();
        String digits = query.replaceAll("\\D", "");
        for (Row r : all) {
            if (!appFilter.isEmpty() && !r.app.equals(appFilter)) continue;
            if (!query.isEmpty()) {
                boolean hit = r.name.toLowerCase(Locale.ROOT).contains(query) || (!digits.isEmpty() && r.phone.replaceAll("\\D", "").contains(digits));
                if (!hit) continue;
            }
            shown.add(r);
        }
        adapter.notifyDataSetChanged();
        int withPhone = 0;
        for (Row r : shown) if (!r.phone.isEmpty()) withPhone++;
        if (all.isEmpty()) empty.setText(Ui.t("Nobody in this list.", "Is list mein koi nahi."));
        else if (shown.isEmpty()) empty.setText(Ui.t("No match.", "Koi nahi mila."));
        else empty.setText("");
        empty.setVisibility(empty.getText().length() == 0 ? View.GONE : View.VISIBLE);
        copyAll.setVisibility(withPhone > 0 ? View.VISIBLE : View.GONE);
        copyAll.setText(Ui.t("Copy all " + withPhone + " numbers", "Saare " + withPhone + " number copy karo"));
    }

    private void copyNumbers() {
        StringBuilder sb = new StringBuilder();
        for (Row r : shown) if (!r.phone.isEmpty()) sb.append(r.phone).append("\n");
        copy(sb.toString().trim(), Ui.t("Numbers copied ✓", "Number copy ho gaye ✓"));
    }

    private void copy(String s, String msg) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("numbers", s));
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private void openChat(Row r) {
        JSONObject o = r.o;
        startActivity(new Intent(this, ChatActivity.class).putExtra("id", o.optString("id")).putExtra("name", o.optString("name")).putExtra("phone", o.optString("phone")).putExtra("apps", "")
            .putExtra("tradeStatus", o.optString("status")).putExtra("tradeBy", o.optString("statusBy")).putExtra("tradeAt", Ui.parse(o.optString("statusAt"))));
    }

    static String pretty(String phone) {
        String d = phone.replaceAll("\\D", "");
        if (d.length() == 12 && d.startsWith("91")) d = d.substring(2);
        return d.length() == 10 ? d.substring(0, 5) + " " + d.substring(5) : phone;
    }

    private String when(long t) {
        if (t <= 0) return "";
        // One day on screen (today / yesterday): the clock time is enough. Longer ranges: the date.
        return range.equals("today") || range.equals("yesterday") ? Ui.time(t) : new java.text.SimpleDateFormat("d MMM", new Locale("en", "IN")).format(new java.util.Date(t));
    }

    private final class Adapter extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int p) { return shown.get(p); }
        public long getItemId(int p) { return p; }

        final class H { TextView av, name, phone, tag, extra, time; ImageView call, wa, cp; }

        public View getView(int pos, View cv, ViewGroup parent) {
            H h;
            if (cv == null) {
                h = new H();
                LinearLayout card = new LinearLayout(AdminListActivity.this);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(dp(12), dp(12), dp(6), dp(12));
                card.setBackground(Ui.tile(AdminListActivity.this, Ui.A_TILE, Ui.A_TILE_LINE, 18));
                h.av = Ui.text(AdminListActivity.this, "", 15, Ui.A_TEXT, true);
                h.av.setGravity(Gravity.CENTER);
                card.addView(h.av, new LinearLayout.LayoutParams(dp(42), dp(42)));
                LinearLayout mid = new LinearLayout(AdminListActivity.this);
                mid.setOrientation(LinearLayout.VERTICAL);
                mid.setPadding(dp(12), 0, dp(6), 0);
                LinearLayout l1 = new LinearLayout(AdminListActivity.this);
                l1.setGravity(Gravity.CENTER_VERTICAL);
                h.name = Ui.text(AdminListActivity.this, "", 15, Ui.A_TEXT, true);
                h.name.setSingleLine(true);
                h.name.setEllipsize(TextUtils.TruncateAt.END);
                l1.addView(h.name, new LinearLayout.LayoutParams(0, -2, 1));
                h.time = Ui.text(AdminListActivity.this, "", 11, Ui.A_MUTED, false);
                h.time.setPadding(dp(6), 0, 0, 0);
                l1.addView(h.time);
                mid.addView(l1);
                LinearLayout l2 = new LinearLayout(AdminListActivity.this);
                l2.setGravity(Gravity.CENTER_VERTICAL);
                l2.setPadding(0, dp(3), 0, 0);
                h.phone = Ui.text(AdminListActivity.this, "", 13, 0xFFC7C7CC, false);
                if (!Ui.G) h.phone.setLetterSpacing(0.04f);
                l2.addView(h.phone);
                h.tag = Ui.text(AdminListActivity.this, "", 11, Ui.A_TEXT, true);
                h.tag.setPadding(dp(Ui.G ? 6 : 8), dp(2), dp(Ui.G ? 6 : 8), dp(2));
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2); tlp.leftMargin = dp(Ui.G ? 6 : 8);
                l2.addView(h.tag, tlp);
                mid.addView(l2);
                h.extra = Ui.text(AdminListActivity.this, "", 12, Ui.A_MUTED, false);
                h.extra.setSingleLine(true);
                h.extra.setEllipsize(TextUtils.TruncateAt.END);
                h.extra.setPadding(0, dp(2), 0, 0);
                mid.addView(h.extra);
                card.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
                h.call = action(R.drawable.ic_a_phone);
                h.wa = action(R.drawable.ic_a_chat);
                h.cp = action(R.drawable.ic_a_copy);
                card.addView(h.call); card.addView(h.wa); card.addView(h.cp);
                LinearLayout wrap = new LinearLayout(AdminListActivity.this);
                wrap.setPadding(0, 0, 0, dp(8));
                wrap.addView(card, new LinearLayout.LayoutParams(-1, -2));
                wrap.setTag(h);
                cv = wrap;
            } else h = (H) cv.getTag();

            Row r = shown.get(pos);
            int color = Ui.G ? Glass.SOFT : appColor.containsKey(r.app) ? appColor.get(r.app) : Ui.A_BLUE;
            h.av.setText(Ui.initials(r.name));
            h.av.setTextColor(Skin.c(color));
            h.av.setBackground(Ui.round((color & 0x00FFFFFF) | 0x2E000000, dp(21)));
            h.name.setText(r.name);
            h.time.setText(when(r.t));
            h.phone.setText(r.phone.isEmpty() ? Ui.t("no number", "number nahi") : pretty(r.phone));
            if (r.app.isEmpty()) h.tag.setVisibility(View.GONE);
            else {
                h.tag.setVisibility(View.VISIBLE);
                h.tag.setSingleLine(true);
                h.tag.setText(Ui.G ? r.app.replace(" One", "").replace(" FinX", "") : r.app);
                h.tag.setTextColor(Skin.c(color));
                h.tag.setBackground(Ui.round((color & 0x00FFFFFF) | 0x2E000000, dp(10)));
            }
            h.extra.setText(r.extra);
            h.extra.setVisibility(r.extra.isEmpty() ? View.GONE : View.VISIBLE);
            boolean has = !r.phone.isEmpty();
            h.call.setVisibility(has ? View.VISIBLE : View.GONE);
            h.wa.setVisibility(has ? View.VISIBLE : View.GONE);
            h.cp.setVisibility(has ? View.VISIBLE : View.GONE);
            String d = r.phone.replaceAll("\\D", "");
            String wa = d.length() == 10 ? "91" + d : d;
            h.call.setOnClickListener(v -> { try { startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + d))); } catch (Exception ignored) { } });
            h.wa.setOnClickListener(v -> { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + wa))); } catch (Exception ignored) { } });
            h.cp.setOnClickListener(v -> copy(d, Ui.t("Number copied ✓", "Number copy ho gaya ✓")));
            cv.setOnClickListener(v -> openChat(r));
            return cv;
        }

        private ImageView action(int res) {
            ImageView iv = icon(res, 0xFFAEAEB2, 20);
            iv.setPadding(dp(9), dp(9), dp(9), dp(9));
            iv.setFocusable(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(38), dp(38));
            iv.setLayoutParams(lp);
            return iv;
        }
    }
}

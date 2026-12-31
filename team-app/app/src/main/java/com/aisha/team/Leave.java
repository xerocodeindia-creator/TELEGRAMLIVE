package com.aisha.team;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Ashish Team v8.7 (1 Jan 2027), admin: after how many minutes away a phone rings (for everybody or one agent), sending an agent on leave with
 *  the time he has to be back, and the cards of who is on leave or offline. */
final class Leave {
    private static int dp(Activity a, float v) { return Ui.dp(a, v); }
    static final int[] MINS = { 5, 10, 15, 30, 45, 60 };

    private interface Pick { void on(int i); }
    /** Buttons of which one is chosen, three in a line. */
    private static final class Chips extends LinearLayout {
        final List<TextView> all = new ArrayList<>(); int on = -1; Pick go;
        Chips(Activity a, String[] names, int first, String where) {
            super(a); setOrientation(VERTICAL); LinearLayout r = null;
            for (int i = 0; i < names.length; i++) {
                if (i % 3 == 0) { r = new LinearLayout(a); LayoutParams l = new LayoutParams(-1, -2); l.topMargin = dp(a, 7); addView(r, l); }
                TextView t = Ui.text(a, names[i], 14, Glass.INK, true); t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setPadding(dp(a, 6), dp(a, 11), dp(a, 6), dp(a, 10)); t.setContentDescription(where + names[i]);
                final int k = i; t.setOnClickListener(v -> { set(a, k); if (go != null) go.on(k); });
                LayoutParams l = new LayoutParams(0, -2, 1); if (i % 3 > 0) l.leftMargin = dp(a, 7); r.addView(t, l); all.add(t);
            }
            for (int i = names.length; i % 3 != 0; i++) { LayoutParams l = new LayoutParams(0, 1, 1); l.leftMargin = dp(a, 7); r.addView(new View(a), l); }
            set(a, first);
        }
        void set(Activity a, int k) { on = k; for (int i = 0; i < all.size(); i++) all.get(i).setBackground(Ui.tile(a, i == k ? 0xFF2459E8 : 0xFF13203F, i == k ? 0xFF6D9BFF : 0xFF27407A, 13)); }
    }
    private static TextView label(Activity a, String s) { TextView t = Ui.text(a, s, 13, Glass.INK2, false); t.setPadding(0, dp(a, 14), 0, 0); return t; }
    private static LinearLayout box(Activity a, String title, String sub) {
        LinearLayout b = new LinearLayout(a); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(dp(a, 20), dp(a, 18), dp(a, 20), dp(a, 16));
        b.addView(Ui.text(a, title, 19, Glass.INK, true)); b.addView(Ui.text(a, sub, 13, Glass.INK2, false)); return b;
    }
    private static EditText field(Activity a, String hint, boolean number) {
        EditText e = new EditText(a); if (number) e.setInputType(InputType.TYPE_CLASS_NUMBER); e.setHint(hint); e.setHintTextColor(Skin.c(Glass.INK2)); e.setTextColor(Skin.c(Glass.INK)); e.setContentDescription(hint); return e;
    }
    private static TextView button(Activity a, String s, boolean main) {
        TextView t = Ui.text(a, s, 15, 0xFFFFFFFF, true); t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setPadding(dp(a, 8), dp(a, 13), dp(a, 8), dp(a, 12));
        t.setBackground(main ? Ui.round(0xFF2459E8, dp(a, 14)) : Ui.tile(a, 0xFF13203F, 0xFF27407A, 14)); t.setContentDescription(s); return t;
    }
    private static void row(Activity a, LinearLayout to, int top, View... v) {
        LinearLayout r = new LinearLayout(a); for (int i = 0; i < v.length; i++) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1); if (i > 0) l.leftMargin = dp(a, 8); r.addView(v[i], l); }
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = dp(a, top); to.addView(r, l);
    }
    private static AlertDialog open(Activity a, LinearLayout b) { ScrollView s = new ScrollView(a); s.addView(b); AlertDialog d = new AlertDialog.Builder(a).setView(s).create(); d.show(); return d; }
    private static int value(EditText e) { try { return Integer.parseInt(e.getText().toString().trim()); } catch (Exception x) { return -1; } }
    static String mins(int m) { return m == 0 ? "No alarm" : m == 60 ? "1 hour" : m < 60 ? m + " min" : MoreActivity.span(m); }

    // ---------- the minutes of the alarm ----------

    /** who = "" everybody. `agents` and `late` as /api/admin/duty sends them. */
    static void minutes(Activity a, JSONArray agents, int late, String who, Mine.Then then) {
        final List<String> names = new ArrayList<>(); names.add("Everyone"); final List<Integer> now = new ArrayList<>(); now.add(late); int first = 0;
        for (int i = 0; agents != null && i < agents.length(); i++) { JSONObject o = agents.optJSONObject(i); names.add(o.optString("name")); now.add(o.optInt("late", late)); if (o.optString("name").equals(who)) first = i + 1; }
        LinearLayout b = box(a, "Offline alarm", "The phone rings after how many minutes?");
        b.addView(label(a, "For whom?")); Chips w = new Chips(a, names.toArray(new String[0]), first, "For "); b.addView(w);
        String[] m = new String[MINS.length]; for (int i = 0; i < m.length; i++) m[i] = mins(MINS[i]);
        b.addView(label(a, "Ring after")); Chips c = new Chips(a, m, -1, "Ring after "); b.addView(c);
        b.addView(label(a, "Or your own minutes")); LinearLayout r = new LinearLayout(a); r.setGravity(Gravity.CENTER_VERTICAL);
        TextView less = button(a, "−", false), more = button(a, "+", false); less.setContentDescription("Less"); more.setContentDescription("More"); EditText e = field(a, "Minutes", true); e.setGravity(Gravity.CENTER); e.setTextSize(20);
        r.addView(less, new LinearLayout.LayoutParams(dp(a, 56), -2)); r.addView(e, new LinearLayout.LayoutParams(0, -2, 1)); r.addView(more, new LinearLayout.LayoutParams(dp(a, 56), -2)); b.addView(r);
        LinearLayout nr = new LinearLayout(a); nr.setGravity(Gravity.CENTER_VERTICAL); nr.setPadding(0, dp(a, 10), 0, 0); TextView nt = Ui.text(a, "", 15, Glass.INK, true); nr.addView(nt, new LinearLayout.LayoutParams(0, -2, 1)); Switch no = new Switch(a); no.setContentDescription("No alarm"); nr.addView(no); b.addView(nr);
        final boolean[] own = { false };
        Runnable mark = () -> { int v = value(e), k = -1; for (int i = 0; i < MINS.length; i++) if (MINS[i] == v) k = i; c.set(a, k); };
        TextView same = button(a, "Same as everyone", false), save = button(a, "Save", true);
        Runnable show = () -> { int v = now.get(w.on); own[0] = true; no.setChecked(v == 0); e.setText(String.valueOf(v == 0 ? late : v)); own[0] = false; mark.run(); nr.setVisibility(w.on == 0 ? View.GONE : View.VISIBLE); same.setVisibility(w.on == 0 ? View.GONE : View.VISIBLE); nt.setText("No alarm for " + names.get(w.on)); };
        w.go = i -> show.run(); c.go = i -> { e.setText(String.valueOf(MINS[i])); no.setChecked(false); };
        less.setOnClickListener(v -> { e.setText(String.valueOf(Math.max(1, value(e) - 1))); mark.run(); }); more.setOnClickListener(v -> { e.setText(String.valueOf(Math.min(480, Math.max(0, value(e)) + 1))); mark.run(); });
        show.run(); row(a, b, 16, same, save);
        AlertDialog d = open(a, b);
        same.setOnClickListener(v -> { d.dismiss(); Mine.post(a, "/api/admin/duty", Mine.body("who", names.get(w.on), "late", JSONObject.NULL), then); });
        save.setOnClickListener(v -> {
            int n = w.on > 0 && no.isChecked() ? 0 : value(e); if (n < 0 || (n == 0 && !no.isChecked()) || n > 480) { e.setError("1 to 480 minutes"); return; }
            d.dismiss(); Mine.post(a, "/api/admin/duty", Mine.body("who", w.on == 0 ? "" : names.get(w.on), "late", n), then);
        });
    }

    // ---------- leave ----------

    static void give(Activity a, String name, String note, Mine.Then then) {
        LinearLayout b = box(a, name, "Give leave: no alarm and no fine until he has to be back"); final int[] m = { 15, 30, 60, 120 }; final String[] at = { "" };
        b.addView(label(a, "For how long?")); Chips c = new Chips(a, new String[]{ "15 min", "30 min", "1 hour", "2 hours", "Whole day" }, 1, "Leave "); b.addView(c);
        TextView own = Ui.text(a, "Own minutes", 12, Glass.INK2, false), back = Ui.text(a, "Or back at", 12, Glass.INK2, false); LinearLayout l = new LinearLayout(a), r = new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); r.setOrientation(LinearLayout.VERTICAL);
        EditText e = field(a, "Minutes", true); e.setText("30"); TextView t = Ui.text(a, "Choose time", 16, Glass.SOFT, true); t.setPadding(0, dp(a, 11), 0, dp(a, 8)); t.setContentDescription("Back at"); l.addView(own); l.addView(e); r.addView(back); r.addView(t); row(a, b, 14, l, r);
        final boolean[] quiet = { false };
        c.go = i -> { at[0] = ""; t.setText("Choose time"); quiet[0] = true; e.setText(i < m.length ? String.valueOf(m[i]) : ""); quiet[0] = false; };
        e.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence s, int x, int y, int z) { } public void onTextChanged(CharSequence s, int x, int y, int z) { } public void afterTextChanged(android.text.Editable s) { if (quiet[0]) return; int v = value(e), k = -1; for (int i = 0; i < m.length; i++) if (m[i] == v) k = i; c.set(a, k); at[0] = ""; t.setText("Choose time"); } });
        t.setOnClickListener(v -> { java.util.Calendar k = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")); k.add(java.util.Calendar.MINUTE, 30);
            new TimePickerDialog(a, (q, h, mi) -> { at[0] = String.format(java.util.Locale.US, "%02d:%02d", h, mi); quiet[0] = true; e.setText(""); quiet[0] = false; c.set(a, -1); t.setText((h % 12 == 0 ? 12 : h % 12) + String.format(java.util.Locale.US, ":%02d ", mi) + (h < 12 ? "AM" : "PM")); }, k.get(java.util.Calendar.HOUR_OF_DAY), k.get(java.util.Calendar.MINUTE), false).show(); });
        b.addView(label(a, "Note (he sees it)")); EditText n = field(a, "Lunch, bank …", false); n.setText(note); n.setContentDescription("Leave note"); b.addView(n);
        TextView tip = Ui.text(a, "His unanswered users in Activate go to an agent who is online. Payment chats stay with him.", 12, Glass.INK2, false); tip.setPadding(0, dp(a, 10), 0, 0); b.addView(tip);
        TextView no = button(a, "Cancel", false), yes = button(a, "Give leave", true); row(a, b, 14, no, yes); AlertDialog d = open(a, b); no.setOnClickListener(v -> d.dismiss());
        yes.setOnClickListener(v -> {
            JSONObject o = Mine.body("leave", name, "note", n.getText().toString().trim()); int x = value(e);
            try { if (!at[0].isEmpty()) o.put("until", at[0]); else if (c.on == 4) o.put("day", true); else if (x < 1 || x > 1440) { e.setError("Minutes"); return; } else o.put("mins", x); } catch (Exception ignored) { }
            d.dismiss(); Mine.post(a, "/api/admin/breaks", o, then);
        });
    }
    static String till(long until) { return Ui.at("HH:mm", until).compareTo("23:58") >= 0 ? "On leave the whole day" : "On leave till " + Ui.time(until); }
    /** The three buttons under an agent who is on leave. */
    static void buttons(Activity a, LinearLayout to, String name, String note, Mine.Then then) {
        TextView p = button(a, "+10 min", false), c = button(a, "Change", false), k = button(a, "Back now", true); p.setContentDescription("10 minutes more " + name); c.setContentDescription("Change leave " + name); k.setContentDescription("Back now " + name);
        p.setOnClickListener(v -> Mine.post(a, "/api/admin/breaks", Mine.body("leave", name, "mins", 10, "more", true), then)); c.setOnClickListener(v -> give(a, name, note, then)); k.setOnClickListener(v -> Mine.post(a, "/api/admin/breaks", Mine.body("back", name), then));
        row(a, to, 11, p, c, k);
    }

    // ---------- the cards on top of the admin's home ----------

    static LinearLayout card(Activity a, String name, String line, String what, int soft, int fill, int border, View... below) {
        LinearLayout c = new LinearLayout(a); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(a, 13), dp(a, 11), dp(a, 13), dp(a, 11)); c.setBackground(Ui.tile(a, fill, border, 17));
        LinearLayout r = new LinearLayout(a); r.setGravity(Gravity.CENTER_VERTICAL); r.addView(Fx.avatar(a, name, name, 38)); LinearLayout t = new LinearLayout(a); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(dp(a, 11), 0, 0, 0);
        t.addView(Ui.text(a, line, 15, 0xFFFFFFFF, true)); t.addView(Ui.text(a, what, 12.5f, soft, false)); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); c.addView(r);
        if (below.length > 0) row(a, c, 10, below);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = dp(a, 8); c.setLayoutParams(l); return c;
    }
    static LinearLayout asked(Activity a, JSONObject o, Mine.Then then) {
        String id = o.optString("id"), name = o.optString("name"); TextView no = button(a, "Reject", false), yes = button(a, "Accept", true); no.setContentDescription("Reject " + name); yes.setContentDescription("Accept " + name); no.setBackground(Ui.round(0xFF962C49, dp(a, 14))); yes.setBackground(Ui.round(0xFF2E9465, dp(a, 14)));
        no.setOnClickListener(v -> Mine.post(a, "/api/admin/breaks", Mine.body("break", id, "accept", false), then)); yes.setOnClickListener(v -> Mine.post(a, "/api/admin/breaks", Mine.body("break", id, "accept", true), then));
        return card(a, name, name + " wants " + MoreActivity.span(o.optInt("mins")) + " off", "Asked at " + Ui.time(o.optLong("asked")), 0xFFE6D2A4, 0xFF3A2C10, 0xFFB7791F, no, yes);
    }
    static LinearLayout off(Activity a, JSONObject o) { return card(a, o.optString("name"), o.optString("name") + " is offline", "Since " + Ui.time(o.optLong("since")) + ", without permission", 0xFFFFC2D3, 0xFF3A1626, 0xFF7C2C48); }
    static LinearLayout on(Activity a, JSONObject o, Mine.Then then) {
        String name = o.optString("name"), note = o.optString("note"); LinearLayout c = card(a, name, name, till(o.optLong("until")) + (note.isEmpty() ? "" : "  ·  " + note), 0xFFFFD58A, 0xFF101A33, 0xFF27407A); buttons(a, c, name, note, then); return c;
    }
}

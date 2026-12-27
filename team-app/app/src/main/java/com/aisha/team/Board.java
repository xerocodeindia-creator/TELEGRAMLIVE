package com.aisha.team;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** The numbers of the leaderboard (27 Dec 2026), nothing about how it looks. Totals, order, ranks and percent are always worked out here. */
final class Board {
    static final String[] APPS = { "angel", "choice", "5paisa" };
    static final String[] TITLES = { "Angel", "Choice", "5paisa" };

    static final class Row {
        String name = "", shown = ""; final int[] n = new int[APPS.length]; int rank, was; // was = rank in the time before, 0 = not known
        int total() { int t = 0; for (int x : n) t += x; return t; }
    }

    final List<Row> rows = new ArrayList<>(); // most trades first
    int goal;

    static Board of(JSONObject j) {
        Board b = new Board();
        b.goal = j == null ? 0 : j.optInt("goal");
        JSONArray l = j == null ? null : j.optJSONArray("members");
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONObject o = l.optJSONObject(i); if (o == null) continue;
            Row r = new Row(); r.name = o.optString("name").trim(); r.was = o.optInt("was");
            for (int a = 0; a < APPS.length; a++) r.n[a] = Math.max(0, o.optInt(APPS[a]));
            b.rows.add(r);
        }
        java.util.Collections.sort(b.rows, (x, y) -> x.total() != y.total() ? y.total() - x.total() : x.name.compareToIgnoreCase(y.name));
        for (int i = 0; i < b.rows.size(); i++) {
            Row r = b.rows.get(i); r.rank = r.total() > 0 ? i + 1 : 0; // nobody gets a rank for 0
            String f = first(r.name); int same = 0;
            for (Row x : b.rows) if (first(x.name).equalsIgnoreCase(f)) same++;
            r.shown = same > 1 ? r.name : f;
        }
        return b;
    }
    private static String first(String n) { int i = n.indexOf(' '); return i > 0 ? n.substring(0, i) : n; }

    int app(int a) { int t = 0; for (Row r : rows) t += r.n[a]; return t; }
    int total() { int t = 0; for (int a = 0; a < APPS.length; a++) t += app(a); return t; }
    int percent() { return goal > 0 ? Math.round(total() * 100f / goal) : 0; }
    /** The person on a podium place (1–3), or null. */
    Row place(int p) { return p <= rows.size() && rows.get(p - 1).rank > 0 ? rows.get(p - 1) : null; }
    /** How many more he needs to pass the person above him. */
    int need(Row r) { int i = rows.indexOf(r); return i <= 0 ? 0 : rows.get(i - 1).total() - r.total() + 1; }
    int above(Row r) { return rows.indexOf(r); }
}

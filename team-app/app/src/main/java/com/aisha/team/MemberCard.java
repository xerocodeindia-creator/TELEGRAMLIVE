package com.aisha.team;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One member on the admin home. Before v8.0 it was small at first and opened to a target meter, a graph and more numbers. */
final class MemberCard {
    interface List3 { void open(String key, String title, int n); }
    interface Act { void go(String what); }

    static final int FUNDS = 0xFF9CC3FF, DONE = 0xFF5BE3A8, NOT = 0xFFFF9DBB, ZERO = 0xFF5E6C8A;

    static int color(String app) {
        switch (app) {
            case "angel": return 0xFFFF8A3D; case "choice": return 0xFFF2DB2A; case "5paisa": return 0xFF4F8DFF; case "upstox": return 0xFFA06BFF;
            case "zerodha": return 0xFFFF6464; case "stocko": return 0xFF35C7B5; case "hdfc": return 0xFF7C8CFF; default: return 0xFF9AA6C6;
        }
    }
    private static String title(String app) { return app.equals("other") ? "Other" : Ui.appName(app); }
    private static String num(int n) { return String.format(Locale.US, "%,d", n); }

    /** The campaigns of a member. A dashboard from before v7.3 has no "apps": then Angel, Choice and Other as before. */
    static List<JSONObject> apps(JSONObject m) {
        List<JSONObject> l = new ArrayList<>();
        JSONArray a = m.optJSONArray("apps");
        try {
            if (a != null) { for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); l.add(new JSONObject(o.toString()).put("list", "=" + o.optString("key"))); } return l; }
            JSONObject by = m.optJSONObject("byApp");
            for (String k : new String[]{ "angel", "choice", "hdfc", "other" }) {
                JSONObject o = by == null ? null : by.optJSONObject(k);
                if (o == null) o = new JSONObject();
                if (k.equals("angel") || k.equals("choice") || o.optInt("payment") + o.optInt("done") + o.optInt("notInt") > 0) l.add(new JSONObject(o.toString()).put("key", k).put("list", k));
            }
        } catch (Exception ignored) { }
        return l;
    }

    static final int WARN = 0xFFFFB47A, BAD = 0xFFFF8FA3, GOLD = 0xFFFFD98A;

    /** v8.0 (29 Dec 2026), the card he chose: name and trades, Angel / Choice / 5paisa, and four buttons. Always the same size, nothing to open.
     *  @param rank 1 = most trades, 0 = none yet · @param now what changes by the minute, null = not known */
    static View make(Context c, JSONObject m, int rank, JSONObject now, List3 list, Act act) {
        final String name = m.optString("name");
        int all = 0; for (JSONObject o : apps(m)) all += o.optInt("done");
        final int total = all;
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 13), dp(c, 12), dp(c, 13), dp(c, 13));
        card.setBackground(new Back(c, 0));

        // photo, name, total
        LinearLayout top = new LinearLayout(c); top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout face = new FrameLayout(c);
        FrameLayout.LayoutParams al = new FrameLayout.LayoutParams(dp(c, 42), dp(c, 42)); al.leftMargin = dp(c, 1); al.topMargin = dp(c, 1);
        face.addView(Fx.avatar(c, name, name, 42), al);
        if (now != null) {
            View d = new View(c); boolean on = now.optBoolean("online");
            GradientDrawable g = Ui.round(on ? 0xFF3DDC84 : 0xFFFF6B7F, dp(c, 7)); g.setStroke(dp(c, 2), 0xFF121B38); d.setBackground(g);
            d.setContentDescription(name + (on ? " is online" : " is offline"));
            face.addView(d, new FrameLayout.LayoutParams(dp(c, 13), dp(c, 13), Gravity.START | Gravity.TOP));
        }
        if (rank > 0) {
            TextView t = Ui.text(c, String.valueOf(rank), 10.5f, rank > 3 ? 0xFFDCE7FF : 0xFF1D1504, true);
            t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false);
            GradientDrawable g = Ui.round(rank == 1 ? 0xFFF3C64F : rank == 2 ? 0xFFCDD3DC : rank == 3 ? 0xFFD08B56 : 0xFF2A3D6B, dp(c, 10)); g.setStroke(dp(c, 2), 0xFF121B38); t.setBackground(g);
            t.setContentDescription(name + " rank " + rank);
            face.addView(t, new FrameLayout.LayoutParams(dp(c, 20), dp(c, 20), Gravity.END | Gravity.BOTTOM));
        }
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(dp(c, 47), dp(c, 45)); fl.rightMargin = dp(c, 9);
        top.addView(face, fl);
        TextView nm = one(Ui.text(c, name, 17, Glass.INK, true)); nm.setPadding(0, dp(c, 8), dp(c, 8), dp(c, 8));
        nm.setContentDescription("More for " + name); nm.setOnClickListener(v -> act.go("menu"));
        top.addView(nm, new LinearLayout.LayoutParams(0, -2, 1));
        TextView tl = one(Ui.text(c, "Total", 13, Glass.INK2, false)); tl.setPadding(0, 0, dp(c, 7), 0); top.addView(tl);
        TextView tn = one(Ui.text(c, num(total), 23, DONE, true)); tn.setIncludeFontPadding(false); tn.setPadding(0, dp(c, 7), dp(c, 2), dp(c, 7));
        tn.setOnClickListener(v -> list.open("member:" + name + ":done", name + ": trades done", total)); top.addView(tn);
        card.addView(top);

        // trades of each app
        LinearLayout r = new LinearLayout(c); r.setBackground(Ui.tile(c, 0xCC080D1E, 0xFF26365F, 14));
        for (String k : new String[]{ "angel", "choice", "5paisa" }) {
            int n = 0; String key = k; for (JSONObject o : apps(m)) if (o.optString("key").equals(k)) { n = o.optInt("done"); key = o.optString("list"); }
            final int v = n; final String at = "member:" + name + ":done:" + key;
            LinearLayout x = new LinearLayout(c); x.setGravity(Gravity.CENTER);
            x.addView(Glass.badge(c, k, title(k), 21));
            x.addView(one(Ui.text(c, num(n), 17, n == 0 ? ZERO : 0xFFFFFFFF, true)));
            x.setContentDescription(name + ": " + v + " " + title(k) + " trades");
            x.setOnClickListener(q -> list.open(at, name + ": " + title(k) + " trades done", v));
            if (r.getChildCount() > 0) { View l = new View(c); l.setBackgroundColor(0x1CFFFFFF); r.addView(l, new LinearLayout.LayoutParams(Math.max(1, dp(c, 1)), -1)); }
            r.addView(x, new LinearLayout.LayoutParams(0, -1, 1));
        }
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, dp(c, 42)); rl.topMargin = dp(c, 10); card.addView(r, rl);

        // buttons, Chats is the big one
        LinearLayout b = new LinearLayout(c); b.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout chat = new LinearLayout(c); chat.setGravity(Gravity.CENTER); chat.setBackground(Ui.vgrad(c, 0xFF4A85FF, 0xFF2459E8, 0, 15));
        chat.addView(Glass.icon(c, "chat", 0xFFFFFFFF, 19)); TextView ct = one(Ui.text(c, "Chats", 15, 0xFFFFFFFF, true)); ct.setPadding(dp(c, 7), 0, 0, 0); chat.addView(ct);
        int wait = now == null ? 0 : now.optInt("waiting");
        if (wait > 0) { // users who wrote and have no answer yet
            TextView w = one(Ui.text(c, num(wait), 11, 0xFFFFFFFF, true)); w.setGravity(Gravity.CENTER); w.setIncludeFontPadding(false); w.setPadding(dp(c, 6), 0, dp(c, 6), 0); w.setMinWidth(dp(c, 20));
            w.setBackground(Ui.round(0xFFF0304F, dp(c, 10))); w.setContentDescription(wait + " users wait for " + name);
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, dp(c, 20)); wl.leftMargin = dp(c, 7); chat.addView(w, wl);
        }
        chat.setContentDescription("Chats of " + name); chat.setOnClickListener(v -> act.go("Chats"));
        b.addView(chat, new LinearLayout.LayoutParams(0, dp(c, 50), 1.55f));
        for (String[] k : new String[][]{ { "Transfer", "Transfer from " }, { "Excel", "Excel for " }, { "Message", "Message to " } }) {
            TextView t = one(Ui.text(c, k[0], 12.5f, 0xFFD6E4FF, true)); t.setGravity(Gravity.CENTER); t.setBackground(Ui.tile(c, 0xFF17244A, 0xFF31457F, 15));
            t.setContentDescription(k[1] + name); t.setOnClickListener(v -> act.go(k[0]));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, dp(c, 50), k[0].equals("Excel") ? 0.8f : 1.05f); l.leftMargin = dp(c, 7); b.addView(t, l);
        }
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2); bl.topMargin = dp(c, 10); card.addView(b, bl);
        return card;
    }

    private static int dp(Context c, float v) { return Ui.dp(c, v); }
    private static TextView one(TextView t) { t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END); return t; }

    // ---------- drawings ----------

    private abstract static class Pic extends Drawable {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF r = new RectF();
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Dark card, a soft light in the upper corner and a thin bright edge. look: 0 = blue, 1 = gold (target done), 2 = hot, 3 = the big card of the home page. */
    static final class Back extends Pic {
        private static final int[][] L = { // fill, fill below, light, edge ×4
            { 0xFF141D3A, 0xFF090D1B, 0x99223A80, 0xFFA9C4FF, 0xFF4A67B8, 0xFF1F2C52, 0xFF3A549C }, { 0xFF231A0B, 0xFF0C0905, 0x997A581A, 0xFFFFF3CC, 0xFFD9A441, 0xFF7A5518, 0xFFFFE29A },
            { 0xFF141D3A, 0xFF090D1B, 0x99402A6E, 0xFFFFD0A8, 0xFFFF7A3D, 0xFF5A2A22, 0xFFFF9A3D }, { 0xFF0C1538, 0xFF080D20, 0xFF1C3A9A, 0xFF8FB6FF, 0xFF3F5FB4, 0xFF1B2C5C, 0xFF5B7FD6 } };
        final float round, w; final int[] l; Shader fill, glow, edge;
        Back(Context c, int look) { round = dp(c, look == 3 ? 25 : 21); w = Math.max(1, dp(c, 1.3f)); l = L[look]; }
        @Override protected void onBoundsChange(android.graphics.Rect b) {
            if (b.width() <= 0 || b.height() <= 0) return;
            fill = new LinearGradient(b.left, b.top, b.left + b.width() * 0.3f, b.bottom, l[0], l[1], Shader.TileMode.CLAMP);
            glow = new RadialGradient(b.left + b.width() * 0.08f, b.top, b.width() * 0.8f, l[2], l[2] & 0xFFFFFF, Shader.TileMode.CLAMP);
            edge = new LinearGradient(b.left, b.top, b.right, b.bottom, new int[]{ l[3], l[4], l[5], l[6] }, new float[]{ 0, 0.2f, 0.55f, 1 }, Shader.TileMode.CLAMP);
        }
        @Override public void draw(Canvas c) {
            r.set(getBounds()); r.inset(w / 2, w / 2);
            p.setStyle(Paint.Style.FILL); p.setShader(fill); c.drawRoundRect(r, round, round, p);
            p.setShader(glow); c.drawRoundRect(r, round, round, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); p.setShader(edge); c.drawRoundRect(r, round, round, p);
        }
    }
}

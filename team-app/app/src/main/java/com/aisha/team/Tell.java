package com.aisha.team;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

/** ASHISH TEAM v8.0 (29 Dec 2026), admin only: a message to one agent. Online = praise, offline = "come online": four ready ones or his own words.
 *  The agent gets it as a notification. */
final class Tell {
    static final String[] PRAISE = { "Shabash bhai, great work! Ashish here.", "Good work, aise hi lage raho. Ashish here.", "Aaj bahut badhiya trade karwaye, proud of you!", "Thoda aur push karo, target paas hai!" };
    static final String[] NOTIFY = { "Bhai online aa jao, clients wait kar rahe hain.", "Main Ashish bol raha hoon, trade karwa do bhai.", "Mujhe dikh raha hai tum offline baithe ho.", "Kaam ruk gaya hai, 5 minute mein online aao." };

    static void open(Activity a, String name, boolean online) {
        Dialog d = new Dialog(a); d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout b = new LinearLayout(a); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(dp(a, 16), dp(a, 18), dp(a, 16), dp(a, 22));
        GradientDrawable g = new GradientDrawable(); g.setColor(Skin.c(0xFF121B38)); float q = dp(a, 26); g.setCornerRadii(new float[]{ q, q, q, q, 0, 0, 0, 0 }); g.setStroke(dp(a, 1), Skin.c(0xFF31457F)); b.setBackground(g);
        LinearLayout h = new LinearLayout(a); h.setGravity(Gravity.CENTER_VERTICAL); h.setPadding(dp(a, 2), 0, 0, dp(a, 6));
        TextView t = Ui.text(a, (online ? "Praise " : "Notify ") + name, 18, Glass.INK, true); t.setSingleLine(true); h.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView x = Ui.text(a, "Close", 14, 0xFFA9C4FF, true); x.setPadding(dp(a, 14), dp(a, 11), dp(a, 6), dp(a, 11)); x.setOnClickListener(v -> d.dismiss()); h.addView(x);
        b.addView(h);
        for (String s : online ? PRAISE : NOTIFY) {
            LinearLayout r = new LinearLayout(a); r.setGravity(Gravity.CENTER_VERTICAL); r.setMinimumHeight(dp(a, 54)); r.setPadding(dp(a, 14), dp(a, 9), dp(a, 14), dp(a, 9)); r.setBackground(Ui.tile(a, 0xFF17244A, 0xFF31457F, 16));
            r.addView(Ui.text(a, s, 14, Glass.INK, false), new LinearLayout.LayoutParams(0, -2, 1));
            TextView go = Ui.text(a, "Send", 14, Glass.SOFT, true); go.setPadding(dp(a, 12), 0, 0, 0); r.addView(go);
            r.setContentDescription("Send: " + s); r.setOnClickListener(v -> send(a, d, name, online, s));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.bottomMargin = dp(a, 8); b.addView(r, l);
        }
        TextView own = Ui.text(a, "Your own message", 13, 0xFFB5C1DB, false); own.setPadding(dp(a, 2), dp(a, 6), 0, dp(a, 7)); b.addView(own);
        LinearLayout r = new LinearLayout(a); r.setGravity(Gravity.CENTER_VERTICAL);
        EditText e = new EditText(a); e.setHint("Write here"); e.setHintTextColor(Skin.c(Glass.INK2)); e.setTextColor(Skin.c(Glass.INK)); e.setTextSize(15); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE); e.setMaxLines(4);
        e.setFilters(new InputFilter[]{ new InputFilter.LengthFilter(200) }); e.setMinHeight(dp(a, 50)); e.setPadding(dp(a, 14), dp(a, 10), dp(a, 14), dp(a, 10)); e.setBackground(Ui.tile(a, 0xFF0C1329, 0xFF4A62A8, 16)); e.setContentDescription("Your own message");
        r.addView(e, new LinearLayout.LayoutParams(0, -2, 1));
        TextView go = Ui.text(a, "Send", 15, 0xFFFFFFFF, true); go.setGravity(Gravity.CENTER); go.setBackground(Ui.round(Glass.ACCENT, dp(a, 16))); go.setContentDescription("Send my message");
        go.setOnClickListener(v -> { String s = e.getText().toString().trim(); if (s.isEmpty()) Toast.makeText(a, "Write a message first", Toast.LENGTH_SHORT).show(); else send(a, d, name, online, s); });
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(a, 82), dp(a, 50)); gl.leftMargin = dp(a, 8); r.addView(go, gl);
        b.addView(r);
        ScrollView sv = new ScrollView(a); sv.addView(b); d.setContentView(sv);
        Window w = d.getWindow(); w.setBackgroundDrawable(new ColorDrawable(0)); w.setGravity(Gravity.BOTTOM); w.setLayout(-1, -2); w.setDimAmount(.6f); w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        d.show();
    }
    private static void send(Activity a, Dialog d, String name, boolean online, String text) {
        if (!d.isShowing()) return; // one tap, one message
        d.dismiss();
        JSONObject o = new JSONObject(); try { o.put("name", name).put("kind", online ? "praise" : "notify").put("text", text); } catch (Exception ignored) { }
        Api.post(a, "/api/admin/praise", o, new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { if (!a.isFinishing()) Toast.makeText(a, "Message sent to " + name + " ✓", Toast.LENGTH_SHORT).show(); }
            public void fail(Exception e) { if (!a.isFinishing()) Toast.makeText(a, "Not sent: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
        });
    }
    private static int dp(Activity a, float v) { return Ui.dp(a, v); }
}

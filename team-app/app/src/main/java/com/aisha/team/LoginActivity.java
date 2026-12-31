package com.aisha.team;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public class LoginActivity extends Activity {
    private String side = "";
    @Override protected void onCreate(Bundle b) {
        Ui.use(this);
        super.onCreate(b);
        if (b != null) side = b.getString("side", "");
        if (BuildConfig.IS_AAROHI && side.isEmpty()) choose(); else form();
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putString("side", side); }
    @Override public void onBackPressed() { if (BuildConfig.IS_AAROHI && !side.isEmpty()) { side = ""; choose(); } else super.onBackPressed(); }
    private LinearLayout page() { int pad = Ui.dp(this, 24); LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.VERTICAL); r.setGravity(Gravity.CENTER); r.setPadding(pad, pad, pad, pad); Ui.root(r); return r; }
    private void logo(LinearLayout root, int size) { android.widget.ImageView pic = new android.widget.ImageView(this); pic.setImageResource(getResources().getIdentifier("logo_app", "drawable", getPackageName())); LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(this, size), Ui.dp(this, size)); il.bottomMargin = Ui.dp(this, 14); root.addView(pic, il); }

    /** v8.6: first what he does, then his ID. */
    private void choose() {
        LinearLayout root = page(); logo(root, 104);
        TextView t = Ui.text(this, BuildConfig.APP_TITLE, 30, Ui.TEXT, true); t.setTypeface(Glass.font(this, true), android.graphics.Typeface.BOLD); t.setGravity(Gravity.CENTER); root.addView(t, new LinearLayout.LayoutParams(-1, -2));
        TextView s = Ui.text(this, "Choose your work to log in", 15, Ui.MUTED, false); s.setGravity(Gravity.CENTER); s.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 26)); root.addView(s, new LinearLayout.LayoutParams(-1, -2));
        option(root, "bars", "Trade", "Chats, payments and trades", 0xFF2A5CE0, 0xFF16307F, 0xFF5B92FF, "trade"); option(root, "headset", "Telecaller", "Call people and get trades done", 0xFF14785F, 0xFF0C3B36, 0xFF35B48F, "caller");
        TextView a = Ui.text(this, "Admin: choose Trade", 13, Ui.MUTED, false); a.setGravity(Gravity.CENTER); a.setPadding(0, Ui.dp(this, 10), 0, 0); root.addView(a, new LinearLayout.LayoutParams(-1, -2)); setContentView(root);
    }
    private void option(LinearLayout root, String icon, String name, String what, int top, int bottom, int line, String key) {
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20)); r.setBackground(Ui.vgrad(this, top, bottom, line, 22));
        LinearLayout q = new LinearLayout(this); q.setGravity(Gravity.CENTER); q.setBackground(Ui.round(0x33FFFFFF, Ui.dp(this, 15))); q.addView(Glass.icon(this, icon, 0xFFFFFFFF, 26)); r.addView(q, new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)));
        LinearLayout t = new LinearLayout(this); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(Ui.dp(this, 15), 0, 0, 0); TextView n = Ui.text(this, name, 21, 0xFFFFFFFF, true), w = Ui.text(this, what, 13, 0xFFDDE8FF, false); n.setTypeface(Glass.font(this, true)); w.setTypeface(Glass.font(this, false)); t.addView(n); t.addView(w); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); r.addView(Ui.text(this, "›", 28, 0xFFFFFFFF, false));
        r.setContentDescription(name); r.setOnClickListener(v -> { side = key; form(); }); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.bottomMargin = Ui.dp(this, 14); root.addView(r, l);
    }
    private void form() {
        LinearLayout root = page(); final boolean caller = side.equals("caller");

        TextView title = Ui.text(this, BuildConfig.APP_TITLE, BuildConfig.IS_AAROHI ? 30 : 26, Ui.TEXT, true);
        if (BuildConfig.IS_AAROHI) title.setTypeface(Glass.font(this, true), android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        TextView sub = Ui.text(this, BuildConfig.IS_AAROHI ? caller ? "Telecaller: your ID + password (from the admin)" : "Trade: your ID + password (from the admin)\nAdmin: admin password" : BuildConfig.V24 ? "Team member: your ID + password (from the admin)\nAdmin: admin password" : BuildConfig.TEAM_ADMIN ? Ui.t("Team member: your name + team password\nAdmin: admin password", "Team member: naam + team password\nAdmin: admin password") : Ui.t("Team login — dashboard password", "Team login — dashboard wala password"), 14, Ui.MUTED, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 24));

        EditText member = new EditText(this);
        member.setHint(BuildConfig.V24 ? "Your ID" : Ui.t("Your name (team member)", "Aapka naam (team member)"));
        member.setHintTextColor(Skin.c(Ui.MUTED));
        member.setTextColor(Skin.c(Ui.TEXT));
        member.setSingleLine(true);
        member.setText(Api.memberName(this));
        member.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 12)));
        member.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));

        EditText pass = new EditText(this);
        pass.setHint("Password");
        pass.setHintTextColor(Skin.c(Ui.MUTED));
        pass.setTextColor(Skin.c(Ui.TEXT));
        pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pass.setImeOptions(EditorInfo.IME_ACTION_DONE);
        pass.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 12)));
        pass.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));

        TextView err = Ui.text(this, "", 14, 0xFFFF7A7A, false);
        err.setPadding(0, Ui.dp(this, 10), 0, 0);

        Button go = new Button(this);
        go.setText("Login");
        go.setTextColor(Skin.c(0xFFFFFFFF));
        go.setAllCaps(false);
        go.setTextSize(16);
        go.setBackground(Ui.round(Ui.OUT, Ui.dp(this, 12)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 52));
        lp.topMargin = Ui.dp(this, 16);

        Runnable submit = () -> {
            String p = pass.getText().toString();
            String who = member.getText().toString().trim();
            if (who.isEmpty()) { err.setText(BuildConfig.V24 ? "Enter your ID" : Ui.t("Enter your name", "Apna naam daaliye")); return; }
            if (p.isEmpty()) { err.setText(Ui.t("Enter the password", "Password daaliye")); return; }
            Api.setMemberName(this, who);
            go.setEnabled(false); go.setText(Ui.t("Logging in…", "Login ho raha…")); err.setText("");
            Api.login(this, p, who, side, new Api.Done<Boolean>() {
                public void ok(Boolean v) {
                    Class<?> next = Api.isMaster(LoginActivity.this) ? AdminActivity.class : Api.isCaller(LoginActivity.this) ? CallerActivity.class : ListActivity.class;
                    startActivity(new Intent(LoginActivity.this, next).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)); finish();
                }
                public void fail(Exception e) { go.setEnabled(true); go.setText("Login"); err.setText(e.getMessage() == null ? "Login failed" : e.getMessage()); }
            });
        };
        go.setOnClickListener(v -> submit.run());
        pass.setOnEditorActionListener((v, id, ev) -> { submit.run(); return true; });

        if (BuildConfig.IS_AAROHI) {
            logo(root, 104);
        }
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sub, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2); mlp.bottomMargin = Ui.dp(this, 12);
        root.addView(member, mlp);
        root.addView(pass, new LinearLayout.LayoutParams(-1, -2));
        root.addView(go, lp);
        root.addView(err, new LinearLayout.LayoutParams(-1, -2));
        if (BuildConfig.IS_AAROHI) { TextView o = Ui.text(this, "‹  Back to Trade / Telecaller", 14, Ui.MUTED, true); o.setGravity(Gravity.CENTER); o.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 10)); o.setOnClickListener(v -> onBackPressed()); root.addView(o, new LinearLayout.LayoutParams(-1, -2)); }
        setContentView(root);
    }
}

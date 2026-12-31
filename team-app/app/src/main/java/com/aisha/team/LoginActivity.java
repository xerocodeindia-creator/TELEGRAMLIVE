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
    @Override
    protected void onCreate(Bundle b) {
        Ui.use(this);
        super.onCreate(b);
        int pad = Ui.dp(this, 24);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(pad, pad, pad, pad);
        Ui.root(root);

        TextView title = Ui.text(this, BuildConfig.APP_TITLE, BuildConfig.IS_AAROHI ? 30 : 26, Ui.TEXT, true);
        if (BuildConfig.IS_AAROHI) title.setTypeface(Glass.font(this, true), android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        TextView sub = Ui.text(this, BuildConfig.V24 ? "Team member: your ID + password (from the admin)\nAdmin: admin password" : BuildConfig.TEAM_ADMIN ? Ui.t("Team member: your name + team password\nAdmin: admin password", "Team member: naam + team password\nAdmin: admin password") : Ui.t("Team login — dashboard password", "Team login — dashboard wala password"), 14, Ui.MUTED, false);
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
            Api.login(this, p, who, new Api.Done<Boolean>() {
                public void ok(Boolean v) {
                    Class<?> next = Api.isMaster(LoginActivity.this) ? AdminActivity.class : ListActivity.class;
                    startActivity(new Intent(LoginActivity.this, next).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)); finish();
                }
                public void fail(Exception e) { go.setEnabled(true); go.setText("Login"); err.setText(e.getMessage() == null ? "Login failed" : e.getMessage()); }
            });
        };
        go.setOnClickListener(v -> submit.run());
        pass.setOnEditorActionListener((v, id, ev) -> { submit.run(); return true; });

        if (BuildConfig.IS_AAROHI) {
            android.widget.ImageView pic = new android.widget.ImageView(this); pic.setImageResource(getResources().getIdentifier("logo_app", "drawable", getPackageName()));
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(this, 104), Ui.dp(this, 104)); il.bottomMargin = Ui.dp(this, 14); root.addView(pic, il);
        }
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sub, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2); mlp.bottomMargin = Ui.dp(this, 12);
        root.addView(member, mlp);
        root.addView(pass, new LinearLayout.LayoutParams(-1, -2));
        root.addView(go, lp);
        root.addView(err, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
    }
}

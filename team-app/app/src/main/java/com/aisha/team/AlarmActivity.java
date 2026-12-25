package com.aisha.team;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Ashish Team v6.2: the alarm on the whole screen, also over the lock screen. An agent can only open the app, the admin can stop it. */
public final class AlarmActivity extends Activity {
    private static AlarmActivity shown;
    static void close() { AlarmActivity a = shown; if (a != null) Api.MAIN.post(a::finish); }

    @Override protected void onCreate(Bundle b) {
        int th = getResources().getIdentifier("GlassTheme", "style", getPackageName()); if (th != 0) setTheme(th);
        super.onCreate(b);
        shown = this;
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        String[] w = AlarmService.words();
        if (w == null) w = getIntent().hasExtra("title") ? new String[]{ getIntent().getStringExtra("title"), String.valueOf(getIntent().getStringExtra("text")), String.valueOf(getIntent().getStringExtra("kind")) } : null;
        if (w == null) { finish(); return; }
        final boolean duty = w[2].equals("duty");
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL); r.setGravity(Gravity.CENTER); r.setPadding(dp(28), dp(28), dp(28), dp(28));
        r.setBackground(Ui.vgrad(this, duty ? 0xFF7A1626 : 0xFF6B3B06, Glass.NAVY, 0, 0));
        android.view.View ic = Glass.icon(this, "alarm", 0xFFFFFFFF, 92);
        r.addView(ic);
        android.animation.ObjectAnimator an = android.animation.ObjectAnimator.ofFloat(ic, "rotation", -12, 12);
        an.setDuration(160); an.setRepeatMode(android.animation.ValueAnimator.REVERSE); an.setRepeatCount(android.animation.ValueAnimator.INFINITE); an.start();
        r.addView(line(w[0], 28, 0xFFFFFFFF, true, 26)); r.addView(line(w[1], 16, 0xFFE9DCE0, false, 10));
        TextView go = line(duty ? "App kholo" : "Stop", 19, duty ? 0xFF7A1626 : 0xFF6B3B06, true, 38);
        go.setBackground(Ui.round(0xFFFFFFFF, dp(20))); go.setPadding(0, dp(17), 0, dp(16));
        go.setOnClickListener(v -> { if (!duty) { AlarmService.quiet(this); finish(); return; } startActivity(new Intent(this, ListActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); });
        r.addView(go);
        if (!duty) { TextView o = line("App kholo", 15, 0xFFFFFFFF, true, 14); o.setOnClickListener(v -> { startActivity(new Intent(this, ListActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish(); }); r.addView(o); }
        setContentView(r);
    }
    private int dp(float v) { return Ui.dp(this, v); }
    private TextView line(String s, int size, int color, boolean bold, int top) {
        TextView t = Ui.text(this, s, size, color, bold); t.setTypeface(Glass.font(this, bold)); t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = dp(top); t.setLayoutParams(l);
        return t;
    }
    /** Back does not end the alarm of an agent. */
    @Override public void onBackPressed() { String[] w = AlarmService.words(); if (w == null || !w[2].equals("duty")) super.onBackPressed(); }
    @Override protected void onDestroy() { if (shown == this) shown = null; super.onDestroy(); }
}

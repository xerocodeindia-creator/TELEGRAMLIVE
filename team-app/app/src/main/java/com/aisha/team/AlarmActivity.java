package com.aisha.team;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Ashish Team v6.2: the alarm on the whole screen, also over the lock screen. The admin can stop it. v6.4: an agent has to solve easy sums;
 *  a wrong answer brings a new sum and it rings on. */
public final class AlarmActivity extends Activity {
    private static AlarmActivity shown;
    static void close() { AlarmActivity a = shown; if (a != null) Api.MAIN.post(a::finish); }
    private final java.util.Random random = new java.util.Random();
    private boolean duty, hold; private String[] sum; private String typed = "";
    private LinearLayout root; private TextView question, answer, say, step;
    private android.animation.ObjectAnimator shake;

    @Override protected void onCreate(Bundle b) {
        int th = getResources().getIdentifier("GlassTheme", "style", getPackageName()); if (th != 0) setTheme(th);
        super.onCreate(b);
        shown = this;
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        paint();
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); shown = this; paint(); }

    private void paint() {
        String[] w = AlarmService.words(); int left = Duty.sums(this);
        if (w == null && left == 0) { finish(); return; }
        duty = left > 0 || w[2].equals("duty"); hold = !duty && w[2].equals("hold");
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setGravity(Gravity.CENTER); root.setPadding(dp(24), dp(left > 0 ? 10 : 20), dp(24), dp(left > 0 ? 10 : 20));
        root.setBackground(Ui.vgrad(this, duty ? 0xFF7A1626 : 0xFF6B3B06, Glass.NAVY, 0, 0));
        View ic = Glass.icon(this, "alarm", 0xFFFFFFFF, left > 0 ? 40 : 92);
        root.addView(ic);
        if (shake != null) shake.cancel();
        shake = android.animation.ObjectAnimator.ofFloat(ic, "rotation", -12, 12);
        shake.setDuration(160); shake.setRepeatMode(android.animation.ValueAnimator.REVERSE); shake.setRepeatCount(android.animation.ValueAnimator.INFINITE); shake.start();
        if (left > 0) sums(left);
        else if (Duty.netAlarm(this)) { // v6.8
            root.addView(line("No internet!", 30, 0xFFFFFFFF, true, 24)); root.addView(line("Turn on mobile data or Wi-Fi.\nThe alarm stops when you are online.", 17, 0xFFE9DCE0, false, 10));
            root.addView(button("Open settings", 0xFF7A1626, 36, v -> { try { startActivity(new Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { } }));
        }
        else if (duty) { // sums are done, but nobody is logged in
            root.addView(line("Now log in", 28, 0xFFFFFFFF, true, 24)); root.addView(line("The alarm stops after the login.", 16, 0xFFE9DCE0, false, 10));
            root.addView(button("Log in", 0xFF7A1626, 36, v -> open()));
        } else {
            root.addView(line(w[0], 28, 0xFFFFFFFF, true, 26)); root.addView(line(w[1], 16, 0xFFE9DCE0, false, 10));
            if (hold) { // v7.2: no Stop button
                root.addView(line("The alarm stops when you open the app.", 14, 0xFFE9DCE0, false, 16));
                root.addView(button("Open app", 0xFF6B3B06, 30, v -> { open(); if (Build.VERSION.SDK_INT >= 26) try { ((android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE)).requestDismissKeyguard(this, null); } catch (Exception ignored) { } }));
            } else {
            root.addView(button("Stop", 0xFF6B3B06, 38, v -> { AlarmService.quiet(this); finish(); }));
            TextView o = line("Open app", 15, 0xFFFFFFFF, true, 14); o.setOnClickListener(v -> { open(); finish(); }); root.addView(o);
            }
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(this); sv.setFillViewport(true); sv.setVerticalScrollBarEnabled(false); sv.setBackground(root.getBackground()); root.setBackground(null); sv.addView(root); // small phones, big font
        setContentView(sv);
    }
    private void open() { startActivity(new Intent(this, ListActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }

    // ---------- sums ----------

    private void sums(int left) {
        root.addView(line("Duty time!", 22, 0xFFFFFFFF, true, 4));
        step = line("", 14, 0xFFE9DCE0, false, 2); root.addView(step);
        question = line("", 42, 0xFFFFFFFF, true, 4); root.addView(question);
        answer = line("", 27, 0xFFFFFFFF, true, 2); answer.setBackground(Ui.tile(this, 0x33000000, 0x66FFFFFF, 18)); answer.setPadding(0, dp(5), 0, dp(3)); answer.setContentDescription("Answer"); root.addView(answer);
        say = line("", 14, 0xFFFFC2C9, true, 3); root.addView(say);
        String[][] keys = { { "1", "2", "3" }, { "4", "5", "6" }, { "7", "8", "9" }, { "⌫", "0", "OK" } };
        for (String[] k : keys) {
            LinearLayout r = new LinearLayout(this); r.setBaselineAligned(false);
            for (int i = 0; i < 3; i++) {
                final String key = k[i]; boolean ok = key.equals("OK");
                TextView t = Ui.text(this, key, ok ? 20 : 25, ok ? 0xFF7A1626 : 0xFFFFFFFF, true);
                t.setTypeface(Glass.font(this, true)); t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false); t.setBackground(Ui.round(ok ? 0xFFFFFFFF : 0x26FFFFFF, dp(18))); t.setContentDescription("Key " + key);
                t.setOnClickListener(v -> press(key));
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, dp(52), 1); if (i > 0) l.leftMargin = dp(9); r.addView(t, l);
            }
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2); rl.topMargin = dp(8); root.addView(r, rl);
        }
        next(left);
    }
    private void next(int left) {
        String before = sum == null ? "" : sum[0];
        do sum = Duty.sum(random); while (sum[0].equals(before));
        typed = ""; answer.setText(" "); question.setText(sum[0] + " = ?");
        int all = Duty.allSums(this); step.setText(all > 1 ? "Question " + (all - left + 1) + " of " + all : "Solve it to stop the alarm");
    }
    private void press(String k) {
        if (k.equals("⌫")) { if (!typed.isEmpty()) typed = typed.substring(0, typed.length() - 1); }
        else if (!k.equals("OK")) { if (typed.length() < 3) typed += k; }
        else if (typed.isEmpty()) return;
        else {
            boolean right = typed.equals(sum[1]); int left = Duty.answered(this, right);
            if (left > 0) {
                say.setText(right ? "Right ✓" : Duty.allSums(this) > 1 ? "Wrong answer. Start again" : "Wrong answer"); say.setTextColor(right ? 0xFF9BF0C6 : 0xFFFFC2C9);
                if (!right) { android.animation.ObjectAnimator.ofFloat(answer, "translationX", 0, dp(12), -dp(12), dp(8), -dp(8), 0).setDuration(350).start(); }
                next(left); return;
            }
            if (Duty.solved(this)) {
                open();
                if (Build.VERSION.SDK_INT >= 26) try { ((android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE)).requestDismissKeyguard(this, null); } catch (Exception ignored) { }
                finish();
            } else paint();
            return;
        }
        answer.setText(typed.isEmpty() ? " " : typed); say.setText("");
    }

    private int dp(float v) { return Ui.dp(this, v); }
    private TextView line(String s, int size, int color, boolean bold, int top) {
        TextView t = Ui.text(this, s, size, color, bold); t.setTypeface(Glass.font(this, bold)); t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = dp(top); t.setLayoutParams(l);
        return t;
    }
    private TextView button(String s, int color, int top, View.OnClickListener go) { TextView t = line(s, 19, color, true, top); t.setBackground(Ui.round(0xFFFFFFFF, dp(20))); t.setPadding(0, dp(17), 0, dp(16)); t.setOnClickListener(go); return t; }

    /** The volume keys do nothing here, and Back does not end the alarm of an agent. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) { int k = e.getKeyCode(); return (duty || hold) && (k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_MUTE) || super.dispatchKeyEvent(e); }
    @Override public void onBackPressed() { if (!duty && !hold) super.onBackPressed(); }
    @Override protected void onDestroy() { if (shown == this) shown = null; if (shake != null) shake.cancel(); super.onDestroy(); }
}

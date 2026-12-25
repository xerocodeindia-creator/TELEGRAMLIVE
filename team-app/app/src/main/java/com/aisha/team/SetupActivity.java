package com.aisha.team;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Ashish Team v6.3 (25 Dec 2026): the first page after installing. Every permission has to be allowed, there is no way around it; the app
 *  opens by itself after the last one. Comes back when one is taken away later. */
public final class SetupActivity extends Activity {
    static boolean skip; // tests only
    private LinearLayout list; private TextView go, count;

    private static final class Step { String key, title, why; boolean done; Step(String k, String t, String w, boolean d) { key = k; title = t; why = w; done = d; } }

    /** Phones that stop apps in the background unless "Autostart" is on. Android cannot tell if it is on, so opening its page once counts. */
    private static final String[][] AUTOSTART = {
        { "xiaomi", "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity" }, { "redmi", "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity" }, { "poco", "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity" },
        { "oppo", "com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity" }, { "oppo", "com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity" }, { "oppo", "com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity" },
        { "realme", "com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity" }, { "realme", "com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity" },
        { "vivo", "com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity" }, { "vivo", "com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager" }, { "iqoo", "com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity" } };
    private static boolean strict() { String m = String.valueOf(Build.MANUFACTURER).toLowerCase(java.util.Locale.ROOT); for (String[] a : AUTOSTART) if (m.contains(a[0])) return true; return false; }

    /** A phone without the page for a step (some makers removed it) is not locked out: that step counts as done. */
    private static android.content.SharedPreferences prefs(Context c) { return c.getSharedPreferences("aisha_setup", MODE_PRIVATE); }
    private static boolean none(Context c, String key) { return prefs(c).getBoolean("none_" + key, false); }

    private static List<Step> steps(Context c) {
        List<Step> l = new ArrayList<>();
        l.add(new Step("notify", "Notifications", "To show alerts and the duty alarm", Duty.notify(c) || none(c, "notify")));
        if (Build.VERSION.SDK_INT >= 31) l.add(new Step("exact", "Alarms & reminders", "So the alarm rings at the right minute", Duty.exact(c) || none(c, "exact")));
        l.add(new Step("battery", "Unrestricted battery", "So the phone does not stop the alarm", Duty.battery(c) || none(c, "battery")));
        if (Build.VERSION.SDK_INT >= 34) l.add(new Step("full", "Full screen alarm", "To show the alarm on the lock screen", Duty.full(c) || none(c, "full")));
        if (Build.VERSION.SDK_INT >= 26) l.add(new Step("install", "Install updates", "So a new version of ASHISH TEAM can be installed", c.getPackageManager().canRequestPackageInstalls() || none(c, "install"))); // v6.9
        if (strict()) l.add(new Step("auto", "Autostart", "Turn on Autostart for ASHISH TEAM on the next page", prefs(c).getBoolean("auto", false) || none(c, "auto")));
        return l;
    }
    static boolean ready(Context c) { if (!BuildConfig.IS_AAROHI || skip) return true; try { for (Step s : steps(c)) if (!s.done) return false; return true; } catch (Exception e) { return true; } }

    @Override protected void onCreate(Bundle b) {
        int th = getResources().getIdentifier("GlassTheme", "style", getPackageName()); if (th != 0) setTheme(th);
        Ui.look(true);
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Glass.NAVY);
        ScrollView sv = new ScrollView(this); sv.setFillViewport(true); sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL); col.setPadding(dp(20), dp(34), dp(20), dp(20));
        int logo = getResources().getIdentifier("logo_app", "drawable", getPackageName());
        if (logo != 0) { android.widget.ImageView v = new android.widget.ImageView(this); v.setImageResource(logo); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(84), dp(84)); l.gravity = Gravity.CENTER_HORIZONTAL; col.addView(v, l); }
        TextView t = Ui.text(this, "Allow permissions", 25, Glass.INK, true); t.setGravity(Gravity.CENTER); t.setPadding(0, dp(16), 0, 0); col.addView(t);
        TextView u = Ui.text(this, "The app opens only after all of them are allowed.", 14, Glass.INK2, false); u.setGravity(Gravity.CENTER); u.setPadding(dp(10), dp(4), dp(10), dp(20)); col.addView(u);
        list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); col.addView(list);
        sv.addView(col); root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        count = Ui.text(this, "", 13, Glass.INK2, false); count.setGravity(Gravity.CENTER); root.addView(count);
        go = Ui.text(this, "", 16, 0xFFFFFFFF, true); go.setGravity(Gravity.CENTER); go.setPadding(0, dp(16), 0, dp(15));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, -2); gl.setMargins(dp(20), dp(10), dp(20), dp(22)); root.addView(go, gl);
        setContentView(root);
    }
    private int dp(float v) { return Ui.dp(this, v); }

    @Override protected void onResume() { super.onResume(); Ui.look(true); paint(); }
    @Override public void onRequestPermissionsResult(int q, String[] p, int[] r) { paint(); }

    private void paint() {
        if (isFinishing()) return;
        List<Step> l = steps(this); int done = 0; Step next = null;
        list.removeAllViews();
        for (Step s : l) {
            if (s.done) done++; else if (next == null) next = s;
            LinearLayout c = new LinearLayout(this);
            c.setGravity(Gravity.CENTER_VERTICAL); c.setPadding(dp(16), dp(14), dp(14), dp(14)); c.setBackground(Ui.tile(this, Glass.CARD, s.done ? 0xFF1F5C46 : Glass.LINE, 20));
            LinearLayout x = new LinearLayout(this); x.setOrientation(LinearLayout.VERTICAL);
            x.addView(Ui.text(this, s.title, 16, Glass.INK, true)); x.addView(Ui.text(this, s.why, 13, Glass.INK2, false));
            c.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
            TextView b = Ui.text(this, s.done ? "✓" : "Allow", s.done ? 20 : 14, s.done ? 0xFF5BE3A8 : 0xFFFFFFFF, true);
            b.setPadding(dp(16), dp(9), dp(16), dp(8)); if (!s.done) b.setBackground(Ui.round(Glass.ACCENT, dp(14)));
            b.setContentDescription((s.done ? "Allowed " : "Allow ") + s.title);
            if (!s.done) { View.OnClickListener o = v -> ask(s); b.setOnClickListener(o); c.setOnClickListener(o); }
            c.addView(b);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2); cl.bottomMargin = dp(10); list.addView(c, cl);
        }
        if (next == null) { startActivity(new Intent(this, ListActivity.class)); finish(); return; }
        final Step n = next;
        count.setText(done + " of " + l.size() + " allowed");
        go.setText("Allow " + n.title.toLowerCase(java.util.Locale.ROOT)); go.setBackground(Ui.round(Glass.ACCENT, dp(18))); go.setOnClickListener(v -> ask(n));
    }

    private void ask(Step s) {
        Uri me = Uri.parse("package:" + getPackageName());
        switch (s.key) {
            case "notify": {
                boolean asked = prefs(this).getBoolean("asked", false);
                // Android shows its own question at most twice; after that only the settings page can allow it.
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED && (!asked || shouldShowRequestPermissionRationale("android.permission.POST_NOTIFICATIONS"))) {
                    prefs(this).edit().putBoolean("asked", true).apply(); requestPermissions(new String[]{ "android.permission.POST_NOTIFICATIONS" }, 5); return;
                }
                open(s.key, new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()), new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me)); return;
            }
            case "exact": open(s.key, new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, me)); return;
            case "battery": open(s.key, new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, me), new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); return;
            case "install": open(s.key, new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, me)); return;
            case "full": open(s.key, new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, me)); return;
            default: {
                String m = String.valueOf(Build.MANUFACTURER).toLowerCase(java.util.Locale.ROOT); List<Intent> l = new ArrayList<>();
                for (String[] a : AUTOSTART) if (m.contains(a[0])) l.add(new Intent().setClassName(a[1], a[2]));
                l.add(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me));
                if (open(s.key, l.toArray(new Intent[0]))) prefs(this).edit().putBoolean("auto", true).apply();
            }
        }
    }
    private boolean open(String key, Intent... tries) {
        for (Intent i : tries) try { startActivity(i); return true; } catch (Exception ignored) { }
        prefs(this).edit().putBoolean("none_" + key, true).apply(); paint();
        return false;
    }
}

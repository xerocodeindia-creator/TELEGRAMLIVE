package com.aisha.team;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;

/** ASHISH TEAM v6.5 (25 Dec 2026): "New update available" inside the app. Update downloads the new version from the dashboard, checks it is
 *  exactly the released file and hands it to Android, which only accepts it with the same signing key.
 *  v6.9 (26 Dec 2026): no Later. As long as a newer version is out the app cannot be used without it, also without internet. An open chat is
 *  not interrupted: the page comes on the way back. Taking the version back on the server opens the app again. */
final class Updater {
    private static final long EVERY = 5 * 60000L;
    static JSONObject found; // the newer version, null = none known
    private static long asked; private static boolean busy, allow; // allow = he is on the "install apps" settings page
    private static AlertDialog box; private static Activity on; private static TextView title, text, go; private static ProgressBar bar;
    private static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("aisha_update", Context.MODE_PRIVATE); }
    static void reset() { found = null; asked = 0; busy = false; allow = false; box = null; on = null; Api.MAIN.removeCallbacks(again); } // tests

    /** Open for a long time: asks again by itself. */
    private static final Runnable again = new Runnable() { public void run() { if (on != null) look(on); } };
    /** The version that has to come first stays known on the phone. */
    private static void know(Context c, JSONObject j) { found = j; if (j == null) prefs(c).edit().remove("need").apply(); else prefs(c).edit().putString("need", j.toString()).apply(); }
    private static JSONObject newer(JSONObject j) { return j != null && j.optInt("code") > BuildConfig.VERSION_CODE ? j : null; }

    /** Every page behind the login except an open chat and Revenue. */
    static void look(Activity a) {
        if (!BuildConfig.IS_AAROHI || !(a instanceof AdminActivity || a instanceof ListActivity || a instanceof MoreActivity || a instanceof TeamActivity || a instanceof AdminListActivity || a instanceof Page) || !Api.hasSession(a)) return;
        on = a; Api.MAIN.removeCallbacks(again); Api.MAIN.postDelayed(again, EVERY + 1000);
        if (found == null) try { found = newer(new JSONObject(prefs(a).getString("need", "{}"))); } catch (Exception ignored) { }
        if (allow) { allow = false; if (found != null) { show(a); if (may(a)) load(a); } return; }
        offer(a);
        long now = System.currentTimeMillis();
        if (now - asked < (found == null ? EVERY : 15000) && now >= asked) return;
        asked = now;
        final Context c = a.getApplicationContext();
        Api.IO.execute(() -> {
            try {
                JSONObject j = Api.quietCall(c, "/api/app-update", null, 15000);
                Api.MAIN.post(() -> { if (!busy) { JSONObject n = newer(j); boolean other = found != null && (n == null || n.optInt("code") != found.optInt("code")); know(c, n); if (other) close(); } if (on != null) offer(on); });
            } catch (Exception e) { Api.MAIN.post(() -> asked = 0); }
        });
    }
    static void gone(Activity a) { if (on == a && !busy) { on = null; if (box != null) { try { box.dismiss(); } catch (Exception ignored) { } box = null; } } }

    private static void offer(Activity a) {
        if (found != null && !busy && box == null) show(a);
    }

    private static void show(Activity a) {
        if (box != null || a.isFinishing() || a.isDestroyed()) return;
        boolean g = Ui.G;
        int card = g ? Glass.CARD : Ui.CARD, blue = g ? Glass.ACCENT : Ui.OUT;
        LinearLayout v = new LinearLayout(a); v.setOrientation(LinearLayout.VERTICAL); v.setPadding(dp(a, 22), dp(a, 22), dp(a, 22), dp(a, 18)); v.setBackground(Ui.tile(a, card, g ? Glass.LINE : Ui.LINE, 24));
        LinearLayout h = new LinearLayout(a); h.setGravity(Gravity.CENTER_VERTICAL);
        int logo = a.getResources().getIdentifier("logo_app", "drawable", a.getPackageName());
        if (logo != 0) { android.widget.ImageView i = new android.widget.ImageView(a); i.setImageResource(logo); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(a, 48), dp(a, 48)); l.rightMargin = dp(a, 14); h.addView(i, l); }
        LinearLayout t = new LinearLayout(a); t.setOrientation(LinearLayout.VERTICAL);
        title = Ui.text(a, "New update required", 19, Ui.TEXT, true); t.addView(title);
        t.addView(Ui.text(a, "Version " + found.optString("name") + " · " + size(found.optLong("size")), 13, Ui.MUTED, false)); h.addView(t); v.addView(h);
        StringBuilder s = new StringBuilder(); JSONArray n = found.optJSONArray("notes");
        for (int i = 0; n != null && i < n.length(); i++) s.append(i == 0 ? "" : "\n").append("•  ").append(n.optString(i));
        text = Ui.text(a, "The app opens again after the update." + (s.length() == 0 ? "" : "\n\n" + s), 15, Ui.TEXT, false); text.setLineSpacing(dp(a, 4), 1); text.setPadding(0, dp(a, 16), 0, 0); v.addView(text);
        bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal); bar.setMax(100); bar.setProgressTintList(android.content.res.ColorStateList.valueOf(blue)); bar.setVisibility(View.GONE);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(a, 10)); bl.topMargin = dp(a, 16); v.addView(bar, bl);
        go = Ui.text(a, "Update", 16, 0xFFFFFFFF, true); go.setGravity(Gravity.CENTER); go.setPadding(0, dp(a, 14), 0, dp(a, 13)); go.setBackground(Ui.round(blue, dp(a, 16)));
        go.setOnClickListener(x -> press(a)); LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, -2); gl.topMargin = dp(a, 20); v.addView(go, gl);
        box = new AlertDialog.Builder(a).setView(v).setCancelable(false).create();
        if (box.getWindow() != null) box.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        box.show();
    }
    private static int dp(Context c, float v) { return Ui.dp(c, v); }
    private static String size(long b) { return b >= 1000000 ? String.format(java.util.Locale.ROOT, "%.1f MB", b / 1e6) : Math.max(1, b / 1000) + " KB"; }
    private static void close() { try { if (box != null) box.dismiss(); } catch (Exception ignored) { } box = null; }

    private static boolean may(Context c) { return Build.VERSION.SDK_INT < 26 || c.getPackageManager().canRequestPackageInstalls(); }
    private static void press(Activity a) {
        if (busy || found == null) return;
        if (may(a)) { load(a); return; }
        // Asked by Android once per phone.
        title.setText("Allow updates"); text.setText("Turn on \"Allow from this source\" on the next page, then come back. The update starts by itself. This is needed only once.");
        go.setText("Open settings");
        go.setOnClickListener(v -> {
            allow = true; close();
            try { a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName()))); }
            catch (Exception e) { try { a.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS)); } catch (Exception x) { allow = false; } }
        });
    }

    private static void load(Activity a) {
        if (busy || found == null) return;
        busy = true;
        final Context c = a.getApplicationContext(); final JSONObject u = found; final long all = Math.max(1, u.optLong("size"));
        state("Downloading… 0%", 0);
        Api.OPEN.execute(() -> {
            File f = new File(c.getCacheDir(), "update.apk");
            try {
                final int[] last = { 0 };
                String sha = Api.file(c, "/api/app-update?file=" + u.optInt("code"), f, got -> { int p = (int) Math.min(100, got * 100 / all); if (p != last[0]) { last[0] = p; Api.MAIN.post(() -> state("Downloading… " + p + "%", p)); } });
                check(c, f, sha, u);
                Api.MAIN.post(() -> state("Installing… The app closes and is updated. Open it again after that.", 100));
                install(c, f);
            } catch (Exception e) { f.delete(); Api.MAIN.post(() -> failed(e instanceof java.io.IOException ? "No internet. Try again" : String.valueOf(e.getMessage()))); }
        });
    }
    static void check(Context c, File f, String sha, JSONObject u) throws Exception {
        if (!sha.equalsIgnoreCase(u.optString("sha"))) throw new Exception("The download was not complete. Try again");
        PackageInfo p = c.getPackageManager().getPackageArchiveInfo(f.getPath(), 0);
        if (p == null || !c.getPackageName().equals(p.packageName) || p.versionCode <= BuildConfig.VERSION_CODE) throw new Exception("This file is not a newer ASHISH TEAM version");
    }
    private static void state(String s, int p) {
        if (box == null) return;
        text.setText(s); bar.setVisibility(View.VISIBLE); bar.setProgress(p); go.setVisibility(View.GONE);
    }
    static void failed(String why) {
        busy = false;
        if (box == null) { if (on != null && found != null) show(on); if (box == null) return; }
        title.setText("Update not finished"); text.setText(why); bar.setVisibility(View.GONE); go.setVisibility(View.VISIBLE); go.setText("Try again");
        go.setOnClickListener(v -> { if (on != null) press(on); });
    }

    private static void install(Context c, File f) throws Exception {
        PackageInstaller m = c.getPackageManager().getPackageInstaller();
        for (PackageInstaller.SessionInfo i : m.getMySessions()) try { m.abandonSession(i.getSessionId()); } catch (Exception ignored) { }
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(c.getPackageName()); p.setSize(f.length());
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED); // Android may still ask
        int id = m.createSession(p);
        try (PackageInstaller.Session s = m.openSession(id)) {
            try (FileInputStream in = new FileInputStream(f); OutputStream o = s.openWrite("app", 0, f.length())) { byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); s.fsync(o); }
            s.commit(PendingIntent.getBroadcast(c, 63, new Intent(c, Rx.class), PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)).getIntentSender());
        }
    }
    /** Android's answer to the install. */
    public static final class Rx extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            int s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent q = i.getParcelableExtra(Intent.EXTRA_INTENT);
                try { if (box != null) text.setText("Press Update on Android's question. Open the app again after that."); if (on != null) on.startActivity(q); else c.startActivity(q.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (Exception e) { failed("Android did not open the install page. Try again"); }
            } else if (s != PackageInstaller.STATUS_SUCCESS) {
                String m = String.valueOf(i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
                failed(s == PackageInstaller.STATUS_FAILURE_ABORTED ? "You did not press Update. Try again" : s == PackageInstaller.STATUS_FAILURE_STORAGE ? "Not enough space on the phone" : "Android did not install it: " + m);
            }
        }
    }

    /** Runs in the new version: the app was closed by the update, one tap opens it. */
    static void updated(Context c) {
        try {
            new File(c.getCacheDir(), "update.apk").delete();
            NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); boolean ch = Build.VERSION.SDK_INT >= 26;
            if (ch) m.createNotificationChannel(new NotificationChannel("update", "App update", NotificationManager.IMPORTANCE_HIGH));
            int ic = c.getResources().getIdentifier("ic_download", "drawable", c.getPackageName());
            Notification.Builder b = ch ? new Notification.Builder(c, "update") : new Notification.Builder(c);
            m.notify(64, b.setSmallIcon(ic != 0 ? ic : android.R.drawable.stat_sys_download_done).setColor(Glass.ACCENT).setContentTitle("ASHISH TEAM is updated").setContentText("Version " + BuildConfig.VERSION_NAME + ". Tap to open").setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, 64, new Intent(c, ListActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        } catch (Exception ignored) { }
    }
}

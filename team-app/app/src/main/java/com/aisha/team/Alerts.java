package com.aisha.team;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.TimeZone;

/** Ashish Team v6.0 (25 Dec 2026), admin only: alerts of the server as phone notifications. Timed ones ("6 PM") wake the phone at
 *  their minute; goal and link alerts are looked for about every 15 minutes, and at once while the app is open. */
public final class Alerts {
    private static final String CH = "alerts";
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("aisha_team", Context.MODE_PRIVATE); }
    private static boolean on(Context c) { return BuildConfig.IS_AAROHI && Api.hasSession(c) && Api.isMaster(c); }

    /** v6.2: the admin's phone stays connected, so urgent alerts ring at once. Can be switched off on the Alerts screen. */
    static boolean watching(Context c) { return on(c) && prefs(c).getBoolean("watch", true); }
    static void watch(Context c, boolean want) { prefs(c).edit().putBoolean("watch", want).apply(); if (want) start(c); else AlarmService.stopWatch(); }

    static void start(Context c) {
        if (BuildConfig.IS_AAROHI && Duty.agent(c)) { job(c); return; } // an agent's phone looks every 15 minutes if he works today
        if (!on(c)) return;
        if (watching(c) && AlarmService.live == null) try { AlarmService.watch(c); } catch (Exception ignored) { }
        job(c);
    }
    private static void job(Context c) {
        try {
            JobScheduler s = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            for (JobInfo i : s.getAllPendingJobs()) if (i.getId() == 61) return;
            s.schedule(new JobInfo.Builder(61, new ComponentName(c, Job.class)).setPeriodic(15 * 60000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
        } catch (Exception ignored) { }
    }

    /** Asks the server, shows what is new, sets the clock for the next timed alert. */
    static void check(Context c0, Runnable after) {
        final Context c = c0.getApplicationContext();
        if (!on(c)) { if (after != null) after.run(); return; }
        Api.get(c, "/api/admin/alerts", new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { got(c, j); if (after != null) after.run(); }
            public void fail(Exception e) { next(c, null); if (after != null) after.run(); }
        });
    }
    static void got(Context c, JSONObject j) {
        JSONArray log = j.optJSONArray("log");
        long seen = prefs(c).getLong("alerts_shown", 0), top = seen;
        for (int i = log == null ? -1 : log.length() - 1; i >= 0; i--) {
            JSONObject o = log.optJSONObject(i); long t = o.optLong("t");
            if (t <= seen) continue;
            top = Math.max(top, t);
            if (o.optBoolean("hold") && System.currentTimeMillis() - t < 6 * 3600000L) AlarmService.hold(c, o); // v7.2: rings until he opens the app
            if (seen > 0 || System.currentTimeMillis() - t < 15 * 60000L) show(c, o); // a new phone does not ring for old ones
        }
        if (AlarmService.holding(c) && AlarmService.live == null && watching(c)) try { AlarmService.watch(c); } catch (Exception ignored) { }
        if (seen == 0 && top == 0) top = 1;
        prefs(c).edit().putLong("alerts_shown", top).putString("alerts", j.toString()).apply();
        next(c, j.optJSONObject("set"));
    }
    static JSONObject last(Context c) { try { return new JSONObject(prefs(c).getString("alerts", "{}")); } catch (Exception e) { return new JSONObject(); } }
    static boolean unread(Context c) { JSONArray l = last(c).optJSONArray("log"); return l != null && l.length() > 0 && l.optJSONObject(0).optLong("t") > prefs(c).getLong("alerts_read", 0); }
    static void read(Context c) { prefs(c).edit().putLong("alerts_read", System.currentTimeMillis()).apply(); }

    /** v6.8: news for an agent while he is in the app. */
    static void tell(Context c, String id, String title, String text) { try { show(c, new JSONObject().put("id", id).put("title", title).put("text", text).put("t", System.currentTimeMillis())); } catch (Exception ignored) { } }

    private static void show(Context c, JSONObject o) {
        try {
            boolean page = on(c) && (o.optString("id").startsWith("break:") || o.optString("id").startsWith("away:")); // v6.8: straight to Accept / Reject
            NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            boolean ch = android.os.Build.VERSION.SDK_INT >= 26;
            if (ch) m.createNotificationChannel(new NotificationChannel(CH, "Alerts", NotificationManager.IMPORTANCE_HIGH));
            int ic = c.getResources().getIdentifier("ic_bell", "drawable", c.getPackageName());
            Notification.Builder b = ch ? new Notification.Builder(c, CH) : new Notification.Builder(c).setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
            b.setSmallIcon(ic != 0 ? ic : android.R.drawable.ic_popup_reminder).setColor(Glass.ACCENT).setContentTitle(o.optString("title")).setContentText(o.optString("text"))
                .setStyle(new Notification.BigTextStyle().bigText(o.optString("text"))).setAutoCancel(true).setWhen(o.optLong("t")).setShowWhen(true)
                .setContentIntent(PendingIntent.getActivity(c, page ? 64 : 0, (page ? new Intent(c, MoreActivity.class).putExtra("mode", "breaks") : new Intent(c, ListActivity.class)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            String id = o.optString("id");
            if (on(c) && id.startsWith("break:")) for (String k : new String[]{ "Reject", "Accept" }) // v8.7: answered from the notification, the app stays closed
                b.addAction(new Notification.Action.Builder(null, k, PendingIntent.getBroadcast(c, (k + id).hashCode(), new Intent(c, Rx.class).setAction(k).putExtra("id", id).putExtra("title", o.optString("title")), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
            m.notify(id.hashCode(), b.build());
        } catch (Exception ignored) { }
    }

    /** Accept or Reject pressed on the notification; the same notification then says how it ended. */
    static void answer(Context c, String id, String title, boolean yes, Runnable done) {
        if (!on(c)) { done.run(); return; }
        Api.post(c, "/api/admin/breaks", Mine.body("break", id.substring(id.indexOf(':') + 1), "accept", yes), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) { said(yes ? "Accepted ✓" : "Rejected"); }
            public void fail(Exception e) { said("Not sent: " + e.getMessage() + ". Open the app"); }
            private void said(String s) { try { show(c, new JSONObject().put("id", "off" + id).put("title", title).put("text", s).put("t", System.currentTimeMillis())); ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(id.hashCode()); } catch (Exception ignored) { } done.run(); }
        });
    }

    /** The next minute (India time) at which one of his timed alerts is due, 0 = none. */
    static long nextAt(JSONObject set, long now) {
        JSONArray l = set == null ? null : set.optJSONArray("timed"); long best = 0;
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONObject o = l.optJSONObject(i); String t = o.optString("time");
            if (!o.optBoolean("on", true) || t.length() != 5) continue;
            Calendar k = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")); k.setTimeInMillis(now);
            k.set(Calendar.HOUR_OF_DAY, Integer.parseInt(t.substring(0, 2))); k.set(Calendar.MINUTE, Integer.parseInt(t.substring(3))); k.set(Calendar.SECOND, 3); k.set(Calendar.MILLISECOND, 0);
            if (k.getTimeInMillis() <= now) { if (!o.optBoolean("daily", true)) continue; k.add(Calendar.DAY_OF_MONTH, 1); }
            else if (!o.optBoolean("daily", true) && !o.optString("day").equals(Ui.day(now))) continue;
            if (best == 0 || k.getTimeInMillis() < best) best = k.getTimeInMillis();
        }
        return best;
    }
    private static void next(Context c, JSONObject set) {
        try {
            long at = nextAt(set == null ? last(c).optJSONObject("set") : set, System.currentTimeMillis());
            AlarmManager m = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            PendingIntent p = PendingIntent.getBroadcast(c, 62, new Intent(c, Rx.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            if (at == 0) m.cancel(p); else m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
        } catch (Exception ignored) { }
    }

    public static final class Job extends JobService {
        @Override public boolean onStartJob(JobParameters p) { if (Duty.agent(this)) { Duty.refresh(this, () -> News.check(this, () -> jobFinished(p, false))); return true; } check(this, () -> jobFinished(p, false)); return true; }
        @Override public boolean onStopJob(JobParameters p) { return false; }
    }
    public static final class Rx extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            final PendingResult r = goAsync(); final Runnable done = () -> { try { r.finish(); } catch (Exception ignored) { } }; String k = String.valueOf(i.getAction());
            if (k.equals("Accept") || k.equals("Reject")) answer(c.getApplicationContext(), String.valueOf(i.getStringExtra("id")), String.valueOf(i.getStringExtra("title")), k.equals("Accept"), done); else check(c, done);
        }
    }
}

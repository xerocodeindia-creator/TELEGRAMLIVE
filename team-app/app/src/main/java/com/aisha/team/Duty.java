package com.aisha.team;

import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;

import org.json.JSONObject;

import java.util.Calendar;
import java.util.TimeZone;

/** Ashish Team v6.2 (25 Dec 2026). An agent who works today: his phone rings at the start of the work time until he is in the app, and again
 *  when the app was put away for more than 5 minutes, until the end of the work time. A day off given by the admin stops it. */
public final class Duty {
    static final long LIMIT = 5 * 60000L;
    static volatile boolean front;
    private static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("aisha_team", Context.MODE_PRIVATE); }
    static boolean agent(Context c) { return BuildConfig.IS_AAROHI && !prefs(c).getString("duty_cookie", "").isEmpty(); }

    /** Login: an agent's phone gets his alarm, the admin's phone never has one. */
    static void login(Context c) {
        if (!BuildConfig.IS_AAROHI) return;
        boolean member = Api.hasSession(c) && Api.role(c).equals("member");
        if (!member) { if (Api.hasSession(c)) { prefs(c).edit().remove("duty_cookie").remove("duty").apply(); cancel(c); } return; }
        String now = prefs(c).getString("cookie", "");
        if (!now.equals(prefs(c).getString("duty_cookie", ""))) prefs(c).edit().putString("duty_cookie", now).remove("duty").apply();
    }

    /** The app is on the screen. */
    static void here(Context c) {
        if (!BuildConfig.IS_AAROHI) return;
        login(c);
        if (!Api.hasSession(c)) return; // logged out: he is not in the app yet, the alarm goes on
        boolean first = !front;
        front = true;
        AlarmService.quiet(c);
        if (!agent(c)) return;
        prefs(c).edit().remove("duty_left").apply();
        plan(c);
        if (first) { tell(c, "phone", phone(c)); refresh(c, null); }
    }
    /** The app was put away or the screen went dark: offline at once, and the 5 minutes start. */
    static void left(Context c) {
        if (!front) return;
        front = false;
        if (!agent(c)) return;
        prefs(c).edit().putLong("duty_left", System.currentTimeMillis()).apply();
        plan(c);
    }
    static void gone(Context c) { if (!front && agent(c)) tell(c, "away", true); }
    private static void tell(Context c, String k, Object v) { Api.SEND.execute(() -> { try { Api.quietCall(c, "/api/duty", new JSONObject().put(k, v), 12000); } catch (Exception ignored) { } }); }

    // ---------- the rules (all times India) ----------

    static final class Day { boolean known, on; long start, end; }
    static Day day(JSONObject duty, long now) {
        Day d = new Day();
        JSONObject days = duty == null ? null : duty.optJSONObject("days");
        String k = Ui.day(now);
        d.known = days != null && days.has(k); d.on = d.known && days.optBoolean(k);
        d.start = at(now, duty == null ? "09:30" : duty.optString("from", "09:30")); d.end = at(now, duty == null ? "15:30" : duty.optString("to", "15:30"));
        return d;
    }
    private static long at(long now, String hm) {
        Calendar k = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")); k.setTimeInMillis(now);
        try { k.set(Calendar.HOUR_OF_DAY, Integer.parseInt(hm.substring(0, 2))); k.set(Calendar.MINUTE, Integer.parseInt(hm.substring(3, 5))); } catch (Exception ignored) { }
        k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
        return k.getTimeInMillis();
    }
    /** When it has to ring today: at the start, or 5 minutes after he left. 0 = not today any more. */
    static long due(Day d, long left, boolean front, long now) {
        if (!d.on || front || now >= d.end) return 0;
        long t = left <= d.start ? d.start : left + LIMIT;
        return t >= d.end ? 0 : t;
    }
    static JSONObject saved(Context c) { try { return new JSONObject(prefs(c).getString("duty", "{}")); } catch (Exception e) { return new JSONObject(); } }
    static void keep(Context c, JSONObject j) { if (j != null && j.optJSONObject("days") != null) prefs(c).edit().putString("duty", j.toString()).apply(); }
    /** From the list answer, every few seconds while the app is open. */
    static void fresh(Context c, JSONObject j) { if (j == null || !agent(c)) return; String s = j.toString(); if (s.equals(prefs(c).getString("duty", ""))) return; keep(c, j); plan(c); }

    /** Sets the phone's clock for the next moment that matters. */
    static void plan(Context c) {
        if (!agent(c)) return;
        long now = System.currentTimeMillis(), next;
        Day d = day(saved(c), now);
        long due = due(d, prefs(c).getLong("duty_left", 0), front, now);
        if (due > 0) next = Math.max(due, now + 1000);
        else if (front && d.on && now >= d.start && now < d.end) next = now + 2 * LIMIT; // looks again, in case the phone killed the app without a word
        else if (now < d.start) next = d.start;
        else if (!d.known && now < d.end) next = now + LIMIT; // not known yet if he works today: ask again soon
        else next = day(saved(c), now + 86400000L).start;
        clock(c, next);
    }
    private static PendingIntent pending(Context c) { return PendingIntent.getBroadcast(c, 71, new Intent(c, Rx.class).setAction("duty"), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT); }
    static void clock(Context c, long when) {
        try {
            AlarmManager m = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (Build.VERSION.SDK_INT < 31 || m.canScheduleExactAlarms()) m.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending(c));
            else m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending(c));
        } catch (Exception ignored) { }
    }
    private static void cancel(Context c) { try { ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(pending(c)); } catch (Exception ignored) { } }

    /** Asks the server for today and tomorrow. true = asked, false = no answer. A switched-off ID has no duty. */
    static boolean ask(Context c, int ms) {
        try { keep(c, Api.quietCall(c, "/api/duty", null, ms)); return true; }
        catch (Api.Unauthorized e) { prefs(c).edit().remove("duty").remove("duty_cookie").apply(); return true; }
        catch (Exception e) { return false; }
    }
    static void refresh(Context c, Runnable after) {
        final Context a = c.getApplicationContext();
        if (!agent(a)) { if (after != null) after.run(); return; }
        Api.SEND.execute(() -> { ask(a, 15000); Api.MAIN.post(() -> { plan(a); if (after != null) after.run(); }); });
    }
    static boolean ringNow(Context c) { long now = System.currentTimeMillis(), t = due(day(saved(c), now), prefs(c).getLong("duty_left", 0), front, now); return t > 0 && now >= t - 1500; }

    private static void fired(Context c, Runnable done) {
        if (!agent(c) || front) { plan(c); done.run(); return; }
        // Known duty: the alarm starts first (Android allows that only right now) and asks the server itself before it makes a sound.
        if (ringNow(c)) { ring(c); done.run(); return; }
        Api.SEND.execute(() -> { ask(c, 7000); Api.MAIN.post(() -> { if (ringNow(c)) ring(c); else plan(c); done.run(); }); });
    }
    private static void ring(Context c) {
        try { AlarmService.duty(c); }
        catch (Exception e) { clock(c, System.currentTimeMillis() + 5000); } // not allowed at this moment: the next clock is allowed again
    }

    public static final class Rx extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            final Context a = c.getApplicationContext(); final PendingResult r = goAsync();
            Runnable done = () -> { try { r.finish(); } catch (Exception ignored) { } };
            if (!"duty".equals(i.getAction())) { // phone started or app updated
                Alerts.start(a); if (Alerts.watching(a)) try { AlarmService.watch(a); } catch (Exception ignored) { }
                if (agent(a)) { if (prefs(a).getLong("duty_left", 0) == 0) prefs(a).edit().putLong("duty_left", System.currentTimeMillis()).apply(); refresh(a, done); } else done.run();
                return;
            }
            fired(a, done);
        }
    }

    // ---------- what the phone has to allow ----------

    static boolean notify(Context c) { return ((android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).areNotificationsEnabled(); }
    static boolean exact(Context c) { return Build.VERSION.SDK_INT < 31 || ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).canScheduleExactAlarms(); }
    static boolean battery(Context c) { return ((android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE)).isIgnoringBatteryOptimizations(c.getPackageName()); }
    static boolean full(Context c) { return Build.VERSION.SDK_INT < 34 || ((android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).canUseFullScreenIntent(); }
    static String phone(Context c) { try { return "v=" + BuildConfig.VERSION_NAME + ",n=" + (notify(c) ? 1 : 0) + ",e=" + (exact(c) ? 1 : 0) + ",b=" + (battery(c) ? 1 : 0) + ",f=" + (full(c) ? 1 : 0); } catch (Exception e) { return "v=" + BuildConfig.VERSION_NAME; } }

    /** One question at a time until the phone allows everything the alarm needs (asked again when the app is opened later). */
    static boolean setup(android.app.Activity a) {
        if (!BuildConfig.IS_AAROHI || a.isFinishing()) return false;
        try {
            if (!notify(a)) {
                if (Build.VERSION.SDK_INT >= 33 && !prefs(a).getBoolean("asked_notify", false)) { prefs(a).edit().putBoolean("asked_notify", true).apply(); a.requestPermissions(new String[]{ "android.permission.POST_NOTIFICATIONS" }, 5); return true; }
                return ask(a, "Notification chalu karo", "Alarm ke liye is app ki notification chalu honi chahiye.", new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, a.getPackageName()));
            }
            if (!exact(a)) return ask(a, "Alarm allow karo", "Agle page par \"Alarms & reminders\" chalu karo.", new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + a.getPackageName())));
            if (!battery(a)) return ask(a, "Battery ki rok hatao", "Agle page par Allow dabao, warna phone alarm ko rok sakta hai.\n\nVivo, Oppo, Realme, Redmi ya Xiaomi phone ho to Settings mein is app ka \"Autostart\" bhi chalu karo.", new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + a.getPackageName())));
            if (!full(a)) return ask(a, "Alarm screen allow karo", "Lock screen par alarm dikhane ke liye agle page par allow karo.", new Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + a.getPackageName())));
        } catch (Exception ignored) { }
        return false;
    }
    private static boolean ask(android.app.Activity a, String title, String text, Intent go) {
        new AlertDialog.Builder(a).setTitle(title).setMessage(text).setNegativeButton("Baad mein", null).setPositiveButton("Aage", (d, w) -> { try { a.startActivity(go); } catch (Exception e) { android.widget.Toast.makeText(a, "Settings nahi khuli", android.widget.Toast.LENGTH_LONG).show(); } }).show();
        return true;
    }
}

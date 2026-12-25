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

    // ---------- the sums that stop the alarm (v6.4) ----------

    /** Set when the alarm starts: 3 sums at the start of the day (he has to be awake), 1 after being away. Kept on the phone, so closing or
     *  killing the app is no way around it. */
    static void lock(Context c) {
        if (prefs(c).getInt("sums", 0) > 0) return;
        int n = prefs(c).getLong("duty_left", 0) <= day(saved(c), System.currentTimeMillis()).start ? 3 : 1;
        prefs(c).edit().putInt("sums", n).putInt("sums_all", n).apply();
    }
    static void unlock(Context c) { prefs(c).edit().remove("sums").remove("sums_all").apply(); }
    /** Sums still to do, 0 = none. A day off or the end of the work time also ends them. */
    static int sums(Context c) { if (!BuildConfig.IS_AAROHI) return 0; int n = prefs(c).getInt("sums", 0); if (n == 0) return 0; if (agent(c) && ringNow(c)) return n; unlock(c); return 0; }
    static int allSums(Context c) { return Math.max(1, prefs(c).getInt("sums_all", 1)); }
    /** Right: one less. Wrong: all from the start again. */
    static int answered(Context c, boolean right) { int n = right ? Math.max(0, prefs(c).getInt("sums", 0) - 1) : allSums(c); prefs(c).edit().putInt("sums", n).apply(); return n; }
    /** All right and logged in: silence now; he has 5 minutes to be in the app. Logged out: it rings until the login. */
    static boolean solved(Context c) {
        if (!Api.hasSession(c)) return false;
        prefs(c).edit().putLong("duty_left", System.currentTimeMillis()).apply(); unlock(c);
        AlarmService.quiet(c); plan(c);
        return true;
    }
    /** An easy sum: { text, answer }. */
    static String[] sum(java.util.Random r) {
        if (r.nextInt(3) == 0) { int a = 1 + r.nextInt(10), b = new int[]{ 2, 5, 10 }[r.nextInt(3)]; return new String[]{ a + " × " + b, String.valueOf(a * b) }; }
        int a = 1 + r.nextInt(10), b = 1 + r.nextInt(10); return new String[]{ a + " + " + b, String.valueOf(a + b) };
    }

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
                if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) Updater.updated(a);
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
}

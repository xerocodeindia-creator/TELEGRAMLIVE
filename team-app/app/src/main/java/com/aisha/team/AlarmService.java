package com.aisha.team;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

import org.json.JSONObject;

/** Ashish Team v6.2 (25 Dec 2026). Agent: rings until he is in the app (or has the day off, or the work time is over).
 *  Admin: stays connected to the server, so an urgent alert (wallet empty) rings at once, for up to 3 minutes or until he stops it. */
public final class AlarmService extends Service {
    static volatile AlarmService live;
    private static final int KEEP = 71, LOUD = 72;
    private MediaPlayer player; private PowerManager.WakeLock wake; private boolean duty, ringing; private Thread watcher; private String title = "", text = "";
    private long since;

    static void duty(Context c) { go(c, "duty"); }
    static void watch(Context c) { go(c, "watch"); }
    private static void go(Context c, String mode) { Intent i = new Intent(c, AlarmService.class).putExtra("mode", mode); if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); }
    /** He is in the app: silence. */
    static void quiet(Context c) { sp(c).edit().remove("hold").apply(); AlarmService s = live; if (s != null) Api.MAIN.post(() -> { s.silence(); if (s.duty) s.end(); }); }
    // v7.2 (26 Dec 2026): an alarm that nobody can stop: it rings until the admin is logged in and in the app (OpenAI credit is over).
    private static android.content.SharedPreferences sp(Context c) { return c.getSharedPreferences("aisha_team", MODE_PRIVATE); }
    static boolean holding(Context c) { return sp(c).contains("hold"); }
    static void hold(Context c, JSONObject o) {
        if (Duty.front || !Alerts.watching(c)) return;
        sp(c).edit().putString("hold", o.toString()).apply();
        AlarmService s = live;
        if (s == null) try { watch(c); } catch (Exception ignored) { } // not allowed at this moment: the next look starts it
        else Api.MAIN.post(s::loud);
    }
    private void loud() {
        if (duty || !holding(this)) return;
        if (Duty.front) { sp(this).edit().remove("hold").apply(); return; }
        try { JSONObject o = new JSONObject(sp(this).getString("hold", "{}")); title = o.optString("title"); text = o.optString("text"); } catch (Exception ignored) { }
        shout();
    }
    static void stopWatch() { AlarmService s = live; if (s != null && !s.duty) Api.MAIN.post(s::end); }
    static String[] words() { AlarmService s = live; if (s == null || !s.ringing) return null; if (s.duty) s.name(); return new String[]{ s.title, s.text, s.duty ? "duty" : holding(s) ? "hold" : "" }; }
    private void name() { boolean n = Duty.netAlarm(this); title = n ? "No internet!" : "Duty time!"; text = n ? "Turn on mobile data or Wi-Fi. The alarm stops when you are online." : "Solve the sum to stop the alarm."; }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int f, int id) {
        live = this;
        String mode = i == null ? (Duty.agent(this) ? "duty" : "watch") : String.valueOf(i.getStringExtra("mode"));
        channels();
        if (mode.equals("duty")) {
            name();
            if (!hold(note(false), true)) { stopSelf(); return START_NOT_STICKY; }
            if (duty) return START_REDELIVER_INTENT;
            duty = true;
            wake(6 * 3600000L);
            // First the server (day off given a minute ago?), at most 6 seconds; without an answer it rings.
            Api.SEND.execute(() -> { Duty.ask(this, 6000); Api.MAIN.post(() -> { if (live != this) return; if (!Duty.ringNow(this)) { end(); return; } if (Duty.front) Duty.netRing(this); else if (!Duty.netAlarm(this)) Duty.lock(this);
                name(); ring(); hold(note(true), true); Api.MAIN.postDelayed(look, pause());
                if (Duty.front) try { startActivity(new Intent(this, AlarmActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { } }); });
            return START_REDELIVER_INTENT;
        }
        if (!hold(note(false), false)) { stopSelf(); return START_NOT_STICKY; }
        if (watcher == null) { since = getSharedPreferences("aisha_team", MODE_PRIVATE).getLong("alerts_shown", 0); watcher = new Thread(this::listen, "alerts"); watcher.start(); }
        if (holding(this) && !ringing) loud(); // also after a restart of the phone
        return START_STICKY;
    }
    private boolean hold(Notification n, boolean sound) {
        try { if (Build.VERSION.SDK_INT >= 30) startForeground(KEEP, n, sound ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK : ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(KEEP, n); return true; }
        catch (Exception e) { return false; }
    }

    // ---------- agent ----------

    /** Every 20 seconds while ringing: day off? work time over? in a phone call? */
    private final Runnable look = new Runnable() { public void run() {
        if (live != AlarmService.this || !duty) return;
        Api.SEND.execute(() -> { Duty.ask(AlarmService.this, 12000); Api.MAIN.post(() -> {
            if (live != AlarmService.this || !duty) return;
            if (!Duty.ringNow(AlarmService.this)) { end(); return; }
            ring(); Api.MAIN.postDelayed(look, pause());
        }); });
    } };
    private long pause() { return Duty.netAlarm(this) ? 4000 : 20000; }
    private void end() { silence(); Api.MAIN.removeCallbacks(look); live = null; if (duty) { if (Duty.netAlarm(this)) Duty.netBack(this); Duty.sums(this); Duty.plan(this); } duty = false; try { stopForeground(true); } catch (Exception ignored) { } stopSelf(); }

    // ---------- admin ----------

    private void listen() {
        int bad = 0;
        while (live == this && !duty) {
            if (holding(this) && !Api.hasSession(this)) { try { Thread.sleep(5000); } catch (InterruptedException x) { return; } continue; } // logged out: it rings until the login
            if (!Alerts.watching(this)) { Api.MAIN.post(this::end); return; }
            try {
                JSONObject j = Api.quietCall(this, "/api/admin/alerts?wait=45&since=" + since, null, 65000);
                bad = 0;
                org.json.JSONArray log = j.optJSONArray("log"); JSONObject loud = null; long top = since;
                for (int k = log == null ? -1 : log.length() - 1; k >= 0; k--) { JSONObject o = log.optJSONObject(k); long t = o.optLong("t"); top = Math.max(top, t); if (t > since && o.optBoolean("loud") && (!o.optBoolean("hold") || Duty.front) && System.currentTimeMillis() - t < 10 * 60000L) loud = o; }
                since = top; final JSONObject l = loud;
                Api.MAIN.post(() -> { Alerts.got(this, j); if (l != null && !Duty.front) { title = l.optString("title"); text = l.optString("text"); shout(); } else if (l != null) { title = l.optString("title"); text = l.optString("text"); ring(); Api.MAIN.postDelayed(enough, 8000); } });
            } catch (Api.Unauthorized e) { if (holding(this)) { try { Thread.sleep(5000); } catch (InterruptedException x) { return; } continue; } Api.MAIN.post(this::end); return; }
            catch (Exception e) { bad++; try { Thread.sleep(Math.min(60000, 3000L * bad)); } catch (InterruptedException x) { return; } }
        }
    }
    private final Runnable enough = () -> { if (duty || !holding(this)) silence(); };
    private void shout() {
        wake(4 * 60000L); ring();
        try { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(LOUD, note(true)); } catch (Exception ignored) { }
        Api.MAIN.removeCallbacks(enough); if (!holding(this)) Api.MAIN.postDelayed(enough, 3 * 60000L);
    }

    // ---------- sound ----------

    /** Every 3 seconds: louder again if somebody turned it down, back after a call. */
    private final Runnable keepLoud = new Runnable() { public void run() { if (!ringing) return; if (!duty && holding(AlarmService.this)) wake(4 * 60000L); ring(); } };
    private void ring() {
        ringing = true;
        Api.MAIN.removeCallbacks(keepLoud); Api.MAIN.postDelayed(keepLoud, 3000);
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        // In a phone or WhatsApp call: no noise into the call, it comes back a few seconds after it.
        if (am != null && (am.getMode() == AudioManager.MODE_IN_CALL || am.getMode() == AudioManager.MODE_IN_COMMUNICATION)) { mute(); return; }
        try { int max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM), want = Math.round(max * 0.8f); if (am.getStreamVolume(AudioManager.STREAM_ALARM) < want) am.setStreamVolume(AudioManager.STREAM_ALARM, want, 0); } catch (Exception ignored) { }
        try { if (player != null && player.isPlaying()) return; } catch (Exception ignored) { }
        mute();
        for (int type : new int[]{ RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION }) {
            Uri u = RingtoneManager.getDefaultUri(type);
            if (u == null) continue;
            MediaPlayer p = new MediaPlayer();
            try {
                p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                p.setDataSource(this, u); p.setLooping(true); p.prepare(); p.start(); player = p; break;
            } catch (Exception e) { p.release(); }
        }
        try {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE); long[] w = { 0, 700, 500 };
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(w, 0), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()); else v.vibrate(w, 0);
        } catch (Exception ignored) { }
    }
    private void mute() {
        if (player != null) { try { player.stop(); } catch (Exception ignored) { } player.release(); player = null; }
        try { ((Vibrator) getSystemService(VIBRATOR_SERVICE)).cancel(); } catch (Exception ignored) { }
    }
    void silence() {
        ringing = false; mute(); Api.MAIN.removeCallbacks(enough); Api.MAIN.removeCallbacks(keepLoud);
        try { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(LOUD); } catch (Exception ignored) { }
        if (wake != null && wake.isHeld()) try { wake.release(); } catch (Exception ignored) { }
        AlarmActivity.close();
    }
    private void wake(long ms) { try { if (wake == null) { wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "team:alarm"); wake.setReferenceCounted(false); } wake.acquire(ms); } catch (Exception ignored) { } }

    private void channels() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager m = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel a = new NotificationChannel("alarm", "Alarm", NotificationManager.IMPORTANCE_HIGH); a.setSound(null, null); a.setBypassDnd(true); a.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC); m.createNotificationChannel(a);
        m.createNotificationChannel(new NotificationChannel("watch", "Alerts on", NotificationManager.IMPORTANCE_MIN));
    }
    private Notification note(boolean loud) {
        int ic = getResources().getIdentifier(loud ? "ic_alarm" : "ic_bell", "drawable", getPackageName()), fl = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, loud ? "alarm" : "watch") : new Notification.Builder(this).setPriority(loud ? Notification.PRIORITY_MAX : Notification.PRIORITY_MIN);
        b.setSmallIcon(ic != 0 ? ic : android.R.drawable.ic_popup_reminder).setColor(Glass.ACCENT).setOngoing(true).setContentTitle(loud ? title : "Alerts are on").setContentText(loud ? text : "Rings at once for urgent alerts")
            .setContentIntent(PendingIntent.getActivity(this, loud && duty ? 3 : 1, new Intent(this, loud && duty ? AlarmActivity.class : ListActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), fl));
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if (loud) b.setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setStyle(new Notification.BigTextStyle().bigText(text))
            .setFullScreenIntent(PendingIntent.getActivity(this, 2, new Intent(this, AlarmActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), fl), true);
        return b.build();
    }
    @Override public void onDestroy() { if (live == this) live = null; ringing = false; Api.MAIN.removeCallbacks(keepLoud); mute(); if (wake != null && wake.isHeld()) try { wake.release(); } catch (Exception ignored) { } super.onDestroy(); }
}

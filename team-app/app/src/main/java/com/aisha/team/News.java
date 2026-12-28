package com.aisha.team;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** ASHISH TEAM v7.8 (29 Dec 2026), agents only: while the app is closed, a message of one of his clients in Activate or Payment pops up on
 *  the phone with its text; a tap opens that chat. The server decides what counts (Done and Not interested never come). */
public final class News extends Service {
    static volatile News live;
    private static final String CH = "client_messages", STAY = "client_messages_on", TAG = "client";
    private static final int KEEP = 81;
    /** The last time the server answered here. */
    static volatile long heard;
    private Thread thread; private volatile HttpURLConnection[] line; private volatile boolean sleeping; private PowerManager.WakeLock wake;
    private ConnectivityManager.NetworkCallback net; private Network last;

    private static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("aisha_team", MODE_PRIVATE); }
    private static NotificationManager nm(Context c) { return (NotificationManager) c.getApplicationContext().getSystemService(NOTIFICATION_SERVICE); }
    /** An agent who is logged in. Never the admin; a practice login is refused by the server once and then not asked again. */
    static boolean on(Context c) { return BuildConfig.IS_AAROHI && Api.hasSession(c) && Api.role(c).equals("member") && !prefs(c).getString("news_no", "").equals(prefs(c).getString("cookie", "")); }

    static void start(Context c) {
        if (!BuildConfig.IS_AAROHI) return;
        if (!on(c)) { if (live != null) stop(c); return; }
        if (live != null) return;
        try { Intent i = new Intent(c, News.class); if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); } catch (Exception ignored) { } // not allowed right now: the next look starts it
    }
    /** Logged out: nothing of the clients stays on the screen. */
    static void stop(Context c) {
        News s = live; if (s != null) Api.MAIN.post(s::end);
        synchronized (News.class) { talk.clear(); }
        try { prefs(c).edit().remove("news_cur").apply(); for (StatusBarNotification n : nm(c).getActiveNotifications()) if (TAG.equals(n.getTag())) nm(c).cancel(TAG, n.getId()); } catch (Exception ignored) { }
    }

    // ---------- the service ----------

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int f, int id) {
        try {
            if (Build.VERSION.SDK_INT >= 26) { NotificationChannel ch = new NotificationChannel(STAY, "Waiting for messages", NotificationManager.IMPORTANCE_MIN); ch.setShowBadge(false); nm(this).createNotificationChannel(ch); }
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, STAY) : new Notification.Builder(this).setPriority(Notification.PRIORITY_MIN);
            b.setSmallIcon(icon(this)).setColor(Glass.ACCENT).setOngoing(true).setShowWhen(false).setContentTitle("Client messages are on").setContentText("You see it here when a client writes")
                .setContentIntent(PendingIntent.getActivity(this, 81, new Intent(this, ListActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            if (Build.VERSION.SDK_INT >= 29) startForeground(KEEP, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(KEEP, b.build());
        } catch (Exception e) { stopSelf(); return START_NOT_STICKY; }
        if (!on(this)) { end(); return START_NOT_STICKY; }
        live = this;
        if (thread == null) { thread = new Thread(this::listen, "news"); thread.start(); network(true); }
        return START_STICKY;
    }
    private void end() {
        if (live == this) live = null;
        network(false); cut();
        try { stopForeground(true); } catch (Exception ignored) { }
        stopSelf();
    }
    /** Swiped away: some phones also stop the service then; a clock a few seconds later starts it again. */
    @Override public void onTaskRemoved(Intent i) { again(); }
    @Override public void onDestroy() {
        boolean wanted = live == this;
        if (wanted) live = null;
        network(false); cut();
        if (wake != null && wake.isHeld()) try { wake.release(); } catch (Exception ignored) { }
        if (wanted) again();
        super.onDestroy();
    }
    private void again() {
        if (!on(this)) return;
        try { ((AlarmManager) getSystemService(ALARM_SERVICE)).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 4000, PendingIntent.getBroadcast(this, 82, new Intent(this, Rx.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)); } catch (Exception ignored) { }
    }
    public static final class Rx extends BroadcastReceiver { @Override public void onReceive(Context c, Intent i) { start(c.getApplicationContext()); } }

    private void cut() { HttpURLConnection[] l = line; Thread t = thread; if (l != null && l[0] != null) { final HttpURLConnection h = l[0]; Api.DISK.execute(() -> { try { h.disconnect(); } catch (Exception ignored) { } }); } if (sleeping && t != null) t.interrupt(); }
    /** From Wi-Fi to mobile data or back after no network: the old line is dead, ask again at once. */
    private void network(boolean want) {
        if (Build.VERSION.SDK_INT < 24) return;
        try {
            ConnectivityManager m = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (!want) { if (net != null) m.unregisterNetworkCallback(net); net = null; return; }
            if (net != null) return;
            net = new ConnectivityManager.NetworkCallback() { private boolean lost;
                @Override public void onAvailable(Network n) { boolean other = lost || last != null && !last.equals(n); last = n; lost = false; if (other) cut(); }
                @Override public void onLost(Network n) { lost = true; }
            };
            m.registerDefaultNetworkCallback(net);
        } catch (Exception ignored) { net = null; }
    }
    private void awake() { try { if (wake == null) { wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "team:news"); wake.setReferenceCounted(false); } wake.acquire(6000); } catch (Exception ignored) { } }

    private void listen() {
        int bad = 0;
        while (live == this) {
            if (!on(this)) { Api.MAIN.post(this::end); return; }
            long rest = 0;
            try { HttpURLConnection[] l = new HttpURLConnection[1]; line = l; ask(this, 45, l); bad = 0; awake(); }
            catch (Api.Unauthorized e) { Api.MAIN.post(this::end); return; } // the app itself asks for the login
            catch (Exception e) { if (!on(this)) continue; rest = Math.min(60000, 3000L * ++bad); }
            line = null;
            if (rest > 0) { sleeping = true; try { Thread.sleep(rest); } catch (InterruptedException e) { bad = 0; } sleeping = false; }
        }
    }

    // ---------- asking ----------

    private static void ask(Context c, int wait, HttpURLConnection[] l) throws Exception {
        String cur = prefs(c).getString("news_cur", ""), me = prefs(c).getString("cookie", "");
        JSONObject j;
        try { j = Api.quietCall(c, "/api/news?wait=" + wait + "&cur=" + Api.enc(cur), null, (wait + 20) * 1000, l); }
        catch (Exception e) { String m = String.valueOf(e.getMessage()); if (m.equals("Server 400") || m.equals("Server 403") || m.equals("Server 404")) prefs(c).edit().putString("news_no", me).apply(); throw e; }
        heard = System.currentTimeMillis();
        synchronized (News.class) {
            if (!on(c) || !prefs(c).getString("cookie", "").equals(me) || !prefs(c).getString("news_cur", "").equals(cur)) return; // logged out, or somebody else asked meanwhile
            prefs(c).edit().putString("news_cur", j.optString("cur")).commit();
            got(c, j);
        }
    }
    /** Every 15 minutes (Alerts.Job): is the line still there? If not, one look now. */
    static void check(Context c0, Runnable after) {
        final Context c = c0.getApplicationContext();
        if (!on(c)) { after.run(); return; }
        News s = live;
        if (s != null && System.currentTimeMillis() - heard < 3 * 60000L) { after.run(); return; }
        if (s != null) s.cut(); else start(c);
        Api.SEND.execute(() -> { try { ask(c, 0, null); } catch (Exception ignored) { } Api.MAIN.post(after); });
    }

    // ---------- showing ----------

    /** What is written in each notification. */
    private static final Map<String, List<JSONObject>> talk = new HashMap<>();
    static synchronized void got(Context c, JSONObject j) {
        JSONArray l = j.optJSONArray("chats");
        if (l == null || Duty.front) return; // he is in the app and sees his list
        for (int i = 0; i < l.length(); i++) try { show(c, l.getJSONObject(i)); } catch (Exception ignored) { }
    }
    private static int icon(Context c) { int ic = c.getResources().getIdentifier("ic_chat", "drawable", c.getPackageName()); return ic != 0 ? ic : android.R.drawable.ic_dialog_email; }
    private static void show(Context c, JSONObject u) {
        String id = u.optString("id"), name = u.optString("name").trim(); if (name.isEmpty()) name = "Client";
        List<JSONObject> t = talk.get(id); if (t == null) talk.put(id, t = new ArrayList<>());
        JSONArray items = u.optJSONArray("items"); boolean fresh = false;
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject o = items.optJSONObject(i); boolean have = false;
            for (JSONObject x : t) if (x.optLong("id") == o.optLong("id")) have = true;
            if (!have) { t.add(o); fresh = true; }
        }
        if (!fresh) return;
        while (t.size() > 6) t.remove(0);
        NotificationManager m = nm(c);
        if (Build.VERSION.SDK_INT >= 26) { NotificationChannel ch = new NotificationChannel(CH, "Client messages", NotificationManager.IMPORTANCE_HIGH); ch.setDescription("Activate and Payment"); ch.enableVibration(true); m.createNotificationChannel(ch); }
        boolean paid = u.optString("tradeStatus").equals("payment_sent");
        Notification.MessagingStyle st = new Notification.MessagingStyle("You");
        for (JSONObject o : t) { long at = Ui.parse(o.optString("time")); st.addMessage(o.optString("text"), at > 0 ? at : System.currentTimeMillis(), name); }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c).setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        b.setSmallIcon(icon(c)).setColor(Glass.ACCENT).setContentTitle(name).setContentText(t.get(t.size() - 1).optString("text")).setSubText(paid ? "Payment" : "Activate").setStyle(st)
            .setCategory(Notification.CATEGORY_MESSAGE).setAutoCancel(true).setShowWhen(true).setWhen(System.currentTimeMillis()).setContentIntent(open(c, u, name));
        m.notify(TAG, id.hashCode(), b.build());
    }
    /** The chat, with the list behind it. */
    private static PendingIntent open(Context c, JSONObject u, String name) {
        JSONArray a = u.optJSONArray("apps"); List<String> apps = new ArrayList<>(); for (int i = 0; a != null && i < a.length(); i++) apps.add(a.optString(i));
        JSONObject tr = u.optJSONObject("trades");
        Intent chat = new Intent(c, ChatActivity.class).putExtra("id", u.optString("id")).putExtra("name", name).putExtra("phone", u.optString("phone")).putExtra("apps", TextUtils.join(" · ", apps))
            .putExtra("tradeStatus", u.optString("tradeStatus")).putExtra("tradeBy", u.optString("tradeStatusBy")).putExtra("tradeAt", Ui.parse(u.optString("tradeStatusAt"))).putExtra("tradeCampaign", u.optString("tradeCampaign")).putExtra("trades", tr == null ? "" : tr.toString());
        return PendingIntent.getActivities(c, u.optString("id").hashCode(), new Intent[]{ new Intent(c, ListActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), chat }, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** The chat is open: its notification goes. */
    static synchronized void clear(Context c, String id) { if (id == null) return; talk.remove(id); try { nm(c).cancel(TAG, id.hashCode()); } catch (Exception ignored) { } }
    /** His list was read: notifications of chats that are answered, finished or given to somebody else go. */
    static synchronized void tidy(Context c, List<ListActivity.User> l) {
        if (talk.isEmpty()) return;
        Map<String, ListActivity.User> by = new HashMap<>(); for (ListActivity.User u : l) by.put(u.id, u);
        for (String id : new ArrayList<>(talk.keySet())) { ListActivity.User u = by.get(id); if (u == null || u.unread == 0 || !(u.tradeStatus.isEmpty() || u.tradeStatus.equals("payment_sent"))) clear(c, id); }
    }
}

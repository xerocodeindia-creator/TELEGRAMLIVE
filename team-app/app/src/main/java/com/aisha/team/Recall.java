package com.aisha.team;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/** v8.6, telecallers: a notification at the time a person asked to be called again. The times come with every look at the list. */
public final class Recall extends BroadcastReceiver {
    private static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("aisha_team", Context.MODE_PRIVATE); }
    /** null = logged out: nothing rings any more. */
    static void plan(Context c, JSONArray l) { prefs(c).edit().putString("recall", l == null ? "" : l.toString()).apply(); plan(c); }
    static void plan(Context c) {
        try {
            AlarmManager m = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE); PendingIntent p = PendingIntent.getBroadcast(c, 91, new Intent(c, Recall.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            String s = prefs(c).getString("recall", ""); long next = 0; JSONArray l = s.isEmpty() ? new JSONArray() : new JSONArray(s); for (int i = 0; i < l.length(); i++) { long t = l.getJSONObject(i).optLong("t"); if (next == 0 || t < next) next = t; }
            if (next == 0) { m.cancel(p); return; } if (Duty.exact(c)) m.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, p); else m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, p);
        } catch (Exception ignored) { }
    }
    @Override public void onReceive(Context c, Intent i) {
        if (!Api.hasSession(c) || !Api.isCaller(c)) return;
        try { JSONArray l = new JSONArray(prefs(c).getString("recall", "[]")), rest = new JSONArray(); long now = System.currentTimeMillis();
            for (int k = 0; k < l.length(); k++) { JSONObject o = l.getJSONObject(k); if (o.optLong("t") <= now + 1000) Alerts.tell(c, "recall:" + o.optString("id"), "Call " + (o.optString("name").isEmpty() ? "back" : o.optString("name")) + " now", "You promised to call at " + Ui.time(o.optLong("t")) + ". Tap to open your list."); else rest.put(o); }
            plan(c, rest);
        } catch (Exception ignored) { }
    }
}

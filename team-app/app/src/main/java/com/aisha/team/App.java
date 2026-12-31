package com.aisha.team;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

/** Ashish Team v6.2 (25 Dec 2026): knows when the app is on the screen and when it was put away (only this flavor uses it). */
public final class App extends Application implements Application.ActivityLifecycleCallbacks {
    private int shown;
    private final Runnable away = () -> { if (shown == 0) Duty.gone(this); }; // a moment later: turning the phone is not going away
    @Override public void onCreate() { super.onCreate(); Skin.load(this); registerActivityLifecycleCallbacks(this); }
    /** The alarm itself and the login page are not "in the app". */
    private static boolean counts(Activity a) { return !(a instanceof AlarmActivity) && !(a instanceof LoginActivity) && !(a instanceof SetupActivity); }
    /** v6.3: without every permission nothing of the app opens, not even the login. */
    private static boolean gate(Activity a) {
        if (a instanceof SetupActivity || a instanceof AlarmActivity || a.isFinishing()) return false;
        if (SetupActivity.ready(a)) {
            // v6.4: while the alarm wants its sums, the app opens only behind them.
            if (Duty.sums(a) == 0 && Duty.netAlarm(a) && Duty.offline(a) && AlarmService.words() != null) { a.startActivity(new android.content.Intent(a, AlarmActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); return true; } // v6.8: rings until the internet is back
            if (Duty.sums(a) == 0) return false;
            a.startActivity(new android.content.Intent(a, AlarmActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); a.finish();
            return true;
        }
        a.startActivity(new android.content.Intent(a, SetupActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
        a.finish();
        return true;
    }
    @Override public void onActivityStarted(Activity a) { if (!counts(a)) return; shown++; Api.MAIN.removeCallbacks(away); if (SetupActivity.ready(a) && Duty.sums(this) == 0) Duty.here(this); }
    @Override public void onActivityStopped(Activity a) { if (!counts(a)) return; shown = Math.max(0, shown - 1); if (shown == 0) { Duty.left(this); Api.MAIN.removeCallbacks(away); Api.MAIN.postDelayed(away, 1200); } }
    @Override public void onActivityCreated(Activity a, Bundle b) { Skin.dress(a); }
    @Override public void onActivityResumed(Activity a) { if (!gate(a) && !Skin.again(a)) Updater.look(a); }
    @Override public void onActivityPaused(Activity a) { Updater.gone(a); }
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
    @Override public void onActivityDestroyed(Activity a) { }
}

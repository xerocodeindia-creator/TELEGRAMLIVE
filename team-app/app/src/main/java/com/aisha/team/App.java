package com.aisha.team;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

/** Ashish Team v6.2 (25 Dec 2026): knows when the app is on the screen and when it was put away (only this flavor uses it). */
public final class App extends Application implements Application.ActivityLifecycleCallbacks {
    private int shown;
    private final Runnable away = () -> { if (shown == 0) Duty.gone(this); }; // a moment later: turning the phone is not going away
    @Override public void onCreate() { super.onCreate(); registerActivityLifecycleCallbacks(this); }
    /** The alarm itself and the login page are not "in the app". */
    private static boolean counts(Activity a) { return !(a instanceof AlarmActivity) && !(a instanceof LoginActivity); }
    @Override public void onActivityStarted(Activity a) { if (!counts(a)) return; shown++; Api.MAIN.removeCallbacks(away); Duty.here(this); }
    @Override public void onActivityStopped(Activity a) { if (!counts(a)) return; shown = Math.max(0, shown - 1); if (shown == 0) { Duty.left(this); Api.MAIN.removeCallbacks(away); Api.MAIN.postDelayed(away, 1200); } }
    @Override public void onActivityCreated(Activity a, Bundle b) { }
    @Override public void onActivityResumed(Activity a) { }
    @Override public void onActivityPaused(Activity a) { }
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
    @Override public void onActivityDestroyed(Activity a) { }
}

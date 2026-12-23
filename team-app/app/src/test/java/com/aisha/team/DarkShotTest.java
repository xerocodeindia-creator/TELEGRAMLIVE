package com.aisha.team;

import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;

import java.io.FileOutputStream;

/** Team Dhruv v2.7 (24 Dec 2026): screenshots of the dark admin screens. Runs only with -Ddarkshots=<folder>. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w411dp-h891dp-xxhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DarkShotTest {
    private FakeServer server;
    @Before public void setUp() throws Exception { server = new FakeServer(); Api.BASE = server.base(); }
    @After public void tearDown() { server.stop(); }

    private static void idle(long ms) throws Exception { long end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(40); } }

    private static void draw(View v, int w, int h, String file) throws Exception {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), h > 0 ? View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY) : View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int hh = h > 0 ? h : v.getMeasuredHeight();
        v.layout(0, 0, w, hh);
        Bitmap b = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b); c.drawColor(0xFF000000); v.draw(c);
        try (FileOutputStream o = new FileOutputStream(file)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void adminScreens() throws Exception {
        String dir = System.getProperty("darkshots");
        Assume.assumeTrue(dir != null && !dir.isEmpty() && !BuildConfig.IS_AAROHI);
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("cookie", FakeServer.TOKEN).putString("role", "master").putInt("auth_v", Api.AUTH_V).apply();
        View a = Robolectric.buildActivity(AdminActivity.class).setup().get().getWindow().getDecorView();
        idle(6000);
        View content = ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0);
        draw(content, 1233, 2673, dir + "/admin.png");
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<>(); q.add(content); android.widget.ScrollView sv = null;
        while (!q.isEmpty()) { View x = q.poll(); if (x instanceof android.widget.ScrollView) { sv = (android.widget.ScrollView) x; break; } if (x instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) x).getChildCount(); i++) q.add(((ViewGroup) x).getChildAt(i)); }
        draw(sv.getChildAt(0), 1233, 0, dir + "/admin_full.png");

        Intent li = new Intent(ctx, AdminListActivity.class).putExtra("key", "task:1").putExtra("title", "Task 1").putExtra("range", "yesterday").putExtra("count", 2);
        View l = Robolectric.buildActivity(AdminListActivity.class, li).setup().get().getWindow().getDecorView();
        idle(4000);
        draw(((ViewGroup) l.findViewById(android.R.id.content)).getChildAt(0), 1233, 2673, dir + "/list.png");
    }
}

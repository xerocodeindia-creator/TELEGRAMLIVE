package com.aisha.team;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ashish Team v6.0 (25 Dec 2026): soft movement (screen change, numbers), the Refresh button and profile photos. */
final class Fx {
    private static int anim(Context c, String n) { return c.getResources().getIdentifier(n, "anim", c.getPackageName()); }
    /** Soft slide when a screen opens / closes. */
    static void in(Activity a) { int i = anim(a, "soft_in"), s = anim(a, "soft_stay"); if (i != 0) a.overridePendingTransition(i, s); }
    static void out(Activity a) { int o = anim(a, "soft_out"), s = anim(a, "soft_stay"); if (o != 0) a.overridePendingTransition(s, o); }

    static void spin(View v) {
        v.animate().cancel();
        ValueAnimator old = (ValueAnimator) v.getTag();
        if (old != null) old.cancel();
        ValueAnimator a = ValueAnimator.ofFloat(0, 360);
        a.setDuration(900); a.setRepeatCount(40); a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(x -> v.setRotation((float) x.getAnimatedValue()));
        v.setTag(a); a.start();
    }
    static void stop(View v) { ValueAnimator a = (ValueAnimator) v.getTag(); if (a != null) { a.cancel(); v.setTag(null); } v.animate().rotation(0).setDuration(150).start(); }

    /** The number counts up softly to its new value. */
    static void count(TextView t, int from, int to) {
        if (from == to || from < 0) { t.setText(String.format(java.util.Locale.US, "%,d", to)); return; }
        ValueAnimator a = ValueAnimator.ofInt(from, to);
        a.setDuration(700); a.setInterpolator(new DecelerateInterpolator());
        a.addUpdateListener(x -> t.setText(String.format(java.util.Locale.US, "%,d", (int) x.getAnimatedValue())));
        a.start();
    }

    /** Big Refresh button: the arrow turns while loading, then "Updated ✓" for a moment. */
    static final class Refresh extends LinearLayout {
        final ImageView icon; final TextView label; private boolean busy;
        Refresh(Context c, int color, Runnable go) {
            super(c);
            setGravity(Gravity.CENTER);
            setPadding(Ui.dp(c, 14), Ui.dp(c, 11), Ui.dp(c, 16), Ui.dp(c, 11));
            setBackground(Ui.round(color, Ui.dp(c, 22)));
            icon = Glass.icon(c, "refresh", 0xFFFFFFFF, 20);
            label = Ui.text(c, "Refresh", 15, 0xFFFFFFFF, true); label.setPadding(Ui.dp(c, 7), 0, 0, 0); label.setSingleLine(true);
            addView(icon); addView(label);
            setContentDescription("Refresh");
            setOnClickListener(v -> { if (busy) return; busy = true; label.setText("Refresh"); spin(icon); go.run(); });
        }
        void done(boolean ok) {
            if (!busy) return; busy = false;
            Fx.stop(icon); label.setText(ok ? "Updated ✓" : "Try again");
            postDelayed(() -> { if (!busy) label.setText("Refresh"); }, 1500);
        }
    }

    // ---------- profile photos ----------

    static final String ADMIN = "@admin"; // the admin's own photo, never mixed up with a member of the same name
    private static Map<String, String> versions; // name in small letters → version
    private static final Map<String, Bitmap> ROUND = new HashMap<>();
    private static final Map<String, List<ImageView>> WAIT = new HashMap<>();
    static String key(String name) { return name.replaceAll("\\s+", " ").trim().toLowerCase(java.util.Locale.ROOT); }
    static String mine(Context c) { return Api.isMaster(c) ? ADMIN : Api.memberName(c); }

    static void versions(Context c, JSONObject o) {
        if (o == null) return;
        Map<String, String> m = new HashMap<>();
        for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) { String k = it.next(); m.put(k, o.optString(k)); }
        versions = m;
        c.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("photos", o.toString()).apply();
    }
    private static String version(Context c, String name) {
        if (versions == null) { versions = new HashMap<>(); try { versions(c, new JSONObject(c.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).getString("photos", "{}"))); } catch (Exception ignored) { } }
        return versions.get(key(name));
    }

    /** Round picture of a person: his photo when he has set one, else his letters. */
    static FrameLayout avatar(Context c, String who, String letters, int sizeDp) {
        FrameLayout f = new FrameLayout(c);
        int s = Ui.dp(c, sizeDp);
        f.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        TextView t = Ui.text(c, Ui.initials(letters), sizeDp * 0.36f, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(false);
        t.setBackground(Ui.vgrad(c, 0xFF3B82FF, 0xFF1D4ED8, 0, sizeDp / 2f));
        f.addView(t, new FrameLayout.LayoutParams(-1, -1));
        String v = version(c, who);
        if (v == null) return f;
        ImageView i = new ImageView(c);
        f.addView(i, new FrameLayout.LayoutParams(-1, -1));
        String k = key(who) + "-" + v;
        Bitmap hit = ROUND.get(k);
        if (hit != null) { i.setImageBitmap(hit); return f; }
        List<ImageView> l = WAIT.get(k);
        if (l != null) { l.add(i); return f; }
        l = new ArrayList<>(); l.add(i); WAIT.put(k, l);
        final Context app = c.getApplicationContext();
        Api.IMG.execute(() -> {
            Bitmap b = null;
            try {
                java.io.File file = new java.io.File(new java.io.File(app.getFilesDir(), "dp"), Integer.toHexString(k.hashCode()) + ".jpg");
                byte[] raw;
                if (file.exists()) raw = java.nio.file.Files.readAllBytes(file.toPath());
                else { raw = Api.bytes(app, "/api/photo?name=" + Api.enc(who)); if (raw != null) { file.getParentFile().mkdirs(); try (java.io.FileOutputStream o = new java.io.FileOutputStream(file)) { o.write(raw); } } }
                if (raw != null) b = round(BitmapFactory.decodeByteArray(raw, 0, raw.length));
            } catch (Throwable ignored) { }
            final Bitmap got = b;
            Api.MAIN.post(() -> { List<ImageView> w = WAIT.remove(k); if (got == null) return; ROUND.put(k, got); if (w != null) for (ImageView x : w) { x.setImageBitmap(got); x.setAlpha(0f); x.animate().alpha(1f).setDuration(200).start(); } });
        });
        return f;
    }
    static Bitmap round(Bitmap b) {
        if (b == null) return null;
        int s = Math.min(b.getWidth(), b.getHeight());
        Bitmap o = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        BitmapShader sh = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix(); m.setTranslate(-(b.getWidth() - s) / 2f, -(b.getHeight() - s) / 2f); sh.setLocalMatrix(m);
        p.setShader(sh); new Canvas(o).drawCircle(s / 2f, s / 2f, s / 2f, p);
        return o;
    }
}

package com.aisha.team;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** ASHISH TEAM v8.4 (31 Dec 2026): "ASHISH TEAM" in the phone's Share list, for the admin only. A payment screenshot shared from Google Pay
 *  or the gallery comes here, is copied into the app, and the app asks for which agent it is. */
public final class ShareActivity extends Activity {
    /** The Share list shows the app only on the phone where the admin is logged in. */
    static void ready(Context c, boolean on) {
        if (!BuildConfig.IS_AAROHI) return;
        try {
            PackageManager p = c.getPackageManager(); ComponentName n = new ComponentName(c, ShareActivity.class);
            int want = on ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED, now = p.getComponentEnabledSetting(n);
            if (now != want && (on || now == PackageManager.COMPONENT_ENABLED_STATE_ENABLED)) p.setComponentEnabledSetting(n, want, PackageManager.DONT_KILL_APP);
        } catch (Exception ignored) { }
    }
    /** The screenshot waiting for its agent. */
    static File file(Context c) { return new File(c.getApplicationContext().getFilesDir(), "pay_shot.jpg"); }

    /** Copied and made smaller; the screenshot stays readable. Not on the screen thread. */
    static void copy(Context c, Uri u) throws Exception {
        if (u == null || !"content".equals(u.getScheme())) throw new Exception("no photo");
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
        try (InputStream in = c.getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(in, null, o); }
        int s = 1; while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= 1400) s *= 2;
        o = new BitmapFactory.Options(); o.inSampleSize = s;
        Bitmap b; try (InputStream in = c.getContentResolver().openInputStream(u)) { b = BitmapFactory.decodeStream(in, null, o); }
        if (b == null) throw new Exception("no photo");
        float k = Math.min(1f, 1400f / Math.max(b.getWidth(), b.getHeight()));
        Bitmap w = Bitmap.createBitmap(Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(w); cv.drawColor(0xFFFFFFFF); // a see-through picture would become black
        cv.drawBitmap(b, null, new android.graphics.Rect(0, 0, w.getWidth(), w.getHeight()), new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
        ByteArrayOutputStream out = new ByteArrayOutputStream(); int q = 82; do { out.reset(); w.compress(Bitmap.CompressFormat.JPEG, q, out); q -= 14; } while (out.size() > 900000 && q > 30);
        try (FileOutputStream f = new FileOutputStream(file(c))) { out.writeTo(f); }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView t = Ui.text(this, "Opening the screenshot…", 16, Glass.INK, true); t.setGravity(Gravity.CENTER); t.setBackgroundColor(Skin.c(Glass.NAVY)); setContentView(t);
        if (!Api.hasSession(this) || !Api.isMaster(this)) { Toast.makeText(this, "Log in as admin first, then share again", Toast.LENGTH_LONG).show(); finish(); return; }
        Intent i = getIntent(); Uri u = null;
        try { u = i.getParcelableExtra(Intent.EXTRA_STREAM); if (u == null && i.getClipData() != null && i.getClipData().getItemCount() > 0) u = i.getClipData().getItemAt(0).getUri(); } catch (Exception ignored) { }
        final Uri from = u;
        Api.IO.execute(() -> {
            boolean ok; try { copy(this, from); ok = true; } catch (Exception | OutOfMemoryError e) { ok = false; }
            final boolean done = ok;
            Api.MAIN.post(() -> {
                if (isFinishing()) return;
                if (done) startActivity(new Intent(this, MoreActivity.class).putExtra("mode", "paypick").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                else Toast.makeText(this, "Could not open this photo", Toast.LENGTH_LONG).show();
                finish();
            });
        });
    }
}

package com.aisha.team;
import android.content.Context; import android.content.Intent; import android.graphics.*; import android.view.*; import android.widget.*;
import org.json.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = 34, qualifiers = "w360dp-h640dp-xhdpi")
public class ShotTest {
    static void save(View v, String f) throws Exception {
        int w = 720, h = 1280; v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
    @Test public void tags() {
        if (!BuildConfig.IS_AAROHI) return;
        String s = Ui.tradeTags("{\"choice\":\"pending\",\"angel\":\"done\"}");
        assertEquals("[⏳ Choice: Pending]  [✅ Angel: Done]", s);
        android.text.Spanned sp = (android.text.Spanned) Ui.colorTags(s);
        Object[] a = sp.getSpans(0, sp.length(), android.text.style.ForegroundColorSpan.class);
        assertEquals(1, a.length); assertEquals("[✅ Angel: Done]", s.substring(sp.getSpanStart(a[0]), sp.getSpanEnd(a[0])));
    }
    @Test public void shots() throws Exception {
        String out = System.getenv("SHOT_DIR"); if (out == null || !BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        FakeServer server = new FakeServer(); Api.BASE = server.base(); Api.clearSession(ctx); ListActivity.DEFAULT_DATE = "any";
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("cookie", FakeServer.TOKEN).putInt("auth_v", 2).apply(); Api.setMemberName(ctx, "Abhay");
        server.trades.put("111", new JSONObject().put("choice", "pending").put("angel", "done"));
        server.trades.put("7581773680", new JSONObject().put("choice", "pending").put("angel", "payment_sent"));
        server.trades.put("222", new JSONObject().put("choice", "pending"));
        ListActivity l = Robolectric.buildActivity(ListActivity.class).setup().get();
        for (int i = 0; i < 60; i++) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(40); }
        assertFalse("team members keep the old look", Ui.G); assertEquals(0xFF0F141D, Ui.BG);
        save(l.getWindow().getDecorView(), out + "/list.png");
        ChatActivity c = Robolectric.buildActivity(ChatActivity.class, new Intent(ctx, ChatActivity.class).putExtra("id", "111").putExtra("name", "Ravi").putExtra("tradeStatus", "").putExtra("trades", server.trades.get("111").toString())).setup().get();
        for (int i = 0; i < 60; i++) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(40); }
        save(c.getWindow().getDecorView(), out + "/chat.png");
    }

    private static java.util.List<TextView> tv(View v) { java.util.List<TextView> o = new java.util.ArrayList<>(); if (v instanceof TextView) o.add((TextView) v); if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) o.addAll(tv(((ViewGroup) v).getChildAt(i))); return o; }
    private static TextView find(View r, String s) { for (TextView t : tv(r)) if (t.getText().toString().startsWith(s)) return t; return null; }
    private static void idle(int n) throws Exception { for (int i = 0; i < n; i++) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(40); } }

    /** v3.0: Choice and Angel apart, each number asks for its own list, custom dates reach the server. */
    @Test public void adminGlass() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        FakeServer server = new FakeServer(); Api.BASE = server.base(); Api.clearSession(ctx);
        java.util.concurrent.atomic.AtomicBoolean in = new java.util.concurrent.atomic.AtomicBoolean();
        Api.setMemberName(ctx, "Ashish");
        Api.login(ctx, FakeServer.ADMIN_PASSWORD, "Ashish", new Api.Done<Boolean>() { public void ok(Boolean v) { in.set(true); } public void fail(Exception e) { } });
        idle(25); assertTrue(in.get());
        AdminActivity a = Robolectric.buildActivity(AdminActivity.class).setup().get();
        View r = a.getWindow().getDecorView();
        idle(30);
        assertNotNull(find(r, "58")); assertNotNull(find(r, "49"));
        // v3.3: a number opens the list screen (AdminListActivity) with the same key and dates.
        find(r, "41").performClick(); idle(5);
        android.content.Intent li = org.robolectric.Shadows.shadowOf(a).getNextStartedActivity();
        assertEquals(AdminListActivity.class.getName(), li.getComponent().getClassName());
        assertTrue(li.getStringExtra("key"), li.getStringExtra("key").contains("done:choice"));
        assertTrue(li.getStringExtra("query"), li.getStringExtra("query").startsWith("range="));
        find(r, "30").performClick(); idle(5); // Ashu: open users 30 or Angel done 30
        assertEquals(AdminListActivity.class.getName(), org.robolectric.Shadows.shadowOf(a).getNextStartedActivity().getComponent().getClassName());
        find(r, "Custom").performClick(); idle(3);
        android.app.AlertDialog d = (android.app.AlertDialog) org.robolectric.shadows.ShadowAlertDialog.getLatestDialog();
        find(d.getWindow().getDecorView(), "From").performClick(); idle(3);
        android.app.DatePickerDialog p = (android.app.DatePickerDialog) org.robolectric.shadows.ShadowAlertDialog.getLatestDialog();
        p.updateDate(2026, 10, 27); p.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(3);
        assertNotNull(find(d.getWindow().getDecorView(), "From:  27 Nov 2026"));
        d.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(15);
        assertTrue(server.log.toString(), server.log.stream().anyMatch(x -> x.contains("range=custom&from=2026-11-27&to=" + Ui.day(System.currentTimeMillis()))));
        assertNotNull(find(r, "27 Nov – "));
        assertTrue("admin gets the admin (dark) look", Ui.G);
        // Older dashboard without the split: joint numbers, not zeros.
        java.lang.reflect.Method render = AdminActivity.class.getDeclaredMethod("render", JSONObject.class); render.setAccessible(true);
        render.invoke(a, new JSONObject("{\"trade\":{\"payment\":107,\"done\":100,\"notInt\":4},\"members\":[{\"name\":\"Abhay\",\"payment\":66,\"done\":61}]}"));
        // Member menu: the count is every open user (openAll), because Give / Take back changes all of them.
        java.lang.reflect.Method md = AdminActivity.class.getDeclaredMethod("memberDialog", JSONObject.class); md.setAccessible(true);
        md.invoke(a, new JSONObject("{\"name\":\"Abhay\",\"assigned\":2,\"openAll\":171}"));
        android.app.AlertDialog mm = (android.app.AlertDialog) org.robolectric.shadows.ShadowAlertDialog.getLatestDialog();
        assertNotNull(find(mm.getWindow().getDecorView(), "Abhay · 171 open users")); mm.dismiss();
        assertNotNull(find(r, "107")); assertNotNull(find(r, "All apps")); assertNotNull(find(r, "66"));
        String out = System.getenv("SHOT_DIR"); if (out == null) return;
        find(r, "Today").performClick(); idle(15);
        int w = 720; v0(r, w, 1500, out + "/admin.png");
        View body = ((ViewGroup) ((ViewGroup) find(r, "Welcome").getParent().getParent()).getParent());
        body.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        v0(r, w, body.getMeasuredHeight(), out + "/admin_full.png");
    }
    private static void v0(View v, int w, int h, String f) throws Exception {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}

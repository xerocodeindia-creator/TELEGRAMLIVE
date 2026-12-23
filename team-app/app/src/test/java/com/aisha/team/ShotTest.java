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
        save(l.getWindow().getDecorView(), out + "/list.png");
        ChatActivity c = Robolectric.buildActivity(ChatActivity.class, new Intent(ctx, ChatActivity.class).putExtra("id", "111").putExtra("name", "Ravi").putExtra("tradeStatus", "").putExtra("trades", server.trades.get("111").toString())).setup().get();
        for (int i = 0; i < 60; i++) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(40); }
        save(c.getWindow().getDecorView(), out + "/chat.png");
    }
}

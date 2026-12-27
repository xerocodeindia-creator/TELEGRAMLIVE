package com.aisha.team;
import android.content.Context; import android.content.Intent; import android.graphics.*; import android.view.*; import android.widget.*;
import org.json.*; import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = 34, qualifiers = "w390dp-h844dp-xxhdpi")
public class LeaderTest {
    static JSONObject m(String n, int a, int c, int f, int was) throws Exception { return new JSONObject().put("name", n).put("angel", a).put("choice", c).put("5paisa", f).put("was", was); }
    static JSONObject set(int goal, JSONObject... l) throws Exception { JSONArray a = new JSONArray(); for (JSONObject x : l) a.put(x); return new JSONObject().put("goal", goal).put("members", a); }
    // his sample, mixed up on purpose: the app has to sort it
    static JSONObject today() throws Exception { return set(80, m("Miraj", 3, 2, 1, 7), m("Ansh", 2, 2, 1, 6), m("Saniya", 1, 1, 1, 6), m("Prince", 5, 4, 2, 2), m("Ashu", 4, 3, 1, 4), m("Rahul", 7, 4, 3, 1), m("Abhay Thakur", 4, 3, 2, 3)); }
    static void idle(int n) throws Exception { for (int i = 0; i < n; i++) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(60)); Thread.sleep(25); } }
    static java.util.List<TextView> tv(View v) { java.util.List<TextView> o = new java.util.ArrayList<>(); if (v instanceof TextView) o.add((TextView) v); if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) o.addAll(tv(((ViewGroup) v).getChildAt(i))); return o; }
    static TextView find(View r, String s) { for (TextView t : tv(r)) if (t.getText().toString().equals(s)) return t; return null; }
    static View desc(View v, String s) { if (s.contentEquals(v.getContentDescription() == null ? "" : v.getContentDescription())) return v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { View x = desc(((ViewGroup) v).getChildAt(i), s); if (x != null) return x; } return null; }
    static void shot(LeaderActivity a, String name) throws Exception {
        View c = ((ViewGroup) ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0)).getChildAt(0); int w = a.getResources().getDisplayMetrics().widthPixels;
        c.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); c.layout(0, 0, w, Math.max(c.getMeasuredHeight(), a.getResources().getDisplayMetrics().heightPixels));
        // No text that has to be read whole may be cut off.
        for (TextView t : tv(c)) if (t.getLayout() != null && t.getLayout().getLineCount() > 0 && t.getLayout().getEllipsisCount(0) > 0) System.out.println("CUT " + name + ": " + t.getText());
        String out = System.getenv("SHOT_DIR"); if (out == null) return;
        Bitmap b = Bitmap.createBitmap(w, c.getHeight(), Bitmap.Config.ARGB_8888); Canvas k = new Canvas(b); k.drawColor(LeaderActivity.BG); c.draw(k);
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(out + "/" + name + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
    private FakeServer server; private Context ctx;
    private LeaderActivity open(String member, JSONObject board) throws Exception {
        ctx = org.robolectric.RuntimeEnvironment.getApplication(); server = new FakeServer(); server.board = board; Api.BASE = server.base(); Api.clearSession(ctx); LeaderActivity.forget();
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().clear().putString("cookie", FakeServer.TOKEN).putInt("auth_v", 2).putString("role", "master").putString("member", member).apply();
        LeaderActivity a = Robolectric.buildActivity(LeaderActivity.class).setup().get(); idle(50); return a;
    }
    private static JSONObject zero() throws Exception { return set(80, m("Rahul", 0, 0, 0, 0), m("Ashu", 0, 0, 0, 0)); }

    @Test public void board() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        JSONObject week = set(560, m("Rahul", 40, 31, 12, 2), m("Ashu", 38, 40, 20, 1), m("Abhay Thakur", 22, 20, 9, 3), m("Bhupendra Narayan Chaturvedi", 210, 118, 104, 5), m("Abhay Singh Rathore", 12, 9, 5, 0), m("Saniya", 0, 0, 0, 4));
        LeaderActivity a = open("Ashu", new JSONObject().put("today", today()).put("week", week).put("month", zero()));
        View r = a.getWindow().getDecorView(); shot(a, "lb_today");
        for (String t : new String[]{ "Ashu", "2 more for 3rd", "Up 2", "Same", "Down 1", "56", " of 80", "70%", "26", "19", "11", "Team total today" }) assertNotNull(t, find(r, t));
        for (String t : new String[]{ "Rank 1, Rahul, total 14", "Rank 2, Prince, total 11", "Rank 3, Abhay Thakur, total 9" }) assertNotNull(t, desc(r, t));
        assertNull("the first three are only on the podium", find(r, "Prince"));
        desc(r, "Leaderboard Excel").performClick(); idle(15); assertEquals("range=today&kind=board", server.reportCalls.get(0));
        find(r, "Week").performClick(); idle(20); shot(a, "lb_week"); assertNotNull(desc(r, "Rank 1, Bhupendra Narayan Chaturvedi, total 432")); assertNotNull(find(r, "Team total this week")); assertNotNull("two Abhays: full names", find(r, "Abhay Singh Rathore"));
        desc(r, "Leaderboard Excel").performClick(); idle(15); assertEquals("range=7d&kind=board", server.reportCalls.get(1));
        find(r, "Month").performClick(); idle(20); shot(a, "lb_zero"); assertNull(find(r, "Rahul")); assertNotNull(find(r, "0%")); assertNull(find(r, "Member"));
        find(r, "Today").performClick(); idle(20); while (Shadows.shadowOf(a).getNextStartedActivity() != null) { } TextView three = find(r, "3"); assertTrue(three.hasOnClickListeners()); three.performClick(); Intent i = Shadows.shadowOf(a).getNextStartedActivity(); assertNotNull(i); assertTrue(i.getStringExtra("key"), i.getStringExtra("key").matches("member:(Ashu|Miraj):done:=(angel|choice)"));
        server.stop();
    }
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi") public void small() throws Exception { if (!BuildConfig.IS_AAROHI) return; shot(open("Ashish", new JSONObject().put("today", today()).put("week", zero()).put("month", zero())), "lb_small"); server.stop(); }
    @Test public void still() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        android.provider.Settings.Global.putFloat(org.robolectric.RuntimeEnvironment.getApplication().getContentResolver(), "animator_duration_scale", 0);
        LeaderActivity a = open("Ashish", new JSONObject().put("today", set(0, m("Rahul", 2, 0, 0, 0), m("Ashu", 0, 0, 0, 0))).put("week", zero()).put("month", zero()));
        java.lang.reflect.Field f = LeaderActivity.class.getDeclaredField("anim"); f.setAccessible(true); assertNull("nothing moves", f.get(a)); shot(a, "lb_one"); server.stop();
    }
    @Test public void offline() throws Exception { if (!BuildConfig.IS_AAROHI) return; LeaderActivity a = open("Ashish", null); assertNotNull(find(a.getWindow().getDecorView(), "Tap to try again")); server.board = new JSONObject().put("today", today()); find(a.getWindow().getDecorView(), "Tap to try again").performClick(); idle(50); assertNotNull(find(a.getWindow().getDecorView(), "56")); server.stop(); }
}

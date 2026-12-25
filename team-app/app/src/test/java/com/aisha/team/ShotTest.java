package com.aisha.team;
import android.app.AlertDialog; import android.content.Context; import android.content.Intent; import android.graphics.*; import android.view.*; import android.widget.*;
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

    private static void login(FakeServer server, Context ctx) {
        Api.BASE = server.base(); Api.clearSession(ctx);
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().clear().putString("cookie", FakeServer.TOKEN).putInt("auth_v", 2).putString("role", "master").putString("member", "Ashish").apply();
    }
    private static Intent next(android.app.Activity a) { Intent i = Shadows.shadowOf(a).getNextStartedActivity(); while (i != null && i.getComponent() == null) i = Shadows.shadowOf(a).getNextStartedActivity(); return i; }
    private static int count(View r, String s) { int n = 0; for (TextView t : tv(r)) if (t.getText().toString().equals(s)) n++; return n; }

    /** v5.0: blue home. Accounts with goal and live app, leaderboard with own dates, member cards like his photo, bonus total. */
    @Test public void adminHome() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        FakeServer server = new FakeServer(); login(server, ctx);
        org.robolectric.android.controller.ActivityController<AdminActivity> ac = Robolectric.buildActivity(AdminActivity.class).setup();
        AdminActivity a = ac.get(); View r = a.getWindow().getDecorView(); idle(30);
        assertEquals("one request brings all four ranges", 1, server.log.stream().filter(x -> x.contains("/api/admin/stats")).count());
        for (String t : new String[]{ "Account open", " / 700", "Yesterday till", "407", "Expected till 12 AM", "790", "Today account opening journey", "Upstox", "New leads", "Number diya", "Account khola", "Trade message", "5paisa", "Quick actions", "Transfer chats", "Messages", "Leaderboard", "Users baanto", "Open users", "All apps", "Live" }) assertNotNull(t, find(r, t));
        assertNull("removed", find(r, "Accounts by task")); assertNull(find(r, "Excel report")); assertNull("only live apps", find(r, "Bajaj"));
        assertTrue(count(r, "Funds") == 2 && count(r, "Done") == 2);
        idle(40); assertEquals("water and clock do not ask the server", 1, server.log.stream().filter(x -> x.contains("/api/admin/stats")).count());
        // Ashu 30 + 20 = 50 trades is first, Rahul 7 + 21 = 28.
        java.util.List<String> texts = new java.util.ArrayList<>(); for (TextView t : tv(r)) texts.add(t.getText().toString());
        assertTrue(texts.indexOf("Ashu") < texts.indexOf("Rahul")); assertTrue(texts.contains("50")); assertTrue(texts.contains("28"));
        String out = System.getenv("SHOT_DIR");
        if (out != null) {
            v0(r, 720, 1500, out + "/admin.png");
            View col = (View) find(r, "Hi, ").getParent().getParent().getParent();
            col.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            v0(r, 720, col.getMeasuredHeight(), out + "/admin_full.png");
        }
        find(r, "50").performClick();
        Intent li = next(a); assertEquals("member:Ashu:done", li.getStringExtra("key")); assertEquals("range=today", li.getStringExtra("query"));
        // The page dates move everything; a list opened then has the same dates.
        find(r, "Yesterday").performClick(); idle(3);
        assertNull("only today has a forecast", find(r, "Expected till"));
        find(r, "93").performClick();
        li = next(a); assertEquals("range=yesterday", li.getStringExtra("query")); assertEquals("member:Rahul:done:choice", li.getStringExtra("key"));
        find(r, "78").performClick(); assertEquals("msg:sent:angel", next(a).getStringExtra("key"));
        find(r, "Today").performClick(); idle(3);
        desc(r, "Alerts").performClick(); assertEquals("alerts", next(a).getStringExtra("mode"));
        desc(r, "All agents").performClick(); assertEquals("agents", next(a).getStringExtra("mode"));
        desc(r, "My photo").performClick(); assertEquals("profile", next(a).getStringExtra("mode"));
        desc(r, "Transfer chats").performClick(); idle(2); dialog().getListView().performItemClick(null, 2, 2); idle(2); assertEquals("history", next(a).getStringExtra("mode"));
        int asked = (int) server.log.stream().filter(x -> x.contains("/api/admin/stats")).count();
        desc(r, "Refresh").performClick(); idle(15); assertEquals(asked + 1, server.log.stream().filter(x -> x.contains("/api/admin/stats")).count());
        desc(r, "Chats of Rahul").performClick(); li = next(a); assertEquals(ListActivity.class.getName(), li.getComponent().getClassName()); assertEquals("Rahul", li.getStringExtra("asMember"));
        desc(r, "Transfer from Rahul").performClick(); li = next(a); assertEquals("transfer", li.getStringExtra("mode")); assertEquals("Rahul", li.getStringExtra("member"));
        // Custom dates reach the server.
        find(r, "Custom").performClick(); idle(3);
        AlertDialog d = dialog();
        find(d.getWindow().getDecorView(), "From").performClick(); idle(3);
        android.app.DatePickerDialog p = (android.app.DatePickerDialog) dialog();
        p.updateDate(2026, 10, 27); p.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(3);
        d.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(20);
        assertTrue(server.log.toString(), server.log.stream().anyMatch(x -> x.contains("range=custom&from=2026-11-27&to=" + Ui.day(System.currentTimeMillis()))));
        // Chats keep the old look, for the admin too; the panel is blue again when he comes back.
        ac.pause(); ListActivity l = Robolectric.buildActivity(ListActivity.class, new Intent(ctx, ListActivity.class).putExtra("fromAdmin", true).putExtra("asMember", "Rahul")).setup().get(); idle(15);
        assertFalse(Ui.G); assertEquals(0xFF0F141D, Ui.BG);
        if (out != null) save(l.getWindow().getDecorView(), out + "/admin_chats.png");
        ChatActivity c = Robolectric.buildActivity(ChatActivity.class, new Intent(ctx, ChatActivity.class).putExtra("id", "111").putExtra("name", "Ravi").putExtra("tradeStatus", "")).setup().get(); idle(15);
        assertFalse(Ui.G); if (out != null) save(c.getWindow().getDecorView(), out + "/admin_chat.png");
        ac.resume(); assertTrue(Ui.G);
        // Member menu: the count is every open user (openAll), because Take back changes all of them.
        java.lang.reflect.Method md = AdminActivity.class.getDeclaredMethod("memberDialog", JSONObject.class); md.setAccessible(true);
        md.invoke(a, new JSONObject("{\"name\":\"Abhay\",\"assigned\":2,\"openAll\":171}"));
        assertNotNull(find(dialog().getWindow().getDecorView(), "Abhay · 171 open users"));
    }

    /** v5.0: transfer with ticks and filters, give so many to each, Team IDs. */
    @Test public void teamScreens() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        FakeServer server = new FakeServer(); login(server, ctx);
        server.trades.put("7581773680", new JSONObject().put("angel", "payment_sent"));
        String out = System.getenv("SHOT_DIR");
        TeamActivity t = Robolectric.buildActivity(TeamActivity.class, new Intent(ctx, TeamActivity.class).putExtra("mode", "transfer").putExtra("member", "Rahul")).setup().get();
        View r = t.getWindow().getDecorView(); idle(25);
        assertTrue(server.log.toString(), server.log.stream().anyMatch(x -> x.contains("/api/tq?bonusOnly=1&as=Rahul")));
        assertNotNull(find(r, "Pehle chat chuno")); assertNotNull(find(r, "Payment gaya  1"));
        desc(r, "Filter Reply nahi").performClick(); idle(3);
        find(r, "☐  Ye saare").performClick(); idle(3);
        if (out != null) v0(r, 720, 1500, out + "/transfer.png");
        String btn = find(r, "3 chats").getText().toString(); assertEquals("3 chats transfer karo", btn); // Sofiya, Anu, Plain; "Old" is not interested
        find(r, "3 chats").performClick(); idle(3);
        assertTrue(dialog().getListView().getAdapter().getItem(0).toString().startsWith("Ashu")); assertEquals("not to himself", 1, dialog().getListView().getAdapter().getCount());
        dialog().getListView().performItemClick(null, 0, 0); idle(3); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(20);
        JSONObject sent = server.assignCalls.get(0); assertEquals("Ashu", sent.getString("to")); assertEquals(3, sent.getJSONArray("ids").length()); assertFalse(sent.toString(), sent.getJSONArray("ids").toString().contains("\"333\""));

        TeamActivity g = Robolectric.buildActivity(TeamActivity.class, new Intent(ctx, TeamActivity.class).putExtra("mode", "give")).setup().get();
        r = g.getWindow().getDecorView(); idle(25);
        ((EditText) desc(r, "Users for Rahul")).setText("20"); ((EditText) desc(r, "Users for Ashu")).setText("15"); idle(2);
        assertNotNull(find(r, "Sirf 30 users bache hain"));
        ((EditText) desc(r, "Users for Ashu")).setText("5"); idle(2);
        if (out != null) v0(r, 720, 1300, out + "/give.png");
        find(r, "25 users do").performClick(); idle(3); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(20);
        JSONArray gv = server.assignCalls.get(1).getJSONArray("give"); assertEquals(2, gv.length()); assertTrue(gv.toString(), gv.toString().contains("\"n\":20") && gv.toString().contains("\"n\":5"));

        server.accounts.put(new JSONObject().put("id", "rahul01").put("name", "Rahul").put("active", true)).put(new JSONObject().put("id", "ashu").put("name", "Ashu").put("active", false));
        TeamActivity i = Robolectric.buildActivity(TeamActivity.class, new Intent(ctx, TeamActivity.class).putExtra("mode", "ids")).setup().get();
        r = i.getWindow().getDecorView(); idle(25);
        assertNotNull(find(r, "ID: rahul01")); assertNotNull(find(r, "1 chalu")); assertNotNull(find(r, "ID chalu karo"));
        if (out != null) v0(r, 720, 1100, out + "/ids.png");
    }

    /** v5.0: an open list says which one it is and downloads exactly itself. */
    @Test public void listExcel() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        FakeServer server = new FakeServer(); login(server, ctx);
        AdminListActivity l = Robolectric.buildActivity(AdminListActivity.class, new Intent(ctx, AdminListActivity.class).putExtra("key", "app:Angel One").putExtra("title", "Angel One accounts").putExtra("range", "yesterday").putExtra("query", "range=yesterday")).setup().get();
        View r = l.getWindow().getDecorView(); idle(20);
        assertNotNull(find(r, "Angel One accounts"));
        desc(r, "Excel of this list").performClick(); idle(15);
        assertEquals("range=yesterday&key=app%3AAngel+One&title=Angel+One+accounts", server.reportCalls.get(0));
        String out = System.getenv("SHOT_DIR"); if (out != null) v0(r, 720, 1100, out + "/applist.png");
    }
    private static View desc(View r, String d) { if (d.contentEquals(r.getContentDescription() == null ? "" : r.getContentDescription())) return r; if (r instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) r).getChildCount(); i++) { View x = desc(((ViewGroup) r).getChildAt(i), d); if (x != null) return x; } return null; }
    private static AlertDialog dialog() { return (AlertDialog) org.robolectric.shadows.ShadowAlertDialog.getLatestDialog(); }
    private static void type(View r, String pin) { for (char c : pin.toCharArray()) find(r, String.valueOf(c)).performClick(); }

    /** v4.0: Excel per member with every day choice, goal, Revenue behind its own password. */
    @Test public void excelGoalRevenue() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        FakeServer server = new FakeServer(); Api.BASE = server.base(); Api.clearSession(ctx);
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("cookie", FakeServer.TOKEN).putInt("auth_v", 2).putString("role", "master").putString("member", "Ashish").apply();
        AdminActivity a = Robolectric.buildActivity(AdminActivity.class).setup().get();
        View r = a.getWindow().getDecorView(); idle(30);
        String today = Ui.day(System.currentTimeMillis()), y1 = Ui.day(System.currentTimeMillis() - 86400000L);
        String out = System.getenv("SHOT_DIR");
        desc(r, "Excel for Rahul").performClick(); idle(3);
        View dv = dialog().getWindow().getDecorView();
        for (String k : new String[]{ "Today", "Yesterday", "7 days", "This month", "Last month", "Custom", "Choose one day" }) assertNotNull(k, desc(dv, "Excel " + k));
        assertNull(find(dv, "Day before yesterday"));
        if (out != null) v0(dv, 680, 1100, out + "/excel.png");
        desc(dv, "Excel Yesterday").performClick(); idle(15);
        assertEquals("range=custom&from=" + y1 + "&to=" + y1 + "&member=Rahul", server.reportCalls.get(0));
        assertEquals("https://dash.example/report?t=x", Shadows.shadowOf(a).getNextStartedActivity().getDataString());
        // Whole team trades (leaderboard) and accounts (top card) are two different files.
        desc(r, "Team trade Excel").performClick(); idle(3); desc(dialog().getWindow().getDecorView(), "Excel Last month").performClick(); idle(15);
        java.time.LocalDate m = java.time.LocalDate.parse(today).withDayOfMonth(1).minusMonths(1);
        assertEquals("range=custom&from=" + m + "&to=" + m.withDayOfMonth(m.lengthOfMonth()), server.reportCalls.get(1));
        desc(r, "Accounts Excel").performClick(); idle(3); desc(dialog().getWindow().getDecorView(), "Excel Choose one day").performClick(); idle(3);
        android.app.DatePickerDialog p = (android.app.DatePickerDialog) dialog(); p.updateDate(2026, 11, 5); p.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(15);
        assertEquals("range=custom&from=2026-12-05&to=2026-12-05&key=accounts&title=Accounts", server.reportCalls.get(2));
        find(r, " / 700").performClick(); idle(3);
        for (TextView t : tv(dialog().getWindow().getDecorView())) if (t instanceof EditText) t.setText("900");
        dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(30);
        assertEquals(900, server.goal); assertNotNull(find(r, " / 900"));

        desc(r, "Revenue").performClick();
        android.content.Intent ri = Shadows.shadowOf(a).getNextStartedActivity(); while (ri != null && ri.getComponent() == null) ri = Shadows.shadowOf(a).getNextStartedActivity();
        assertEquals(RevenueActivity.class.getName(), ri.getComponent().getClassName());
        org.robolectric.android.controller.ActivityController<RevenueActivity> rc = Robolectric.buildActivity(RevenueActivity.class).setup();
        View rv = rc.get().getWindow().getDecorView(); idle(3);
        if (out != null) v0(rv, 720, 1500, out + "/pin.png");
        type(rv, "111111"); idle(15);
        assertNotNull(find(rv, "Wrong password. 4 tries left")); assertNull(find(rv, "₹")); assertEquals("", Api.revenueToken);
        type(rv, "246810"); idle(25);
        assertNotNull(find(rv, "₹74,020")); assertNotNull(find(rv, "₹25,638")); assertNotNull(find(rv, "from 695 accounts")); assertNotNull(find(rv, "Till 12 AM: about ₹91,000")); assertNotNull(find(rv, "₹31,020"));
        if (out != null) v0(rv, 720, 1500, out + "/revenue.png");
        desc(rv, "Edit rates or password").performClick(); idle(3); dialog().getListView().performItemClick(null, 0, 0); idle(3); dialog().getListView().performItemClick(null, 1, 1); idle(3);
        java.util.List<EditText> f = new java.util.ArrayList<>(); for (TextView t : tv(dialog().getWindow().getDecorView())) if (t instanceof EditText) f.add((EditText) t);
        assertEquals("65", f.get(0).getText().toString()); f.get(0).setText("70"); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(15);
        JSONArray sent = server.revenueCalls.get(server.revenueCalls.size() - 1).getJSONArray("rates");
        assertEquals(25, sent.getJSONObject(0).getInt("report")); assertEquals(70, sent.getJSONObject(1).getInt("report"));
        rc.pause().stop(); assertTrue("closes when left", rc.get().isFinishing()); rc.destroy(); assertEquals("password needed again", "", Api.revenueToken);
        assertEquals("₹12,34,567", RevenueActivity.rs(1234567)); assertEquals("₹999", RevenueActivity.rs(999));
    }

    /** v6.0: a chat is on the phone before it is tapped, the photo shows at once, Refresh is next to the name for the team too. */
    @Test public void fastChat() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR");
        FakeServer server = new FakeServer(); login(server, ctx); ListActivity.DEFAULT_DATE = "any";
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("role", "member").putString("member", "Rahul").apply();
        ListActivity l = Robolectric.buildActivity(ListActivity.class).setup().get(); View r = l.getWindow().getDecorView();
        save(r, "/dev/null"); idle(40); save(r, "/dev/null"); Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300)); idle(20);
        assertNotNull(find(r, "Rahul")); assertNotNull(desc(r, "Refresh"));
        assertFalse(server.chatCalls.isEmpty()); assertNotNull("on the phone before the tap", Api.cachedChat(ctx, "111"));
        if (out != null) save(r, out + "/agent_list.png");
        int n = (int) server.log.stream().filter(x -> x.contains("/api/tq")).count();
        desc(r, "Refresh").performClick(); idle(10); assertTrue(server.log.stream().filter(x -> x.contains("/api/tq?fresh=1")).count() >= 1);
        assertNotNull(find(r, "Updated ✓"));
        Api.DISK.submit(() -> { }).get(); Api.chatCache.clear(); assertNotNull("kept as a file", Api.cachedChat(ctx, "111"));
        ChatActivity c = Robolectric.buildActivity(ChatActivity.class, new Intent(ctx, ChatActivity.class).putExtra("id", "111").putExtra("name", "Ravi").putExtra("tradeStatus", "")).create().get();
        ListView lv = (ListView) lists(c.getWindow().getDecorView()); assertEquals("messages there before any answer", 2, lv.getAdapter().getCount());
        Api.clearSession(ctx); Api.DISK.submit(() -> { }).get(); assertNull("log out leaves nothing", Api.cachedChat(ctx, "111"));
        JSONObject old = new JSONObject("{\"messages\":[{\"id\":1},{\"id\":2}]}"), part = new JSONObject("{\"part\":true,\"messages\":[{\"id\":2},{\"id\":5}]}"), gap = new JSONObject("{\"messages\":[{\"id\":7}]}");
        assertEquals(3, Api.merge(old, part).getJSONArray("messages").length()); assertSame(gap, Api.merge(old, gap)); assertSame(old, Api.merge(old, new JSONObject("{\"messages\":[{\"id\":2}]}"))); assertSame(part, Api.merge(null, part));
    }
    private static View lists(View v) { if (v instanceof ListView) return v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { View x = lists(((ViewGroup) v).getChildAt(i)); if (x != null) return x; } return null; }

    /** v6.0: compare, alerts, transfer history, my photo. */
    @Test public void moreScreens() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR");
        FakeServer server = new FakeServer(); login(server, ctx);
        server.alertSet = new JSONObject("{\"telegram\":false,\"goal\":true,\"links\":true,\"timed\":[{\"id\":\"a\",\"time\":\"18:00\",\"text\":\"\",\"count\":true,\"daily\":true,\"on\":true}]}");
        View r = more(ctx, "compare"); assertNotNull(find(r, "488")); assertNotNull(find(r, "1,932 new leads, 227 of them opened an account (12%)")); if (out != null) v0(r, 720, 1500, out + "/compare.png");
        r = more(ctx, "agents"); assertNotNull(find(r, "1 online  ·  4 agents")); assertNotNull(find(r, "Last seen 12 min ago")); assertNotNull(find(r, "2h 14m")); assertNotNull(find(r, "ID off")); assertNotNull(find(r, "Last login"));
        desc(r, "Times of Rahul").performClick(); assertNotNull(desc(r, "Refresh")); if (out != null) v0(r, 720, 1300, out + "/agents.png");
        assertEquals("1h 5m", MoreActivity.span(65));
        if (out != null) { ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("role", "").apply(); v0(Robolectric.buildActivity(LoginActivity.class).setup().get().getWindow().getDecorView(), 720, 1280, out + "/login.png"); login(server, ctx); }
        r = more(ctx, "history"); assertNotNull(find(r, "12 chats")); assertNotNull(find(r, "New users")); if (out != null) v0(r, 720, 1100, out + "/history.png");
        r = more(ctx, "alerts"); assertNotNull(find(r, "6:00 PM")); assertNotNull(find(r, "Goal complete 🎯"));
        assertEquals("shown on the phone", 1, Shadows.shadowOf((android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE)).size());
        assertNotNull("clock set for 6 PM", Shadows.shadowOf((android.app.AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE)).getNextScheduledAlarm());
        if (out != null) v0(r, 720, 1600, out + "/alerts.png");
        desc(r, "Delete alert 18:00").performClick(); idle(15); assertEquals(0, server.alertSet.getJSONArray("timed").length());
        long six = Alerts.nextAt(new JSONObject("{\"timed\":[{\"time\":\"18:00\",\"daily\":true}]}"), 1766665800000L); // 25 Dec 2025 6:00 PM exactly → the next day
        assertEquals("18:00", Ui.at("HH:mm", six)); assertTrue(six > 1766665800000L);
        r = more(ctx, "profile"); assertNotNull(find(r, "Gallery")); assertNotNull(find(r, "Remove photo")); if (out != null) v0(r, 720, 1200, out + "/profile.png");
        Bitmap b = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888); b.eraseColor(0xFF336699);
        MoreActivity.Crop cr = new MoreActivity.Crop(ctx, b); cr.layout(0, 0, 500, 400); Bitmap o = cr.result(320); assertEquals(320, o.getWidth()); assertEquals(0xFF336699, o.getPixel(2, 2)); assertEquals(0xFF336699, o.getPixel(317, 317));
    }
    private static View more(Context ctx, String mode) throws Exception { MoreActivity m = Robolectric.buildActivity(MoreActivity.class, new Intent(ctx, MoreActivity.class).putExtra("mode", mode)).setup().get(); idle(25); return m.getWindow().getDecorView(); }

    private static void v0(View v, int w, int h, String f) throws Exception {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}

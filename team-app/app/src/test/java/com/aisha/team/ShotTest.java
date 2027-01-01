package com.aisha.team;
import java.util.ArrayList;
import java.util.List;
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
        Api.BASE = server.base(); Api.clearSession(ctx); Layers.forget();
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
        for (String t : new String[]{ "Account open", " / 700", "Yesterday till now", "407", "Expected by 12 AM", "790", "Last hour", "Upstox", "New leads", "Number given", "Opened a/c", "Trade message", "5paisa", "Chats", "Team", "Time", "Money", "Transfer", "Messages", "Online / Offline", "Team IDs", "Duty", "Breaks", "Wallet", "Earnings", "Leaderboard", "Give users", "●  LIVE", "Team total", "All Angel", "All Choice", "Angel + Choice", "33 (42%)", "21 (39%)", "8 (40%)" }) assertNotNull(t, find(r, t));
        assertNull("removed", find(r, "Accounts by task")); assertNull(find(r, "Excel report")); assertNull("only live apps", find(r, "Bajaj"));
        assertNotNull(desc(r, "Graph: 17 accounts, Angel 5, Choice 12")); assertNotNull(desc(r, "7 users wait for Rahul"));
        assertNotNull(find(r, "\uD83D\uDD25 HOT")); assertEquals("every card is open", 2, count(r, "Funds"));
        for (String t : new String[]{ "Other", "Agents", "Open  ⌄", "Close  ⌃" }) assertNull("v8.0 removed: " + t, find(r, t));
        idle(40); assertEquals("water and clock do not ask the server", 1, server.log.stream().filter(x -> x.contains("/api/admin/stats")).count());
        // Ashu 30 + 20 = 50 trades is first, Rahul 7 + 21 = 28.
        java.util.List<String> texts = new java.util.ArrayList<>(); for (TextView t : tv(r)) texts.add(t.getText().toString());
        assertTrue(texts.indexOf("Ashu") < texts.indexOf("Rahul")); assertTrue(texts.contains("50")); assertTrue(texts.contains("28"));
        String out = System.getenv("SHOT_DIR");
        if (out != null) {
            v0(r, 720, 1500, out + "/admin.png");
            View col = (View) find(r, "Ashish").getParent().getParent().getParent();
            col.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            v0(r, 720, col.getMeasuredHeight(), out + "/admin_full.png");
        }
        assertNotNull(desc(r, "Trades of today: 2"));
        // v8.0: everybody together under the leaderboard
        assertNotNull(desc(r, "All Angel 37")); assertNotNull(desc(r, "All Choice 41")); assertNotNull(desc(r, "Angel + Choice 78"));
        java.util.List<String> tt = new java.util.ArrayList<>(); for (TextView t : tv(desc(r, "Team total"))) tt.add(t.getText().toString()); assertEquals("[Team total, 37, 41, 0, 78]", tt.toString());
        assertEquals("55%", AdminActivity.percent(452, 823)); assertEquals("0%", AdminActivity.percent(0, 0)); assertEquals("<1%", AdminActivity.percent(1, 900)); assertEquals("99%", AdminActivity.percent(999, 1000)); assertEquals("100%", AdminActivity.percent(5, 5));
        assertNotNull(find(r, "By ")); assertNotNull(desc(r, "Reply 6 min")); assertNotNull(desc(r, "Wallet ₹620"));
        assertTrue(count(r, "Funds") == 2 && count(r, "Done") == 2);
        desc(r, "Praise Rahul").performClick(); idle(12); assertEquals("Rahul", server.praiseCalls.get(0).getString("name"));
        desc(r, "More for Rahul").performClick(); idle(2); assertNotNull(dialog()); dialog().dismiss();
        texts.clear(); for (TextView t : tv(r)) texts.add(t.getText().toString());
        // v7.3 member card: target meter, yesterday, rank, online, money, 5paisa by its own name.
        for (String t : new String[]{ "40%", "3 to go", "trades", "Given", "Replied" }) assertNotNull(t, find(r, t));
        assertNotNull(desc(r, "Ashu rank 1")); assertNotNull(desc(r, "Rahul rank 2")); assertNotNull(desc(r, "Rahul is online")); assertNotNull(desc(r, "Ashu is offline"));
        assertTrue(texts.toString(), texts.contains("2 of 5  ▲2")); assertTrue(texts.contains("1 trade  ▼2"));
        for (TextView t : tv(r)) if (t.getText().toString().equals("50") && t.hasOnClickListeners()) { t.performClick(); break; }
        Intent li = next(a); assertEquals("member:Ashu:done", li.getStringExtra("key")); assertEquals("range=today", li.getStringExtra("query"));
        // The page dates move everything; a list opened then has the same dates.
        find(r, "Yesterday").performClick(); idle(3);
        assertNull("only today has a forecast", find(r, "Expected by"));
        find(r, "93").performClick();
        li = next(a); assertEquals("range=yesterday", li.getStringExtra("query")); assertEquals("member:Rahul:done:=choice", li.getStringExtra("key"));
        find(r, "78").performClick(); assertEquals("msg:sent:angel", next(a).getStringExtra("key"));
        find(r, "Today").performClick(); idle(3);
        desc(r, "Alerts").performClick(); assertEquals("alerts", next(a).getStringExtra("mode"));
        desc(r, "Agent wallet").performClick(); assertEquals("wallet", next(a).getStringExtra("mode")); desc(r, "Duty & alarm").performClick(); assertEquals("duty", next(a).getStringExtra("mode"));
        desc(r, "Online / Offline").performClick(); assertEquals("agents", next(a).getStringExtra("mode"));
        desc(r, "My photo").performClick(); assertEquals("profile", next(a).getStringExtra("mode"));
        desc(r, "Transfer chats").performClick(); idle(2); dialog().getListView().performItemClick(null, 2, 2); idle(2); assertEquals("moves", next(a).getStringExtra("mode")); desc(r, "Transfer chats").performClick(); idle(2); dialog().getListView().performItemClick(null, 3, 3); idle(2); assertEquals("history", next(a).getStringExtra("mode"));
        int asked = (int) server.log.stream().filter(x -> x.contains("/api/admin/stats")).count();
        desc(r, "Refresh").performClick(); idle(15); assertEquals(asked + 1, server.log.stream().filter(x -> x.contains("/api/admin/stats")).count());
        desc(r, "Chats of Rahul").performClick(); li = next(a); assertEquals(ListActivity.class.getName(), li.getComponent().getClassName()); assertEquals("Rahul", li.getStringExtra("asMember"));
        desc(r, "Transfer from Rahul").performClick(); li = next(a); assertEquals("transfer", li.getStringExtra("mode")); assertEquals("Rahul", li.getStringExtra("member"));
        // Custom dates reach the server.
        find(r, "Customize").performClick(); idle(3);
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

    private static JSONObject cu(String id, String name, String text, long mins, int unread, String trades, String status) throws Exception {
        long t = System.currentTimeMillis(), at = t - mins * 60000L;
        JSONObject u = new JSONObject().put("id", id).put("name", name).put("phone", "90000" + id).put("apps", new JSONArray().put("Choice FinX")).put("bonus", "step2").put("tradeStatus", status).put("tradeStatusAt", status.isEmpty() ? "" : FakeServer.iso(t - 7200000L)).put("tradeStatusBy", status.isEmpty() ? "" : "Rahul").put("tradeCampaign", "")
            .put("trades", new JSONObject(trades)).put("last", new JSONObject().put("text", text).put("direction", unread > 0 ? "in" : "out").put("time", FakeServer.iso(at))).put("lastTime", unread > 1 ? at + 60000 : at).put("unread", unread).put("assignedTo", "Rahul");
        return unread > 0 ? u.put("waitFrom", at) : u;
    }
    /** v7.5: the admin's chats as cards with the waiting time; every app with its own state. */
    @Test public void waitingCards() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        assertEquals("1m", ChatCard.waited(5000)); assertEquals("46m", ChatCard.waited(46 * 60000L)); assertEquals("59m", ChatCard.waited(3599999L)); assertEquals("1h 0m", ChatCard.waited(3600000L)); assertEquals("23h 59m", ChatCard.waited(1439 * 60000L)); assertEquals("1 day", ChatCard.waited(1440 * 60000L)); assertEquals("1 day", ChatCard.waited(2879 * 60000L)); assertEquals("2 days", ChatCard.waited(2880 * 60000L));
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); FakeServer server = new FakeServer(); login(server, ctx); ListActivity.DEFAULT_DATE = "any"; ListActivity.lastUsers = null; String P = "\"pending\"";
        server.tqUsers = new JSONArray().put(cu("51", "sharmila", "Gud morning", 46, 4, "{\"choice\":" + P + "}", "")).put(cu("52", "Prashant", "Hi", 104, 1, "{\"choice\":" + P + "}", "")).put(cu("53", "Sonu", "Ok, I will check", 154, 0, "{\"angel\":" + P + ",\"5paisa\":" + P + "}", ""))
            .put(cu("54", "Naveen", "3 app download kiye register kiye hai sir", 188, 12, "{\"choice\":" + P + ",\"5paisa\":\"payment_sent\"}", "")).put(cu("55", "Bhupendra Narayan Chaturvedi", "📷 Photo", 1160, 6, "{\"angel\":\"done\",\"choice\":" + P + ",\"5paisa\":" + P + "}", "")).put(cu("56", "Akash", "Hi", 1500, 12, "{}", "")).put(cu("57", "Shagun", "Facke", 4400, 3, "{\"angel\":" + P + ",\"choice\":" + P + ",\"5paisa\":" + P + "}", ""))
            .put(cu("61", "Amol", "Mil gaya", 300, 0, "{\"choice\":\"done\",\"angel\":\"done\"}", "done")).put(cu("62", "Karan", "Nahi", 300, 1, "{\"choice\":" + P + "}", "not_interested")).put(cu("63", "Zubair", "Ok", 90, 0, "{\"choice\":\"payment_sent\"}", "payment_sent"));
        ListActivity a = Robolectric.buildActivity(ListActivity.class, new Intent(ctx, ListActivity.class).putExtra("fromAdmin", true)).setup().get(); idle(30); View r = a.getWindow().getDecorView(); String out = System.getenv("SHOT_DIR");
        v0(r, 720, 1500, (out == null ? "/tmp" : out) + "/chats1.png"); v0(r, 720, 2500, (out == null ? "/tmp" : out) + "/chats4.png"); ListView lv = (ListView) list(r);
        assertNotNull(find(r, "7 users · 5 unread".replace("5", "6"))); assertNotNull(find(r, "46m")); assertNotNull(find(r, "1h 44m")); assertNotNull(find(r, "3h 8m")); assertEquals("newest first", "sharmila", ((ListActivity.User) lv.getAdapter().getItem(0)).name);
        assertNotNull(desc(r, "sharmila, waiting 46m")); assertNotNull("already answered: no waiting", desc(r, "Sonu"));
        for (TextView x : tv(desc(r, "Sonu"))) if (x.getText().toString().contains("m") && x.getText().toString().contains(":") && !x.getText().toString().startsWith("You")) assertTrue("the usual time is there", x.getWidth() > 20);
        find(r, "Angel").performClick(); idle(3); assertEquals("Sonu and Shagun; Angel is done for Bhupendra", 2, lv.getAdapter().getCount());
        v0(r, 720, 1500, (out == null ? "/tmp" : out) + "/chats2.png");
        find(r, "All apps").performClick(); idle(3); assertEquals(7, lv.getAdapter().getCount());
        find(r, "1\nNot Int").performClick(); idle(3); v0(r, 720, 1500, (out == null ? "/tmp" : out) + "/chats3.png"); assertNotNull(find(r, "Not interested"));
        find(r, "1\nDone").performClick(); idle(3); assertEquals(1, lv.getAdapter().getCount());
        find(r, "7\nActivate").performClick(); idle(3); lv.performItemClick(null, 0, 0); assertEquals(ChatActivity.class.getName(), next(a).getComponent().getClassName());
        desc(r, "Admin home").performClick(); assertEquals(AdminActivity.class.getName(), next(a).getComponent().getClassName());
        desc(r, "Log out").performClick(); idle(3); assertNotNull(dialog()); dialog().dismiss(); desc(r, "Filter").performClick(); idle(3); assertNotNull(dialog()); dialog().dismiss();
        // v7.6: every agent has the same cards, with his wallet, duty and score on top
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("role", "member").putString("member", "Rahul").apply(); ListActivity.lastUsers = null;
        for (int i = 0; i < server.tqUsers.length(); i++) { JSONObject u = server.tqUsers.getJSONObject(i); if (u.optString("tradeStatus").equals("done")) u.put("locked", true).put("last", JSONObject.NULL).put("unread", 0); }
        server.tqMe = new JSONObject().put("name", "Rahul").put("target", 20).put("wallet", 620).put("low", 20).put("upi", new JSONObject().put("sent", 7).put("limit", 20));
        ListActivity m = Robolectric.buildActivity(ListActivity.class).setup().get(); idle(30); r = m.getWindow().getDecorView(); lv = (ListView) list(r);
        v0(r, 720, 1500, (out == null ? "/tmp" : out) + "/agent1.png");
        assertNotNull(find(r, "All apps")); assertNotNull(desc(r, "sharmila, waiting 46m")); assertNotNull(desc(r, "Refresh")); assertNotNull(desc(r, "My wallet")); assertNull("no admin page for an agent", desc(r, "Admin home")); assertEquals(7, lv.getAdapter().getCount());
        find(r, "Angel").performClick(); idle(3); assertEquals(2, lv.getAdapter().getCount()); find(r, "All apps").performClick(); idle(3);
        find(r, "1\nDone").performClick(); idle(3); v0(r, 720, 1500, (out == null ? "/tmp" : out) + "/agent2.png"); assertNotNull(find(r, "Trade done, chat closed")); while (next(m) != null) { }
        lv.performItemClick(null, 0, 0); assertNull("a finished chat stays closed", next(m));
        find(r, "7\nActivate").performClick(); idle(3); lv.performItemClick(null, 0, 0); assertEquals(ChatActivity.class.getName(), next(m).getComponent().getClassName());
        desc(r, "Log out").performClick(); idle(3); assertNotNull(dialog()); dialog().dismiss(); server.stop(); ListActivity.lastUsers = null;
    }
    private static View list(View v) { if (v instanceof ListView) return v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { View x = list(((ViewGroup) v).getChildAt(i)); if (x != null) return x; } return null; }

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
        assertNotNull(find(r, "Select chats first")); assertNotNull(find(r, "Payment sent  1"));
        desc(r, "Filter No reply").performClick(); idle(3);
        find(r, "☐  Select all").performClick(); idle(3);
        if (out != null) v0(r, 720, 1500, out + "/transfer.png");
        String btn = find(r, "Transfer 3 chats").getText().toString(); assertEquals("Transfer 3 chats", btn); // Sofiya, Anu, Plain; "Old" is not interested
        find(r, "Transfer 3 chats").performClick(); idle(3);
        assertTrue(dialog().getListView().getAdapter().getItem(0).toString().startsWith("Ashu")); assertEquals("not to himself", 1, dialog().getListView().getAdapter().getCount());
        dialog().getListView().performItemClick(null, 0, 0); idle(3); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(20);
        JSONObject sent = server.assignCalls.get(0); assertEquals("Ashu", sent.getString("to")); assertEquals(3, sent.getJSONArray("ids").length()); assertFalse(sent.toString(), sent.getJSONArray("ids").toString().contains("\"333\""));

        TeamActivity g = Robolectric.buildActivity(TeamActivity.class, new Intent(ctx, TeamActivity.class).putExtra("mode", "give")).setup().get();
        r = g.getWindow().getDecorView(); idle(25);
        ((EditText) desc(r, "Users for Rahul")).setText("20"); ((EditText) desc(r, "Users for Ashu")).setText("15"); idle(2);
        assertNotNull(find(r, "Only 30 users left"));
        ((EditText) desc(r, "Users for Ashu")).setText("5"); idle(2);
        if (out != null) v0(r, 720, 1300, out + "/give.png");
        find(r, "Give 25 users").performClick(); idle(3); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(20);
        JSONArray gv = server.assignCalls.get(1).getJSONArray("give"); assertEquals(2, gv.length()); assertTrue(gv.toString(), gv.toString().contains("\"n\":20") && gv.toString().contains("\"n\":5"));

        server.accounts.put(new JSONObject().put("id", "rahul01").put("name", "Rahul").put("active", true)).put(new JSONObject().put("id", "ashu").put("name", "Ashu").put("active", false));
        TeamActivity i = Robolectric.buildActivity(TeamActivity.class, new Intent(ctx, TeamActivity.class).putExtra("mode", "ids")).setup().get();
        r = i.getWindow().getDecorView(); idle(25);
        assertNotNull(find(r, "ID: rahul01")); assertNotNull(find(r, "1 active")); assertNotNull(find(r, "Turn ID on"));
        if (out != null) v0(r, 720, 1100, out + "/ids.png");
        // v7.1: one tap for the training ID; only a name for a member; an error keeps what was written
        find(r, "Make a training ID").performClick(); idle(15); assertEquals("Training", server.accountCalls.get(0).getString("name")); assertEquals("", server.accountCalls.get(0).getString("id"));
        AlertDialog d1 = dialog(); assertNotNull(find(d1.getWindow().getDecorView(), "Password: abcd2345")); if (out != null) v0(d1.getWindow().getDecorView(), 640, 520, out + "/v71_login.png"); d1.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(3);
        Intent sh = Shadows.shadowOf(i).getNextStartedActivity(); assertEquals(Intent.ACTION_CHOOSER, sh.getAction()); assertTrue(((Intent) sh.getParcelableExtra(Intent.EXTRA_INTENT)).getStringExtra(Intent.EXTRA_TEXT).contains("ID: newid\nPassword: abcd2345"));
        assertNull("once is enough", find(r, "Make a training ID"));
        find(r, "+  Add new member").performClick(); idle(3); if (BuildConfig.IS_AAROHI) { dialog().getListView().performItemClick(null, 0, 0); idle(3); } List<EditText> ef = new ArrayList<>(); edits(dialog().getWindow().getDecorView(), ef); ef.get(0).setText("Taken"); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(15);
        assertNotNull(find(dialog().getWindow().getDecorView(), "A member with this name already has an ID")); ef.clear(); edits(dialog().getWindow().getDecorView(), ef); assertEquals("Taken", ef.get(0).getText().toString());
    }

    private static View sheet() { return org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(); }
    private static void code(String c) { for (char x : c.toCharArray()) desc(sheet(), "Digit " + x).performClick(); }
    /** v7.3: Edit, Delete, who gets the users, the four digits. A wrong code deletes nothing. */
    @Test public void deleteId() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication();
        FakeServer server = new FakeServer(); login(server, ctx); String out = System.getenv("SHOT_DIR");
        String[][] l = { { "abhay01", "Abhay Thakur", "64", "1" }, { "rahul01", "Rahul", "52", "1" }, { "prince01", "Prince", "31", "1" }, { "ashu", "Ashu", "0", "0" }, { "training", "Training", "0", "1" } };
        for (String[] x : l) server.accounts.put(new JSONObject().put("id", x[0]).put("name", x[1]).put("open", Integer.parseInt(x[2])).put("active", x[3].equals("1")));
        TeamActivity t = Robolectric.buildActivity(TeamActivity.class, new Intent(ctx, TeamActivity.class).putExtra("mode", "ids")).setup().get(); View r = t.getWindow().getDecorView(); idle(25);
        assertNotNull(find(r, "ID: rahul01  ·  52 open users")); assertNull(desc(r, "Delete Rahul")); if (out != null) v0(r, 720, 1280, out + "/del1.png");
        find(r, "Edit").performClick(); idle(2); if (out != null) v0(r, 720, 1280, out + "/del2.png");
        desc(r, "Delete Rahul").performClick(); idle(3);
        assertNotNull(find(sheet(), "Delete Rahul's ID?")); assertNotNull(find(sheet(), "52 open users go to")); assertNotNull("the one with the fewest, never one that is off", find(sheet(), "Prince  ▾")); if (out != null) v0(sheet(), 720, 860, out + "/del3.png");
        desc(sheet(), "Who gets the users").performClick(); idle(2); assertEquals("not himself, not Training, not an ID that is off", 2, dialog().getListView().getAdapter().getCount()); dialog().getListView().performItemClick(null, 1, 1); idle(2);
        View sh = find(sheet(), "Yes, delete") != null ? sheet() : null; if (sh == null) for (android.app.Dialog d : org.robolectric.shadows.ShadowDialog.getShownDialogs()) if (find(d.getWindow().getDecorView(), "Yes, delete") != null) sh = d.getWindow().getDecorView();
        assertNotNull(find(sh, "Abhay Thakur  ▾")); find(sh, "Yes, delete").performClick(); idle(3);
        code("123"); if (out != null) v0(sheet(), 720, 900, out + "/del4.png"); code("4"); idle(20);
        assertNotNull(find(sheet(), "Wrong password. Try again.")); assertEquals(5, server.accounts.length()); if (out != null) v0(sheet(), 720, 900, out + "/del5.png");
        code("0000"); idle(20);
        JSONObject c = server.accountCalls.get(server.accountCalls.size() - 1); assertEquals("rahul01", c.getString("id")); assertEquals("Abhay Thakur", c.getString("to")); assertEquals("0000", c.getString("code"));
        assertNotNull(find(r, "Rahul's ID deleted")); assertNotNull(find(r, "52 open users moved to Abhay Thakur")); assertNull(desc(r, "Delete Rahul")); if (out != null) v0(r, 720, 1280, out + "/del6.png");
        desc(r, "Delete Training").performClick(); idle(2); assertNull("a training ID has no users", desc(sheet(), "Who gets the users"));
    }

    /** v7.3: the pictures he looks at, with full numbers, on a usual phone. */
    @Test @Config(sdk = 34, qualifiers = "w411dp-h914dp-xhdpi") public void newHome() throws Exception {
        String out = System.getenv("SHOT_DIR"); if (out == null || !BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); FakeServer server = new FakeServer(); login(server, ctx); server.goal = 1000; server.big = true;
        AdminActivity a = Robolectric.buildActivity(AdminActivity.class).setup().get(); View r = a.getWindow().getDecorView(); idle(90);
        v0(r, 822, 1828, out + "/n1.png");
        View col = (View) find(r, "Hi, ").getParent().getParent().getParent();
        int[] w = { 822 }; for (int k = 0; k < 2; k++) {
            col.measure(View.MeasureSpec.makeMeasureSpec(w[0], View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); v0(r, w[0], col.getMeasuredHeight(), out + (k == 0 ? "/n2.png" : "/n3.png"));
        }
        desc(r, "Month").performClick(); idle(60); v0(r, 822, 1828, out + "/n4.png");
    }

    /** v8.6: the dates over the leaderboard and over the page are one choice. */
    private static void bothOn(View r, String on) {
        for (String[] d : AdminActivity.DATES) for (String w : new String[]{ "", "Leaderboard " }) {
            TextView t = (TextView) desc(r, w + d[1]); assertNotNull(w + d[1], t); assertEquals(w + d[1] + ", chosen " + on, d[1].equals(on), t.getBackground() != null);
        }
    }
    @Test @Config(sdk = 34, qualifiers = "w411dp-h914dp-xhdpi") public void boardDates() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        long k = Ui.parse("2026-12-31T22:10:00Z"); assertEquals("2026-12-01 2026-12-31", String.join(" ", AdminActivity.lastMonth(k)));
        assertEquals("2027-02-01 2027-02-28", String.join(" ", AdminActivity.lastMonth(Ui.parse("2027-03-31T17:30:00Z"))));
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR"); FakeServer server = new FakeServer(); login(server, ctx); server.goal = 1000; server.big = true;
        AdminActivity a = Robolectric.buildActivity(AdminActivity.class).setup().get(); View r = a.getWindow().getDecorView(); idle(90);
        bothOn(r, "Today");
        for (String s : new String[]{ "Yesterday", "7 days", "Month", "Today" }) { desc(r, "Leaderboard " + s).performClick(); idle(25); bothOn(r, s); }
        desc(r, "Yesterday").performClick(); idle(25); bothOn(r, "Yesterday");
        String[] lm = AdminActivity.lastMonth(System.currentTimeMillis()); server.log.clear();
        desc(r, "Leaderboard Last month").performClick(); idle(40); bothOn(r, "Last month");
        boolean asked = false; synchronized (server.log) { for (String x : server.log) if (x.contains("/api/admin/stats?range=custom&from=" + lm[0] + "&to=" + lm[1])) asked = true; }
        assertTrue("last month is asked with its dates " + server.log, asked);
        if (out != null) { View col = (View) find(r, "Hi, ").getParent().getParent().getParent(); for (int i = 0; i < 2; i++) { col.measure(View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); v0(r, 822, col.getMeasuredHeight(), out + "/v86_home.png"); } }
        for (int w : new int[]{ 720, 822 }) { // one line, every word whole, also on a narrow phone
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); org.robolectric.RuntimeEnvironment.setQualifiers("w" + w / 2 + "dp-h800dp-xhdpi");
            AdminActivity b = Robolectric.buildActivity(AdminActivity.class).setup().get(); View q = b.getWindow().getDecorView(); idle(60); v0(q, w, 1600, (out == null ? System.getProperty("java.io.tmpdir") : out) + "/v86_" + w + ".png");
            int top = -1; for (String[] d : AdminActivity.DATES) { TextView t = (TextView) desc(q, d[1]); if (top < 0) top = t.getTop(); assertEquals("one line", top, t.getTop()); assertEquals(1, t.getLineCount()); assertTrue(d[1] + " fits at " + w + ": " + t.getPaint().measureText(d[1]) + " in " + t.getWidth(), t.getPaint().measureText(d[1]) + 6 <= t.getWidth()); }
        }
        desc(r, "Leaderboard Customize").performClick(); idle(5); assertNotNull("asks the dates", org.robolectric.shadows.ShadowDialog.getLatestDialog()); bothOn(r, "Last month");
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
    private static void pin(View r, String pin) { for (char c : pin.toCharArray()) find(r, String.valueOf(c)).performClick(); }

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
        // v8.0: which trades, whose, which day; the count is asked before the download.
        desc(r, "Excel for Rahul").performClick(); Intent xi = next(a); assertEquals("excel", xi.getStringExtra("mode")); assertEquals("Rahul", xi.getStringExtra("member"));
        MoreActivity xa = Robolectric.buildActivity(MoreActivity.class, xi).setup().get(); View xr = xa.getWindow().getDecorView(); idle(15);
        assertNotNull(find(xr, "Today, Rahul, Angel trades")); assertNotNull(find(xr, "270 trades")); assertEquals("range=custom&from=" + today + "&to=" + today + "&key=trades:angel&member=Rahul&count=1", server.countCalls.get(0));
        desc(xr, "Angel and Choice, separate").performClick(); desc(xr, "Everyone").performClick(); desc(xr, "Yesterday").performClick(); idle(15); assertNotNull(find(xr, "Angel 56  +  Choice 214  =  270 trades")); if (out != null) v0(xr, 822, 1828, out + "/excelpage.png");
        find(xr, "Download Excel"); for (TextView t : tv(xr)) if (t.getText().toString().equals("Download Excel") && t.hasOnClickListeners()) t.performClick(); idle(15);
        assertEquals("range=custom&from=" + y1 + "&to=" + y1 + "&key=trades:split&title=" + Api.enc("Yesterday, Everyone, Angel + Choice, 2 sheets"), server.reportCalls.get(0)); server.reportCalls.clear();
        assertEquals("https://dash.example/report?t=x", Shadows.shadowOf(xa).getNextStartedActivity().getDataString());
        desc(r, "Team trade Excel").performClick(); assertEquals("", next(a).getStringExtra("member"));
        desc(r, "Trade message Excel").performClick(); idle(3);
        View dv = dialog().getWindow().getDecorView();
        for (String k : new String[]{ "Today", "Yesterday", "7 days", "This month", "Last month", "Customize", "Choose one day" }) assertNotNull(k, desc(dv, "Excel " + k));
        assertNull(find(dv, "Day before yesterday"));
        if (out != null) v0(dv, 680, 1100, out + "/excel.png");
        desc(dv, "Excel Yesterday").performClick(); idle(15);
        assertEquals("range=custom&from=" + y1 + "&to=" + y1 + "&key=msg:sent&title=Trade+message", server.reportCalls.get(0));
        assertEquals("https://dash.example/report?t=x", Shadows.shadowOf(a).getNextStartedActivity().getDataString());
        // Whole team trades (leaderboard) and accounts (top card) are two different files.
        desc(r, "Trade message Excel").performClick(); idle(3); desc(dialog().getWindow().getDecorView(), "Excel Last month").performClick(); idle(15);
        java.time.LocalDate m = java.time.LocalDate.parse(today).withDayOfMonth(1).minusMonths(1);
        assertEquals("range=custom&from=" + m + "&to=" + m.withDayOfMonth(m.lengthOfMonth()) + "&key=msg:sent&title=Trade+message", server.reportCalls.get(1));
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
        pin(rv, "111111"); idle(15);
        assertNotNull(find(rv, "Wrong password. 4 tries left")); assertNull(find(rv, "₹")); assertEquals("", Api.revenueToken);
        pin(rv, "246810"); idle(25);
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

    /** v6.5: the password is typed once, then the phone's own lock opens Revenue; a password changed elsewhere is asked again. */
    @Test public void revenuePhoneLock() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR");
        FakeServer server = new FakeServer(); login(server, ctx);
        Unlock.testKey = new javax.crypto.spec.SecretKeySpec(new byte[32], "AES");
        Shadows.shadowOf((android.app.KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE)).setIsDeviceSecure(true);
        org.robolectric.android.controller.ActivityController<RevenueActivity> rc = Robolectric.buildActivity(RevenueActivity.class).setup(); View rv = rc.get().getWindow().getDecorView(); idle(3);
        assertNotNull(find(rv, "Type it once")); assertNull(find(rv, "Use fingerprint")); assertFalse(Unlock.on(ctx));
        pin(rv, "246810"); idle(25); assertNotNull(find(rv, "₹74,020")); assertTrue(Unlock.on(ctx));
        assertFalse("not readable in the file", ctx.getSharedPreferences("aisha_unlock", Context.MODE_PRIVATE).getAll().toString().contains("246810"));
        rc.pause().stop().destroy();
        // Next time: the phone's lock is asked at once and covers the page without closing it.
        rc = Robolectric.buildActivity(RevenueActivity.class).setup(); rv = rc.get().getWindow().getDecorView(); idle(3);
        assertNotNull(find(rv, "Use fingerprint or phone lock")); assertNull(find(rv, "₹")); assertEquals("", Api.revenueToken);
        if (out != null) v0(rv, 720, 1500, out + "/pin_phone.png");
        rc.pause().stop(); assertFalse("the phone's PIN page may cover it", rc.get().isFinishing()); rc.restart().start().resume();
        java.lang.reflect.Method m = RevenueActivity.class.getDeclaredMethod("unlocked", boolean.class); m.setAccessible(true);
        m.invoke(rc.get(), false); idle(5); assertNull("cancelled: still closed", find(rv, "₹")); assertEquals("", Api.revenueToken);
        int calls = server.revenueCalls.size(); m.invoke(rc.get(), true); idle(5); assertEquals("only while it is asked", calls, server.revenueCalls.size());
        find(rv, "Use fingerprint").performClick(); m.invoke(rc.get(), true); idle(25); assertNotNull(find(rv, "₹74,020"));
        rc.pause().stop(); assertTrue(rc.get().isFinishing()); rc.destroy(); assertEquals("", Api.revenueToken);
        server.revPin = "135790";
        rc = Robolectric.buildActivity(RevenueActivity.class).setup(); rv = rc.get().getWindow().getDecorView(); m.invoke(rc.get(), true); idle(15);
        assertNotNull(find(rv, "The password was changed")); assertFalse(Unlock.on(ctx)); pin(rv, "135790"); idle(25); assertTrue(Unlock.on(ctx)); rc.pause().stop().destroy();
        Api.clearSession(ctx); assertFalse("logged out: forgotten", Unlock.on(ctx)); Unlock.testKey = null;
    }

    /** v6.5: a newer version is offered on the home screen, Later is quiet, a wrong file is never installed. */
    @Test public void updateInApp() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR");
        FakeServer server = new FakeServer(); login(server, ctx); Updater.reset();
        server.update = new JSONObject().put("code", BuildConfig.VERSION_CODE).put("name", "same");
        Robolectric.buildActivity(AdminActivity.class).setup(); idle(20); assertNull("same version: nothing", Updater.found);
        Updater.reset(); server.updateFile = "not an app".getBytes();
        server.update = new JSONObject().put("code", BuildConfig.VERSION_CODE + 1).put("name", "9.9").put("size", 900000).put("sha", "00").put("notes", new JSONArray().put("Faster chats").put("New colours"));
        org.robolectric.android.controller.ActivityController<AdminActivity> ac = Robolectric.buildActivity(AdminActivity.class).setup(); idle(20);
        View d = dialog().getWindow().getDecorView(); assertNotNull(find(d, "New update required")); assertNotNull(find(d, "Version 9.9 · 900 KB")); assertNotNull(find(d, "The app opens again after the update.\n\n•  Faster chats"));
        if (out != null) v0(d, 640, 760, out + "/update.png");
        Shadows.shadowOf(ctx.getPackageManager()).setCanRequestPackageInstalls(false);
        find(d, "Update").performClick(); idle(2); assertNotNull(find(d, "Allow updates")); find(d, "Open settings").performClick(); idle(2);
        Intent s, set = null; while ((s = Shadows.shadowOf(ac.get()).getNextStartedActivity()) != null) set = s; assertEquals(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, set.getAction());
        Shadows.shadowOf(ctx.getPackageManager()).setCanRequestPackageInstalls(true); ac.pause().resume(); idle(20); // back: starts by itself
        d = dialog().getWindow().getDecorView(); assertNotNull("damaged file", find(d, "The download was not complete"));
        assertTrue(ctx.getPackageManager().getPackageInstaller().getMySessions().isEmpty()); assertFalse(new java.io.File(ctx.getCacheDir(), "update.apk").exists());
        java.io.File f = new java.io.File(ctx.getCacheDir(), "x.apk"); try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(1); }
        try { Updater.check(ctx, f, "00", server.update); fail("not our app"); } catch (Exception e) { assertTrue(e.getMessage().contains("not a newer")); }
        assertNull("no way around it", find(d, "Later")); dialog().onBackPressed(); assertTrue(dialog().isShowing()); ac.pause().resume(); idle(5); assertTrue("comes back", dialog().isShowing());
        // Started again without internet: still closed. Not over an open chat. Taken back on the server: open again.
        ac.pause(); Updater.reset(); String base = Api.BASE; try { Api.BASE = "http://127.0.0.1:1"; org.robolectric.shadows.ShadowAlertDialog.reset();
            Robolectric.buildActivity(ChatActivity.class, new Intent(ctx, ChatActivity.class).putExtra("id", "111").putExtra("name", "Ravi").putExtra("tradeStatus", "")).setup(); idle(5); assertFalse("a chat goes on", dialog() != null && dialog().isShowing());
            Robolectric.buildActivity(MoreActivity.class, new Intent(ctx, MoreActivity.class).putExtra("mode", "profile")).setup(); idle(5); assertTrue(dialog().isShowing()); assertNotNull("without internet too", find(dialog().getWindow().getDecorView(), "New update required"));
        } finally { Api.BASE = base; }
        dialog().dismiss(); Updater.reset(); org.robolectric.shadows.ShadowAlertDialog.reset(); server.update = new JSONObject().put("code", 0); Robolectric.buildActivity(AdminActivity.class).setup(); idle(20); assertFalse("open again", dialog() != null && dialog().isShowing()); assertNull(Updater.found);
        Updater.reset();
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
        r = more(ctx, "agents"); assertNotNull(find(r, "Offline shows after 2 minutes away")); assertNotNull(find(r, "Online now")); assertNotNull(find(r, "Offline")); assertNotNull(find(r, "2h 14m today")); assertNotNull(find(r, "ID off")); assertNull("an ID that is off gets no message", desc(r, "Notify Ansh")); assertNotNull(find(r, "Last login"));
        assertNotNull(desc(r, "Times of Rahul")); assertNotNull(desc(r, "Refresh")); if (out != null) v0(r, 822, 1500, out + "/agents.png");
        assertNotNull(desc(r, "Praise Rahul")); desc(r, "Praise Rahul").performClick(); idle(2); desc(sheet(), "Send my message").performClick(); idle(3); assertEquals("empty is not sent", 0, server.praiseCalls.size()); ((EditText) desc(sheet(), "Your own message")).setText(" Bahut badhiya "); desc(sheet(), "Send my message").performClick(); idle(12); assertEquals("praise", server.praiseCalls.get(0).getString("kind")); assertEquals("Bahut badhiya", server.praiseCalls.get(0).getString("text"));
        desc(r, "Notify Abhay Thakur").performClick(); idle(2); desc(sheet(), "Send: " + Tell.NOTIFY[0]).performClick(); idle(12); assertEquals("notify", server.praiseCalls.get(server.praiseCalls.size() - 1).getString("kind"));
        find(r, "Offline 3").performClick(); assertNull(desc(r, "Praise Rahul")); assertNotNull(desc(r, "Notify Saniya")); find(r, "Online 1").performClick(); assertNotNull(desc(r, "Praise Rahul")); assertNull(desc(r, "Notify Saniya"));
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
    private static View me(Context ctx, String page) throws Exception { MeActivity m = Robolectric.buildActivity(MeActivity.class, new Intent(ctx, MeActivity.class).putExtra("page", page)).setup().get(); idle(25); return m.getWindow().getDecorView(); }
    private static View more(Context ctx, String mode) throws Exception { MoreActivity m = Robolectric.buildActivity(MoreActivity.class, new Intent(ctx, MoreActivity.class).putExtra("mode", mode)).setup().get(); idle(25); return m.getWindow().getDecorView(); }

    /** v6.2: wallet and duty screens of the admin, the agent's own wallet. */
    @Test public void walletAndDutyScreens() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR");
        FakeServer server = new FakeServer(); login(server, ctx);
        View r = more(ctx, "wallet"); assertNotNull(find(r, "Balance now ₹430")); assertNotNull(find(r, "₹1,880")); assertNotNull(find(r, "Given ₹2,000")); assertNotNull(find(r, "111 payments")); assertNotNull(find(r, "−₹50")); assertNotNull(find(r, "Below zero. Add money")); assertNotNull(find(r, "A wallet can go below zero")); assertNull(desc(r, "Edit alarm limit")); assertNotNull(find(r, "not fixed")); assertNotNull(find(r, "No money given, no payment yet"));
        desc(r, "Add money Abhay Thakur").performClick(); idle(3); View ad = dialog().getWindow().getDecorView(); ((EditText) desc(ad, "₹ amount")).setText("100"); assertNotNull(find(ad, "−₹50  +  ₹100  =  ₹50 new balance")); if (out != null) v0(ad, 720, 700, out + "/v81_add.png"); dialog().dismiss();
        if (out != null) v0(r, 720, 1700, out + "/wallet.png");
        desc(r, "Add money Rahul").performClick(); idle(3); ((EditText) desc(dialog().getWindow().getDecorView(), "₹ amount")).setText("500"); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(15);
        assertEquals(500, server.walletCalls.get(0).getInt("amount")); assertEquals("add", server.walletCalls.get(0).getString("kind")); assertEquals("Rahul", server.walletCalls.get(0).getString("name"));
        desc(r, "Set balance Rahul").performClick(); idle(3); dialog().getButton(android.content.DialogInterface.BUTTON_NEUTRAL).performClick(); idle(3); assertNotNull(find(dialog().getWindow().getDecorView(), "Now: ₹480")); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(15);
        JSONObject zero = server.walletCalls.remove(1); assertEquals(0, zero.getInt("set")); assertEquals("Rahul", zero.getString("name")); assertFalse(zero.has("amount"));
        desc(r, "Edit rates").performClick(); idle(3); ((EditText) desc(dialog().getWindow().getDecorView(), "Rate 5paisa")).setText("15"); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(15);
        assertEquals("{\"choice\":20,\"angel\":10,\"5paisa\":15,\"stocko\":0}", server.walletCalls.get(1).getJSONObject("rates").toString());
        MoreActivity wa = Robolectric.buildActivity(MoreActivity.class, new Intent(ctx, MoreActivity.class).putExtra("mode", "wallet")).setup().get(); idle(15); r = wa.getWindow().getDecorView(); desc(r, "Show Yesterday").performClick(); idle(15); desc(r, "Report Rahul").performClick(); Intent wi = Shadows.shadowOf(wa).getNextStartedActivity(); assertEquals("walletof", wi.getStringExtra("mode")); assertEquals(1, wi.getIntExtra("pday", 0));
        r = Robolectric.buildActivity(MoreActivity.class, wi).setup().get().getWindow().getDecorView(); idle(15); String yd = Ui.day(System.currentTimeMillis() - 86400000L); assertTrue(server.asked.get(server.asked.size() - 1), server.asked.contains("wallet name=Rahul&range=custom&from=" + yd + "&to=" + yd));
        for (String t : new String[]{ "Ravi  ·  Choice", "Wallet balance now −₹50", "By app", "74 payments", "₹1,480", "Every payment" }) assertNotNull(t, find(r, t)); if (out != null) v0(r, 720, 1700, out + "/v81_walletof.png");
        // v9.0: an amount the admin added is corrected on the report
        for (String t : new String[]{ "Money you added", "+₹400", Ui.at("d MMM, h:mm a", 1798605000000L) + "  ·  edited, was ₹200" }) assertNotNull(t, find(r, t)); int wc = server.walletCalls.size(); desc(r, "Edit ₹400 31 Dec").performClick(); idle(3); View dv = dialog().getWindow().getDecorView(); EditText ce = (EditText) desc(dv, "Correct amount"); assertEquals("400", ce.getText().toString());
        ce.setText("1000"); assertNotNull(find(dv, "−₹50  +  ₹600  =  ₹550 new balance")); ce.setText("300"); assertNotNull(find(dv, "−₹50  −  ₹100  =  −₹150 new balance")); ce.setText("780"); if (out != null) v0(dv, 720, 900, out + "/v90_edit.png"); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(15);
        JSONObject ej = server.walletCalls.remove(wc); assertEquals("Rahul", ej.getString("name")); assertEquals(1798693190196L, ej.getLong("edit")); assertEquals(400, ej.getInt("was")); assertEquals(780, ej.getInt("amount"));
        r = more(ctx, "duty"); assertNotNull(find(r, "9:30 AM – 3:30 PM")); assertNotNull(find(r, "⚠ Not allowed on the phone yet: battery")); assertNotNull(find(r, "Day off")); if (out != null) v0(r, 720, 1500, out + "/duty.png");
        ((Switch) desc(r, "Duty Rahul")).setChecked(false); idle(15); assertFalse(server.adminDuty.get(0).getBoolean("on")); assertEquals("Rahul", server.adminDuty.get(0).getString("name"));
        // v8.2: the three rules
        server.adminDuty.clear(); r = more(ctx, "duty"); ((Switch) desc(r, "Offline alarm")).setChecked(false); idle(3); dialog().getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick(); idle(5); assertTrue("cancel changes nothing", server.adminDuty.isEmpty() && ((Switch) desc(r, "Offline alarm")).isChecked());
        ((Switch) desc(r, "Offline alarm")).setChecked(false); idle(3); if (out != null) v0(dialog().getWindow().getDecorView(), 720, 500, out + "/v82_off.png"); Shadows.shadowOf(dialog()).clickOnItem(0); idle(15);
        assertEquals("alarm", server.adminDuty.get(0).getString("switch")); assertFalse(server.adminDuty.get(0).getBoolean("on")); assertTrue(server.adminDuty.get(0).getBoolean("today")); assertNotNull(find(r, "Off today, on again tomorrow"));
        ((Switch) desc(r, "Warning and fine")).setChecked(false); idle(3); Shadows.shadowOf(dialog()).clickOnItem(1); idle(15); assertFalse(server.adminDuty.get(1).getBoolean("today")); assertNotNull(find(r, "Off until you turn it on")); assertTrue(((Switch) desc(r, "Auto transfer")).isChecked()); if (out != null) v0(r, 720, 1700, out + "/v82_duty.png");
        ((Switch) desc(r, "Offline alarm")).setChecked(true); idle(15); assertTrue(server.adminDuty.get(2).getBoolean("on"));
        assertEquals("", MoreActivity.ready("v=6.2,n=1,e=1,b=1,f=1"));
        r = more(ctx, "mywallet"); assertNotNull(find(r, "₹480")); if (out != null) v0(r, 720, 1000, out + "/mywallet.png");
    }

    private static String solve(View r) { String[] x = find2(r, " = ?").split(" "); int a = Integer.parseInt(x[0]), b = Integer.parseInt(x[2]); return String.valueOf(x[1].equals("+") ? a + b : a * b); }
    private static String find2(View r, String end) { for (TextView t : tv(r)) if (t.getText().toString().endsWith(end)) return t.getText().toString(); return null; }
    private static void type(View r, String n) { for (char c : n.toCharArray()) desc(r, "Key " + c).performClick(); desc(r, "Key OK").performClick(); }

    private static void member(FakeServer server, Context ctx) { login(server, ctx); ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("role", "member").putString("member", "Rahul").apply(); Duty.front = false; }

    /** v6.2: the amount in the payment, a stopped payment, and the amount of an app that is not fixed. */
    @Test public void walletPayment() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); FakeServer server = new FakeServer(); member(server, ctx); server.wallet = true;
        ChatActivity c = Robolectric.buildActivity(ChatActivity.class, new Intent(ctx, ChatActivity.class).putExtra("id", "111").putExtra("name", "Ravi").putExtra("tradeStatus", "")).setup().get(); View r = c.getWindow().getDecorView(); idle(15);
        Bitmap b = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888); java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.PNG, 100, o); android.net.Uri u = android.net.Uri.parse("content://test/p.png");
        Shadows.shadowOf(c.getContentResolver()).registerInputStreamSupplier(u, () -> new java.io.ByteArrayInputStream(o.toByteArray()));
        for (int k = 0; k < 2; k++) {
            find(r, "💰 Payment").performClick(); idle(15);
            assertEquals("Choice   ₹20", dialog().getListView().getAdapter().getItem(0)); assertEquals("5paisa   (enter amount)", dialog().getListView().getAdapter().getItem(1));
            dialog().getListView().performItemClick(null, k, k); idle(3); c.onActivityResult(8, android.app.Activity.RESULT_OK, new Intent().setData(u)); idle(20);
            View d = dialog().getWindow().getDecorView();
            if (k == 0) { assertNotNull(find(d, "₹20 will be taken from your wallet")); server.payStatus = 409; }
            else { ((EditText) desc(d, "Payment amount")).setText("15"); server.payStatus = 200; }
            dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(20);
            if (k == 0) { assertNotNull(find(dialog().getWindow().getDecorView(), "Not enough money in your wallet")); assertNotNull("still open for a payment", find(r, "💰 Payment")); }
        }
        assertEquals("Not enough money in your wallet. Balance ₹10, Choice needs ₹20. The admin has been informed", Api.english("Wallet mein sirf ₹10 hai, Choice ke liye ₹20 chahiye. Admin ko bata diya hai"));
        assertEquals(2, server.paymentCalls.size()); assertEquals(15, server.paymentCalls.get(1).getInt("amount")); assertFalse(server.paymentCalls.get(0).has("amount"));
    }

    /** v6.2: rings when he is on duty and not in the app, stops when he opens it or gets the day off. */
    @Test public void dutyAlarm() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); FakeServer server = new FakeServer(); member(server, ctx); Duty.login(ctx);
        long now = System.currentTimeMillis(), min = 60000;
        Duty.Day d = new Duty.Day(); d.on = true; d.known = true; d.start = now; d.end = now + 360 * min;
        assertEquals("start time", now, Duty.due(d, 0, false, now - min, 5 * min)); assertEquals("left before the start", now, Duty.due(d, now - 90 * min, false, now, 5 * min));
        assertEquals("5 minutes after he left", now + 25 * min, Duty.due(d, now + 20 * min, false, now + 21 * min, 5 * min)); assertEquals("in the app", 0, Duty.due(d, 0, true, now + min, 5 * min));
        assertEquals("over", 0, Duty.due(d, 0, false, d.end, 5 * min)); assertEquals("5 minutes end after the work time", 0, Duty.due(d, d.end - 2 * min, false, d.end - min, 5 * min)); d.on = false; assertEquals("day off", 0, Duty.due(d, 0, false, now + min, 5 * min));

        android.content.SharedPreferences p = ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE);
        server.dutyOn = true; Duty.ask(ctx, 5000);
        p.edit().putLong("duty_left", now - 2 * min).apply(); assertFalse("only 2 minutes", Duty.ringNow(ctx));
        Duty.plan(ctx); assertEquals(now + 3 * min, Shadows.shadowOf((android.app.AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE)).getNextScheduledAlarm().triggerAtTime, 5000);
        p.edit().putLong("duty_left", now - 6 * min).apply(); assertTrue(Duty.ringNow(ctx));
        org.robolectric.android.controller.ServiceController<AlarmService> sc = Robolectric.buildService(AlarmService.class, new Intent(ctx, AlarmService.class).putExtra("mode", "duty")).create().startCommand(0, 1); idle(15);
        assertNotNull("rings", AlarmService.words()); assertEquals("duty", AlarmService.words()[2]);
        String out = System.getenv("SHOT_DIR");
        AlarmActivity al = Robolectric.buildActivity(AlarmActivity.class).setup().get(); View r = al.getWindow().getDecorView(); assertNotNull(find(r, "Duty time!")); assertNull("an agent cannot stop it", find(r, "Stop"));
        assertEquals("away: one sum", 1, Duty.sums(ctx)); al.onBackPressed(); assertFalse(al.isFinishing());
        // Opening the app some other way leads to the sum; the alarm goes on.
        org.robolectric.android.controller.ActivityController<ListActivity> bc = Robolectric.buildActivity(ListActivity.class).setup(); ListActivity by = bc.get(); idle(5); bc.pause().stop(); assertTrue(by.isFinishing()); assertFalse(Duty.front); assertNotNull(AlarmService.words());
        Intent n, last = null; while ((n = Shadows.shadowOf(by).getNextStartedActivity()) != null) last = n; assertEquals(AlarmActivity.class.getName(), last.getComponent().getClassName());
        type(r, "999"); assertNotNull("wrong: goes on", AlarmService.words()); assertNotNull(find(r, "Wrong answer")); assertEquals(1, Duty.sums(ctx));
        type(r, solve(r)); idle(5); assertNull("right: silent", AlarmService.words()); assertTrue(al.isFinishing()); assertEquals(ListActivity.class.getName(), next(al).getComponent().getClassName());
        assertFalse("5 minutes to be in the app", Duty.ringNow(ctx)); assertEquals(0, Duty.sums(ctx));
        // Start of the day: three in a row, a wrong one starts again.
        p.edit().remove("duty_left").apply(); Robolectric.buildService(AlarmService.class, new Intent(ctx, AlarmService.class).putExtra("mode", "duty")).create().startCommand(0, 1); idle(15);
        assertEquals(3, Duty.sums(ctx)); al = Robolectric.buildActivity(AlarmActivity.class).setup().get(); r = al.getWindow().getDecorView(); if (out != null) v0(r, 720, 1280, out + "/alarm.png");
        type(r, solve(r)); assertEquals(2, Duty.sums(ctx)); assertNotNull(find(r, "Question 2 of 3")); type(r, "999"); assertEquals(3, Duty.sums(ctx));
        type(r, solve(r)); type(r, solve(r)); assertNotNull(AlarmService.words()); type(r, solve(r)); idle(5); assertNull(AlarmService.words());
        org.robolectric.android.controller.ActivityController<ListActivity> lc = Robolectric.buildActivity(ListActivity.class).setup(); idle(10);
        assertTrue(Duty.front); assertNull("he is in the app: silent", AlarmService.words()); assertTrue(server.dutyCalls.toString(), server.dutyCalls.stream().anyMatch(x -> x.contains("phone")));
        lc.pause().stop(); Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1500)); idle(10);
        assertFalse(Duty.front); assertTrue(server.dutyCalls.toString(), server.dutyCalls.contains("{\"away\":true}")); assertFalse(server.dutyCalls.contains("NOT-BACKGROUND"));
        // Logged out, still on duty: rings; day off: silent.
        Api.clearSession(ctx); p.edit().putLong("duty_left", now - 6 * min).apply(); assertTrue(Duty.agent(ctx));
        Robolectric.buildService(AlarmService.class, new Intent(ctx, AlarmService.class).putExtra("mode", "duty")).create().startCommand(0, 1); idle(15); assertNotNull(AlarmService.words());
        al = Robolectric.buildActivity(AlarmActivity.class).setup().get(); r = al.getWindow().getDecorView(); type(r, solve(r)); idle(3); assertNotNull("logged out: rings until the login", AlarmService.words()); assertNotNull(find(r = al.getWindow().getDecorView(), "Now log in"));
        server.dutyOn = false; Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(21)); idle(15); assertNull("day off", AlarmService.words()); assertEquals(0, Duty.sums(ctx));
        java.util.Random rnd = new java.util.Random(1); for (int k = 0; k < 500; k++) { String[] q = Duty.sum(rnd); String[] x = q[0].split(" "); int g = Integer.parseInt(x[0]), h = Integer.parseInt(x[2]); assertEquals(q[1], String.valueOf(x[1].equals("+") ? g + h : g * h)); }
    }

    /** v6.8: the agent's top of the list, going offline with permission, a teammate's payment, the profile. */
    @Test public void agentPanel() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR"); FakeServer server = new FakeServer(); member(server, ctx); Duty.login(ctx); long now = System.currentTimeMillis();
        server.meNow = FakeServer.o("name", "Rahul", "target", 5, "wallet", 480, "low", 20, "upi", FakeServer.o("sent", 18, "limit", 40, "banks", 2), "duty", server.duty(), "help", FakeServer.o("todo", new org.json.JSONArray().put(FakeServer.o("id", "h1", "chatId", "111", "user", "Ravi", "app", "choice", "appName", "Choice", "rs", 20, "from", "Abhay Thakur", "to", "Rahul", "status", "open", "t", now)), "mine", new org.json.JSONArray()));
        ListActivity l = Robolectric.buildActivity(ListActivity.class).setup().get(); idle(25); View r = l.getWindow().getDecorView();
        assertNotNull(find(r, "₹480")); assertNotNull(find(r, "18 / 40")); assertNotNull(find(r, "Duty till")); assertNotNull(find(r, "Abhay Thakur asks you to pay")); if (out != null) v0(r, 720, 1500, out + "/v68_list.png");
        find(r, "Go offline").performClick(); idle(3); dialog().getListView().performItemClick(null, 1, 1); idle(15); assertEquals(30, server.v68.get(0).getInt("mins")); assertEquals("pending", Duty.saved(ctx).getJSONObject("break").getString("status"));
        find(r, "Open").performClick(); Intent i = Shadows.shadowOf(l).getNextStartedActivity(); assertEquals("Abhay Thakur", i.getStringExtra("helpFrom"));
        server.wallet = true; ChatActivity c = Robolectric.buildActivity(ChatActivity.class, i).setup().get(); idle(15); r = c.getWindow().getDecorView(); assertNotNull(find(r, "Wallet ₹480")); assertNotNull(find(r, "Payment for Abhay Thakur's user")); assertNull("only the payment", find(r, "✅ Done")); if (out != null) v0(r, 720, 1280, out + "/v68_help.png");
        find(r, "💰 Pay Choice").performClick(); idle(15); assertEquals("goes to the photo at once", Intent.ACTION_CHOOSER, Shadows.shadowOf(c).getNextStartedActivityForResult().intent.getAction());
        // his own chat, limit used: a teammate
        Mine.me.getJSONObject("upi").put("sent", 40); c = Robolectric.buildActivity(ChatActivity.class, new Intent(ctx, ChatActivity.class).putExtra("id", "111").putExtra("name", "Ravi").putExtra("tradeStatus", "")).setup().get(); idle(15); r = c.getWindow().getDecorView();
        find(r, "💰 Payment").performClick(); idle(15); assertNotNull(find(dialog().getWindow().getDecorView(), "You sent 40 payments")); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(5); dialog().getListView().performItemClick(null, 0, 0); idle(15);
        assertEquals("Abhay Thakur   (UPI today 3 / 40)", dialog().getListView().getAdapter().getItem(0)); dialog().getListView().performItemClick(null, 0, 0); idle(15);
        JSONObject h = server.v68.get(server.v68.size() - 1); assertEquals("Abhay Thakur", h.getString("to")); assertEquals("choice", h.getString("app")); assertEquals("111", h.getString("chatId"));
        r = me(ctx, "me"); assertNotNull(find(r, "Break asked, waiting for the admin")); r = me(ctx, "duty"); assertNotNull(find(r, "Asked for 30 min"));
    }

    /** v8.3: the agent adds his bank account on his profile, the admin copies it. */
    @Test public void bankAccount() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR"); FakeServer server = new FakeServer(); member(server, ctx);
        View r = me(ctx, "me"); assertNotNull(find(r, "Not added")); r = me(ctx, "bank"); assertNotNull(find(r, "Add your bank account. Your earnings are sent to it.")); if (out != null) v0(r, 720, 1100, out + "/v86_bank0.png");
        desc(r, "Edit bank account").performClick(); idle(3); View f = sheet(); TextView save = find(f, "Save");
        ((EditText) desc(f, "Account holder name")).setText("Rahul Kumar"); ((EditText) desc(f, "Bank name")).setText("State Bank of India"); ((EditText) desc(f, "Account number")).setText("123456789012"); ((EditText) desc(f, "Account number again")).setText("123456789013"); ((EditText) desc(f, "IFSC code")).setText("SBIN");
        save.performClick(); idle(5); assertNotNull(find(f, "The two account numbers are not the same")); assertNull(server.bank);
        ((EditText) desc(f, "Account number again")).setText("123456789012"); save.performClick(); idle(15); assertNotNull("the server's reason", find(f, "The IFSC code is not right. Example: SBIN0001234")); assertTrue(save.isEnabled()); if (out != null) v0(f, 720, 1100, out + "/v86_bankform.png");
        ((EditText) desc(f, "IFSC code")).setText("SBIN0001234"); save.performClick(); idle(15); assertEquals("123456789012", server.bank.getString("account"));
        assertNotNull(find(r, "••••  •••• 9012")); assertNull("not in full on his screen", find(r, "123456789012"));
        login(server, ctx); r = more(ctx, "banks"); assertNotNull(find(r, "1 of 2 agents added")); assertNotNull(find(r, "Not added yet. The agent adds it on his profile.")); desc(r, "Copy Account number").performClick();
        assertEquals("123456789012", String.valueOf(((android.content.ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip().getItemAt(0).getText())); if (out != null) v0(r, 720, 1200, out + "/v83_banks.png");
        r = more(ctx, "earnings"); assertNotNull(find(r, "Bank accounts"));
        MoreActivity eo = Robolectric.buildActivity(MoreActivity.class, new Intent(ctx, MoreActivity.class).putExtra("mode", "earnof").putExtra("name", "Rahul")).setup().get(); idle(15); assertNotNull(find(eo.getWindow().getDecorView(), "SBIN0001234"));
    }

    /** v8.4: UPI ID of the agent, a screenshot shared from the payment app, funds and advance, gallery. */
    @Test public void payAgents() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR"); FakeServer server = new FakeServer(); member(server, ctx); server.advance = 1000;
        View r = me(ctx, "bank"); assertNotNull(find(r, "Add your UPI ID. The admin can also pay you on it."));
        desc(r, "Edit UPI ID").performClick(); idle(3); View f = sheet(); ((EditText) desc(f, "UPI ID")).setText("rahul"); find(f, "Save").performClick(); idle(15); assertNotNull(find(f, "The UPI ID is not right. Example: name@okaxis"));
        ((EditText) desc(f, "UPI ID")).setText("rahul@okaxis"); find(f, "Save").performClick(); idle(15); assertNotNull(find(r, "rahul@okaxis")); assertNotNull("bank still asked", find(r, "Add your bank account. Your earnings are sent to it.")); if (out != null) v0(r, 720, 1100, out + "/v86_bank.png");
        // an agent cannot take a screenshot in
        android.net.Uri u = android.net.Uri.parse("content://test/pay.png"); Shadows.shadowOf(ctx.getContentResolver()).registerInputStreamSupplier(u, () -> new java.io.ByteArrayInputStream(FakeServer.shot()));
        Intent share = new Intent(Intent.ACTION_SEND).setClass(ctx, ShareActivity.class).setType("image/png").putExtra(Intent.EXTRA_STREAM, u); ShareActivity s = Robolectric.buildActivity(ShareActivity.class, share).setup().get(); idle(15); assertTrue(s.isFinishing()); assertNull(next(s)); assertFalse(ShareActivity.file(ctx).exists());
        android.content.ComponentName me = new android.content.ComponentName(ctx, ShareActivity.class); android.content.pm.PackageManager pm = ctx.getPackageManager();
        login(server, ctx); AdminActivity a = Robolectric.buildActivity(AdminActivity.class).setup().get(); idle(25); assertEquals(android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED, pm.getComponentEnabledSetting(me)); View h = a.getWindow().getDecorView(); assertNotNull(desc(h, "Paid to agents")); if (out != null) v0(h, 720, 2600, out + "/v84_home.png");
        desc(h, "Paid to agents").performClick(); assertEquals("paid", next(a).getStringExtra("mode"));
        s = Robolectric.buildActivity(ShareActivity.class, share).setup().get(); for (int i = 0; i < 10 && !s.isFinishing(); i++) idle(15); Intent i = next(s); assertEquals("paypick", i.getStringExtra("mode")); assertTrue(ShareActivity.file(ctx).exists());
        MoreActivity p = Robolectric.buildActivity(MoreActivity.class, i).setup().get(); idle(25); r = p.getWindow().getDecorView(); assertNotNull(find(r, "UPI and bank not added")); if (out != null) v0(r, 720, 1280, out + "/v84_pick.png");
        desc(r, "Send to Rahul").performClick(); i = next(p); assertEquals("payform", i.getStringExtra("mode")); p = Robolectric.buildActivity(MoreActivity.class, i).setup().get(); idle(15); r = p.getWindow().getDecorView(); assertNotNull(desc(r, "Payment screenshot"));
        find(r, "Save and send to Rahul").performClick(); idle(10); assertEquals("no amount", 0, server.paid.length()); ((EditText) desc(r, "₹ amount")).setText("5000"); find(r, "Save and send to Rahul").performClick(); idle(10); assertEquals("no type", 0, server.paid.length());
        desc(r, "Type Funds").performClick(); ((EditText) desc(r, "Note")).setText("Aaj ke Choice trade ke liye"); if (out != null) v0(r, 720, 1500, out + "/v84_form.png"); find(r, "Save and send to Rahul").performClick(); for (int k = 0; k < 10 && !p.isFinishing(); k++) idle(15);
        assertEquals(1, server.paid.length()); JSONObject o = server.paid.getJSONObject(0); assertEquals(5000, o.getInt("amount")); assertEquals("funds", o.getString("kind")); assertTrue(o.getString("imageBase64").startsWith("/9j/")); assertTrue(o.getString("id").length() >= 16); assertFalse("not kept on the phone", ShareActivity.file(ctx).exists()); i = next(p); assertEquals("payof", i.getStringExtra("mode"));
        // by hand, without a screenshot
        p = Robolectric.buildActivity(MoreActivity.class, new Intent(ctx, MoreActivity.class).putExtra("mode", "payform").putExtra("name", "Rahul")).setup().get(); idle(5); View q = p.getWindow().getDecorView(); assertNotNull(find(q, "+  Add screenshot")); ((EditText) desc(q, "₹ amount")).setText("1000"); desc(q, "Type Advance").performClick(); find(q, "Save and send to Rahul").performClick(); idle(25); assertEquals(2, server.paid.length()); assertTrue(p.isFinishing());
        p = Robolectric.buildActivity(MoreActivity.class, i).setup().get(); idle(40); r = p.getWindow().getDecorView(); assertNotNull(find(r, "Only UPI added")); assertNotNull(find(r, "Aaj ke Choice trade ke liye")); if (out != null) v0(r, 720, 1700, out + "/v84_agent.png");
        desc(r, "Copy UPI ID").performClick(); assertEquals("rahul@okaxis", String.valueOf(((android.content.ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip().getItemAt(0).getText()));
        desc(r, "Pay with UPI").performClick(); Intent pay = Shadows.shadowOf(p).getNextStartedActivity().getParcelableExtra(Intent.EXTRA_INTENT); assertEquals("rahul@okaxis", pay.getData().getQueryParameter("pa")); assertNull("he types the amount himself", pay.getData().getQueryParameter("am"));
        MoreActivity pf = Robolectric.buildActivity(MoreActivity.class, new Intent(ctx, MoreActivity.class).putExtra("mode", "payform").putExtra("name", "Rahul")).setup().get(); idle(5); q = pf.getWindow().getDecorView(); desc(q, "Type Salary").performClick(); idle(20); assertNotNull(find(q, "Left to pay")); assertEquals("filled in by itself", "11441", ((EditText) desc(q, "₹ amount")).getText().toString()); if (out != null) v0(q, 720, 1900, out + "/v85_salary.png");
        desc(q, "Type Advance").performClick(); assertEquals("", ((EditText) desc(q, "₹ amount")).getText().toString()); assertNull(find(q, "Left to pay")); desc(q, "Type Salary").performClick(); find(q, "Save and send to Rahul").performClick(); idle(25); assertEquals("2026-12", server.paid.getJSONObject(0).getString("month")); assertEquals("salary", server.paid.getJSONObject(0).getString("kind"));
        MoreActivity pp = Robolectric.buildActivity(MoreActivity.class, i).setup().get(); idle(30); assertNotNull(find(pp.getWindow().getDecorView(), "All paid ✓")); assertNotNull(find(pp.getWindow().getDecorView(), "For December 2026")); if (out != null) v0(pp.getWindow().getDecorView(), 720, 1700, out + "/v85_paid.png"); server.paid.remove(0);
        r = more(ctx, "gallery"); idle(25); for (String t : new String[]{ "₹6,000", "Funds ₹5,000", "Advance ₹1,000", "2 payments", "No screenshot" }) assertNotNull(t, find(r, t)); if (out != null) v0(r, 720, 1700, out + "/v84_gallery.png"); desc(r, "Type Advance").performClick(); idle(5); assertEquals(0, count(r, "₹5,000")); desc(r, "Only Neon").performClick(); idle(5); assertNotNull(find(r, "No payment in these dates."));
        r = more(ctx, "paid"); assertNotNull(find(r, "₹6,000")); assertNotNull(find(r, "Open gallery")); if (out != null) v0(r, 720, 1500, out + "/v84_paid.png");
        r = p.getWindow().getDecorView(); desc(r, "Delete payment ₹1,000").performClick(); idle(3); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(25); assertEquals(1, server.paid.length()); assertNull(desc(r, "Delete payment ₹1,000"));
        MoreActivity eo = Robolectric.buildActivity(MoreActivity.class, new Intent(ctx, MoreActivity.class).putExtra("mode", "earnof").putExtra("name", "Rahul")).setup().get(); idle(15); for (String t : new String[]{ "₹3,162", "Total advance", "Left to pay", "₹2,162", "Date by date" }) assertNotNull(t, find(eo.getWindow().getDecorView(), t)); if (out != null) v0(eo.getWindow().getDecorView(), 720, 2700, out + "/v84_earnof.png");
        member(server, ctx); assertEquals("logged out: not in the Share list", android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(me)); r = me(ctx, "received"); idle(20); for (String t : new String[]{ "Funds", "Customize", "₹5,000", "Last 7 days" }) assertNotNull(t, find(r, t)); assertNotNull(find(r, "Aaj ke Choice trade ke liye")); if (out != null) v0(r, 720, 1300, out + "/v86_received.png"); desc(r, "Only Advance").performClick(); idle(3); assertNull(find(r, "Aaj ke Choice trade ke liye"));
    }

    /** v8.6: the new profile: today first, the total of chosen days below, and a page each for earnings and history. */
    @Test public void profile86() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR"); FakeServer server = new FakeServer(); member(server, ctx); server.advance = 1000;
        MeActivity m = Robolectric.buildActivity(MeActivity.class, new Intent(ctx, MeActivity.class)).setup().get(); idle(30); View r = m.getWindow().getDecorView(); for (String t : new String[]{ "Today's earning", "₹60", "4 trades", "Total, December", "₹3,162", "Left to get", "₹2,162", "My earnings", "History", "Received from admin", "Bank account", "UPI ID", "Duty and break", "My wallet", "Payments to users" }) assertNotNull(t, find(r, t)); if (out != null) v0(r, 720, 1780, out + "/v86_profile.png");
        desc(r, "Choose the days of the total").performClick(); idle(3); assertEquals(6, dialog().getListView().getAdapter().getCount()); assertEquals("Customize", dialog().getListView().getAdapter().getItem(5)); dialog().getListView().performItemClick(null, 2, 2); idle(20); assertNotNull(find(r, "Total, Last 7 days")); assertEquals("kept", 2, ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).getInt("me_total", 0));
        desc(r, "My earnings").performClick(); assertEquals("earn", next(m).getStringExtra("page")); desc(r, "Change my photo").performClick(); assertEquals("profile", next(m).getStringExtra("mode"));
        r = me(ctx, "earn"); for (String t : new String[]{ "Today", "Yesterday", "Last 7 days", "This month", "Last month", "Customize", "Total earning, December", "121 trades × ₹25", "9 shared × ₹18", "Left to get", "₹2,162", "29 Dec", "Total" }) assertNotNull(t, find(r, t)); if (out != null) v0(r, 720, 1700, out + "/v86_earnings.png");
        desc(r, "Show Yesterday").performClick(); idle(15); assertNull("only a whole month has something left to get", find(r, "Left to get")); desc(r, "Show Customize").performClick(); idle(3); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(15); String t0 = Ui.day(System.currentTimeMillis()); assertTrue(server.asked.contains("earnings range=custom&from=" + t0 + "&to=" + t0));
        r = me(ctx, "history"); assertNotNull(find(r, "Ravi")); assertNotNull(find(r, "Fine")); assertNull("older days are closed", find(r, "Kiran")); if (out != null) v0(r, 720, 1280, out + "/v86_history.png"); find(r, "Shared").performClick(); idle(3); assertNull(find(r, "Ravi")); assertNotNull(find(r, "Neha")); find(r, "All").performClick(); idle(3); ((EditText) desc(r, "Search")).setText("kir"); idle(3); assertNotNull(find(r, "Kiran")); assertNull(find(r, "Ravi"));
        // the one ID with hidden earnings
        member(server, ctx); server.hidden = true; m = Robolectric.buildActivity(MeActivity.class, new Intent(ctx, MeActivity.class)).setup().get(); idle(30); r = m.getWindow().getDecorView(); assertNotNull(find(r, "₹ ••••")); assertNull(find(r, "₹60")); if (out != null) v0(r, 720, 1780, out + "/v86_locked.png");
        desc(r, "Show my earnings").performClick(); idle(3); View s = sheet(); for (int i = 0; i < 4; i++) desc(s, "Digit 1").performClick(); idle(20); assertNotNull(find(s, "Wrong password")); assertEquals("", Api.earnPin); if (out != null) v0(s, 720, 900, out + "/v86_code.png"); for (int i = 0; i < 4; i++) desc(s, "Digit 0").performClick(); idle(30); assertNotNull(find(r, "₹60")); assertNotNull(find(r, "₹3,162"));
        Duty.front = true; Duty.left(ctx); assertEquals("put away: hidden again", "", Api.earnPin); Duty.front = false;
    }

    /** v8.7: the admin's own password, the last card of Team IDs. */
    @Test public void adminPassword87() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR"); FakeServer server = new FakeServer(); login(server, ctx); for (String n : new String[]{ "Abhay Thakur", "Rahul" }) server.accounts.put(FakeServer.o("id", n.substring(0, 5).toLowerCase(), "name", n, "active", true, "kind", "trade", "open", 40));
        TeamActivity t = Robolectric.buildActivity(TeamActivity.class, new Intent(ctx, TeamActivity.class).putExtra("mode", "ids")).setup().get(); idle(25); View r = t.getWindow().getDecorView(); android.view.ViewGroup l = (android.view.ViewGroup) find(r, "Change admin password").getParent().getParent(); assertSame("the last one", l.getChildAt(l.getChildCount() - 1), find(r, "Change admin password").getParent()); assertNotNull(find(r, "Your own login")); if (out != null) v0(r, 720, 1280, out + "/v87_ids.png");
        find(r, "Change admin password").performClick(); idle(3); AlertDialog d = dialog(); View f = d.getWindow().getDecorView(); android.widget.Button s = d.getButton(android.content.DialogInterface.BUTTON_POSITIVE); s.performClick(); assertNotNull(find(f, "Enter the old password")); ((EditText) desc(f, "Old password")).setText("nope"); ((EditText) desc(f, "New password")).setText("new-pass-1"); ((EditText) desc(f, "New password again")).setText("new-pass-2"); s.performClick(); assertNotNull(find(f, "The two new passwords are not the same"));
        ((EditText) desc(f, "New password again")).setText("new-pass-1"); s.performClick(); idle(15); assertNotNull(find(f, "The old password is wrong")); if (out != null) v0(f, 720, 900, out + "/v87_form.png"); ((EditText) desc(f, "Old password")).setText(FakeServer.ADMIN_PASSWORD); s.performClick(); idle(25); assertFalse(d.isShowing()); assertEquals("new-pass-1", server.accountCalls.get(0).getString("password")); assertTrue(Api.hasSession(ctx)); assertTrue(Api.isMaster(ctx)); assertNull(find(r, "Your own login"));
        find(r, "Edit").performClick(); idle(3); assertNull("cannot be deleted", desc(r, "Delete Ashish")); assertNull(find(r, "Change admin password"));
    }

    /** v8.6: Trade or Telecaller at the login, the telecaller's list and calls, and the admin's page for them. */
    @Test public void telecaller86() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR"); FakeServer server = new FakeServer(); login(server, ctx); Api.clearSession(ctx); long now = System.currentTimeMillis();
        String[][] p = { { "l1", "Ramesh Kumar", "9876543210", "new", "choice", "Delhi" }, { "l2", "Sita Devi", "9876543211", "later", "angel", "" }, { "l3", "", "9876543212", "new", "choice", "" }, { "l4", "Mohan Lal", "9876543213", "noanswer", "5paisa", "" }, { "l5", "Geeta", "9876543214", "done", "choice", "" } };
        for (String[] x : p) server.leads.put(FakeServer.o("id", x[0], "name", x[1], "phone", x[2], "status", x[3], "app", x[4], "info", x[5], "note", x[3].equals("later") ? "Shaam ko free hoga" : "", "next", x[3].equals("later") ? now - 60000 : 0L, "calls", x[3].equals("new") ? 0 : 1, "last", x[3].equals("new") ? 0L : now - 3600000L));
        LoginActivity l = Robolectric.buildActivity(LoginActivity.class).setup().get(); View r = l.getWindow().getDecorView(); if (out != null) v0(r, 720, 1400, out + "/v86_login.png"); desc(r, "Telecaller").performClick(); r = l.getWindow().getDecorView(); List<EditText> ef = new ArrayList<>(); edits(r, ef); ef.get(0).setText("priya"); ef.get(1).setText(FakeServer.PASSWORD); if (out != null) v0(r, 720, 1400, out + "/v86_login2.png"); find(r, "Login").performClick(); idle(20);
        assertEquals("caller", server.lastAuth.getString("side")); assertEquals(CallerActivity.class.getName(), next(l).getComponent().getClassName()); assertTrue(Api.isCaller(ctx)); assertFalse(Api.isMember(ctx)); assertFalse("no chat service", News.on(ctx)); assertFalse("no duty alarm", Duty.agent(ctx));
        ListActivity la = Robolectric.buildActivity(ListActivity.class).setup().get(); assertEquals("never in the chats", CallerActivity.class.getName(), next(la).getComponent().getClassName()); assertTrue(la.isFinishing());
        CallerActivity c = Robolectric.buildActivity(CallerActivity.class).setup().get(); idle(25); r = c.getWindow().getDecorView(); for (String t : new String[]{ "Calls, Today", "42", "  of 100", "No. 1 of 3 today", "Call back  Sita Devi", "1 person is waiting for your call back", "To call  3", "Follow up  1", "Ramesh Kumar", "98765 43212" }) assertNotNull(t, find(r, t)); if (out != null) v0(r, 720, 1780, out + "/v86_caller.png"); assertTrue(ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).getString("recall", "").contains("l9"));
        desc(r, "Call Ramesh Kumar").performClick(); Intent i = next(c); CallerActivity k = Robolectric.buildActivity(CallerActivity.class, i).setup().get(); idle(10); r = k.getWindow().getDecorView(); assertNotNull(find(r, "98765 43210")); assertNotNull(find(r, "First call")); desc(r, "What to say").performClick(); r = k.getWindow().getDecorView(); assertNotNull(find(r, "Namaste Ramesh Kumar ji, main priya bol raha hoon.")); if (out != null) v0(r, 720, 1780, out + "/v86_call.png");
        desc(r, "Call now").performClick(); Intent d = Shadows.shadowOf(k).getNextStartedActivity(); assertEquals(Intent.ACTION_DIAL, d.getAction()); assertEquals("tel:+919876543210", d.getDataString()); find(r, "WhatsApp").performClick(); assertTrue(Shadows.shadowOf(k).getNextStartedActivity().getDataString().startsWith("https://wa.me/919876543210?text=Namaste"));
        find(r, "Save and next").performClick(); idle(5); assertEquals("nothing chosen", 0, server.callPosts.size()); desc(r, "Result Trade done").performClick(); assertTrue("the app of the list is chosen", desc(r, "App Choice").isSelected()); desc(r, "App Angel").performClick(); ((EditText) desc(r, "Note (optional)")).setText("ok"); if (out != null) v0(r, 720, 1780, out + "/v86_done.png"); find(r, "Save and next").performClick(); idle(3); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(20);
        JSONObject o = server.callPosts.get(0); assertEquals("l1", o.getString("id")); assertEquals("done", o.getString("result")); assertEquals("angel", o.getString("app")); assertEquals("ok", o.getString("note")); assertNotNull("the late call back is next", find(r, "Sita Devi")); assertNotNull(find(r, "Last note: Shaam ko free hoga")); assertEquals("a new note", "", ((EditText) desc(r, "Note (optional)")).getText().toString());
        desc(r, "Result Call later").performClick(); idle(3); assertTrue(dialog().getListView().getAdapter().getItem(dialog().getListView().getAdapter().getCount() - 1).equals("Customize")); dialog().getListView().performItemClick(null, 1, 1); idle(3); if (out != null) v0(r, 720, 1780, out + "/v86_later.png"); find(r, "Save and next").performClick(); idle(20); o = server.callPosts.get(1); assertEquals("later", o.getString("result")); assertTrue(o.getLong("next") > now + 3500000L); assertNotNull(find(r, "98765 43212")); find(r, "Skip").performClick(); idle(3); assertNotNull("the last one comes again", find(r, "98765 43212"));
        CallerActivity rp = Robolectric.buildActivity(CallerActivity.class, new Intent(ctx, CallerActivity.class).putExtra("page", "report")).setup().get(); idle(20); r = rp.getWindow().getDecorView(); for (String t : new String[]{ "Customize", "Last month", "Per 100 talks", "Trade done", "No answer" }) assertNotNull(t, find(r, t)); if (out != null) v0(r, 720, 1500, out + "/v86_mycalls.png");
        r = me(ctx, "me"); assertNotNull(find(r, "Telecaller, ASHISH TEAM")); assertNotNull(find(r, "My calls")); assertNull(find(r, "My wallet")); assertNull(find(r, "Duty and break")); if (out != null) v0(r, 720, 1500, out + "/v86_callerme.png");
        // the admin
        login(server, ctx); AdminActivity a = Robolectric.buildActivity(AdminActivity.class).setup().get(); idle(25); r = a.getWindow().getDecorView(); if (out != null) v0(r, 720, 2700, out + "/v86_home.png"); desc(r, "Telecallers").performClick(); assertEquals(CallersActivity.class.getName(), next(a).getComponent().getClassName());
        CallersActivity ca = Robolectric.buildActivity(CallersActivity.class).setup().get(); idle(25); r = ca.getWindow().getDecorView(); for (String t : new String[]{ "2 telecallers, 1 online", "120 not given yet", "Customize", "Priya", "208 to call, 12 follow up, 8 interested, 2 late", "Lists you gave" }) assertNotNull(t, find(r, t)); if (out != null) v0(r, 720, 2300, out + "/v86_callers.png");
        desc(r, "Move of Priya").performClick(); idle(3); View s = sheet(); assertNull("not to herself", desc(s, "To Priya")); desc(s, "To Karan").performClick(); ((EditText) desc(s, "How many? (empty = all)")).setText("50"); if (out != null) v0(s, 720, 800, out + "/v86_move.png"); desc(s, "Move now").performClick(); idle(15); o = server.callPosts.get(server.callPosts.size() - 1); assertEquals("Priya", o.getString("move")); assertEquals("Karan", o.getJSONArray("to").getString(0)); assertEquals(50, o.getInt("n"));
        desc(r, "Words and target").performClick(); idle(3); if (out != null) v0(sheet(), 720, 1000, out + "/v86_words.png");
        CallersActivity g = Robolectric.buildActivity(CallersActivity.class, new Intent(ctx, CallersActivity.class).putExtra("page", "give")).setup().get(); idle(20); r = g.getWindow().getDecorView(); ((EditText) desc(r, "or paste names and numbers")).setText("Ramesh 9876543210"); find(r, "Check the list").performClick(); idle(15); assertNotNull(find(r, "480 new numbers")); assertNotNull(find(r, "Everybody gets the same number of them.")); desc(r, "For Choice").performClick(); idle(3); if (out != null) v0(r, 720, 1780, out + "/v86_give.png"); find(r, "Give 480 numbers").performClick(); idle(15);
        o = server.callPosts.get(server.callPosts.size() - 1); assertTrue(o.getBoolean("add")); assertEquals("choice", o.getString("app")); assertEquals(2, o.getJSONArray("to").length()); assertEquals("Ramesh 9876543210", o.getString("text")); assertTrue(dialog().isShowing());
        server.noCallers = true; ca = Robolectric.buildActivity(CallersActivity.class).setup().get(); idle(25); r = ca.getWindow().getDecorView(); find(r, "Make a telecaller ID").performClick(); i = next(ca); TeamActivity t = Robolectric.buildActivity(TeamActivity.class, i).setup().get(); idle(5); ef = new ArrayList<>(); edits(dialog().getWindow().getDecorView(), ef); ef.get(0).setText("Priya"); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(15); assertEquals("caller", server.accountCalls.get(server.accountCalls.size() - 1).getString("kind"));
    }

    /** v8.5: his own look: style, colour, animation; the original one changes nothing. */
    @Test public void ownLook() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR"); FakeServer server = new FakeServer();
        try {
            Skin.set(0, 0); assertEquals(0xFF0E1424, Skin.c(0xFF0E1424)); assertEquals(0xFF2F6BFF, Skin.s(0xFF2F6BFF));
            for (int l = 0; l < Looks.NAME.length; l++) for (int t = 0; t < 6; t++) {
                assertEquals("Look_" + l, l + t > 0, ctx.getResources().getIdentifier("Look_" + l + "_" + t, "style", ctx.getPackageName()) != 0);
                for (int f : new int[]{ 0xFF2F6BFF, 0xFF27407A, 0xFF0E1424, 0xFF143067, 0xFF1B3575, 0xFF1A47C4 }) { double c = 1.05 / (Skin.light(Skin.map(l, t, f)) + .05); assertTrue(Looks.NAME[l] + t + " white text on " + Integer.toHexString(f) + ": " + c, c > 3.4); }
                for (int f : new int[]{ 0xFF93A2C2, 0xFF8DB4FF, 0xFFB5C1DB }) { double c = (Skin.light(Skin.map(l, t, f)) + .05) / (Skin.light(Skin.map(l, t, 0xFF0E1424)) + .05); assertTrue(Looks.NAME[l] + t + " text " + Integer.toHexString(f) + ": " + c, c > 4.5); }
                for (int f : new int[]{ 0xFF5BE3A8, 0xFFFF9DBB, 0xFFFFD58A, 0xFFFFFFFF, 0xFF4F8DFF, 0xFFF2DB2A }) assertEquals(f, Skin.map(l, t, f));
            }
            member(server, ctx); ListActivity la = Robolectric.buildActivity(ListActivity.class).setup().get(); idle(25); View r = la.getWindow().getDecorView(); assertNull("no word, only the icon", find(r, "Theme")); desc(r, "Change the look").performClick(); assertEquals(SkinActivity.class.getName(), next(la).getComponent().getClassName());
            org.robolectric.android.controller.ActivityController<SkinActivity> sc = Robolectric.buildActivity(SkinActivity.class).setup(); SkinActivity s = sc.get(); idle(5); r = s.getWindow().getDecorView(); if (out != null) v0(r, 720, 3300, out + "/v85_pick0.png");
            desc(r, "Style Forest").performClick(); idle(5); r = s.getWindow().getDecorView(); assertEquals(3, Skin.look); assertTrue(desc(r, "Style Forest").isSelected()); desc(r, "Colour 4").performClick(); idle(3); r = s.getWindow().getDecorView(); assertNull("no animations any more", find(r, "3.  Animation")); if (out != null) v0(r, 720, 3300, out + "/v85_pick.png"); s.finish(); assertEquals("not saved", 0, Skin.now());
            s = Robolectric.buildActivity(SkinActivity.class).setup().get(); desc(s.getWindow().getDecorView(), "Style Royal").performClick(); idle(3); find(s.getWindow().getDecorView(), "Save").performClick(); Skin.load(ctx); assertEquals("kept on the phone", 40000, Skin.now()); ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putInt("look", 40109).commit(); Skin.load(ctx); assertEquals("an old animation is forgotten, style and colour stay", 40100, Skin.now());
            assertTrue("open screens start again", Skin.again(la)); assertFalse(Skin.again(la));
            login(server, ctx); AdminActivity a0 = Robolectric.buildActivity(AdminActivity.class).setup().get(); idle(25); assertNotNull(desc(a0.getWindow().getDecorView(), "Change the look"));
            if (out != null) for (int[] k : new int[][]{ { 0, 0, 0 }, { 4, 0, 1 }, { 3, 0, 5 }, { 8, 0, 10 }, { 6, 0, 2 }, { 12, 0, 11 }, { 11, 0, 2 }, { 1, 2, 4 }, { 7, 0, 6 } }) {
                Skin.set(k[0], k[1]); String n = "/v85_" + Looks.NAME[k[0]].replace(" ", ""); login(server, ctx); server.big = true; AdminActivity a = Robolectric.buildActivity(AdminActivity.class).setup().get(); idle(25); v0(a.getWindow().getDecorView(), 720, 1500, out + n + "_admin.png");
                member(server, ctx); ListActivity x = Robolectric.buildActivity(ListActivity.class).setup().get(); idle(25); v0(x.getWindow().getDecorView(), 720, 1500, out + n + "_agent.png");
                ChatActivity c = Robolectric.buildActivity(ChatActivity.class, new Intent(ctx, ChatActivity.class).putExtra("id", "111").putExtra("name", "Ravi").putExtra("tradeStatus", "")).setup().get(); idle(15); v0(c.getWindow().getDecorView(), 720, 1500, out + n + "_chat.png");
            }
        } finally { ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().clear().commit(); Skin.load(ctx); }
    }

    @Test public void breaksAndFines() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR"); FakeServer server = new FakeServer(); login(server, ctx);
        View r = more(ctx, "breaks"); if (out != null) v0(r, 720, 2100, out + "/v68_breaks.png"); assertNotNull(find(r, "Rahul wants 30 min off")); assertNotNull(find(r, "Abhay Thakur was away 18 min")); assertNotNull(find(r, "Warning"));
        desc(r, "Accept Rahul").performClick(); idle(15); assertEquals("b1", server.v68.get(0).getString("break")); assertTrue(server.v68.get(0).getBoolean("accept")); assertNull(desc(r, "Accept Rahul"));
        r = more(ctx, "breaks"); desc(r, "Forgive Abhay Thakur").performClick(); idle(15); assertEquals("a2", server.v68.get(1).getString("away")); assertFalse(server.v68.get(1).getBoolean("apply"));
        desc(r, "Edit amounts").performClick(); idle(3); ((EditText) desc(dialog().getWindow().getDecorView(), "Rule payer")).setText("12"); dialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); idle(15); assertEquals("12", server.v68.get(2).getJSONObject("rules").getString("payer"));
        r = more(ctx, "earnings"); assertNotNull(find(r, "December 2026, left to pay: ₹")); assertNotNull(find(r, "December (till 5 Jan)")); assertNotNull(find(r, "December 2026 work")); for (String t : new String[]{ "Today's earning", "₹2,357", "94 trades × ₹25", "= ₹2,350", "1 shared × ₹7", "= ₹7", "Download Excel" }) assertNotNull(t, find(r, t)); if (out != null) v0(r, 720, 1500, out + "/v81_teampay.png");
        MoreActivity ea = Robolectric.buildActivity(MoreActivity.class, new Intent(ctx, MoreActivity.class).putExtra("mode", "earnings")).setup().get(); idle(15); r = ea.getWindow().getDecorView(); desc(r, "Show Last month").performClick(); idle(15); assertTrue(server.asked.contains("team range=pay&from=1"));
        desc(r, "Show This month").performClick(); idle(15); desc(r, "Earnings of Rahul").performClick(); Intent ei = Shadows.shadowOf(ea).getNextStartedActivity(); assertEquals("earnof", ei.getStringExtra("mode")); MoreActivity eo = Robolectric.buildActivity(MoreActivity.class, ei).setup().get(); idle(15); r = eo.getWindow().getDecorView();
        for (String t : new String[]{ "₹3,162", "121 trades × ₹25", "9 shared × ₹18", "Left to pay", "Every trade", "Salary slip (photo)" }) assertNotNull(t, find(r, t)); if (out != null) v0(r, 720, 1900, out + "/v81_earnof.png");
        find(r, "Salary slip (photo)").performClick(); idle(5); assertNotNull(desc(dialog().getWindow().getDecorView(), "Salary slip of Rahul"));
        if (out != null) try (java.io.FileOutputStream fo = new java.io.FileOutputStream(out + "/v81_slip.png")) { eo.slipPhoto("Rahul", FakeServer.o("made", 3187, "cut", 0, "trades", 130, "parts", new org.json.JSONArray().put(FakeServer.o("rs", 25, "n", 121, "shared", false)).put(FakeServer.o("rs", 18, "n", 9, "shared", true)))).compress(Bitmap.CompressFormat.PNG, 100, fo); }
        AdminActivity a = Robolectric.buildActivity(AdminActivity.class).setup().get(); idle(25); r = a.getWindow().getDecorView(); assertNotNull(desc(r, "Accept Rahul")); assertNotNull(desc(r, "Breaks & fines")); if (out != null) v0(r, 720, 2600, out + "/v68_home.png");
        desc(r, "Accept Rahul").performClick(); idle(15); assertNull(desc(r, "Accept Rahul"));
    }

    /** v8.7: the minutes of the alarm, giving leave, the record of Auto transfer, Accept on the notification. */
    @Test public void leaveAndMinutes() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); String out = System.getenv("SHOT_DIR"); FakeServer server = new FakeServer(); login(server, ctx);
        View r = more(ctx, "duty"); for (String t : new String[]{ "Offline alarm", "Change minutes", "Auto transfer", "See the record", "5 min", "30 min", "On leave till 12:40", "On duty  ·  Online", "Day off" }) assertNotNull(t, find(r, t)); if (out != null) v0(r, 720, 2000, out + "/v87_duty.png");
        server.adminDuty.clear(); desc(r, "Change minutes") ; find(r, "Change minutes").performClick(); idle(3); View d = dialog().getWindow().getDecorView(); assertEquals("30", ((EditText) desc(d, "Minutes")).getText().toString()); if (out != null) v0(d, 660, 1100, out + "/v87_min0.png");
        desc(d, "Ring after 45 min").performClick(); desc(d, "More").performClick(); assertEquals("46", ((EditText) desc(d, "Minutes")).getText().toString()); desc(d, "Save").performClick(); idle(15); assertEquals("", server.adminDuty.get(0).getString("who")); assertEquals(46, server.adminDuty.get(0).getInt("late"));
        desc(r, "Alarm minutes Rahul").performClick(); idle(3); d = dialog().getWindow().getDecorView(); assertEquals("5", ((EditText) desc(d, "Minutes")).getText().toString()); assertNotNull(find(d, "No alarm for Rahul")); if (out != null) v0(d, 660, 1240, out + "/v87_min.png");
        desc(d, "Ring after 10 min").performClick(); desc(d, "Save").performClick(); idle(15); assertEquals("Rahul", server.adminDuty.get(1).getString("who")); assertEquals(10, server.adminDuty.get(1).getInt("late"));
        r = more(ctx, "duty"); desc(r, "Alarm minutes Rahul").performClick(); idle(3); d = dialog().getWindow().getDecorView(); desc(d, "Same as everyone").performClick(); idle(15); assertTrue(server.adminDuty.get(2).isNull("late"));
        r = more(ctx, "duty"); desc(r, "Alarm minutes Rahul").performClick(); idle(3); d = dialog().getWindow().getDecorView(); ((Switch) desc(d, "No alarm")).setChecked(true); desc(d, "Save").performClick(); idle(15); assertEquals(0, server.adminDuty.get(3).getInt("late"));
        server.v68.clear(); r = more(ctx, "duty"); desc(r, "Give leave Rahul").performClick(); idle(3); d = dialog().getWindow().getDecorView(); ((EditText) desc(d, "Leave note")).setText("Lunch"); if (out != null) v0(d, 660, 1100, out + "/v87_leave.png"); desc(d, "Leave 1 hour").performClick(); desc(d, "Give leave").performClick(); idle(15);
        assertEquals("Rahul", server.v68.get(0).getString("leave")); assertEquals(60, server.v68.get(0).getInt("mins")); assertEquals("Lunch", server.v68.get(0).getString("note"));
        r = more(ctx, "duty"); desc(r, "Change leave Abhay Thakur").performClick(); idle(3); d = dialog().getWindow().getDecorView(); assertEquals("Lunch", ((EditText) desc(d, "Leave note")).getText().toString()); desc(d, "Leave Whole day").performClick(); desc(d, "Give leave").performClick(); idle(15); assertTrue(server.v68.get(1).getBoolean("day"));
        r = more(ctx, "duty"); desc(r, "10 minutes more Abhay Thakur").performClick(); idle(15); assertTrue(server.v68.get(2).getBoolean("more")); r = more(ctx, "duty"); desc(r, "Back now Abhay Thakur").performClick(); idle(15); assertEquals("Abhay Thakur", server.v68.get(3).getString("back"));
        AdminActivity a = Robolectric.buildActivity(AdminActivity.class).setup().get(); idle(25); r = a.getWindow().getDecorView(); for (String t : new String[]{ "Rahul wants 30 min off", "Ansh is offline", "On leave till 12:40" }) assertNotNull(t, find(r, t)); if (out != null) v0(r, 720, 1600, out + "/v87_home.png");
        server.asked.clear(); r = more(ctx, "moves"); for (String t : new String[]{ "Ravi", "2 without a reply", "Download Excel", "Customize", "No reply" }) assertNotNull(t, find(r, t)); String td = Ui.day(System.currentTimeMillis()); assertTrue(server.asked.toString(), server.asked.contains("moves range=custom&from=" + td + "&to=" + td)); if (out != null) v0(r, 720, 1700, out + "/v87_moves.png");
        // the notification
        long now = System.currentTimeMillis(); android.app.NotificationManager nm = (android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE); ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putLong("alerts_shown", 1).apply();
        Alerts.got(ctx, new JSONObject().put("log", new JSONArray().put(new JSONObject().put("id", "break:b1").put("t", now).put("title", "Rahul wants to go offline").put("text", "For 30 minutes."))));
        android.app.Notification n = Shadows.shadowOf(nm).getNotification("break:b1".hashCode()); assertNotNull(n); assertEquals(2, n.actions.length); assertEquals("Accept", n.actions[1].title.toString()); server.v68.clear();
        Intent in = Shadows.shadowOf(n.actions[1].actionIntent).getSavedIntent(); assertEquals("Accept", in.getAction()); final boolean[] end = { false }; Alerts.answer(ctx, in.getStringExtra("id"), in.getStringExtra("title"), true, () -> end[0] = true); idle(20);
        assertTrue(end[0]); assertEquals("b1", server.v68.get(0).getString("break")); assertTrue(server.v68.get(0).getBoolean("accept")); assertNull("the question is gone", Shadows.shadowOf(nm).getNotification("break:b1".hashCode())); assertNotNull(Shadows.shadowOf(nm).getNotification("offbreak:b1".hashCode()));
    }

    /** v6.8: app open but no internet: rings after 5 minutes until the internet is back. An accepted break keeps it silent. */
    @Test public void noInternetAlarm() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); FakeServer server = new FakeServer(); member(server, ctx); Duty.login(ctx); server.dutyOn = true; Duty.ask(ctx, 5000); long now = System.currentTimeMillis(), min = 60000;
        android.content.SharedPreferences p = ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE);
        try {
            Duty.test = false; Duty.netLost = 0; Duty.here(ctx); assertFalse(Duty.ringNow(ctx));
            Duty.test = true; Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(11)); assertTrue("noticed", Duty.netLost > 0); assertFalse("only a moment", Duty.ringNow(ctx));
            Duty.netLost = now - 6 * min; assertTrue(Duty.ringNow(ctx));
            Robolectric.buildService(AlarmService.class, new Intent(ctx, AlarmService.class).putExtra("mode", "duty")).create().startCommand(0, 1); idle(15); assertEquals("No internet!", AlarmService.words()[0]); assertEquals(0, Duty.sums(ctx));
            AlarmActivity al = Robolectric.buildActivity(AlarmActivity.class).setup().get(); View r = al.getWindow().getDecorView(); assertNotNull(find(r, "No internet!")); assertNull(find(r, "Stop")); String out = System.getenv("SHOT_DIR"); if (out != null) v0(r, 720, 1280, out + "/v68_nonet.png");
            Duty.here(ctx); assertNotNull("opening the app does not stop it", AlarmService.words());
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(5)); idle(8); assertNotNull("still off", AlarmService.words());
            Duty.test = false; Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(5)); idle(12); assertNull("online: silent", AlarmService.words()); assertFalse(Duty.netAlarm(ctx)); assertFalse(Duty.ringNow(ctx));
            // app closed, sums solved, still no internet: it goes on
            Duty.front = false; Duty.netLost = 0; p.edit().putLong("duty_left", now - 6 * min).apply(); Robolectric.buildService(AlarmService.class, new Intent(ctx, AlarmService.class).putExtra("mode", "duty")).create().startCommand(0, 1); idle(15);
            Duty.test = true; al = Robolectric.buildActivity(AlarmActivity.class).setup().get(); type(al.getWindow().getDecorView(), solve(al.getWindow().getDecorView())); idle(5); assertNotNull(AlarmService.words()); assertNotNull(find(al.getWindow().getDecorView(), "No internet!"));
            Duty.test = false; Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(21)); idle(12); assertNull(AlarmService.words());
            // break
            server.breakState = "accepted"; Duty.keep(ctx, server.duty()); p.edit().putLong("duty_left", now - 20 * min).apply(); assertFalse("on a break", Duty.ringNow(ctx)); JSONObject d = server.duty(); d.getJSONObject("break").put("until", now - 6 * min); Duty.keep(ctx, d); assertTrue("5 minutes after its end", Duty.ringNow(ctx)); d.getJSONObject("break").put("until", now - 2000); Duty.keep(ctx, d); assertTrue("v8.7: at once when his leave is over", Duty.ringNow(ctx)); d.getJSONObject("break").put("status", "ended").put("until", now - 2 * min); Duty.keep(ctx, d); assertFalse("came back: his minutes count again", Duty.ringNow(ctx)); d.put("late", 1); Duty.keep(ctx, d); assertTrue("his own minutes", Duty.ringNow(ctx));
            server.breakState = "pending"; Duty.keep(ctx, server.duty()); assertTrue("not accepted: rings", Duty.ringNow(ctx)); d = server.duty(); d.put("from", d.getString("to")); Duty.keep(ctx, d); assertFalse("alarm switched off by the admin", Duty.ringNow(ctx)); assertEquals(0, Duty.sums(ctx)); Duty.keep(ctx, server.duty());
        } finally { Duty.test = null; Duty.netLost = 0; Duty.front = false; p.edit().remove("net_alarm").remove("duty_left").apply(); }
    }

    /** v7.1: no connection: a plain sentence, the time of the old numbers, and a new try by itself. */
    @Test public void noConnection() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); FakeServer server = new FakeServer(); login(server, ctx); String base = Api.BASE;
        AdminActivity a = Robolectric.buildActivity(AdminActivity.class).setup().get(); idle(25); View r = a.getWindow().getDecorView(); assertNotNull(find(r, "●  LIVE"));
        try { Api.BASE = "http://127.0.0.1:1"; desc(r, "Refresh").performClick(); idle(40); assertNotNull(find(r, Api.NO_NET + ". Trying again.\nOld numbers from ")); assertNotNull(find(r, "●  OFFLINE")); assertNull(find(r, "●  LIVE")); String out = System.getenv("SHOT_DIR"); if (out != null) v0(r, 720, 1200, out + "/v71_nonet.png"); }
        finally { Api.BASE = base; }
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(11)); idle(25); assertNotNull(find(r, "●  LIVE")); assertNotNull(find(r, "Updated"));
    }

    /** v7.2: OpenAI credit over: rings for hours, no Stop, silent only when the admin is logged in and in the app. */
    @Test public void creditAlarm() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); FakeServer server = new FakeServer(); login(server, ctx); Duty.front = false;
        android.content.SharedPreferences p = ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE); p.edit().putLong("alerts_shown", System.currentTimeMillis() - 60000).apply();
        server.creditAt = System.currentTimeMillis();
        org.robolectric.android.controller.ServiceController<AlarmService> sc = Robolectric.buildService(AlarmService.class, new Intent(ctx, AlarmService.class).putExtra("mode", "watch")).create().startCommand(0, 1); idle(25);
        assertNotNull("rings", AlarmService.words()); assertEquals("hold", AlarmService.words()[2]); assertEquals("OpenAI credit is over", AlarmService.words()[0]);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMinutes(20)); assertNotNull("still rings after 20 minutes", AlarmService.words());
        AlarmActivity al = Robolectric.buildActivity(AlarmActivity.class).setup().get(); View r = al.getWindow().getDecorView();
        assertNotNull(find(r, "OpenAI credit is over")); assertNull("no Stop", find(r, "Stop")); assertNotNull(find(r, "The alarm stops when you open the app."));
        String out = System.getenv("SHOT_DIR"); if (out != null) v0(r, 720, 1280, out + "/v72_credit.png");
        al.onBackPressed(); assertFalse(al.isFinishing()); assertNotNull(AlarmService.words());
        // the phone restarts: it goes on
        sc.destroy(); assertNull(AlarmService.words()); assertTrue(AlarmService.holding(ctx));
        Robolectric.buildService(AlarmService.class, new Intent(ctx, AlarmService.class).putExtra("mode", "watch")).create().startCommand(0, 2); idle(5); assertNotNull("rings again", AlarmService.words());
        // logged out: the login page does not stop it
        String cookie = p.getString("cookie", ""); p.edit().remove("cookie").apply(); Duty.here(ctx); idle(3); assertNotNull("logged out: rings on", AlarmService.words()); p.edit().putString("cookie", cookie).apply();
        // Open app: silent, and the same alert does not ring again
        find(al.getWindow().getDecorView(), "Open app").performClick(); assertEquals(ListActivity.class.getName(), next(al).getComponent().getClassName());
        Duty.here(ctx); idle(5); assertNull("in the app: silent", AlarmService.words()); assertFalse(AlarmService.holding(ctx));
        Duty.front = false; Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(30)); idle(10); assertNull("not twice", AlarmService.words());
        AlarmService.stopWatch(); idle(3);
    }

    /** v6.3: no permission, no app: every page leads to the permission page, and it goes on by itself after the last one. */
    @Test public void permissionsFirst() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); FakeServer server = new FakeServer(); member(server, ctx); SetupActivity.skip = false;
        try {
            assertFalse(SetupActivity.ready(ctx));
            for (Class<? extends android.app.Activity> k : java.util.Arrays.asList(ListActivity.class, LoginActivity.class, ChatActivity.class)) {
                android.app.Activity a = Robolectric.buildActivity(k, new Intent(ctx, k).putExtra("id", "111").putExtra("name", "Ravi")).setup().get();
                assertTrue(k.getName(), a.isFinishing()); Intent n, last = null; while ((n = Shadows.shadowOf(a).getNextStartedActivity()) != null) last = n; assertEquals(SetupActivity.class.getName(), last.getComponent().getClassName());
            }
            assertFalse("not in the app", Duty.front);
            org.robolectric.android.controller.ActivityController<SetupActivity> sc = Robolectric.buildActivity(SetupActivity.class).setup(); View r = sc.get().getWindow().getDecorView();
            assertNotNull(find(r, "Allow permissions")); assertNotNull(desc(r, "Allow Unrestricted battery")); assertNull(find(r, "Later")); assertNull(find(r, "Skip"));
            String out = System.getenv("SHOT_DIR"); if (out != null) v0(r, 720, 1280, out + "/setup.png");
            desc(r, "Allow Unrestricted battery").performClick(); assertEquals(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Shadows.shadowOf(sc.get()).getNextStartedActivity().getAction());
            Shadows.shadowOf((android.os.PowerManager) ctx.getSystemService(Context.POWER_SERVICE)).setIgnoringBatteryOptimizations(ctx.getPackageName(), true);
            if (!Duty.full(ctx)) ctx.getSharedPreferences("aisha_setup", Context.MODE_PRIVATE).edit().putBoolean("none_full", true).apply();
            if (!Duty.exact(ctx)) ctx.getSharedPreferences("aisha_setup", Context.MODE_PRIVATE).edit().putBoolean("none_exact", true).apply();
            Shadows.shadowOf(ctx.getPackageManager()).setCanRequestPackageInstalls(false);
            sc.pause().resume(); assertFalse(sc.get().isFinishing()); desc(sc.get().getWindow().getDecorView(), "Allow Install updates").performClick(); Shadows.shadowOf(ctx.getPackageManager()).setCanRequestPackageInstalls(true); while (Shadows.shadowOf(sc.get()).getNextStartedActivity() != null) { }
            sc.pause().resume(); assertTrue(sc.get().isFinishing()); assertEquals(ListActivity.class.getName(), Shadows.shadowOf(sc.get()).getNextStartedActivity().getComponent().getClassName());
            assertTrue(SetupActivity.ready(ctx));
            Shadows.shadowOf((android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE)).setNotificationsEnabled(false); assertFalse("taken away later", SetupActivity.ready(ctx));
        } finally { SetupActivity.skip = true; }
    }

    /** v8.9: Done is stopped with the reason, the steps, Ask admin and the button of the right app. */
    @Test public void doneStopped() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        Context ctx = org.robolectric.RuntimeEnvironment.getApplication(); FakeServer server = new FakeServer(); member(server, ctx);
        String out = System.getenv("SHOT_DIR");
        try {
            Intent in = new Intent(ctx, ChatActivity.class).putExtra("id", "7581773680").putExtra("name", "Sofiya").putExtra("phone", "+919000000000").putExtra("apps", "Choice, Angel").putExtra("tradeStatus", "");
            org.robolectric.android.controller.ActivityController<ChatActivity> c = Robolectric.buildActivity(ChatActivity.class, in).setup(); View root = c.get().getWindow().getDecorView(); idle(3);
            server.block = new JSONObject("{\"code\":\"pending\",\"app\":\"angel\",\"other\":\"\",\"title\":\"Angel trade is not complete\",\"why\":\"The screenshot shows 0/2. The first number is 0, so nothing was bought yet (photo of 31 Dec, 12:52 pm).\",\"steps\":[\"Client opens Angel One > Orders > Pending.\",\"Tap CONVERT TO MARKET on the order, then tap CONFIRM.\",\"Open the Executed tab. It must show 1/1, 2/2 or 1/2. The first number must not be 0.\",\"Get a new screenshot of that page in this chat, then press Done again.\"]}");
            press(root, 1); AlertDialog d = dialog(); View v = d.getWindow().getDecorView();
            assertNotNull(find(v, "Angel trade is not complete")); assertNotNull(find(v, "Tap CONVERT TO MARKET")); assertNotNull(find(v, "If you are confused, ask admin")); assertEquals(1, server.statusCalls.size());
            if (out != null) v0(v, 1080, 1700, out + "/v89_pending.png");
            d.getButton(AlertDialog.BUTTON_NEGATIVE).performClick(); idle(3); assertEquals("angel", server.askedAdmin.get(0).getString("app")); assertTrue(server.askedAdmin.get(0).getString("why").contains("0/2"));
            server.block = new JSONObject("{\"code\":\"wrong_app\",\"app\":\"angel\",\"other\":\"choice\",\"title\":\"This trade is in Choice, not Angel\",\"why\":\"You did the trade in Choice, but you are pressing Done in Angel (photo of 1 Jan, 12:13 pm).\",\"steps\":[\"Press Done and choose Choice.\",\"Angel can be Done only after a separate trade in Angel.\",\"If the Angel trade is also done, get its screenshot in this chat, then press Done in Angel.\"]}");
            press(root, 1); d = dialog(); v = d.getWindow().getDecorView(); if (out != null) v0(v, 1080, 1500, out + "/v89_wrong.png");
            Button b = d.getButton(AlertDialog.BUTTON_NEUTRAL); assertEquals("Done in Choice", b.getText().toString()); b.performClick(); idle(3); assertEquals("choice", server.statusCalls.get(server.statusCalls.size() - 1).getString("app"));
        } finally { server.stop(); }
    }
    private static void press(View root, int app) throws Exception { find(root, "\u2705 Done").performClick(); idle(1); dialog().getListView().performItemClick(null, app, 0); idle(1); dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle(3); }

    private static void v0(View v, int w, int h, String f) throws Exception {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
    private static void edits(View v, List<EditText> to) { if (v instanceof EditText) to.add((EditText) v); if (v instanceof android.view.ViewGroup) for (int k = 0; k < ((android.view.ViewGroup) v).getChildCount(); k++) edits(((android.view.ViewGroup) v).getChildAt(k), to); }
}

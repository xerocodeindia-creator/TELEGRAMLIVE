package com.aisha.team;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;


import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowAlertDialog;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@LooperMode(LooperMode.Mode.PAUSED)
public class AppFlowTest {
    private FakeServer server;
    private Context ctx;

    @Before public void setUp() throws Exception {
        server = new FakeServer();
        Api.BASE = server.base();
        ctx = org.robolectric.RuntimeEnvironment.getApplication();
        Api.clearSession(ctx);
        Api.setMemberName(ctx, "");
        Api.needFresh = false;
        Api.lastSent.clear();
        Api.resetImageState();
        // The list defaults to "This month"; tests use all dates so they pass on any day (also the 1st of a month).
        ListActivity.DEFAULT_DATE = "any";
    }
    /** Ashish Team v6.0: Messages is one button with three choices. */
    private void messages(View ar, int which, String old) {
        if (!BuildConfig.IS_AAROHI) { findText(ar, old).performClick(); return; }
        for (View v : allViews(ar)) if ("Messages".contentEquals(String.valueOf(v.getContentDescription()))) { v.performClick(); break; }
        shadowOf(Looper.getMainLooper()).idle();
        // An answer of the step before can open its own dialog on top: take the newest one that is a list.
        AlertDialog menu = null;
        for (android.app.Dialog d : org.robolectric.shadows.ShadowDialog.getShownDialogs()) if (d instanceof AlertDialog && d.isShowing() && ((AlertDialog) d).getListView() != null) menu = (AlertDialog) d;
        menu.getListView().performItemClick(null, which, which);
        shadowOf(Looper.getMainLooper()).idle();
    }
    @After public void tearDown() { server.stop(); }

    private static void waitFor(String what, BooleanSupplier ok) throws Exception {
        long end = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle();
            if (ok.getAsBoolean()) return;
            Thread.sleep(40);
        }
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("Timed out waiting for: " + what, ok.getAsBoolean());
    }

    private static List<TextView> texts(View v) {
        List<TextView> out = new ArrayList<>();
        if (v instanceof TextView) out.add((TextView) v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) out.addAll(texts(((ViewGroup) v).getChildAt(i)));
        return out;
    }
    private static String dump(View root) { StringBuilder b = new StringBuilder(); for (TextView t : texts(root)) b.append(" | ").append(t.getText()); return b.toString(); }
    private static TextView findText(View root, String startsWith) {
        for (TextView t : texts(root)) if (t.getText().toString().startsWith(startsWith)) return t;
        return null;
    }
    // v7.6: Aarohi agents have the cards too: tabs are "3\nActivate", Filter is a round button and an app tag says its state aloud.
    private static TextView tabOf(View root, String name, int count) {
        for (TextView t : texts(root)) { String x = t.getText().toString(); if (BuildConfig.IS_AAROHI ? x.endsWith("\n" + name) && (count < 0 || x.equals(count + "\n" + name)) : count < 0 ? x.replace("🚀 ", "").startsWith(name) : x.replace("🚀 ", "").equals(name + "  " + count)) return t; }
        return null;
    }
    private static View filterOf(View root) { return BuildConfig.IS_AAROHI ? said(root, "Filter") : findText(root, "Filter"); }
    private static View said(View root, String what) { for (View v : allViews(root)) if (what.contentEquals(String.valueOf(v.getContentDescription()))) return v; return null; }
    private static ListView findList(View v) {
        if (v instanceof ListView) return (ListView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { ListView l = findList(((ViewGroup) v).getChildAt(i)); if (l != null) return l; }
        return null;
    }
    private static List<String> rowNames(ListView lv) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < lv.getAdapter().getCount(); i++) out.add(((ListActivity.User) lv.getAdapter().getItem(i)).name);
        return out;
    }
    private void loginSession(String name) {
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("cookie", FakeServer.TOKEN).putInt("auth_v", 2).apply();
        Api.setMemberName(ctx, name);
    }

    private static JSONObject line(int id, String text, long t) throws Exception { return new JSONObject().put("id", id).put("direction", "in").put("text", text).put("fileId", "").put("time", FakeServer.iso(t)).put("status", "received"); }
    private int asked(String start) { int n = 0; synchronized (server.log) { for (String l : server.log) if (l.startsWith(start)) n++; } return n; }

    /** v7.7: a new message shows the moment the server has it, without reading the chat again. */
    @Test public void live_newMessageShowsAtOnce_andStopsWithTheScreen() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        loginSession("Rahul"); server.liveOn = true; server.partFirst = true;
        android.content.Intent i = new android.content.Intent(ctx, ChatActivity.class).putExtra("id", "111").putExtra("name", "Ravi");
        org.robolectric.android.controller.ActivityController<ChatActivity> c = Robolectric.buildActivity(ChatActivity.class, i).setup();
        ListView lv = findList(c.get().getWindow().getDecorView());
        waitFor("last known message, then the whole chat", () -> lv.getAdapter().getCount() >= 4);
        assertEquals(1, server.log.stream().filter(l -> l.contains("fast=1")).count());
        waitFor("live line open", () -> asked("GET /api/live?chatId=111&after=3") > 0);
        int reads = asked("GET /api/messages"); long now = System.currentTimeMillis();
        server.liveChat.add(new JSONObject().put("chatId", "111").put("messages", new org.json.JSONArray().put(line(3, "UPI: ravi@ybl", now - 60000)).put(line(9, "Naya message", now))));
        long t = System.currentTimeMillis();
        waitFor("new message", () -> ((ChatActivity.Msg) lv.getAdapter().getItem(lv.getAdapter().getCount() - 1)).text.equals("Naya message"));
        assertTrue("at once: " + (System.currentTimeMillis() - t), System.currentTimeMillis() - t < 1000);
        assertEquals("the chat is not read again", reads, asked("GET /api/messages"));
        waitFor("asks from the new one on", () -> asked("GET /api/live?chatId=111&after=9") > 0);
        c.pause(); Thread.sleep(1800); int n = asked("GET /api/live"); Thread.sleep(2500); assertEquals("nothing while the screen is closed", n, asked("GET /api/live"));
        c.resume(); waitFor("again after coming back", () -> asked("GET /api/live") > n);
        c.pause();
    }

    /** v7.7: only the changed chats come; a chat given to somebody else goes. */
    @Test public void live_listChangesAtOnce() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        loginSession("Rahul"); server.liveOn = true;
        org.robolectric.android.controller.ActivityController<ListActivity> c = Robolectric.buildActivity(ListActivity.class).setup();
        ListView lv = findList(c.get().getWindow().getDecorView());
        waitFor("list", () -> rowNames(lv).size() == 3);
        waitFor("live line open", () -> asked("GET /api/live?since=e.5") > 0);
        int reads = asked("GET /api/tq"); long now = System.currentTimeMillis();
        JSONObject anu = new JSONObject().put("id", "222").put("name", "Anu").put("phone", "+9190000222").put("apps", new org.json.JSONArray()).put("bonus", "step2").put("tradeStatus", "").put("unread", 1).put("lastTime", now).put("last", new JSONObject().put("text", "Ho gaya").put("direction", "in").put("time", FakeServer.iso(now)));
        server.liveList.add(new JSONObject().put("live", "e.7").put("users", new org.json.JSONArray().put(anu)).put("gone", new org.json.JSONArray().put("7581773680").put("999")).put("meSig", "m1").put("me", new JSONObject().put("name", "Rahul").put("target", 7)));
        waitFor("Anu first, Sofiya gone", () -> rowNames(lv).equals(java.util.Arrays.asList("Anu", "Ravi")));
        assertEquals("Ho gaya", ((ListActivity.User) lv.getAdapter().getItem(0)).preview);
        assertEquals("the list is not read again", reads, asked("GET /api/tq"));
        waitFor("goes on from there", () -> asked("GET /api/live?since=e.7&me=m1") > 0);
        server.liveList.add(new JSONObject().put("reset", true));
        waitFor("whole list after a server start", () -> asked("GET /api/tq") > reads && rowNames(lv).size() == 3);
        c.pause();
    }

    // ---------- v7.8: messages of clients while the app is closed ----------

    private android.app.NotificationManager nm() { return (android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE); }
    private List<android.app.Notification> popups() { List<android.app.Notification> l = new ArrayList<>(); for (android.service.notification.StatusBarNotification n : nm().getActiveNotifications()) if ("client".equals(n.getTag())) l.add(n.getNotification()); return l; }
    private static JSONObject said(String cur, String id, String name, String status, Object... idText) throws Exception {
        org.json.JSONArray it = new org.json.JSONArray(); for (int i = 0; i < idText.length; i += 2) it.put(new JSONObject().put("id", idText[i]).put("text", idText[i + 1]).put("time", FakeServer.iso(System.currentTimeMillis())));
        return new JSONObject().put("cur", cur).put("chats", new org.json.JSONArray().put(new JSONObject().put("id", id).put("name", name).put("phone", "+919").put("apps", new org.json.JSONArray().put("Choice")).put("tradeStatus", status).put("trades", new JSONObject().put("choice", "pending")).put("items", it)));
    }
    private org.robolectric.android.controller.ServiceController<News> newsService() { return Robolectric.buildService(News.class, new Intent(ctx, News.class)).create().startCommand(0, 1); }
    private void newsOff(org.robolectric.android.controller.ServiceController<News> s) { News.stop(ctx); shadowOf(Looper.getMainLooper()).idle(); assertNull(News.live); }

    @Test public void aarohi_news_popsUpWhileClosed_opensThatChat() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        loginSession("Rahul"); Duty.front = false; nm().cancelAll();
        org.robolectric.android.controller.ServiceController<News> s = newsService();
        waitFor("goes on from the mark of the server", () -> asked("GET /api/news?wait=45&cur=e.1.1") > 0);
        assertEquals("not seen as being in the app", "1", server.newsBg.get(0));
        assertTrue(popups().isEmpty());
        server.news.add(said("e.2.5", "111", "Ravi", "", 5, "Trade kaise karna hai?"));
        waitFor("popup", () -> popups().size() == 1);
        android.app.Notification n = popups().get(0);
        assertEquals("Ravi", String.valueOf(n.extras.getCharSequence("android.title"))); assertEquals("Trade kaise karna hai?", String.valueOf(n.extras.getCharSequence("android.text"))); assertEquals("Activate", String.valueOf(n.extras.getCharSequence("android.subText")));
        assertEquals("comes down from the top", android.app.NotificationManager.IMPORTANCE_HIGH, nm().getNotificationChannel(n.getChannelId()).getImportance());
        server.news.add(said("e.3.6", "111", "Ravi", "", 6, "Hello?"));
        waitFor("second message in the same popup", () -> popups().size() == 1 && popups().get(0).extras.getParcelableArray("android.messages").length == 2);
        server.news.add(said("e.4.7", "222", "Anu", "payment_sent", 7, "Paise aa gaye"));
        waitFor("another client", () -> popups().size() == 2);
        android.app.Notification anu = null; for (android.app.Notification x : popups()) if ("Anu".equals(String.valueOf(x.extras.getCharSequence("android.title")))) anu = x;
        assertEquals("Payment", String.valueOf(anu.extras.getCharSequence("android.subText")));
        Intent[] go = shadowOf(anu.contentIntent).getSavedIntents();
        assertEquals(2, go.length); assertEquals(ListActivity.class.getName(), go[0].getComponent().getClassName()); assertEquals(ChatActivity.class.getName(), go[1].getComponent().getClassName());
        assertEquals("222", go[1].getStringExtra("id")); assertEquals("payment_sent", go[1].getStringExtra("tradeStatus"));
        ActivityController<ChatActivity> c = Robolectric.buildActivity(ChatActivity.class, go[1]).setup();
        assertEquals("the opened chat has no popup any more", 1, popups().size()); assertEquals("Ravi", String.valueOf(popups().get(0).extras.getCharSequence("android.title")));
        c.pause();
        newsOff(s); assertTrue("logged out: nothing stays", popups().isEmpty());
    }

    @Test public void aarohi_news_notInTheApp_notForTheAdmin_notForPractice() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        loginSession("Rahul"); nm().cancelAll();
        Duty.front = true;
        News.got(ctx, said("e.2.5", "111", "Ravi", "", 5, "Hi")); assertTrue("in the app: no popup", popups().isEmpty());
        Duty.front = false;
        News.got(ctx, said("e.2.5", "111", "Ravi", "", 5, "Hi")); assertEquals(1, popups().size());
        ListActivity.User u = new ListActivity.User(); u.id = "111"; u.tradeStatus = ""; u.unread = 1; News.tidy(ctx, java.util.Arrays.asList(u)); assertEquals("still waiting", 1, popups().size());
        u.unread = 0; News.tidy(ctx, java.util.Arrays.asList(u)); assertTrue("answered", popups().isEmpty());
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("role", "master").commit();
        assertFalse("never the admin", News.on(ctx));
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("role", "member").commit();
        assertTrue(News.on(ctx)); server.newsCode = 400;
        newsService(); waitFor("practice: refused once and off", () -> !News.on(ctx) && News.live == null);
        int k = asked("GET /api/news"); Thread.sleep(700); assertEquals(k, asked("GET /api/news"));
    }

    /** v7.9: an agent's trade is in the admin's leaderboard at once, not with the next minute. */
    @Test public void aarohi_admin_leaderboardMovesAtOnce() throws Exception {
        if (!BuildConfig.IS_AAROHI) return;
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("cookie", FakeServer.TOKEN).putInt("auth_v", 2).putString("role", "master").commit(); Api.setMemberName(ctx, "Admin");
        ActivityController<AdminActivity> c = Robolectric.buildActivity(AdminActivity.class).setup(); View r = c.get().getWindow().getDecorView();
        waitFor("page", () -> dump(r).contains("Leaderboard") && !dump(r).contains("777"));
        waitFor("waits for trades", () -> asked("GET /api/admin/live?since=m1") > 0);
        int whole = asked("GET /api/admin/stats?range=all"); long t = System.currentTimeMillis(); server.tradeN = 2;
        waitFor("the new number", () -> dump(r).contains("777"));
        assertTrue("fast: " + (System.currentTimeMillis() - t), System.currentTimeMillis() - t < 2500);
        assertEquals("only the dates on the screen", whole, asked("GET /api/admin/stats?range=all")); assertEquals(1, asked("GET /api/admin/stats?range=today"));
        waitFor("goes on from there", () -> asked("GET /api/admin/live?since=m2") > 0);
        c.pause(); Thread.sleep(1700); int n = asked("GET /api/admin/live"); Thread.sleep(2000); assertEquals("nothing while the page is closed", n, asked("GET /api/admin/live"));
    }

    @Test public void login_savesSessionAndName_wrongPasswordShowsError() throws Exception {
        LoginActivity a = Robolectric.buildActivity(LoginActivity.class).setup().get(); if (BuildConfig.IS_AAROHI) { assertNotNull(findText(a.getWindow().getDecorView(), "Telecaller")); ((View) findText(a.getWindow().getDecorView(), "Trade").getParent().getParent()).performClick(); }
        View root = a.getWindow().getDecorView();
        List<EditText> edits = new ArrayList<>();
        for (TextView t : texts(root)) if (t instanceof EditText) edits.add((EditText) t);
        assertEquals("name + password fields", 2, edits.size());
        edits.get(0).setText("Rahul");
        edits.get(1).setText("wrong");
        TextView btn = findText(root, "Login");
        btn.performClick();
        waitFor("wrong password error", () -> findText(root, "Incorrect password") != null);
        assertFalse(Api.hasSession(ctx));
        edits.get(1).setText(FakeServer.PASSWORD);
        btn.performClick();
        waitFor("session saved", () -> Api.hasSession(ctx));
        assertEquals("Rahul", Api.memberName(ctx));
        waitFor("list screen opened", () -> shadowOf(a).peekNextStartedActivity() != null);
        Intent next = shadowOf(a).getNextStartedActivity();
        assertEquals(ListActivity.class.getName(), next.getComponent().getClassName());
    }

    @Test public void list_tabs_filters_dates_search() throws Exception {
        loginSession("Rahul");
        ActivityController<ListActivity> c = Robolectric.buildActivity(ListActivity.class).setup();
        ListActivity a = c.get();
        View root = a.getWindow().getDecorView();
        ListView lv = findList(root);
        waitFor("list loaded", () -> lv.getAdapter().getCount() > 0);
        assertTrue(server.log.toString(), server.log.stream().anyMatch(x -> x.startsWith("GET /api/tq")));
        // TQ tab: Ravi, Sofiya, Anu (Old is not interested)
        if (BuildConfig.TEAM_ADMIN) {
            // Ashish Team: bonus-campaign users only (Plain has no bonus), first tab is "Activate"
            assertEquals(List.of("Ravi", "Sofiya", "Anu"), rowNames(lv));
            assertNotNull("tab counts", tabOf(root, "Activate", 3));
        } else {
            assertEquals(List.of("Ravi", "Sofiya", "Anu"), rowNames(lv));
            assertNotNull("tab counts", tabOf(root, "TQ", 3));
        }
        assertNotNull(tabOf(root, "Done", 0));
        assertNotNull(tabOf(root, "Not Int", 1));
        assertNotNull(tabOf(root, "Payment", 0));
        // Not Int tab
        tabOf(root, "Not Int", -1).performClick();
        assertEquals(List.of("Old"), rowNames(lv));
        tabOf(root, BuildConfig.TEAM_ADMIN ? "Activate" : "TQ", -1).performClick();
        // Filter dialog: Unread
        filterOf(root).performClick();
        AlertDialog d = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        RadioGroup what = null, when = null;
        for (View v : allViews(d.getWindow().getDecorView())) if (v instanceof RadioGroup) { if (what == null) what = (RadioGroup) v; else when = (RadioGroup) v; }
        ((RadioButton) what.getChildAt(1)).setChecked(true); // Unread
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of("Ravi"), rowNames(lv));
        assertNotNull("active filter line", findText(root, BuildConfig.IS_AAROHI ? "Filter: Unread" : "Unread"));
        if (!BuildConfig.IS_AAROHI) assertEquals("Filter 1", findText(root, "Filter").getText().toString());
        // ✕ hatao clears
        findText(root, Ui.t("✕ Clear", "✕ hatao")).performClick();
        assertEquals(3, lv.getAdapter().getCount());
        // Date: Aaj → only Ravi (last message 1 min ago); 3 din → Ravi, Sofiya, Anu
        filterOf(root).performClick();
        d = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        what = null; when = null;
        for (View v : allViews(d.getWindow().getDecorView())) if (v instanceof RadioGroup) { if (what == null) what = (RadioGroup) v; else when = (RadioGroup) v; }
        ((RadioButton) when.getChildAt(1)).setChecked(true); // Aaj
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        List<String> today = rowNames(lv);
        assertTrue("Ravi today", today.contains("Ravi"));
        assertFalse("Anu was 2 days ago", today.contains("Anu"));
        findText(root, Ui.t("✕ Clear", "✕ hatao")).performClick();
        // Bonus 2 filter
        filterOf(root).performClick();
        d = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        what = null;
        for (View v : allViews(d.getWindow().getDecorView())) if (v instanceof RadioGroup && what == null) what = (RadioGroup) v;
        ((RadioButton) what.getChildAt(3)).setChecked(true); // Bonus 2
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of("Ravi"), rowNames(lv));
        findText(root, Ui.t("✕ Clear", "✕ hatao")).performClick();
        // Search
        EditText search = null;
        for (TextView t : texts(root)) if (t instanceof EditText) search = (EditText) t;
        search.setText("sof");
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of("Sofiya"), rowNames(lv));
        search.setText("90000222");
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(List.of("Anu"), rowNames(lv));
        search.setText("");
        // Tap a row opens the chat with its data
        lv.performItemClick(lv, 1, 1);
        Intent i = shadowOf(a).getNextStartedActivity();
        assertEquals(ChatActivity.class.getName(), i.getComponent().getClassName());
        assertEquals("7581773680", i.getStringExtra("id"));
        c.pause().stop().destroy();
    }

    @Test public void markTradeDone_movesUserToDoneTab_withName_andUndo() throws Exception {
        loginSession("Rahul");
        Intent in = new Intent(ctx, ChatActivity.class).putExtra("id", "7581773680").putExtra("name", "Sofiya").putExtra("phone", "+9190000").putExtra("apps", "Choice").putExtra("tradeStatus", "");
        ActivityController<ChatActivity> cc = Robolectric.buildActivity(ChatActivity.class, in).setup();
        ChatActivity chat = cc.get();
        View root = chat.getWindow().getDecorView();
        findText(root, "✅ Done").performClick();
        AlertDialog d = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        if (BuildConfig.V24) {
            // Ashish Team (2 Dec 2026): first "Trade done in which app?" → Choice, then Yes.
            d.getListView().performItemClick(null, 0, 0);
            shadowOf(Looper.getMainLooper()).idle();
            d = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        }
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("status saved", () -> server.statusCalls.size() == 1);
        JSONObject call = server.statusCalls.get(0);
        assertEquals("7581773680", call.getString("chatId"));
        assertEquals("done", call.getString("status"));
        if (BuildConfig.V24) assertEquals("choice", call.getString("app"));
        assertEquals("Rahul", call.getString("by"));
        if (BuildConfig.TEAM_ADMIN) {
            // Ashish Team: Done is final for a member — the chat closes (locked).
            waitFor("chat closed after Done", chat::isFinishing);
        } else {
            waitFor("undo button shown", () -> findText(root, "↩ Wapas TQ mein") != null);
            assertNotNull(findText(root, "✅ Trade done · Rahul"));
        }
        cc.pause().stop().destroy();

        // Back on the list: fresh load, Sofiya in Done, not in TQ
        ActivityController<ListActivity> c = Robolectric.buildActivity(ListActivity.class).setup();
        View lroot = c.get().getWindow().getDecorView();
        ListView lv = findList(lroot);
        waitFor("list loaded", () -> lv.getAdapter().getCount() > 0);
        assertTrue("fresh list after status change", server.log.stream().anyMatch(x -> x.startsWith("GET /api/tq?fresh=1")));
        assertFalse(rowNames(lv).contains("Sofiya"));
        tabOf(lroot, "Done", -1).performClick();
        assertEquals(List.of("Sofiya"), rowNames(lv));
        View row = lv.getAdapter().getView(0, null, lv);
        if (BuildConfig.IS_AAROHI) assertNotNull("row shows the app and its state", said(row, "Choice: Done")); else assertNotNull("row shows who marked", findText(row, BuildConfig.V24 ? "✅ Choice · Rahul" : "✅ Trade done · Rahul"));
        c.pause().stop().destroy();

        // Undo (Ashish Team: a member can't; only the admin can)
        Intent in2 = new Intent(in).putExtra("tradeStatus", "done").putExtra("tradeBy", "Rahul");
        if (BuildConfig.TEAM_ADMIN) {
            ActivityController<ChatActivity> cm = Robolectric.buildActivity(ChatActivity.class, in2).setup();
            View rm = cm.get().getWindow().getDecorView();
            assertNotNull(findText(rm, Ui.t("🔒 Only the admin can move it back", "🔒 Sirf admin wapas la sakta hai")));
            assertNull(findText(rm, Ui.t("↩ Back to Activate", "↩ Wapas Activate mein")));
            cm.pause().stop().destroy();
            ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("role", "master").apply();
        }
        ActivityController<ChatActivity> cc2 = Robolectric.buildActivity(ChatActivity.class, in2).setup();
        View r2 = cc2.get().getWindow().getDecorView();
        findText(r2, BuildConfig.TEAM_ADMIN ? Ui.t("↩ Back to Activate", "↩ Wapas Activate mein") : "↩ Wapas TQ mein").performClick();
        ((AlertDialog) ShadowAlertDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("undo saved", () -> server.statusCalls.size() == 2);
        assertEquals("", server.statusCalls.get(1).getString("status"));
        waitFor("buttons back", () -> findText(r2, "🚫 Not int") != null);
        cc2.pause().stop().destroy();
    }

    @Test public void notInterested_movesUser() throws Exception {
        loginSession("Rahul");
        Intent in = new Intent(ctx, ChatActivity.class).putExtra("id", "222").putExtra("name", "Anu").putExtra("tradeStatus", "");
        ActivityController<ChatActivity> cc = Robolectric.buildActivity(ChatActivity.class, in).setup();
        View root = cc.get().getWindow().getDecorView();
        findText(root, "🚫 Not int").performClick();
        ((AlertDialog) ShadowAlertDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("saved", () -> server.statusCalls.size() == 1);
        assertEquals("not_interested", server.statusCalls.get(0).getString("status"));
        cc.pause().stop().destroy();
        ActivityController<ListActivity> c = Robolectric.buildActivity(ListActivity.class).setup();
        View lroot = c.get().getWindow().getDecorView();
        ListView lv = findList(lroot);
        waitFor("list loaded", () -> lv.getAdapter().getCount() > 0);
        assertFalse(rowNames(lv).contains("Anu"));
        assertNotNull(tabOf(lroot, "Not Int", 2));
        c.pause().stop().destroy();
    }

    @Test public void chat_loadsMessages_image_sendText_sendPhoto() throws Exception {
        loginSession("Rahul");
        Intent in = new Intent(ctx, ChatActivity.class).putExtra("id", "111").putExtra("name", "Ravi").putExtra("tradeStatus", "");
        ActivityController<ChatActivity> cc = Robolectric.buildActivity(ChatActivity.class, in).setup();
        ChatActivity chat = cc.get();
        View root = chat.getWindow().getDecorView();
        ListView lv = findList(root);
        waitFor("messages loaded", () -> lv.getAdapter().getCount() >= 4); // day label + 3 messages
        boolean sawUpi = false, sawPhoto = false;
        for (int i = 0; i < lv.getAdapter().getCount(); i++) {
            View v = lv.getAdapter().getView(i, null, lv);
            if (findText(v, "UPI: ravi@ybl") != null) sawUpi = true;
            ChatActivity.Msg m = (ChatActivity.Msg) lv.getAdapter().getItem(i);
            if ("FILE1".equals(m.fileId)) sawPhoto = true;
        }
        assertTrue(sawUpi);
        assertTrue(sawPhoto);
        { // Long-press a message copies its text (both apps)
            for (int i = 0; i < lv.getAdapter().getCount(); i++) {
                View v = lv.getAdapter().getView(i, null, lv);
                TextView upi = findText(v, "UPI: ravi@ybl");
                if (upi != null) { assertTrue(upi.performLongClick()); break; }
            }
            android.content.ClipboardManager cm = (android.content.ClipboardManager) chat.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            assertEquals("UPI: ravi@ybl", cm.getPrimaryClip().getItemAt(0).getText().toString());
            assertEquals(Ui.t("Copied ✅", "Copy ho gaya ✅"), org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        }
        waitFor("image requested", () -> server.log.stream().anyMatch(s -> s.startsWith("GET /api/telegram-file?file_id=FILE1")));
        // Send text
        EditText input = null;
        for (TextView t : texts(root)) if (t instanceof EditText) input = (EditText) t;
        input.setText("Funds bhej diye, trade kariye");
        findText(root, "➤").performClick();
        waitFor("text sent", () -> server.sentTexts.size() == 1);
        assertEquals("111", server.sentTexts.get(0).getString("chatId"));
        assertEquals("Funds bhej diye, trade kariye", server.sentTexts.get(0).getString("text"));
        assertEquals("", input.getText().toString());
        waitFor("sent message appears", () -> { for (int i = 0; i < lv.getAdapter().getCount(); i++) { ChatActivity.Msg m = (ChatActivity.Msg) lv.getAdapter().getItem(i); if (!m.pending && "Funds bhej diye, trade kariye".equals(m.text)) return true; } return false; });
        // Send photo
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(40, 30, android.graphics.Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
        Uri uri = Uri.parse("content://test/photo.png");
        // the activity opens the stream twice (bounds, then pixels)
        final byte[] bytes = out.toByteArray();
        shadowOf(chat.getContentResolver()).registerInputStreamSupplier(uri, () -> new ByteArrayInputStream(bytes));
        input.setText("Ye screenshot dekho");
        chat.onActivityResult(7, android.app.Activity.RESULT_OK, new Intent().setData(uri));
        waitFor("photo confirm dialog", () -> ShadowAlertDialog.getLatestDialog() != null && ShadowAlertDialog.getLatestDialog().isShowing());
        AlertDialog pd = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        pd.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("photo sent", () -> server.sentPhotos.size() == 1);
        JSONObject p = server.sentPhotos.get(0);
        assertEquals("111", p.getString("chatId"));
        assertEquals("image/jpeg", p.getString("mimeType"));
        assertEquals("Ye screenshot dekho", p.getString("caption"));
        assertTrue(p.getString("imageBase64").length() > 50);
        cc.pause().stop().destroy();
    }

    @Test public void replyMovesChatToTop_andMonthFilter() throws Exception {
        loginSession("Rahul");
        ActivityController<ListActivity> c = Robolectric.buildActivity(ListActivity.class).setup();
        View root = c.get().getWindow().getDecorView();
        ListView lv = findList(root);
        waitFor("list loaded", () -> lv.getAdapter().getCount() > 0);
        assertEquals(List.of("Ravi", "Sofiya", "Anu"), rowNames(lv));
        // "Is mahine" keeps users whose last message is in this IST month
        filterOf(root).performClick();
        AlertDialog d = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        RadioGroup what = null, when = null;
        for (View v : allViews(d.getWindow().getDecorView())) if (v instanceof RadioGroup) { if (what == null) what = (RadioGroup) v; else when = (RadioGroup) v; }
        assertEquals(Ui.G ? 6 : 5, when.getChildCount());
        assertTrue(((RadioButton) when.getChildAt(4)).getText().toString().startsWith(Ui.t("This month", "Is mahine")));
        ((RadioButton) when.getChildAt(4)).setChecked(true);
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(rowNames(lv).contains("Ravi"));
        findText(root, Ui.t("✕ Clear", "✕ hatao")).performClick();
        c.pause();
        // Reply to Anu (3rd) from the chat, come back: Anu is first at once
        Intent in = new Intent(ctx, ChatActivity.class).putExtra("id", "222").putExtra("name", "Anu").putExtra("tradeStatus", "");
        ActivityController<ChatActivity> cc = Robolectric.buildActivity(ChatActivity.class, in).setup();
        View cr = cc.get().getWindow().getDecorView();
        EditText input = null;
        for (TextView t : texts(cr)) if (t instanceof EditText) input = (EditText) t;
        input.setText("Hello Anu");
        findText(cr, "➤").performClick();
        waitFor("sent", () -> server.sentTexts.size() == 1);
        waitFor("send confirmed", () -> Api.lastSent.containsKey("222"));
        cc.pause().stop().destroy();
        c.resume();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("Anu", rowNames(lv).get(0));
        View row = lv.getAdapter().getView(0, null, lv);
        assertNotNull(findText(row, "You: Hello Anu"));
        c.pause().stop().destroy();
    }

    @Test public void aarohi_twoApps_doneInOneApp_keepsUserOpen_tagsAndLastMessageOnRow() throws Exception {
        if (!BuildConfig.V24) return;
        loginSession("Rahul");
        server.trades.put("111", new JSONObject().put("choice", "pending").put("angel", "pending"));
        // List row: app tags + the user's last message both visible outside the chat
        ActivityController<ListActivity> c = Robolectric.buildActivity(ListActivity.class).setup();
        View lroot = c.get().getWindow().getDecorView();
        ListView lv = findList(lroot);
        waitFor("list loaded", () -> lv.getAdapter().getCount() > 0);
        int ravi = rowNames(lv).indexOf("Ravi");
        View row = lv.getAdapter().getView(ravi, null, lv);
        if (BuildConfig.IS_AAROHI) { assertNotNull(said(row, "Choice: Pending")); assertNotNull(said(row, "Angel: Pending")); } else assertNotNull("pending app tags" + dump(row), findText(row, "⏳ Choice · ⏳ Angel"));
        assertNotNull("last message", findText(row, "UPI: ravi@ybl"));
        if (!BuildConfig.IS_AAROHI) for (TextView t : texts(row)) if (t.getText().toString().contains("Reply") || t.getText().toString().startsWith("Choice")) assertEquals("no app list / reply status on the row: " + t.getText(), View.GONE, t.getVisibility());
        c.pause().stop().destroy();
        // Chat: Done → Choice → Yes. Angel is still pending, so the user stays open (not locked, chat not closed).
        Intent in = new Intent(ctx, ChatActivity.class).putExtra("id", "111").putExtra("name", "Ravi").putExtra("tradeStatus", "").putExtra("trades", server.trades.get("111").toString());
        ActivityController<ChatActivity> cc = Robolectric.buildActivity(ChatActivity.class, in).setup();
        ChatActivity chat = cc.get();
        View root = chat.getWindow().getDecorView();
        assertNotNull("tags in chat", findText(root, (BuildConfig.IS_AAROHI ? "[⏳ Choice: Pending]  [⏳ Angel: Pending]" : "⏳ Choice · ⏳ Angel")));
        findText(root, "✅ Done").performClick();
        AlertDialog d = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        d.getListView().performItemClick(null, 0, 0);
        shadowOf(Looper.getMainLooper()).idle();
        ((AlertDialog) ShadowAlertDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("status saved", () -> server.statusCalls.size() == 1);
        assertEquals("choice", server.statusCalls.get(0).getString("app"));
        waitFor("tags updated", () -> findText(root, (BuildConfig.IS_AAROHI ? "[✅ Choice: Done]  [⏳ Angel: Pending]" : "✅ Choice · ⏳ Angel")) != null);
        assertFalse("chat stays open", chat.isFinishing());
        assertNotNull("buttons still there", findText(root, "💰 Payment"));
        cc.pause().stop().destroy();
        ActivityController<ListActivity> c2 = Robolectric.buildActivity(ListActivity.class).setup();
        ListView lv2 = findList(c2.get().getWindow().getDecorView());
        waitFor("list loaded", () -> lv2.getAdapter().getCount() > 0);
        assertTrue("still in Activate", rowNames(lv2).contains("Ravi"));
        View row2 = lv2.getAdapter().getView(rowNames(lv2).indexOf("Ravi"), null, lv2);
        waitFor("row shows Choice done, Angel pending", () -> { View x = lv2.getAdapter().getView(rowNames(lv2).indexOf("Ravi"), null, lv2); return BuildConfig.IS_AAROHI ? said(x, "Choice: Done") != null && said(x, "Angel: Pending") != null : findText(x, "✅ Choice · ⏳ Angel") != null; });
        c2.pause().stop().destroy();
    }

    @Test public void payment_sendsScreenshotAndCampaignMessage_movesToPaymentTab() throws Exception {
        loginSession("Rahul");
        Intent in = new Intent(ctx, ChatActivity.class).putExtra("id", "111").putExtra("name", "Ravi").putExtra("tradeStatus", "");
        ActivityController<ChatActivity> cc = Robolectric.buildActivity(ChatActivity.class, in).setup();
        ChatActivity chat = cc.get();
        View root = chat.getWindow().getDecorView();
        findText(root, "💰 Payment").performClick();
        if (BuildConfig.V24) {
            // "💰 Payment for which app?" → Choice (the list also has "✍ Custom message")
            waitFor("app picker", () -> ShadowAlertDialog.getLatestDialog() != null && ShadowAlertDialog.getLatestDialog().isShowing());
            AlertDialog ap = (AlertDialog) ShadowAlertDialog.getLatestDialog();
            assertEquals("✍ Custom message", ap.getListView().getAdapter().getItem(ap.getListView().getAdapter().getCount() - (BuildConfig.IS_AAROHI ? 2 : 1)).toString());
            ap.getListView().performItemClick(null, 0, 0);
        }
        waitFor("templates loaded + picker opened", () -> server.log.contains("GET /api/trade-templates") && shadowOf(chat).peekNextStartedActivity() != null);
        Intent picker = shadowOf(chat).getNextStartedActivity();
        assertEquals(Intent.ACTION_CHOOSER, picker.getAction());
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(60, 40, android.graphics.Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
        final byte[] bytes = out.toByteArray();
        Uri uri = Uri.parse("content://test/payment.png");
        shadowOf(chat.getContentResolver()).registerInputStreamSupplier(uri, () -> new ByteArrayInputStream(bytes));
        chat.onActivityResult(8, android.app.Activity.RESULT_OK, new Intent().setData(uri));
        waitFor("payment confirm dialog", () -> ShadowAlertDialog.getLatestDialog() != null && ShadowAlertDialog.getLatestDialog().isShowing() && findText(ShadowAlertDialog.getLatestDialog().getWindow().getDecorView(), "Search Share name") != null);
        ((AlertDialog) ShadowAlertDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("payment sent", () -> server.paymentCalls.size() == 1);
        JSONObject p = server.paymentCalls.get(0);
        assertEquals("111", p.getString("chatId"));
        assertEquals("choice", p.getString("template"));
        assertEquals("Rahul", p.getString("by"));
        assertEquals("image/jpeg", p.getString("mimeType"));
        assertTrue(p.getString("imageBase64").length() > 50);
        waitFor("status shown", () -> findText(root, Ui.t("💰 Payment sent", "💰 Payment bheja") + " · Choice · Rahul") != null);
        assertNotNull("Done still possible after payment", findText(root, "✅ Done"));
        cc.pause().stop().destroy();
        ActivityController<ListActivity> c = Robolectric.buildActivity(ListActivity.class).setup();
        View lroot = c.get().getWindow().getDecorView();
        ListView lv = findList(lroot);
        waitFor("list loaded", () -> lv.getAdapter().getCount() > 0);
        assertFalse("not in TQ any more", rowNames(lv).contains("Ravi"));
        tabOf(lroot, "Payment", -1).performClick();
        assertEquals(List.of("Ravi"), rowNames(lv));
        View row = lv.getAdapter().getView(0, null, lv);
        if (BuildConfig.IS_AAROHI) assertNotNull(dump(row), said(row, "Choice: Payment sent")); else assertNotNull(dump(row), findText(row, BuildConfig.V24 ? "💰 Choice · Rahul" : Ui.t("💰 Payment sent", "💰 Payment bheja") + " · Choice · Rahul"));
        if (BuildConfig.V24) assertNotNull("last message still on the row" + dump(row), findText(row, "You: 💰 Payment screenshot"));
        c.pause().stop().destroy();
    }

    @Test public void aarohi_payment_customMessage_andAdminPaymentMessages() throws Exception {
        if (!BuildConfig.V24) return;
        loginSession("Rahul");
        Intent in = new Intent(ctx, ChatActivity.class).putExtra("id", "111").putExtra("name", "Ravi").putExtra("tradeStatus", "");
        ActivityController<ChatActivity> cc = Robolectric.buildActivity(ChatActivity.class, in).setup();
        ChatActivity chat = cc.get();
        View root = chat.getWindow().getDecorView();
        findText(root, "💰 Payment").performClick();
        waitFor("app picker", () -> ShadowAlertDialog.getLatestDialog() != null && ShadowAlertDialog.getLatestDialog().isShowing());
        AlertDialog ap = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        ap.getListView().performItemClick(null, ap.getListView().getAdapter().getCount() - (BuildConfig.IS_AAROHI ? 2 : 1), 0); // ✍ Custom message
        shadowOf(Looper.getMainLooper()).idle();
        AlertDialog which = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotSame(ap, which);
        which.getListView().performItemClick(null, 0, 0); // for Choice
        waitFor("picker opened", () -> shadowOf(chat).peekNextStartedActivity() != null);
        shadowOf(chat).getNextStartedActivity();
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(60, 40, android.graphics.Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
        final byte[] bytes = out.toByteArray();
        Uri uri = Uri.parse("content://test/payment2.png");
        shadowOf(chat.getContentResolver()).registerInputStreamSupplier(uri, () -> new ByteArrayInputStream(bytes));
        chat.onActivityResult(8, android.app.Activity.RESULT_OK, new Intent().setData(uri));
        waitFor("confirm with a message box", () -> ShadowAlertDialog.getLatestDialog() != which && ShadowAlertDialog.getLatestDialog().isShowing());
        AlertDialog cd = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        EditText own = null; for (TextView t : texts(cd.getWindow().getDecorView())) if (t instanceof EditText) own = (EditText) t;
        assertNotNull("custom message box", own);
        own.setText("Bhai Reliance 1 share lo");
        cd.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("payment sent", () -> server.paymentCalls.size() == 1);
        assertEquals("Bhai Reliance 1 share lo", server.paymentCalls.get(0).getString("text"));
        assertEquals("choice", server.paymentCalls.get(0).getString("template"));
        cc.pause().stop().destroy();

        // Admin → ⚙️ Payment messages → Angel → change → Save
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("role", "master").apply();
        ActivityController<AdminActivity> ac = Robolectric.buildActivity(AdminActivity.class).setup();
        View ar = ac.get().getWindow().getDecorView();
        waitFor("admin loaded", () -> findText(ar, BuildConfig.IS_AAROHI ? "Messages" : "Payment messages") != null);
        messages(ar, 2, "Payment messages");
        waitFor("app list", () -> ShadowAlertDialog.getLatestDialog() != null && ShadowAlertDialog.getLatestDialog().isShowing() && findText(ShadowAlertDialog.getLatestDialog().getWindow().getDecorView(), "⚙️") != null);
        AlertDialog l = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        l.getListView().performItemClick(null, 1, 1); // Angel
        shadowOf(Looper.getMainLooper()).idle();
        AlertDialog ed = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        EditText box = null; for (TextView t : texts(ed.getWindow().getDecorView())) if (t instanceof EditText) box = (EditText) t;
        assertTrue("current message filled in", box.getText().toString().startsWith("Search Share name"));
        box.setText("Angel app kholo, Idea search karo, 1 share Delivery mein lo");
        ed.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("saved", () -> server.messageSaves.size() == 1);
        assertEquals("angel", server.messageSaves.get(0).getString("app"));
        assertEquals("Angel app kholo, Idea search karo, 1 share Delivery mein lo", server.messageSaves.get(0).getString("message"));
        ac.pause().stop().destroy();
    }

    @Test public void aarohi_adminSeesOneMembersChats_tabsShowFullCount_defaultAllDates() throws Exception {
        if (!BuildConfig.V24) return;
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("cookie", FakeServer.TOKEN).putInt("auth_v", 2).putString("role", "master").putString("member", "Ashish").apply();
        ActivityController<AdminActivity> ac = Robolectric.buildActivity(AdminActivity.class).setup();
        AdminActivity a = ac.get();
        View ar = a.getWindow().getDecorView();
        waitFor("members shown", () -> findText(ar, "Rahul") != null);
        if (BuildConfig.IS_AAROHI) for (View v : allViews(ar)) { if ("Chats of Rahul".contentEquals(String.valueOf(v.getContentDescription()))) v.performClick(); }
        else {
        TextView rahul = findText(ar, "Rahul");
        View p = rahul; while (p != null && !p.hasOnClickListeners()) p = (View) p.getParent();
        p.performClick();
        AlertDialog md = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        int n = md.getListView().getAdapter().getCount();
        assertEquals("👁 See Rahul's chats", md.getListView().getAdapter().getItem(n - 1).toString());
        md.getListView().performItemClick(null, n - 1, n - 1);
        }
        Intent i = shadowOf(a).getNextStartedActivity();
        assertEquals(ListActivity.class.getName(), i.getComponent().getClassName());
        assertEquals("Rahul", i.getStringExtra("asMember"));
        ac.pause().stop().destroy();
        ActivityController<ListActivity> c = Robolectric.buildActivity(ListActivity.class, i).setup();
        View lroot = c.get().getWindow().getDecorView();
        ListView lv = findList(lroot);
        waitFor("member list loaded", () -> server.log.stream().anyMatch(x -> x.startsWith("GET /api/tq") && x.contains("as=Rahul")));
        waitFor("rows", () -> lv.getAdapter().getCount() > 0);
        if (BuildConfig.IS_AAROHI) { assertNotNull(findText(lroot, "Rahul's chats")); assertNotNull(findText(lroot, "All apps")); } // v7.5: the admin's cards
        else { assertNotNull(findText(lroot, "👁 Rahul")); assertEquals("tab width follows its text", -2, findText(lroot, "🚀 Activate").getLayoutParams().width); }
        c.pause().stop().destroy();
    }

    @Test public void aarohi_memberLogsInWithId_andAdminCreatesIds() throws Exception {
        if (!BuildConfig.V24) return;
        // Member: ID + password → name shown in the app comes from the server
        LoginActivity la = Robolectric.buildActivity(LoginActivity.class).setup().get(); if (BuildConfig.IS_AAROHI) { assertNotNull(findText(la.getWindow().getDecorView(), "Telecaller")); ((View) findText(la.getWindow().getDecorView(), "Trade").getParent().getParent()).performClick(); }
        View root = la.getWindow().getDecorView();
        List<EditText> edits = new ArrayList<>();
        for (TextView t : texts(root)) if (t instanceof EditText) edits.add((EditText) t);
        assertEquals("Your ID", edits.get(0).getHint().toString());
        edits.get(0).setText("rahul01");
        edits.get(1).setText(FakeServer.PASSWORD);
        findText(root, "Login").performClick();
        waitFor("session saved", () -> Api.hasSession(ctx));
        assertEquals("rahul01", server.lastAuth.getString("name"));
        assertEquals("Rahul", Api.memberName(ctx));
        // Admin: 👤 Team IDs → ➕ New member ID → name / ID / password → Create
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("role", "master").apply();
        ActivityController<AdminActivity> ac = Robolectric.buildActivity(AdminActivity.class).setup();
        View ar = ac.get().getWindow().getDecorView();
        waitFor("admin loaded", () -> findText(ar, "Team IDs") != null);
        findText(ar, "Team IDs").performClick();
        if (BuildConfig.IS_AAROHI) {
            Intent ti = shadowOf(ac.get()).getNextStartedActivity();
            assertEquals("ids", ti.getStringExtra("mode"));
            View tr = Robolectric.buildActivity(TeamActivity.class, ti).setup().get().getWindow().getDecorView();
            waitFor("ID screen", () -> findText(tr, "+  Add new member") != null);
            findText(tr, "+  Add new member").performClick(); if (BuildConfig.IS_AAROHI) { AlertDialog what = (AlertDialog) org.robolectric.shadows.ShadowAlertDialog.getLatestDialog(); what.getListView().performItemClick(null, 0, 0); }
        } else {
        waitFor("ID list", () -> ShadowAlertDialog.getLatestDialog() != null && ShadowAlertDialog.getLatestDialog().isShowing());
        AlertDialog l = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertEquals("➕ New member ID", l.getListView().getAdapter().getItem(0).toString());
        l.getListView().performItemClick(null, 0, 0);
        }
        shadowOf(Looper.getMainLooper()).idle();
        AlertDialog nd = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        List<EditText> f = new ArrayList<>(); for (TextView t : texts(nd.getWindow().getDecorView())) if (t instanceof EditText) f.add((EditText) t);
        f.get(0).setText("Ashu"); f.get(1).setText("ashu01"); f.get(2).setText("secret123");
        nd.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("created", () -> server.accountCalls.size() == 1);
        JSONObject c = server.accountCalls.get(0);
        assertEquals("create", c.getString("action"));
        assertEquals("Ashu", c.getString("name"));
        assertEquals("ashu01", c.getString("id"));
        assertEquals("secret123", c.getString("password"));
        ac.pause().stop().destroy();
    }

    @Test public void dateFilter_defaultIsThisMonth() throws Exception {
        ListActivity.DEFAULT_DATE = "month";
        loginSession("Rahul");
        ActivityController<ListActivity> c = Robolectric.buildActivity(ListActivity.class).setup();
        View root = c.get().getWindow().getDecorView();
        waitFor("list loaded", () -> findList(root).getAdapter().getCount() > 0);
        filterOf(root).performClick();
        AlertDialog d = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        RadioGroup what = null, when = null;
        for (View v : allViews(d.getWindow().getDecorView())) if (v instanceof RadioGroup) { if (what == null) what = (RadioGroup) v; else when = (RadioGroup) v; }
        assertTrue("Is mahine selected by default", ((RadioButton) when.getChildAt(4)).isChecked());
        if (!BuildConfig.IS_AAROHI) assertEquals("Filter", findText(root, "Filter").getText().toString());
        c.pause().stop().destroy();
    }

    @Test public void expiredSession_goesToLogin() throws Exception {
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("cookie", "expired").putInt("auth_v", 2).apply();
        Api.setMemberName(ctx, "Rahul");
        ActivityController<ListActivity> c = Robolectric.buildActivity(ListActivity.class).setup();
        waitFor("login opened", () -> { Intent n = shadowOf(c.get()).peekNextStartedActivity(); return n != null && n.getComponent().getClassName().equals(LoginActivity.class.getName()); });
        assertFalse(Api.hasSession(ctx));
    }

    @Test public void missingMemberName_isAsked() throws Exception {
        ctx.getSharedPreferences("aisha_team", Context.MODE_PRIVATE).edit().putString("cookie", FakeServer.TOKEN).putInt("auth_v", 2).apply();
        ActivityController<ListActivity> c = Robolectric.buildActivity(ListActivity.class).setup();
        AlertDialog d = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotNull("name dialog", d);
        EditText et = null;
        for (View v : allViews(d.getWindow().getDecorView())) if (v instanceof EditText) et = (EditText) v;
        et.setText("Priya");
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("Priya", Api.memberName(ctx));
        c.pause().stop().destroy();
    }

    private static List<View> allViews(View v) {
        List<View> out = new ArrayList<>();
        out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) out.addAll(allViews(((ViewGroup) v).getChildAt(i)));
        return out;
    }

    @Test public void aarohi_memberBanner_lockedDone_andAdminDashboard() throws Exception {
        if (!BuildConfig.TEAM_ADMIN) return;
        loginSession("Rahul");
        server.tradeStatus.put("7581773680", "done"); server.tradeBy.put("7581773680", "Rahul"); server.locked.add("7581773680");
        server.target = 5;
        ActivityController<ListActivity> c = Robolectric.buildActivity(ListActivity.class).setup();
        ListActivity la = c.get();
        View lroot = la.getWindow().getDecorView();
        ListView lv = findList(lroot);
        waitFor("list loaded", () -> lv.getAdapter().getCount() > 0);
        String bannerStart = Ui.t("🏆 Your trades done: 1", "🏆 Aapne 1 trade karwaye");
        waitFor("member banner", () -> findText(lroot, bannerStart) != null);
        assertTrue(findText(lroot, bannerStart).getText().toString().contains(Ui.t("Today 1/5", "Aaj 1/5")));
        tabOf(lroot, "Done", -1).performClick();
        assertEquals(List.of("Sofiya"), rowNames(lv));
        View row = lv.getAdapter().getView(0, null, lv);
        assertNotNull("locked row", findText(row, BuildConfig.IS_AAROHI ? "Trade done, chat closed" : "🔒"));
        shadowOf(la).clearNextStartedActivities();
        lv.performItemClick(row, 0, 0);
        assertNull("locked chat does not open", shadowOf(la).getNextStartedActivity());
        c.pause().stop().destroy();

        // Admin password → admin dashboard
        Api.clearSession(ctx);
        LoginActivity a = Robolectric.buildActivity(LoginActivity.class).setup().get(); if (BuildConfig.IS_AAROHI) { assertNotNull(findText(a.getWindow().getDecorView(), "Telecaller")); ((View) findText(a.getWindow().getDecorView(), "Trade").getParent().getParent()).performClick(); }
        View root = a.getWindow().getDecorView();
        List<EditText> edits = new ArrayList<>();
        for (TextView t : texts(root)) if (t instanceof EditText) edits.add((EditText) t);
        edits.get(0).setText("Ashish");
        edits.get(1).setText(FakeServer.ADMIN_PASSWORD);
        findText(root, "Login").performClick();
        waitFor("admin session", () -> Api.isMaster(ctx));
        assertTrue(server.lastAuth.getBoolean("app"));
        assertEquals("Ashish", server.lastAuth.getString("name"));
        waitFor("admin screen opened", () -> shadowOf(a).peekNextStartedActivity() != null);
        assertEquals(AdminActivity.class.getName(), shadowOf(a).getNextStartedActivity().getComponent().getClassName());

        ActivityController<AdminActivity> ac = Robolectric.buildActivity(AdminActivity.class).setup();
        View ar = ac.get().getWindow().getDecorView();
        waitFor("stats shown", () -> findText(ar, BuildConfig.IS_AAROHI ? "Choice" : "Choice FinX") != null && findText(ar, "Rahul") != null);
        assertNotNull(findText(ar, "17"));
        assertTrue(server.log.contains("GET /api/admin/stats?range=" + (BuildConfig.IS_AAROHI ? "all" : "today")));
        if (BuildConfig.V2) {
            // v2.0: tap a number → the users behind it, with phone numbers
            findText(ar, "17").performClick();
            {
                // v2.7 / v3.3: the list opens on its own dark screen (both apps)
            Intent li = shadowOf(ac.get()).getNextStartedActivity();
            if (BuildConfig.IS_AAROHI) { // v6.0: the big number opens the comparison; its button opens this list
                assertEquals("compare", li.getStringExtra("mode"));
                li = new Intent(ctx, AdminListActivity.class).putExtra("key", "accounts").putExtra("title", "Account open").putExtra("range", "today").putExtra("count", 2).putExtra("query", "range=today");
            }
            assertEquals(AdminListActivity.class.getName(), li.getComponent().getClassName());
            assertEquals("accounts", li.getStringExtra("key"));
            ActivityController<AdminListActivity> lc = Robolectric.buildActivity(AdminListActivity.class, li).setup();
            View lr = lc.get().getWindow().getDecorView();
            waitFor("list asked", () -> server.listCalls.size() == 1);
            assertTrue(server.listCalls.get(0), server.listCalls.get(0).contains("key=accounts"));
            waitFor("list shown", () -> findText(lr, "90000 11111") != null);
            assertNotNull(findText(lr, "90000 22222"));
            findText(lr, Ui.t("Copy all 2 numbers", "Saare 2 number copy karo")).performClick();
            shadowOf(Looper.getMainLooper()).idle();
            android.content.ClipboardManager cm = (android.content.ClipboardManager) lc.get().getSystemService(Context.CLIPBOARD_SERVICE);
            assertNotNull("numbers copied", cm.getPrimaryClip());
            assertEquals("9000011111\n9000022222", cm.getPrimaryClip().getItemAt(0).getText().toString());
            lc.pause().stop().destroy();
            }
        }
        findText(ar, Ui.t("Yesterday", "Kal")).performClick();
        if (!BuildConfig.IS_AAROHI) waitFor("yesterday loaded", () -> server.log.contains("GET /api/admin/stats?range=yesterday"));
        // Split users: pick both members, "only not given", confirm
        if (!BuildConfig.IS_AAROHI) { // Ashish Team v5.0 gives users on its own screen (ShotTest.teamScreens)
        findText(ar, Ui.t("Give users", "Users baanto")).performClick();
        AlertDialog d1 = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        d1.getListView().performItemClick(null, 0, 0);
        d1.getListView().performItemClick(null, 1, 1);
        d1.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(android.os.Looper.getMainLooper()).idle();
        AlertDialog d2 = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        d2.getListView().performItemClick(null, 0, 0);
        shadowOf(android.os.Looper.getMainLooper()).idle();
        AlertDialog d3 = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        d3.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("assign called", () -> server.assignCalls.size() == 1);
        JSONObject call = server.assignCalls.get(0);
        assertEquals("unassigned", call.getString("scope"));
        assertEquals(2, call.getJSONArray("members").length());
        }
        // Bonus message: paste → Check (dry) → Bhejo → Pakka → send
        messages(ar, 0, Ui.t("Send bonus", "Bonus message bhejo"));
        AlertDialog b1 = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        EditText nums = null; for (TextView t : texts(b1.getWindow().getDecorView())) if (t instanceof EditText && nums == null) nums = (EditText) t; // first box = numbers
        nums.setText("+91 98765 11111\n9876522222, 919876533333");
        if (BuildConfig.V24) { for (View v : allViews(b1.getWindow().getDecorView())) if (v instanceof android.widget.Spinner) ((android.widget.Spinner) v).setSelection(2); } // Angel
        b1.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("dry run called", () -> server.bonusCalls.size() == 1);
        assertEquals("dry", server.bonusCalls.get(0).getString("step"));
        assertEquals("step1", server.bonusCalls.get(0).getString("mode"));
        waitFor("dry result shown", () -> ShadowAlertDialog.getLatestDialog() != b1);
        AlertDialog b2 = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertEquals(Ui.t("Send (2)", "Bhejo (2)"), b2.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
        assertTrue(server.bonusCalls.size() == 1); // nothing sent yet
        b2.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(android.os.Looper.getMainLooper()).idle();
        AlertDialog b3 = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        b3.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("send called", () -> server.bonusCalls.size() == 2);
        assertEquals("send", server.bonusCalls.get(1).getString("step"));
        assertTrue(server.bonusCalls.get(1).getString("numbers").contains("98765 11111"));
        if (BuildConfig.V24) { assertEquals("angel", server.bonusCalls.get(0).getString("app")); assertEquals("angel", server.bonusCalls.get(1).getString("app")); }
        if (BuildConfig.V2) {
            // v2.0: custom message — own text to the pasted numbers
            shadowOf(android.os.Looper.getMainLooper()).idle();
            messages(ar, 1, "Send bonus");
            AlertDialog c1 = (AlertDialog) ShadowAlertDialog.getLatestDialog();
            List<EditText> eds = new ArrayList<>(); for (TextView t : texts(c1.getWindow().getDecorView())) if (t instanceof EditText) eds.add((EditText) t);
            eds.get(0).setText("9876511111");
            RadioGroup rg = null; for (View v : allViews(c1.getWindow().getDecorView())) if (v instanceof RadioGroup) rg = (RadioGroup) v;
            rg.check(3);
            eds.get(1).setText("Hello, your trade is pending");
            c1.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            waitFor("custom dry run", () -> server.bonusCalls.size() == 3);
            assertEquals("custom", server.bonusCalls.get(2).getString("mode"));
            assertEquals("Hello, your trade is pending", server.bonusCalls.get(2).getString("text"));
            assertEquals("dry", server.bonusCalls.get(2).getString("step"));
        }
        ac.pause().stop().destroy();
    }
}

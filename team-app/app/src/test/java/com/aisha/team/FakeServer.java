package com.aisha.team;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okio.Buffer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Stand-in for the Aisha dashboard server, with the same routes and JSON shapes as production. */
class FakeServer {
    volatile JSONObject block; final java.util.List<JSONObject> askedAdmin = java.util.Collections.synchronizedList(new java.util.ArrayList<>()); // v8.9
    volatile JSONObject update; volatile byte[] updateFile = new byte[0]; volatile String revPin = "246810"; // v6.5
    static final String PASSWORD = "test-pass";
    static final String TOKEN = "tok123";
    static final String ADMIN_PASSWORD = "admin-pass";
    volatile JSONObject lastAuth;
    final java.util.Set<String> locked = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    volatile int target = 0;
    final List<JSONObject> bonusCalls = java.util.Collections.synchronizedList(new ArrayList<>());
    final List<String> listCalls = java.util.Collections.synchronizedList(new ArrayList<>());
    final List<JSONObject> assignCalls = java.util.Collections.synchronizedList(new ArrayList<>());
    int goal = 700;
    final List<String> reportCalls = java.util.Collections.synchronizedList(new ArrayList<>());
    final List<JSONObject> revenueCalls = java.util.Collections.synchronizedList(new ArrayList<>());
    final MockWebServer http = new MockWebServer();
    final List<String> log = Collections.synchronizedList(new ArrayList<>());
    final List<JSONObject> sentTexts = Collections.synchronizedList(new ArrayList<>());
    final List<JSONObject> sentPhotos = Collections.synchronizedList(new ArrayList<>());
    final List<JSONObject> statusCalls = Collections.synchronizedList(new ArrayList<>());
    final List<JSONObject> paymentCalls = Collections.synchronizedList(new ArrayList<>());
    final Map<String, String> tradeCampaign = Collections.synchronizedMap(new LinkedHashMap<>());
    final Map<String, JSONObject> trades = Collections.synchronizedMap(new LinkedHashMap<>()); // Ashish Team per-app trades
    final List<JSONObject> messageSaves = Collections.synchronizedList(new ArrayList<>());
    final List<JSONObject> accountCalls = Collections.synchronizedList(new ArrayList<>());
    final JSONArray accounts = new JSONArray();
    final Map<String, String> CUSTOM_DEFAULTS = Collections.synchronizedMap(new LinkedHashMap<>());
    static final String CHOICE_MSG = "Search Share name\n(Idea)\nAND 1st wala select kriye...\nThen quantity 1\nSelect - Market price \nDelivery mein tick krke buy kriye then screenshot bhjeye!! ☺️";
    final Map<String, String> tradeStatus = Collections.synchronizedMap(new LinkedHashMap<>());
    final Map<String, String> tradeBy = Collections.synchronizedMap(new LinkedHashMap<>());
    final long now = System.currentTimeMillis();

    FakeServer() throws Exception {
        SetupActivity.skip = true;
        http.setDispatcher(new Dispatcher() { @Override public MockResponse dispatch(RecordedRequest r) { return handle(r); } });
        http.start(java.net.InetAddress.getByName("127.0.0.1"), 0);
        tradeStatus.put("7581773680", "");   // Sofiya
        tradeStatus.put("111", "");          // Ravi (unread, bonus step2, today)
        tradeStatus.put("222", "");          // Anu (HDFC, 2 days ago)
        tradeStatus.put("333", "not_interested"); // Old (not interested)
        tradeStatus.put("444", "");          // Plain (TQ, no bonus)
    }

    final java.util.List<JSONObject> photoCalls = new java.util.concurrent.CopyOnWriteArrayList<>();
    final java.util.List<String> chatCalls = new java.util.concurrent.CopyOnWriteArrayList<>(), compareCalls = new java.util.concurrent.CopyOnWriteArrayList<>();
    volatile long creditAt; // v7.2
    final java.util.List<String> countCalls = new java.util.concurrent.CopyOnWriteArrayList<>();
    final java.util.List<JSONObject> praiseCalls = new java.util.concurrent.CopyOnWriteArrayList<>();
    JSONObject alertSet = new JSONObject();
    volatile JSONObject meNow; final java.util.List<JSONObject> v68 = new java.util.concurrent.CopyOnWriteArrayList<>(); String breakState = "";
    JSONObject duty() throws Exception { long t = System.currentTimeMillis(); JSONObject d = new JSONObject().put("late", 5).put("from", "00:00").put("to", "23:59").put("days", new JSONObject().put(Ui.day(t), true).put(Ui.day(t + 86400000L), false)); if (!breakState.isEmpty()) d.put("break", new JSONObject().put("status", breakState).put("mins", 30).put("asked", 1000L).put("asked", t - 60000).put("until", breakState.equals("accepted") ? t + 1800000L : 0)); return d; }
    static JSONObject o(Object... kv) throws Exception { JSONObject j = new JSONObject(); for (int i = 0; i < kv.length; i += 2) j.put((String) kv[i], kv[i + 1]); return j; }
    final java.util.List<String> asked = new java.util.concurrent.CopyOnWriteArrayList<>();
    final JSONObject switches = new JSONObject(); { try { for (String k : new String[]{ "alarm", "fine", "chats" }) switches.put(k, o("on", true, "until", 0L)); } catch (Exception ignored) { } }
    long adminAt; boolean hidden, noCallers; final java.util.List<JSONObject> callPosts = new java.util.concurrent.CopyOnWriteArrayList<>(); JSONArray leads = new JSONArray(); // v8.6
    volatile boolean dutyOn; boolean wallet; int payStatus = 200;
    final java.util.List<String> dutyCalls = new java.util.concurrent.CopyOnWriteArrayList<>();
    final java.util.List<JSONObject> adminDuty = new java.util.concurrent.CopyOnWriteArrayList<>(), walletCalls = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** v8.5: December runs till 5 January. */
    static JSONObject pm() throws Exception { return o("cur", o("month", "2026-12", "from", "2026-12-01", "to", "2027-01-05"), "prev", o("month", "2026-11", "from", "2026-11-01", "to", "2026-11-30")); }
    JSONArray pays() throws Exception {
        int adv = 1000 , sal = 0; for (int i = 0; i < paid.length(); i++) if (paid.getJSONObject(i).getString("kind").equals("salary")) sal += paid.getJSONObject(i).getInt("amount");
        JSONArray d = new JSONArray(); for (int i = 0; i < 9; i++) d.put(o("day", "2026-12-" + (31 - i), "trades", 40 + i, "earned", 1000 + i * 25, "advance", i == 2 ? 1000 : 0));
        return new JSONArray().put(o("month", "2026-12", "from", "2026-12-01", "to", "2027-01-05", "trades", 498, "earned", 12441, "cut", 0, "advance", adv, "salary", sal, "left", 12441 - adv - sal, "days", d));
    }
    static byte[] shot() {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(540, 1170, android.graphics.Bitmap.Config.ARGB_8888); b.eraseColor(0xFFF4F7FC); android.graphics.Canvas c = new android.graphics.Canvas(b); android.graphics.Paint p = new android.graphics.Paint(1);
        p.setColor(0xFF1F9D61); c.drawCircle(270, 420, 70, p); p.setColor(0xFF16213A); p.setTextSize(90); p.setTextAlign(android.graphics.Paint.Align.CENTER); c.drawText("Rs 5,000", 270, 620, p);
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, o); return o.toByteArray();
    }
    private static byte[] photo() {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(80, 80, android.graphics.Bitmap.Config.ARGB_8888); b.eraseColor(0xFFCC7722);
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, o); return o.toByteArray();
    }
    /** v7.3: accounts of each app added up in 48 steps from midnight till now. */
    JSONObject graph(String[] n, int[] all) throws Exception {
        long a = Ui.parse(Ui.day(now) + "T00:00:00Z") - 19800000L; JSONArray l = new JSONArray();
        for (int i = 0; i < n.length; i++) if (all[i] > 0) { JSONArray v = new JSONArray(); for (int k = 0; k <= 48; k++) v.put((int) Math.round(all[i] * Math.pow(k / 48.0, 2.1 + i * .3))); l.put(new JSONObject().put("app", n[i]).put("v", v)); }
        return new JSONObject().put("from", a).put("to", Math.max(now, a + 3600000L)).put("apps", l);
    }
    /** v7.7: answers of the live line; off = 404 as on an older server. */
    volatile boolean liveOn, partFirst; final java.util.concurrent.BlockingQueue<JSONObject> liveChat = new java.util.concurrent.LinkedBlockingQueue<>(), liveList = new java.util.concurrent.LinkedBlockingQueue<>();
    final java.util.concurrent.BlockingQueue<JSONObject> news = new java.util.concurrent.LinkedBlockingQueue<>(); volatile int newsCode = 200, tradeN = 1; final java.util.List<String> newsBg = new java.util.concurrent.CopyOnWriteArrayList<>();
    volatile JSONObject bank; volatile JSONArray paid = new JSONArray(); volatile int advance;
    volatile JSONArray tqUsers; volatile JSONObject tqMe;
    boolean big; JSONObject liveNow; // more agents for the pictures
    JSONObject live() throws Exception {
        if (liveNow != null) return liveNow;
        return new JSONObject().put("rahul", o("online", true, "made", 50, "waiting", 7, "reply", 360000L, "wallet", 620, "low", false, "last", now - 720000L, "hour", 4, "hot", true, "eta", now + 1000L, "line", new JSONArray("[0,0,0,1,1,1,2]"))).put("ashu", o("online", false, "made", 0, "waiting", 0, "reply", 1440000L, "wallet", 40, "low", true, "last", now - 6300000L, "hour", 0, "line", new JSONArray("[0,0,1,1,1,1,1]")));
    }
    String base() { return "http://127.0.0.1:" + http.getPort(); }
    void stop() { try { http.shutdown(); } catch (Exception ignored) { } }

    static String iso(long t) { java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"); f.setTimeZone(java.util.TimeZone.getTimeZone("UTC")); return f.format(new java.util.Date(t)); }

    private JSONObject user(String id, String name, String apps, String bonus, int unread, long last, String lastText, String dir) throws Exception {
        JSONObject u = new JSONObject();
        u.put("id", id).put("name", name).put("phone", "+9190000" + id).put("apps", new JSONArray(apps.isEmpty() ? new String[0] : apps.split(","))).put("bonus", bonus)
            .put("tradeStatus", tradeStatus.get(id)).put("tradeStatusAt", tradeStatus.get(id).isEmpty() ? "" : iso(now)).put("tradeStatusBy", tradeBy.getOrDefault(id, "")).put("tradeCampaign", tradeCampaign.getOrDefault(id, ""))
            .put("last", new JSONObject().put("text", lastText).put("direction", dir).put("time", iso(last))).put("lastTime", last).put("unread", unread);
        if (trades.containsKey(id)) u.put("trades", trades.get(id));
        return u;
    }

    private MockResponse handle(RecordedRequest ex) {
        try {
            okhttp3.HttpUrl url = ex.getRequestUrl();
            String path = url.encodedPath();
            String query = url.encodedQuery();
            String method = ex.getMethod();
            log.add(method + " " + path + (query == null ? "" : "?" + query));
            String body = ex.getBody().readUtf8();
            if (path.equals("/api/auth") && method.equals("POST")) {
                lastAuth = new JSONObject(body);
                String pw = lastAuth.optString("password");
                String role = pw.equals(ADMIN_PASSWORD) ? "master" : pw.equals(PASSWORD) ? lastAuth.optString("side").equals("caller") ? "caller" : "member" : "";
                if (role.isEmpty()) return send(401, new JSONObject().put("error", "Incorrect password."));
                // Ashish Team: login with an ID ("rahul01") — the server answers with the member's name.
                String shown = lastAuth.optString("name").equals("rahul01") ? "Rahul" : lastAuth.optString("name");
                return send(200, new JSONObject().put("authenticated", true).put("role", role).put("name", shown)).addHeader("Set-Cookie", "aarohi_admin_session=" + TOKEN + "; Path=/; HttpOnly; Secure; SameSite=strict");
            }
            String cookie = ex.getHeader("Cookie");
            if (cookie == null || !cookie.equals("aarohi_admin_session=" + TOKEN)) return send(401, new JSONObject().put("error", "Unauthorized"));
            switch (path) {
                case "/api/tq": {
                    if (tqUsers != null) return send(200, new JSONObject().put("users", tqUsers).put("me", tqMe != null ? tqMe : new JSONObject().put("name", "Ashish")));
                    JSONArray users = new JSONArray();
                    users.put(user("111", "Ravi", "Choice", "step2", 2, now - 60000, "UPI: ravi@ybl", "in"));
                    users.put(user("7581773680", "Sofiya", "Choice,Bajaj", "step1", 0, now - 3600000, "Ok", "admin"));
                    users.put(user("222", "Anu", "HDFC", "step1", 0, now - 26 * 3600000L, "Apka Bonus Ready Hai", "bot"));
                    users.put(user("333", "Old", "Choice", "step1", 0, now - 86400000L, "nahi", "in"));
                    if (BuildConfig.TEAM_ADMIN) users.put(user("444", "Plain", "Choice", "", 0, now - 7200000L, "hi", "in")); // TQ without bonus: must be hidden in Ashish Team
                    for (int i = 0; i < users.length(); i++) { JSONObject u = users.getJSONObject(i); if (locked.contains(u.getString("id"))) u.put("locked", true).put("last", JSONObject.NULL).put("unread", 0); }
                    return send(200, new JSONObject().put("users", users).put("live", "e.5").put("me", meNow != null ? meNow : new JSONObject().put("name", "Rahul").put("target", target)));
                }
                case "/api/admin/live": { // v7.9
                    long end = System.currentTimeMillis() + 1500; while (("m" + tradeN).equals(url.queryParameter("since")) && System.currentTimeMillis() < end) Thread.sleep(20);
                    return send(200, new JSONObject().put("mark", "m" + tradeN));
                }
                case "/api/news": { // v7.8
                    newsBg.add(String.valueOf(ex.getHeader("X-Background")));
                    if (newsCode != 200) return send(newsCode, new JSONObject().put("error", "no"));
                    JSONObject n = news.poll(300, java.util.concurrent.TimeUnit.MILLISECONDS);
                    return send(200, n != null ? n : new JSONObject().put("cur", String.valueOf(url.queryParameter("cur")).isEmpty() ? "e.1.1" : url.queryParameter("cur")).put("chats", new JSONArray()));
                }
                case "/api/messages": {
                    JSONArray m = new JSONArray();
                    if (partFirst && query.contains("fast=1")) return send(200, new JSONObject().put("chatId", "111").put("part", true).put("messages", m.put(new JSONObject().put("id", 3).put("direction", "in").put("text", "Only the last one").put("fileId", "").put("time", iso(now - 60000)).put("status", "received"))));
                    m.put(new JSONObject().put("id", 1).put("direction", "bot").put("text", "Apka Bonus Ready Hai ‼️").put("fileId", "").put("time", iso(now - 600000)).put("status", "sent"));
                    m.put(new JSONObject().put("id", 2).put("direction", "in").put("text", "").put("fileId", "FILE1").put("time", iso(now - 300000)).put("status", "received"));
                    m.put(new JSONObject().put("id", 3).put("direction", "in").put("text", "UPI: ravi@ybl").put("fileId", "").put("time", iso(now - 60000)).put("status", "received"));
                    int extra = 0;
                    synchronized (sentTexts) { for (JSONObject t : sentTexts) m.put(new JSONObject().put("id", 100 + extra++).put("direction", "admin").put("text", t.optString("text")).put("fileId", "").put("time", iso(now)).put("status", "manual_admin")); }
                    return send(200, new JSONObject().put("chatId", query == null ? "" : query.replace("chatId=", "")).put("messages", m));
                }
                case "/api/admin/stats": {
                    JSONObject st = new JSONObject()
                        .put("range", new JSONObject().put("label", "Aaj").put("from", "2026-11-27").put("to", "2026-11-27"))
                        .put("leads", 40)
                        .put("accounts", new JSONObject().put("total", 17).put("byApp", new JSONObject().put("Choice FinX", 12).put("Angel One", 5).put("Upstox", 0)).put("liveApp", "Upstox").put("apps", new JSONArray().put("Choice FinX").put("Angel One").put("Bajaj").put("Upstox")).put("byTask", new JSONArray().put(11).put(6).put(0)))
                        .put("trade", new JSONObject().put("payment", 4).put("done", 3).put("notInt", 1))
                        .put("bonus", new JSONObject().put("total", 110).put("replied", 55).put("noReply", 55).put("active", 90).put("unassigned", 30).put("allUnassigned", 30).put("allActive", 90).put("interested", 48).put("notInterested", 7).put("funds", 107))
                        .put("members", new JSONArray()
                            .put(new JSONObject().put("name", "Rahul").put("assigned", 30).put("payment", 2).put("done", 2).put("notInt", 0).put("target", 5).put("todayDone", 2))
                            .put(new JSONObject().put("name", "Ashu").put("assigned", 30).put("payment", 2).put("done", 1).put("notInt", 1).put("target", 0).put("todayDone", 1)));
                    // Ashish Team v3.0: per-app numbers + chart
                    java.util.function.Function<int[], JSONObject> n3 = a -> { try { return new JSONObject().put("payment", a[0]).put("done", a[1]).put("notInt", a[2]); } catch (Exception e) { return null; } };
                    st.put("tradeByApp", new JSONObject().put("choice", n3.apply(new int[]{ 58, 41, 6 })).put("angel", n3.apply(new int[]{ 49, 37, 3 })).put("hdfc", n3.apply(new int[3])).put("other", n3.apply(new int[3])));
                    st.getJSONArray("members").getJSONObject(0).put("byApp", new JSONObject().put("choice", n3.apply(new int[]{ 32, 21, 2 })).put("angel", n3.apply(new int[]{ 9, 7, 1 })));
                    st.getJSONArray("members").getJSONObject(1).put("byApp", new JSONObject().put("choice", n3.apply(new int[]{ 26, 20, 4 })).put("angel", n3.apply(new int[]{ 40, 30, 2 })));
                    int[][] dd = { {4, 0}, {9, 3}, {12, 8}, {2, 0}, {15, 11}, {18, 22}, {7, 13} };
                    JSONArray days = new JSONArray(); for (int i = 0; i < 7; i++) days.put(new JSONObject().put("d", "2026-12-" + (18 + i)).put("choice", dd[i][0]).put("angel", dd[i][1]));
                    st.put("daily", days).put("goal", goal).put("leadsWithPhone", 22);
                    st.getJSONArray("members").getJSONObject(0).put("given", 64).put("replied", 41);
                    st.getJSONArray("members").getJSONObject(1).put("given", 46).put("replied", 14);
                    // v7.3: every campaign by its own name, yesterday till now, online and money of today
                    java.util.function.BiFunction<String, int[], JSONObject> ap = (k, x) -> { try { return n3.apply(x).put("key", k); } catch (Exception e) { return null; } };
                    st.getJSONArray("members").getJSONObject(0).put("yesterdayDone", 0).put("apps", new JSONArray().put(ap.apply("angel", new int[]{ 9, 7, 1 })).put(ap.apply("choice", new int[]{ 32, tradeN > 1 ? 777 : 21, 2 })).put(ap.apply("5paisa", new int[3])));
                    st.getJSONArray("members").getJSONObject(1).put("yesterdayDone", 3).put("apps", new JSONArray().put(ap.apply("angel", new int[]{ 40, 30, 2 })).put(ap.apply("choice", new int[]{ 26, 20, 4 })).put(ap.apply("5paisa", new int[3])));
                    st.put("leadsOpened", 9).put("msgApps", new JSONObject().put("angel", new JSONObject().put("sent", 78).put("replied", 33).put("notInt", 3)).put("choice", new JSONObject().put("sent", 54).put("replied", 21).put("notInt", 2)).put("5paisa", new JSONObject().put("sent", 20).put("replied", 8).put("notInt", 1)));
                    st.put("graph", graph(new String[]{ "Choice FinX", "Angel One", "Upstox" }, new int[]{ 12, 5, 0 }));
                    if (big) {
                        st.put("leads", 2140).put("leadsWithPhone", 1240).put("leadsOpened", 410);
                        st.put("accounts", new JSONObject().put("total", 742).put("byApp", new JSONObject().put("Choice FinX", 310).put("Angel One", 230).put("5paisa", 180).put("Upstox", 22)).put("liveApp", "5paisa").put("apps", new JSONArray().put("Angel One").put("Choice FinX").put("5paisa").put("Upstox")));
                        st.put("graph", graph(new String[]{ "Angel One", "Choice FinX", "5paisa", "Upstox" }, new int[]{ 230, 310, 180, 22 }));
                        JSONArray ms = new JSONArray(); Object[][] mm = { { "Abhay Thakur", 52, 50, 43, 64, 96, 71, 24, 21, 3, 30, 24, 2, 9, 7, 1 }, { "Rahul", 14, 40, 11, 52, 60, 33, 8, 5, 1, 12, 9, 4, 0, 0, 0 }, { "Prince", 9, 30, 13, 31, 40, 20, 6, 4, 1, 5, 3, 1, 3, 2, 0 }, { "Ansh", 6, 20, 5, 18, 25, 12, 3, 2, 1, 4, 3, 1, 1, 1, 0 }, { "Ashu", 3, 15, 4, 12, 15, 7, 2, 1, 0, 2, 2, 1, 0, 0, 0 } };
                        liveNow = new JSONObject(); String[] lines = { "[0,1,3,6,9,14,19,25,32,38,44,49,52]", "[0,0,1,1,2,3,4,5,6,8,10,12,14]", "[0,1,2,3,4,5,6,7,8,8,9,9,9]", "[0,0,0,1,1,2,2,3,4,4,5,5,6]", "[0,0,0,0,1,1,1,1,2,2,2,3,3]" };
                        Object[][] lv = { { 1300, 3, 180000L, 1240, false, 240000L, 2, true }, { 350, 7, 360000L, 620, false, 720000L, 9, true }, { 225, 12, 1440000L, 40, true, 6300000L, 0, false }, { 150, 0, 420000L, 510, false, 1200000L, 1, true }, { 75, 2, 540000L, 300, false, 2280000L, 1, true } };
                        for (int i = 0; i < mm.length; i++) { Object[] x = mm[i]; String nm = (String) x[0];
                            ms.put(o("name", nm, "todayDone", x[1], "target", x[2], "yesterdayDone", x[3], "assigned", x[4], "given", x[5], "replied", x[6], "won", (int) x[6] / 2 - i, "apps", new JSONArray().put(o("key", "angel", "payment", x[7], "done", x[8], "notInt", x[9])).put(o("key", "choice", "payment", x[10], "done", x[11], "notInt", x[12])).put(o("key", "5paisa", "payment", x[13], "done", x[14], "notInt", x[15])), "byApp", o("angel", o("payment", x[7], "done", x[8], "notInt", x[9]), "choice", o("payment", x[10], "done", x[11], "notInt", x[12]), "other", o("payment", x[13], "done", x[14], "notInt", x[15]))));
                            JSONObject y = o("made", lv[i][0], "waiting", lv[i][1], "reply", lv[i][2], "wallet", lv[i][3], "low", lv[i][4], "last", now - (long) lv[i][5], "hour", lv[i][6], "online", lv[i][7], "line", new JSONArray(lines[i])); if (i == 0) y.put("doneAt", now - 3000000L); if (i == 1) y.put("hot", true).put("eta", now + 6000000L); if (i == 2) y.put("only", 16); liveNow.put(nm.toLowerCase(), y); }
                        st.put("members", ms);
                    }
                    if (String.valueOf(query).contains("range=all")) {
                        JSONObject all = new JSONObject();
                        String[] ks = { "today", "yesterday", "7d", "month" };
                        for (String k : ks) {
                            JSONObject o = new JSONObject(st.toString());
                            String to = Ui.day(System.currentTimeMillis() - (k.equals("yesterday") ? 86400000L : 0));
                            o.put("range", new JSONObject().put("label", k).put("from", k.equals("7d") ? Ui.day(System.currentTimeMillis() - 6 * 86400000L) : k.equals("month") ? to.substring(0, 8) + "01" : to).put("to", to));
                            if (k.equals("yesterday") && !big) o.getJSONArray("members").getJSONObject(0).getJSONArray("apps").getJSONObject(1).put("done", 93);
                            all.put(k, o);
                        }
                        return send(200, new JSONObject().put("all", all).put("live", live()).put("online", 1).put("goal", goal).put("photos", new JSONObject().put("rahul", "1").put("@admin", "2")).put("pace", new JSONObject().put("at", now).put("hour", big ? 62 : 6).put("expected", big ? 1120 : 790).put("today", new JSONObject().put("accounts", 17)).put("yesterday", new JSONObject().put("accounts", big ? 690 : 407))));
                    }
                    return send(200, st);
                }
                case "/api/photo": { if (query != null) return new MockResponse().setResponseCode(200).setHeader("Content-Type", "image/jpeg").setBody(new okio.Buffer().write(photo())); if (method.equals("POST")) photoCalls.add(new JSONObject(body)); return send(200, new JSONObject().put("photos", new JSONObject().put("rahul", "1").put("@admin", "2"))); }
                case "/api/live": {
                    if (!liveOn) return send(404, new JSONObject().put("error", "not found"));
                    boolean chat = query.contains("chatId=");
                    JSONObject j = (chat ? liveChat : liveList).poll(1500, java.util.concurrent.TimeUnit.MILLISECONDS);
                    if (j != null) return send(200, j);
                    return send(200, chat ? new JSONObject().put("same", true) : new JSONObject().put("live", url.queryParameter("since")).put("users", new JSONArray()).put("gone", new JSONArray()).put("meSig", "x"));
                }
                case "/api/chats": {
                    chatCalls.add(query);
                    JSONObject c = new JSONObject();
                    for (String id : query.replace("ids=", "").split(",|%2C")) c.put(id, new JSONObject().put("chatId", id).put("part", true).put("messages", new JSONArray().put(new JSONObject().put("id", 3).put("direction", "in").put("text", "Preloaded " + id).put("fileId", "").put("time", iso(now - 60000)).put("status", "received"))));
                    return send(200, new JSONObject().put("chats", c));
                }
                case "/api/admin/alerts": {
                    if (method.equals("POST")) { alertSet = new JSONObject(body).getJSONObject("set"); return send(200, new JSONObject().put("ok", true).put("set", alertSet)); }
                    if (creditAt > 0) return send(200, new JSONObject().put("set", alertSet).put("log", new JSONArray().put(new JSONObject().put("id", "credit:" + creditAt).put("t", creditAt).put("title", "OpenAI credit is over").put("text", "The bot cannot answer or check screenshots. Add credit at platform.openai.com, Billing.").put("loud", true).put("hold", true))));
                    return send(200, new JSONObject().put("set", alertSet).put("log", new JSONArray().put(new JSONObject().put("id", "goal:x").put("t", now).put("title", "Goal complete 🎯").put("text", "1002 accounts ho gaye, goal 1000 tha."))));
                }
                case "/api/duty": {
                    if (!"1".equals(ex.getHeader("X-Background"))) dutyCalls.add("NOT-BACKGROUND");
                    if (method.equals("POST")) { dutyCalls.add(body); return send(200, new JSONObject().put("ok", true)); }
                    return send(200, new JSONObject().put("late", 5).put("from", "00:00").put("to", "23:59").put("days", new JSONObject().put(Ui.day(System.currentTimeMillis()), dutyOn).put(Ui.day(System.currentTimeMillis() + 86400000L), false)));
                }
                case "/api/bank": { // v8.3
                    if (method.equals("POST") && new JSONObject(body).optString("only").equals("upi")) { String u = new JSONObject(body).getString("upi"); if (!u.contains("@")) return send(400, o("error", "The UPI ID is not right. Example: name@okaxis")); if (bank == null) bank = o("holder", "", "bank", "", "account", "", "ifsc", "", "at", 0L); bank.put("upi", u).put("upiAt", now); return send(200, o("ok", true, "bank", new JSONObject(bank.toString()))); }
                    if (method.equals("POST")) { JSONObject b = new JSONObject(body); if (b.getString("ifsc").length() != 11) return send(400, o("error", "The IFSC code is not right. Example: SBIN0001234")); bank = b.put("at", now); return send(200, o("ok", true, "bank", new JSONObject(b.toString()).put("account", "•••• " + b.getString("account").substring(b.getString("account").length() - 4)))); }
                    JSONObject one = bank == null ? null : new JSONObject(bank.toString());
                    if (url.queryParameter("name") != null) return send(200, new JSONObject().put("name", url.queryParameter("name")).put("bank", one));
                    return send(200, new JSONObject().put("bank", one).put("agents", new JSONArray().put(new JSONObject().put("name", "Rahul").put("bank", one)).put(o("name", "Neon"))));
                }
                case "/api/payouts/photo": return new MockResponse().setHeader("Content-Type", "image/jpeg").setBody(new okio.Buffer().write(shot()));
                case "/api/payouts": { // v8.4
                    if (method.equals("POST")) {
                        JSONObject b = new JSONObject(body); JSONArray n = new JSONArray();
                        if (b.has("remove")) { for (int i = 0; i < paid.length(); i++) if (!paid.getJSONObject(i).getString("id").equals(b.getString("remove"))) n.put(paid.get(i)); }
                        else { n.put(b.put("member", b.getString("name")).put("t", now).put("shot", !b.getString("imageBase64").isEmpty())); for (int i = 0; i < paid.length(); i++) n.put(paid.get(i)); }
                        paid = n; return send(200, o("ok", true));
                    }
                    int f = 0, a = 0; for (int i = 0; i < paid.length(); i++) { JSONObject p = paid.getJSONObject(i); if (p.getString("kind").equals("funds")) f += p.getInt("amount"); else a += p.getInt("amount"); }
                    JSONObject sum = o("funds", f, "advance", a, "salary", 0, "n", paid.length());
                    if (url.queryParameter("range") == null) return send(200, o("name", String.valueOf(url.queryParameter("name")), "month", sum, "pays", pays(), "list", paid).put("bank", bank == null ? JSONObject.NULL : bank));
                    asked.add("payouts " + url.query());
                    return send(200, o("pm", pm(), "sum", sum, "list", paid, "agents", new JSONArray().put(o("name", "Rahul", "funds", f, "advance", a, "n", paid.length(), "last", paid.length() > 0 ? now : 0L, "upi", "rahul@okaxis", "bank", true)).put(o("name", "Neon", "funds", 0, "advance", 0, "n", 0, "last", 0L, "upi", "", "bank", false))));
                }
                case "/api/admin/duty": {
                    if (method.equals("POST")) { JSONObject q = new JSONObject(body); adminDuty.add(q); if (q.has("switch")) switches.put(q.getString("switch"), o("on", q.getBoolean("on"), "until", q.getBoolean("on") || !q.getBoolean("today") ? 0L : now + 3600000L)); }
                    String dd = Ui.day(now);
                    return send(200, new JSONObject().put("day", dd).put("today", dd).put("from", "09:30").put("to", "15:30").put("switches", switches).put("late", 30).put("agents", new JSONArray()
                        .put(new JSONObject().put("name", "Rahul").put("duty", true).put("late", 5).put("own", true).put("online", true).put("phone", "v=6.2,n=1,e=1,b=1,f=1")).put(new JSONObject().put("name", "Abhay Thakur").put("duty", true).put("late", 30).put("leave", Ui.parse(Ui.day(now) + "T07:10:00Z")).put("note", "Lunch").put("phone", "v=6.2,n=1,e=1,b=0,f=1")).put(new JSONObject().put("name", "Prince").put("duty", false).put("phone", ""))));
                }
                case "/api/break": { JSONObject b = new JSONObject(body); v68.add(b); breakState = b.has("mins") ? "pending" : "cancelled"; if (meNow != null) meNow.put("duty", duty()); return send(200, duty()); }
                case "/api/pay-help": { if (method.equals("POST")) { v68.add(new JSONObject(body)); return send(200, o("ok", true)); } return send(200, o("rs", 20, "agents", new JSONArray().put(o("name", "Abhay Thakur", "sent", 3, "limit", 40)))); }
                case "/api/calls": { // v8.6
                    if (method.equals("POST")) { JSONObject b = new JSONObject(body); callPosts.add(b); for (int i = 0; i < leads.length(); i++) if (leads.getJSONObject(i).getString("id").equals(b.getString("id"))) leads.getJSONObject(i).put("status", b.getString("result")).put("last", now).put("calls", 1).put("note", b.optString("note")).put("next", b.optLong("next")).put("app", b.optString("app")); return send(200, o("ok", true)); }
                    asked.add("calls " + url.query()); JSONObject p = o("calls", 42, "talked", 25, "interested", 8, "done", 3);
                    if (url.queryParameter("report") != null) return send(200, o("pm", pm(), "p", p, "days", new JSONArray().put(o("day", Ui.day(now), "calls", 42)).put(o("day", Ui.day(now - 86400000L), "calls", 77)).put(o("day", Ui.day(now - 3 * 86400000L), "calls", 60)), "all", 2, "list", new JSONArray().put(o("t", now - 60000, "name", "Ramesh Kumar", "phone", "9876543210", "result", "done", "note", "")).put(o("t", now - 90000000L, "name", "", "phone", "9876543211", "result", "noanswer", "note", "ring gaya"))));
                    String tab = String.valueOf(url.queryParameter("tab")); JSONArray l = new JSONArray(), next = new JSONArray(); JSONObject n = o("call", 0, "follow", 0, "interested", 0, "done", 0, "closed", 0); int due = 0;
                    for (int i = 0; i < leads.length(); i++) { JSONObject x = leads.getJSONObject(i); String st = x.getString("status"), t = st.equals("new") || st.equals("noanswer") ? "call" : st.equals("later") ? "follow" : st.equals("notint") || st.equals("wrong") ? "closed" : st; n.put(t, n.getInt(t) + 1); if (t.equals(tab)) l.put(x); boolean d = st.equals("later") && x.getLong("next") <= now; if (d) { due++; next = new JSONArray().put(x); } }
                    for (int i = 0; i < leads.length(); i++) if (leads.getJSONObject(i).getString("status").equals("new")) next.put(leads.get(i));
                    return send(200, o("pm", pm(), "name", "Priya", "n", n, "due", due, "next", next, "alarms", new JSONArray().put(o("id", "l9", "name", "Sita Devi", "t", now + 3600000L)), "list", l, "found", l.length(), "today", p, "p", p, "place", 1, "of", 3, "set", o("script", "Namaste {name} ji, main {caller} bol raha hoon.\nAapka {app} account active karna hai.", "message", "Namaste {name} ji", "target", 100), "apps", new JSONArray().put(o("key", "choice", "name", "Choice")).put(o("key", "angel", "name", "Angel")).put(o("key", "5paisa", "name", "5paisa"))));
                }
                case "/api/admin/callers": {
                    JSONObject v = o("pm", pm(), "now", now, "free", 120, "sum", o("calls", 119, "talked", 70, "interested", 21, "done", 9), "set", o("script", "Namaste {name}", "message", "Hi", "target", 100), "apps", new JSONArray().put(o("key", "choice", "name", "Choice")).put(o("key", "angel", "name", "Angel")).put(o("key", "others", "name", "Others")), "batches", new JSONArray().put(o("id", "b1", "t", now - 7200000L, "all", 500, "left", 381, "done", 9, "app", "choice")),
                        "callers", noCallers ? new JSONArray() : new JSONArray().put(o("name", "Priya", "active", true, "online", true, "last", now, "due", 2, "n", o("call", 208, "follow", 12, "interested", 8, "done", 5, "closed", 14), "p", o("calls", 77, "talked", 45, "interested", 13, "done", 6))).put(o("name", "Karan", "active", true, "online", false, "last", now - 7200000L, "due", 0, "n", o("call", 173, "follow", 4, "interested", 8, "done", 4, "closed", 9), "p", o("calls", 42, "talked", 25, "interested", 8, "done", 3))));
                    if (!method.equals("POST")) { asked.add("callers " + url.query()); return send(200, v); } JSONObject b = new JSONObject(body); callPosts.add(b);
                    if (b.has("read")) return send(200, o("lines", 503, "numbers", 500, "fresh", 480, "old", 20, "twice", 2, "without", 1, "sample", new JSONArray().put(o("name", "Ramesh Kumar", "phone", "9876543210", "info", "Delhi")).put(o("name", "Sita Devi", "phone", "9876543211", "info", ""))));
                    return send(200, o("ok", true, "added", 480, "moved", 50, "removed", 381, "counts", o("Priya", 240, "Karan", 240), "view", v));
                }
                case "/api/earnings": if (hidden && !"0000".equals(ex.getHeader("X-Earn-Pin"))) { String q = ex.getHeader("X-Earn-Pin"); return q == null ? send(200, o("name", "Ansh", "locked", true, "duty", duty(), "upi", o("sent", 0, "limit", 0, "banks", 0))) : send(422, o("error", "Wrong password")); } if (url.queryParameter("range") != null) { asked.add("earnings " + url.query()); return send(200, o("name", url.queryParameter("name"), "advance", advance, "pm", pm(), "sent", new JSONArray().put(o("t", Ui.parse("2026-12-29T10:00:00Z"), "amount", advance)), "p", o("made", 3187, "cut", 25, "trades", 130, "parts", new JSONArray().put(o("rs", 25, "n", 121, "shared", false)).put(o("rs", 18, "n", 9, "shared", true))), "days", new JSONArray().put(o("day", "2026-12-29", "made", 2261, "cut", 0, "trades", 91)).put(o("day", "2026-12-28", "made", 926, "cut", 25, "trades", 39)), "moves", new JSONArray().put(o("t", now, "kind", "trade", "amount", 25, "app", "choice", "user", "Ravi", "note", "")).put(o("t", now - 600000, "kind", "trade", "amount", 7, "app", "angel", "user", "Neha", "note", "Payment by you, trade by Abhay Thakur")).put(o("t", now - 3600000, "kind", "fine", "amount", -25, "note", "Offline 18 min without permission")).put(o("t", now - 90000000L, "kind", "trade", "amount", 25, "app", "5paisa", "user", "Kiran", "note", "")))); }
                    return send(200, o("name", "Rahul", "pays", pays(), "duty", duty(), "upi", o("sent", 18, "limit", 40, "banks", 2), "today", o("made", 85, "cut", 25, "trades", 4), "month", o("made", 1450, "cut", 75, "trades", 61), "moves", new JSONArray()
                    .put(o("t", now - 60000, "kind", "trade", "amount", 25, "app", "choice", "user", "Ravi", "note", "")).put(o("t", now - 600000, "kind", "trade", "amount", 15, "app", "angel", "user", "Neha", "note", "Payment by Abhay Thakur, trade by you")).put(o("t", now - 3600000, "kind", "fine", "amount", -25, "note", "Offline 18 min without permission"))));
                case "/api/admin/earnings": if (method.equals("POST")) { asked.add("end " + body); return send(200, o("ok", true, "pm", pm())); } asked.add("team " + url.query()); return send(200, o("pm", pm(), "agents", new JSONArray().put(o("name", "Rahul", "p", o("made", 2357, "cut", 0, "trades", 95, "parts", new JSONArray().put(o("rs", 25, "n", 94, "shared", false)).put(o("rs", 7, "n", 1, "shared", true))), "today", o("made", 85, "cut", 25, "trades", 4), "pay", pays().getJSONObject(0), "month", o("made", 1450, "cut", 75, "trades", 61))).put(o("name", "Abhay Thakur", "today", o("made", 0, "cut", 0, "trades", 0), "month", o("made", 300, "cut", 0, "trades", 12)))));
                case "/api/admin/moves": { asked.add("moves " + url.query()); return send(200, o("total", 3, "agents", new JSONArray().put(o("name", "Rahul", "slow", 2, "gone", 2, "got", 0)).put(o("name", "Neon", "slow", 0, "gone", 1, "got", 1)).put(o("name", "Ansh", "slow", 0, "gone", 0, "got", 2)), "moves", new JSONArray().put(o("t", now - 60000, "id", "1", "name", "Pooja", "from", "Neon", "to", "Ansh", "why", "break")).put(o("t", now - 360000, "id", "2", "name", "Ravi", "from", "Rahul", "to", "Ansh", "why", "slow")).put(o("t", now - 86400000L, "id", "3", "name", "Sita", "from", "Rahul", "to", "Neon", "why", "slow")))); }
                case "/api/admin/breaks": {
                    if (method.equals("POST")) v68.add(new JSONObject(body));
                    boolean done = method.equals("POST");
                    return send(200, o("now", now, "leave", new JSONArray().put(o("id", "b7", "name", "Abhay Thakur", "until", Ui.parse(Ui.day(now) + "T07:10:00Z"), "note", "Lunch")), "off", new JSONArray().put(o("name", "Ansh", "since", now - 1980000)), "rules", o("trade", 25, "payer", 10, "fine2", 100, "fine3", 150, "fineMax", 500), "breaks", new JSONArray().put(o("id", "b1", "name", "Rahul", "mins", 30, "asked", now - 60000, "status", done ? "accepted" : "pending", "until", now + 1800000)).put(o("id", "b0", "name", "Prince", "mins", 15, "asked", now - 7200000, "status", "rejected", "until", 0)), "aways", new JSONArray()
                        .put(o("id", "a2", "name", "Abhay Thakur", "from", now - 1980000, "to", now - 900000, "no", 2, "amount", 25, "status", done ? "forgiven" : "open")).put(o("id", "a1", "name", "Abhay Thakur", "from", now - 9000000, "to", now - 8400000, "no", 1, "amount", 0, "status", "warning"))));
                }
                case "/api/wallet": if (url.queryParameter("range") != null) { asked.add("wallet " + url.query()); return send(200, o("name", url.queryParameter("name"), "balance", -50, "p", o("given", 2000, "spent", 1820, "n", 108), "days", new JSONArray().put(o("day", "2026-12-29", "given", 2000, "spent", 1820, "n", 108)), "apps", new JSONArray().put(o("app", "choice", "n", 74, "rs", 1480)).put(o("app", "angel", "n", 34, "rs", 340)), "adds", new JSONArray().put(o("t", 1798693190196L, "kind", "add", "amount", 400, "note", "")).put(o("t", 1798605000000L, "kind", "add", "amount", 350, "note", "Edited, was ₹200")), "moves", new JSONArray().put(o("t", now - 60000, "kind", "pay", "amount", -20, "app", "choice", "user", "Ravi")))); }
                    return send(200, new JSONObject().put("name", "Rahul").put("active", true).put("balance", 480).put("givenToday", 500).put("spentToday", 20).put("moves", new JSONArray()
                    .put(new JSONObject().put("t", now - 60000).put("kind", "pay").put("amount", -20).put("app", "choice").put("user", "Ravi")).put(new JSONObject().put("t", now - 3600000).put("kind", "add").put("amount", 500))));
                case "/api/admin/wallet": {
                    if (method.equals("POST")) walletCalls.add(new JSONObject(body));
                    return send(200, new JSONObject().put("apps", new JSONArray().put(new JSONObject().put("key", "choice").put("name", "Choice").put("rs", 20)).put(new JSONObject().put("key", "angel").put("name", "Angel").put("rs", 10)).put(new JSONObject().put("key", "5paisa").put("name", "5paisa").put("rs", 0)).put(new JSONObject().put("key", "stocko").put("name", "Stocko").put("rs", 0)))
                        .put("limit", 500).put("agents", new JSONArray().put(new JSONObject().put("name", "Rahul").put("p", o("given", 2000, "spent", 1820, "n", 108)).put("active", true).put("balance", 480).put("givenToday", 500).put("spentToday", 20).put("spent", 20)).put(new JSONObject().put("name", "Abhay Thakur").put("p", o("given", 0, "spent", 60, "n", 3)).put("active", true).put("balance", -50).put("givenToday", 0).put("spentToday", 90).put("spent", 490)).put(new JSONObject().put("name", "Prince").put("active", false))));
                }
                case "/api/admin/agents": {
                    long m = 60000;
                    return send(200, new JSONObject().put("now", now).put("photos", new JSONObject().put("rahul", "1").put("@admin", "2")).put("agents", new JSONArray()
                        .put(new JSONObject().put("name", "Rahul").put("online", true).put("last", now).put("minutes", 134).put("times", new JSONArray().put(new JSONArray().put(now - 300 * m).put(now - 200 * m)).put(new JSONArray().put(now - 34 * m).put(now))))
                        .put(new JSONObject().put("name", "Abhay Thakur").put("online", false).put("last", now - 12 * m).put("minutes", 48).put("times", new JSONArray().put(new JSONArray().put(now - 60 * m).put(now - 12 * m))))
                        .put(new JSONObject().put("name", "Saniya").put("online", false).put("last", 0).put("login", now - 2 * 1440 * m).put("minutes", 0).put("times", new JSONArray()))
                        .put(new JSONObject().put("name", "Ansh").put("online", false).put("last", 0).put("login", 0).put("minutes", 0).put("off", true).put("times", new JSONArray()))));
                }
                case "/api/admin/compare": {
                    compareCalls.add(query);
                    JSONArray d = new JSONArray(); int[][] n = { {488, 1932, 227, 488}, {407, 1610, 190, 832}, {351, 1420, 151, 690} };
                    for (int i = 0; i < 3; i++) d.put(new JSONObject().put("day", Ui.day(now - i * 86400000L)).put("accounts", n[i][0]).put("leads", n[i][1]).put("people", n[i][2]).put("full", n[i][3]).put("byApp", new JSONObject().put("Angel One", n[i][0] / 2).put("Choice FinX", n[i][0] / 3)));
                    return send(200, new JSONObject().put("at", (17 * 60 + 5) * 60000L).put("days", d));
                }
                case "/api/admin/praise": praiseCalls.add(new JSONObject(body)); return send(200, o("ok", true));
                case "/api/admin/transfers": return send(200, new JSONObject().put("transfers", new JSONArray().put(new JSONObject().put("at", iso(now - 600000)).put("from", "Rahul").put("to", "Ashu").put("chats", 12).put("names", "Ravi, Anu, Sofiya").put("by", "Ashu")).put(new JSONObject().put("at", iso(now - 86400000L)).put("from", "").put("to", "Rahul").put("chats", 30).put("names", "Mohit").put("by", "Ashu"))));
                case "/api/admin/bonus": {
                    JSONObject b = new JSONObject(body); bonusCalls.add(b);
                    if (b.optString("step").equals("dry")) return send(200, new JSONObject().put("parsed", 3).put("willSend", 2)
                        .put("list", new JSONArray().put(new JSONObject().put("name", "Ravi").put("last4", "1111")).put(new JSONObject().put("name", "Anu").put("last4", "2222")))
                        .put("skipped", new JSONArray().put(new JSONObject().put("name", "Old").put("last4", "3333").put("why", "pehle se campaign mein")))
                        .put("notFound", new JSONArray()));
                    if (b.optString("step").equals("test")) return send(200, new JSONObject().put("ok", true).put("sent", 1));
                    return send(200, new JSONObject().put("started", true).put("numbers", 3));
                }
                case "/api/admin/list": {
                    listCalls.add(query == null ? "" : query);
                    return send(200, new JSONObject().put("count", 2).put("range", new JSONObject().put("label", "Today"))
                        .put("rows", new JSONArray()
                            .put(new JSONObject().put("id", "111").put("name", "Ravi").put("phone", "9000011111").put("info", "Choice FinX · Task 1").put("t", now).put("status", ""))
                            .put(new JSONObject().put("id", "222").put("name", "Anu").put("phone", "9000022222").put("info", "Angel One · Task 1").put("t", now).put("status", "done"))));
                }
                case "/api/app-update": {
                    if (query == null) return send(200, update == null ? new JSONObject().put("code", 0) : update);
                    return new MockResponse().setResponseCode(200).setBody(new okio.Buffer().write(updateFile));
                }
                case "/api/admin/goal": { goal = new JSONObject(body).optInt("goal"); return send(200, new JSONObject().put("ok", true).put("goal", goal)); }
                case "/api/admin/report-link": { if (query != null && query.contains("count=1")) { countCalls.add(query); return send(200, new JSONObject().put("n", 270).put("angel", 56).put("choice", 214)); } reportCalls.add(query == null ? "" : query); return send(200, new JSONObject().put("url", "https://dash.example/report?t=x")); }
                case "/api/admin/revenue": {
                    if (method.equals("POST")) {
                        JSONObject b = new JSONObject(body); revenueCalls.add(b);
                        if (b.optString("action").equals("rates")) return send(200, new JSONObject().put("ok", true));
                        if (!b.optString("pin").equals(revPin)) return send(422, new JSONObject().put("error", "Wrong password. 4 tries left"));
                        return send(200, new JSONObject().put("ok", true).put("token", "REVTOKEN"));
                    }
                    if (!"REVTOKEN".equals(ex.getHeader("X-Revenue-Token"))) return send(423, new JSONObject().put("error", "Enter the revenue password"));
                    JSONArray days = new JSONArray(); int[] v = { 9000, 12448, 32773, 52315, 43408, 74020, 3563 };
                    for (int i = 0; i < 7; i++) days.put(new JSONObject().put("d", "2026-12-" + (19 + i)).put("rs", v[i]).put("opened", 1));
                    JSONArray rates = new JSONArray().put(new JSONObject().put("app", "Angel One").put("report", 25).put("trade", 50).put("tradeRs", 400).put("nonTradeRs", 300)).put(new JSONObject().put("app", "Choice FinX").put("report", 65).put("trade", 50).put("tradeRs", 300).put("nonTradeRs", 0));
                    JSONArray apps = new JSONArray().put(new JSONObject().put("app", "Upstox").put("opened", 175).put("reported", 87.5).put("traded", 0).put("rs", 26250)).put(new JSONObject().put("app", "Angel One").put("opened", 293).put("reported", 73.25).put("traded", 36.6).put("rs", 25637.5)).put(new JSONObject().put("app", "Choice FinX").put("opened", 227).put("reported", 147.55).put("traded", 73.8).put("rs", 22132.5));
                    return send(200, new JSONObject().put("range", new JSONObject().put("from", "2026-12-24").put("to", "2026-12-24")).put("tradeRs", 43000).put("till", 91000).put("total", 74020).put("opened", 695).put("apps", apps).put("days", days).put("rates", rates));
                }
                case "/api/admin/assign": assignCalls.add(new JSONObject(body)); return send(200, new JSONObject().put("changed", 30).put("failed", 0).put("counts", new JSONObject().put("Rahul", 15).put("Ashu", 15)));
                case "/api/manual-reply": sentTexts.add(new JSONObject(body)); return send(200, new JSONObject().put("sent", true));
                case "/api/send-photo": sentPhotos.add(new JSONObject(body)); return send(200, new JSONObject().put("sent", true));
                case "/api/admin/password": { JSONObject b = new JSONObject(body); if (!b.getString("old").equals(ADMIN_PASSWORD)) return send(422, o("error", "The old password is wrong")); accountCalls.add(b); adminAt = now; return send(200, o("ok", true, "token", TOKEN)); }
                case "/api/admin/accounts": {
                    if (method.equals("POST")) { JSONObject b = new JSONObject(body); accountCalls.add(b); if (b.optString("action").equals("delete")) { if (!b.optString("code").equals("0000")) return send(422, o("error", "Wrong password")); JSONArray left = new JSONArray(); for (int i = 0; i < accounts.length(); i++) if (!accounts.getJSONObject(i).getString("id").equals(b.getString("id"))) left.put(accounts.get(i)); while (accounts.length() > 0) accounts.remove(0); for (int i = 0; i < left.length(); i++) accounts.put(left.get(i)); return send(200, o("ok", true, "moved", 52, "to", b.optString("to"), "accounts", accounts)); } if (b.optString("name").equals("Taken")) return send(400, new JSONObject().put("error", "A member with this name already has an ID")); if (b.optString("action").equals("create")) accounts.put(new JSONObject().put("id", b.getString("id").isEmpty() ? b.getString("name").toLowerCase() : b.getString("id")).put("name", b.getString("name")).put("active", true)); }
                    return send(200, new JSONObject().put("ok", true).put("login", method.equals("POST") ? new JSONObject().put("id", "newid").put("name", "New").put("password", "abcd2345").put("link", "https://x") : null).put("accounts", accounts).put("admin", o("name", "Ashish", "at", adminAt)));
                }
                case "/api/admin/trade-messages": {
                    if (ex.getMethod().equals("POST")) { JSONObject b = new JSONObject(body); messageSaves.add(b); CUSTOM_DEFAULTS.put(b.getString("app"), b.getString("message")); }
                    JSONArray ts = new JSONArray();
                    for (String k : new String[]{"choice", "angel", "hdfc", "others"}) ts.put(new JSONObject().put("key", k).put("name", Ui.appName(k)).put("message", CUSTOM_DEFAULTS.getOrDefault(k, CHOICE_MSG)));
                    return send(200, new JSONObject().put("ok", true).put("templates", ts));
                }
                case "/api/trade-templates":
                    if (wallet) return send(200, new JSONObject().put("wallet", new JSONObject().put("active", true).put("balance", 480)).put("templates", new JSONArray().put(new JSONObject().put("key", "choice").put("name", "Choice").put("message", CHOICE_MSG).put("rs", 20)).put(new JSONObject().put("key", "5paisa").put("name", "5paisa").put("message", CHOICE_MSG).put("rs", 0))));
                    return send(200, new JSONObject().put("templates", new JSONArray().put(new JSONObject().put("key", "choice").put("name", "Choice").put("message", CHOICE_MSG))));
                case "/api/trade-payment": {
                    JSONObject b = new JSONObject(body);
                    paymentCalls.add(b);
                    if (payStatus != 200) return send(payStatus, new JSONObject().put("error", "Not enough money in your wallet. Balance ₹10, Choice needs ₹20. The admin has been informed"));
                    tradeStatus.put(b.getString("chatId"), "payment_sent");
                    tradeBy.put(b.getString("chatId"), b.optString("by"));
                    tradeCampaign.put(b.getString("chatId"), b.optString("template"));
                    JSONObject tm = trades.computeIfAbsent(b.getString("chatId"), k -> new JSONObject()); tm.put(b.optString("template"), "payment_sent");
                    return send(200, new JSONObject().put("trades", tm).put("ok", true).put("status", "payment_sent").put("at", iso(now)).put("by", b.optString("by")).put("campaign", b.optString("template")).put("textSent", true));
                }
                case "/api/trade-ask": { askedAdmin.add(new JSONObject(body)); return send(200, new JSONObject().put("ok", true).put("sent", askedAdmin.size() == 1)); }
                case "/api/trade-status": {
                    JSONObject b = new JSONObject(body);
                    statusCalls.add(b);
                    if (block != null && b.optString("app").equals(block.optString("app"))) return send(409, new JSONObject().put("error", block.optString("title")).put("block", block));
                    String id = b.getString("chatId"), st = b.getString("status"), app = b.optString("app");
                    JSONObject res = new JSONObject().put("ok", true);
                    if (!app.isEmpty() && st.equals("done")) {
                        // Same rule as the server: Done in one app keeps the user open while another app is pending / paid.
                        JSONObject tm = trades.computeIfAbsent(id, k -> new JSONObject()); tm.put(app, "done");
                        String fin = "done";
                        for (java.util.Iterator<String> it = tm.keys(); it.hasNext();) { String v = tm.getString(it.next()); if (!v.equals("done")) fin = v.equals("payment_sent") || fin.equals("payment_sent") ? "payment_sent" : ""; }
                        st = fin; res.put("trades", tm).put("campaign", app);
                    }
                    tradeStatus.put(id, st);
                    tradeBy.put(id, b.optString("by"));
                    return send(200, res.put("status", st).put("at", iso(now)).put("by", b.optString("by")));
                }
                case "/api/telegram-file": {
                    // 2x2 PNG
                    byte[] png = java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAYAAABytg0kAAAAFklEQVR4nGNk+M/AwMDAxMDAwMDAAAAQAgEB8xvJ5gAAAABJRU5ErkJggg==");
                    return new MockResponse().setResponseCode(200).addHeader("Content-Type", "image/png").setBody(new Buffer().write(png));
                }
                default: return send(404, new JSONObject().put("error", "not found"));
            }
        } catch (Exception e) {
            return new MockResponse().setResponseCode(500).setBody("{\"error\":\"" + e + "\"}");
        }
    }

    private static byte[] readAll(InputStream in) throws Exception { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); return o.toByteArray(); }
    private static MockResponse send(int code, JSONObject json) {
        return new MockResponse().setResponseCode(code).addHeader("Content-Type", "application/json").setBody(json.toString());
    }
}

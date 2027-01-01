package com.aisha.team;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Talks to the Aisha dashboard server (same login and data as the web dashboard). */
public final class Api {
    public static String BASE = BuildConfig.BASE_URL; // tests point this at a local server
    private static final String COOKIE_NAME = "aarohi_admin_session";
    public static final ExecutorService IO = Executors.newFixedThreadPool(4);
    // 27 Nov 2026: photos and sends get their own threads, so slow photo downloads can never hold up
    // opening a chat or sending a reply (before, everything shared these 4 threads and queued up).
    public static final ExecutorService IMG = Executors.newFixedThreadPool(4);
    public static final ExecutorService SEND = Executors.newFixedThreadPool(3);
    // v6.0 (25 Dec 2026): opening a chat never waits for list or number requests; files are written on one thread of their own.
    public static final ExecutorService OPEN = Executors.newFixedThreadPool(4);
    public static final ExecutorService DISK = Executors.newSingleThreadExecutor();
    private static final java.util.Map<String, List<Done<Bitmap>>> loadingImages = new java.util.HashMap<>();
    private static final java.util.Map<String, Long> failedImages = new java.util.concurrent.ConcurrentHashMap<>();
    static void resetImageState() { failedImages.clear(); synchronized (loadingImages) { loadingImages.clear(); } }
    public static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> IMAGES = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    /** v4.0: given by the server after the Revenue password; only in memory, cleared when that screen closes. */
    static volatile String revenueToken = "";
    public static class Unauthorized extends Exception { }
    public static class Locked extends Exception { Locked(String m) { super(m); } }
    /** v8.9: Done was stopped; what is wrong and the steps to put it right. */
    public static class Blocked extends Exception { final JSONObject b; Blocked(String m, JSONObject b) { super(m); this.b = b; } }
    public interface Done<T> { void ok(T value); void fail(Exception e); }

    private static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("aisha_team", Context.MODE_PRIVATE); }
    /** Ashish Team v1.6: logins now carry the member's name and role, so older logins must log in once again. */
    public static final int AUTH_V = 2;
    public static boolean hasSession(Context c) {
        if (prefs(c).getString("cookie", "").isEmpty()) return false;
        return !BuildConfig.TEAM_ADMIN || prefs(c).getInt("auth_v", 0) >= AUTH_V;
    }
    public static void clearSession(Context c) {
        prefs(c).edit().remove("cookie").remove("role").apply();
        Unlock.forget(c); earnPin = ""; if (BuildConfig.IS_AAROHI) { News.stop(c); Recall.plan(c, null); ShareActivity.ready(c, false); }
        // Logged out: nothing of the chats stays on the phone.
        chatCache.clear(); ListActivity.lastUsers = null;
        final java.io.File files = c.getApplicationContext().getFilesDir();
        DISK.execute(() -> { wipe(new java.io.File(files, "chats")); wipe(new java.io.File(files, "img")); new java.io.File(files, "list.json").delete(); new java.io.File(files, "pay_shot.jpg").delete(); });
    }
    private static void wipe(java.io.File d) { java.io.File[] l = d.listFiles(); if (l != null) for (java.io.File f : l) f.delete(); }
    /** v8.8: a new admin login after the password was changed; everything else on the phone stays. */
    static void newSession(Context c, String token) { if (!token.isEmpty()) prefs(c).edit().putString("cookie", token).apply(); }
    /** "master" (admin), "member" (agent), "caller" (telecaller, v8.6) or "web". */
    public static String role(Context c) { return prefs(c).getString("role", "member"); }
    public static boolean isMaster(Context c) { return BuildConfig.TEAM_ADMIN && role(c).equals("master"); }
    public static boolean isMember(Context c) { return BuildConfig.TEAM_ADMIN && !isMaster(c) && !isCaller(c); }
    public static boolean isCaller(Context c) { return BuildConfig.IS_AAROHI && role(c).equals("caller"); }
    /** The 4 digits that show the earnings on the one ID that hides them. Only in memory, gone when the profile closes or the app is put away. */
    static volatile String earnPin = "";
    public static String memberName(Context c) { return prefs(c).getString("member", ""); }
    public static void setMemberName(Context c, String n) { prefs(c).edit().putString("member", n).apply(); }
    /** Set after a trade status change so the list skips the server's short cache. */
    public static volatile boolean needFresh = false;
    /** Replies sent from this phone (chatId → [time, text]) so the list moves that chat to the top at once. */
    public static final java.util.Map<String, Object[]> lastSent = new java.util.concurrent.ConcurrentHashMap<>();
    // Speed (27 Nov 2026): last answers kept so the list and a chat show at once, then refresh in the background.
    public static final java.util.Map<String, JSONObject> chatCache = new java.util.concurrent.ConcurrentHashMap<>();
    // v6.0: the list and the opened chats are files, written away from the screen thread (before: one big preference, felt as a jerk).
    public static String cachedList(Context c) { return readFile(new java.io.File(c.getFilesDir(), "list.json")); }
    public static void saveList(Context c, String json) { final java.io.File f = new java.io.File(c.getApplicationContext().getFilesDir(), "list.json"); DISK.execute(() -> writeFile(f, json.getBytes(StandardCharsets.UTF_8))); }

    private static String readFile(java.io.File f) { try { return f.exists() ? new String(readAll(new java.io.FileInputStream(f)), StandardCharsets.UTF_8) : ""; } catch (Exception e) { return ""; } }
    private static void writeFile(java.io.File f, byte[] b) {
        try {
            f.getParentFile().mkdirs();
            java.io.File t = new java.io.File(f.getPath() + ".tmp");
            try (java.io.FileOutputStream o = new java.io.FileOutputStream(t)) { o.write(b); }
            t.renameTo(f);
        } catch (Exception ignored) { }
    }
    private static java.io.File chatFile(Context c, String id) { return new java.io.File(new java.io.File(c.getApplicationContext().getFilesDir(), "chats"), id.replaceAll("[^0-9-]", "") + ".json"); }
    /** The chat as this phone last saw it (memory, else file), or null. */
    public static JSONObject cachedChat(Context c, String id) {
        JSONObject j = chatCache.get(id);
        if (j != null || !BuildConfig.IS_AAROHI) return j;
        String s = readFile(chatFile(c, id));
        if (s.isEmpty()) return null;
        try { j = new JSONObject(s); chatCache.put(id, j); return j; } catch (Exception e) { return null; }
    }
    private static String mark(JSONObject j) { org.json.JSONArray a = j == null ? null : j.optJSONArray("messages"); return a == null ? "" : a.length() + "|" + (a.length() == 0 ? "" : a.optJSONObject(a.length() - 1).optString("id")); }
    public static void keepChat(Context c, String id, JSONObject j) {
        String before = mark(chatCache.get(id));
        if (chatCache.size() > 600) chatCache.clear();
        chatCache.put(id, j);
        if (!BuildConfig.IS_AAROHI || before.equals(mark(j))) return;
        final java.io.File f = chatFile(c, id);
        DISK.execute(() -> writeFile(f, j.toString().getBytes(StandardCharsets.UTF_8)));
    }
    public static void dropChat(Context c, String id) { chatCache.remove(id); final java.io.File f = chatFile(c, id); DISK.execute(f::delete); }

    /** Last messages of many chats in one small answer, so a tap finds its messages already on the phone. */
    public static void preload(Context c, List<String> ids) {
        OPEN.execute(() -> {
            try {
                JSONObject got = call(c, "/api/chats?ids=" + android.text.TextUtils.join(",", ids), "GET", null).optJSONObject("chats");
                if (got == null) return;
                for (java.util.Iterator<String> it = got.keys(); it.hasNext(); ) { String id = it.next(); keepChat(c, id, merge(cachedChat(c, id), got.getJSONObject(id))); }
            } catch (Exception ignored) { }
        });
    }
    /** Newer messages are added to the history already here; if some are missing in between, only the new part is kept. */
    static JSONObject merge(JSONObject old, JSONObject part) throws Exception {
        org.json.JSONArray a = old == null ? null : old.optJSONArray("messages"), b = part.optJSONArray("messages");
        if (a == null || a.length() == 0 || b == null || b.length() == 0) return b == null || b.length() == 0 && old != null ? old : part;
        long last = a.optJSONObject(a.length() - 1).optLong("id");
        if (b.optJSONObject(0).optLong("id") > last) return part;
        if (b.optJSONObject(b.length() - 1).optLong("id") <= last) return old;
        org.json.JSONArray m = new org.json.JSONArray();
        for (int i = 0; i < a.length(); i++) m.put(a.get(i));
        for (int i = 0; i < b.length(); i++) if (b.optJSONObject(i).optLong("id") > last) m.put(b.get(i));
        return new JSONObject().put("chatId", part.optString("chatId")).put("messages", m).put("part", old.optBoolean("part"));
    }

    private static HttpURLConnection open(Context c, String path, String method) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(BASE + path).openConnection();
        h.setRequestMethod(method);
        h.setConnectTimeout(9000);
        h.setReadTimeout(60000);
        h.setRequestProperty("Accept", "application/json");
        if (!revenueToken.isEmpty() && path.contains("revenue")) h.setRequestProperty("X-Revenue-Token", revenueToken);
        if (!earnPin.isEmpty() && path.startsWith("/api/earnings")) h.setRequestProperty("X-Earn-Pin", earnPin);
        String cookie = prefs(c).getString("cookie", "");
        if (!cookie.isEmpty()) h.setRequestProperty("Cookie", COOKIE_NAME + "=" + cookie);
        return h;
    }

    private static byte[] readAll(InputStream in) throws Exception {
        if (in == null) return new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toByteArray();
    }

    /** v6.3: the app is in English; two texts of the server stay as they are for older apps and are changed here. */
    static String english(String m) {
        if (!BuildConfig.IS_AAROHI) return m;
        if (m.startsWith("Trade Done")) return "Trade done. This chat is closed";
        if (m.startsWith("Ye user kisi aur")) return "This user is given to another agent";
        java.util.regex.Matcher w = java.util.regex.Pattern.compile("^Wallet mein sirf (\\S+) hai, (.+) ke liye (\\S+) chahiye.*$").matcher(m);
        if (w.matches()) return "Not enough money in your wallet. Balance " + w.group(1) + ", " + w.group(2) + " needs " + w.group(3) + ". The admin has been informed";
        return m;
    }

    /** The last time the server answered, whatever it said. */
    static volatile long answered;

    /** v7.1: the phone does not reach the server. Nothing was sent yet. */
    static final String NO_NET = "No connection to the server. Check your Wi-Fi or mobile data";
    static boolean unreachable(Exception e) {
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException || e instanceof java.net.NoRouteToHostException) return true;
        String m = String.valueOf(e.getMessage()).toLowerCase(java.util.Locale.US);
        return e instanceof java.net.SocketTimeoutException && (m.contains("connect") && !m.contains("read"));
    }
    private static JSONObject call(Context c, String path, String method, JSONObject body) throws Exception {
        for (int i = 0; ; i++) {
            try { return once(c, path, method, body); }
            catch (java.io.IOException e) { if (!unreachable(e)) throw e; if (i >= 1) throw new Exception(NO_NET); Thread.sleep(800); }
        }
    }
    private static JSONObject once(Context c, String path, String method, JSONObject body) throws Exception {
        HttpURLConnection h = open(c, path, method);
        if (body != null) {
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json");
            byte[] b = body.toString().getBytes(StandardCharsets.UTF_8);
            h.setFixedLengthStreamingMode(b.length);
            try (OutputStream o = h.getOutputStream()) { o.write(b); }
        }
        int code = h.getResponseCode(); answered = System.currentTimeMillis();
        if (code == 401) { clearSession(c); throw new Unauthorized(); }
        byte[] raw = readAll(code >= 400 ? h.getErrorStream() : h.getInputStream());
        String text = new String(raw, StandardCharsets.UTF_8);
        JSONObject json;
        try { json = new JSONObject(text); } catch (Exception e) { json = new JSONObject(); }
        // v2.7 (24 Dec 2026): an expired admin login used to come back as 403 "Admin only" — treat it as logged out, go to login.
        if (code == 403 && "Admin only".equals(json.optString("error"))) { clearSession(c); throw new Unauthorized(); }
        if (code == 423) throw new Locked(json.optString("error", "Locked"));
        if (code == 409 && json.optJSONObject("block") != null) throw new Blocked(json.optString("error"), json.optJSONObject("block"));
        if (code >= 400) {
            String msg = english(json.optString("error", "Server error " + code));
            String detail = json.optString("detail", "");
            throw new Exception(detail.isEmpty() ? msg : msg + ": " + detail);
        }
        return json;
    }

    /** v6.2: a check in the background (alarm, alerts). It never counts as being in the app and never logs anybody out. An agent's phone
     *  uses the login of its alarm, so the alarm also works while he is logged out. */
    static JSONObject quietCall(Context c, String path, JSONObject body, int ms) throws Exception { return quietCall(c, path, body, ms, null); }
    /** `line[0]`: the open connection, so it can be cut when the phone changes its network. */
    static JSONObject quietCall(Context c, String path, JSONObject body, int ms, HttpURLConnection[] line) throws Exception {
        SharedPreferences p = prefs(c);
        String own = p.getString("duty_cookie", ""), cookie = path.startsWith("/api/duty") && !own.isEmpty() ? own : p.getString("cookie", "");
        if (cookie.isEmpty()) throw new Unauthorized();
        HttpURLConnection h = (HttpURLConnection) new URL(BASE + path).openConnection();
        h.setConnectTimeout(Math.min(ms, 15000)); h.setReadTimeout(ms); if (line != null) line[0] = h;
        h.setRequestProperty("Accept", "application/json"); h.setRequestProperty("X-Background", "1"); h.setRequestProperty("Cookie", COOKIE_NAME + "=" + cookie);
        if (body != null) {
            h.setRequestMethod("POST"); h.setDoOutput(true); h.setRequestProperty("Content-Type", "application/json");
            try (OutputStream o = h.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
        }
        int code = h.getResponseCode(); answered = System.currentTimeMillis();
        String t = new String(readAll(code >= 400 ? h.getErrorStream() : h.getInputStream()), StandardCharsets.UTF_8);
        if (code == 401) throw new Unauthorized();
        if (code >= 400) throw new Exception("Server " + code);
        return new JSONObject(t);
    }

    interface Part { void now(long got); }
    /** v6.5: a new app version, written straight to a file. Returns its SHA-256. */
    static String file(Context c, String path, java.io.File to, Part part) throws Exception {
        HttpURLConnection h = open(c, path, "GET");
        int code = h.getResponseCode();
        if (code == 401) throw new Unauthorized();
        if (code != 200) { String t = new String(readAll(h.getErrorStream()), StandardCharsets.UTF_8); String m = "Server error " + code; try { m = new JSONObject(t).optString("error", m); } catch (Exception ignored) { } throw new Exception(m); }
        java.security.MessageDigest d = java.security.MessageDigest.getInstance("SHA-256"); byte[] b = new byte[32768]; long got = 0; int n;
        try (InputStream in = h.getInputStream(); java.io.FileOutputStream o = new java.io.FileOutputStream(to)) { while ((n = in.read(b)) > 0) { o.write(b, 0, n); d.update(b, 0, n); got += n; part.now(got); } }
        StringBuilder s = new StringBuilder(); for (byte x : d.digest()) s.append(String.format(java.util.Locale.ROOT, "%02x", x));
        return s.toString();
    }

    public static void login(Context c, String password, Done<Boolean> done) { login(c, password, memberName(c), "", done); }

    public static void login(Context c, String password, String name, String side, Done<Boolean> done) {
        IO.execute(() -> {
            try {
                clearSession(c);
                HttpURLConnection h = open(c, "/api/auth", "POST");
                h.setDoOutput(true);
                h.setRequestProperty("Content-Type", "application/json");
                byte[] b = new JSONObject().put("password", password).put("name", name).put("app", true).put("side", side).toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream o = h.getOutputStream()) { o.write(b); }
                int code = h.getResponseCode();
                if (code != 200) {
                    String t = new String(readAll(h.getErrorStream()), StandardCharsets.UTF_8);
                    String msg; try { msg = new JSONObject(t).optString("error", "Login failed"); } catch (Exception e) { msg = "Login failed (" + code + ")"; }
                    throw new Exception(msg);
                }
                String token = "";
                Map<String, List<String>> headers = h.getHeaderFields();
                for (Map.Entry<String, List<String>> e : headers.entrySet()) {
                    if (e.getKey() == null || !e.getKey().equalsIgnoreCase("Set-Cookie")) continue;
                    for (String v : e.getValue()) if (v.startsWith(COOKIE_NAME + "=")) token = v.substring(COOKIE_NAME.length() + 1).split(";")[0];
                }
                if (token.isEmpty()) throw new Exception(Ui.t("Login failed (no session)", "Login cookie nahi mila"));
                String role = "member", shown = "";
                try { JSONObject r = new JSONObject(new String(readAll(h.getInputStream()), StandardCharsets.UTF_8)); role = r.optString("role", "member"); shown = r.optString("name", ""); } catch (Exception ignored) { }
                android.content.SharedPreferences.Editor ed = prefs(c).edit().putString("cookie", token).putString("role", role).putInt("auth_v", AUTH_V).remove("tq_cache");
                // Ashish Team (2 Dec 2026): members log in with their ID — the server answers with the name to show.
                if (BuildConfig.V24 && (role.equals("member") || role.equals("caller")) && !shown.isEmpty()) ed.putString("member", shown);
                ed.apply();
                Duty.login(c);
                MAIN.post(() -> done.ok(true));
            } catch (Exception e) { MAIN.post(() -> done.fail(e)); }
        });
    }

    public static void get(Context c, String path, Done<JSONObject> done) {
        IO.execute(() -> {
            try { JSONObject j = call(c, path, "GET", null); MAIN.post(() -> done.ok(j)); }
            catch (Exception e) { MAIN.post(() -> done.fail(e)); }
        });
    }

    // ---------- v7.7 (28 Dec 2026): the server says at once when something is new ----------

    /** One question that stays open until the server has something new (at most 15 s). It runs on a thread of its own, only while the screen
     *  is open. When it does not work (no internet, server just started, practice login) the screen asks every few seconds as before. */
    abstract static class Live implements Runnable {
        private volatile boolean on; private volatile HttpURLConnection line; private volatile Thread thread;
        /** true = changes arrive by themselves, no need to ask. */
        volatile boolean works;
        private final Context c;
        Live(Context c) { this.c = c.getApplicationContext(); }
        /** What to ask; empty = not yet. Not on the screen thread. */
        abstract String path();
        /** The answer, not on the screen thread. */
        abstract void got(JSONObject j) throws Exception;
        /** The server refuses (chat taken away, logged out): the screen's own request shows why. */
        abstract void refused();
        void start() { if (!BuildConfig.IS_AAROHI || on) return; on = true; works = false; Thread t = new Thread(this, "live"); t.setDaemon(true); thread = t; t.start(); }
        void stop() { on = false; works = false; Thread t = thread; thread = null; final HttpURLConnection h = line; line = null; if (t != null) t.interrupt(); if (h != null) DISK.execute(() -> { try { h.disconnect(); } catch (Exception ignored) { } }); }
        private boolean mine() { return on && thread == Thread.currentThread(); }
        @Override public void run() {
            while (mine()) {
                long wait = 0;
                try {
                    String p = path();
                    if (p.isEmpty()) wait = 200;
                    else {
                        HttpURLConnection h = open(c, p, "GET"); h.setReadTimeout(25000); line = h;
                        int code = h.getResponseCode(); answered = System.currentTimeMillis();
                        String t = new String(readAll(code >= 400 ? h.getErrorStream() : h.getInputStream()), StandardCharsets.UTF_8);
                        line = null;
                        if (!mine()) return;
                        if (code == 200) { got(new JSONObject(t)); works = true; }
                        else if (code == 400 || code == 404) { works = false; return; } // practice login or an older server
                        else { works = false; wait = 3000; if (code == 401 || code == 403) refused(); }
                    }
                } catch (Exception e) { line = null; works = false; wait = 3000; }
                if (wait > 0 && mine()) try { Thread.sleep(wait); } catch (InterruptedException e) { return; }
            }
        }
    }

    /** Same as get, on the threads kept free for opening a chat. */
    public static void open(Context c, String path, Done<JSONObject> done) {
        OPEN.execute(() -> {
            try { JSONObject j = call(c, path, "GET", null); MAIN.post(() -> done.ok(j)); }
            catch (Exception e) { MAIN.post(() -> done.fail(e)); }
        });
    }
    public interface Work<T> { T run(JSONObject j) throws Exception; }
    /** Loads and also prepares the answer away from the screen thread, so scrolling stays smooth. */
    public static <T> void work(Context c, String path, Work<T> w, Done<T> done) {
        IO.execute(() -> {
            try { T v = w.run(call(c, path, "GET", null)); MAIN.post(() -> done.ok(v)); }
            catch (Exception e) { MAIN.post(() -> done.fail(e)); }
        });
    }

    public static void post(Context c, String path, JSONObject body, Done<JSONObject> done) {
        SEND.execute(() -> {
            try { JSONObject j = call(c, path, "POST", body); MAIN.post(() -> done.ok(j)); }
            catch (Exception e) { MAIN.post(() -> done.fail(e)); }
        });
    }

    /** A photo just sent from this phone: shown from memory, never downloaded again. */
    public static void rememberImage(String fileId, int maxSide, Bitmap b) { if (fileId != null && !fileId.isEmpty() && b != null) IMAGES.put(fileId + "@" + maxSide, b); }
    private static java.io.File imageFile(Context c, String fileId) throws Exception {
        StringBuilder s = new StringBuilder();
        for (byte b : java.security.MessageDigest.getInstance("SHA-1").digest(fileId.getBytes(StandardCharsets.UTF_8))) s.append(String.format("%02x", b));
        return new java.io.File(new java.io.File(c.getApplicationContext().getFilesDir(), "img"), s.toString());
    }
    private static boolean trimmed;
    /** Keeps the newest 500 photos. */
    private static void trimImages(java.io.File dir) {
        if (trimmed) return; trimmed = true;
        DISK.execute(() -> { java.io.File[] l = dir.listFiles(); if (l == null || l.length <= 500) return; java.util.Arrays.sort(l, (a, b) -> Long.compare(b.lastModified(), a.lastModified())); for (int i = 500; i < l.length; i++) l[i].delete(); });
    }
    /** Small picture from the server (profile photo), full bytes. */
    static byte[] bytes(Context c, String path) throws Exception {
        HttpURLConnection h = open(c, path, "GET"); h.setRequestProperty("Accept", "image/*");
        if (h.getResponseCode() != 200) { readAll(h.getErrorStream()); return null; }
        return readAll(h.getInputStream());
    }

    public static Bitmap cachedImage(String fileId) { return IMAGES.get(fileId); }

    /** Loads a Telegram photo through the dashboard's image proxy, scaled down to maxSide px. */
    public static void image(Context c, String fileId, int maxSide, Done<Bitmap> done) {
        final String key = fileId + "@" + maxSide;
        Bitmap hit = IMAGES.get(key);
        if (hit != null) { done.ok(hit); return; }
        Long failedAt = failedImages.get(key);
        if (failedAt != null && System.currentTimeMillis() - failedAt < 60000) { done.fail(new Exception(Ui.t("Image not loaded yet", "Image abhi load nahi hui"))); return; }
        // The same photo asked for again while it is still downloading: wait for that download (no duplicate requests).
        synchronized (loadingImages) {
            List<Done<Bitmap>> waiting = loadingImages.get(key);
            if (waiting != null) { waiting.add(done); return; }
            List<Done<Bitmap>> l = new java.util.ArrayList<>(); l.add(done); loadingImages.put(key, l);
        }
        final Done<Bitmap> all = new Done<Bitmap>() {
            public void ok(Bitmap b) { List<Done<Bitmap>> l; synchronized (loadingImages) { l = loadingImages.remove(key); } if (l != null) for (Done<Bitmap> d : l) d.ok(b); }
            public void fail(Exception e) { failedImages.put(key, System.currentTimeMillis()); List<Done<Bitmap>> l; synchronized (loadingImages) { l = loadingImages.remove(key); } if (l != null) for (Done<Bitmap> d : l) d.fail(e); }
        };
        IMG.execute(() -> {
            try {
                // v6.0: a photo is downloaded once and then comes from the phone.
                java.io.File file = BuildConfig.IS_AAROHI ? imageFile(c, fileId) : null;
                byte[] raw = file != null && file.exists() ? readAll(new java.io.FileInputStream(file)) : null;
                if (raw == null) {
                    HttpURLConnection h = open(c, fileId.startsWith("pay:") ? "/api/payouts/photo?id=" + enc(fileId.substring(4)) : "/api/telegram-file?file_id=" + URLEncoder.encode(fileId, "UTF-8"), "GET");
                    h.setRequestProperty("Accept", "image/*");
                    int code = h.getResponseCode();
                    if (code == 401) { clearSession(c); throw new Unauthorized(); }
                    if (code != 200) throw new Exception("Image " + code);
                    raw = readAll(h.getInputStream());
                    if (file != null && raw.length > 100) { final byte[] keep = raw; trimImages(file.getParentFile()); DISK.execute(() -> writeFile(file, keep)); }
                }
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
                int s = 1;
                while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2;
                o = new BitmapFactory.Options();
                o.inSampleSize = s;
                Bitmap bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
                if (bmp == null) throw new Exception("Image decode failed");
                IMAGES.put(key, bmp);
                MAIN.post(() -> all.ok(bmp));
            } catch (Exception e) { MAIN.post(() -> all.fail(e)); }
        });
    }

    public static String enc(String s) { try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; } }
}

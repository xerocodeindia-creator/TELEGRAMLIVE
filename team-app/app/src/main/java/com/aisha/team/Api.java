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
    public static final ExecutorService IMG = Executors.newFixedThreadPool(3);
    public static final ExecutorService SEND = Executors.newFixedThreadPool(3);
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
    public interface Done<T> { void ok(T value); void fail(Exception e); }

    private static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("aisha_team", Context.MODE_PRIVATE); }
    /** Ashish Team v1.6: logins now carry the member's name and role, so older logins must log in once again. */
    public static final int AUTH_V = 2;
    public static boolean hasSession(Context c) {
        if (prefs(c).getString("cookie", "").isEmpty()) return false;
        return !BuildConfig.TEAM_ADMIN || prefs(c).getInt("auth_v", 0) >= AUTH_V;
    }
    public static void clearSession(Context c) { prefs(c).edit().remove("cookie").remove("role").apply(); }
    /** "master" (admin), "member" (team member) or "web". */
    public static String role(Context c) { return prefs(c).getString("role", "member"); }
    public static boolean isMaster(Context c) { return BuildConfig.TEAM_ADMIN && role(c).equals("master"); }
    public static boolean isMember(Context c) { return BuildConfig.TEAM_ADMIN && !isMaster(c); }
    public static String memberName(Context c) { return prefs(c).getString("member", ""); }
    public static void setMemberName(Context c, String n) { prefs(c).edit().putString("member", n).apply(); }
    /** Set after a trade status change so the list skips the server's short cache. */
    public static volatile boolean needFresh = false;
    /** Replies sent from this phone (chatId → [time, text]) so the list moves that chat to the top at once. */
    public static final java.util.Map<String, Object[]> lastSent = new java.util.concurrent.ConcurrentHashMap<>();
    // Speed (27 Nov 2026): last answers kept so the list and a chat show at once, then refresh in the background.
    public static final java.util.Map<String, JSONObject> chatCache = new java.util.concurrent.ConcurrentHashMap<>();
    public static String cachedList(Context c) { return prefs(c).getString("tq_cache", ""); }
    public static void saveList(Context c, String json) { prefs(c).edit().putString("tq_cache", json).apply(); }

    private static HttpURLConnection open(Context c, String path, String method) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(BASE + path).openConnection();
        h.setRequestMethod(method);
        h.setConnectTimeout(20000);
        h.setReadTimeout(60000);
        h.setRequestProperty("Accept", "application/json");
        if (!revenueToken.isEmpty() && path.contains("revenue")) h.setRequestProperty("X-Revenue-Token", revenueToken);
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

    private static JSONObject call(Context c, String path, String method, JSONObject body) throws Exception {
        HttpURLConnection h = open(c, path, method);
        if (body != null) {
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json");
            byte[] b = body.toString().getBytes(StandardCharsets.UTF_8);
            h.setFixedLengthStreamingMode(b.length);
            try (OutputStream o = h.getOutputStream()) { o.write(b); }
        }
        int code = h.getResponseCode();
        if (code == 401) { clearSession(c); throw new Unauthorized(); }
        byte[] raw = readAll(code >= 400 ? h.getErrorStream() : h.getInputStream());
        String text = new String(raw, StandardCharsets.UTF_8);
        JSONObject json;
        try { json = new JSONObject(text); } catch (Exception e) { json = new JSONObject(); }
        // v2.7 (24 Dec 2026): an expired admin login used to come back as 403 "Admin only" — treat it as logged out, go to login.
        if (code == 403 && "Admin only".equals(json.optString("error"))) { clearSession(c); throw new Unauthorized(); }
        if (code == 423) throw new Locked(json.optString("error", "Locked"));
        if (code >= 400) {
            String msg = json.optString("error", "Server error " + code);
            String detail = json.optString("detail", "");
            throw new Exception(detail.isEmpty() ? msg : msg + ": " + detail);
        }
        return json;
    }

    public static void login(Context c, String password, Done<Boolean> done) { login(c, password, memberName(c), done); }

    public static void login(Context c, String password, String name, Done<Boolean> done) {
        IO.execute(() -> {
            try {
                clearSession(c);
                HttpURLConnection h = open(c, "/api/auth", "POST");
                h.setDoOutput(true);
                h.setRequestProperty("Content-Type", "application/json");
                byte[] b = new JSONObject().put("password", password).put("name", name).put("app", true).toString().getBytes(StandardCharsets.UTF_8);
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
                if (BuildConfig.V24 && role.equals("member") && !shown.isEmpty()) ed.putString("member", shown);
                ed.apply();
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

    public static void post(Context c, String path, JSONObject body, Done<JSONObject> done) {
        SEND.execute(() -> {
            try { JSONObject j = call(c, path, "POST", body); MAIN.post(() -> done.ok(j)); }
            catch (Exception e) { MAIN.post(() -> done.fail(e)); }
        });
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
                HttpURLConnection h = open(c, "/api/telegram-file?file_id=" + URLEncoder.encode(fileId, "UTF-8"), "GET");
                h.setRequestProperty("Accept", "image/*");
                int code = h.getResponseCode();
                if (code == 401) { clearSession(c); throw new Unauthorized(); }
                if (code != 200) throw new Exception("Image " + code);
                byte[] raw = readAll(h.getInputStream());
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

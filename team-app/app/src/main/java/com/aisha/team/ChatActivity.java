package com.aisha.team;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.util.Base64;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** One user's chat: read messages and photos, reply with text or a photo. */
public class ChatActivity extends Activity {
    private static final int PICK = 7;
    private static final int PICK_PAYMENT = 8;
    private String tradeCampaign = "";
    private String trades = ""; // Ashish Team (2 Dec 2026): app → pending / payment_sent / done (JSON)
    private JSONObject paymentTemplate; // campaign chosen for the current "Payment bheja"
    private boolean paymentCustom; // Ashish Team: "✍ Custom message" instead of the app's default message
    /** Name of the "no status yet" list: Ashish Team calls it Activate (bonus users), Team Dhruv Trade Qualified. */
    static final String LIST = BuildConfig.TEAM_ADMIN ? "Activate" : "Trade Qualified";

    static class Msg { long id; String dir, text, fileId, status; long time; boolean dayLabel, pending, photo; long keepUntil; Bitmap bmp; }

    private String chatId, name, tradeStatus, tradeBy;
    private long tradeAt;
    private LinearLayout actions;
    private final List<Msg> items = new ArrayList<>();
    private ListView list;
    private Adapter adapter;
    private EditText input;
    private TextView sendBtn, info;
    private long lastSig = -1;
    private boolean loading, atEnd;
    private int asked; // answers of an older request are not used after Refresh
    private View turn;
    private long loadedAt; // v7.7: with the live line the whole chat is only read again now and then
    private final Runnable tick = new Runnable() { public void run() { if (live == null || !live.works || System.currentTimeMillis() - loadedAt > 40000) load(); Api.MAIN.postDelayed(this, 3000); } };
    private Api.Live live;
    private volatile long newest; // id of the newest message of the server on this screen, 0 = nothing loaded yet
    private void listen() {
        if (!BuildConfig.IS_AAROHI) return;
        live = new Api.Live(this) {
            String path() { return newest == 0 ? "" : "/api/live?chatId=" + Api.enc(chatId) + "&after=" + newest; }
            void got(JSONObject j) {
                if (j.optJSONArray("messages") == null) return;
                newest = Math.max(newest, top(j));
                Api.keepChat(ChatActivity.this, chatId, j);
                Api.MAIN.post(() -> { if (!isFinishing()) applyMsgs(j); });
            }
            void refused() { Api.MAIN.post(() -> { if (!isFinishing()) load(); }); }
        };
    }
    private static long top(JSONObject j) { JSONArray a = j.optJSONArray("messages"); long n = 0; for (int i = 0; a != null && i < a.length(); i++) n = Math.max(n, a.optJSONObject(i).optLong("id")); return n; }

    @Override
    protected void onCreate(Bundle b) {
        Ui.look(false); // same chat screen for the admin and the team
        super.onCreate(b);
        chatId = getIntent().getStringExtra("id");
        name = getIntent().getStringExtra("name");
        String phone = getIntent().getStringExtra("phone");
        String apps = getIntent().getStringExtra("apps");
        tradeStatus = getIntent().getStringExtra("tradeStatus"); if (tradeStatus == null) tradeStatus = "";
        tradeBy = getIntent().getStringExtra("tradeBy"); if (tradeBy == null) tradeBy = "";
        tradeAt = getIntent().getLongExtra("tradeAt", 0);
        tradeCampaign = getIntent().getStringExtra("tradeCampaign"); if (tradeCampaign == null) tradeCampaign = "";
        trades = getIntent().getStringExtra("trades"); if (trades == null) trades = "";
        int p = Ui.dp(this, 12);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.root(root);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(this, 6), p, p, p);
        top.setBackgroundColor(Skin.c(Ui.CARD));
        TextView back = Ui.text(this, "‹", 30, Ui.TEXT, false);
        back.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 14), 0);
        back.setOnClickListener(v -> finish());
        top.addView(back);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, name, 17, Ui.TEXT, true); t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END);
        info = Ui.text(this, (phone == null || phone.isEmpty() ? "" : phone + "  ·  ") + "#" + chatId + (apps == null || apps.isEmpty() ? "" : "  ·  " + apps), 12, Ui.MUTED, false);
        titles.addView(t); titles.addView(info);
        top.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        if (phone != null && !phone.isEmpty()) {
            TextView call = Ui.text(this, "📞", 20, Ui.TEXT, false);
            call.setPadding(p, 0, Ui.dp(this, 4), 0);
            call.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone))));
            top.addView(call);
        }
        if (BuildConfig.IS_AAROHI) {
            LinearLayout rf = Glass.circle(this, "refresh", 0xFF26344E, 0xFFFFFFFF, 42);
            ((LinearLayout.LayoutParams) rf.getLayoutParams()).leftMargin = Ui.dp(this, 10);
            rf.setContentDescription("Refresh chat");
            turn = rf.getChildAt(0);
            rf.setOnClickListener(v -> { Fx.spin(turn); loading = false; lastSig = -1; load(); });
            top.addView(rf);
        }
        root.addView(top);
        helpFrom = getIntent().getStringExtra("helpFrom"); helpApp = getIntent().getStringExtra("helpApp");
        if (Mine.agent(this)) { // v6.8: his wallet, always on the screen
            wallet = Ui.text(this, "", 14, 0xFFFFFFFF, true); wallet.setGravity(Gravity.CENTER); wallet.setSingleLine(true); wallet.setPadding(p, Ui.dp(this, 6), p, Ui.dp(this, 5)); wallet.setContentDescription("Wallet in chat");
            root.addView(wallet, new LinearLayout.LayoutParams(-1, -2)); Mine.strip(wallet);
        }

        actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        if (!Ui.G) actions.setBackgroundColor(Skin.c(Ui.BG));
        root.addView(actions);
        renderActions();

        list = new ListView(this);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setStackFromBottom(true);
        list.setTranscriptMode(ListView.TRANSCRIPT_MODE_NORMAL);
        list.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        list.setClipToPadding(false);
        adapter = new Adapter();
        list.setAdapter(adapter);
        // Shown instead of a black screen until the chat history has arrived.
        android.widget.FrameLayout listBox = new android.widget.FrameLayout(this);
        TextView empty = Ui.text(this, Ui.t("Loading chat…", "Chat load ho rahi hai…"), 15, Ui.MUTED, false);
        empty.setGravity(Gravity.CENTER);
        listBox.addView(list, new android.widget.FrameLayout.LayoutParams(-1, -1));
        listBox.addView(empty, new android.widget.FrameLayout.LayoutParams(-1, -1));
        list.setEmptyView(empty);
        root.addView(listBox, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.BOTTOM);
        bar.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        bar.setBackgroundColor(Skin.c(Ui.CARD));
        TextView clip = Ui.text(this, "📎", 22, Ui.TEXT, false);
        clip.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        clip.setOnClickListener(v -> { Intent i = new Intent(Intent.ACTION_GET_CONTENT); i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(Intent.createChooser(i, Ui.t("Choose a photo", "Photo choose karo")), PICK); });
        bar.addView(clip);
        input = new EditText(this);
        input.setHint(Ui.t("Type a message…", "Message likho…"));
        input.setHintTextColor(Skin.c(Ui.MUTED));
        input.setTextColor(Skin.c(Ui.TEXT));
        input.setMaxLines(5);
        input.setBackground(Ui.round(Ui.G ? 0x33000000 : Ui.BG, Ui.dp(this, 20)));
        input.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        bar.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        sendBtn = Ui.text(this, "➤", 20, 0xFFFFFFFF, true);
        sendBtn.setGravity(Gravity.CENTER);
        sendBtn.setBackground(Ui.round(Ui.OUT, Ui.dp(this, 22)));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)); slp.leftMargin = Ui.dp(this, 8);
        bar.addView(sendBtn, slp);
        sendBtn.setOnClickListener(v -> sendText());
        if (helpFrom != null) bar.setVisibility(android.view.View.GONE); // only the payment, the talking stays with the other agent
        root.addView(bar);
        setContentView(root);
        // Chat opened before: show it at once, the live history replaces it a moment later.
        JSONObject cached = Api.cachedChat(this, chatId);
        atEnd = true;
        if (cached != null) { applyMsgs(cached); list.setSelection(Math.max(0, items.size() - 1)); }
    }

    @Override protected void onResume() { super.onResume(); if (BuildConfig.IS_AAROHI) News.clear(this, chatId); Api.MAIN.removeCallbacks(tick); if (live == null) listen(); loadedAt = 0; tick.run(); if (live != null) live.start(); }
    @Override protected void onPause() { super.onPause(); Api.MAIN.removeCallbacks(tick); if (live != null) live.stop(); }

    @Override public void finish() { super.finish(); Fx.out(this); }

    private TextView actionButton(String label, int color, Runnable onClick) {
        TextView b = Ui.text(this, label, 14, 0xFFFFFFFF, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(Ui.dp(this, 10), Ui.dp(this, 9), Ui.dp(this, 10), Ui.dp(this, 9));
        b.setBackground(Ui.round(color, Ui.dp(this, 10)));
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    /** Buttons that move the user between TQ → Payment → Done / Not interested. */
    private TextView wallet;
    /** v6.8: opened only to pay for this teammate. */
    private String helpFrom, helpApp;
    private void renderActions() {
        actions.removeAllViews();
        actions.setOrientation(LinearLayout.VERTICAL);
        if (helpFrom != null) {
            TextView h = Ui.text(this, "Payment for " + helpFrom + "'s user. After it the chat stays with " + helpFrom + ".", 13, 0xFFFFD58A, true); h.setPadding(Ui.dp(this, 2), 0, 0, Ui.dp(this, 7)); actions.addView(h);
            actions.addView(actionButton("💰 Pay " + Ui.appName(helpApp), 0xFFB7791F, this::startPayment), new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        LinearLayout row = new LinearLayout(this);
        LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
        cell.rightMargin = Ui.dp(this, 6);
        LinearLayout.LayoutParams last = new LinearLayout.LayoutParams(0, -2, 1);
        String tags = BuildConfig.V24 ? Ui.tradeTags(trades) : "";
        if (!tags.isEmpty()) {
            TextView tg = Ui.text(this, tags, 13, Ui.G ? 0xFFFFD58A : 0xFFF2B84B, true);
            tg.setText(Ui.colorTags(tags));
            tg.setPadding(Ui.dp(this, 2), 0, 0, Ui.dp(this, 4));
            actions.addView(tg);
        }
        if (tradeStatus.isEmpty()) {
            row.addView(actionButton("💰 Payment", 0xFFB7791F, this::startPayment), cell);
            row.addView(actionButton("✅ Done", Ui.GREEN, this::startDone), cell);
            row.addView(actionButton("🚫 Not int", 0xFFB84A4A, () -> confirmStatus("not_interested")), last);
        } else {
            String label = Ui.statusLabel(tradeStatus, tradeCampaign) + (tradeBy.isEmpty() ? "" : " · " + tradeBy) + (tradeAt > 0 ? " · " + Ui.listTime(tradeAt) : "");
            TextView st = Ui.text(this, label, 13, tradeStatus.equals("not_interested") ? 0xFFFF8A8A : tradeStatus.equals("payment_sent") ? (Ui.G ? 0xFFFFD58A : 0xFFF2B84B) : Ui.GREEN_TEXT, true);
            st.setPadding(Ui.dp(this, 2), 0, 0, Ui.dp(this, 6));
            actions.addView(st);
            if (tradeStatus.equals("payment_sent")) {
                row.addView(actionButton("✅ Done", Ui.GREEN, this::startDone), cell);
                row.addView(actionButton("🚫 Not int", 0xFFB84A4A, () -> confirmStatus("not_interested")), cell);
                row.addView(actionButton(BuildConfig.TEAM_ADMIN ? "↩ Activate" : "↩ TQ", Ui.OUT, () -> confirmStatus("")), last);
            } else if (tradeStatus.equals("done") && Api.isMember(this)) {
                // Ashish Team: Done is final for members — only the admin can move the user back.
                row.addView(Ui.text(this, Ui.t("🔒 Only the admin can move it back", "🔒 Sirf admin wapas la sakta hai"), 12, Ui.MUTED, false));
            } else {
                row.addView(actionButton(BuildConfig.TEAM_ADMIN ? Ui.t("↩ Back to Activate", "↩ Wapas Activate mein") : "↩ Wapas TQ mein", Ui.OUT, () -> confirmStatus("")), new LinearLayout.LayoutParams(-1, -2));
            }
        }
        actions.addView(row);
    }

    /** Done: Ashish Team asks which app the trade was done in (2 Dec 2026); Team Dhruv as before. */
    private void startDone() {
        if (!BuildConfig.V24) { confirmStatus("done"); return; }
        String[] keys = BuildConfig.IS_AAROHI ? new String[]{ "choice", "angel", "5paisa", "stocko", "hdfc", "others" } : new String[]{ "choice", "angel", "hdfc", "others" };
        String[] labels = BuildConfig.IS_AAROHI ? new String[]{ "Choice", "Angel", "5paisa", "Stocko", "HDFC", "Others" } : new String[]{ "Choice", "Angel", "HDFC", "Others" };
        new AlertDialog.Builder(this).setTitle("✅ Trade done in which app?")
            .setItems(labels, (d, w) -> new AlertDialog.Builder(this)
                .setMessage("Is " + name + "'s " + labels[w] + " trade done?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Yes", (d2, w2) -> saveStatus("done", keys[w])).show())
            .show();
    }

    /** "Payment bheja": choose the campaign (if more than one), then the payment screenshot. */
    private void startPayment() { startPayment(false); }
    private void startPayment(boolean anyway) {
        Api.get(this, "/api/trade-templates", new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                JSONArray arr = j.optJSONArray("templates");
                if (arr == null || arr.length() == 0) { Toast.makeText(ChatActivity.this, Ui.t("No campaign message is set", "Koi campaign message set nahi hai"), Toast.LENGTH_LONG).show(); return; }
                paymentCustom = false;
                if (arr.length() == 1 && !BuildConfig.V24) { pickPaymentScreenshot(arr.optJSONObject(0)); return; }
                final boolean ask = Mine.agent(ChatActivity.this) && helpFrom == null;
                if (ask && !anyway && Mine.full()) {
                    new AlertDialog.Builder(ChatActivity.this).setTitle("Your UPI limit is used").setMessage("You sent " + Mine.upi().optInt("sent") + " payments today. A teammate can pay for this user, the chat stays with you.")
                        .setPositiveButton("Ask a teammate", (d, w) -> Mine.teammate(ChatActivity.this, chatId, name, arr)).setNeutralButton("Pay myself", (d, w) -> startPayment(true)).setNegativeButton("Cancel", null).show();
                    return;
                }
                String[] names = new String[arr.length()];
                JSONObject wl = j.optJSONObject("wallet"); // v6.2: only when he has a wallet
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i); names[i] = o.optString("name");
                    if (wl == null) continue;
                    try { o.put("wallet", wl.optInt("balance")); } catch (Exception ignored) { }
                    names[i] += o.optInt("rs") > 0 ? "   ₹" + o.optInt("rs") : "   (enter amount)";
                }
                if (helpFrom != null) { for (int i = 0; i < arr.length(); i++) if (arr.optJSONObject(i).optString("key").equals(helpApp)) { pickPaymentScreenshot(arr.optJSONObject(i)); return; } }
                if (BuildConfig.V24) {
                    // Choice / Angel / HDFC / Others + "✍ Custom message" (then: for which app?)
                    String[] items = java.util.Arrays.copyOf(names, names.length + (ask ? 2 : 1));
                    items[names.length] = "✍ Custom message";
                    if (ask) items[names.length + 1] = "👥 Ask a teammate to pay";
                    new AlertDialog.Builder(ChatActivity.this).setTitle(wl == null ? "💰 Payment for which app?" : "💰 Payment  ·  Wallet " + Mine.rs(wl.optInt("balance"))).setItems(items, (d, w) -> {
                        if (w < names.length) { pickPaymentScreenshot(arr.optJSONObject(w)); return; }
                        if (w == names.length + 1) { Mine.teammate(ChatActivity.this, chatId, name, arr); return; }
                        new AlertDialog.Builder(ChatActivity.this).setTitle("✍ Custom message — for which app?")
                            .setItems(names, (d2, w2) -> { paymentCustom = true; pickPaymentScreenshot(arr.optJSONObject(w2)); }).show();
                    }).show();
                    return;
                }
                new AlertDialog.Builder(ChatActivity.this).setTitle(Ui.t("Which campaign?", "Kaunsa campaign?")).setItems(names, (d, w) -> pickPaymentScreenshot(arr.optJSONObject(w))).show();
            }
            public void fail(Exception e) {
                if (e instanceof Api.Unauthorized) { startActivity(new Intent(ChatActivity.this, LoginActivity.class)); finish(); return; }
                Toast.makeText(ChatActivity.this, Ui.t("Could not load campaigns: ", "Campaign load nahi hua: ") + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void pickPaymentScreenshot(JSONObject template) {
        paymentTemplate = template;
        Toast.makeText(this, Ui.t("Choose the payment screenshot", "Payment ka screenshot chuno"), Toast.LENGTH_SHORT).show();
        Intent i = new Intent(Intent.ACTION_GET_CONTENT); i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(i, "Payment screenshot"), PICK_PAYMENT);
    }

    private void confirmPayment(Bitmap preview, String b64) {
        JSONObject t = paymentTemplate;
        if (t == null) return;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, 0);
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(preview); iv.setAdjustViewBounds(true); iv.setMaxHeight(Ui.dp(this, 260));
        box.addView(iv);
        TextView note = Ui.text(this, Ui.t("This message will also go after the screenshot:", "Screenshot ke baad ye message bhi jayega:"), 13, Ui.MUTED, true);
        note.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        box.addView(note);
        EditText own = null;
        if (paymentCustom) {
            note.setText("Write the message that goes after the screenshot:");
            own = new EditText(this);
            own.setHint("Your message");
            own.setMinLines(3);
            own.setGravity(Gravity.TOP);
            box.addView(own, new LinearLayout.LayoutParams(-1, -2));
        } else box.addView(Ui.text(this, t.optString("message"), 14, Ui.TEXT, false));
        final EditText ownText = own;
        final boolean hasWallet = t.has("wallet"); final int fixed = t.optInt("rs"), left = t.optInt("wallet");
        final EditText amount = hasWallet && fixed == 0 ? new EditText(this) : null;
        if (hasWallet) {
            TextView wt = Ui.text(this, fixed > 0 ? "₹" + fixed + " will be taken from your wallet  ·  balance " + Mine.rs(left) : "How much are you sending? It is taken from your wallet  ·  balance " + Mine.rs(left), 14, 0xFFF2B84B, true);
            wt.setPadding(0, Ui.dp(this, 14), 0, 0); box.addView(wt);
            if (amount != null) { amount.setHint("₹ amount"); amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER); amount.setContentDescription("Payment amount"); box.addView(amount, new LinearLayout.LayoutParams(-1, -2)); }
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(box);
        new AlertDialog.Builder(this)
            .setTitle(Ui.t("💰 Send payment — ", "💰 Payment bhejo — ") + name + " (" + t.optString("name") + ")")
            .setView(sv)
            .setNegativeButton("Cancel", null)
            .setPositiveButton(Ui.t("Send", "Bhejo"), (d, w) -> {
                if (ownText != null && ownText.getText().toString().trim().isEmpty()) { Toast.makeText(this, "Write the message first", Toast.LENGTH_LONG).show(); confirmPayment(preview, b64); return; }
                if (amount != null) {
                    int n; try { n = Integer.parseInt(amount.getText().toString().trim()); } catch (Exception e) { n = 0; }
                    if (n < 1) { Toast.makeText(this, "Enter the amount", Toast.LENGTH_LONG).show(); confirmPayment(preview, b64); return; }
                    try { t.put("amount", n); } catch (Exception ignored) { }
                }
                sendPayment(t, b64, ownText == null ? "" : ownText.getText().toString().trim());
            })
            .show();
    }

    private void sendPayment(JSONObject t, String b64, String customText) {
        actions.setAlpha(0.5f);
        addPending("💰 Payment screenshot + " + t.optString("name") + Ui.t(" message sending…", " message bhej rahe…"));
        try {
            JSONObject pb = new JSONObject().put("chatId", chatId).put("template", t.optString("key")).put("imageBase64", b64).put("mimeType", "image/jpeg").put("by", Api.memberName(this));
            if (!customText.isEmpty()) pb.put("text", customText);
            if (t.optInt("amount") > 0) pb.put("amount", t.optInt("amount"));
            Api.post(this, "/api/trade-payment", pb, new Api.Done<JSONObject>() {
                public void ok(JSONObject j) {
                    actions.setAlpha(1f);
                    tradeStatus = "payment_sent"; tradeCampaign = j.optString("campaign"); tradeBy = j.optString("by"); tradeAt = Ui.parse(j.optString("at"));
                    if (j.optJSONObject("trades") != null) trades = j.optJSONObject("trades").toString();
                    Api.needFresh = true;
                    Api.lastSent.put(chatId, new Object[]{ System.currentTimeMillis(), "💰 Payment screenshot" });
                    renderActions();
                    markPhotoSent();
                    if (j.has("balance")) Mine.balance(j.optInt("balance"));
                    if (Mine.upi() != null) try { Mine.upi().put("sent", Mine.upi().optInt("sent") + 1); } catch (Exception ignored) { }
                    if (wallet != null) Mine.strip(wallet);
                    if (helpFrom != null) { Toast.makeText(ChatActivity.this, "Payment sent ✓ " + helpFrom + " continues with this user", Toast.LENGTH_LONG).show(); finish(); return; }
                    lastSig = -1; load();
                    if (j.has("balance")) Toast.makeText(ChatActivity.this, "₹" + j.optInt("paid") + " taken. Wallet " + Mine.rs(j.optInt("balance")), Toast.LENGTH_LONG).show();
                    else Toast.makeText(ChatActivity.this, j.optBoolean("textSent", true) ? Ui.t("Payment sent, user moved to Payment ✓", "Payment bhej diya, user Payment tab mein ✓") : Ui.t("Screenshot sent, but the message failed — send it from the chat", "Screenshot gaya, par message nahi gaya — chat se bhej do"), Toast.LENGTH_LONG).show();
                }
                public void fail(Exception e) {
                    actions.setAlpha(1f);
                    if (!items.isEmpty()) { items.remove(items.size() - 1); adapter.notifyDataSetChanged(); }
                    if (e instanceof Api.Unauthorized) { startActivity(new Intent(ChatActivity.this, LoginActivity.class)); finish(); return; }
                    if (String.valueOf(e.getMessage()).startsWith("Not enough money")) { new AlertDialog.Builder(ChatActivity.this).setTitle("Payment stopped").setMessage(e.getMessage() + ".").setPositiveButton("OK", null).show(); return; }
                    Toast.makeText(ChatActivity.this, Ui.t("Payment not sent: ", "Payment nahi gaya: ") + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        } catch (Exception ignored) { actions.setAlpha(1f); }
    }

    private void confirmStatus(String status) {
        String msg = BuildConfig.V2
            ? (status.equals("done") ? "Is " + name + "'s trade done? The user moves from " + LIST + " to Trade Done."
              : status.equals("not_interested") ? "Is " + name + " not interested in the trade? The user moves from " + LIST + " to Not Interested."
              : "Move " + name + " back to the " + LIST + " list?")
            : (status.equals("done") ? name + " ka trade ho gaya? User " + LIST + " se hat kar Trade Done mein chala jayega."
              : status.equals("not_interested") ? name + " trade mein interested nahi hai? User " + LIST + " se hat kar Not Interested mein chala jayega."
              : name + " ko wapas " + LIST + " list mein daalein?");
        new AlertDialog.Builder(this).setMessage(msg).setNegativeButton("Cancel", null).setPositiveButton(Ui.t("Yes", "Haan"), (d, w) -> saveStatus(status)).show();
    }

    private void saveStatus(String status) { saveStatus(status, ""); }

    private void saveStatus(String status, String app) {
        actions.setAlpha(0.5f);
        try {
            JSONObject body = new JSONObject().put("chatId", chatId).put("status", status).put("by", Api.memberName(this));
            if (!app.isEmpty()) body.put("app", app);
            final AlertDialog wait = BuildConfig.IS_AAROHI && status.equals("done") && Api.isMember(this) && (app.equals("angel") || app.equals("choice")) ? new AlertDialog.Builder(this).setMessage("Checking the " + Ui.appName(app) + " screenshot\u2026").setCancelable(false).show() : null;
            Api.post(this, "/api/trade-status", body, new Api.Done<JSONObject>() {
                private void end() { actions.setAlpha(1f); if (wait != null && !isFinishing() && wait.isShowing()) wait.dismiss(); }
                public void ok(JSONObject j) {
                    end();
                    // The server decides the overall status: Done in one app keeps the user open if another app is still pending.
                    String fin = j.has("status") ? j.optString("status") : status;
                    tradeStatus = fin; tradeBy = j.optString("by"); tradeAt = Ui.parse(j.optString("at"));
                    if (j.has("campaign")) tradeCampaign = j.optString("campaign");
                    if (j.optJSONObject("trades") != null) trades = j.optJSONObject("trades").toString();
                    Api.needFresh = true;
                    if (status.isEmpty()) tradeCampaign = "";
                    renderActions();
                    String toast = status.equals("done") && !fin.equals("done") ? "✅ " + Ui.appName(app) + " done ✓ — another app trade is still open, user stays in the list"
                        : status.equals("done") ? Ui.t("Moved to Trade Done ✓", "Trade Done mein daal diya ✓") : status.equals("not_interested") ? Ui.t("Moved to Not Interested ✓", "Not Interested mein daal diya ✓") : Ui.t("Back in ", "Wapas ") + LIST + Ui.t(" ✓", " mein ✓");
                    Toast.makeText(ChatActivity.this, toast, Toast.LENGTH_SHORT).show();
                    if (fin.equals("done") && Api.isMember(ChatActivity.this)) finish(); // Done chats are locked for members
                }
                public void fail(Exception e) {
                    end();
                    if (e instanceof Api.Unauthorized) { startActivity(new Intent(ChatActivity.this, LoginActivity.class)); finish(); return; }
                    if (e instanceof Api.Blocked) { if (!isFinishing()) blocked(((Api.Blocked) e).b); return; }
                    Toast.makeText(ChatActivity.this, Ui.t("Not saved: ", "Save nahi hua: ") + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        } catch (Exception ignored) { actions.setAlpha(1f); }
    }

    /** v8.9: the trade is not right yet: what is wrong, the steps, and the admin for everything that stays unclear. */
    private void blocked(JSONObject b) {
        final String app = b.optString("app"), other = b.optString("other"), why = b.optString("why");
        int p = Ui.dp(this, 20); LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(p, Ui.dp(this, 18), p, Ui.dp(this, 4));
        box.addView(Ui.text(this, b.optString("title"), 19, 0xFFFF8A8A, true));
        TextView w = Ui.text(this, why, 15, Ui.TEXT, false); w.setPadding(0, Ui.dp(this, 8), 0, 0); box.addView(w);
        TextView h = Ui.text(this, "How to complete it", 14, Ui.MUTED, true); h.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 2)); box.addView(h);
        org.json.JSONArray st = b.optJSONArray("steps");
        for (int i = 0; st != null && i < st.length(); i++) {
            LinearLayout r = new LinearLayout(this); r.setPadding(0, Ui.dp(this, 8), 0, 0);
            TextView n = Ui.text(this, String.valueOf(i + 1), 13, 0xFFFFFFFF, true); n.setGravity(android.view.Gravity.CENTER); n.setBackground(Ui.round(Ui.GREEN, Ui.dp(this, 12)));
            r.addView(n, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
            TextView t = Ui.text(this, st.optString(i), 15, Ui.TEXT, false); t.setPadding(Ui.dp(this, 10), Ui.dp(this, 1), 0, 0); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); box.addView(r);
        }
        TextView c = Ui.text(this, "If you are confused, ask admin.", 14, Ui.MUTED, true); c.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 4)); box.addView(c);
        android.widget.ScrollView sv = new android.widget.ScrollView(this); sv.addView(box);
        AlertDialog.Builder d = new AlertDialog.Builder(this).setView(sv).setPositiveButton("OK", null).setNegativeButton("Ask admin", (x, y) -> askAdmin(app, why));
        if (!other.isEmpty()) d.setNeutralButton("Done in " + Ui.appName(other), (x, y) -> saveStatus("done", other));
        d.show();
    }
    private void askAdmin(String app, String why) {
        try {
            Api.post(this, "/api/trade-ask", new JSONObject().put("chatId", chatId).put("app", app).put("why", why), new Api.Done<JSONObject>() {
                public void ok(JSONObject j) { Toast.makeText(ChatActivity.this, j.optBoolean("sent") ? "The admin has been told \u2713" : "You have already asked. The admin will look at it", Toast.LENGTH_LONG).show(); }
                public void fail(Exception e) { Toast.makeText(ChatActivity.this, "Not sent: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
            });
        } catch (Exception ignored) { }
    }

    private void load() {
        if (loading) return;
        loading = true;
        final int mine = ++asked;
        // v7.7: nothing on the screen yet: the last known messages come at once, the older ones right after.
        Api.open(this, "/api/messages?chatId=" + Api.enc(chatId) + (BuildConfig.IS_AAROHI && items.isEmpty() ? "&fast=1" : ""), new Api.Done<JSONObject>() {
            public void ok(JSONObject j) {
                if (mine != asked) return;
                loading = false;
                if (turn != null) Fx.stop(turn);
                if (j.optBoolean("part")) { applyMsgs(j); list.setSelection(Math.max(0, items.size() - 1)); load(); return; }
                loadedAt = System.currentTimeMillis(); newest = Math.max(1, top(j));
                Api.keepChat(ChatActivity.this, chatId, j);
                applyMsgs(j);
                // The first full answer puts older messages above: stay on the newest one.
                if (atEnd) { atEnd = false; list.setSelection(Math.max(0, items.size() - 1)); }
            }
            public void fail(Exception e) {
                if (mine != asked) return;
                loading = false;
                if (turn != null) Fx.stop(turn);
                if (e instanceof Api.Unauthorized) { startActivity(new Intent(ChatActivity.this, LoginActivity.class)); finish(); return; }
                String m = e.getMessage() == null ? "" : e.getMessage();
                if (m.startsWith("Trade Done") || m.startsWith("Trade done.") || m.startsWith("Ye user kisi aur") || m.startsWith("This user is given")) { Api.dropChat(ChatActivity.this, chatId); Toast.makeText(ChatActivity.this, "🔒 " + (BuildConfig.V2 ? (m.toLowerCase(java.util.Locale.ROOT).startsWith("trade done") ? "Trade done — this chat is closed" : "This user is given to another team member") : m), Toast.LENGTH_LONG).show(); finish(); }
            }
        });
    }

    /** Right after a send: read now and once more when the server has written it down. */
    private void loadSoon() { load(); Api.MAIN.postDelayed(() -> { if (!isFinishing()) load(); }, 1200); }

    private void applyMsgs(JSONObject j) {
                JSONArray arr = j.optJSONArray("messages");
                List<Msg> fresh = new ArrayList<>();
                long sig = 0;
                String lastDay = "";
                for (int i = 0; arr != null && i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    Msg m = new Msg();
                    m.id = o.optLong("id"); m.dir = o.optString("direction"); m.text = o.optString("text");
                    m.fileId = o.optString("fileId"); m.status = o.optString("status"); m.time = Ui.parse(o.optString("time"));
                    sig = sig * 31 + m.id;
                    String d = m.time == 0 ? "" : Ui.day(m.time);
                    if (!d.isEmpty() && !d.equals(lastDay)) { Msg l = new Msg(); l.dayLabel = true; l.time = m.time; fresh.add(l); lastDay = d; }
                    fresh.add(m);
                }
                sig = sig * 31 + fresh.size();
                boolean anyPending = false; for (Msg m : items) if (m.keepUntil != 0) { anyPending = true; break; }
                if (sig == lastSig && !anyPending) return;
                lastSig = sig;
                // Keep messages sent from this phone at the bottom until the server history has them
                // (history is saved a moment after the send), at most 30 s after sending.
                long now = System.currentTimeMillis();
                for (Msg m : items) {
                    if (m.dayLabel || m.keepUntil == 0) continue;
                    if (!m.pending && now > m.keepUntil) continue;
                    boolean onServer = false;
                    if (!m.pending) for (Msg f : fresh) {
                        if (f.dayLabel || "in".equals(f.dir) || f.time < m.time - 60000) continue;
                        if (m.photo ? (f.fileId != null && !f.fileId.isEmpty()) : m.text.equals(f.text)) { onServer = true; break; }
                    }
                    if (!onServer) fresh.add(m);
                }
                items.clear(); items.addAll(fresh);
                adapter.notifyDataSetChanged();
    }


    /** A photo / payment placeholder was accepted by the server: show it as sent until the history has the photo. */
    private void markPhotoSent() {
        for (Msg m : items) if (m.pending && m.text != null && (m.text.startsWith("📷") || m.text.startsWith("💰"))) { m.pending = false; m.photo = true; m.keepUntil = System.currentTimeMillis() + 30000; }
        adapter.notifyDataSetChanged();
    }
    /** v6.0: the photo itself is in the chat at once, with "sending…" under it. */
    private Msg addPhoto(Bitmap b, String caption) {
        addPending(caption);
        Msg m = items.get(items.size() - 1); m.bmp = b; m.photo = true; m.text = caption;
        adapter.notifyDataSetChanged(); list.setSelection(items.size() - 1);
        return m;
    }
    private void addPending(String text) {
        Msg m = new Msg(); m.dir = "admin"; m.text = text; m.pending = true; m.time = System.currentTimeMillis(); m.fileId = ""; m.keepUntil = Long.MAX_VALUE;
        items.add(m); adapter.notifyDataSetChanged(); list.setSelection(items.size() - 1);
    }

    private void sendText() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        // The button stays usable: each reply is sent on its own, a slow one never blocks the next.
        addPending(text);
        input.setText("");
        try {
            Api.post(this, "/api/manual-reply", new JSONObject().put("chatId", chatId).put("text", text), new Api.Done<JSONObject>() {
                public void ok(JSONObject j) {
                    Api.lastSent.put(chatId, new Object[]{ System.currentTimeMillis(), text });
                    Api.needFresh = true;
                    // Sent: show it as sent straight away (no "bhej rahe…" while the history reloads).
                    for (int i = items.size() - 1; i >= 0; i--) { Msg m = items.get(i); if (m.pending && text.equals(m.text)) { m.pending = false; m.status = "sent"; m.keepUntil = System.currentTimeMillis() + 30000; break; } }
                    adapter.notifyDataSetChanged();
                    lastSig = -1; loadSoon();
                }
                public void fail(Exception e) {
                    for (int i = items.size() - 1; i >= 0; i--) { Msg m = items.get(i); if (m.pending && text.equals(m.text)) { items.remove(i); break; } }
                    adapter.notifyDataSetChanged();
                    if (input.getText().toString().trim().isEmpty()) input.setText(text);
                    Toast.makeText(ChatActivity.this, Ui.t("Message not sent: ", "Message nahi gaya: ") + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        } catch (Exception ignored) { }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if ((req != PICK && req != PICK_PAYMENT) || res != RESULT_OK || data == null || data.getData() == null) return;
        final boolean payment = req == PICK_PAYMENT;
        Uri uri = data.getData();
        Api.IO.execute(() -> {
            try {
                BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
                try (InputStream in = getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
                int s = 1; while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= 1280) s *= 2;
                BitmapFactory.Options o2 = new BitmapFactory.Options(); o2.inSampleSize = s;
                Bitmap bmp; try (InputStream in = getContentResolver().openInputStream(uri)) { bmp = BitmapFactory.decodeStream(in, null, o2); }
                if (bmp == null) throw new Exception(Ui.t("Could not open the image", "Image nahi khuli"));
                float k = Math.min(1f, 1280f / Math.max(bmp.getWidth(), bmp.getHeight()));
                if (k < 1f) bmp = Bitmap.createScaledBitmap(bmp, Math.round(bmp.getWidth() * k), Math.round(bmp.getHeight() * k), true);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, out);
                String b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
                Bitmap preview = bmp;
                Api.MAIN.post(() -> { if (payment) confirmPayment(preview, b64); else confirmPhoto(preview, b64); });
            } catch (Exception e) {
                Api.MAIN.post(() -> Toast.makeText(this, "Photo error: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void confirmPhoto(Bitmap preview, String b64) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, 0);
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(preview);
        iv.setAdjustViewBounds(true);
        iv.setMaxHeight(Ui.dp(this, 320));
        box.addView(iv);
        EditText cap = new EditText(this);
        cap.setHint("Caption (optional)");
        cap.setText(input.getText().toString().trim());
        box.addView(cap);
        new AlertDialog.Builder(this)
            .setTitle(Ui.t("Send photo — ", "Photo bhejo — ") + name)
            .setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Send", (d, w) -> {
                String caption = cap.getText().toString().trim();
                if (caption.equals(input.getText().toString().trim())) input.setText("");
                final Msg sending = addPhoto(preview, caption);
                try {
                    Api.post(this, "/api/send-photo", new JSONObject().put("chatId", chatId).put("imageBase64", b64).put("mimeType", "image/jpeg").put("caption", caption), new Api.Done<JSONObject>() {
                        public void ok(JSONObject j) {
                            Api.lastSent.put(chatId, new Object[]{ System.currentTimeMillis(), "📷 Photo" }); Api.needFresh = true;
                            Api.rememberImage(j.optString("fileId"), 720, preview); // the history shows the same picture without a download
                            sending.pending = false; sending.status = "sent"; sending.keepUntil = System.currentTimeMillis() + 30000;
                            adapter.notifyDataSetChanged(); lastSig = -1; loadSoon();
                        }
                        public void fail(Exception e) {
                            items.remove(sending); adapter.notifyDataSetChanged();
                            Toast.makeText(ChatActivity.this, Ui.t("Photo not sent: ", "Photo nahi gayi: ") + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                } catch (Exception ignored) { }
            })
            .show();
    }

    /** Long-press on a message (Team Dhruv): the whole message text goes to the clipboard. */
    void copyToClipboard(String s) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText("message", s));
        Toast.makeText(this, Ui.t("Copied ✅", "Copy ho gaya ✅"), Toast.LENGTH_SHORT).show();
    }

    private class Adapter extends BaseAdapter {
        public int getCount() { return items.size(); }
        public Object getItem(int i) { return items.get(i); }
        public long getItemId(int i) { return i; }
        public int getViewTypeCount() { return 2; }
        public int getItemViewType(int i) { return items.get(i).dayLabel ? 0 : 1; }

        public View getView(int pos, View convert, ViewGroup parent) {
            Msg m = items.get(pos);
            if (m.dayLabel) {
                TextView tv = convert instanceof TextView ? (TextView) convert : new TextView(ChatActivity.this);
                tv.setText(Ui.dayLabel(m.time));
                tv.setTextColor(Skin.c(Ui.MUTED)); tv.setTextSize(12); tv.setGravity(Gravity.CENTER);
                tv.setPadding(0, Ui.dp(ChatActivity.this, 10), 0, Ui.dp(ChatActivity.this, 6));
                return tv;
            }
            Bubble h;
            if (convert == null || !(convert.getTag() instanceof Bubble)) { h = new Bubble(); convert = h.build(); convert.setTag(h); } else h = (Bubble) convert.getTag();
            boolean out = !"in".equals(m.dir);
            h.row.setGravity(out ? Gravity.END : Gravity.START);
            h.card.setBackground(Ui.round(out ? Ui.OUT : Ui.IN, Ui.dp(ChatActivity.this, 14)));
            h.who.setVisibility(out ? View.VISIBLE : View.GONE);
            h.who.setText("admin".equals(m.dir) ? "Team" : BuildConfig.BOT_NAME + " bot");
            h.text.setVisibility(m.text.isEmpty() ? View.GONE : View.VISIBLE);
            h.text.setText(m.text);
            Linkify.addLinks(h.text, Linkify.WEB_URLS);
            h.text.setMovementMethod(LinkMovementMethod.getInstance());
            h.meta.setText(m.pending ? Ui.t("sending…", "bhej rahe…") : Ui.time(m.time));
            { // Long-press copies the message (Team Dhruv + Ashish Team)
                final String copyText = m.text;
                View.OnLongClickListener copier = v -> { if (copyText.isEmpty()) return false; v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); copyToClipboard(copyText); return true; };
                h.card.setOnLongClickListener(copier);
                h.text.setOnLongClickListener(copier);
                h.photo.setOnLongClickListener(copier);
            }
            if (m.bmp != null) {
                h.photo.setVisibility(View.VISIBLE); h.photo.setTag(null); h.photo.setMinimumHeight(0); h.photo.setImageBitmap(m.bmp); h.photo.setOnClickListener(null);
            } else if (m.fileId != null && !m.fileId.isEmpty()) {
                h.photo.setVisibility(View.VISIBLE);
                h.photo.setTag(m.fileId);
                h.photo.setImageBitmap(null);
                h.photo.setMinimumHeight(Ui.dp(ChatActivity.this, 160));
                String fid = m.fileId;
                Api.image(ChatActivity.this, fid, 720, new Api.Done<Bitmap>() {
                    public void ok(Bitmap v) { if (fid.equals(h.photo.getTag())) { h.photo.setMinimumHeight(0); h.photo.setImageBitmap(v); } }
                    public void fail(Exception e) { }
                });
                h.photo.setOnClickListener(v -> startActivity(new Intent(ChatActivity.this, PhotoActivity.class).putExtra("fileId", fid)));
            } else {
                h.photo.setVisibility(View.GONE);
                h.photo.setOnClickListener(null);
            }
            return convert;
        }
    }

    private class Bubble {
        LinearLayout row, card; TextView who, text, meta; ImageView photo;
        View build() {
            int p = Ui.dp(ChatActivity.this, 10);
            row = new LinearLayout(ChatActivity.this);
            row.setPadding(p, Ui.dp(ChatActivity.this, 3), p, Ui.dp(ChatActivity.this, 3));
            card = new LinearLayout(ChatActivity.this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(p, Ui.dp(ChatActivity.this, 7), p, Ui.dp(ChatActivity.this, 6));
            who = Ui.text(ChatActivity.this, "", 11, 0xFFBFD6FF, true);
            photo = new ImageView(ChatActivity.this);
            photo.setAdjustViewBounds(true);
            photo.setMaxHeight(Ui.dp(ChatActivity.this, 300));
            photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            text = Ui.text(ChatActivity.this, "", 15, Ui.TEXT, false);
            text.setLinkTextColor(0xFF9CCBFF);
            text.setLongClickable(true);
            meta = Ui.text(ChatActivity.this, "", 11, 0xFFAEB9CC, false);
            meta.setGravity(Gravity.END);
            card.addView(who); card.addView(photo, new LinearLayout.LayoutParams(-2, -2)); card.addView(text); card.addView(meta, new LinearLayout.LayoutParams(-1, -2));
            int max = Math.round(getResources().getDisplayMetrics().widthPixels * 0.80f);
            card.setMinimumWidth(Ui.dp(ChatActivity.this, 80));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            row.addView(card, lp);
            text.setMaxWidth(max - 2 * p);
            photo.setMaxWidth(max - 2 * p);
            return row;
        }
    }
}

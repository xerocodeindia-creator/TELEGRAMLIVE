package com.aisha.team;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** v8.5: choose the look. First the style, then its matching colours, then the animation. Every tap shows at once on this page; Save keeps it. */
public final class SkinActivity extends Activity {
    private ScrollView sv; private LinearLayout list; private boolean saved;
    private int dp(float v) { return Ui.dp(this, v); }

    @Override protected void onCreate(Bundle b) {
        int th = getResources().getIdentifier("GlassTheme", "style", getPackageName()); if (th != 0) setTheme(th);
        Ui.look(true); super.onCreate(b);
        if (b != null) Skin.set(b.getInt("l"), b.getInt("t"), b.getInt("m"));
        paint(0);
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("l", Skin.look); b.putInt("t", Skin.tone); b.putInt("m", Skin.move); }
    @Override protected void onResume() { super.onResume(); Ui.look(true); }
    @Override public void finish() { if (!saved) Skin.undo(); super.finish(); Fx.out(this); }
    private void take(int l, int t, int m) { int y = sv.getScrollY(); Skin.set(l, t, m); paint(y); }

    private void paint(int y) {
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); Skin.page(root, Glass.NAVY);
        getWindow().setStatusBarColor(Looks.PAGE[Skin.look][0]); getWindow().setNavigationBarColor(Looks.PAGE[Skin.look][1]);
        LinearLayout top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL); top.setPadding(dp(16), dp(14), dp(16), dp(8));
        View back = Glass.circle(this, "a_back", Glass.RAISED, Glass.INK, 44); back.setContentDescription("Back"); back.setOnClickListener(v -> finish()); top.addView(back);
        LinearLayout tc = new LinearLayout(this); tc.setOrientation(LinearLayout.VERTICAL); tc.setPadding(dp(12), 0, 0, 0); tc.addView(Ui.text(this, "Make it yours", 21, Glass.INK, true)); tc.addView(Ui.text(this, Looks.NAME[Skin.look] + (Skin.move > 0 ? ", " + Sky.NAME[Skin.move] : "") + "  ·  only on this phone", 13, Glass.INK2, false)); top.addView(tc, new LinearLayout.LayoutParams(0, -2, 1)); root.addView(top);
        sv = new ScrollView(this); sv.setVerticalScrollBarEnabled(false); list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); list.setPadding(dp(16), 0, dp(16), dp(20)); sv.addView(list); root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        head("1.  Style"); LinearLayout r = null;
        for (int i = 0; i < Looks.NAME.length; i++) { final int k = i; if (i % 3 == 0) r = row(); tile(r, i % 3, Looks.NAME[i], i == Skin.look, new Mini(this, i, i == Skin.look ? Skin.tone : 0), 104, "Style " + Looks.NAME[i], v -> take(k, 0, Looks.MOVE[k])); }
        head("2.  Colour"); LinearLayout c = new LinearLayout(this); c.setPadding(dp(10), dp(12), dp(10), dp(12)); c.setBackground(Ui.tile(this, Glass.CARD, Glass.LINE, 20)); list.addView(c, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < 6; i++) {
            final int k = i; boolean on = i == Skin.tone; LinearLayout f = new LinearLayout(this); f.setGravity(Gravity.CENTER); f.setContentDescription("Colour " + (i + 1)); f.setSelected(on); f.setOnClickListener(v -> take(Skin.look, k, Skin.move));
            TextView t = new TextView(this); t.setGravity(Gravity.CENTER); t.setText(on ? "✓" : ""); t.setTextColor(0xFFFFFFFF); t.setTextSize(18); android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setShape(android.graphics.drawable.GradientDrawable.OVAL); g.setColor(Looks.COLOR[Skin.look][i]); g.setStroke(dp(on ? 3 : 1), on ? 0xFFFFFFFF : 0x40FFFFFF); t.setBackground(g);
            f.addView(t, new LinearLayout.LayoutParams(dp(40), dp(40))); c.addView(f, new LinearLayout.LayoutParams(0, dp(48), 1));
        }
        head("3.  Animation");
        for (int i = 0; i < Sky.NAME.length; i++) { final int k = i; if (i % 3 == 0) r = row(); View s = new View(this); s.setBackground(new Sky(this, Skin.look, Skin.tone, i, Glass.NAVY)); s.setClipToOutline(true); s.setOutlineProvider(new android.view.ViewOutlineProvider() { @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(13)); } }); tile(r, i % 3, Sky.NAME[i], i == Skin.move, s, 76, "Animation " + Sky.NAME[i], v -> take(Skin.look, Skin.tone, k)); }
        TextView tip = Ui.text(this, "Only you see this look. The animation uses a little more battery and stands still while the battery saver is on.", 12, Glass.INK2, false); tip.setPadding(dp(4), dp(6), dp(4), 0); list.addView(tip);
        LinearLayout foot = new LinearLayout(this); foot.setPadding(dp(16), dp(10), dp(16), dp(16));
        TextView no = big("Original", Ui.tile(this, 0xFF13203F, 0xFF27407A, 15)), ok = big("Save", Ui.round(Glass.ACCENT, dp(15))); no.setOnClickListener(v -> take(0, 0, 0));
        ok.setOnClickListener(v -> { Skin.save(this); saved = true; Toast.makeText(this, "Saved ✓", Toast.LENGTH_SHORT).show(); finish(); });
        foot.addView(no, new LinearLayout.LayoutParams(0, -2, 1)); LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(0, -2, 1.8f); ol.leftMargin = dp(8); foot.addView(ok, ol); root.addView(foot);
        setContentView(root); final ScrollView s = sv; if (y > 0) s.post(() -> s.scrollTo(0, y));
    }
    private void head(String s) { TextView t = Ui.text(this, s, 17, Glass.INK, true); t.setPadding(dp(2), dp(14), 0, dp(9)); list.addView(t); }
    private LinearLayout row() { LinearLayout r = new LinearLayout(this); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.bottomMargin = dp(9); list.addView(r, l); return r; }
    private TextView big(String s, android.graphics.drawable.Drawable b) { TextView t = Ui.text(this, s, 16, 0xFFFFFFFF, true); t.setGravity(Gravity.CENTER); t.setPadding(dp(8), dp(13), dp(8), dp(12)); t.setBackground(b); return t; }
    private void tile(LinearLayout r, int at, String name, boolean on, View pic, int h, String say, View.OnClickListener go) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(4), dp(4), dp(4), dp(6)); android.graphics.drawable.GradientDrawable g = Ui.tile(this, Glass.CARD, on ? 0xFF5B92FF : Glass.LINE, 17); if (on) g.setStroke(dp(2.5f), Skin.c(0xFF5B92FF)); c.setBackground(g);
        c.addView(pic, new LinearLayout.LayoutParams(-1, dp(h))); TextView t = Ui.text(this, (on ? "✓ " : "") + name, 12, on ? 0xFFFFFFFF : Glass.INK2, true); t.setGravity(Gravity.CENTER); t.setSingleLine(true); t.setPadding(0, dp(5), 0, 0); c.addView(t, new LinearLayout.LayoutParams(-1, -2));
        c.setContentDescription(say); c.setSelected(on); c.setOnClickListener(go); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1); if (at > 0) l.leftMargin = dp(9); r.addView(c, l);
    }

    /** A small drawing of the app in one style. */
    private static final class Mini extends View {
        private final int l, t; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF r = new RectF();
        Mini(Activity a, int l, int t) { super(a); this.l = l; this.t = t; }
        private void box(Canvas c, float x, float y, float w, float h, float o, int color) { p.setShader(null); p.setColor(Skin.map(l, t, color)); r.set(x, y, x + w, y + h); c.drawRoundRect(r, o, o, p); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density, m = 8 * d;
            p.setShader(new LinearGradient(0, 0, 0, h, Looks.PAGE[l][0], Looks.PAGE[l][1], Shader.TileMode.CLAMP)); p.setColor(0xFFFFFFFF); r.set(0, 0, w, h); c.drawRoundRect(r, 13 * d, 13 * d, p);
            box(c, m, m, 13 * d, 13 * d, 7 * d, 0xFF3B82FF); box(c, m + 18 * d, m + 4 * d, w * .3f, 5 * d, 3 * d, 0xFFF5F8FF);
            box(c, m, m + 20 * d, w - 2 * m, 28 * d, 7 * d, 0xFF172036); box(c, m + 6 * d, m + 26 * d, w * .22f, 6 * d, 3 * d, 0xFFF5F8FF); box(c, m + 6 * d, m + 37 * d, w * .4f, 4 * d, 2 * d, 0xFF93A2C2); box(c, w - m - 16 * d, m + 27 * d, 10 * d, 14 * d, 3 * d, 0xFF8DB4FF);
            box(c, m, m + 54 * d, (w - 2 * m - 6 * d) / 2, 15 * d, 6 * d, 0xFF1E2A47); box(c, w / 2 + 3 * d, m + 54 * d, (w - 2 * m - 6 * d) / 2, 15 * d, 6 * d, 0xFF1E2A47); box(c, m, h - m - 13 * d, w - 2 * m, 13 * d, 6 * d, 0xFF2F6BFF);
        }
    }
}

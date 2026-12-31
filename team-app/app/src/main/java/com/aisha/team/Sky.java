package com.aisha.team;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** v8.5: the page background of a look, a soft gradient. v8.6 (1 Jan 2027): it never moves, so it uses no battery. */
final class Sky extends Drawable {
    private final int look; private final Paint p = new Paint();
    Sky(int look) { this.look = look; }
    @Override protected void onBoundsChange(Rect b) { p.setShader(new LinearGradient(0, b.top, 0, b.bottom, Looks.PAGE[look][0], Looks.PAGE[look][1], Shader.TileMode.CLAMP)); }
    @Override public void draw(Canvas c) { c.drawRect(getBounds(), p); }
    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(android.graphics.ColorFilter f) { }
    @Override public int getOpacity() { return android.graphics.PixelFormat.OPAQUE; }
}

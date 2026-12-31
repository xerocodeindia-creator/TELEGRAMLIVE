#!/usr/bin/env python3
"""ASHISH TEAM v8.5: the looks of the app. Writes Looks.java (the table) and the dialog styles of every look. Run it after a change here."""
import colorsys, os
R = os.path.dirname(os.path.abspath(__file__)) + "/../app/src/"
# name, hue of the surfaces, how much colour they have, how light they are, page top, page bottom, animation at first, six matching colours
L = [
 ("Midnight", 222, 1, 1, "060912", "060912", 0, "2F6BFF 7C5CFF 0EA5C6 12A56B F0762E EC4899"),
 ("Pure Black", 220, 0, .75, "000000", "000000", 0, "8E99AB 2F6BFF D9A21B 16A765 E5484D A855F7"),
 ("Ocean", 198, 1.05, 1.1, "03202E", "020A12", 4, "0EA5E9 06B6D4 14B8A6 3B82F6 6366F1 F59E0B"),
 ("Forest", 150, .85, 1.05, "05211A", "030C09", 5, "10B981 65A30D 0D9488 CA8A04 22C55E EA7A2B"),
 ("Royal", 268, 1.05, 1.1, "1B0B36", "090414", 1, "8B5CF6 A855F7 6366F1 EC4899 D9A21B 06B6D4"),
 ("Rose", 336, .9, 1.05, "2B0A1C", "0E040A", 9, "EC4899 F43F5E D946EF F97362 A855F7 D9A21B"),
 ("Ruby", 354, .95, 1, "2A070C", "0D0305", 0, "E5484D F0562E DB2777 D9A21B 8E99AB F97316"),
 ("Sunset", 18, .95, 1.05, "31130A", "0F0604", 6, "F97316 F43F5E F59E0B EC4899 D946EF EAB308"),
 ("Gold", 42, .7, 1, "241A06", "0B0803", 10, "D9A21B B8860B F59E0B C27B3E 8E99AB 16A765"),
 ("Coffee", 27, .6, 1.15, "1F1510", "0C0806", 0, "C27B3E A16207 D97745 7C9A3D 0D9488 E5484D"),
 ("Emerald", 172, .95, 1.05, "04241F", "020D0B", 7, "14B8A6 10B981 06B6D4 0EA5E9 84A514 F59E0B"),
 ("Arctic", 205, .65, 1.6, "16242F", "0A1118", 2, "38A9DB 5B8DEF 14B8A6 8E99AB 7C5CFF F472A0"),
 ("Neon", 288, 1, 1, "1D0628", "07020C", 11, "D946EF EC4899 06B6D4 22C55E 8B5CF6 F0562E"),
 ("Galaxy", 246, 1.05, 1.1, "120F35", "050412", 8, "6366F1 8B5CF6 3B82F6 D946EF 0EA5E9 F59E0B"),
 ("Graphite", 220, .25, 1.7, "1A1C21", "0D0E11", 3, "5B8DEF 8E99AB 14B8A6 F0762E E5484D A855F7"),
]
def lin(v): return v / 12.92 if v <= .04045 else ((v + .055) / 1.055) ** 2.4
def lum(r, g, b): return .2126 * lin(r) + .7152 * lin(g) + .0722 * lin(b)
def rgb(x): return tuple(int(x[i:i + 2], 16) / 255 for i in (0, 2, 4))
def like(h, s, want):
    a, b = 0., 1.
    for _ in range(18):
        m = (a + b) / 2
        if lum(*colorsys.hls_to_rgb(h, m, s)) < want: a = m
        else: b = m
    return "#%02X%02X%02X" % tuple(round(v * 255) for v in colorsys.hls_to_rgb(h, (a + b) / 2, s))
def surface(l, x):
    r = rgb(x); h, li, s = colorsys.rgb_to_hls(*r); return like((l[1] % 360) / 360, min(1, s * l[2]), lum(*r) * l[3])
def accent(x, a):
    h, li, s = colorsys.rgb_to_hls(*rgb(a)); return like(h, s, lum(*rgb(x)))
j = ["package com.aisha.team;", "", "/** Written by team-app/tools/looks.py. Name, hue, colour and light of the surfaces, page top and bottom, first animation, six matching colours. */", "final class Looks {",
     "    static final String[] NAME = { " + ", ".join('"%s"' % l[0] for l in L) + " };",
     "    static final float[][] SURFACE = { " + ", ".join("{ %sf, %sf, %sf }" % (l[1], l[2], l[3]) for l in L) + " };",
     "    static final int[][] PAGE = { " + ", ".join("{ 0xFF%s, 0xFF%s }" % (l[4], l[5]) for l in L) + " };",
     "    static final int[] MOVE = { " + ", ".join(str(l[6]) for l in L) + " };",
     "    static final int[][] COLOR = { " + ",\n        ".join("{ " + ", ".join("0xFF" + c for c in l[7].split()) + " }" for l in L) + " };", "}", ""]
open(R + "main/java/com/aisha/team/Looks.java", "w").write("\n".join(j))
x = ["<resources>", "    <!-- Written by team-app/tools/looks.py: dialogs, switches and text cursors of every look -->"]
for i, l in enumerate(L):
    if i:
        open(R + "aarohi/res/drawable/dialog_look_%d.xml" % i, "w").write('<inset xmlns:android="http://schemas.android.com/apk/res/android" android:insetLeft="18dp" android:insetRight="18dp" android:insetTop="18dp" android:insetBottom="18dp">\n    <shape><solid android:color="%s"/><corners android:radius="24dp"/><stroke android:width="1dp" android:color="%s"/></shape>\n</inset>\n' % (surface(l, "0E1424"), surface(l, "27407A")))
    for k, c in enumerate(l[7].split()):
        if i + k == 0: continue
        a = accent("8DB4FF", c)
        x.append('    <style name="LookDialog_%d_%d" parent="GlassDialog"><item name="android:windowBackground">@drawable/%s</item><item name="android:colorAccent">%s</item></style>' % (i, k, "dialog_look_%d" % i if i else "dialog_glass", a))
        x.append('    <style name="Look_%d_%d" parent=""><item name="android:colorAccent">%s</item><item name="android:alertDialogTheme">@style/LookDialog_%d_%d</item><item name="android:datePickerDialogTheme">@style/LookDialog_%d_%d</item><item name="android:timePickerDialogTheme">@style/LookDialog_%d_%d</item></style>' % (i, k, a, i, k, i, k, i, k))
open(R + "aarohi/res/values/looks.xml", "w").write("\n".join(x + ["</resources>", ""]))

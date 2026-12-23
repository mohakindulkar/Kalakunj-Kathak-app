#!/usr/bin/env python3
"""Draws the launcher icon, the splash animation and the status bar icon: a ring of beads, one full cycle of a taal."""
import math, pathlib
res = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res"
C, R, N = 54, 21.5, 10
SAM, BEAD, THREAD = "#FFB94F", "#FFFFFF", "#7FC9BC"

def circle(x, y, r): return f"M{x-r:.2f},{y:.2f}a{r:.2f},{r:.2f} 0 1,0 {2*r:.2f},0a{r:.2f},{r:.2f} 0 1,0 {-2*r:.2f},0"
def spots(n=N, r=R, c=C): return [(c + r*math.sin(2*math.pi*i/n), c - r*math.cos(2*math.pi*i/n)) for i in range(n)]
def size(i): return 6.4 if i == 0 else 4.1

HEAD = '<?xml version="1.0" encoding="utf-8"?>\n<!-- Written by ci/icons.py -->\n'
def vector(body, w=108, extra=""):
    return f'{HEAD}<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="{w}dp" android:height="{w}dp" android:viewportWidth="{w}" android:viewportHeight="{w}"{extra}>\n{body}</vector>\n'
def path(d, fill=None, stroke=None, width=0, name=None, extra=""):
    a = (f' android:name="{name}"' if name else "") + (f' android:fillColor="{fill}"' if fill else "") + (f' android:strokeColor="{stroke}" android:strokeWidth="{width}"' if stroke else "") + extra
    return f'    <path{a} android:pathData="{d}" />\n'
def write(p, t): (res / p).parent.mkdir(parents=True, exist_ok=True); (res / p).write_text(t)

ring = path(circle(C, C, R), stroke=THREAD, width=1.1)
beads = "".join(path(circle(x, y, size(i)), fill=SAM if i == 0 else BEAD) for i, (x, y) in enumerate(spots()))
write("drawable/ic_launcher_foreground.xml", vector(ring + beads))
write("drawable/ic_launcher_monochrome.xml", vector(path(circle(C, C, R), stroke="#FF000000", width=1.1) + "".join(path(circle(x, y, size(i)), fill="#FF000000") for i, (x, y) in enumerate(spots()))))
write("mipmap-anydpi/ic_launcher.xml", HEAD + '''<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/brand" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
''')
stat = path(circle(12, 12, 7.6), stroke="#FFFFFFFF", width=0.7) + "".join(path(circle(x, y, 2.7 if i == 0 else 1.75), fill="#FFFFFFFF") for i, (x, y) in enumerate(spots(8, 7.6, 12)))
write("drawable/ic_stat_ring.xml", vector(stat, 24))

# Splash: the thread draws itself round and each bead lands as it goes past.
groups = "".join(
    f'    <group android:name="b{i}" android:pivotX="{x:.2f}" android:pivotY="{y:.2f}" android:scaleX="0" android:scaleY="0">\n    {path(circle(x, y, size(i)), fill=SAM if i == 0 else BEAD)}    </group>\n'
    for i, (x, y) in enumerate(spots()))
arc = f"M{C},{C-R}a{R},{R} 0 0,1 0,{2*R}a{R},{R} 0 0,1 0,{-2*R}"
still = vector(path(arc, stroke=THREAD, width=1.1, name="thread", extra=' android:trimPathEnd="0"') + groups)
def anim(prop, a, b, start, ms, interp): return f'            <objectAnimator android:propertyName="{prop}" android:valueFrom="{a}" android:valueTo="{b}" android:valueType="floatType" android:startOffset="{start}" android:duration="{ms}" android:interpolator="@android:anim/{interp}" />\n'
targets = '    <target android:name="thread">\n        <aapt:attr name="android:animation">\n' + anim("trimPathEnd", 0, 1, 40, 520, "linear_interpolator") + "        </aapt:attr>\n    </target>\n"
for i in range(N):
    t = 40 + int(520 * i / N)
    targets += f'    <target android:name="b{i}">\n        <aapt:attr name="android:animation">\n            <set>\n' + anim("scaleX", 0, 1, t, 280, "overshoot_interpolator") + anim("scaleY", 0, 1, t, 280, "overshoot_interpolator") + "            </set>\n        </aapt:attr>\n    </target>\n"
inner = still.split("?>\n", 1)[1].split("-->\n", 1)[1].replace(' xmlns:android="http://schemas.android.com/apk/res/android"', "")
write("drawable/splash_ring.xml", f'{HEAD}<animated-vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt">\n    <aapt:attr name="android:drawable">\n{inner}    </aapt:attr>\n{targets}</animated-vector>\n')
print("icons written")

"""What the emulator scripts share: finding things on screen by their words, tapping them, taking pictures."""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

PKG = "app.avartan"
os.makedirs("shots", exist_ok=True)
problems, count = [], 0

def adb(*a, timeout=60, binary=False):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=timeout)
    return r.stdout if binary else (r.stdout + r.stderr).decode(errors="replace")
def sh(cmd, **k): return adb("shell", cmd, **k)

def shot(name):
    global count
    count += 1
    data = adb("exec-out", "screencap", "-p", binary=True)
    open(f"shots/{count:02d}-{name}.png", "wb").write(data)

def nodes():
    for _ in range(4):
        out = sh("uiautomator dump /sdcard/ui.xml")
        if "dumped" in out:
            try: return list(ET.fromstring(sh("cat /sdcard/ui.xml")).iter("node"))
            except ET.ParseError: pass
        time.sleep(1)
    return []

def find(text, exact=True, tries=6):
    for t in range(tries):
        for n in nodes():
            for v in (n.get("text", ""), n.get("content-desc", "")):
                if (v == text) if exact else (text in v): return n
        time.sleep(0.7)

def tap(text, exact=True, must=True, scroll=0, typing=False):
    """[typing]: the keyboard may be open, so only the upper half of the screen can be scrolled."""
    n = find(text, exact, tries=2 if scroll else 6)
    while n is None and scroll:
        w, h = SIZE
        a, b = (.44, .24) if typing else (.7, .35)
        sh(f"input swipe {w//2} {int(h*a)} {w//2} {int(h*b)} 300"); scroll -= 1
        n = find(text, exact, tries=1)
    if n is None:
        if must: problems.append(f"no '{text}' to tap"); shot("missing-" + re.sub(r"\W+", "-", text)[:24])
        return False
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
    sh(f"input tap {(x1+x2)//2} {(y1+y2)//2}"); time.sleep(0.9)
    return True

def expect(text, exact=False):
    if find(text, exact) is None: problems.append(f"expected to see '{text}'"); shot("expected-" + re.sub(r"\W+", "-", text)[:24])
def first(*texts, tries=4):
    """Whichever of these is on screen."""
    for t in range(tries):
        seen = {n.get("text", "") for n in nodes()}
        for x in texts:
            if x in seen: return x
        time.sleep(0.6)
def tips(name):
    """Follows the guided tour on this page to its end, with a picture of every stop."""
    for n in range(1, 16):
        button = first("Show me", "Next", "Done")
        if button is None: problems.append(f"the {name} tips stopped at {n}"); return
        shot(f"tip-{name}-{n:02d}"); tap(button); time.sleep(0.6)
        if button == "Done": return
    problems.append(f"the {name} tips never end")
def skip_tips():
    # A page with a single tip has nothing to skip, only Done.
    button = first("Skip", "Done")
    if button: tap(button); time.sleep(0.5)
def back(): sh("input keyevent BACK"); time.sleep(0.8)
def notes(): return sh("dumpsys notification --noredact")

def ready():
    """Waits for the emulator as root and learns its screen size."""
    global SIZE
    SIZE = tuple(map(int, re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1]))
    adb("root"); time.sleep(3); adb("wait-for-device")

def finish(api):
    log = sh("logcat -d -b crash,main", timeout=90)
    crashes = re.findall(r"FATAL EXCEPTION.*?(?=\n\S+ \S+ +\d+ +\d+ [A-Z] (?!AndroidRuntime))", log, re.S)
    mine = [c for c in crashes if PKG in c]
    if mine: problems.append("CRASH " + mine[0][:3000])
    anr = re.findall(r"ANR in " + PKG + ".*", log)
    if anr: problems.append(anr[0])
    for p in problems: print(f"::error title=Android {api}::" + p.replace("%", "%25").replace("\n", "%0A"))
    print("problems:", len(problems))
    sys.exit(bool(problems))

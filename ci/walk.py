"""Taps through the release build on an emulator the way a teacher and a student would, and checks
the things only a real phone can show: alarms, notifications, the minified build, no crashes."""
import datetime, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

apk, api = sys.argv[1], int(sys.argv[2])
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

def tap(text, exact=True, must=True, scroll=0):
    n = find(text, exact, tries=2 if scroll else 6)
    while n is None and scroll:
        w, h = SIZE
        sh(f"input swipe {w//2} {int(h*.7)} {w//2} {int(h*.35)} 300"); scroll -= 1
        n = find(text, exact, tries=1)
    if n is None:
        if must: problems.append(f"no '{text}' to tap"); shot("missing-" + re.sub(r"\W+", "-", text)[:24])
        return False
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
    sh(f"input tap {(x1+x2)//2} {(y1+y2)//2}"); time.sleep(0.9)
    return True

def expect(text, exact=False):
    if find(text, exact) is None: problems.append(f"expected to see '{text}'"); shot("expected-" + re.sub(r"\W+", "-", text)[:24])
def back(): sh("input keyevent BACK"); time.sleep(0.8)
def notes(): return sh("dumpsys notification --noredact")

w, h = map(int, re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1]); SIZE = (w, h)
adb("root"); time.sleep(3); adb("wait-for-device")
print(adb("install", "-r", apk, timeout=180))
sh("logcat -c")
sh("settings put global auto_time 0")
if api >= 33: sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")

# A Wednesday, five minutes into the evening class.
wed = datetime.date.today(); wed += datetime.timedelta(days=(2 - wed.weekday()) % 7)
sh(f"date {wed:%m%d}1835{wed:%Y}.00")
sh(f"pm grant {PKG} android.permission.CAMERA")

# With animations on, exactly as a new user sees it.
sh(f"am start -n {PKG}/.MainActivity"); time.sleep(0.45); shot("splash"); time.sleep(3); shot("welcome")
sh("settings put global animator_duration_scale 0"); sh(f"am force-stop {PKG}")
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(2)

# Teacher
tap("I teach"); shot("teacher-tour")
tap("Look around a sample class first"); shot("today")
tap("Take attendance"); tap("Scan"); time.sleep(3); shot("scan"); back()
tap("Swara"); shot("roll")
tap("Save: ", exact=False); expect("Attendance saved"); shot("roll-saved")
if api >= 33:
    sh("cmd statusbar expand-notifications"); time.sleep(1.5); shot("live-update"); sh("cmd statusbar collapse"); time.sleep(1)
if "8 of 9 here" not in notes(): problems.append("no live notification for the class")
back()
for tab in ("Students", "Fees", "Notices", "Study"): tap(tab); shot(tab.lower())
tap("Students"); tap("Gauri Bhosale", scroll=6); shot("student-page")
tap("Record a payment"); tap("Save ₹", exact=False); expect("Share the receipt"); shot("receipt")
tap("Share the receipt"); time.sleep(2); shot("share-sheet"); back()
pdf = adb("shell", f"cat /data/data/{PKG}/cache/receipts/*.pdf", binary=True)
if not pdf.startswith(b"%PDF-"): problems.append(f"no receipt PDF: {pdf[:200]}")
back(); back()
tap("Settings"); shot("settings")
tap("Check for updates"); time.sleep(4); shot("update-check")
tap("See what students see"); time.sleep(1.5)

# Student
expect("Namaste, Aarohi"); shot("student-home")
tap("Show my pass"); shot("pass"); back()
tap("Fees"); shot("student-fees")
tap("Pay now"); shot("pay")
tap("Credit or debit card", scroll=4); shot("test-checkout"); back()
back()

# The promise that matters: a reminder every day until it's paid. Move the clock and wait for real alarms.
now = datetime.datetime.strptime(sh("date +%Y-%m-%d").strip(), "%Y-%m-%d")
first = (now.replace(day=1) + datetime.timedelta(days=32)).replace(day=8)
def reminded(day):
    """Whether today's reminder is up: yesterday's may still be in the shade, so its own time is what counts."""
    for note in notes().split("NotificationRecord(")[1:]:
        if PKG in note[:200] and "is still due" in note:
            at = re.search(r"m(?:Update|Creation)TimeMs=(\d+)", note)
            if at and datetime.datetime.fromtimestamp(int(at[1]) / 1000, datetime.timezone.utc).date() == day.date(): return True
    return False
for d in (0, 1):
    day = first + datetime.timedelta(days=d)
    sh(f"date {day:%m%d}0958{day:%Y}.00"); sh("am broadcast -a android.intent.action.TIME_SET >/dev/null")
    time.sleep(3); sh("input keyevent HOME")
    if reminded(day): problems.append("the reminder came before its time")
    seen = False
    for i in range(18):
        time.sleep(10)
        if reminded(day): seen = True; break
        # Idle emulators batch inexact alarms; a phone in use gets there on its own within minutes.
        if i == 6: sh(f"date {day:%m%d}1018{day:%Y}.00")
    print(day.date(), "fee reminder:", seen, sh("date").strip())
    if not seen: problems.append(f"no fee reminder on {day.date()}: " + sh(f"dumpsys alarm | grep -A6 {PKG} | head -30"))
    if d == 0: sh("cmd statusbar expand-notifications"); time.sleep(1.5); shot("reminder"); sh("cmd statusbar collapse")
    sh(f"am start -n {PKG}/.MainActivity --es dest home >/dev/null"); time.sleep(1.5)

# Reboot-free way to prove boot rescheduling doesn't crash.
sh(f"am broadcast -a android.intent.action.MY_PACKAGE_REPLACED -n {PKG}/.notify.AlarmReceiver")
sh("cmd uimode night yes"); time.sleep(2); shot("student-dark")
if api >= 33:
    sh(f"cmd locale set-app-locales {PKG} --locales mr"); time.sleep(2.5); shot("student-marathi")
else:
    tap("Settings"); tap("मराठी", scroll=6); time.sleep(2.5); expect("सेटिंग"); shot("settings-marathi")

log = sh("logcat -d -b crash,main", timeout=90)
crashes = re.findall(r"FATAL EXCEPTION.*?(?=\n\S+ \S+ +\d+ +\d+ [A-Z] (?!AndroidRuntime))", log, re.S)
mine = [c for c in crashes if PKG in c]
if mine: problems.append("CRASH " + mine[0][:3000])
anr = re.findall(r"ANR in " + PKG + ".*", log)
if anr: problems.append(anr[0])
for p in problems: print(f"::error title=Android {api}::" + p.replace("%", "%25").replace("\n", "%0A"))
print("problems:", len(problems))
sys.exit(bool(problems))

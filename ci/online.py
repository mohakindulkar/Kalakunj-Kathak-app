"""The whole loop on a real Android: the release build on the emulator, the real server and a pretend
Razorpay on this computer, and server/test/partner.js playing the phone at the other end.

    online.py <signed.apk> <android api> teacher|student

Needs `node server/test/local.js` running.

    AVARTAN_SERVER=https://... online.py <signed.apk> <android api> real

Does the teacher's half with the release build and the server that is really online, as far as it
goes without money, and takes the class off again."""
import datetime, json, re, secrets, subprocess, sys, time
import phone
from phone import *

apk, api, part = sys.argv[1], int(sys.argv[2]), sys.argv[3]
FILES = f"/data/data/{PKG}/files/class"
SYNC_JOB = 71
SOAK = 0  # Raise this to repeat the first claim from a new install, when hunting something rare.

def partner(*a):
    r = subprocess.run(["node", "server/test/partner.js", *a], capture_output=True, text=True, timeout=40)
    if r.returncode: problems.append(f"partner {a[0]}: {r.stderr[-600:]}")
    return r.stdout.strip()

def pull(name): return json.loads(sh(f"cat {FILES}/{name}"))
def put(name, value):
    open(name, "w").write(json.dumps(value, ensure_ascii=False))
    owner = sh(f"stat -c %u {FILES}").strip()
    adb("push", name, f"/data/local/tmp/{name}")
    sh(f"cp /data/local/tmp/{name} {FILES}/{name}; chown {owner}:{owner} {FILES}/{name}; chmod 600 {FILES}/{name}; restorecon {FILES}/{name}; rm -f {FILES}/{name}.yesterday")

def start(): sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(3)

def wait(what, look, seconds=25):
    for _ in range(seconds):
        found = look()
        if found: return found
        time.sleep(1)
    problems.append(f"never happened: {what}")

def background_sync():
    """What Android does by itself every quarter of an hour while the app is closed."""
    print(sh(f"cmd jobscheduler run -f {PKG} {SYNC_JOB}").strip())

def push():
    """What Google's services do when the server says "look now"."""
    print(sh(f"am broadcast -a com.google.android.c2dm.intent.RECEIVE -n {PKG}/com.google.firebase.iid.FirebaseInstanceIdReceiver "
             f"--es from /topics/test --es google.message_id {int(time.time() * 1000)} --es do sync").strip())

def shade(name):
    sh("cmd statusbar expand-notifications"); find("Avartan", tries=4); shot(name)

def middle(n):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds"))); return (x1 + x2) // 2, (y1 + y2) // 2

def unfold(words):
    """Opens a folded notification by its own arrow: tapping the words would open the app."""
    n = find(words, exact=False, tries=3)
    arrows = [a for a in nodes() if a.get("content-desc") == "Expand"]
    if n is None or not arrows: return
    x, y = middle(min(arrows, key=lambda a: abs(middle(a)[1] - middle(n)[1]))); sh(f"input tap {x} {y}"); time.sleep(1.2)

def evidence(reference):
    """When a claim did not show up: how far did it get?"""
    d, o = pull("class.json"), sh(f"ls {FILES}; cat {FILES}/online*.json")
    print("in the register:", [p for p in d["payments"] if p.get("reference") == reference])
    print("on the server:", partner("events", d["room"])[:1500])
    print("the phone's notes:", o[-900:])
    print("process:", sh(f"pidof {PKG}").strip(), "allowed:", re.findall(r"POST_NOTIFICATIONS.*", sh(f"dumpsys package {PKG}"))[:3])
    print(sh(f"dumpsys jobscheduler {PKG}")[-2500:])
    print(sh(f"logcat -d -v time | grep -i 'avartan\\|JobScheduler\\|NotificationService\\|lowmemory\\|lmkd' | tail -60"))

def fresh(role):
    """Installs the app and takes its sample class to make a real one of."""
    sh(f"pm clear {PKG}"); time.sleep(1)
    if api >= 33: sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    start(); tap(role); tap("Look around a sample class first"); time.sleep(2)
    sh(f"am force-stop {PKG}"); time.sleep(1)
    d = pull("sample.json"); d["institute"].update(sample=False, upiId="example@upi", phone="")
    return d

def seed(role, book, data, student):
    put({"Mine": "class.json", "Joined": "joined.json"}[book], data)
    put("prefs.json", dict(role=role, book=book, studentId=student["id"], tips=False, askedNotifications=True))
    start()

def first_claim(reference):
    """A new teacher's class goes online, and the first family says that they paid."""
    d = fresh("I teach")
    # Someone who has not paid this month.
    paid = {p["studentId"] for p in d["payments"] if p["date"][:7] == f"{datetime.date.today():%Y-%m}"}
    # The sample's secrets are the same everywhere, and two emulators may be on the real server at once.
    for x in d["students"]: x["secret"] = secrets.token_hex(8)
    s = next(x for x in d["students"] if x["id"] not in paid); who = f"{s['id']}:{s['secret']}"
    d["payments"] = [p for p in d["payments"] if p.get("status") != "Claimed"]
    seed("Teacher", "Mine", d, s)
    got = wait("the class reaches the server", lambda: "institute" in partner("look", who))
    shot("teacher-home"); sh("input keyevent HOME"); time.sleep(1)

    partner("claim", who, "1500", reference)
    background_sync()
    if not wait("a notification that they say they paid", lambda: f"{s['name']} says they paid ₹1,500" in notes(), 15): evidence(reference)
    return who, s

def teacher():
    for n in range(SOAK): first_claim(f"SOAK {n}")
    who, s = first_claim("UTR 42")
    shade("says-paid")
    if first("Money came in", "MONEY CAME IN") is None: unfold(f"{s['name']} says they paid"); shot("unfolded")
    if tap("MONEY CAME IN" if api < 28 and find("MONEY CAME IN", tries=1) is not None else "Money came in"):
        done = wait("the receipt on the family's phone", lambda: [p for p in json.loads(partner("look", who))["data"]["payments"] if p.get("reference") == "UTR 42" and p.get("receipt")], 40)
        print("receipt", done and done[0]["receipt"])
    sh("cmd statusbar collapse")

    start(); tap("Settings"); tap("Getting paid", scroll=4); shot("razorpay")
    for label, text in (("Key ID", "rzp_live_goodkey123"), ("Key secret", "livesecret123")):
        tap(label, scroll=9, typing=True); sh(f"input text {text}"); time.sleep(1)
        # Whatever a button or the keyboard covers is not in this list, so this sees what a person would.
        expect(text); shot("typing-" + label.split()[1].lower())
    tap("Connect Razorpay", scroll=6, typing=True); time.sleep(3)
    sh("input swipe 500 500 500 1700 200"); expect("Connected", exact=True); shot("razorpay-connected")
    sh("input keyevent HOME"); time.sleep(1)

    print(partner("pay", who, "1500"))
    sh(f"am kill {PKG}")
    push()
    wait("a notification that they paid online", lambda: f"{s['name']} paid ₹1,500" in notes())
    shade("paid-online"); sh("cmd statusbar collapse")
    start(); sh("input keyevent BACK"); time.sleep(1); shot("after")
    now = pull("class.json")
    if sum(p.get("mode") == "Online" for p in now["payments"]) != 1: problems.append("the online payment is not in the register")

def student():
    d = fresh("I learn")
    s = next(x for x in d["students"] if x["id"] == "s-aarohi"); who = f"{s['id']}:{s['secret']}"; room = "r" * 43
    d["students"] = [s]; d["payments"] = [p for p in d["payments"] if p["studentId"] == s["id"]]; d["notices"] = []
    news = json.loads(json.dumps(d))
    news["notices"] = [dict(id="fresh", title="Costume trial on Sunday", body="Bring your ghungroo.", kind="Event", postedAt=int(time.time() * 1000) + 1000)]
    open("news.json", "w").write(json.dumps(news))
    seed("Student", "Joined", d, s); sh("input keyevent HOME"); time.sleep(1)

    if partner("teach", room, who, "news.json") != "live": problems.append("the pretend teacher could not connect Razorpay")
    background_sync()
    wait("the notice on the family's phone", lambda: "Costume trial on Sunday" in notes())
    shade("notice"); sh("cmd statusbar collapse")

    start(); shot("student-home"); tap("Up to date", exact=False, scroll=8)
    for _ in range(4): sh("input swipe 500 700 500 2000 200")
    tap("Pay now", scroll=2); time.sleep(1); shot("pay-online")
    # Chrome's own welcome pages are not what is being tested.
    sh("echo 'chrome --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line; am set-debug-app --persistent com.android.chrome")
    tap("Pay ₹", exact=False); time.sleep(5)
    # This emulator has two browsers and no favourite, so Android asks.
    if first("Open with", tries=1): tap("Chrome"); tap("JUST ONCE", must=False)
    time.sleep(4); shot("payment-page")
    if tap("Pay now", must=False):
        time.sleep(4); shot("paid-page")
        if not tap("Back to Avartan", must=False): sh("input keyevent BACK"); time.sleep(1); start()
    else:
        print("The browser's page can't be read here, so the partner presses Pay"); problems.append("could not press Pay on the page")
        partner("pay", who, "1500"); start()
    time.sleep(4); expect("Receipt"); shot("receipt")
    if not [e for e in json.loads(partner("events", room) or "[]") if e["kind"] == "paid"]: problems.append("the teacher would not hear of it")

def real():
    try:
        who, s = first_claim("REAL 42")
        shade("says-paid"); sh("cmd statusbar collapse")
        start(); tap("Settings"); tap("Getting paid", scroll=4)
        for label, text in (("Key ID", "rzp_test_notarealkey1"), ("Key secret", "notarealsecret1")):
            tap(label, scroll=9, typing=True); sh(f"input text {text}"); time.sleep(1)
        tap("Connect Razorpay", scroll=6, typing=True); time.sleep(5)
        w, h = phone.SIZE  # Only known once the emulator is ready.
        for _ in range(3): sh(f"input swipe {w//2} {int(h*.44)} {w//2} {int(h*.2)} 300"); time.sleep(0.5)
        expect("Razorpay did not accept these"); shot("razorpay-says-no")
        sh(f"am force-stop {PKG}"); start(); tap("Settings"); tap("Reminders", scroll=3); tap("Keep them up to date", scroll=5); shot("stop"); tap("Stop")
        wait("the class is taken off the server", lambda: "not-connected" in partner("look", who)); shot("stopped")
    finally:
        # Whatever went wrong above, no made-up class stays on the real server. 401: it was gone already.
        print("clearing up:", partner("leave", pull("class.json")["room"]))

ready()
print(adb("install", "-r", apk, timeout=180))
for port in (8787, 8788): adb("reverse", f"tcp:{port}", f"tcp:{port}")
sh("logcat -c; settings put global animator_duration_scale 0; settings put system notification_cooldown_enabled 0")
{"teacher": teacher, "student": student, "real": real}[part]()
finish(api)

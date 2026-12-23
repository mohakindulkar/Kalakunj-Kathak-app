"""Taps through the release build on an emulator the way a teacher and a student would, and checks
the things only a real phone can show: alarms, notifications, the minified build, no crashes."""
import datetime, re, sys, time
from phone import *

apk, api = sys.argv[1], int(sys.argv[2])
ready()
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

finish(api)

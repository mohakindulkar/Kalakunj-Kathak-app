"""The update button, for real: installs the previous signed release, lets it find the newest one in
the repository and install it, and checks the class is still there afterwards."""
import json, re, sys, time
from phone import *

old, api = sys.argv[1], int(sys.argv[2])
want = json.load(open("dist/version.json"))["versionName"]
def installed():
    # Android 8 adds a complaint of its own when the reader stops early.
    m = re.search(r"versionName=(\S+)", sh(f"dumpsys package {PKG}")); return m[1] if m else None

def opening(version):
    """How long a cold start takes once Android has prepared the app, as it does overnight. The middle of nine."""
    print(sh(f"cmd package compile -m speed-profile -f {PKG}").strip())
    times = []
    for _ in range(9):
        sh(f"am force-stop {PKG}"); time.sleep(0.7)
        times.append(int(re.search(r"TotalTime: (\d+)", sh(f"am start -W -n {PKG}/.MainActivity"))[1])); time.sleep(0.8)
    print(f"::notice title=Android {api}::{version} opens in {sorted(times)[4]} ms {sorted(times)}")

ready()
print(adb("install", "-r", old, timeout=180))
before = installed()
print("from", before, "to", want)
if before == want: problems.append("nothing to update: the old APK is already the newest")
if api >= 33: sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
sh(f"appops set {PKG} REQUEST_INSTALL_PACKAGES allow")
sh("settings put global animator_duration_scale 0"); sh("logcat -c")
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(2)
tap("I teach"); tap("Look around a sample class first")
skip_tips()
# The app looks for an update each time it opens. The first time here is seconds after the phone itself
# started, when it may not be online yet, so this asks of an ordinary opening.
opening(before)
expect(f"Version {want} is ready", exact=True); shot("offered")
tap("Settings"); skip_tips(); shot("update-card"); tap("Update now", scroll=1)
for _ in range(30):
    if installed() == want: break
    # Android asks once more, in its own words, which differ between versions.
    n = next((n for n in nodes() if n.get("package", "").endswith("packageinstaller") and n.get("text", "").upper() in ("UPDATE", "INSTALL")), None)
    if n is not None:
        shot("android-asks")
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds"))); sh(f"input tap {(x1+x2)//2} {(y1+y2)//2}")
    time.sleep(2)
after = installed()
print("now", after)
if after != want: problems.append(f"still on {after}, not {want}"); shot("stuck")
time.sleep(2); sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(2)
skip_tips()  # New in this version for someone who has just updated.
expect("Kalakunj Kathak Kendra", exact=True); shot("after")
opening(after)
tap("Settings"); skip_tips(); tap("Check for updates", scroll=4); time.sleep(4); expect(f"Avartan {want} is the latest"); shot("up-to-date")
finish(api)

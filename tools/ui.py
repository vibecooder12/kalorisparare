"""Helpers for driving the app on an emulator from a script: find text on the screen, tap it, type, take screenshots.

    import sys; sys.path.insert(0, "tools")
    from ui import *
    start(locale="sv-SE", clear=True)
    tap("Sätt mål"); fill("Födelseår", "1986"); shot("goal")

They talk to the device named in ANDROID_SERIAL, which tools/emulator.sh sets, and refuse to run without it so
that a script can never reach another phone by accident. Screenshots go to the folder in SHOTS (default: the
current folder). Texts are matched against what a screen reader would be given, so they also tell whether that is
right.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APP = "com.kalorisparare.app"
if not os.environ.get("ANDROID_SERIAL"):
    sys.exit("ui.py: ANDROID_SERIAL is not set. Run the script through tools/emulator.sh run.")


def adb(*args, binary=False):
    out = subprocess.run(["adb", *args], capture_output=True, timeout=60).stdout
    return out if binary else out.decode(errors="replace")


def sh(*args):
    """Runs a command on the device."""
    return adb("shell", *args)


def install(apk):
    """Installs an APK the way an update does: over the app, keeping its data.

    The app is closed first: Android 17 restarts an app that is updated while it is on the screen, which gets in
    the way of a script that starts it too. Afterwards the phone is told to write everything to storage, because
    a power_cut() soon after an update can otherwise cost the phone the whole app, which says nothing about the app.
    """
    sh("input", "keyevent", "3")
    sh("am", "force-stop", APP)
    out = adb("install", "-r", apk)
    if "Success" not in out:
        sys.exit(f"ui.py: {apk} could not be installed: {out.strip()}")
    sh("sync")


def top_activity():
    """The activity on the screen, like com.kalorisparare.app/.MainActivity, or "" while the system is switching."""
    for line in sh("dumpsys", "activity", "activities").splitlines():
        if "topResumedActivity" in line:
            found = re.search(r"\S+/\S+", line.split("=", 1)[-1])
            return found.group(0) if found else ""
    return ""


def start(locale=None, night=None, clear=False):
    """Opens the app. Optionally with its data wiped, in a language ("sv-SE", "en-GB") and in dark or light mode."""
    if clear:
        sh("am", "force-stop", APP)
        sh("pm", "clear", APP)
    if locale:
        sh("cmd", "locale", "set-app-locales", APP, "--locales", locale)
    if night is not None:
        sh("cmd", "uimode", "night", "yes" if night else "no")
    # More than one try: right after an install or a restart of the phone, the system can still be moving things.
    seen = []
    for _ in range(5):
        sh("monkey", "-p", APP, "-c", "android.intent.category.LAUNCHER", "1")
        time.sleep(2)
        seen.append(top_activity())
        if seen[-1].startswith(APP + "/"):
            return
    sys.exit(f"ui.py: the app does not come to the front. On top instead: {seen}. Crash log:\n"
             + adb("logcat", "-d", "-b", "crash")[-3000:])


def nodes():
    """Everything on the screen, as the accessibility tree has it."""
    for _ in range(5):
        out = adb("exec-out", "uiautomator dump /dev/tty")
        first, last = out.find("<?xml"), out.rfind("</hierarchy>")
        if first >= 0 and last > 0:
            return list(ET.fromstring(out[first:last + 12]).iter("node"))
        time.sleep(0.5)
    sys.exit("ui.py: the screen could not be read")


def texts():
    """The texts and descriptions on the screen, top to bottom."""
    return [n.get("text") or n.get("content-desc") for n in nodes() if n.get("text") or n.get("content-desc")]


def find(text, index=0):
    """The node with exactly this text or description, or None. A negative index counts from the end."""
    matches = [n for n in nodes() if text in (n.get("text"), n.get("content-desc"))]
    try:
        return matches[index]
    except IndexError:
        return None


def wait_for(text, seconds=10):
    """Waits until the text is on the screen. Stops the script if it never shows up."""
    end = time.time() + seconds
    while time.time() < end:
        if find(text) is not None:
            return
        time.sleep(0.3)
    sys.exit(f"ui.py: waited {seconds} s for {text!r}; on screen: {texts()}")


def center(node):
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
    return (left + right) // 2, (top + bottom) // 2


def tap(text, index=0):
    """Taps the text. Stops the script, listing what is on the screen, if it is not there."""
    for _ in range(6):
        node = find(text, index)
        if node is not None:
            x, y = center(node)
            sh("input", "tap", str(x), str(y))
            time.sleep(0.6)
            return
        time.sleep(0.5)
    sys.exit(f"ui.py: nothing to tap with the text {text!r}; on screen: {texts()}")


def type_text(value):
    """Types into the focused field. Only ASCII gets through; use Swedish letters via start values instead."""
    sh("input", "text", value.replace(" ", "%s"))
    time.sleep(0.3)


def fill(label, value, erase=0, index=0):
    """Taps the field with this label (or current content) and types. With `erase`, what the field holds goes first."""
    tap(label, index)
    if not erase:
        sh("input", "keyevent", "123")  # to the end of what is there
        type_text(value)
        return
    # What the field holds is read, deleted from its end and typed again, until the field shows the value. Counting
    # on the keys alone went wrong on a busy computer, and selecting everything with Ctrl+A sometimes selected nothing.
    seen = []
    for _ in range(4):
        held = focused_text()
        seen.append(held)
        if held == value:
            return
        if held:
            # Backwards and forwards from the cursor, as many times as the field has letters: the key that moves
            # to the end is not always honoured, and then deleting backwards alone leaves what is right of the
            # cursor (100 became 1800).
            sh("input", "keyevent", *["67"] * len(held))
            sh("input", "keyevent", *["112"] * len(held))
        type_text(value)
    if focused_text() == value:
        return
    sys.exit(f"ui.py: the field {label!r} does not show {value!r} after typing, it held {seen}; on screen: {texts()}")


def focused_text():
    """What the text field with the cursor holds. Empty if no field has it."""
    for node in nodes():
        if node.get("focused") == "true" and "EditText" in (node.get("class") or ""):
            return node.get("text") or ""
    return ""

def back():
    sh("input", "keyevent", "4")
    time.sleep(0.5)


def swipe(up=True):
    """Scrolls the screen: content moves up by default."""
    sh("input", "swipe", "540", "1700" if up else "700", "540", "700" if up else "1700", "300")
    time.sleep(0.6)


def shot(name):
    """Saves a screenshot as NAME.png."""
    folder = os.environ.get("SHOTS", ".")
    os.makedirs(folder, exist_ok=True)
    with open(os.path.join(folder, f"{name}.png"), "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))


def root():
    """Lets the script act as root on the emulator. It lasts until the phone restarts."""
    adb("root")
    for _ in range(30):
        time.sleep(0.5)
        if sh("id", "-u").strip() == "0":
            return
    sys.exit("ui.py: adb could not become root on this device")


def power_cut():
    """Restarts the phone at once, as if the battery had died: whatever the app has not forced to storage is lost.

    Call it directly after the tap that saves, with nothing in between, and call root() before that tap: a few
    seconds after a save the phone has written most things down by itself, and the test would pass for the wrong
    reason. Then open the app again and look. Tried on this app: with Room's default journal mode the entry is
    gone every time, with TRUNCATE it is there.
    """
    if sh("id", "-u").strip() != "0":
        sys.exit("ui.py: call root() before the step that power_cut() should interrupt")
    before = float(sh("cat", "/proc/uptime").split()[0])
    subprocess.run(["adb", "shell", "echo b > /proc/sysrq-trigger"], capture_output=True, timeout=20)
    time.sleep(5)
    for _ in range(180):
        if sh("getprop", "sys.boot_completed").strip() == "1" and "package:" in sh("pm", "path", "android"):
            break
        time.sleep(1)
    else:
        sys.exit("ui.py: the phone did not come back after the power cut")
    if float(sh("cat", "/proc/uptime").split()[0]) >= before:
        sys.exit("ui.py: the phone did not restart")
    if "package:" not in sh("pm", "path", APP):
        sys.exit("ui.py: the phone lost the app itself in the power cut, because it was installed moments before. "
                 "Install with install(), which makes the phone write it down first.")
    for scale in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh("settings", "put", "global", scale, "0")

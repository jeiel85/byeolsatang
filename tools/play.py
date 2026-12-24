"""Plays the game by touch on a 1080x2400 phone emulator and keeps screenshots.

python tools/play.py <debug apk> <re-signed release apk> <output folder>
The moves made are read back from the app's own save, so a touch that only looks right does not pass.
What lies on every cell of the tray is read from what the game tells a screen reader, and which changes make a line is worked out here again.
"""
import re, subprocess, sys, time
from pathlib import Path

DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3])
PKG = "com.jeiel85.byeolsatang.debug"; D = 2.625
OUT.mkdir(parents=True, exist_ok=True)

def adb(*a, raw=False, wait=240):
    # A command the emulator never answers is named at once, instead of holding the whole run until its time is up.
    try: r = subprocess.run(["adb", *a], capture_output=True, check=True, timeout=wait).stdout
    except subprocess.TimeoutExpired: print(f"FAILED adb {' '.join(a)[:90]} gave no answer in {wait} s", flush=True); raise
    return r if raw else r.decode("utf-8", "replace")
def sh(c): return adb("shell", c)
def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); print("shot", name, flush=True)
def save(): return sh(f"run-as {PKG} cat shared_prefs/play.xml 2>/dev/null || true")
def steps(): m = re.search(r'name="log">([^<]*)<', save()); return [s for s in (m[1] if m else "").split(",") if s]
def number(): m = re.search(r'name="jar" value="(\d+)"', save()); return int(m[1]) if m else 1
def screen(tries=3):
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml 2>/dev/null; rm -f /data/local/tmp/u.xml")
    # Another app of the emulator that hangs puts its dialog over the game: it is told to wait, and the screen is read again.
    m = re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if not m or not tries: return xml
    x0, y0, x1, y1 = map(int, m.groups()); sh(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}"); time.sleep(1)
    return screen(tries - 1)
def drag(a, b, ms=260): sh(f"input swipe {int(a[0])} {int(a[1])} {int(b[0])} {int(b[1])} {ms}"); time.sleep(.5)
def tap(p): sh(f"input tap {int(p[0])} {int(p[1])}"); time.sleep(.7)
def check(ok, what, seconds=6):
    """ok may be a function: it is then asked again for a few seconds. The game writes its save a moment after the screen shows the change,
    and on a slow emulator that moment can outlast the pause after a tap."""
    if callable(ok):
        end = time.time() + seconds; good = ok()
        while not good and time.time() < end: time.sleep(.5); good = ok()
        ok = good
    print("ok" if ok else "FAILED", what, flush=True)
    if not ok: shot("failed"); raise SystemExit(what)
def wait(f, seconds=4):
    """What f gives, asked again for a few seconds while it gives nothing: the save and the screen reader's tree both lag a little behind a touch."""
    end = time.time() + seconds; v = f()
    while not v and time.time() < end: time.sleep(.5); v = f()
    return v
def press(p, done, what, seconds=8):
    """Taps p and waits for done. The emulator now and then loses a tap while the game is still warming up: it is then tapped once more, and that is said."""
    tap(p)
    if not wait(done, seconds): print("a second tap for:", what, flush=True); tap(p)
    check(done, what, seconds)
BULB = "하나 옮겨 주기"; W = 1080; bar, gap = 60 * D, 20 * D; top, low = 128, 63
def measure(xml):
    """Where things are is taken from the game's own screen: the bars of the emulator are not always there, and then everything lies a little lower."""
    global top, low, H, bulb, again
    b = re.search(rf'content-desc="{BULB}"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml); t = re.search(r'text="\d+번째 [^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if b and t and abs((int(b[1]) + int(b[3])) / 2 - (W - 40 * D)) < 4:
        low = round(2400 - 30 * D - (int(b[2]) + int(b[4])) / 2); top = round((int(t[2]) + int(t[4])) / 2 - 30 * D)
    H = 2400 - top - low; bulb = (W - 16 * D - 24 * D, 2400 - low - 30 * D); again = (bulb[0] - 48 * D, bulb[1])
    print("bars", top, low, flush=True)
def start(n=None):
    sh(f"am force-stop {PKG}")
    if n:
        xml = f'<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><int name="jar" value="{n}" /></map>'
        subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'mkdir -p shared_prefs; cat > shared_prefs/play.xml'"], input=xml.encode(), check=True)
    sh(f"am start -W -n {PKG}/com.jeiel85.byeolsatang.ui.MainActivity"); began = time.time()
    while "번째 병" not in screen():
        if time.time() - began > 40: check(False, "the game came up")
    time.sleep(1); measure(screen())

adb("install", "-r", DEBUG)
sh("settings put global hide_error_dialogs 1")  # dialogs about other apps of the emulator would cover the game
sh("cmd overlay enable com.android.internal.systemui.navbar.gestural || true"); time.sleep(3)
def settle(limit=90):
    """For a minute or so after the emulator says it is up it is still busy starting its own apps, and a touch or a save can then come seconds late.
    The game is started once the processors are mostly idle; after `limit` seconds it is started anyway. How idle they were is said either way."""
    def idle():
        try: a = [int(v) for v in sh("head -1 /proc/stat").split()[1:9]]; time.sleep(2); b = [int(v) for v in sh("head -1 /proc/stat").split()[1:9]]
        except (ValueError, subprocess.CalledProcessError): return None
        d = [y - x for x, y in zip(a, b)]; return d[3] / max(1, sum(d))
    began = time.time(); share = idle()
    while share is not None and share < .6 and time.time() - began < limit: time.sleep(3); share = idle()
    print("how busy the emulator is could not be read" if share is None else f"the emulator was {share:.0%} idle after {time.time() - began:.0f} s", flush=True)
settle(); start()

KINDS = ["분홍", "노랑", "초록", "빨강", "보라", "파랑"]
def tray(xml=None):
    """The sweets on the tray as (column, row) -> (middle, kind, sparkling), and how many cells wide and tall the tray is."""
    xml = xml or screen(); cells = {}
    for m in re.finditer(r'content-desc="(\d+)행 (\d+)열 (분홍|노랑|초록|빨강|보라|파랑)([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
        cells[(int(m[2]) - 1, int(m[1]) - 1)] = (((int(m[5]) + int(m[7])) / 2, (int(m[6]) + int(m[8])) / 2), KINDS.index(m[3]), "반짝" in m[4])
    if not cells: check(False, "the tray tells a screen reader what lies where")
    return cells, 1 + max(x for x, _ in cells), 1 + max(y for _, y in cells)
def kinds(cells): return {p: v[1] for p, v in cells.items()}
def lined(k): return any(k.get((x + 1, y)) == v == k.get((x + 2, y)) or k.get((x, y + 1)) == v == k.get((x, y + 2)) for (x, y), v in k.items())
def changes(cells):
    """Every two sweets side by side, as (whether changing them makes a line, one, the other)."""
    k = kinds(cells); out = []
    for (x, y) in sorted(k):
        for q in ((x + 1, y), (x, y + 1)):
            if q in k: after = dict(k); after[(x, y)], after[q] = k[q], k[(x, y)]; out.append((lined(after), (x, y), q))
    return out
def wanted(xml=None): return {m[1]: (int(m[3]), int(m[2])) for m in re.finditer(r'content-desc="병에 담을 (분홍|노랑|초록|빨강|보라|파랑)[^"]*? (\d+)개 중 (\d+)개"', xml or screen())}

shot("1-start")
cells, wide, tall = tray(); first = kinds(cells)
check((wide, tall) == (6, 7) and len(cells) == 42, f"the first tray is {wide} by {tall} and tells of {len(cells)} sweets")
check(not lined(first) and len(set(first.values())) == 4, "four kinds lie on it, and no three of a kind in a line")
def full(xml=None):
    """Whether the jar is full. It can be a few seconds before the screen has shown the last sweets falling and says so: there is then no move left to make,
    so the numbers on the jar are read as well."""
    xml = xml or screen(); asked = wanted(xml)
    return "다음 병으로" in xml or bool(asked and all(got >= of for got, of in asked.values()))
goal = wanted(); check(len(goal) == 1 and list(goal.values()) == [(0, 17)], f"the jar asks for seventeen of one kind ({goal})")
good = [m for m in changes(cells) if m[0]]; idle = [m for m in changes(cells) if not m[0]]
check(bool(good) and bool(idle), f"{len(good)} changes would make a line and {len(idle)} would not")
def cell(p): return p[1] * wide + p[0]
# A sweet pushed toward the one beside it changes places with it, but only when that makes a line.
_, a, b = idle[0]; drag(cells[a][0], cells[b][0], 300); time.sleep(1.5)
check(steps() == [], "two sweets that make no line did not change places")
check(lambda: kinds(tray()[0]) == first, "and the tray lies as it did")
_, a, b = good[0]; drag(cells[a][0], cells[b][0], 300)
check(lambda: steps() == [f"{cell(a)}-{cell(b)}"], f"a sweet pushed toward the one beside it changed places with it ({cell(a)}-{cell(b)})")
def rested(): c, w, h = tray(); return len(c) == w * h and not lined(kinds(c)) and kinds(c) != first
check(rested, "the tray is full again, nothing lies in a line, and it is not as it was")
press(again, lambda: steps() == [], "the button took the move back")
check(lambda: kinds(tray()[0]) == first, "and the tray lies as at the start")
# A tap chooses a sweet; a tap on the one beside it changes the two.
press(cells[a][0], lambda: "고름" in screen(), "a tap chose a sweet")
press(cells[b][0], lambda: steps() == [f"{cell(a)}-{cell(b)}"], "a tap on the one beside it changed the two")
check(rested, "and the tray came to rest again")
start(); check(lambda: steps() == [f"{cell(a)}-{cell(b)}"] and rested(), "the tray is as it was after a restart")
# Six moves by touch, each worked out here from what the tray tells.
last = first
for turn in range(6):
    def fresh():
        xml = screen()
        if full(xml): return "done"
        c, w, h = tray(xml); k = kinds(c)
        return c if len(c) == w * h and not lined(k) and k != last else None
    cells = wait(fresh, 10)
    if cells == "done": break
    check(bool(cells), "the tray is full, at rest, and not as it was before the move")
    last = kinds(cells); good = [m for m in changes(cells) if m[0]]
    check(bool(good), "there is a move to make")
    _, a, b = good[turn * 3 % len(good)]; n = len(steps())
    drag(cells[a][0], cells[b][0], 300)
    check(lambda: steps()[n:] == [f"{cell(a)}-{cell(b)}"], f"move {turn + 1} by touch was taken ({cell(a)}-{cell(b)})")
    if turn == 2: time.sleep(.3); shot("2-gathering")
for _ in range(80):
    if "다음 병으로" in screen(): break
    for _ in range(3): tap(bulb)   # help makes a move
check(lambda: "다음 병으로" in screen() and "병을 다 채웠어요" in screen(), "help moved sweets until the jar was full")
time.sleep(3); shot("3-done")
tap((540, 2400 - low - 24 * D - 28 * D)); time.sleep(1.5); check(lambda: number() == 2, "the next jar came")

for n in (2, 7, 12, 16, 22, 26):
    start(n)
    for _ in range(9): tap(bulb)
    check(lambda: len(steps()) == 9 or full(), f"nine presses of help were nine moves in jar {n}, or filled it ({','.join(steps())})", 12)
    time.sleep(2.5); shot(f"jar-{n:02d}")
start(14); tap((1080 - 8 * D - 24 * D, top + 30 * D)); time.sleep(6); shot("4-album")
for size in ("2400x1080", "1080x420", "420x1080"):  # a phone on its side, and a sliver of a split screen both ways
    sh(f"wm size {size}"); time.sleep(3); start(21); shot(f"size-{size}")
    w, h = map(int, size.split("x"))
    for x, y in ((.3, .6), (.7, .8), (.5, .5), (.2, .5)): tap((x * w, y * h))
sh("wm size reset"); time.sleep(3); start(23)
print(sh(f"monkey -p {PKG} -s 7 --throttle 15 --pct-touch 45 --pct-motion 45 --pct-rotation 5 --pct-syskeys 0 --pct-appswitch 5 --ignore-security-exceptions 3000 2>&1 | tail -3"))
sh("cmd statusbar collapse")  # the monkey sometimes leaves the shade of the system open over the game
# Other apps on the emulator crash too, so keep every trace but judge only by this game's.
crashes = adb("logcat", "-b", "crash", "-d"); (OUT / "crashes.txt").write_text(crashes, "utf-8")
check(f"Process: {PKG}" not in crashes and f">>> {PKG} <<<" not in crashes, "the game never crashed"); print(adb("logcat", "-d", "-s", "Byeolsatang:W")[-300:])
sh("input keyevent 3"); time.sleep(1)  # home first: what the monkey left open is not in the way of the next start
adb("install", "-r", RELEASE); sh("am start -n com.jeiel85.byeolsatang/.ui.MainActivity")
check(lambda: "com.jeiel85.byeolsatang/" in sh("dumpsys activity activities | grep topResumed || true"), "the shrunk release build runs", 30); time.sleep(3); shot("5-release")

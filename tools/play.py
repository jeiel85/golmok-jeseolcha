"""The whole game tried by touch on a phone or an emulator.

python3 tools/play.py <debug apk> <release apk> <folder for pictures> [game | release]
The game is one picture, so the debug build says to the log (tag "nungil") which screen is up ("screen PLAY NONE"), where its buttons are ("places 게임 시작:0.500,0.790|…", in parts of the screen),
how the drive stands ("run 1 DRIVE clear 12 goal 68 left 30 score 3 coins 1 at 0.72,0.61 parts 0": the street, the phase, how much of the road is clear and how much has to be, seconds left, score by fifties, coins found,
where the truck is in parts of the screen, parts on the truck) and what ads and shop do. The release build says nothing: there only pictures and the absence of a crash are looked at.
A hand moved through adb is too slow to clear a street, so after the steering has been tried by touch the game is asked to drive by itself (am start --ez drive true).
"game" plays the debug build only, "release" opens the release build only (the two can run at the same time on two emulators); without a word both are done.
"""
import re, subprocess, sys, threading, time
from pathlib import Path
DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3]); PART = sys.argv[4] if len(sys.argv) > 4 else "both"; OUT.mkdir(parents=True, exist_ok=True)
APP = "com.jeiel85.nungil"; PKG = APP + ".debug"; lines = []; begun = time.time()

def adb(*a, raw=False, wait=120, ok=True):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=wait)
    if ok and r.returncode: raise SystemExit(f"FAILED adb {' '.join(a)[:80]}: {r.stderr.decode(errors='replace')[:300]}")
    return r.stdout if raw else r.stdout.decode("utf-8", "replace")
def sh(c, **k): return adb("shell", c, **k)
def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); say(f"shot {name}")
def say(s): print(f"{time.time() - begun:6.1f} {s}", flush=True)
def fail(s): shot("failed"); say("FAILED " + s); print(sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'", ok=False), [(w, b) for w, b in nodes()][:12]); print("\n".join(lines[-40:])); print("crashed:", (crashed() or [None])[0], "\n" + sh(f"dumpsys activity exit-info {PKG} | head -16; pidof {PKG}", ok=False)); raise SystemExit(1)
def nodes():
    """Words and places of what the system shows (the game itself is one picture without words)."""
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml", ok=False)
    return [(w, tuple(map(int, b))) for n in re.findall(r"<node [^>]*>", xml) for w in re.findall(r'(?:text|content-desc)="([^"]+)"', n) for b in re.findall(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)]
def middle(b): sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}")
def clear():
    """Closes what the system lays over a game at first: the note about the full screen, and a slow emulator's "isn't responding"."""
    for _ in range(4):
        b = next((b for w, b in nodes() if w in ("Got it", "Wait", "확인", "대기")), None)
        if b is None: return
        say("closed a note of the system"); middle(b); time.sleep(1)
def listen():
    p = subprocess.Popen(["adb", "logcat", "-v", "raw", "-s", "nungil:D"], stdout=subprocess.PIPE)
    for l in p.stdout: lines.append(l.decode("utf-8", "replace").rstrip())
def last(head): return next((l for l in reversed(lines) if l.startswith(head)), "")
def until(what, test, wait=25):
    end = time.time() + wait
    while time.time() < end:
        if test(): return
        time.sleep(.1)
    fail(f"waited {wait} s for {what}; screen: {last('screen')!r}, run: {last('run')!r}")
def screen(want, wait=25): until(f"screen {want}", lambda: last("screen") == f"screen {want}", wait); time.sleep(.25)
def places(): return {n: (float(x), float(y)) for n, x, y in re.findall(r"([^|:]+):([\d.]+),([\d.]+)", last("places").removeprefix("places "))}
def touches(): return sum(l.startswith("touch ") for l in list(lines))
def press(name):
    if APP not in sh("dumpsys window | grep mCurrentFocus", ok=False): clear()
    until(f"the button {name}", lambda: name in places(), 12); x, y = places()[name]
    # (Cards slide in: a finger goes for one when it has come to rest, not for where it was a moment ago.)
    still = time.time(); end = still + 6
    while time.time() < end and time.time() - still < .7:
        time.sleep(.1); now = places().get(name, (x, y))
        if now != (x, y): x, y = now; still = time.time()
    # (The game writes down every touch it gets. While windows change places a slow emulator may give one to nobody: only then the button is pressed again.)
    for _ in range(4):
        n = touches(); sh(f"input tap {round(x * W)} {round(y * H)}"); end = time.time() + 5
        while time.time() < end:
            if touches() > n: return
            time.sleep(.05)
        say(f"no touch reached the game for {name}")
    fail(f"the game gets no touches (for the button {name})")
def run():
    m = re.match(r"run (\d+) (\w+) clear (\d+) goal (\d+) left (\d+) score (\d+) coins (\d+) at ([\d.]+),([\d.]+) parts (\d+)", last("run"))
    return None if m is None else dict(street=int(m[1]), phase=m[2], clear=int(m[3]), goal=int(m[4]), left=int(m[5]), coins=int(m[7]), x=float(m[8]), y=float(m[9]), parts=int(m[10]))
def drag(dx, dy): sh(f"input swipe {W // 2} {round(H * .6)} {round(W / 2 + dx * W * .25)} {round(H * .6 + dy * W * .25)} 250")
def drive(on):
    """(Being started again stops the game for a moment, so it is found paused.)"""
    sh(f"am start -n {PKG}/{APP}.MainActivity --ez drive {str(on).lower()}"); screen("PLAY PAUSE", 15); time.sleep(1); press("계속하기"); screen("PLAY NONE")
def lose(then="LOST"):
    """Leaves the wheel alone until the time is over. (A truck that nobody steers drives on, and may clear enough of a street by luck: then the bus goes, and it is left alone on the next one.)"""
    drive(False)
    for _ in range(5):
        until("the time to be over", lambda: run()["phase"] == "LOST" or last("screen") == "screen PLAY PICK", 200); say(last("run"))
        if run()["phase"] == "LOST": break
        time.sleep(.6); press("다음 골목"); screen("PLAY NONE"); drag(0, 1)
    screen(f"PLAY {then}", 40)
def kept(name): m = re.search(rf'name="{name}">([^<]*)<', sh(f"run-as {PKG} cat shared_prefs/plow.xml", ok=False)); return m and m[1]
def crashed(): return re.search(r"FATAL EXCEPTION.*|signal \d+ \(SIG.*|ANR in com\.jeiel85.*", adb("logcat", "-d", "-b", "main,crash,system", "-t", "3000"))
def start(*extra): sh(f"am start -W -n {PKG}/{APP}.MainActivity " + " ".join(extra))

adb("logcat", "-c"); threading.Thread(target=listen, daemon=True).start()
sh("settings put secure immersive_mode_confirmations confirmed", ok=False)
# (A slow emulator's launcher likes to stop answering, and says so over the game. What happens to the game itself is read from the log: crashed().)
sh("settings put global hide_error_dialogs 1", ok=False)
# (An emulator that draws without a graphics card is slow: with fewer points the same screen goes several times as fast. A phone is left as it is.)
if "sdk" in sh("getprop ro.product.model").lower(): sh("wm size 720x1600; wm density 280"); time.sleep(3)
size = re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1]; W, H = map(int, size)
adb("uninstall", PKG, ok=False); adb("install", "-r", "-g", DEBUG, wait=240); start("--ei seed 11")
screen("TITLE NONE", 60); clear(); shot("title")

def game():
    for name, over_ in (("차고", "SHOP"), ("과제", "GOALS"), ("놀이 방법", "HOW"), ("만든 이들", "CREDITS"), ("설정", "SETTINGS")):
        press(name); screen(f"TITLE {over_}"); shot(over_.lower())
        if over_ == "SHOP": press("정비하기"); time.sleep(.5); shot("gear")
        if over_ != "SETTINGS": press("돌아가기") if over_ == "SHOP" else sh("input keyevent 4"); screen("TITLE NONE")
    press("소리"); until("sound off", lambda: kept("sound") == "off", 8); press("소리"); until("sound on", lambda: kept("sound") == "on", 8)
    press("기록 지우기"); screen("TITLE WIPE"); press("그만두기"); screen("TITLE SETTINGS"); sh("input keyevent 4"); screen("TITLE NONE"); say("pages and the back key work")

    press("게임 시작"); screen("PLAY NONE"); until("a street", lambda: run() and run()["phase"] == "READY", 20); shot("play")
    sh("input keyevent 4"); screen("PLAY PAUSE"); shot("pause"); press("계속하기"); screen("PLAY NONE")
    sh("input keyevent 3"); time.sleep(1.5); start(); until("the game to be in front again", lambda: APP in sh("dumpsys window | grep mCurrentFocus", ok=False), 20); time.sleep(2.5); screen("PLAY PAUSE", 15); press("계속하기"); screen("PLAY NONE"); say("pausing, leaving and coming back work")
    # The clock stands until the first touch; then the truck goes where the finger is drawn, and on when it is lifted. (The first street is a ring; the truck begins in its lower right corner.)
    was = run(); time.sleep(2); assert run()["left"] == was["left"] and run()["phase"] == "READY", last("run"); drag(0, -1); until("the truck to go up", lambda: run()["phase"] == "DRIVE" and run()["y"] < was["y"] - .06, 20); say(last("run")); y = run()["y"]
    drag(0, 1); until("the truck to come down again", lambda: run()["y"] > y + .06, 25); assert run()["clear"] > was["clear"] and run()["left"] < was["left"], last("run"); say(f"steering works: {last('run')}; the snow is drawn {last('grain') or 'as fine as the screen'}"); shot("drive")
    drive(True); until("enough to be clear", lambda: run()["clear"] >= run()["goal"] or run()["phase"] != "DRIVE", 200); assert run()["phase"] in ("DRIVE", "CLEARED"), last("run"); shot("enough")
    if run()["phase"] == "DRIVE": press("버스 보내기")
    until("the bus", lambda: run()["phase"] == "CLEARED", 20); time.sleep(1); shot("bus"); say(last("run"))
    # Through: a part for the truck, then the next street.
    screen("PLAY PICK", 60); time.sleep(.6); shot("pick"); had = run()["parts"]; press(next(n for n in places() if n.startswith("달기"))); until("the part on the truck", lambda: run()["parts"] == had + 1, 8); time.sleep(.5); shot("picked"); assert not any(n.startswith("달기") for n in places()), places()
    sh("input keyevent 4"); screen("PLAY PAUSE"); press("계속하기"); screen("PLAY PICK", 10); press("다음 골목"); screen("PLAY NONE"); until("the next street", lambda: run()["street"] == 2, 20); time.sleep(8); shot("street2")
    # Another app comes to the front and the system closes the game: the run is still there, and the snow lies as it lay.
    sh("input keyevent 3"); time.sleep(2.5); was = kept("run"); assert was and was.startswith("1;"), (was or "")[:200]; had = run(); again = len(lines); sh(f"am force-stop {PKG}"); start(); screen("TITLE NONE", 60); until("the run to be offered", lambda: "이어 하기" in places(), 8); assert kept("run") == was, "another run than before"; shot("left"); press("이어 하기"); screen("PLAY NONE")
    until("the run once more", lambda: any(l.startswith("run ") for l in lines[again:]), 40); now = run(); assert now["street"] == had["street"] and now["clear"] == had["clear"] and now["coins"] == had["coins"] and abs(now["left"] - had["left"]) <= 1 and now["parts"] == had["parts"], (had, now); time.sleep(1.5); shot("back"); say(f"a run the system has closed goes on ({now['clear']}% clear)")
    drive(False); drag(0, -1); lose(); time.sleep(.6); shot("lost")
    # Going on for an ad, if one came (that is up to the network): the test ad is watched, closed, and the street goes on.
    until("an answer of the ads", lambda: any(l.startswith("ads reward") for l in lines[again:]), 40); say(last("ads reward"))
    if "15초 더" in places():
        press("15초 더"); until("the ad", lambda: last("ads reward shown") or last("ads reward closed"), 20); say("an ad is up"); time.sleep(4); shot("ad")
        end = time.time() + 75
        while time.time() < end and not last("ads reward closed"):
            if last("ads reward earned"):
                b = next((b for w, b in nodes() if re.search("close|skip|닫기|dismiss", w, re.I)), None)
                if b: middle(b)
                else: sh("input keyevent 4")
            time.sleep(2)
        until("the ad to be closed", lambda: last("ads reward closed"), 5); say(last("ads reward closed"))
        if last("ads reward closed").endswith("true"): screen("PLAY NONE", 15); until("the street to go on", lambda: run()["phase"] in ("READY", "DRIVE") and run()["left"] >= 10, 20); shot("revived"); drag(0, 1); lose("RESULT")
        else: screen("PLAY LOST", 15); press("끝내기")
    else: press("끝내기")
    screen("PLAY RESULT", 40); time.sleep(1.2); shot("result"); save = kept("save"); say(f"kept: {save}")
    # What was tried for: every goal the game told of is kept as done, and no other.
    told = {l for l in lines if l.startswith("goal ")}; goals = kept("goals"); say(f"goals {sorted(told)}: {goals}"); assert goals and goals.startswith("1;") and goals.split(";")[1].split(",").count("1") == len(told), (told, goals)
    assert not kept("run"), "a run is left after its result"; assert save and save.startswith("2;") and int(save.split(";")[1]) > 0, save
    press("다시 달리기"); screen("PLAY NONE", 20); press("멈춤"); screen("PLAY PAUSE"); press("처음 화면으로"); screen("TITLE NONE"); assert "이어 하기" in places(), places(); shot("going"); press("이어 하기"); screen("PLAY NONE")
    sh(f"am force-stop {PKG}"); start(); screen("TITLE NONE", 60); until("the run to be offered", lambda: "이어 하기" in places(), 8); assert kept("save") == save, (kept("save"), save); say("a drive left, gone on with, and the record after a restart are right")
    if (c := crashed()): fail(c[0])
    sh(f"am force-stop {PKG}")

def release():
    spot = places()["게임 시작"][1]; sh(f"am force-stop {PKG}"); adb("uninstall", APP, ok=False); adb("install", "-r", RELEASE, wait=240); sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(9); clear(); shot("release-title")
    x, y = .5, spot; sh(f"input tap {round(x * W)} {round(y * H)}"); time.sleep(6); sh(f"input swipe {round(W * .5)} {round(H * .6)} {round(W * .5)} {round(H * .45)} 250"); time.sleep(3); shot("release-play")
    a, b = ((OUT / f"release-{n}.png").stat().st_size for n in ("title", "play")); assert min(a, b) > 300_000, f"pictures of the release build are nearly empty: {a}, {b}"
    assert APP in sh("dumpsys activity activities | grep -m1 ResumedActivity"), "the release build is not in front"
    if (c := crashed()): fail(c[0])

if PART != "release": game()
if PART != "game": release()
say("everything passed")

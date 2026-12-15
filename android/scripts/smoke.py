#!/usr/bin/env python3
"""在模擬器實測 APK：走一遍訓練流程，並確認 app 被關掉、螢幕關閉時倒數仍準時提醒。
用法：scripts/smoke.py <apk> <截圖資料夾>（只操作測試模擬器，會清除上面的 app 資料）"""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

APK, SHOTS = sys.argv[1:3]
PKG = "io.github.vagrantpi.gymlog"
ADB = [os.path.join(os.environ.get("ANDROID_HOME", os.path.expanduser("~/Library/Android/sdk")), "platform-tools/adb"), "-s", "emulator-5580"]
os.makedirs(SHOTS, exist_ok=True)


def adb(*args, binary=False):
    out = subprocess.run(ADB + list(args), capture_output=True, timeout=90)
    if out.returncode:
        raise RuntimeError(f"adb {args}: {out.stderr.decode()}")
    return out.stdout if binary else out.stdout.decode(errors="replace")


def sh(cmd):
    return adb("shell", cmd)


def shot(name):
    with open(f"{SHOTS}/{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))


def find(label, timeout=15, required=True):
    """依文字或無障礙名稱找元件，回傳中心點"""
    end = time.time() + timeout
    while time.time() < end:
        try:
            sh("uiautomator dump /sdcard/ui.xml")
            root = ET.fromstring(sh("cat /sdcard/ui.xml"))
        except (RuntimeError, ET.ParseError):
            continue
        for n in root.iter("node"):
            if re.fullmatch(label, n.get("text", "")) or re.fullmatch(label, n.get("content-desc", "")):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                if x2 > x1 and y2 > y1:
                    return (x1 + x2) // 2, (y1 + y2) // 2
    if required:
        shot("failed")
        raise AssertionError(f"找不到「{label}」，見 {SHOTS}/failed.png")


def tap(label, **kw):
    pos = find(label, **kw)
    if pos:
        sh(f"input tap {pos[0]} {pos[1]}")
        time.sleep(0.6)
    return pos


def notification(channel):
    """指定頻道目前顯示中的通知內容"""
    records = re.split(r"(?=NotificationRecord\()", sh("dumpsys notification --noredact"))
    return next((r for r in records if f"pkg={PKG}" in r and f"channel={channel}" in r and "tickerText" in r), "")


def ok(message):
    print("✓", message, flush=True)


adb("install", "-r", APK)
sh(f"pm clear {PKG}")
# 用最嚴格的情況測：手機靜音
sh("input keyevent 224; wm dismiss-keyguard; cmd statusbar collapse; logcat -b crash -c; cmd audio set-ringer-mode SILENT")
sh(f"am start -W -n {PKG}/.MainActivity")
find("健身紀錄")
shot("1-calendar")
tap("自由訓練")
tap("加器材")
tap("搜尋器材")
sh("input text Squat")
tap("新增「Squat」")
find("Squat")
shot("2-workout")
tap("(開始|繼續)記錄.*")
tap("重量增加")
tap("完成這組")
find(r"1 kg × 10 下")
ok("建立器材、記錄一組")

tap("休息 1:00")
tap("Allow|允許", timeout=6, required=False)
tap("組間休息 · Squat")  # 展開才看得到 ±15 秒
for _ in range(2):
    tap("−15 秒")
shot("3-resting")
sh("input keyevent 3; cmd statusbar expand-notifications")
time.sleep(1.5)
shot("4-shade")
running = notification("rest_running")
assert running, "沒有倒數通知"
promoted = "PROMOTED_ONGOING" in running
sh("cmd statusbar collapse")
time.sleep(1)
shot("5-chip")
ok(f"切到背景後有倒數通知；Live Update：{'是' if promoted else '否'}")

when = int(re.search(r"when=(\d+)", running).group(1)) if re.search(r"when=(\d+)", running) else 0
sh("input keyevent 223")
sh(f"am kill {PKG}")
time.sleep(1)
assert not sh(f"pidof {PKG} || true").strip(), "app 程序沒有被關掉，測試無效"
deadline = time.time() + 60
while not notification("rest_finished_v2"):
    assert time.time() < deadline, "時間到沒有提醒"
    time.sleep(0.3)
device_now = int(sh("date +%s%3N").strip())
ok("app 程序已關閉、螢幕已關，時間到仍跳出提醒" + (f"（偵測到時晚 {(device_now - when) / 1000:.1f} 秒內）" if when else ""))
time.sleep(3)  # 震完才會寫進紀錄
recent = sh("dumpsys vibrator_manager").split("Recent vibrations")[-1].split("Aggregated")[0]
# 只看鬧鐘用途的震動；按鈕的觸感回饋也會記在這裡
vibrations = [line for line in recent.splitlines() if PKG in line and "usage: ALARM" in line]
assert vibrations and "finished" in vibrations[-1], f"沒有震完：{vibrations[-1:] or '沒有紀錄'}"
duration = int(re.search(r"duration:\s*(\d+)ms", vibrations[-1]).group(1))
assert duration >= 1500, f"只震了 {duration} ms"
ok(f"靜音模式下實際震動 {duration} ms")
sh("input keyevent 224; wm dismiss-keyguard; cmd statusbar expand-notifications")
time.sleep(1.5)
shot("6-finished")
tap("休息結束")
find("Squat")
shot("7-opened")
ok("點通知回到正在做的器材")
crash = sh("logcat -d -b crash")
assert PKG not in crash, crash
ok("沒有當機")

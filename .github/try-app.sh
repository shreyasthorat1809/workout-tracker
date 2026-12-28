#!/bin/bash
# Opens the release app on a running emulator and records what happens.
app=io.github.shreyasthorat1809.workoutlog
mkdir -p phone
adb install -r app/build/outputs/apk/release/app-release.apk
adb logcat -c
shot() { sleep "$2"; adb exec-out screencap -p > "phone/$1.png"; }
adb shell am start -W -n $app/.MainActivity
shot 1-open 6
# A made-up login has to reach the real server and be turned down.
adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb pull -q /sdcard/ui.xml phone/ui.xml
tap() { # by the label a screen reader would say
  python3 - "$1" <<'P'
import re,subprocess,sys
xml=open('phone/ui.xml',encoding='utf-8').read()
for node in re.findall(r'<node [^>]*>',xml):
    if f'text="{sys.argv[1]}"' in node or f'content-desc="{sys.argv[1]}"' in node:
        box=[int(n) for n in re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',node).groups()]
found=((box[0]+box[2])//2,(box[1]+box[3])//2)
subprocess.run(['adb','shell','input','tap',str(found[0]),str(found[1])],check=True)
P
}
tap Email; sleep 2; adb shell input text nobody@example.com; adb shell input keyevent 66; sleep 1
adb shell input text not-a-real-login; adb shell input keyevent 66
shot 2-wrong-login 8
# A return link the app didn't ask for has to be ignored, not crash.
adb shell am start -W -a android.intent.action.VIEW -d "workoutlog://login?code=made-up"
shot 3-stray-link 4
adb shell input keyevent 4; sleep 1; adb shell am start -W -n $app/.MainActivity
tap "Continue with Google"
shot 4-google 12
adb shell pidof $app > phone/running.txt
adb logcat -d -s AndroidRuntime:E ActivityManager:E > phone/crashes.txt
grep -A15 "FATAL EXCEPTION" phone/crashes.txt | grep "$app" && exit 1
exit 0

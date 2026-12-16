#!/usr/bin/env bash
# Installs the latest Borealis APK on an emulator, walks through the main screens,
# and saves screenshots plus any crash log into ./shots.
set -u
PKG=com.borealis.planner
mkdir -p shots

shot() { sleep "${2:-2}"; adb exec-out screencap -p > "shots/$1.png"; echo "shot $1"; }

dump() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
}

find_in_dump() {  # $1 text or content-desc, $2 which match (1 = first)
  python3 - "$1" "${2:-1}" <<'PY'
import re, sys
t, n = sys.argv[1], int(sys.argv[2])
x = open('ui.xml', encoding='utf-8', errors='ignore').read()
hits = 0
for m in re.finditer(r'<node [^>]*>', x):
    node = m.group(0)
    if f'text="{t}"' in node or f'content-desc="{t}"' in node:
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
        if not b:
            continue
        x1, y1, x2, y2 = map(int, b.groups())
        if x2 - x1 < 2 or y2 - y1 < 2:
            continue
        hits += 1
        if hits == n:
            print((x1 + x2) // 2, (y1 + y2) // 2)
            sys.exit(0)
sys.exit(1)
PY
}

find_node() {  # prints "x y" of the $2-th node whose text or content-desc is $1
  for attempt in 1 2 3; do
    dump
    if find_in_dump "$1" "${2:-1}"; then return 0; fi
    sleep 2
  done
  return 1
}

tap_text() {  # $1 text, optional $2 = which match
  local xy
  if xy=$(find_node "$1" "${2:-1}"); then adb shell input tap $xy; echo "tapped $1"; else echo "NOT FOUND: $1"; fi
}

swipe_text() {  # swipe a card horizontally: $1 text, $2 dx
  local xy
  if xy=$(find_node "$1"); then
    set -- $xy "$2"
    adb shell input swipe "$1" "$2" $(( $1 + $3 )) "$2" 350; echo "swiped"
  else echo "NOT FOUND for swipe"; fi
}

scroll_to() {  # swipes up until $1 is on screen (max 6 tries)
  for i in 1 2 3 4 5 6; do
    dump
    if find_in_dump "$1" 1 >/dev/null; then return 0; fi
    adb shell input swipe 540 1700 540 900 350
    sleep 1
  done
  echo "NOT REACHED: $1"
}

type_words() {  # types $1 in one go (%s is a space for "input text")
  local t="${1// /%s}"
  sleep 1
  adb shell input text "'$t'"   # quoted so the device shell keeps # and !
  sleep 1
}

enter() { adb shell input keyevent 66; sleep 1.2; }

add_task() {  # opens the "new task" sheet for today and types $1
  adb shell am start -a com.borealis.planner.action.ADD -n $PKG/.MainActivity >/dev/null
  sleep 3
  type_words "$1"
  sleep 1
}

adb install -r Borealis.apk
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
shot 01-today-empty 7

# ---- Lists: make three lists, then fill one
tap_text "Lists"
shot 02-lists-empty 3
tap_text "Uni"; sleep 1.5
tap_text "Home"; sleep 1.5
tap_text "Work"; sleep 1.5
tap_text "Uni"
sleep 2
shot 03-list-new 1
tap_text "Add subcategory"; sleep 1.5
type_words "BIO101"; enter
tap_text "Add to Uni…"; sleep 1
for t in "Read chapter 3" "Essay draft tomorrow 5pm" "Buy lab coat"; do type_words "$t"; enter; done
tap_text "Add to BIO101"; sleep 1.5
for t in "Lab report !!" "Quiz prep"; do type_words "$t"; enter; done
adb shell input keyevent 4; sleep 1
shot 04-list-detail 2
# a full item with steps, from the list's + button
tap_text "Add task"; sleep 3
type_words "Print poster"
shot 05-editor-no-date 1
adb shell input swipe 540 1300 540 500 300; sleep 1
adb shell input swipe 540 1300 540 500 300; sleep 1
tap_text "Add a step"; sleep 1
type_words "Design"; enter
type_words "Print"; enter
adb shell input swipe 540 1300 540 500 300; sleep 1
tap_text "Add to Uni"
sleep 3
shot 06-list-with-steps 1
tap_text "Back"; sleep 2
shot 07-lists 2

# ---- Today: a normal day's tasks, some filed with #tags
for t in "Send the proposal 11am !!!" "Revise notes #uni 4pm" "Groceries #home 6pm" "Gym 6pm !!" "Call mum at 7" "Water plants 9:30"; do
  add_task "$t"; enter; sleep 2
done
tap_text "Today"
shot 08-today 3
adb shell input swipe 540 1800 540 800 400
shot 09-today-lower 2
adb shell input swipe 540 800 540 1900 400
sleep 1
swipe_text "Water plants" 700
sleep 2
tap_text "Tomorrow"
shot 10-tomorrow 3
tap_text "Today"
sleep 1

# ---- Upcoming
tap_text "Upcoming"
shot 11-upcoming 3
adb shell input swipe 540 1800 540 700 400
shot 11b-upcoming-lower 2

# ---- Settings, and pin all four widget sizes
tap_text "Today"
sleep 2
adb shell input swipe 540 600 540 1900 300
sleep 1
tap_text "Settings"
shot 12-settings 3
scroll_to "Strip"
shot 12b-settings-widgets 1
for n in 1 2 3 4; do
  adb shell am start -n $PKG/.MainActivity >/dev/null
  sleep 2
  dump; find_in_dump "Strip" 1 >/dev/null || { tap_text "Settings"; sleep 2; }
  scroll_to "Strip"
  tap_text "Add" $n
  sleep 3
  [ "$n" = 1 ] && shot 13-pin-dialog 0
  tap_text "Add to home screen"
  sleep 4
done
adb shell input keyevent 3
sleep 2
adb shell input keyevent 3
sleep 2
shot 14a-home-page0 1
for i in 1 2 3; do
  adb shell input swipe 950 1300 120 1300 300
  shot "14-home-page$i" 4
done
adb shell dumpsys appwidget > shots/appwidgets.txt 2>&1 || true

# switch widgets to lists right on the home screen
for i in 1 2 3; do adb shell input swipe 120 1300 950 1300 300; sleep 1; done
for i in 1 2 3; do
  adb shell input swipe 950 1300 120 1300 300
  sleep 3
  tap_text "Today  ▾"; sleep 3
  tap_text "Today ▾"; sleep 3
  shot "15-home-switched$i" 2
done

# the widget's "what should it show?" screen
wid=$(grep -oE 'id=[0-9]+' shots/appwidgets.txt | head -1 | cut -d= -f2)
if [ -n "$wid" ]; then
  adb shell am start -n $PKG/.widget.WidgetConfigActivity --ei appWidgetId "$wid"
  shot 16-widget-config 4
  tap_text "Home"
  sleep 3
fi
adb shell input keyevent 3
sleep 2
for i in 1 2 3; do adb shell input swipe 120 1300 950 1300 300; sleep 1; done
shot 17a-home-final0 2
for i in 1 2 3; do
  adb shell input swipe 950 1300 120 1300 300
  shot "17-home-final$i" 3
done

# ---- alarm on the lock screen
adb shell am start -n $PKG/.MainActivity >/dev/null
sleep 4
scroll_to "Test"
tap_text "Test"
sleep 1
adb shell input keyevent 26   # screen off so the alarm has to wake it
sleep 9
shot 18-alarm-lock-screen 1
tap_text "Looks good"
sleep 2

adb logcat -d -b crash > shots/crash.txt || true
adb logcat -d | grep -E "AndroidRuntime|FATAL|Borealis|planner|Glance|AppWidget" | tail -200 > shots/logcat.txt || true
echo "crash lines: $(wc -l < shots/crash.txt)"

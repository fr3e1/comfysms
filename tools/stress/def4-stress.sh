#!/bin/bash
# DEF-4 stress: quick text and reaction SMS into an open thread while rows are animating.
# Usage: def4-stress.sh [rounds] [animator scale] [serial]. Emulator only, debug build as default SMS app.
# A large animator scale widens the window in which a row is still animating when it is rebound.
set -u
rounds=${1:-30}; scale=${2:-10}; serial=${3:-emulator-5554}
pkg=app.comfysms.debug; from=5550199; run=$RANDOM
a() { adb -s "$serial" "$@"; }
open_thread() {
    a shell am start -a android.intent.action.SENDTO -d "smsto:$from" \
        -n $pkg/dev.octoshrimpy.quik.feature.compose.ComposeShareAlias >/dev/null
    sleep 3
}
crashes=0; other=0; injected=0; live=0; blocked=0
dismiss_anr() { # a busy host raises "isn't responding" dialogs that hide the thread; rounds under one don't count
    a shell dumpsys window | grep -m1 mCurrentFocus | grep -q 'Application Not Responding' || return 1
    a shell input keyevent TAB; a shell input keyevent TAB; a shell input keyevent ENTER; sleep 3
}
prev_scale=$(a shell settings get global animator_duration_scale | tr -d '\r')
a shell settings put global animator_duration_scale "$scale"
trap 'a shell settings put global animator_duration_scale "${prev_scale/null/1}"' EXIT
a shell am force-stop $pkg; a logcat -b crash -c; open_thread
for ((i = 1; i <= rounds; i++)); do
    dismiss_anr && blocked=$((blocked + 1))
    target="stress $i t$RANDOM"
    a emu sms send $from "$target" >/dev/null; injected=$((injected + 1)); sleep 0.6
    a emu sms send $from "Loved “$target”" >/dev/null; injected=$((injected + 1)); sleep 0.4
    a emu sms send $from "more $i r$run $RANDOM" >/dev/null; injected=$((injected + 1)); sleep 0.5
    case $((i % 4)) in
        1) a shell input swipe 540 900 540 1500 150; a shell input swipe 540 1500 540 500 100 ;;
        3) a shell input swipe 540 1900 540 1900 700; a emu sms send $from "bar $i" >/dev/null
           injected=$((injected + 1)); sleep 0.5; a shell input keyevent BACK; sleep 0.3; a shell input keyevent BACK ;; # bar, then selection
    esac
    sleep 0.5
    # back to the newest message: a list scrolled up stops following, and nothing on screen would move
    for _ in 1 2 3; do a shell input swipe 540 1900 540 500 80; done
    # a busy host delivers late: wait for the round's last message so that rounds do not pile up
    for _ in {1..60}; do
        a shell "content query --uri content://sms/inbox --projection body" | grep -q "body=more $i r$run " && break
        sleep 1
    done
    if ((i % 5 == 0)); then # proof that the thread on screen is really updating
        for _ in {1..10}; do
            sleep 2
            a shell uiautomator dump /sdcard/def4.xml >/dev/null 2>&1
            a shell cat /sdcard/def4.xml | grep -Eq "(stress|more|bar) $i[ ”\"]" && { live=$((live + 1)); break; }
        done
    fi
    log=$(a logcat -b crash -d)
    if grep -q 'FATAL EXCEPTION' <<<"$log"; then
        if grep -q 'not detached' <<<"$log"; then crashes=$((crashes + 1))
        else other=$((other + 1)); grep -m3 -A6 'FATAL EXCEPTION' <<<"$log"; fi
        echo "round $i: crash"
        a logcat -b crash -c; a shell am force-stop $pkg; open_thread
    elif ! a shell dumpsys activity activities | grep -m1 'topResumedActivity' | grep -q ComposeActivity; then
        open_thread
    fi
done
echo "rounds=$rounds injected=$injected scale=$scale DEF4=$crashes other=$other live_checks=$live/$((rounds / 5)) anr_dialogs=$blocked"

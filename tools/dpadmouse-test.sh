#!/bin/sh
# Checks EVIOCGRAB mode from the kernel's point of view. Usage: sh dpadmouse-test.sh TV_IP
T="${1:?Usage: sh dpadmouse-test.sh TV_IP}:5555"
adb connect "$T" >/dev/null || exit 1
fail=0

# step "instruction" "must appear" "must not appear"
step() {
    printf '\n>> %s\n   Press Enter here, then press the key within 6 seconds: ' "$1"
    read -r _ </dev/tty
    # -tt keeps getevent line-buffered; each event line gets its device name instead of the path.
    out=$(adb -s "$T" shell -tt "timeout 6 getevent -l" </dev/null 2>/dev/null | tr -d '\r' | awk '
        /^add device/ { dev = $NF; next }
        /^ +name:/ { n = $0; sub(/^[^"]*"/, "", n); sub(/".*/, "", n); name[dev] = n; next }
        /^\/dev\/input\// { d = $1; sub(/:$/, "", d); $1 = ""; print "[" name[d] "]" $0 }')
    if printf '%s\n' "$out" | grep -Eq "$2" && ! { [ -n "$3" ] && printf '%s\n' "$out" | grep -Eq "$3"; }; then
        echo "   PASS"
    else
        echo "   FAIL. Events seen:"
        printf '%s\n' "$out" | grep -v -e EV_SYN -e EV_MSC | head -12
        fail=1
    fi
}

step "Mouse ON. Press UP" '^\[DpadMouse Virtual.*REL_Y' 'KEY_UP'
step "Mouse ON. Press OK" '^\[DpadMouse Virtual.*(BTN_MOUSE|BTN_LEFT)' 'KEY_ENTER'
step "Mouse ON. Press BACK (must pass through)" '^\[dpadmouse-.*KEY_BACK' ''
step "Turn mouse OFF with the on/off key first. Then press UP" '^\[dpadmouse-.*KEY_UP' 'REL_Y'

echo
[ $fail -eq 0 ] && echo "ALL PASSED" || echo "SOME STEPS FAILED"
exit $fail

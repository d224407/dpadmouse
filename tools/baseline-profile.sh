#!/bin/sh
# Generates the baseline and startup profiles on a rooted phone, from Termux.
# Usage: sh tools/baseline-profile.sh [baseline-profile-apks.zip]
set -eu

zip=${1:-/sdcard/Download/baseline-profile-apks.zip}
app=app.dpadmouse.profile
test=app.dpadmouse.baselineprofile
root=$(cd "$(dirname "$0")/.." && pwd)
dest=$root/app/src/release/generated/baselineProfiles
media=/data/media/0/Android/media/$test
remote=/data/local/tmp/dpadmouse-profile

[ -f "$zip" ] || { echo "Missing $zip" >&2; exit 1; }
su -c true || { echo "Root access is required" >&2; exit 1; }

work=$(mktemp -d)
cleanup() {
    su -c "pm uninstall $app; pm uninstall $test; rm -rf $remote $media" >/dev/null 2>&1 || true
    rm -rf "$work"
}
trap cleanup EXIT
trap 'exit 1' INT TERM

unzip -q -o "$zip" -d "$work"
# The package manager cannot read app-private or shared storage on every device.
su -c "rm -rf $remote $media && mkdir -p $remote && cp $work/app.apk $work/test.apk $remote/"
su -c "pm uninstall $app; pm uninstall $test" >/dev/null 2>&1 || true
su -c "pm install $remote/app.apk && pm install -t $remote/test.apk"
su -c "pm path $app" >/dev/null || { echo "app.apk is not $app; build it from this branch" >&2; exit 1; }

echo "Keep the screen on and unlocked; do not touch the device (several minutes)."
su -c "input keyevent KEYCODE_WAKEUP"
su -c "am instrument -w -e targetAppId $app $test/androidx.test.runner.AndroidJUnitRunner" | tee "$work/run.log"
grep -q '^OK (' "$work/run.log" || { echo "Generation failed, profiles left unchanged" >&2; exit 1; }

# Joins the files of all tests: one line per rule, with the union of its H, S and P flags.
merge() {
    su -c "find $media -name '*-$1*.txt' -exec cat {} +" | awk '
        { sub(/\r$/, ""); if ($0 == "") next
          match($0, /^[HSP]*/); f = substr($0, 1, RLENGTH); k = substr($0, RLENGTH + 1)
          seen[k] = 1
          if (index(f, "H")) h[k] = 1
          if (index(f, "S")) s[k] = 1
          if (index(f, "P")) p[k] = 1 }
        END { for (k in seen) print k "\t" ((k in h) ? "H" : "") ((k in s) ? "S" : "") ((k in p) ? "P" : "") }
    ' | LC_ALL=C sort | awk -F '\t' '{ print $2 $1 }' >"$work/$1.txt"
    grep -q 'Lapp/dpadmouse/MainActivity' "$work/$1.txt" || { echo "No usable $1 output" >&2; exit 1; }
}
merge baseline-prof
merge startup-prof

mkdir -p "$dest"
cp "$work/baseline-prof.txt" "$work/startup-prof.txt" "$dest/"
wc -l "$dest"/*.txt
echo "Done. Review with git diff --stat, then commit."

#!/bin/bash
# Runs the phone tests on the emulator that GitHub started, and keeps the pictures. Called by .github/workflows/android.yml
adb shell settings put global hide_error_dialogs 1
gradle --no-daemon assembleRelease assembleReleaseAndroidTest
sleep 45 # a phone that has just started is busy
timeout 20m gradle --no-daemon connectedReleaseAndroidTest $ONLY
result=$?
mkdir -p pictures
adb logcat -d -b crash > pictures/crash.txt
adb logcat -d | grep -E "hintmark|AndroidRuntime" | tail -400 > pictures/log.txt
for name in $(adb shell ls /data/local/tmp/ | tr -d '\r' | grep -E 'png|mp4'); do adb pull "/data/local/tmp/$name" pictures/ > /dev/null; done
# Small copies in the log, for whoever can read the log but not download files
command -v ffmpeg > /dev/null || (sudo apt-get update -qq && sudo apt-get install -y -qq ffmpeg) > /dev/null 2>&1
for file in pictures/*.png; do
  echo "PICTURE $(basename "$file" .png)"
  width=360; case "$file" in *guide-*) width=720 ;; esac
  ffmpeg -v error -i "$file" -vf scale=$width:-2 -q:v 4 -f mjpeg - < /dev/null | base64 -w 4000 | sed 's/^/DATA /'
done
for file in pictures/*.mp4; do
  [ -f "$file" ] || continue
  echo "MOVIE $(basename "$file" .mp4)"
  base64 -w 4000 "$file" | sed 's/^/DATA /'
done
exit $result

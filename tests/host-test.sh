#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
ffmpeg -hide_banner -loglevel error -y -f lavfi -i testsrc2=size=160x90:rate=25 -f lavfi -i sine=frequency=440:sample_rate=48000 -t 1 -c:v libx264 -c:a aac -ac 2 "$work/av.mp4"
javac -d "$work" app/src/main/java/com/videomerge/android/Quality.java tests/QualityTest.java
java -cp "$work" com.videomerge.android.QualityTest "$work"
for mode in 2 3 4 5 8 9; do
 printf "file '%s'\nfile '%s'\n" "$work/mode$mode.mkv" "$work/mode$mode.mkv" > "$work/list.txt"
 if [ "$mode" = 8 ]; then
  ffmpeg -hide_banner -loglevel error -xerror -y -f concat -safe 0 -auto_convert 0 -i "$work/list.txt" -map 0 -c copy "$work/out.mkv"
  a=$(ffmpeg -v error -f concat -safe 0 -auto_convert 0 -i "$work/list.txt" -map 0 -c copy -f streamhash -hash sha256 -)
  b=$(ffmpeg -v error -i "$work/out.mkv" -map 0 -c copy -f streamhash -hash sha256 -)
  test "$a" = "$b"
  a=$(ffmpeg -v error -i "$work/av.mp4" -map 0:v:0 -map 0:a:0 -c:a pcm_f32le -vf 'pad=160:90:(ow-iw)/2:(oh-ih)/2,setsar=1,format=yuv420p' -c:v rawvideo -threads 1 -fps_mode passthrough -f streamhash -hash sha256 -)
  b=$(ffmpeg -v error -i "$work/mode8.mkv" -map 0:v:0 -map 0:a:0 -c:a pcm_f32le -c:v rawvideo -threads 1 -fps_mode passthrough -f streamhash -hash sha256 -)
  test "$a" = "$b"
 else
  tag=(); if [ "$mode" = 5 ]; then tag=(-tag:v hvc1); fi
  ffmpeg -hide_banner -loglevel error -xerror -y -f concat -safe 0 -auto_convert 0 -i "$work/list.txt" -map 0 -c copy -c:a aac -b:a 128000 "${tag[@]}" -movflags +faststart "$work/out.mp4"
  ffmpeg -v error -xerror -i "$work/out.mp4" -f null -
 fi
 echo "Host join mode $mode passed"
done
bash tests/smart-lossless-test.sh

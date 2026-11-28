#!/usr/bin/env bash
set -euo pipefail
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
cd "$work"
for codec in libx264 libx265; do
 tag=avc1; extra=(); if [ "$codec" = libx265 ]; then tag=hvc1; extra=(-x265-params pools=2:frame-threads=2:log-level=error); fi
 ffmpeg -v error -y -f lavfi -i testsrc2=size=160x90:rate=60 -f lavfi -i sine=sample_rate=48000 -vf 'select=not(mod(n\,2))+not(mod(n\,5))' -fps_mode passthrough -t 1 -c:v "$codec" -threads 2 "${extra[@]}" -tag:v "$tag" -c:a aac -ac 2 first.mp4
 ffmpeg -v error -y -i first.mp4 -itsoffset 0.25 -i first.mp4 -map 0:v -map 1:a -c copy -tag:v "$tag" -video_track_timescale 60000 second.mp4
 : > video.txt; : > audio.txt
 for x in first second; do
  ffmpeg -v error -y -xerror -copyts -itsoffset 0 -i "$x.mp4" -map 0:v:0 -c:v copy -video_track_timescale 90000 -avoid_negative_ts disabled -tag:v "$tag" "$x-v.mp4"
 done
 for x in first second; do
  dur=$(ffprobe -v error -select_streams v:0 -show_entries stream=duration -of csv=p=0 "$x-v.mp4")
  if [ "$x" = first ]; then
   last=$(ffprobe -v error -select_streams v:0 -show_packets -show_entries packet=dts -of csv=p=0 first-v.mp4 | tail -1)
   first=$(ffprobe -v error -select_streams v:0 -show_packets -show_entries packet=dts -of csv=p=0 second-v.mp4 | sed -n '1p')
   dur=$(awk -v d="$dur" -v l="$last" -v f="$first" 'BEGIN{r=(l-f+90)/90000;if(r-d>.05)exit 1;printf "%.9f",(r>d?r:d)}')
  fi
  ffmpeg -v error -y -xerror -copyts -itsoffset 0 -i "$x.mp4" -map 0:a:0 -af aresample=async=1:first_pts=0,apad -t "$dur" -ar 48000 -ac 2 -c:a pcm_f32le "$x-a.wav"
  printf "file '%s-v.mp4'\nduration %s\n" "$x" "$dur" >> video.txt
  printf "file '%s-a.wav'\n" "$x" >> audio.txt
 done
 ffmpeg -v error -y -xerror -f concat -safe 0 -auto_convert 0 -i video.txt -f concat -safe 0 -i audio.txt -map 0:v:0 -c:v copy -video_track_timescale 90000 -tag:v "$tag" -map 1:a:0 -c:a aac -b:a 256000 -movflags +faststart out.mp4
 for x in first second out; do ffprobe -v error -select_streams v:0 -show_packets -show_data_hash sha256 -show_entries packet=flags,data_hash -of compact=p=0 "$x.mp4" > "$x.hash"; done
 cat first.hash second.hash > expected.hash; cmp expected.hash out.hash
 ffprobe -v error -show_entries stream=start_time,duration -of json out.mp4 | python3 -c 'import json,sys; v,a=json.load(sys.stdin)["streams"]; assert abs(float(v["start_time"])-float(a["start_time"]))<0.12; assert abs(float(v["duration"])-float(a["duration"]))<0.25'
 ffmpeg -v error -xerror -i out.mp4 -f null -
 echo "Smart lossless VFR $codec: video packets and output timing verified"
done

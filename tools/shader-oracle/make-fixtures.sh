#!/usr/bin/env bash
# Renders the libplacebo references UserShaderOracleTest holds the Media3
# runtime to, for every "pixels" case in oracle-cases.txt, into
# lib/media3-usershader/src/androidTest/assets/oracle/:
#   input-colour.png, input-grey.png — the pictures every case starts from;
#   <case>.png                       — libplacebo's output for that case.
#
# To add a shader: one line in oracle-cases.txt (its header documents the
# format), then run this. Needs a C compiler, ffmpeg and libplacebo with Vulkan
# (macOS: brew install ffmpeg libplacebo molten-vk vulkan-loader).
set -euo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
module="$root/lib/media3-usershader"
shaders="$module/src/test/resources/usershader"
cases="$module/src/androidTest/assets/oracle-cases.txt"
out="$module/src/androidTest/assets/oracle"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

cc -O2 -Wall -o "$work/placebo_oracle" "$root/tools/shader-oracle/placebo_oracle.c" \
  $(pkg-config --cflags --libs libplacebo)

# A deterministic picture with hard edges, gradients, text and noise.
width=192
height=108
ffmpeg -v error -y -f lavfi -i "testsrc2=size=${width}x${height}:rate=1" -frames:v 1 \
  -pix_fmt rgb24 "$work/colour.ppm"
# The same picture in grey (R = G = B): handed to libplacebo as YCbCr it has
# exact Y and neutral chroma, so the LUMA cases compare the luma path alone.
ffmpeg -v error -y -i "$work/colour.ppm" -vf "format=gray,format=rgb24" "$work/grey.ppm"

rm -rf "$out"
mkdir -p "$out"
ffmpeg -v error -y -i "$work/colour.ppm" "$out/input-colour.png"
ffmpeg -v error -y -i "$work/grey.ppm" "$out/input-grey.png"

# Same fields as OracleCase.parse; the test itself validates the rest.
while read -r name shader input scale planes checks _; do
  case "$checks" in
    pixels | pixels+geometry) ;;
    *) echo "$name: $checks only, no reference"; continue ;;
  esac
  [ -f "$shaders/$shader" ] || { echo "$name: no shader $shaders/$shader" >&2; exit 1; }
  extra=()
  [ "$planes" = yuv ] && extra=(yuv)
  "$work/placebo_oracle" "$work/$input.ppm" "$shaders/$shader" "$work/$name.ppm" \
    $((width * scale)) $((height * scale)) ${extra[@]+"${extra[@]}"}
  ffmpeg -v error -y -i "$work/$name.ppm" "$out/$name.png"
  echo "$name: ${width}x${height} -> $((width * scale))x$((height * scale)) ($planes)"
done < <(sed -e 's/#.*//' -e '/^[[:space:]]*$/d' "$cases")

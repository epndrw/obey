#!/usr/bin/env bash
# Crop and compress bundled backgrounds to the phone's own aspect ratio.
#
# Run after tools/fetch_backgrounds.py.
#
# Two problems this solves:
#  1. Wikimedia's thumbnailer does not reliably honour the requested width, so
#     files came back at the wrong size entirely.
#  2. Resizing by width alone wastes most of the pixels. A phone screen is
#     ~1080x2400 (aspect 0.45). An image resized to 1080 wide is far too short,
#     so ContentScale.Crop scales it UP to cover the height and the result looks
#     soft. Cropping to the target aspect here means the shipped file is exactly
#     what gets drawn, with no runtime upscaling at all.
#
# Usage: tools/normalise_backgrounds.sh <master-dir> <backgrounds-dir>
set -euo pipefail

SRC_DIR="${1:?master dir required}"
OUT_ROOT="${2:?backgrounds dir required}"
QUALITY=90

# Scale so the image COVERS the target box, then centre-crop to exactly it.
render() {
  local master="$1" out="$2" target_w="$3" target_h="$4"

  local src_w src_h dims
  src_w=$(sips -g pixelWidth  "$master" | awk '/pixelWidth/{print $2}')
  src_h=$(sips -g pixelHeight "$master" | awk '/pixelHeight/{print $2}')

  dims=$(python3 -c "
import math
sw, sh, tw, th = $src_w, $src_h, $target_w, $target_h
scale = max(tw / sw, th / sh)
print(max(tw, math.ceil(sw * scale)), max(th, math.ceil(sh * scale)))")
  local scaled_w scaled_h
  scaled_w=$(echo "$dims" | cut -d' ' -f1)
  scaled_h=$(echo "$dims" | cut -d' ' -f2)

  sips --resampleHeightWidth "$scaled_h" "$scaled_w" "$master" --out "$out" >/dev/null
  # sips -c takes height then width, and crops from the centre.
  sips -c "$target_h" "$target_w" "$out" >/dev/null
  sips -s format jpeg -s formatOptions "$QUALITY" "$out" --out "$out" >/dev/null
}

for master in "$SRC_DIR"/*.jpg; do
  base=$(basename "$master" .jpg)
  family="${base%%__*}"
  slug="${base#*__}"
  mkdir -p "$OUT_ROOT/$family"

  # One size only. Cropped to the display aspect it is already pixel-perfect on
  # a 1080-wide phone, which is the overwhelming majority; a 1440x3200 twin
  # doubled the asset weight for a minority of QHD devices that upscale a
  # correctly-cropped 1080 image perfectly acceptably.
  render "$master" "$OUT_ROOT/$family/${slug}_1080.jpg" 1080 2400
done

echo "cropped $(ls "$SRC_DIR" | wc -l | tr -d ' ') images to 1080x2400 @ q$QUALITY"

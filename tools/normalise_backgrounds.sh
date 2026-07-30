#!/usr/bin/env bash
# Resize and recompress bundled backgrounds to the two shipped widths.
#
# Run after tools/fetch_backgrounds.py. Wikimedia's thumbnailer does not always
# honour the requested width (it can hand back the original), and its JPEGs are
# only lightly compressed -- 20 images came to 46MB. This pass guarantees exact
# widths and a sane quality, which brought that to a few MB.
#
# Usage: tools/normalise_backgrounds.sh <master-dir> <backgrounds-dir>
set -euo pipefail

SRC_DIR="${1:?master dir required}"
OUT_ROOT="${2:?backgrounds dir required}"
QUALITY=55

for master in "$SRC_DIR"/*.jpg; do
  base=$(basename "$master" .jpg)
  family="${base%%__*}"
  slug="${base#*__}"
  mkdir -p "$OUT_ROOT/$family"

  for width in 1080 1440; do
    sips --resampleWidth "$width" \
         -s format jpeg \
         -s formatOptions "$QUALITY" \
         "$master" \
         --out "$OUT_ROOT/$family/${slug}_${width}.jpg" >/dev/null
  done
done

echo "normalised $(ls "$SRC_DIR" | wc -l | tr -d ' ') images to 1080w + 1440w @ q$QUALITY"

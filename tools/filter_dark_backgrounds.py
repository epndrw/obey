#!/usr/bin/env python3
"""
Keep only the DARK backgrounds.

A bright photograph makes the whole launcher glare, and it forces near-black
text over a busy mid-tone image, which is unreadable however much scrim is
applied. Dark backgrounds let the UI settle on light text, which is both calmer
and much easier to keep legible.

Uses the same WCAG luminance curve as the app's TextLegibility, so the numbers
here and the numbers the app computes agree by construction.

Usage: python3 tools/filter_dark_backgrounds.py <backgrounds-dir> [--keep 5]
"""

import argparse
import os
import struct
import subprocess
import sys

# Above this luminance in ANY band, an image reads as bright on a phone.
MAX_BAND_LUMINANCE = 0.30


def _srgb_to_linear(value: int) -> float:
    s = value / 255.0
    return s / 12.92 if s <= 0.03928 else ((s + 0.055) / 1.055) ** 2.4


def band_luminances(path: str, bands: int = 8) -> list:
    """
    Average luminance of each horizontal band, top to bottom.

    Resizing to 1 pixel wide by N tall makes each pixel the arithmetic mean of
    one band, so no cropping is needed. That matters: `sips --cropOffset` is
    silently ignored on this platform and produced wrong numbers when tried.
    """
    tmp = "/tmp/_obey_bands.bmp"
    subprocess.run(
        [
            "sips", "--resampleHeightWidth", str(bands), "1",
            "-s", "format", "bmp", path, "--out", tmp,
        ],
        check=True, capture_output=True,
    )

    with open(tmp, "rb") as handle:
        data = handle.read()
    if data[:2] != b"BM":
        raise ValueError("not a BMP")

    offset = struct.unpack_from("<I", data, 10)[0]
    # A negative height in the header means rows are stored top-down, which is
    # what sips writes. Checked rather than assumed: BMP is classically
    # bottom-up, and guessing would silently mislabel which band is the sky.
    top_down = struct.unpack_from("<i", data, 22)[0] < 0
    stride = 4  # 24-bit BMP rows pad to 4 bytes; one pixel per row here.

    results = []
    for row in range(bands):
        base = offset + row * stride
        blue, green, red = data[base], data[base + 1], data[base + 2]
        results.append(
            0.2126 * _srgb_to_linear(red)
            + 0.7152 * _srgb_to_linear(green)
            + 0.0722 * _srgb_to_linear(blue)
        )
    return results if top_down else list(reversed(results))


def worst_band(path: str) -> float:
    """
    The BRIGHTEST band, not the overall average.

    An overall mean is misleading: a waterfall shot averaged 0.22 while looking
    glaring, because its bright sky sits exactly where the clock is drawn and
    dark foliage lower down pulled the number back. One tone now drives the
    whole screen, so the worst band is the one that has to be acceptable.
    """
    return max(band_luminances(path))


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("root")
    parser.add_argument("--keep", type=int, default=5)
    args = parser.parse_args()

    for family in sorted(os.listdir(args.root)):
        family_dir = os.path.join(args.root, family)
        if not os.path.isdir(family_dir):
            continue

        scored = []
        for name in sorted(os.listdir(family_dir)):
            if not name.endswith(".jpg"):
                continue
            path = os.path.join(family_dir, name)
            try:
                scored.append((worst_band(path), path, name))
            except Exception as error:  # noqa: BLE001
                print(f"  ! could not measure {name}: {error}", file=sys.stderr)

        scored.sort()
        dark = [row for row in scored if row[0] <= MAX_BAND_LUMINANCE][: args.keep]
        keep = {row[1] for row in dark}

        print(f"\n{family}: measured {len(scored)}, keeping {len(dark)}")
        for luminance, _, name in dark:
            print(f"  keep  {luminance:.3f}  {name[:52]}")
        for luminance, path, name in scored:
            if path not in keep:
                print(f"  drop  {luminance:.3f}  {name[:52]}")
                os.remove(path)

    return 0


if __name__ == "__main__":
    sys.exit(main())

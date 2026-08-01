#!/usr/bin/env python3
"""
Fetch CC0 / public-domain background images from Wikimedia Commons.

LICENCE SAFETY IS THE ENTIRE POINT OF THIS SCRIPT.

A file is downloaded only if Commons' own machine-readable licence field says
CC0 or public domain. Anything else -- including CC BY and CC BY-SA, which are
free but NOT public domain -- is rejected and logged. If the API doesn't return
a licence at all, the file is rejected.

Images are pulled through Wikimedia's thumbnailer at exactly the widths we ship,
so we never download multi-megabyte originals.

Usage:
    python3 tools/fetch_backgrounds.py [--per-family 10]
"""

import argparse
import json
import os
import re
import sys
import time
import urllib.parse
import urllib.request

API = "https://commons.wikimedia.org/w/api.php"
USER_AGENT = "ObeyLauncher/0.1 (background asset fetcher; contact: project maintainer)"
OUT_ROOT = "app/src/main/assets/backgrounds"
WIDTHS = (1080, 1440)

# The phone is 1080x2316 (aspect ~0.47). A landscape source cropped to that
# loses most of its pixels, which is why the first batch looked soft. Require
# portrait-ish sources and enough height to survive the crop.
MAX_ASPECT = 0.95          # width / height; below 1.0 means taller than wide
MIN_SOURCE_HEIGHT = 2200

# Only these count as "safe to bundle". CC BY / CC BY-SA are deliberately absent:
# they are free licences but they are not public domain and carry attribution
# and share-alike obligations we are not set up to honour inside an app.
ACCEPTED_EXACT = {"cc0", "cc-zero"}
ACCEPTED_PREFIXES = ("pd", "public")

FAMILIES = {
    # Subjects that are naturally vertical AND naturally dark, so the source is
    # portrait and the finished screen is calm rather than glaring. Bright
    # daylight scenes are filtered out again after download by measured
    # luminance -- see tools/filter_dark_backgrounds.py.
    "nature_photo": [
        "incategory:CC-Zero night sky stars",
        "incategory:CC-Zero forest dark trees",
        "incategory:CC-Zero cave interior",
        "incategory:CC-Zero canyon shadow wall",
        "incategory:CC-Zero rock texture dark",
        "incategory:CC-Zero storm clouds dark",
        "incategory:CC-Zero waterfall shade",
        "incategory:CC-Zero mountain dusk silhouette",
        "incategory:CC-Zero tree bark texture",
        "incategory:CC-Zero basalt columns",
    ],
    "nature_illustrated": [
        "incategory:CC-Zero botanical illustration plant",
        "incategory:CC-Zero woodblock print night",
        "incategory:CC-Zero engraving tree nature",
        "incategory:CC-Zero japanese print mountain",
        "incategory:CC-Zero herbarium drawing flower",
        "incategory:CC-Zero bird illustration plate",
    ],
}


def fetch(url, timeout=60, attempts=5):
    """GET with backoff. Wikimedia returns 429 readily, so respect it."""
    delay = 2.0
    last_error = None
    for _ in range(attempts):
        request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
        try:
            with urllib.request.urlopen(request, timeout=timeout) as response:
                return response.read()
        except urllib.error.HTTPError as error:
            last_error = error
            if error.code in (429, 503):
                time.sleep(delay)
                delay *= 2
                continue
            raise
        except Exception as error:  # noqa: BLE001
            last_error = error
            time.sleep(delay)
            delay *= 2
    raise last_error


def api_get(params):
    params = dict(params, format="json")
    url = f"{API}?{urllib.parse.urlencode(params)}"
    return json.loads(fetch(url, timeout=40).decode("utf-8"))


def strip_html(value):
    if not value:
        return ""
    text = re.sub(r"<[^>]+>", "", value)
    return " ".join(text.split())


def licence_is_public_domain(license_value, usage_terms):
    """Strict: only an explicit CC0/PD marker passes."""
    value = (license_value or "").strip().lower()
    if not value:
        return False
    if value in ACCEPTED_EXACT:
        return True
    if value.startswith(ACCEPTED_PREFIXES):
        return True
    # Last resort: an unambiguous phrase in the usage terms.
    terms = (usage_terms or "").strip().lower()
    return terms in {"public domain", "cc0", "creative commons zero, public domain dedication"}


def search_family(queries, wanted, rejected_log):
    """Return up to `wanted` accepted candidates for one family."""
    seen = set()
    accepted = []

    for query in queries:
        if len(accepted) >= wanted:
            break
        try:
            payload = api_get({
                "action": "query",
                "generator": "search",
                "gsrsearch": query,
                "gsrnamespace": 6,
                "gsrlimit": 25,
                "prop": "imageinfo",
                "iiprop": "url|extmetadata|size|mime|dimensions",
                "iiurlwidth": max(WIDTHS),
            })
        except Exception as error:  # noqa: BLE001 - network is best-effort here
            print(f"  ! query failed ({query}): {error}", file=sys.stderr)
            continue

        for page in (payload.get("query", {}).get("pages", {}) or {}).values():
            if len(accepted) >= wanted:
                break

            title = page.get("title", "")
            if title in seen:
                continue
            seen.add(title)

            info_list = page.get("imageinfo") or []
            if not info_list:
                continue
            info = info_list[0]
            meta = info.get("extmetadata", {})

            license_value = meta.get("License", {}).get("value")
            usage_terms = meta.get("UsageTerms", {}).get("value")

            if not licence_is_public_domain(license_value, usage_terms):
                rejected_log.append((title, license_value or "no licence field"))
                continue

            if (info.get("mime") or "") not in ("image/jpeg", "image/png"):
                rejected_log.append((title, f"unsupported mime {info.get('mime')}"))
                continue

            width = info.get("width") or 0
            height = info.get("height") or 0
            if width < max(WIDTHS):
                rejected_log.append((title, f"too small ({width}px wide)"))
                continue
            if height < MIN_SOURCE_HEIGHT:
                rejected_log.append((title, f"not tall enough ({height}px)"))
                continue
            aspect = width / height if height else 99
            if aspect > MAX_ASPECT:
                rejected_log.append((title, f"too wide (aspect {aspect:.2f})"))
                continue

            thumb = info.get("thumburl")
            if not thumb:
                rejected_log.append((title, "no thumbnail available"))
                continue

            accepted.append({
                "title": title,
                "descriptionurl": info.get("descriptionurl", ""),
                "artist": strip_html(meta.get("Artist", {}).get("value")) or "Unknown",
                "license_short": strip_html(
                    meta.get("LicenseShortName", {}).get("value")
                ) or license_value,
                "license_value": license_value,
                "thumb_max": thumb,
            })
        time.sleep(1.0)

    return accepted


def thumb_url_for_width(max_width_url, width):
    """
    Wikimedia thumb URLs embed the width as `<n>px-<name>`, so the other size can
    be derived by substitution instead of a second API round trip. That matters:
    the per-file lookup is what triggered rate limiting.
    """
    if width == max(WIDTHS):
        return max_width_url
    return re.sub(rf"/{max(WIDTHS)}px-", f"/{width}px-", max_width_url)


def slugify(title):
    name = title.removeprefix("File:")
    name = os.path.splitext(name)[0]
    name = re.sub(r"[^A-Za-z0-9]+", "_", name).strip("_").lower()
    return name[:48] or "image"


def download(url, destination):
    # Resume support: re-running after a rate-limit stall shouldn't refetch.
    if os.path.exists(destination) and os.path.getsize(destination) > 0:
        return 0
    data = fetch(url, timeout=90)
    with open(destination, "wb") as handle:
        handle.write(data)
    return len(data)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--per-family", type=int, default=10)
    args = parser.parse_args()

    manifest = {}
    rejected = []
    total_bytes = 0

    for family, queries in FAMILIES.items():
        print(f"\n=== {family} ===")
        candidates = search_family(queries, args.per_family, rejected)
        print(f"  {len(candidates)} licence-verified candidates")

        family_dir = os.path.join(OUT_ROOT, family)
        os.makedirs(family_dir, exist_ok=True)

        entries = []
        for candidate in candidates:
            slug = slugify(candidate["title"])
            ok = True
            for width in WIDTHS:
                url = thumb_url_for_width(candidate["thumb_max"], width)
                target = os.path.join(family_dir, f"{slug}_{width}.jpg")
                try:
                    total_bytes += download(url, target)
                except Exception as error:  # noqa: BLE001
                    print(f"  ! download failed {slug}@{width}: {error}", file=sys.stderr)
                    ok = False
                    break
                time.sleep(0.8)

            if ok:
                entries.append(dict(candidate, slug=slug))
                print(f"  + {slug}  [{candidate['license_short']}]")

        manifest[family] = entries

    write_licenses(manifest, rejected)

    counts = ", ".join(f"{k}={len(v)}" for k, v in manifest.items())
    print(f"\nBUNDLED: {counts}")
    print(f"REJECTED (licence or size): {len(rejected)}")
    print(f"TOTAL DOWNLOAD: {total_bytes / 1048576:.1f} MB")

    with open(os.path.join(OUT_ROOT, "manifest.json"), "w", encoding="utf-8") as handle:
        json.dump(
            {
                family: [
                    {"slug": e["slug"], "family": family} for e in entries
                ]
                for family, entries in manifest.items()
            },
            handle,
            indent=1,
        )
    return 0


def write_licenses(manifest, rejected):
    lines = [
        "# Bundled background images",
        "",
        "Generated by `tools/fetch_backgrounds.py`. Do not edit by hand.",
        "",
        "Every file below was accepted **only** because Wikimedia Commons'",
        "machine-readable licence field reported CC0 or public domain. CC BY and",
        "CC BY-SA files are rejected by the fetcher: they are free licences, but",
        "they are not public domain and carry obligations this project does not",
        "meet inside a shipped app.",
        "",
        "Each image ships at two widths: `<slug>_1080.jpg` and `<slug>_1440.jpg`.",
        "",
    ]

    for family, entries in manifest.items():
        lines += [f"## {family}", ""]
        if not entries:
            lines += ["_No images bundled._", ""]
            continue
        lines += [
            "| File | Author | Licence | Source |",
            "| --- | --- | --- | --- |",
        ]
        for entry in entries:
            author = entry["artist"].replace("|", "/")[:70]
            lines.append(
                f"| `{entry['slug']}` | {author} | {entry['license_short']} "
                f"| {entry['descriptionurl']} |"
            )
        lines.append("")

    if rejected:
        lines += [
            "## Rejected during fetch",
            "",
            "Kept for auditability: these were considered and refused.",
            "",
            "| File | Reason |",
            "| --- | --- |",
        ]
        for title, reason in rejected[:60]:
            lines.append(f"| {title} | {reason} |")
        lines.append("")

    os.makedirs(OUT_ROOT, exist_ok=True)
    with open(os.path.join(OUT_ROOT, "LICENSES.md"), "w", encoding="utf-8") as handle:
        handle.write("\n".join(lines))


if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
"""
Build one downloadable Bible pack.

Usage:
    python3 tools/build_language_pack.py <source.json> <CODE> <language> <name> <licence>
    python3 tools/build_language_pack.py --update-catalogue <base-url>

Produces build/packs/bible_<CODE>.db.gz plus the metadata the app needs
(SHA-256, byte size), and can write that metadata back into
app/src/main/assets/language_packs.json.

ONLY PUBLIC DOMAIN TRANSLATIONS. The licence string is recorded in the pack, in
the catalogue, and in assets/bible/LICENSES.md, and LanguagePackTest fails the
build if a pack ever claims anything else. If you cannot state plainly that a
translation is public domain, do not build a pack for it.

The pack is the same schema as the bundled English Bible (translations / books /
chapters / verses + an FTS4 index) but holds exactly one translation, so a
language can be deleted on its own.
"""

import argparse
import gzip
import hashlib
import json
import os
import shutil
import sqlite3
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(HERE)
CATALOGUE = os.path.join(REPO, "app/src/main/assets/language_packs.json")
OUT_DIR = os.path.join(REPO, "build/packs")

# Reuse the canonical book table from the bundled-Bible builder so the two can
# never disagree about book numbering.
sys.path.insert(0, HERE)
from build_bible_db import build  # noqa: E402


def sha256_of(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def build_pack(source, code, language, name, licence):
    if "public domain" not in licence.lower():
        sys.exit(
            f"refusing to build '{code}': licence is {licence!r}.\n"
            "Only public-domain translations may be packaged."
        )

    os.makedirs(OUT_DIR, exist_ok=True)
    db_path = os.path.join(OUT_DIR, f"bible_{code}.db")
    if os.path.exists(db_path):
        os.remove(db_path)

    books, chapters, verses = build(
        source, code, db_path, licence=licence, localised_book_names=True,
        book_name_language=language,
    )
    if books != 66:
        sys.exit(f"refusing to ship '{code}': {books} books, expected 66")

    # Shrink before shipping: the FTS index leaves plenty of free pages.
    connection = sqlite3.connect(db_path)
    connection.execute("VACUUM")
    connection.close()

    gz_path = db_path + ".gz"
    with open(db_path, "rb") as raw, gzip.open(gz_path, "wb", compresslevel=9) as packed:
        shutil.copyfileobj(raw, packed)

    meta = {
        "books": books,
        "chapters": chapters,
        "verses": verses,
        "translationCode": code,
        "languageTag": language,
        "licence": licence,
        "sizeBytes": os.path.getsize(gz_path),
        "sha256": sha256_of(gz_path),
        "rawBytes": os.path.getsize(db_path),
    }
    print(json.dumps(meta, indent=2, ensure_ascii=False))
    print(f"\nwrote {gz_path}")
    return meta


def update_catalogue(base_url):
    """Fill url/sha256/sizeBytes for every pack already built in build/packs."""
    with open(CATALOGUE, encoding="utf-8") as handle:
        catalogue = json.load(handle)

    updated = []
    for pack in catalogue["packs"]:
        code = pack["translationCode"]
        gz_path = os.path.join(OUT_DIR, f"bible_{code}.db.gz")
        if not os.path.exists(gz_path):
            continue
        pack["url"] = f"{base_url.rstrip('/')}/bible_{code}.db.gz"
        pack["sha256"] = sha256_of(gz_path)
        pack["sizeBytes"] = os.path.getsize(gz_path)
        updated.append(code)

    with open(CATALOGUE, "w", encoding="utf-8") as handle:
        json.dump(catalogue, handle, indent=2, ensure_ascii=False)
        handle.write("\n")

    print(f"catalogue updated for: {', '.join(updated) or '(nothing built yet)'}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--update-catalogue", metavar="BASE_URL")
    parser.add_argument("source", nargs="?")
    parser.add_argument("code", nargs="?")
    parser.add_argument("language", nargs="?")
    parser.add_argument("name", nargs="?")
    parser.add_argument("licence", nargs="?", default="Public domain")
    args = parser.parse_args()

    if args.update_catalogue:
        update_catalogue(args.update_catalogue)
        return

    if not all([args.source, args.code, args.language, args.name]):
        parser.error("need <source.json> <CODE> <language> <name> [licence]")

    build_pack(args.source, args.code, args.language, args.name, args.licence)


if __name__ == "__main__":
    main()

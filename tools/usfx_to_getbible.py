#!/usr/bin/env python3
"""
Convert an eBible.org USFX archive into the JSON shape build_bible_db.py reads.

Usage:
    python3 tools/usfx_to_getbible.py <unzipped_usfx_dir> <out.json> [--language NAME]

Why this exists: getbible.net has no public-domain text for several languages we
need. eBible.org does — including the complete Kulis & Puliuj Ukrainian Bible,
which getbible only carries as a New Testament. Rather than teach the database
builder a second input format, this normalises USFX into the same structure, so
there is still exactly one code path that writes a Bible.

Footnotes and cross-references are dropped. They are editorial apparatus, not
scripture, and splicing them into verse text would corrupt every quote.
"""

import argparse
import json
import os
import re
import sys
import xml.etree.ElementTree as ET

# USFM book codes in canonical order. Index + 1 is the book number the rest of
# the app uses, matching BOOKS in build_bible_db.py.
USFM_ORDER = [
    "GEN", "EXO", "LEV", "NUM", "DEU", "JOS", "JDG", "RUT", "1SA", "2SA",
    "1KI", "2KI", "1CH", "2CH", "EZR", "NEH", "EST", "JOB", "PSA", "PRO",
    "ECC", "SNG", "ISA", "JER", "LAM", "EZK", "DAN", "HOS", "JOL", "AMO",
    "OBA", "JON", "MIC", "NAM", "HAB", "ZEP", "HAG", "ZEC", "MAL",
    "MAT", "MRK", "LUK", "JHN", "ACT", "ROM", "1CO", "2CO", "GAL", "EPH",
    "PHP", "COL", "1TH", "2TH", "1TI", "2TI", "TIT", "PHM", "HEB", "JAS",
    "1PE", "2PE", "1JN", "2JN", "3JN", "JUD", "REV",
]
BOOK_NUMBER = {code: index + 1 for index, code in enumerate(USFM_ORDER)}

# Footnotes, cross-references and their inner text. Everything inside is
# editorial; the tail after them is still scripture and is kept.
SKIP_SUBTREES = {"f", "x", "fe", "ef", "ex", "fig", "note", "rem"}

# Structural markers that end a verse rather than contribute words to it.
NON_TEXT = {"c", "v", "ve", "id", "ide", "h", "toc", "s", "ms", "d", "r", "sp", "b", "cl"}


class Collector:
    """Accumulates verse text as the document is walked in order."""

    def __init__(self):
        self.chapters = {}
        self.chapter = None
        self.verse = None
        self.buffer = []

    def add(self, text):
        if text and self.verse is not None:
            self.buffer.append(text)

    def flush(self):
        if self.chapter is not None and self.verse is not None:
            text = " ".join("".join(self.buffer).split())
            if text:
                existing = self.chapters.setdefault(self.chapter, {})
                # A verse can be interrupted by a paragraph break and resume;
                # join rather than overwrite so nothing is silently lost.
                existing[self.verse] = (existing.get(self.verse, "") + " " + text).strip()
        self.buffer = []


def first_number(value):
    """Verse ids can be ranges ("1-2") or have letters ("6a")."""
    match = re.search(r"\d+", value or "")
    return int(match.group()) if match else None


def walk(element, collector):
    for child in element:
        tag = child.tag

        if tag in SKIP_SUBTREES:
            # Drop the footnote itself but keep what follows it.
            collector.add(child.tail)
            continue

        if tag == "c":
            collector.flush()
            collector.chapter = first_number(child.get("id"))
            collector.verse = None
        elif tag == "v":
            collector.flush()
            collector.verse = first_number(child.get("id"))
        elif tag == "ve":
            collector.flush()
            collector.verse = None
        elif tag in NON_TEXT:
            collector.flush()
        else:
            collector.add(child.text)
            walk(child, collector)

        collector.add(child.tail)


def load_book_names(directory):
    path = os.path.join(directory, "BookNames.xml")
    if not os.path.exists(path):
        return {}
    root = ET.parse(path).getroot()
    names = {}
    for book in root.findall("book"):
        code = book.get("code")
        # "short" is what belongs in a reference line; fall back sensibly.
        label = book.get("short") or book.get("abbr") or book.get("long")
        if code and label:
            names[code] = label.strip()
    return names


def convert(directory, language):
    usfx_files = [f for f in os.listdir(directory) if f.endswith("_usfx.xml")]
    if not usfx_files:
        sys.exit(f"no *_usfx.xml in {directory}")

    root = ET.parse(os.path.join(directory, usfx_files[0])).getroot()
    names = load_book_names(directory)

    books = []
    for book in root.findall("book"):
        code = book.get("id")
        number = BOOK_NUMBER.get(code)
        if number is None:
            continue  # deuterocanon and front matter

        collector = Collector()
        collector.add(book.text)
        walk(book, collector)
        collector.flush()

        chapters = []
        for chapter_number in sorted(collector.chapters):
            verses = collector.chapters[chapter_number]
            chapters.append({
                "chapter": chapter_number,
                "verses": [
                    {"verse": v, "text": verses[v]} for v in sorted(verses) if verses[v]
                ],
            })
        chapters = [c for c in chapters if c["verses"]]
        if not chapters:
            continue

        books.append({
            "nr": number,
            "name": names.get(code, code),
            "chapters": chapters,
        })

    books.sort(key=lambda b: b["nr"])
    return {"translation": language, "language": language, "books": books}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory")
    parser.add_argument("out")
    parser.add_argument("--language", default="Unknown")
    args = parser.parse_args()

    payload = convert(args.directory, args.language)
    with open(args.out, "w", encoding="utf-8") as handle:
        json.dump(payload, handle, ensure_ascii=False)

    total_verses = sum(len(c["verses"]) for b in payload["books"] for c in b["chapters"])
    total_chapters = sum(len(b["chapters"]) for b in payload["books"])
    print(f"{len(payload['books'])} books, {total_chapters} chapters, {total_verses} verses")


if __name__ == "__main__":
    main()

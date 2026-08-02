#!/usr/bin/env python3
"""
Build the bundled Bible SQLite database from a getbible.net v2 JSON dump.

Usage:
    python3 tools/build_bible_db.py <source.json> <TRANSLATION_CODE> [--out app/src/main/assets/bible/bible.db]

The schema is multi-translation from day one, so adding KJV or BSB later is
purely a data operation -- run this script again against the new JSON with a
different code. No schema migration required.

Only public-domain translations may be added. See LICENSES.md.
"""

import argparse
import json
import os
import sqlite3
import sys

# Canonical 66-book order with OSIS ids. Book numbers match getbible's "nr".
# Some getbible translations carry English book names even though the verses are
# translated -- Polish polgdanska is one. The app renders every reference from
# this table, so an English name here means "1 Peter 4" above Polish scripture.
# Supply the names explicitly for those languages.
BOOK_NAME_OVERRIDES = {
    "pl": [
        "Rodzaju", "Wyjścia", "Kapłańska", "Liczb", "Powtórzonego Prawa",
        "Jozuego", "Sędziów", "Rut", "1 Samuela", "2 Samuela",
        "1 Królewska", "2 Królewska", "1 Kronik", "2 Kronik", "Ezdrasza",
        "Nehemiasza", "Estery", "Hioba", "Psalmy", "Przysłów",
        "Kaznodziei", "Pieśń nad Pieśniami", "Izajasza", "Jeremiasza",
        "Lamentacje", "Ezechiela", "Daniela", "Ozeasza", "Joela", "Amosa",
        "Abdiasza", "Jonasza", "Micheasza", "Nahuma", "Habakuka",
        "Sofoniasza", "Aggeusza", "Zachariasza", "Malachiasza",
        "Mateusza", "Marka", "Łukasza", "Jana", "Dzieje Apostolskie",
        "Rzymian", "1 Koryntian", "2 Koryntian", "Galatów", "Efezjan",
        "Filipian", "Kolosan", "1 Tesaloniczan", "2 Tesaloniczan",
        "1 Tymoteusza", "2 Tymoteusza", "Tytusa", "Filemona",
        "Hebrajczyków", "Jakuba", "1 Piotra", "2 Piotra", "1 Jana",
        "2 Jana", "3 Jana", "Judy", "Objawienie",
    ],
}

BOOKS = [
    ("Gen", "Genesis", "OT"), ("Exod", "Exodus", "OT"), ("Lev", "Leviticus", "OT"),
    ("Num", "Numbers", "OT"), ("Deut", "Deuteronomy", "OT"), ("Josh", "Joshua", "OT"),
    ("Judg", "Judges", "OT"), ("Ruth", "Ruth", "OT"), ("1Sam", "1 Samuel", "OT"),
    ("2Sam", "2 Samuel", "OT"), ("1Kgs", "1 Kings", "OT"), ("2Kgs", "2 Kings", "OT"),
    ("1Chr", "1 Chronicles", "OT"), ("2Chr", "2 Chronicles", "OT"), ("Ezra", "Ezra", "OT"),
    ("Neh", "Nehemiah", "OT"), ("Esth", "Esther", "OT"), ("Job", "Job", "OT"),
    ("Ps", "Psalms", "OT"), ("Prov", "Proverbs", "OT"), ("Eccl", "Ecclesiastes", "OT"),
    ("Song", "Song of Solomon", "OT"), ("Isa", "Isaiah", "OT"), ("Jer", "Jeremiah", "OT"),
    ("Lam", "Lamentations", "OT"), ("Ezek", "Ezekiel", "OT"), ("Dan", "Daniel", "OT"),
    ("Hos", "Hosea", "OT"), ("Joel", "Joel", "OT"), ("Amos", "Amos", "OT"),
    ("Obad", "Obadiah", "OT"), ("Jonah", "Jonah", "OT"), ("Mic", "Micah", "OT"),
    ("Nah", "Nahum", "OT"), ("Hab", "Habakkuk", "OT"), ("Zeph", "Zephaniah", "OT"),
    ("Hag", "Haggai", "OT"), ("Zech", "Zechariah", "OT"), ("Mal", "Malachi", "OT"),
    ("Matt", "Matthew", "NT"), ("Mark", "Mark", "NT"), ("Luke", "Luke", "NT"),
    ("John", "John", "NT"), ("Acts", "Acts", "NT"), ("Rom", "Romans", "NT"),
    ("1Cor", "1 Corinthians", "NT"), ("2Cor", "2 Corinthians", "NT"),
    ("Gal", "Galatians", "NT"), ("Eph", "Ephesians", "NT"), ("Phil", "Philippians", "NT"),
    ("Col", "Colossians", "NT"), ("1Thess", "1 Thessalonians", "NT"),
    ("2Thess", "2 Thessalonians", "NT"), ("1Tim", "1 Timothy", "NT"),
    ("2Tim", "2 Timothy", "NT"), ("Titus", "Titus", "NT"), ("Phlm", "Philemon", "NT"),
    ("Heb", "Hebrews", "NT"), ("Jas", "James", "NT"), ("1Pet", "1 Peter", "NT"),
    ("2Pet", "2 Peter", "NT"), ("1John", "1 John", "NT"), ("2John", "2 John", "NT"),
    ("3John", "3 John", "NT"), ("Jude", "Jude", "NT"), ("Rev", "Revelation", "NT"),
]

LICENSES = {
    "WEB": "Public domain. Copyright waived by eBible.org.",
    "KJV": "Public domain.",
    "BSB": "Public domain (Berean Standard Bible).",
}

SCHEMA = """
PRAGMA journal_mode = DELETE;

CREATE TABLE translations (
    id          INTEGER PRIMARY KEY,
    code        TEXT NOT NULL UNIQUE,
    name        TEXT NOT NULL,
    language    TEXT NOT NULL,
    license     TEXT NOT NULL
);

CREATE TABLE books (
    id             INTEGER PRIMARY KEY,
    translation_id INTEGER NOT NULL REFERENCES translations(id),
    number         INTEGER NOT NULL,
    osis           TEXT NOT NULL,
    name           TEXT NOT NULL,
    testament      TEXT NOT NULL,
    UNIQUE(translation_id, number)
);

CREATE TABLE chapters (
    id          INTEGER PRIMARY KEY,
    book_id     INTEGER NOT NULL REFERENCES books(id),
    number      INTEGER NOT NULL,
    verse_count INTEGER NOT NULL,
    UNIQUE(book_id, number)
);

CREATE TABLE verses (
    id             INTEGER PRIMARY KEY,
    translation_id INTEGER NOT NULL REFERENCES translations(id),
    book_number    INTEGER NOT NULL,
    chapter        INTEGER NOT NULL,
    verse          INTEGER NOT NULL,
    text           TEXT NOT NULL,
    UNIQUE(translation_id, book_number, chapter, verse)
);

CREATE INDEX idx_verses_ref ON verses(translation_id, book_number, chapter, verse);

-- External-content FTS4: the index points at verses rather than duplicating the
-- text, which keeps the shipped asset substantially smaller.
CREATE VIRTUAL TABLE verses_fts USING fts4(content="verses", text);
"""


def build(source_path, code, out_path, licence=None, localised_book_names=False,
          book_name_language=None):
    """
    Build a single-translation Bible database.

    localised_book_names matters for anything but English. The app renders a
    verse reference by looking the book name up out of this very table, which is
    what makes "Filipským 4:13" appear once the Czech pack is installed. Writing
    the canonical English name into a Czech pack would leave every reference in
    the app stuck in English.
    """
    with open(source_path, encoding="utf-8") as handle:
        payload = json.load(handle)

    if os.path.exists(out_path):
        os.remove(out_path)

    db = sqlite3.connect(out_path)
    db.executescript(SCHEMA)

    db.execute(
        "INSERT INTO translations(code, name, language, license) VALUES (?,?,?,?)",
        (code, payload.get("translation", code), payload.get("language", "English"),
         licence or LICENSES.get(code, "UNKNOWN - verify before shipping")),
    )
    translation_id = db.execute(
        "SELECT id FROM translations WHERE code = ?", (code,)
    ).fetchone()[0]

    verse_rows = []
    total_chapters = 0
    total_books = 0

    for book in payload["books"]:
        # Some translations ship a wider canon than the 66 Protestant books --
        # the Russian Synodal carries the deuterocanon and numbers books up to
        # 82, and one entry has no number at all. The curated verse corpus only
        # ever references the 66, and mixing canons would shift book numbering
        # for everything downstream, so anything outside that range is skipped.
        if book.get("nr") is None:
            continue
        number = int(book["nr"])
        if not 1 <= number <= len(BOOKS):
            continue
        osis, canonical_name, testament = BOOKS[number - 1]
        book_name = canonical_name
        if localised_book_names:
            # getbible carries the book's name in the translation's own
            # language; fall back to canonical only when it is absent. Strip a
            # stray BOM too -- one source begins its first name with U+FEFF,
            # which renders as an invisible box before "创世记".
            book_name = (book.get("name") or "").strip().lstrip("\ufeff") or canonical_name

        override = BOOK_NAME_OVERRIDES.get(book_name_language)
        if override:
            book_name = override[number - 1]

        db.execute(
            "INSERT INTO books(translation_id, number, osis, name, testament) "
            "VALUES (?,?,?,?,?)",
            (translation_id, number, osis, book_name, testament),
        )
        total_books += 1
        book_id = db.execute(
            "SELECT id FROM books WHERE translation_id=? AND number=?",
            (translation_id, number),
        ).fetchone()[0]

        for chapter in book["chapters"]:
            chapter_number = int(chapter["chapter"])
            verses = chapter["verses"]
            total_chapters += 1
            db.execute(
                "INSERT INTO chapters(book_id, number, verse_count) VALUES (?,?,?)",
                (book_id, chapter_number, len(verses)),
            )
            for verse in verses:
                verse_rows.append((
                    translation_id, number, chapter_number,
                    int(verse["verse"]), " ".join(verse["text"].split()),
                ))

    db.executemany(
        "INSERT INTO verses(translation_id, book_number, chapter, verse, text) "
        "VALUES (?,?,?,?,?)",
        verse_rows,
    )

    db.execute("INSERT INTO verses_fts(docid, text) SELECT id, text FROM verses")
    db.commit()
    db.execute("VACUUM")
    db.commit()
    db.close()

    # Count what was actually written, not what the source offered: a wider
    # canon is filtered above, so the two differ.
    return total_books, total_chapters, len(verse_rows)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("source")
    parser.add_argument("code")
    parser.add_argument("--out", default="app/src/main/assets/bible/bible.db")
    args = parser.parse_args()

    books, chapters, verses = build(args.source, args.code.upper(), args.out)
    size_mb = os.path.getsize(args.out) / (1024 * 1024)
    print(f"{args.code.upper()}: {books} books, {chapters} chapters, {verses} verses")
    print(f"wrote {args.out} ({size_mb:.1f} MB)")
    return 0


if __name__ == "__main__":
    sys.exit(main())

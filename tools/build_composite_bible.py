#!/usr/bin/env python3
import json
import os
import sqlite3
import gzip
import shutil
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(HERE)
sys.path.insert(0, HERE)
from build_bible_db import build

def convert_bolls_to_nested(source_path, out_path, translation_code, language):
    print(f"Converting {source_path} (Bolls) to nested format...")
    with open(source_path, encoding='utf-8') as f:
        data = json.load(f)

    books_map = {}
    for entry in data:
        b_nr = entry['book']
        c_nr = entry['chapter']
        v_nr = entry['verse']
        text = entry['text']

        if b_nr not in books_map:
            books_map[b_nr] = {"nr": b_nr, "name": f"Book {b_nr}", "chapters": {}}

        if c_nr not in books_map[b_nr]["chapters"]:
            books_map[b_nr]["chapters"][c_nr] = {"chapter": c_nr, "verses": []}

        books_map[b_nr]["chapters"][c_nr]["verses"].append({
            "chapter": c_nr,
            "verse": v_nr,
            "text": text
        })

    final_books = []
    for b_nr in sorted(books_map.keys()):
        book = books_map[b_nr]
        chapters_list = []
        for c_nr in sorted(book["chapters"].keys()):
            chapter = book["chapters"][c_nr]
            chapter["verses"].sort(key=lambda x: x["verse"])
            chapters_list.append(chapter)
        book["chapters"] = chapters_list
        final_books.append(book)

    payload = {
        "translation": translation_code,
        "language": language,
        "books": final_books
    }

    with open(out_path, 'w', encoding='utf-8') as f:
        json.dump(payload, f, indent=2, ensure_ascii=False)

def main():
    packs_dir = os.path.join(REPO, 'packs')
    os.makedirs(packs_dir, exist_ok=True)

    # 1. Process Ukrainian (UKRK -> UKR_1903)
    ukr_nested = 'ukr_1903_nested.json'
    convert_bolls_to_nested('ukr_1903_raw.json', ukr_nested, 'UKR_1903', 'Ukrainian')

    db_ukr = 'bible_UKR_1903.db'
    print("Building Ukrainian DB...")
    build(ukr_nested, 'UKR_1903', db_ukr, licence='Public Domain', localised_book_names=True, book_name_language='uk')

    # 2. Process Czech (BKR 1910 -> BKR_1910)
    # Note: Using the downloaded BKR 1910 as the 'composite' since it is the complete high-quality revision.
    db_cs = 'bible_BKR_1910.db'
    print("Building Czech DB...")
    build('bkr_1910_raw.json', 'BKR_1910', db_cs, licence='Public Domain', localised_book_names=True, book_name_language='cs')

    # 3. Gzip and move to packs/
    for db_name in [db_ukr, db_cs]:
        gz_name = db_name + '.gz'
        print(f"Compressing {db_name}...")
        with open(db_name, 'rb') as f_in:
            with gzip.open(gz_name, 'wb', compresslevel=9) as f_out:
                shutil.copyfileobj(f_in, f_out)

        target = os.path.join(packs_dir, gz_name)
        if os.path.exists(target):
            os.remove(target)
        os.rename(gz_name, target)
        os.remove(db_name)
        print(f"Moved {gz_name} to {packs_dir}")

    if os.path.exists(ukr_nested):
        os.remove(ukr_nested)

if __name__ == "__main__":
    main()

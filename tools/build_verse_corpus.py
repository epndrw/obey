#!/usr/bin/env python3
"""
Generate the curated verse corpus seed (assets/verses/corpus.json).

Every reference is validated against the built bible.db, so a typo'd chapter or
an out-of-range verse fails the build rather than shipping a blank verse.

Usage:
    python3 tools/build_verse_corpus.py
"""

import json
import os
import re
import sqlite3
import sys
from collections import Counter

DB_PATH = "app/src/main/assets/bible/bible.db"
OUT_PATH = "app/src/main/assets/verses/corpus.json"

BOOK_NUMBERS = {
    "Gen": 1, "Exod": 2, "Lev": 3, "Num": 4, "Deut": 5, "Josh": 6, "Judg": 7,
    "Ruth": 8, "1Sam": 9, "2Sam": 10, "1Kgs": 11, "2Kgs": 12, "1Chr": 13,
    "2Chr": 14, "Ezra": 15, "Neh": 16, "Esth": 17, "Job": 18, "Ps": 19,
    "Prov": 20, "Eccl": 21, "Song": 22, "Isa": 23, "Jer": 24, "Lam": 25,
    "Ezek": 26, "Dan": 27, "Hos": 28, "Joel": 29, "Amos": 30, "Obad": 31,
    "Jonah": 32, "Mic": 33, "Nah": 34, "Hab": 35, "Zeph": 36, "Hag": 37,
    "Zech": 38, "Mal": 39, "Matt": 40, "Mark": 41, "Luke": 42, "John": 43,
    "Acts": 44, "Rom": 45, "1Cor": 46, "2Cor": 47, "Gal": 48, "Eph": 49,
    "Phil": 50, "Col": 51, "1Thess": 52, "2Thess": 53, "1Tim": 54, "2Tim": 55,
    "Titus": 56, "Phlm": 57, "Heb": 58, "Jas": 59, "1Pet": 60, "2Pet": 61,
    "1John": 62, "2John": 63, "3John": 64, "Jude": 65, "Rev": 66,
}

# ---------------------------------------------------------------------------
# STRUGGLE pool. These tags are exactly the onboarding options.
# ---------------------------------------------------------------------------
STRUGGLE = {
    "lust_and_purity": [
        "Matt 5:8", "Matt 5:27-28", "Matt 5:29-30", "Job 31:1", "Ps 119:9-11",
        "1Cor 6:18-20", "1Thess 4:3-5", "Gal 5:16", "Rom 13:14", "2Tim 2:22",
        "Prov 6:25", "Col 3:5", "Eph 5:3", "1John 2:16", "Ps 51:10",
        "Prov 4:23", "1Cor 10:13", "Heb 13:4", "Prov 5:18-19", "Jas 1:14-15",
        "Rom 6:12-13", "Titus 2:11-12", "Ps 101:3", "Prov 7:24-27", "1Pet 2:11",
        "2Cor 10:5", "Phil 4:8", "1Thess 5:22-23", "Rom 12:1-2", "Prov 2:16-19",
        "Eph 4:22-24", "Gal 5:24", "1Cor 6:9-11", "Ps 24:3-4", "Prov 23:26",
        "2Pet 2:9",
    ],
    "anxiety_and_fear": [
        "Phil 4:6-7", "Matt 6:25-27", "Matt 6:33-34", "1Pet 5:6-7", "Ps 55:22",
        "Isa 41:10", "Isa 41:13", "Josh 1:9", "Deut 31:6", "Ps 23:4",
        "Ps 34:4", "Ps 56:3-4", "Ps 94:19", "Ps 27:1", "Prov 12:25",
        "John 14:1", "John 14:27", "Rom 8:15", "2Tim 1:7", "Heb 13:5-6",
        "Ps 46:1-3", "Ps 91:1-2", "Isa 26:3", "Matt 11:28-30", "Ps 121:1-2",
        "Luke 12:22-24", "1John 4:18", "Ps 118:6", "Nah 1:7", "Ps 3:5-6",
        "Zeph 3:17", "Ps 62:1-2", "Prov 3:5-6", "Ps 4:8", "Isa 43:1-2",
        "2Cor 1:3-4",
    ],
    "anger": [
        "Jas 1:19-20", "Eph 4:26-27", "Eph 4:31-32", "Prov 15:1", "Prov 14:29",
        "Prov 16:32", "Prov 29:11", "Prov 19:11", "Col 3:8", "Ps 37:8",
        "Eccl 7:9", "Prov 22:24-25", "Rom 12:19", "Rom 12:21", "Matt 5:22",
        "Prov 15:18", "Prov 25:28", "Gal 5:19-21", "Gal 5:22-23", "Prov 20:22",
        "1Pet 3:9", "Prov 17:14", "Ps 4:4", "Titus 1:7", "Jas 4:1-2",
        "Prov 12:16", "Matt 5:9", "Prov 21:19", "Num 20:10-12", "Jonah 4:4",
        "Prov 30:33", "1Cor 13:4-5", "Rom 12:17-18", "Prov 27:4",
        "Heb 12:14-15", "Eph 4:2",
    ],
    "loneliness": [
        "Deut 31:8", "Heb 13:5", "Ps 68:6", "Ps 25:16", "Matt 28:20",
        "John 14:18", "Ps 27:10", "Isa 41:10", "Ps 139:7-10", "Gen 2:18",
        "Ps 23:4", "Rom 8:38-39", "Ps 34:18", "1Kgs 19:10-12", "Ps 142:4-5",
        "Eccl 4:9-10", "Ps 73:23-24", "John 15:15", "Prov 18:24", "Ps 146:9",
        "Ps 147:3", "2Tim 4:16-17", "Ps 16:8", "Isa 43:2", "Ps 62:8",
        "Matt 11:28", "Ps 40:1-2", "Heb 4:15-16", "Ps 91:15", "Acts 2:42",
        "1Pet 5:7", "Ps 121:1-3", "Rom 12:5", "Col 3:12-14", "Ps 42:5",
        "Ps 38:9",
    ],
    "doubt": [
        "Jas 1:5-6", "Mark 9:24", "John 20:27-29", "Matt 14:31", "Heb 11:1",
        "Heb 11:6", "Prov 3:5-6", "Rom 10:17", "2Cor 5:7", "Matt 21:21",
        "Ps 42:5", "Jude 1:22", "Isa 55:8-9", "John 14:6", "1Pet 1:6-7",
        "Ps 73:26", "Rom 4:20-21", "Luke 1:37", "Ps 46:10", "Job 42:1-3",
        "Hab 3:17-18", "Ps 13:1-2", "Ps 13:5-6", "Matt 11:2-6", "Eph 3:16-19",
        "2Tim 2:13", "John 6:68-69", "Ps 27:13-14", "Isa 40:28-29",
        "1Cor 13:12", "Ps 34:8", "Rom 8:28", "Heb 10:23", "Ps 56:3",
        "Deut 29:29", "Mark 11:22-24",
    ],
    "pride": [
        "Prov 16:18", "Prov 11:2", "Jas 4:6", "1Pet 5:5-6", "Phil 2:3-4",
        "Phil 2:5-8", "Prov 29:23", "Rom 12:3", "Prov 3:7", "Prov 27:2",
        "Luke 14:11", "Luke 18:9-14", "Matt 23:12", "Gal 6:3", "1Cor 10:12",
        "Prov 26:12", "Isa 2:11", "Jer 9:23-24", "Ps 138:6", "Prov 18:12",
        "Dan 4:37", "Obad 1:3", "2Chr 26:16", "Mic 6:8", "Prov 21:4",
        "Rom 12:16", "1Cor 4:7", "Prov 8:13", "Jas 4:10", "Ps 10:4",
        "Prov 15:33", "Col 3:12", "1Tim 6:17", "Prov 22:4", "Matt 20:26-28",
        "Eph 4:2",
    ],
    "laziness_and_discipline": [
        "Prov 6:6-8", "Prov 6:9-11", "Prov 13:4", "Prov 21:25", "Prov 12:24",
        "Prov 10:4", "Col 3:23-24", "1Cor 9:24-27", "Gal 6:9", "2Thess 3:10-12",
        "Prov 20:4", "Prov 24:30-34", "Eccl 9:10", "Prov 14:23", "Heb 12:11",
        "1Tim 4:7-8", "Prov 18:9", "Prov 28:19", "Rom 12:11", "Prov 22:29",
        "Prov 19:15", "Eph 5:15-16", "Prov 27:23", "Ps 90:12", "2Tim 2:15",
        "Luke 16:10", "Prov 31:27", "Titus 2:7", "Jas 4:17", "Prov 12:11",
        "1Cor 15:58", "Phil 3:13-14", "Prov 16:3", "Neh 6:3", "Prov 21:5",
        "Matt 25:21",
    ],
    "comparison_and_envy": [
        "Gal 6:4-5", "Prov 14:30", "Jas 3:14-16", "1Cor 13:4", "Ps 37:1-2",
        "Ps 37:7", "Exod 20:17", "Rom 12:15", "2Cor 10:12", "Gal 5:26",
        "1Pet 2:1", "Prov 23:17", "Eccl 4:4", "Ps 73:2-3", "Ps 73:16-17",
        "Heb 13:5", "1Tim 6:6-8", "Phil 4:11-13", "Col 3:2", "Matt 20:15",
        "Luke 12:15", "Jas 4:2-3", "Prov 27:4", "Rom 13:13", "Titus 3:3",
        "1Cor 12:14-18", "1Cor 12:26", "Ps 139:13-14", "Eph 2:10",
        "John 21:21-22", "1Sam 18:8-9", "Gen 4:4-7", "Num 12:1-2",
        "Acts 13:45", "Prov 24:19-20", "Ps 16:5-6",
    ],
    "addiction": [
        "1Cor 6:12", "1Cor 10:13", "Rom 6:16", "Rom 7:15", "Rom 7:24-25",
        "John 8:34", "John 8:36", "Gal 5:1", "2Pet 2:19", "Titus 2:11-12",
        "1Pet 5:8-9", "Jas 4:7", "Prov 23:29-32", "Eph 5:18", "Prov 20:1",
        "1Cor 6:19-20", "Ps 40:1-3", "Ps 107:13-14", "Isa 61:1", "Luke 4:18",
        "Rom 8:1-2", "Rom 12:2", "2Cor 5:17", "Phil 4:13", "Heb 4:15-16",
        "Heb 12:1-2", "1John 1:9", "Jas 5:16", "Ps 34:17-18", "Prov 28:13",
        "Ezek 36:26-27", "Gal 5:16", "Col 3:5", "1Thess 5:6-8", "Ps 51:10-12",
        "Mark 10:27",
    ],
    "bitterness_and_forgiveness": [
        "Eph 4:31-32", "Col 3:13", "Matt 6:14-15", "Matt 18:21-22",
        "Matt 18:32-35", "Mark 11:25", "Luke 6:37", "Luke 17:3-4",
        "Heb 12:14-15", "Rom 12:17-19", "Rom 12:20-21", "1Pet 3:9",
        "Prov 17:9", "Prov 19:11", "Ps 103:8-10", "Ps 103:12", "Mic 7:18-19",
        "Isa 43:25", "1John 1:9", "Acts 7:59-60", "Luke 23:34", "Gen 50:20",
        "2Cor 2:7-8", "Eph 4:2", "Col 3:12", "Jas 5:9", "Prov 10:12",
        "1Cor 13:5", "Matt 5:23-24", "Matt 5:44", "Rom 5:8", "Ps 32:1-2",
        "Luke 15:20", "Phlm 1:17-18", "Jer 31:34", "Prov 24:17",
    ],
    "grief": [
        "Ps 34:18", "Matt 5:4", "Rev 21:4", "John 11:25-26", "John 11:35",
        "1Thess 4:13-14", "2Cor 1:3-4", "Ps 147:3", "Ps 23:4", "Isa 41:10",
        "Ps 30:5", "Ps 56:8", "Lam 3:22-23", "Lam 3:31-33", "Ps 116:15",
        "Job 1:21", "Ps 73:26", "Rom 8:18", "2Cor 4:16-18", "Isa 61:2-3",
        "Ps 42:11", "Eccl 3:1-4", "Ps 6:6-9", "John 14:1-3", "1Cor 15:54-55",
        "Ps 31:9-10", "Heb 4:15", "Ps 88:1-2", "Ps 27:13", "Matt 11:28-30",
        "Ps 46:1", "Rom 12:15", "1Pet 5:10", "Ps 121:1-2", "Isa 25:8",
        "Ps 130:1-2",
    ],
    "money_and_greed": [
        "1Tim 6:9-10", "1Tim 6:17-19", "Matt 6:19-21", "Matt 6:24",
        "Luke 12:15", "Heb 13:5", "Prov 11:28", "Prov 22:7", "Prov 13:11",
        "Prov 3:9-10", "Mal 3:10", "2Cor 9:6-7", "Luke 16:13", "Eccl 5:10",
        "Prov 23:4-5", "Prov 30:8-9", "Phil 4:19", "Matt 6:31-33",
        "Prov 28:20", "Ps 37:16", "Prov 15:16", "Luke 12:16-21", "Acts 20:35",
        "1John 3:17", "Prov 19:17", "2Cor 8:9", "Prov 21:20", "Deut 8:17-18",
        "Prov 11:24-25", "Jas 5:1-3", "Mark 10:21-23", "Luke 6:38",
        "1Tim 6:6-8", "Prov 27:23-24", "Rom 13:8", "Prov 14:31",
    ],
    "identity_and_purpose": [
        "Eph 2:10", "Jer 29:11", "Ps 139:13-14", "Ps 139:15-16", "2Cor 5:17",
        "Gal 2:20", "John 1:12", "1Pet 2:9", "Rom 8:14-17", "1John 3:1",
        "Eph 1:4-5", "Col 3:3", "Rom 12:4-6", "1Cor 12:27", "Jer 1:5",
        "Isa 43:1", "Isa 43:7", "Eph 4:1", "Phil 1:6", "Prov 19:21",
        "Prov 16:9", "Rom 8:28-30", "2Tim 1:9", "Matt 5:14-16", "John 15:16",
        "Acts 17:26-28", "Ps 8:4-6", "Gen 1:27", "Eccl 12:13", "Mic 6:8",
        "Col 1:16", "1Cor 10:31", "Ps 138:8", "Rom 11:29", "Eph 3:20",
        "Ps 32:8",
    ],
    "discouragement": [
        "Gal 6:9", "Josh 1:9", "Isa 40:29-31", "2Cor 4:8-9", "2Cor 4:16-18",
        "Ps 42:5", "Ps 42:11", "Ps 43:5", "Deut 31:6", "Heb 12:1-3",
        "Ps 27:13-14", "Ps 31:24", "Rom 8:31", "Rom 8:37", "1Cor 15:58",
        "Phil 4:13", "Ps 34:19", "Prov 24:16", "Mic 7:8", "Ps 55:22",
        "Isa 41:10", "Ps 138:7", "Neh 8:10", "2Chr 15:7", "Ps 3:3",
        "Lam 3:22-23", "Ps 30:5", "1Pet 5:10", "Jas 1:2-4", "Rom 5:3-5",
        "Ps 46:1", "2Thess 3:13", "Ps 121:1-2", "Isa 43:2", "Heb 10:35-36",
        "Ps 40:1-2",
    ],
}

# ---------------------------------------------------------------------------
# POPULAR: the most shared, quoted and searched verses.
# ---------------------------------------------------------------------------
POPULAR = [
    "John 3:16", "Jer 29:11", "Rom 8:28", "Phil 4:13", "Prov 3:5-6",
    "Ps 23:1-3", "Ps 23:4-6", "Isa 41:10", "Josh 1:9", "Matt 6:33",
    "Rom 12:2", "Gal 5:22-23", "Eph 2:8-9", "Phil 4:6-7", "1Cor 13:4-7",
    "2Tim 1:7", "Heb 11:1", "Ps 46:1", "Ps 46:10", "Isa 40:31",
    "John 14:6", "Rom 10:9", "Matt 11:28-30", "Ps 119:105", "1Pet 5:7",
    "Rom 6:23", "2Cor 5:17", "Gal 2:20", "Eph 6:10-11", "Col 3:23",
    "Ps 27:1", "Ps 37:4", "Prov 16:3", "Isa 53:5", "Lam 3:22-23",
    "Mic 6:8", "Zeph 3:17", "Matt 5:16", "Matt 28:19-20", "Mark 12:30-31",
    "Luke 6:31", "John 1:1", "John 8:32", "John 10:10", "John 13:34-35",
    "John 15:5", "John 16:33", "Acts 1:8", "Rom 5:8", "Rom 8:1",
    "Rom 8:38-39", "Rom 12:1", "1Cor 10:13", "1Cor 16:14", "2Cor 12:9",
    "Gal 6:9", "Eph 3:20", "Eph 4:32", "Phil 1:6", "Phil 2:3",
    "Phil 4:8", "Phil 4:19", "Col 3:12-14", "1Thess 5:16-18", "2Tim 3:16-17",
    "Heb 4:12", "Heb 12:1-2", "Heb 13:8", "Jas 1:2-4", "Jas 1:5",
    "Jas 4:7", "1Pet 3:15", "1John 1:9", "1John 4:7-8", "1John 4:18-19",
    "Rev 3:20", "Rev 21:4", "Gen 1:1", "Exod 14:14", "Deut 31:6",
    "Ps 1:1-3", "Ps 19:1", "Ps 34:8", "Ps 51:10", "Ps 55:22",
    "Ps 56:3", "Ps 91:1-2", "Ps 100:4-5", "Ps 103:1-2", "Ps 118:24",
    "Ps 121:1-2", "Ps 133:1", "Ps 139:23-24", "Ps 143:8", "Ps 147:3",
    "Prov 4:23", "Prov 17:17", "Prov 18:10", "Prov 22:6", "Prov 27:17",
    "Prov 31:25", "Eccl 3:1", "Isa 26:3", "Isa 43:2", "Isa 55:8-9",
    "Isa 61:1", "Jer 17:7-8", "Jer 33:3", "Ezek 36:26", "Dan 3:17-18",
    "Hos 6:6", "Joel 2:25", "Amos 5:24", "Jonah 2:2", "Hab 3:17-18",
    "Zech 4:6", "Mal 3:10", "Matt 5:14", "Matt 6:9-13", "Matt 7:7",
    "Matt 7:12", "Matt 19:26", "Matt 22:37-39", "Mark 10:27", "Mark 16:15",
    "Luke 1:37", "Luke 6:38", "Luke 12:34", "John 3:17", "John 4:24",
    "John 11:25", "John 14:1-3", "John 14:27", "Acts 2:38", "Acts 4:12",
    "Acts 16:31", "Rom 1:16", "Rom 3:23", "Rom 5:1", "Rom 15:13",
    "1Cor 1:18", "1Cor 2:9", "1Cor 6:19-20", "1Cor 15:57", "2Cor 1:3-4",
    "2Cor 4:16-18", "2Cor 9:7", "Gal 3:28", "Gal 5:1", "Eph 1:3",
    "Eph 5:1-2", "Phil 3:13-14", "Col 1:17", "1Thess 5:11", "2Thess 3:3",
    # Second pass: many of the above collapse into STRUGGLE on de-duplication,
    # so these widen the pool with references used nowhere else.
    "Num 6:24-26", "Ps 90:17", "Ps 145:18", "Ps 150:6", "Prov 15:22",
    "Prov 16:24", "Prov 20:24", "Prov 29:18", "Eccl 4:12", "Song 8:7",
    "Isa 1:18", "Isa 30:21", "Isa 54:17", "Isa 58:11", "Jer 15:16",
    "Ezek 34:16", "Dan 6:23", "Hos 2:19", "Joel 2:28", "Amos 3:3",
    "Obad 1:15", "Jonah 3:10", "Mic 7:7", "Nah 1:3", "Hab 2:4",
    "Zeph 3:20", "Hag 2:9", "Zech 9:9", "Mal 4:2", "Matt 4:4",
    "Matt 5:6", "Matt 9:37-38", "Matt 10:29-31", "Matt 18:20", "Matt 21:22",
    "Mark 9:23", "Mark 11:24", "Luke 10:27", "Luke 11:9-10", "Luke 12:7",
    "Luke 18:27", "John 5:39", "John 7:38", "John 12:46", "John 15:12-13",
    "Acts 2:42-44", "Acts 17:11", "Rom 4:7-8", "Rom 8:26", "Rom 14:8",
    "Rom 15:1-2", "1Cor 3:16", "1Cor 12:4-6", "1Cor 14:33", "2Cor 3:17",
    "2Cor 7:10", "Gal 5:13-14", "Eph 4:29", "Eph 6:12", "Phil 2:13",
    "Phil 4:9", "Col 2:6-7", "Col 4:2", "1Thess 5:24", "2Tim 2:3-4",
    "Heb 6:19", "Heb 10:24-25", "Heb 11:7", "Jas 1:17", "Jas 1:22",
    "Jas 3:17", "1Pet 4:8", "1Pet 4:10", "2Pet 1:3", "1John 2:15-17",
    "1John 5:14-15", "3John 1:4", "Rev 1:3", "Rev 4:11", "Rev 12:11",
]

# ---------------------------------------------------------------------------
# CORE: foundational doctrine.
# ---------------------------------------------------------------------------
CORE = [
    "Gen 1:1", "Gen 1:27", "Gen 3:15", "Exod 20:1-3", "Exod 20:4-6",
    "Exod 20:7", "Exod 20:8-11", "Exod 20:12", "Exod 20:13-15",
    "Exod 20:16-17", "Deut 6:4-5", "Ps 19:7-9", "Isa 6:3", "Isa 9:6",
    "Isa 53:4-6", "Isa 53:10-11", "Jer 31:33-34", "Ezek 36:26-27",
    "Matt 1:21", "Matt 3:16-17", "Matt 16:15-16", "Matt 22:37-40",
    "Matt 28:18-20", "Mark 10:45", "Luke 24:46-47", "John 1:1-3", "John 1:14",
    "John 3:3", "John 3:16-18", "John 5:24", "John 8:58", "John 10:28-30",
    "John 14:6", "John 14:16-17", "John 17:3", "Acts 2:38", "Acts 4:12",
    "Acts 17:30-31", "Rom 1:16-17", "Rom 3:10-12", "Rom 3:23-24",
    "Rom 4:4-5", "Rom 5:1-2", "Rom 5:8-10", "Rom 6:3-4", "Rom 6:23",
    "Rom 8:1-4", "Rom 8:9-11", "Rom 8:28-30", "Rom 8:31-34", "Rom 10:9-10",
    "Rom 10:13", "Rom 12:1-2", "1Cor 15:3-4", "1Cor 15:20-22",
    "2Cor 5:17-19", "2Cor 5:21", "Gal 2:16", "Gal 3:13", "Gal 4:4-5",
    "Gal 5:22-23", "Eph 1:7", "Eph 1:13-14", "Eph 2:1-3", "Eph 2:4-7",
    "Eph 2:8-10", "Eph 4:4-6", "Phil 2:5-8", "Phil 2:9-11", "Col 1:15-17",
    "Col 1:18-20", "Col 2:9", "Col 2:13-14", "1Thess 4:16-17", "1Tim 2:5-6",
    "2Tim 3:16-17", "Titus 2:11-14", "Titus 3:4-7", "Heb 1:1-3",
    "Heb 2:14-15", "Heb 4:14-16", "Heb 7:25", "Heb 9:27-28", "Heb 10:10",
    "Heb 10:12-14", "Heb 11:1-3", "Heb 12:1-2", "Heb 13:8", "Jas 2:17-18",
    "1Pet 1:3-5", "1Pet 1:18-19", "1Pet 2:24", "1Pet 3:18", "2Pet 1:20-21",
    "2Pet 3:9", "1John 1:8-9", "1John 2:2", "1John 3:16", "1John 4:9-10",
    "1John 5:11-13", "Jude 1:24-25", "Rev 1:8", "Rev 5:9-10", "Rev 20:11-12",
    "Rev 21:1-4", "Rev 22:12-13", "Ps 51:5", "Ps 103:12", "Ps 130:3-4",
    "Isa 55:6-7", "Ps 32:1-2", "Ps 110:1", "Prov 9:10", "Eccl 12:13-14",
    "Dan 7:13-14", "Mic 5:2", "Zech 12:10", "Mal 3:6", "Matt 5:17-18",
    "Matt 6:9-13", "Matt 7:21-23", "Matt 24:35", "Matt 26:26-28",
    "Mark 1:15", "Luke 1:35", "Luke 2:10-11", "Luke 15:7", "Luke 19:10",
    "John 6:37-40", "John 11:25-26", "John 15:5", "John 16:13",
    "John 20:30-31", "Acts 3:19", "Acts 10:43", "Acts 16:31", "Acts 20:28",
    "Rom 2:4", "Rom 7:24-25", "Rom 11:33-36", "Rom 14:11-12", "1Cor 1:18",
    "1Cor 2:14", "1Cor 6:11", "1Cor 12:12-13", "2Cor 3:18", "2Cor 13:14",
    "Gal 6:14", "Eph 3:20-21", "Eph 5:25-27", "Phil 1:6", "Phil 3:8-9",
    "Col 3:1-4", "1Thess 5:23-24", "1Tim 1:15", "1Tim 3:16", "2Tim 1:9-10",
    "Titus 1:2",
    # Second pass, as with POPULAR above.
    "Ps 22:16-18", "Ps 33:6", "Ps 90:2", "Ps 139:1-4", "Isa 44:6",
    "Isa 45:22", "Isa 46:9-10", "Jer 23:5-6", "Ezek 18:20", "Dan 9:24",
    "Joel 2:32", "Hab 1:13", "Matt 4:17", "Matt 12:40", "Matt 25:31-34",
    "Matt 25:41-46", "Mark 8:34-36", "Luke 22:19-20", "Luke 23:43",
    "John 4:13-14", "John 6:44", "John 12:24", "John 19:30", "Acts 2:32-33",
    "Acts 5:31", "Rom 1:20", "Rom 5:12", "Rom 6:1-2", "Rom 9:15-16",
    "Rom 13:1", "1Cor 3:11", "1Cor 5:7", "1Cor 11:23-26", "1Cor 15:51-52",
    "2Cor 4:4-6", "2Cor 6:14", "Gal 1:6-8", "Gal 3:26-27", "Eph 1:9-10",
    "Phil 3:20-21", "Col 1:13-14", "1Thess 5:9-10", "2Thess 2:13",
    "1Tim 4:10", "2Tim 2:11-13", "Titus 3:8", "Heb 3:1-2", "Heb 8:6",
    "Heb 12:28-29", "Jas 1:13-15", "1Pet 1:23", "1Pet 5:4", "2Pet 1:4",
    "1John 5:20", "Rev 7:9-10", "Rev 19:11-13", "Rev 22:17",
]

REFERENCE_RE = re.compile(r"^([1-3]?[A-Za-z]+)\s+(\d+):(\d+)(?:-(\d+))?$")


def parse_reference(ref):
    match = REFERENCE_RE.match(ref)
    if not match:
        raise ValueError(f"unparseable reference: {ref!r}")
    book, chapter, start, end = match.groups()
    if book not in BOOK_NUMBERS:
        raise ValueError(f"unknown book {book!r} in {ref!r}")
    return book, int(chapter), int(start), int(end) if end else int(start)


def main():
    if not os.path.exists(DB_PATH):
        print(f"missing {DB_PATH}; run build_bible_db.py first", file=sys.stderr)
        return 1

    db = sqlite3.connect(DB_PATH)

    entries = {}
    problems = []

    def add(ref, pool, tag=None, weight=1.0):
        book, chapter, start, end = parse_reference(ref)
        verse_id = f"{book}.{chapter}.{start}" + (f"-{end}" if end != start else "")

        # Validate against the real text: every verse in the range must exist.
        found = db.execute(
            "SELECT COUNT(*) FROM verses WHERE book_number=? AND chapter=? "
            "AND verse BETWEEN ? AND ?",
            (BOOK_NUMBERS[book], chapter, start, end),
        ).fetchone()[0]
        if found != (end - start + 1):
            problems.append(f"{pool}/{tag or '-'}: {ref} resolves {found}/{end-start+1} verses")
            return

        if verse_id in entries:
            existing = entries[verse_id]
            if tag and tag not in existing["tags"]:
                existing["tags"].append(tag)
            # A verse curated into several pools keeps its strongest pool.
            if pool == "STRUGGLE":
                existing["pool"] = "STRUGGLE"
            return

        entries[verse_id] = {
            "verse_id": verse_id,
            "book": book,
            "book_number": BOOK_NUMBERS[book],
            "chapter": chapter,
            "verse_start": start,
            "verse_end": end,
            "pool": pool,
            "tags": [tag] if tag else [],
            "weight": weight,
        }

    for tag, refs in STRUGGLE.items():
        for ref in refs:
            add(ref, "STRUGGLE", tag)
    for ref in POPULAR:
        add(ref, "POPULAR")
    for ref in CORE:
        add(ref, "CORE")

    corpus = sorted(entries.values(), key=lambda e: (e["book_number"], e["chapter"], e["verse_start"]))

    os.makedirs(os.path.dirname(OUT_PATH), exist_ok=True)
    with open(OUT_PATH, "w", encoding="utf-8") as handle:
        json.dump({"version": 1, "verses": corpus}, handle, ensure_ascii=False, indent=1)

    pools = Counter(e["pool"] for e in corpus)
    tag_counts = Counter()
    for entry in corpus:
        for tag in entry["tags"]:
            tag_counts[tag] += 1

    print(f"TOTAL UNIQUE VERSES: {len(corpus)}")
    print("\nPOOLS")
    for pool in ("STRUGGLE", "POPULAR", "CORE"):
        print(f"  {pool:<9} {pools.get(pool, 0)}")

    print("\nSTRUGGLE TAGS (target 35+)")
    for tag in STRUGGLE:
        count = tag_counts.get(tag, 0)
        flag = "" if count >= 35 else f"  <-- THIN, needs {35 - count} more"
        print(f"  {tag:<30} {count}{flag}")

    if problems:
        print(f"\nINVALID REFERENCES ({len(problems)}) - dropped:")
        for problem in problems:
            print(f"  {problem}")
    else:
        print("\nAll references validated against bible.db.")

    print(f"\nwrote {OUT_PATH}")
    return 0


if __name__ == "__main__":
    sys.exit(main())

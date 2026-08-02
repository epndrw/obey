# Obey — Project Context

## Mission
Obey (working name) is a minimalist Android launcher that replaces the home
screen with a text-only interface, and uses the freed negative space as a
canvas for Bible verses.

## Tech stack (do not deviate without asking)
- Kotlin, Jetpack Compose, Material3.
- minSdk 26, targetSdk 36, compileSdk 36.
- Room for structured data, DataStore Preferences for settings.
- WorkManager for scheduled work, foreground service for usage monitoring.
- No Hilt — manual constructor injection via a simple AppContainer singleton.
  Speed matters more than DI purity here.
- Single Gradle module (`app`), source under `app/src/main/java/com/obey/app/`,
  organised into packages:
  - `launcher/` — the replacement home screen (wordmark, clock/date/weather
    overlay, app list).
  - `verse/` — Bible verse selection/display for the reserved bottom-third canvas.
  - `theme/` — the Compose theme (colors, type, shape) implementing the design
    language below.
  - `limits/` — usage monitoring & screen-time limits. UsageStatsManager-based,
    never AccessibilityService.
  - `reader/` — the Bible reader screens.
  - `settings/` — user-facing settings screens.
  - `data/` — Room database, DataStore, repositories, the AppContainer DI singleton.
  - `ui/` — shared/reusable Compose components.

## CRITICAL architectural rule — read this twice
This app must NEVER use AccessibilityService. Google Play tightened
accessibility policy with enforcement from 28 January 2026, requires a
Permission Declaration Form, and Advanced Protection Mode now revokes
accessibility permissions from non-assistive apps.

Anything that seems to need it must instead be built on:
- `UsageStatsManager` + `PACKAGE_USAGE_STATS` (special access) — detecting
  which app is in the foreground and how long it's been used.
- `SYSTEM_ALERT_WINDOW` with `TYPE_APPLICATION_OVERLAY` — displaying anything
  above another app.

If you ever find yourself reaching for AccessibilityService, stop and tell me.

## Content licensing rules (non-negotiable)
- **Bible text**: public domain translations ONLY. Bundle King James Version,
  World English Bible, and Berean Standard Bible. Later: Bible kralická (Czech,
  PD), Kulish 1871 (Ukrainian, PD). NEVER bundle NIV, ESV, NLT, NASB, or any
  other modern copyrighted translation.
- **Background images**: CC0 / public domain ONLY. Bundle them in assets with
  a `LICENSES.md` recording source and licence for every file. No runtime
  fetching from image APIs in v1.

## Design language — match this precisely
- Pure white background (`#FFFFFF`), near-black text (`#0A0A0A`). Dark theme
  inverts (background `#0A0A0A`, text `#FFFFFF`).
- Centrepiece: an oversized, ultra-thin, geometric day-of-week wordmark
  (~96–120sp, very light weight, wide letter spacing) sitting in the
  upper-middle third. Letterforms are geometric — the O is a true circle.
- Overlaid across the middle of that wordmark, one horizontal line at ~13sp
  with wide letter spacing: time (left), date (centre), temperature (right).
  E.g. `13:50    29 DEC    4°C`.
- Below that: a left-aligned, plain-text app list. No icons, ever. ~18sp,
  regular weight, ~48dp vertical rhythm between entries.
- The bottom third stays empty — that's where the verse goes. It's the whole
  point of this product.
- Whitespace is the product. When in doubt, remove something.

## Working rules for Claude Code
- Work in phases. One phase per session. Don't jump ahead.
- After each phase, the app must still build. Never leave it broken.
- Before big structural work, use Plan Mode and show the plan first.
- The user is not a professional Android developer — explain steps in plain
  language, never assume familiarity with Gradle/git/adb internals.
- Commit to git after each working phase so we can roll back.
- Ask before installing anything unusual, adding a new permission, or making
  irreversible choices.
- Android/Kotlin/Compose tooling moves fast. Verify current stable versions
  (AGP, Kotlin, Compose BOM, Room, WorkManager, DataStore) before bumping any
  dependency rather than assuming training knowledge is current — see
  `gradle/libs.versions.toml` for what's pinned now and when it was checked.

## Build gotchas learned the hard way (don't re-break these)
- **compileSdk is 37, not 36.** `androidx.core:core-ktx:1.19.0` and
  `androidx.lifecycle:*:2.11.0` refuse to compile against 36. minSdk 26 and
  targetSdk 36 are unchanged — compileSdk only widens the APIs available at
  compile time and does not alter runtime behaviour. Don't "fix" this back to 36
  unless you also downgrade AndroidX by roughly nine months.
- **Do not apply `org.jetbrains.kotlin.android`.** AGP 9 compiles Kotlin
  natively and hard-errors if that plugin is present. The Compose compiler
  plugin (`org.jetbrains.kotlin.plugin.compose`) is still applied separately.
- **No `--` inside XML comments.** It is illegal XML and the manifest merger
  fails with a bare "Error parsing AndroidManifest.xml".
- Build from the CLI with:
  `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew assembleDebug`

## Current state
Versions: AGP 9.3.0, Gradle 9.5.0, Kotlin 2.4.10, Compose BOM 2026.06.00,
Room 2.8.4, WorkManager 2.11.2, DataStore Preferences 1.2.1 — all verified
current as of 2026-07-30, see `gradle/libs.versions.toml`.

`:app` and `:spike` assemble, 15 unit tests pass, `lintDebug` is clean.

### What exists
- `launcher/` — the real launcher. `HomeActivity` (singleTask HOME activity) +
  `HomeViewModel` driving a five-state surface: Idle / Search / Drawer /
  Settings / VersePriorities. Back always collapses to Idle and can never exit.
- `verse/` — the verse system. `VerseSelector` (pure Kotlin, unit tested),
  corpus models, and the home-screen `VerseBlock`.
- `data/verse/` — `BibleTextSource` (asset import + read-only queries),
  Room `verse_corpus` / `verse_history`, and `VerseRepository`.
- Bundled Bible: World English Bible, 31,095 verses, as a pre-built SQLite
  asset with an FTS4 index. Built by `tools/build_bible_db.py`. See LICENSES.md.
- Curated corpus: 816 verses (STRUGGLE 451 / POPULAR 173 / CORE 192), 36 per
  struggle tag. Built and reference-validated by `tools/build_verse_corpus.py`.
- `launcher/search/AppMatcher.kt` — five-tier ranked search, pure Kotlin, unit
  tested in `app/src/test/`.
- `data/` — Room (`cached_apps` + `app_prefs`), DataStore settings, the
  `LauncherApps`-based `AppRepository`, and `AppContainer` (manual DI).
- `settings/SettingsScreen.kt` — auto-launch-single-result and the opt-in
  double-tap-to-lock toggle.
- `theme/` — the design tokens.
- `reader/` — `ReaderActivity` (chapter reader, serif, swipe chapters, book
  picker, text size) and `SavedVersesScreen`.
- `notification/` — channel, `VerseAlarmScheduler`, alarm/boot/action receivers,
  and the nightly `MaintenanceWorker`.
- `limits/` and `ui/` are still empty stubs.

### Design decisions worth not re-litigating
- **Two app tables, not one.** `cached_apps` is wiped and rewritten on every
  package change; `app_prefs` (renames, hides, favourites, launch counts) is
  never touched by a refresh. Merging them would destroy user data on any
  install/uninstall.
- **`replaceAll` deletes everything then reinserts**, rather than
  `DELETE ... WHERE key NOT IN (:keys)`. The latter binds one SQL variable per
  installed app and SQLite's limit is 999 on older Android.
- **Default favourites are gated on a persisted `favouritesSeeded` flag**, not
  on "are there zero favourites?" — otherwise a user who clears them all gets
  four back on the next install.
- **Locale is read via `LocalConfiguration`, never `Locale.getDefault()`,
  inside composables.** The static read isn't observable, so a language change
  would leave a stale day name. Lint enforces this (`NonObservableLocale`).
- **One `pointerInput` detector handles all five gestures**, consuming only
  after touch slop, so swipes don't fight list scrolling.
- **Settings is reached by long-pressing the wordmark.** Nothing else in the
  design has room for an entry point, and it collides with no gesture.
- **`LauncherApps`, not `PackageManager`**, so work-profile apps appear at all.
  The `LauncherApps.Callback` is registered in `ObeyApplication`, not the
  Activity, so installs are picked up without the launcher being restarted.
- **The Bible is NOT in Room.** It ships pre-built with an FTS4 virtual table
  and is opened read-only via `SQLiteDatabase`. Room would fight both the
  pre-population and the virtual table for no benefit.
- **Corpus and Bible are separate.** `corpus.json` holds references and tags
  only; the text always comes from `bible.db`. That is what makes adding KJV or
  BSB a pure data change with no schema migration and no re-curation.
- **Onboarding is gated on `onboardingComplete`, never on launcher status.**
  Gating on "are we the default launcher" made the skip button dead, because
  skipping changed nothing about the condition being tested.
- **Verse selection is deterministic per rotation bucket**, seeded from
  (year, dayOfYear, hourBucket). The same verse survives process restarts
  inside a bucket, and history is only written when the bucket actually
  advances — otherwise every recomposition would log a showing.
- **Rotation defaults to 3h, not hourly.** At hourly, three struggle tags
  (~108 verses) cannot satisfy a 14-day cooldown at 55% STRUGGLE weight, and
  the pool fallback fires constantly. The unit tests encode both cases.
- **PURE is the default theme and should stay that way.** The bare design is
  the strongest look; images are opt-in.
- **Legibility never depends on blur.** A busy background always gets a scrim
  floor, and blur (API 31+) is a refinement on top. Blur is applied to the
  scrim band, never to the text.
- **Contrast maths is split from sampling on purpose.** `TextLegibility` is
  pure Kotlin and unit tested across the full 0..1 luminance sweep;
  `BackgroundAnalyzer` only does the Android bitmap work. Analysis results are
  cached in Room per (image, rect) — never run it during composition.
- **Compositing is done in sRGB, contrast in linear light.** That is not
  pedantry: blending in linear space or comparing in sRGB both produce scrims
  that look right in a preview and fail on a device.
- **The reader is its own Activity.** A notification must be able to deep-link
  to a verse without routing through the launcher surface first.
- **The reading timer uses a MONOTONIC clock** (`SystemClock.elapsedRealtime`),
  never wall time: an NTP correction or a user clock change would otherwise
  invent or erase reading time. Spans over 2 hours are discarded as
  screen-left-open. It flushes every 30s so a process kill loses seconds, not
  a session. Driven by Activity lifecycle, not composition.
- **Exact alarms, but `USE_EXACT_ALARM` is deliberately NOT declared.** Play
  restricts that to alarm-clock and calendar apps; a daily verse is neither.
  We declare the user-revocable `SCHEDULE_EXACT_ALARM` and fall back to
  `setAndAllowWhileIdle` when it is absent — a verse a few minutes late beats
  no verse and a policy rejection.
- **Alarms are one-shot and re-armed on every fire**, and again on
  `BOOT_COMPLETED`, because alarms do not survive a reboot. The receiver
  re-arms even when a delivery is skipped, or the schedule would silently die
  after one disabled day.
- **WorkManager is only for the nightly maintenance job.** Its 15-minute
  minimum period makes it useless for "a verse at 09:00".
- **`POST_NOTIFICATIONS` is requested when the user enables notifications**,
  not at launch, so the system dialog has obvious context.
- **The focus feature is UsageStatsManager + TYPE_APPLICATION_OVERLAY, nothing
  else.** That is the whole reason the architectural rule exists, and the spike
  in `spike/` proved both APIs on a real device before any of it was written.
- **The overlay's close affordance is not optional.** It is always present,
  always enabled, never behind a countdown. An inescapable overlay is the
  pattern Play associates with malware; it would get the app removed, and it
  would also just be wrong.
- **"Stop polling when the foreground app is not limited" cannot be taken
  literally** — stopping would make it impossible to notice the user switching
  INTO a limited app. `PollingPolicy` instead stops dead on screen-off, only
  accumulates for limited apps, and backs off to 5s after 10 idle minutes. The
  rules are unit tested.
- **Read-to-continue is fed by the reader's lifecycle-driven ReadingTimer**, not
  by a wall-clock deadline. That is what makes "genuine foreground reading"
  true: backgrounding the reader stops the timer, so no seconds accrue.
- **The HOME intent-filter lives on an activity-alias, not on HomeActivity.**
  Disabling the alias is what powers "keep the features without the launcher".
  HomeActivity keeps its own LAUNCHER filter so the user can always reach
  settings to undo it.
- **Background images are fetched, never hand-picked.**
  `tools/fetch_backgrounds.py` accepts a file only when Commons' machine-
  readable licence field says CC0/public domain, then
  `tools/normalise_backgrounds.sh` forces exact widths and compression.
  Wikimedia's thumbnailer does not reliably honour a requested width, so the
  normalise pass is mandatory, not optional.

## The `:spike` module — THROWAWAY
`spike/` is a standalone test app (`com.obey.spike`, installs alongside the real
one) that proves the two riskiest APIs work on a real device: UsageStatsManager
foreground detection, and a TYPE_APPLICATION_OVERLAY drawn over another app.
It is reference material for the real `limits/` package, not production code.
To delete it: remove the `spike/` directory and the `include(":spike")` line in
`settings.gradle.kts`.

Its manifest is the canonical example of the permission set the real app will
need (PACKAGE_USAGE_STATS, SYSTEM_ALERT_WINDOW, FOREGROUND_SERVICE,
FOREGROUND_SERVICE_SPECIAL_USE, POST_NOTIFICATIONS, plus a `<queries>` block
instead of QUERY_ALL_PACKAGES).

Two non-obvious things it encodes:
- Foreground detection must be **stateful**. Querying a fixed recent window and
  taking the last resume event returns null whenever the user sits in one app
  without switching. `ForegroundAppDetector` remembers the last resumed package
  across polls instead.
- A foreground service is used rather than WorkManager because WorkManager's
  minimum periodic interval is 15 minutes, far too coarse for this.

- **Slot position is `favouriteOrder`, not list index.** The home screen renders
  exactly `APP_SLOT_COUNT` rows and reads each app's row from its stored order,
  so a gap in the middle stays a gap. `AppRepository.MAX_FAVOURITES` must equal
  `APP_SLOT_COUNT` — a seventh favourite would exist in the database with
  nowhere on screen to appear. `HomeSlotsTest` pins both.
- **Long-press means "settings" on every part of the home surface**, including
  the gaps between rows and the "app" placeholders. It lives on the outer Column
  with `indication = null`; a ripple across the whole screen on every stray tap
  is louder than anything else on that surface.
- **A drawer launch is told from a HOME press by the intent category.** HOME
  arrives on the activity-alias with `CATEGORY_HOME`; tapping "Obey" in a list of
  apps arrives on `HomeActivity` with `CATEGORY_LAUNCHER`. That is what makes
  the icon open settings instead of doing nothing.
- **No weather.** `NullWeatherProvider` always returns null and there is no
  network permission, so the sheet has no weather toggle. Adding one means
  INTERNET + coarse location + a fetch/cache policy — ask before doing it rather
  than shipping a switch that changes nothing.
- **Calendar is a plain ContentResolver read**, `CalendarContract.Instances`
  (not `Events`, which would return a repeating event's original start date),
  runtime-requested at the moment the toggle is switched on. All-day instances
  are stored at UTC midnight — read them in `ZoneId.of("UTC")` or the day
  shifts.

- **assets/backgrounds/manifest.json must match the files that ship.** The
  fetcher writes the manifest and the dark-image filter deletes files
  afterwards, so the two drift. When they did, the launcher selected a slug with
  no image: nothing was painted, `sampleAsset` returned null, the analyzer fell
  back to "assume mid-grey", and the home screen rendered near-black text on a
  black window. `BackgroundCatalog` now filters by what is actually in
  `assets.list()`, a failed decode plans for the black window instead of
  guessing, and `BundledBackgroundsTest` fails the build on any drift. Every
  existing test checked the image files; none checked the manifest.
- **There is one definition of the flat-background plan**,
  `LegibilityPlan.FOR_PURE`. It was written out by hand in both the analyzer and
  the home ViewModel, so flipping PURE from white to black fixed one copy and
  left the other painting black text on a black screen.
- **The text halo is for images only** (`LegibilityPlan.needsHalo`). Over a flat
  background it is blur with nothing to separate the text from, and it reads as
  a smudge.

- **A language pack is a Bible, not an interface translation.** UI strings for
  every language are bundled (225 strings is a few kB); only the ~8.5 MB Bible is
  downloaded. Do not "optimise" by downloading strings.
- **Nothing stores verse text.** `verse_corpus` and `saved_verses` hold
  references and tag ids only, and `VerseRepository` builds the display
  reference from the Bible file's own `books` table. That is why swapping the
  Bible translates every quote, saved verse and reference for free, and why
  topic preferences and reading progress survive a language switch untouched.
  Keep it that way — the moment anything caches verse text, language switching
  breaks.
- **Pack builders must pass `localised_book_names=True`.** `build_bible_db.py`
  defaults to canonical English book names; a Czech pack built without the flag
  would leave every reference in the app reading "Philippians".
- **One Bible file per translation** (`bible_<CODE>.db`), not many translations
  in one file — that is what makes a language individually deletable.
  `MAX_FAVOURITES`-style coupling: `BibleTextSource.DEFAULT_TRANSLATION` is the
  permanent fallback and its file is never removable.
- **Locale is applied by wrapping `attachBaseContext`**, not via AppCompat.
  `attachBaseContext` is synchronous and DataStore is not, so the chosen tag is
  mirrored into a one-key SharedPreferences (`AppLocale`) purely so it can be
  read there. DataStore stays the source of truth.
- **Public domain is verified per source, not per translation name.** getbible
  labels Van Dyck and Louis Segond "permission granted to CrossWire", which does
  not let *us* redistribute; eBible labels the same 1865 Van Dyck text public
  domain. Take the text from the source that states PD, and record which source
  in LICENSES.md.

- **Rotation is frozen 00:00-06:00** (`VerseSelector.effectiveTime`). Applied to
  the seed *and* the bucket ordinal — the repository compares ordinals to decide
  whether to record a showing, so two clocks would log a fresh verse every night
  without the screen changing. Test fixtures must use daytime hours or they
  accidentally test the hold.
- **Struggle rotation is weighted by the order the user chose**, first gets the
  most turns down to one for the last, spread rather than clumped
  (`VerseSelector.rotationOrder`). Selection is 2-7 tags, not exactly 3.
- **Not every canon is 66 books.** The Russian Synodal ships the deuterocanon,
  numbers books up to 82, and has one entry with a null number. `build()` skips
  anything outside 1..66 and returns what it wrote, not what it was offered.
- **Public domain must be checked per source, per translation.** getbible has
  Reina-Valera 1909, Almeida and Van Dyck only as "permission to CrossWire", and
  its Ukrainian Kulis is NT-only (27 books). The shipped set uses Sagradas
  Escrituras 1569, Biblia Portuguesa Mundial and the complete 1871 Kulis/Puliuj
  from eBible.org instead. `tools/usfx_to_getbible.py` normalises eBible XML
  into the one shape the builder reads, dropping footnotes and cross-references.
- **Deleting a saved-verse folder never deletes its verses** — they go back to
  unfiled. The verses are what the user chose to keep; the folder is only how
  they filed them.

- **VerseRepository must pass the active translation to BibleTextSource.** It
  did not, so every lookup silently took the `"WEB"` default parameter and the
  home verse stayed English no matter which language was installed. The
  translation is also an input to the verse flow, so installing a pack redraws
  the verse immediately instead of at the next rotation.
- **Only the idle home sits on the wallpaper.** Every other surface is wrapped in
  an opaque Surface in HomeRoot; over a photo, settings headings were unreadable.
- **One typeface.** `ObeyTypography` overrides the family on the whole Material
  set, because bespoke styles only cover the home screen and everything else
  reads from `MaterialTheme.typography`. Do not reintroduce `FontFamily.Serif`.

## Known gaps in this scaffold
- No launcher icon has been designed. `ic_launcher_foreground.xml` is a plain
  placeholder ring, not final branding.
- A geometric sans font (e.g. "Outfit" or "Space Grotesk", both SIL Open Font
  License via Google Fonts) should be bundled in `res/font/` for the true
  wordmark look — the true-circle "O" needs it. The theme currently falls back
  to the system default sans-serif.
- `LICENSES.md` doesn't exist yet — required before any background image
  asset is added.

## Detailed feature notes
[Paste additional detailed specs/screens here as they're written.]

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

## Current scaffold state (as of initial commit)
- Gradle project set up: AGP 9.3.0, Gradle 9.5.0, Kotlin 2.4.10, Compose BOM
  2026.06.00, Room 2.8.4, WorkManager 2.11.2, DataStore Preferences 1.2.1.
  All versions verified current as of 2026-07-30 — see `gradle/libs.versions.toml`.
- `theme/` has a basic Compose theme (`Color.kt`, `Type.kt`, `Shape.kt`,
  `Theme.kt`) implementing the design tokens above.
- `launcher/HomeActivity.kt` is a placeholder screen showing the wordmark,
  the overlay line, and a static app list, registered as the HOME/launcher
  activity. It does not yet read real installed apps, real usage stats, or
  real weather — those are later phases.
- `verse/`, `limits/`, `reader/`, `settings/`, `data/`, `ui/` are empty package
  stubs awaiting later phases.
- No AccessibilityService, UsageStatsManager, overlay window, Room entity,
  DataStore, or WorkManager code exists yet. The Gradle dependencies for all
  of them are already declared so later phases don't need to touch build files.

## Known gaps in this scaffold
- `gradle/wrapper/gradle-wrapper.jar` (the small binary bootstrap file
  `./gradlew` needs to run) is not yet included — ask before fetching it, or
  let Android Studio regenerate it on first open.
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

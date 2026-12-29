# AGENTS.md

Guidance for coding agents (and humans) working on Thunder. Read this first; it saves you from rediscovering how the
app is put together. The README covers what the app does for its user; this file covers how to change it safely.

## What Thunder is

A free, ad-free battery monitor for Android: live current and watts, time to full or empty, screen-on and screen-off
drain, deep sleep, the charging type by brand (SUPERVOOC, HyperCharge, FlashCharge, TurboPower, Samsung's super fast
charging), per-app usage, real capacity measured from the user's own charges, every charge and drain in History,
alarms, Bluetooth device batteries, a live notification, a floating overlay and four widgets.

- **Stack:** Kotlin 2.2, Jetpack Compose, AGP 9.2 with built-in Kotlin, minSdk 31, target 36 (compile 36.1). Room 2.7
  (KSP), DataStore preferences, Glance widgets, Haze for the glass nav bar. No Hilt, no Navigation library.
- **Design system:** [Bedrock](https://github.com/Redfox-OSS/bedrock) 0.2.0 (`dev.redfox:bedrock`) with the Moss
  accent, from its public Maven repo.
- **Application id:** `dev.redfox.thunder`. Repository: `Redfox-OSS/Thunder` (public, GPL-3.0).
- **Released:** 1.0.1 (version code 2) on GitHub Releases and uploaded to Google Play:
  <https://play.google.com/store/apps/details?id=dev.redfox.thunder>. On 29 December 2026 that page was not public yet (it returned
  "Not Found" when signed out); the Play build was installed and running on the owner's S23. The next upload needs version code 3.
  Updates must be signed with the same key (see "Releases").

## Non-negotiables

1. **No network, ever.** The manifest requests no `INTERNET` permission and the README promises it. Don't add a
   dependency that pulls it into the merged manifest. Check with
   `aapt2 dump permissions app/build/outputs/apk/release/app-release.apk` (`WAKE_LOCK` and `ACCESS_NETWORK_STATE` come
   from libraries and are fine).
2. **Numbers are honest.** Never show a value the phone didn't report or Thunder didn't measure. Missing data shows
   "–" with a reason ("Not reported", "Not measured yet"), not a guess. Health is only shown once capacity comes from
   the fuel gauge or measured charges, never from the design figure. A maker's charging name only appears when the
   measured power (or the charger's negotiated maximum) actually reaches that maker's speed.
3. **Pure logic gets unit tests.** Formatting (`Fmt`) and charge classification (`ChargeTypes.classify`) are pure and
   tested; keep new rules that way (pass the maker, time and readings in, don't read them inside).
4. **Never lose history.** The Room schema is exported to `app/schemas/`. Any entity change bumps the database
   version and ships a migration; never `fallbackToDestructiveMigration`. Commit the new schema JSON.
5. **Bedrock tokens only.** No raw colours or sizes in screens (the battery cell's drawing and the widgets, which
   can't use Compose theming, are the exceptions). Moss is the only accent; colour lives inside surfaces, no glows,
   nothing overshoots, `Modifier.pressable` instead of ripples.
6. **Lint has no errors and CI stays green.**

## Layout

```
app/src/main/java/dev/redfox/thunder/
  ThunderApp.kt          Singletons: db, settings, reader, monitor, bluetooth; Context.app
  MainActivity.kt        The five-tab shell (Now, Charging, Usage, Health, History), compact BrNavBar on scroll,
                         settings pages, graph sheet; debug-only demo mode from the "demo" intent extra
  data/
    BatteryReader.kt     Reading: calibrates current (µA vs mA, inverted sign), charge counter, design capacity via
                         PowerProfile (reflection), cycle count, the charger's negotiated max power
    Monitor.kt           The live session (charge or discharge), 15-minute trace, ETA, capacity estimate, per-app
                         attribution, peak charging power; saves sessions to Room, survives process death via prefs
    ChargeType.kt        ChargeTypes: names a charge from the maker and its power. Thresholds are battery-side watts
    Db.kt                Room entities (sessions, samples, app usage), DAOs, ThunderDb (v1)
    Settings.kt          DataStore-backed Settings (units, calibration, alarms, status bar metric, overlay)
    Bluetooth.kt         Connected Bluetooth device batteries (hidden getBatteryLevel + broadcast)
    Format.kt            Fmt: numbers, signs (real minus), temperatures, durations with non-breaking spaces
    Demo.kt              Debug demo scenes (charging, draining, full) and a week of seeded history
  service/               MonitorService (foreground, specialUse), notifications and status bar icon, alarms, overlay
  widget/Widgets.kt      Four Glance widgets (level, power, temperature, health)
  ui/kit/                Cell.kt (the battery cell: wave, bubbles, full-state sheen), Kit.kt (TabPage, CellRow,
                         Readout, Sentence, LiveGraph), Tiles.kt (TileGrid)
  ui/now, ui/charging, ui/usage, ui/health, ui/history, ui/settings   One screen per tab, settings pages
app/src/test/            FormatTest, ChargeTypeTest
app/schemas/             Exported Room schemas: commit every version
docs/                    banner.png, icon.png, raw/ (device shots), screenshots/ (framed, used by the README)
tools/frame/             HTML that frames docs/raw into docs/screenshots and renders the banner and icon
tools/store/             Google Play images and the owner's PDF guide (see "Google Play")
tools/video/             The YouTube film and the social cut, drawn in code with Remotion (see "Videos")
design/                  Mockups and reference shots: gitignored (third-party and personal screenshots)
```

## How readings flow

- `MonitorService` ticks every second while the app is visible, every 2 s with the screen on and every 30 s with it
  off. Each tick calls `Monitor.tick()`, which reads the battery, updates the session and trace, and publishes `Live`.
- Energy is counted from the fuel gauge's charge counter when it moves across a long gap (sleep), else by
  integrating current. Charging current is positive everywhere in the app.
- A session closes when the plug state changes and is saved if it lasted at least a minute. A charge that adds more
  than 60% becomes a capacity measurement; Health averages the last five.
- Phones disagree about units and signs. Auto calibration learns them from the raw numbers; Settings can override.
  Samsung reports cycle count as 0, which shows as "Not reported".

## UI work

Any UI change follows the Sightline `ui-design` process: real products first, mockups the owner approves, then build,
then a `ui-reviewer` pass. The approved direction is "Cell": a minimal 112 × 300 dp battery cell (18 dp corners, no
cap) beside four readouts, a sentence under it, then tiles two to a row. Extend it; don't redesign a tab without a new
approval.

- Stateless composables, state passed in; animated values read in draw or `graphicsLayer`. The cell's frame loop must
  stay smooth at 120 Hz (check `adb shell dumpsys gfxinfo dev.redfox.thunder`).
- Type stays calm on a 360 dp phone: the sentence is `body`, tile numbers 26 sp, words in tiles `label`. Numbers and
  their units never split across lines.
- 48 dp targets, works at 200% font scale, content descriptions on controls, reduced motion respected (the cell holds
  still when animations are off).
- Copy is plain, specific and in sentence case.

## Build, test, verify

```bash
./gradlew :app:testDebugUnitTest    # unit tests
./gradlew :app:lintDebug            # lint: 0 errors
./gradlew :app:installDebug         # debug build
./gradlew :app:assembleRelease      # R8-shrunk, signed release APK
```

Verify on a device, not just by compiling: screenshot every touched screen with `adb exec-out screencap -p`. Demo
mode (debug only) gives repeatable data, and replaces the saved history on that device:

```bash
adb shell am start -n dev.redfox.thunder/.MainActivity --es demo charging   # or draining, full
```

To test charging states without a charger, use `adb shell dumpsys battery set …` and always finish with
`adb shell dumpsys battery reset`. Test a release build after changing anything reflective (PowerProfile, hidden
Bluetooth methods), Room or Glance, since R8 only runs there.

README screenshots: capture raw shots in demo mode into `docs/raw/`, then render them with headless Chrome from
`tools/frame/single.html#<name>` at 420 × 860 and device scale 2 into `docs/screenshots/`; the banner and icon come
from `tools/frame/banner.html` and `icon.html`.

## Git and CI

- The repository uses **SHA-256 object IDs**. `actions/checkout` can't fetch it, so CI checks out by hand (see
  `.github/workflows/ci.yml`). `gh release create --target` needs a branch name, not a short SHA.
- Commit to `main` in small, described commits. No AI attribution or `Co-Authored-By` trailers in commits, code or
  docs.
- Never commit `keystore.properties`, `*.jks`, `local.properties` or `design/` (all gitignored).

## Google Play

- `node tools/store/render.mjs <folder>` renders the icon, feature graphic and screenshots from `tools/store/raw/` (demo mode shots);
  `node tools/store/guide/guide.mjs "<Play Store folder>"` writes the owner's PDF guide. The upload folder is `../Thunder playstore`.
- Play's rules shape the app: no `QUERY_ALL_PACKAGES` (the `<queries>` block covers names and icons), a Stop button on the live
  notification, and a privacy policy link in Settings. The policy, terms and help live at debayan.space/thunder/ (portfolio repo): keep them
  true when the app reads, stores or asks for something new.
- Cloud backup is off on purpose (`data_extraction_rules.xml`), so "nothing leaves your phone" stays true.

## Videos

`tools/video/` makes two videos with no footage: `Thunder` (48 s, 16:9, for YouTube) and `ThunderShort` (21 s, 4:5, for social).
Install once with `npm install`, then `npm run music`, `npm run render` (4K) and `npm run render:short`. Output goes to `out/`
(gitignored).

- `src/times.json` holds every time in the film; picture and sound both read it. It runs at 100 BPM: a beat is 0.6 s, a bar 2.4 s.
  `src/cuts.json` lists the pieces of the film the short cut plays; keep its joins on beats.
- `src/Cell.tsx` is a port of `ui/kit/Cell.kt`, and `src/Phone.tsx` lays the screens out in the app's dp. If the app's look changes,
  change these too, or the videos show an app that doesn't exist. Readings are the demo mode's sample data.
- `scripts/sound.mjs` synthesises the music and effects, so there is nothing to license. `scripts/stills.mjs <folder> <seconds...>`
  renders single frames for checking (`COMP=ThunderShort` for the short one).
- `render.mjs`, `guide.mjs` and the scripts in `tools/store/` borrow `puppeteer-core` from the owner's portfolio checkout; the
  videos don't.
- Google's foreground service form uses a separate, plain recording of the real steps, not these films. It isn't in the repo; it's
  in the owner's Play folder.

## Releases

- Bump `versionCode` (and `versionName`) in `app/build.gradle.kts` for every release; Android refuses an update with
  the same or a lower code.
- `assembleRelease` signs with the key named in the gitignored `keystore.properties`. Without it the build falls back
  to the debug key: fine for CI, **never** for a published APK. A release signed with a different key can't be
  installed over the previous one, and the user would have to uninstall and lose their history.
- Before publishing: tests and lint pass, CI is green, the release APK is installed and tried on a device (every tab,
  live readings, no crash in logcat), and `apksigner verify --print-certs` shows `CN=Thunder, O=Redfox`.
- Attach the APK as `Thunder-<version>.apk` with its SHA-256 in the release notes. Only publish a release when the
  owner asks for one.

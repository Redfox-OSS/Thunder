<p align="center">
  <img src="docs/banner.png" width="820" alt="Thunder: see what your battery is really doing. Three phones show the Now, Charging and Health tabs, each built around a green battery cell.">
</p>

# Thunder

[![CI](https://github.com/Redfox-OSS/Thunder/actions/workflows/ci.yml/badge.svg)](https://github.com/Redfox-OSS/Thunder/actions/workflows/ci.yml)
![Android 12+](https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white)
![No internet permission](https://img.shields.io/badge/network-none-success)
![No ads](https://img.shields.io/badge/ads-none-success)
[![Release](https://img.shields.io/github/v/release/Redfox-OSS/Thunder)](https://github.com/Redfox-OSS/Thunder/releases/latest)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)

A battery monitor for Android that shows what your battery is actually doing: live current and watts, how long it
will last, how fast your charger really is, how much capacity the battery has lost, and which apps drained it.

It's free, with no ads, no accounts and no tracking. Thunder has no internet permission, so every reading stays on
your phone.

Every tab is built around one object: a battery cell whose liquid sits at your real level. While charging it rises
and bubbles at a speed set by the real current, so a fast charger visibly boils and a trickle barely moves. At 100%
it fills to the brim and a band of light climbs through it. On Health, the capacity you've lost since new is a
hatched band at the top. On Usage, today's battery use is stacked in layers, one per app.

## Download

Get the APK from the [latest release](https://github.com/Redfox-OSS/Thunder/releases/latest) and install it (Android 12
or newer). Updates are signed with the same key, so later releases install over it and keep your history.

## Screenshots

<p align="center">
  <img src="docs/screenshots/now.png" width="210" alt="Now: the cell at 62% while draining at 538 mA, with power, temperature and voltage beside it and about 10 hours 42 minutes left">
  <img src="docs/screenshots/charging.png" width="210" alt="Charging: the cell at 43% with bubbles rising, charging at 1,838 mA and 7.4 W, full in 2 hours 2 minutes, named as Samsung super fast charging">
  <img src="docs/screenshots/full.png" width="210" alt="Full: the cell filled to the brim at 100%, with a band of light rising through it">
</p>
<p align="center">
  <img src="docs/screenshots/now-tiles.png" width="210" alt="Now, scrolled: tiles for screen-on and screen-off drain per hour, deep sleep, battery used, charge held now, design capacity, health and cycles">
  <img src="docs/screenshots/charging-tiles.png" width="210" alt="Charging, scrolled: the last 15 minutes of current as a live graph, and tiles for this charge: super fast charging with a 25 W charger, started 12 minutes ago at 38%, 310 mAh added, lowest and highest current">
  <img src="docs/screenshots/usage.png" width="210" alt="Usage: 1,370 mAh used today shown as green layers in the cell, one per app, and the app breakdown led by Chrome">
</p>
<p align="center">
  <img src="docs/screenshots/health.png" width="210" alt="Health: 95% health, 5,723 of 6,000 mAh, measured from five full charges, with the lost capacity as a hatched band">
  <img src="docs/screenshots/history.png" width="210" alt="History: the live session from 96% to 62% and past charges and drains grouped by day">
</p>

## What it does

**Live readings**
- Current in mA and power in watts, updated every second while the app is open. Tap any reading for a graph over
  15 minutes, 1 hour, 6 hours or 24 hours, and drag along the line to read any moment.
- Voltage and temperature in °C, °F or K.
- Time to full while charging (including when it reaches your charge alarm's level) and time left while draining.

**Drain**
- Battery use per hour with the screen on and with it off, measured since you unplugged.
- Deep sleep: how much of the screen-off time the phone actually slept.

**Charging**
- What kind of charging you're getting, by name: SUPERVOOC or VOOC on OnePlus, OPPO and realme, HyperCharge on
  Xiaomi, Redmi and POCO, FlashCharge on vivo and iQOO, TurboPower on Motorola, super fast charging (and 2.0) on
  Samsung, and fast, standard or slow charging everywhere else. A maker's own name only shows when the battery is
  actually taking that maker's speed (or the charger negotiated it), which happens only with the official charger
  and cable.
- Each charge's start, energy added, lowest and highest current, peak temperature and the cycles it cost.

**Health**
- Real capacity, measured from your own charges: each charge that adds more than 60% is scaled to a full battery,
  and the last five are averaged. Until then, Thunder reads the phone's fuel gauge.
- Health as a percentage of the design capacity, the capacity over time, and the cycle count where the phone
  reports it.

**Usage and history**
- Battery used per app today: Thunder counts the energy drawn while each app is on screen.
- Every charge and drain is saved with its levels, energy, duration, rate and a graph of its current.

**Alerts and everywhere else**
- Alarms when the battery reaches a charge level (80% by default), is full, runs low or gets hot.
- Battery levels of paired Bluetooth headphones, watches and controllers, with a low-battery alarm.
- A live number in the status bar: current, power, level or temperature.
- A floating card over other apps with current, power, voltage and temperature.
- Four home screen widgets: level, power, temperature and health.
- Calibration for phones that report current oddly: microamps or milliamps, flipped sign, dual-cell batteries and a
  custom battery size. Auto works these out from the first few readings.

## Permissions

| Permission | Why |
|---|---|
| Notifications | The always-on notification that keeps readings coming and shows the status bar number; alarms |
| Foreground service (special use) | Readings and charge logging continue while the app is closed |
| Start at boot | Monitoring resumes after a restart |
| Usage access (you grant it in Settings) | Knowing which app is on screen, for battery use per app |
| See all apps | Showing app names and icons in the usage list |
| Nearby devices (Bluetooth) | Reading the battery level of paired devices |
| Display over other apps (you grant it in Settings) | The floating readout |

Thunder asks for each one only when you use the feature that needs it. It has no internet permission.

## How the numbers work

- **Units and sign.** Android reports current through `BatteryManager`, but phones disagree: most use microamps,
  some (Samsung) milliamps, and some flip the sign. Any magnitude over 15,000 can only be microamps, and a positive
  reading while unplugged means the sign is flipped. Auto settles on both and saves them; Settings lets you override.
- **Energy.** When the phone has a fuel-gauge counter, Thunder uses the change in it, which stays exact across deep
  sleep; otherwise it integrates the current over time.
- **Capacity.** The design capacity comes from the system's power profile, the number the phone's own battery
  screens use. You can set it yourself if your phone reports it wrong.
- **Battery cost of Thunder itself.** It reads every second while open, every 2 seconds with the screen on, and every
  30 seconds with it off. The cell animates only while it's on screen, and holds still when system animations are
  off.

## Build

Requirements: JDK 21 and the Android SDK (compile SDK 36.1). Android 12 or newer on the phone.

```bash
./gradlew :app:installDebug
```

Release builds are minified with R8 (`./gradlew :app:assembleRelease`). They're signed with the key named in a
gitignored `keystore.properties` in the project root (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`); without
it they fall back to the debug key, so a fresh clone still builds.

**Demo mode.** Debug builds can show scripted readings and a week of sample history, which is how the screenshots
above were made. It replaces the saved history on that device:

```bash
adb shell am start -n dev.redfox.thunder/.MainActivity --es demo charging   # or draining, full
```

The phone frames and banner are rendered from `docs/raw/` by the pages in `tools/frame/` with headless Chrome.

## Project layout

| Path | What |
|---|---|
| `app/src/main/java/dev/redfox/thunder/data/` | Reading the battery, calibration, sessions, per-app accounting, Room and DataStore |
| `app/src/main/java/dev/redfox/thunder/service/` | The monitoring service, notifications and status bar icon, alarms, floating overlay |
| `app/src/main/java/dev/redfox/thunder/ui/` | The five tabs, settings, and the shared kit (`kit/Cell.kt` is the battery cell) |
| `app/src/main/java/dev/redfox/thunder/widget/` | Home screen widgets (Glance) |

## Design

Built with [Bedrock](https://github.com/Redfox-OSS/bedrock), a Jetpack Compose design system with dark surfaces,
frosted glass, colour inside surfaces and calm motion that never overshoots. Thunder uses its Moss accent and the
compact navigation bar that slims down while you scroll.

## Credits

- [Inter](https://rsms.me/inter/) by Rasmus Andersson (SIL Open Font License), bundled through Bedrock.
- The settings cog is adapted from [Lucide](https://lucide.dev) (ISC). Other icons are drawn for Thunder.

## License

[GPL-3.0](LICENSE). Thunder is free software: you can use, study, share and change it under the same terms.

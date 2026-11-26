# ParkAR

ParkAR is an Android augmented reality app that saves where you parked and guides you back to your car.

> University AR project, built in 4 weekly steps. This README is updated every week.
> **Status: Week 1, foundation + save the spot + 2D compass finder.**

## Features

| Feature | Week | Status |
|---|---|---|
| Save spot: GPS + accuracy indicator, photo, note, plate, level | 1 | ✅ |
| Paid-parking timer + reminder notification 10 min before the end | 1 | ✅ |
| Spot history in Room, with one active spot at a time | 1 | ✅ |
| 2D compass "Find my car": arrow, distance, proximity vibration | 1 | ✅ |
| **Markerless AR** (ARCore planes + Geospatial API, with a GPS + compass fallback) | 2 | ⏳ |
| **Marker-based AR**: printed pillar markers (ARCore Augmented Images) for underground parking | 3 | ⏳ |
| **AI**: car detection (MediaPipe EfficientDet-Lite0) | 3 | ⏳ |
| **AI**: plate OCR (ML Kit) → "This is your car!" | 4 | ⏳ |

## Tech stack

- Kotlin, Jetpack Compose, Material 3, single activity, Compose Navigation
- MVVM + Hilt (dependency injection)
- Room (parking spot storage), WorkManager (reminders)
- Fused Location Provider + rotation vector sensor (compass)
- Later weeks: ARCore + SceneView, MediaPipe Tasks Vision, ML Kit Text Recognition, 3D models made in Blender (`.glb`)

All dependency versions are in [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

## Project structure

```
app/src/main/java/com/parkar/app/
├── data/        Room entity (ParkingSpot), DAO, database, repository
├── di/          Hilt module (Room, FusedLocationProviderClient)
├── location/    LocationTracker (GPS flow), HeadingSensor (compass), GeoMath (haversine, bearing)
├── feedback/    ProximityVibrator (pulse rate depends on distance)
├── reminder/    WorkManager worker + scheduler for the paid-parking reminder
├── photo/       PhotoStorage (FileProvider + EXIF-aware decoding)
├── settings/    AppSettings (SharedPreferences)
└── ui/          Compose screens: home, save, compass, settings, navigation, theme, components
```

## Build and run

1. Install **Android Studio** (latest stable). It ships the JDK the build uses.
2. Open this folder in Android Studio. It creates `local.properties` with your `sdk.dir`.
3. Plug in an Android phone (Android 8.0 / API 26 or newer) with **USB debugging** enabled
   (Settings → About phone → tap "Build number" 7 times → Developer options → USB debugging).
4. Press **Run ▶** in Android Studio, or **double-click `run.bat`** (Windows). The script builds the app, installs it on the phone and starts it.

> `local.properties` is git-ignored. Never commit it: from week 2 it holds the ARCore API key.

### ARCore API key (needed from week 2)

Add this line to `local.properties`. Step-by-step instructions for creating the key come in week 2.

```
ARCORE_API_KEY=your_key_here
```

## Language

The UI is in French by default and switches to English when the phone language is English.
All text is in `res/values/strings.xml` (FR) and `res/values-en/strings.xml` (EN).

## Weekly updates

- [Week 1](docs/weekly/week1.md)

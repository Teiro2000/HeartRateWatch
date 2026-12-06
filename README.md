# PulseGuard

PulseGuard is an Android app for a simple daily training habit. It has two parts: a short **daily stretch routine** for posture and back balance, and a **strength workout log** that ranks your lifts against your bodyweight.

> The repository is still named `HeartRateWatch` because the project started as a Wear OS heart-rate app. The watch app, heart-rate alerts, cardio tracking and food tracking have since been removed, so PulseGuard is now a phone-only app.

## Features

### Daily stretches
- A new routine every day, picked at random from gentle moves for the upper back, chest and shoulders, back, core, sides of the trunk, and hips and legs.
- A built-in timer for each stretch, with a drawing of the form and steps for how to do it. Two-sided moves are done evenly on both sides.
- **My curve:** enter which way your upper and lower back curve, and the routine adds matching moves with rotational breathing cues. A drawing of the back shows what you entered.
- **My exercises:** add your own moves, such as ones a physiotherapist gave you.
- A daily streak and an optional reminder at a time you choose.

These are general exercises, not a treatment plan for any medical condition.

### Strength workouts
- Log workouts from saved templates (for example "Leg day"), or start an empty workout and add exercises as you go.
- Record weight and reps for each set, or seconds held for timed exercises such as planks, with a built-in timer.
- See your notes from the last time you did each exercise, and rate how hard each workout felt.
- Squat, bench press and deadlift are logged without the bar. The app adds the 45 lb bar for you.
- Get a personal-best alert when you beat your estimated one-rep max, heaviest set or longest hold.
- Use pounds or kilograms.

### Strength ranks
- Each lift gets a rank based on your bodyweight and sex, from Rookie through Bronze, Silver, Gold, Platinum, Diamond, Master and Grandmaster up to Legend. You also get one overall rank.
- Exercises without a standard of their own can be compared to a similar lift, or left unranked.
- A rank calculator shows what rank any weight and reps (or hold time) would earn, along with the estimated one-rep max.

### Weekly recap
- A Monday-to-Sunday summary of active days, stretch days, workouts, sets, total weight lifted, time spent in holds, and new personal bests.

### Your data
- Everything stays on the phone. Nothing is sent to a server.
- **Backup and restore:** save everything to a single file, then restore it on the same phone or a new one.
- **Import and export:** move your workout history in and out as a `.csv` file, or import from an Excel (`.xlsx`) sheet. Use one row per set with a header row (`Workout | Date | Exercise | Set | Weight (lb) | Reps | Seconds | ...`). Exports can be edited in a spreadsheet and imported back without creating duplicates.
- Light and dark themes.

## Install

Download `PulseGuard-phone.apk` from the [latest build](https://github.com/Teiro2000/HeartRateWatch/releases/tag/latest-build) on your Android phone and open it. You may need to allow installing apps from unknown sources. The app needs Android 8.0 or later.

The APK is signed with the debug key that is committed to this repository. It is fine for sideloading onto your own devices, but not for publishing to a store.

## Build from source

You need Android Studio (or the Android SDK) and Gradle 9.7.1. The repository doesn't include a Gradle wrapper script, so open the project in Android Studio and run the `mobile` configuration, or run:

```
gradle :mobile:assembleDebug
```

The APK is written to `mobile/build/outputs/apk/debug/`. To run the unit tests:

```
gradle :mobile:testDebugUnitTest
```

A GitHub Actions workflow (`.github/workflows/release.yml`) builds the APK. Run it manually to update the rolling **latest-build** pre-release, or push a tag such as `v1.0` to create a versioned release.

## Tech

Kotlin, Jetpack Compose, Material 3, and Jetpack DataStore for local storage. Minimum SDK 26, target SDK 37.

# YSK Fitness — Android & Wear OS Companion (Pixel 9 Pro XL + Pixel Watch 4)

A multi-module Android + Wear OS fitness system built with Material 3 Expressive, sharing identical `applicationId` (`com.kinetix.pulse`) and signing configuration across phone and watch for seamless Wearable DataLayer sync.

## Features
- **Balanced Weekly Split & Flexible Quota Tracking:** Mon Upper A (`Chest Press`, `Lat Pulldown`, `Shoulder Press`, `Dumbbell Lateral Raises`, `Tricep Machine`, `Bicep Machine`), Tue & Fri Lower Body + Core (`Leg Extension`, `Leg Curl`, `Leg Press`, `Inner Thigh`, `Seated Ab Crunch Machine`), Wed Cardio + Battle Ropes (with optional Seated Ab Crunch core finisher) or 25m Pool Swimming, Thu Upper B (`Seated Row`, `Pec Deck Fly`, `Rear Delt`, `Dumbbell Lateral Raises`, `Dumbbell Bicep Curls`, `Hammer Curls`).
- **Dynamic Rep Ranges & Smart Default Weight Progression:** Compound lifts (`3 × 8–12`, `2:00` rest), isolations (`3 × 10–15`, `1:15–1:30` rest), live per-set weight overrides on phone & watch, and automatic next-session weight progression when bumping load on final sets.
- **3D Studio Muscle Anatomy Maps:** Per-exercise and full-day Planned vs. Actual 3D anatomical muscle maps (including out-of-plan exercises and incline treadmill/swimming cardio highlights).
- **Wear OS Companion (`:wear`):** Manual strength set/rep logging, circular shaded pill bezel countdown ring, configurable `2m + 30m @ 15% + 3m` Incline Treadmill protocol, Battle Ropes HIIT intervals, and native Wear Health Services 25m Pool Swimming with Automatic Water Lock.
- **Google Health Connect & In-App OTA Updates:** Two-way Active Energy & workout sync (including native per-exercise `ExerciseSegment`s and weights), plus a **Settings** tab with Body Profile customization and built-in **GitHub Releases OTA updates** (`yusuf-sadur/Kinetix-Fitness-App`).

## Module Overview
- **`:shared`** (`com.kinetix.pulse.shared`) — Shared Room entities/DAOs, exercise catalog & anatomy mappings, ACSM/Keytel calorie engine, smart progression logic, and Wearable DataLayer contracts.
- **`:mobile`** (`com.kinetix.pulse`, minSdk 28, targetSdk 35) — Material 3 Expressive phone app with Home, Workouts, Progress, and Settings + OTA updater.
- **`:wear`** (`com.kinetix.pulse`, minSdk 30, targetSdk 35) — Wear Compose Material 3 companion with Horologist DataLayer, Wear Health Services `ExerciseClient`, and `OngoingActivity`.

## Build & Release
```powershell
.\gradlew.bat :shared:testReleaseUnitTest :mobile:assembleRelease :wear:assembleRelease
```

Optional signing configuration in root `keystore.properties` (git-ignored):
```properties
storeFile=keystore/ysk-fitness-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=ysk-fitness
keyPassword=YOUR_KEY_PASSWORD
githubRepo=yusuf-sadur/Kinetix-Fitness-App
```

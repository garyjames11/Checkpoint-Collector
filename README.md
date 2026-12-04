# Checkpoint Collector (v0.2)

Android app for logging LiDAR checkpoints. Target: Pixel 10 (Android 16). minSdk 33.

## Build
1. Install Android Studio (Ladybug or newer). Open this folder.
2. Let Gradle sync (needs internet the first time).
3. Plug in the phone (USB debugging on) and press Run, or Build > Build APK(s).
   Release/side-loading on a company-managed phone needs IT approval.

## What is in it
- Home: remembers last MOB & project, auto-suggests next session number, light/dark theme toggle,
  saved session list with Exported badges, Export.
- Collect: dark telemetry header (auto point number, live UTC, coordinates, altitude, calm GNSS/SYSTEM status pill),
  ASPRS 2.2 surface class chips (Open/ Flat - NVA, Vegetation - VVA), description + wrapping quick presets
  (Paintline, Road, Gravel, Short grass, Brush, Forested + recent descriptions), glove-friendly timer presets
  (5–90 s) & stepper, EXIF-corrected photo thumbnails with tap-to-preview.
- Countdown popup: opens on Collect with tap haptic, stays awake, closes itself at 0 (beep + double-pulse
  vibration), records occupation end UTC, and advances the form. Includes a two-step Cancel option to
  discard an accidental capture.
- Session data: tap a point to edit its description, ASPRS class, or photos, or delete it. Warns before
  deleting an unexported session.
- Export: pick sessions (newest day pre-selected), CSV and/or photos, one ZIP (JPEGs stored uncompressed
  for speed): csv/MOB_PROJ_Snn_DDD.csv and photos/MOB_PROJ_Snn_DDD_Pnnn_k.jpg.
  Save to phone (pick Downloads in the save screen), Share, or delete selected sessions (with confirmation).

## Time and position
UTC comes from the GNSS receiver (GPS provider), carried forward by the monotonic clock,
not the phone's system clock. If there is no fix newer than 5 s, the point falls back to the
phone clock and is marked SYSTEM in the time_source column with empty lat/lon.

## CSV columns
"ObjectId","Lat","Lon","Alt","name","description","changed","pictureFolder","pictureName","picturePath","created","altitude","mob","project","session","utc_time","end_utc","time_source","hacc_m","averaging_time","land_cover","asprs_class"
ObjectId = unique sequential checkpoint ID per (MOB, project), continuing across sessions and days.
name = point number within the session.
pictureFolder / pictureName / picturePath = photo folder ("photos"), semicolon-separated filenames, and relative paths inside the ZIP.
created = UTC start timestamp formatted as yyyy-MM-dd-HH-mm-ss (e.g. 2026-06-18-09-45-26).
Alt / altitude = GNSS altitude in meters (WGS84 ellipsoid height from Android Location).
end_utc = UTC timestamp when the countdown completed (start + monotonic elapsed).
averaging_time = the countdown length in seconds that was set when the point was collected.
land_cover / asprs_class = ASPRS 2.2 surface class (NVA_OPEN, VVA_VEG) and NVA/VVA category.

## Tests
Pure logic (naming, CSV, timestamping, countdown, ZIP) is in app/src/main/java/.../core and is
covered by app/src/test (run: ./gradlew test).

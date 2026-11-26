# Week 1: Foundation + save the spot

## Goal

Build the app skeleton and the "save my parking spot" feature, plus a 2D compass that guides the user back to the car. The compass is a safety net in case AR is unavailable, and it becomes the GPS + compass fallback in week 2.

**Demo:** save a spot, walk away, and let the compass bring you back.

## What was done

- **Project setup:** Gradle version catalog, Kotlin + Jetpack Compose (Material 3), Hilt, Compose Navigation (single activity), `.gitignore`, `README.md`.
- **Screens:** Home, Save spot, Find my car (compass), Settings. Placeholder screens for AR (week 2) and Indoor (week 3).
- **Location permission flow:**
  - The app asks on first use.
  - If the user refuses, the app explains why it needs location and offers "Allow" and "Open settings".
  - If only approximate location is granted, the app shows a warning.
  - If GPS is switched off, the app offers a "Turn on location" button.
  - The app checks again every time the screen comes back to the foreground.
- **Save spot:**
  - Live GPS accuracy indicator: green ≤ 10 m, amber ≤ 30 m, red otherwise.
  - Photo from the system camera app, rotated correctly using EXIF data.
  - Licence plate, level and note fields.
  - Paid-until time: +30 min, +1 h, +2 h, or a custom time.
- **Room storage:** `ParkingSpot` entity with every field from the brief. The full history is kept, and only one spot is active at a time (enforced in a single transaction).
- **Home card:** shows the photo, plate, time parked ("parked 25 min ago"), level, note, saved accuracy and a paid-parking countdown. The countdown turns amber in the last 10 minutes and red once parking has expired. The card also has "Find my car" and "Clear spot" buttons (clearing asks for confirmation).
- **Reminder:** WorkManager shows a notification 10 minutes before paid parking ends. It still works if the app is closed. On Android 13+ the app asks for notification permission.
- **Compass finder:**
  - Haversine distance and initial bearing to the car.
  - Device heading from the rotation vector sensor, smoothed and corrected from magnetic north to true north.
  - The animated arrow always turns the short way.
  - Shows a calibration hint when compass accuracy is low.
  - On phones without a compass, shows a text direction instead (for example "head north-east (45°)").
  - Shows "You have arrived!" within 5 m, with hysteresis so it doesn't flicker.
- **Vibration:** one pulse every 2 s beyond 50 m, getting faster linearly down to every 0.5 s under 10 m, then one long pulse on arrival. It can be switched off on the compass screen or in Settings.
- **French UI by default, English translation included.**

## How to test on a real phone

1. Run the app from Android Studio on the phone.
2. **Home** shows "Aucune place enregistrée". Tap **Je suis garé ici**.
3. Allow location ("precise"). Wait for the accuracy dot to turn green or amber. Outdoors this takes 5–20 s.
4. Tap **Ajouter une photo**, allow the camera, and take a photo.
5. Type a plate (e.g. `12345 ب 6`), a level (`-2`) and a note.
6. Tap **+30 min** (or **Autre heure…**) and allow notifications.
7. Tap **Enregistrer**. Home now shows the card with the photo and the timer.
8. Tap **Trouver ma voiture** and walk 50–100 m away. Check that:
   - the arrow points back toward the car as you turn,
   - the distance grows,
   - the vibration slows down.
9. Walk back. The vibration should speed up, then give one long pulse and show "Vous êtes arrivé !".
10. **Reminder test:** use **Autre heure…** and pick a time 11 minutes from now. The notification should appear about 1 minute later.
11. **Failure cases to try:**
    - Deny location: you get the explanation and the two buttons.
    - Turn GPS off in quick settings: you get the "Turn on location" card. Turn GPS back on and the screen recovers by itself.
    - Deny the camera: you get a snackbar message.
12. Change the phone language to English: the whole UI switches to English.

## Screenshots to take for the update

- Home, empty state
- Save screen with the green accuracy indicator and a photo
- Home card with the photo, plate and paid timer
- Compass screen pointing to the car, showing the distance
- "You have arrived" screen
- The reminder notification
- Location-denied card (to show error handling)

## Problems / notes

- Phone GPS is only accurate to about 3–10 m outdoors, so the arrival threshold is 5 m and the arrow can wobble near the car. Week 2 (ARCore Geospatial / VPS) improves this.
- The compass is unreliable near cars and metal structures. That is why we show the calibration hint. It is also another reason for the marker-based indoor mode in week 3.
- The screen is locked to portrait to keep the compass (and later AR) maths simple.

## Next steps (week 2)

- ARCore availability check and an AR screen with SceneView.
- Ground plane detection, AR arrows on the ground, and a 3D pin at the car.
- Geospatial API with a VPS availability check and an automatic fallback to GPS + compass, reusing this week's `GeoMath` and `HeadingSensor`.
- Step-by-step guide to creating the ARCore API key.

# Week 4: Plate matching, polish, deliverables

## Goal

Recognise **your** car among the others by reading licence plates. Then finish the app: settings, debug overlay, English, accessibility, error handling, and the documents for the final presentation.

**Demo:** the full scenario, from parking to finding the car.

## What was done

- **Plate OCR (ML Kit Text Recognition, Latin, on-device):**
  - For the 2 biggest detected cars, the app crops the lower 55 % of the box, where the plate is, and runs OCR. This runs at most every 0.6 s.
  - **`PlateMatcher` compares digits only.** Moroccan plates (`12345 | ب | 6`) have an Arabic letter that the Latin model can't read.
  - A match allows **one wrong digit** or **one missing digit**, and needs at least 4 saved digits.
  - On a match the car gets a **green box** and the label "Your car". A **"This is your car!"** banner appears and the phone vibrates with a success pattern.
  - The match is remembered for 3 s and follows the same car by box overlap (IoU), so OCR isn't needed on every frame.
- **Scan the plate when saving:** the icon in the plate field takes a photo, runs OCR, and fills in the line with the most digits.
- **Settings:**
  - vibration on/off,
  - **AI detection on/off** (also toggled by the button on the AR screen),
  - **debug info** on/off,
  - whether an ARCore API key is present.
- **Debug overlay (AR screens):**
  - AR FPS, tracking state, number of planes,
  - navigation mode, Earth state, VPS, geospatial accuracy,
  - AI status, **inference time (ms)**, analysed frames/s,
  - **OCR time (ms)** and the last OCR text,
  - number of vehicles.
- **Error handling:**
  - Location: permission denied, approximate location only, GPS off.
  - Camera permission denied.
  - ARCore: unsupported, not installed, needs update, check failed, session failed, never starts.
  - Tracking lost: the reason is shown.
  - Markers fail to load.
  - AI model fails to load.
  - OCR finds nothing.
  - Notifications denied.
  - None of these crash the app; each one shows a clear message.
- **English translation** of every new string (French stays the default). Content descriptions on icons, big buttons, high contrast.
- **APK size:** native libraries are kept only for `arm64-v8a` (phones) and `x86_64` (emulator). That takes the debug APK from 178 MB to about 112 MB.

## How to test the full scenario

1. **Save (outdoor):** I parked here, then wait for green accuracy. Add a photo, and use the scan icon to read the plate. Set +1 h paid parking. Save.
2. Walk 50 m away. **Find my car:** AR arrows on the ground, distance, vibration.
3. Near the car park: grey boxes appear on the cars. When your car's plate is readable (1–4 m, facing the rear or front), it turns **green** with "This is your car!".
4. **Indoor:** save a spot by scanning a pillar marker. Go to another pillar, then Find my car (pillar), then scan it to get the arrow and the distance.
5. **Settings → Debug info:** take screenshots of the inference time for the report.

## Screenshots / video to take

- Green "This is your car!" box among grey boxes. **This is the key shot for the AI bonus.**
- Debug overlay with inference time and OCR time
- Settings screen
- **Record a 1–2 min video of the full scenario.** It is your backup if the live demo fails (see `docs/presentation-plan.md`).

## Problems / notes

- OCR needs the plate to be large enough in the image. From more than about 5 m it usually fails, so walk closer.
- The detector is the smallest EfficientDet (Lite0), chosen for speed. Lite2 would be more accurate but about 3× slower.
- AR screens can't be tested on the emulator (no ARCore). Use a real phone.

## Deliverables

- `README.md`: description, features, how to build, API key, how to print markers, technologies.
- `docs/report-outline.md`: detailed report outline.
- `docs/presentation-plan.md`: 5-minute plan, demo script, backup plan.

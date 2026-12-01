# ParkAR: report outline

A detailed outline for the final report. Each section lists what to write and which project files or numbers support it. The target length is about 12–18 pages with figures.

---

## 1. Introduction & problem (1 page)

- Lost cars in large outdoor car parks, malls and underground parkings: wasted time, stress, missed paid-parking time.
- Why existing solutions are not enough:
  - Google Maps "saved parking" is a 2D pin only.
  - GPS doesn't work underground.
  - Nothing helps you tell your car apart among identical ones.
- Goal: an Android AR app that saves the spot and **guides the user back in AR, indoors and outdoors**, and **recognises the user's car**.

## 2. Solution overview (1 page)

- User scenario in 4 steps, with a screenshot each:
  1. "I parked here" (GPS, photo, plate, level, paid time).
  2. "Find my car": AR arrows on the ground, distance, vibration.
  3. Underground: scan a pillar marker to get an arrow to the car's pillar.
  4. Near the car: the AI outlines the cars and highlights yours ("This is your car!").
- Table mapping the course requirements to features. Copy it from section 2 of the brief and add the class names.

## 3. Architecture (2 pages)

- MVVM, single activity, Jetpack Compose, Hilt, Room, WorkManager.
- **Figure: architecture diagram.** It renders on GitHub; export it as PNG for the report.

```mermaid
flowchart LR
  subgraph UI["UI (Jetpack Compose)"]
    Home[HomeScreen] --> Save[SaveSpotScreen]
    Home --> ARF[ArFinderScreen]
    Home --> IND[IndoorScreen]
    Home --> CMP[CompassFinderScreen]
  end
  subgraph VM["ViewModels (Hilt)"]
    ARVM[ArFinderViewModel]
    INVM[IndoorViewModel]
    SVM[SaveSpotViewModel]
  end
  subgraph AR["AR (ARCore + SceneView)"]
    ON[OutdoorNavigator\nplanes · Geospatial · GPS fallback]
    IN[IndoorNavigator\nAugmented Images]
  end
  subgraph AI["ai/ (on-device)"]
    CFA[CarFinderAnalyzer] --> DET[MediaPipeCarDetector\nEfficientDet-Lite0]
    CFA --> OCR[PlateReader\nML Kit OCR]
    CFA --> PM[PlateMatcher]
  end
  subgraph DATA["Data"]
    REPO[ParkingRepository] --> ROOM[(Room\nParkingSpot)]
    MR[MarkerRepository\nmarkers + layout JSON]
    LT[LocationTracker\nFused Location]
    HS[HeadingSensor\nrotation vector]
  end
  ARF --> ARVM --> ON
  ARVM --> CFA
  IND --> INVM --> IN
  INVM --> CFA
  INVM --> MR
  Save --> SVM --> REPO
  ARVM --> LT & HS
  SVM --> OCR
```

- Package tour: `data/`, `location/`, `ar/`, `indoor/`, `ai/`, `feedback/`, `reminder/`, `ui/`.
- Threading. Explain why it matters for AR:
  - AR callbacks run on the render thread and must stay fast.
  - The AI runs on `Dispatchers.Default`.
  - Location and sensors arrive as Kotlin Flows that stop when the screen is paused.

## 4. AR techniques (4–5 pages, the core of the grade)

### 4.1 Markerless tracking (outdoor)

- ARCore motion tracking (VIO) plus **horizontal plane detection**. Ground height = the lowest upward-facing plane below the camera (`ArMath.groundHeight`).
- Arrows placed 0.8, 2.3 and 3.8 m ahead on that plane, rotated toward the car (`ArMath.groundArrows`).
- **Geospatial API (VPS):**
  - `checkVpsAvailabilityAsync`.
  - Quality gates: horizontal error < 10 m, yaw error < 15°.
  - `Earth.createAnchor(lat, lng, alt)` for the pin.
  - `Earth.getPose()` to turn the car's GPS position into AR world coordinates.
- **Fallback: GPS + compass.** Include a figure of the angle conventions.
  - Haversine distance and initial bearing (`GeoMath`). Give the formulas.
  - Compass heading from the rotation vector, remapped to `AXIS_X/AXIS_Z` for a phone held upright, and corrected by magnetic declination (`GeomagneticField`).
  - Key idea: *offset = compass heading − AR camera yaw* (smoothed). Then *AR yaw of the car = bearing − offset*. This turns a real-world bearing into an AR direction, using ARCore's stable yaw and the compass only for slow correction.
- Discussion: when each mode is active (indoors, open car parks, city streets).

### 4.2 Marker-based tracking (indoor)

- Why markers: no GPS underground, and they give exact position plus orientation.
- Marker design: random high-contrast shapes vs QR codes (repetitive patterns are bad for ARCore features). Include the overview figure `docs/markers/overview.png`.
- `AugmentedImageDatabase`:
  - built at startup from PNGs, with the physical width (0.20 m),
  - `FULL_TRACKING` vs `LAST_KNOWN_POSE`,
  - an anchor created on the marker.
- Plan → AR transform. Give the equation:
  *AR yaw = marker yaw + (plan bearing − marker facing on plan)*.
  Explain why we use the marker normal on a wall and its bottom edge on a table.
- Layout JSON format and the level logic ("Go to level X first").

### 4.3 Superimposition

- 3D: ground arrows, pin (Earth anchor or estimated position), arrow anchored on the pillar marker. Rendered by Filament through SceneView. Models are `.glb` (placeholder generator plus Blender export).
- 2D: AI boxes drawn over the camera image. Image→screen mapping with `Frame.transformCoordinates2d(IMAGE_PIXELS → VIEW)` and the upright rotation (`CameraFrame`).
- Distance label, mode label, "This is your car!" banner.

## 5. AI model (3 pages, bonus)

- **Choice:** EfficientDet-Lite0 (COCO) through MediaPipe Tasks Vision.
  - Small (4.6 MB, int8), runs on CPU with XNNPACK, no server needed (privacy).
  - Compare with Lite2, YOLO and cloud APIs in a short table: size, latency, accuracy, offline or not.
- **Pipeline figure:** ARCore frame → YUV copy → upright Bitmap → detector (car/truck/motorcycle, score > 0.5) → crop of the plate area → ML Kit OCR → `PlateMatcher` → green / grey boxes.
- **Plate matching:** digits only (the Arabic letter can't be read by the Latin model). One wrong or one missing digit allowed. Show 4–5 examples from `PlateMatcher`.
- **Performance:** take the numbers from the debug overlay on your phone:
  - inference time (ms): mean over about 30 frames,
  - analysed frames/s,
  - AR FPS with AI on vs off,
  - OCR time.
  - Table per phone model if you test several.
- **Accuracy test (small experiment):**
  - 20 photos or scenes: count correct detections and plate matches, at 2 m / 4 m / 6 m.
  - Report precision, recall and the maximum OCR distance.

## 6. Results (1–2 pages)

- Screenshots of each scenario.
- Measured distance error at arrival (GPS mode vs Geospatial mode), from about 5 trials each.
- Indoor: arrow direction error, estimated from 3 markers.
- User feedback from 3–5 classmates, if you have time.

## 7. Limitations (1 page)

- The GPS/compass fallback suffers from magnetic interference near cars. The direction is smoothed but slow.
- Geospatial needs VPS coverage and a view of buildings.
- Markers must be installed and their layout measured. The JSON is entered by hand.
- OCR range is about 5 m, and plates are often dirty or at an angle.
- Lite0 sometimes misses partially hidden cars.
- No iOS version.

## 8. Future work (½ page)

- Community map of free spots (crowd-sourced, privacy-preserving).
- iOS version with ARKit (ARGeoTracking, ARImageAnchor) and Vision / Core ML.
- Automatic parking detection (Activity Recognition: "in vehicle" → "on foot").
- A bigger or custom detector trained on local plates, and an Arabic OCR model.
- Indoor navigation with paths (A* on the pillar graph) instead of a straight line.

## 9. Conclusion (½ page)

## Appendices

- How to build and run (from the README).
- Printing the markers.
- Full layout JSON.

# ParkAR: 5-minute presentation plan

**Team setup:** one person talks, one person runs the phone. The phone's screen is mirrored to the projector (scrcpy, or Android Studio's *Running Devices* with "mirror physical device").

## Minute by minute

| Time | Who | Content | On screen |
|---|---|---|---|
| 0:00–0:30 | Speaker | **Problem.** "Where did I park?" Underground there's no GPS, and identical cars are hard to tell apart. | Title slide + photo of a big car park |
| 0:30–1:00 | Speaker | **Solution in one sentence** + the 3 graded AR techniques + AI bonus | Slide: markerless · marker-based · superimposition · AI |
| 1:00–1:20 | Phone | **Live: save the spot.** I parked here → green accuracy → scan plate → Save | Mirrored phone |
| 1:20–2:20 | Phone | **Live: markerless AR.** Find my car → arrows on the classroom floor, distance, vibration. Mention Geospatial vs GPS + compass fallback. | Mirrored phone |
| 2:20–3:10 | Phone | **Live: marker-based.** Scan the pillar marker on the wall → arrow + "Level -1 · 32 m" → scan a level -2 marker → "Go to level -1 first" | Mirrored phone |
| 3:10–4:00 | Phone | **Live: AI.** Point at the car photos on the laptop screen or printouts → grey boxes → your plate → **green "This is your car!"**. Turn on debug: "inference 25 ms". | Mirrored phone |
| 4:00–4:40 | Speaker | **How it works.** Architecture diagram, the plan→AR equation, the AI pipeline, measured numbers | 2 slides |
| 4:40–5:00 | Speaker | **Limitations + future work** (community map, iOS/ARKit). Thank you. | 1 slide |

## Demo script (prepare in class before the presentation)

1. **Before:**
   - Phone charged, brightness to max, Do Not Disturb on.
   - App installed.
   - Settings: vibration ON, AI ON, debug OFF (turn it on during the AI part).
2. **Markers:**
   - Tape `B1-01` on the wall near the screen and `B1-05` on the opposite wall, both facing the same way (see week 3).
   - Keep a `B2-03` page in your hand.
3. **Saved spot for the indoor demo:**
   - Save the spot **before** the presentation by scanning `B1-05`. Indoors there's no GPS, so saving with the pillar is what works.
   - Note: the outdoor AR demo needs a spot saved **outdoors** with GPS. If the room has no GPS, show the outdoor part with the backup video, or save a spot near the window beforehand.
4. **Cars for the AI:**
   - Laptop or printouts showing 3–4 car photos, one with a plate whose digits match the saved plate. For example, print a fake plate "12345 | ب | 6" and stick it on a toy car or a photo.
   - Test the distance beforehand: OCR works when the plate fills about 1/4 of the screen width.
5. **Mirroring:** run `scrcpy` (or Android Studio → Running Devices) and check it **before** your turn.

## Backup plan (if the live demo fails)

- **Record a 2-minute video** of the whole scenario the day before. Show the outdoor part with real cars and the indoor part with the markers. Put it **in the slides** (embedded, offline) and on a USB key.
- If AR doesn't start (lighting, camera busy): say "here is the recorded run" and play the video from the right timestamp. Prepare 4 chapter timestamps: save, outdoor AR, markers, AI.
- If the projector mirroring fails: pass the phone to the teacher with the app already open on the indoor screen.
- Keep **screenshots** of each step in the slides as the last fallback, including the debug overlay with the inference time.

## Questions to prepare

- *Why not QR codes?* ARCore needs feature-rich, non-repetitive images. QR codes have repeated squares and track poorly. Our markers are random shapes.
- *How do you know the direction without GPS indoors?* The marker's pose gives its orientation in the AR world. The layout tells which way it faces on the plan. Rotating by the difference gives the direction.
- *Why digits only?* The Latin OCR model can't read the Arabic letter on Moroccan plates, so we compare digits and tolerate one error.
- *Does the AI send images to a server?* No. Everything runs on the phone (MediaPipe + ML Kit bundled models).
- *What if Geospatial isn't available?* The app falls back automatically to GPS + compass, mapped into the AR world, and shows which mode is active.

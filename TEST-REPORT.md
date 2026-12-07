# Video Splitter v1.0.0 (revision 4) — what was tested and what is still unproven

Revision 4:
- **Numerar (Number) tool.** It is the fifth round button, next to Ajustes, with a "123" icon. One tap numbers every clip, and each clip burns in its own number. The number is a normal layer: drag it anywhere (it starts in the top-right corner), resize, rotate, change opacity, and pick fonts, shapes, themes and effects. **Custom text:** the app finds the last number in what you type and counts it up, so "parte 2" gives parte 2, parte 3, parte 4…, and "1" gives 1, 2, 3. Leading zeros are kept ("01" → 02), and text without a number gets one ("continuação" → continuação 1, 2…). The panel shows a live line such as "12 clips: parte 2 · parte 3 · parte 4 · parte 5 … parte 13". The old fixed circle switch in Options now opens Numerar instead.
- **Text editor looks** (Legenda and Numerar):
  - 21 built-in Android fonts.
  - 8 shapes.
  - **Effects:** outline, drop shadow, glow, two-colour gradient, ALL CAPS. Tap an effect again to change its colour or turn it off.
  - **14 one-tap themes:** Classic, Neon, Neon pink, Bold outline, Gold, Fire, Ice, Comic, Sticker, Retro, Candy, Minimal, News, Subtitle.
- **Crop photos and logos.** After you pick an image, a crop screen opens: drag the box, drag the corners, and choose Free, 1:1, 4:3, 3:4, 16:9 or 9:16. Reset and Cancel are there too. You can crop again later with the crop button on the Edit card. The whole image is kept, so the crop can always be changed. Undo covers crops too.

Revision 3 (from the first phone test):
- **Undo** on the Split screen: a curved back arrow at the top right of the video, next to Done. Each tap undoes one overlay action (add, delete, move, resize, rotate, opacity, text or style edit), newest first. A whole drag, pinch or slider drag counts as one step. Long-press the arrow to get a menu with "Undo all (N steps)", which goes back to before the first change.
- **Tool panels start closed.** Tapping Legenda, Figurinha/Emoji, Efeitos or Ajustes opens that panel. Tapping the same button again closes it, and tapping another button switches to its panel.
- **Export Queue card on Home** only shows while an export runs. At 100% it stays about 5 s, then slides away. This also works when the app is opened after the export finished in the background, and the card does not come back for that batch. A new export shows it again.
- **Share one clip:** every finished video clip and audio piece has its own share button. Share All stays at the top.
- **Layer editor:** select any text, sticker/emoji, photo or logo and an "Edit" card appears under the video with Size, Opacity and Rotate sliders, plus Duplicate, Bring to front and Delete. On the video you can drag to move, pinch to resize, twist two fingers to rotate, or drag the yellow corner handle to resize and rotate. The export uses the same opacity and rotation.

Revision 2 adds: text layers in shapes with 12 fonts, emoji stickers, gallery photos and transparent PNG logos, all draggable and fixed in place on every clip; an optional clip-number circle; parallel stream-copy clips and buffered I/O.

Date: 2026-12-07. Environment: Linux cloud machine, JDK 21, Gradle 8.14.3. **No Android SDK, no emulator, no phone.**
Google's hosts (`dl.google.com`, `maven.google.com`) are blocked from this machine, so the Android Gradle Plugin and the
AndroidX/Media3 libraries could not be downloaded: **the APK was not built here.**

## Verified here

| Check | Result |
|---|---|
| `core` unit tests (`gradle -p core test`) | **86 tests, 0 failures** |
| — numbering, effects, crop (rev 4) | 9 tests: "1" → 1 2 3 4; "parte 2" → parte 2/3/4; the last number counts ("Dia 5 - parte 1" → parte 3); "01" → 02 … 10, "099" → 100; text without a number gets one; preview line; a number layer turns into the right text per clip and keeps position, opacity and effects; effects, number and crop survive save/restore, and older saves still load; themes set font, colours and effects, and caps works; centred crop ratios give the exact aspect; crop dragging stays inside the image, keeps the 5 % minimum, keeps the ratio and holds the opposite corner |
| — undo history (rev 3) | 5 tests: add → add → remove undoes in reverse order and the removed sticker comes back; a 30-event drag is one step; a slider drag is one step; undo-all returns the very first state even past the 200-step limit; undo-all after partial undos |
| — layer editing (rev 3) | 3 tests: opacity and rotation survive save/restore, and older saved layers still load; opacity clamps to 10–100 %; rotation normalises and snaps to 0/90/180 within 3°; tapping a rotated layer hits only where it is drawn, and the corner handle turns with the layer |
| — overlay layers (new) | 9 tests: layer list survives save/restore (text with `|`, newlines, emoji, paths); placement is proportional, so the same layer lands at the same relative spot at 1080p, 720p and in portrait; layers dragged to an edge stay fully inside the frame; scale clamps; text/emoji/photo/logo sizes follow the short side; every shape (box, pill, circle, heart, star, bubble, burst) contains its centre; the heart has its top notch and two lobes; circle/heart/star boxes are square; clip-number circle is top-centred, ≥ 28 px, and 1–3 digits fit inside |
| — performance math (new) | 3 tests: parallel stream-copy worker count (cores/2, max 3, 1 on low-RAM phones or 1 clip left); sample buffer sizing (track max sample size, 1 MiB default); combined progress of clips running at once |
| — split math | 23 tests: 60s/30s/15s pills, Custom, WhatsApp 60/90, Quantity (incl. cap), File size (keeps each clip under the limit), Custom Split points (sorting/cleaning), Trim, Custom Cut (two clips / joined), too-short errors, tail merging, mockup batch count |
| — key-frame snapping (stream copy) | 5 tests: clips stay back to back, start on key frames, collapsed clips dropped |
| — audio options | 10 tests: estimates for MP3/M4A/WAV × 128/256/320 kbps, segments, interval stepper, MP3 sample-rate rules, AAC caps |
| — MP3 encoder (jump3r) | 3 tests: real encoding of a sine wave at 128/256/320 kbps, stereo/mono, 44.1/48 kHz, 22 kHz → 44.1 kHz resampling; frame headers parsed and checked (sync, MPEG-1 Layer III, bitrate, sample rate, size) |
| — WAV / PCM | 5 tests: header fields, 16-bit round trip, 5.1 → stereo downmix, exact-sample segmenting incl. gaps/late start |
| — texts, names, resolutions, queue, effects | 11 tests ("1h 00m 00s", "12.4 MB", "Perform_Split_01.mp4", 720P sizes never upscale, "Video 2: Exporting... (68%)", colour matrices, custom duration parsing) |
| Engine + media code compiles against the **real Android 15 framework** (Robolectric `android-all` API 35 jar) | **OK** (re-run for revision 4) — `StreamCopyEngine` (growable reused sample buffer), `AudioExtractEngine` (buffered writers), `OverlayRenderer` (layers, shapes, fonts, PNG alpha, counter), `OverlayImages` (gallery import, EXIF rotation, downscale), `VideoInfo/VideoProbe`, `Thumbnails`, `OutputStore` (reproduce with `tools/framework-compile-check`) |
| Haze glass API used by the UI | Checked against the real `haze-android-1.6.0` classes (constructor/modifier signatures) |
| Kotlin syntax of every app file | ktlint 1.8.0 parsed all files (re-run for revision 4), no parse errors (style warnings only) |
| Launcher icon (new, from your yellow video-camera/scissors image, `art/icon-source.jpg`) | Generated for all densities: legacy square and round icons, adaptive icon (foreground with the artwork inside the safe zone, background with the tile's gradient, themed/monochrome layer), 512 px Play Store icon, and the splash logo. Visually checked under circle and squircle masks. Regenerate with `python3 art/make_icons.py` |

## How the three additions work

1. **Layers stay where you put them.** Each text, emoji, photo or logo stores its position as a fraction of the frame (centre x/y, 0–1) and its size relative to the frame's short side. The worker renders the layer bitmap once per video and Media3 lays it over every frame of every clip, so the position is the same in clip 1 and clip 20 and at any output resolution. The live preview draws through the same `OverlayRenderer` code on a frame with the video's own aspect ratio, so what you place is what you get. Drag to move, pinch to resize, Size slider, Bring to front, Delete. Fonts are Android's built-in families (no downloads). Photos and logos are copied into app storage (≤ 1920 px, logos saved as PNG so transparency is kept), so queued jobs still work after a restart.
2. **Clip number.** Options sheet → "Clip number". Each clip gets its own number (1, 2, 3 … first to last) in a small circle at the top centre: a 55 % black disc, a thin white ring and a bold white number with a soft shadow, about 6.5 % of the short side.
3. **Performance.** Original resolution with nothing added = stream copy (no decode, no encode), 2–3 clips at a time, each with its own extractor/muxer and one reused sample buffer; the video is never loaded into memory. Re-encoding uses Media3's default encoder factory, which picks the hardware H.264 encoder first, and runs one clip at a time because phones have few hardware encoder instances. Audio files are written through 256 KiB buffers. Note: any layer or the clip number means re-encoding, because pixels must change.

## NOT verified (needs your machine / phone)

1. **Full Gradle build of the app** (`./gradlew :app:assembleDebug`): the Compose UI, Room (KSP), WorkManager, Media3,
   activity/splashscreen code was written against the documented APIs but never compiled. Expect possibly a few small
   compile fixes on first build. Least certain API spots: Media3 `EditedMediaItemSequence(List)` / `Composition.Builder`,
   `BitmapOverlay.createStaticBitmapOverlay`, `ExoPlayer.setVideoEffects`.
2. **Everything at runtime on a phone**:
   - Stream-copy split (Original resolution): clip boundaries snap to the nearest key frame, so a "30s" clip can be a bit
     shorter/longer (by up to one key-frame interval, usually 1–2 s). Re-encode path cuts exactly.
   - Re-encode path (720P etc., text layers, emoji, photos, logos, effects, adjustments, clip number) via Media3 Transformer.
   - Overlay pixels: the renderer compiles against the real framework but was not run (Robolectric's renderer needs androidx.test from Google Maven, which is blocked here). Check text in each shape, emoji glyphs, logo transparency and the clip-number circle on bright and dark footage.
   - Numerar tool: a different number on every exported clip, effects (outline, glow, gradient, shadow) and themes on real video, the theme preview chips, the crop screen and its gestures.
   - Layer editing on the preview: drag, pinch, two-finger rotate, the corner handle, the Edit card sliders, Undo / Undo all, the "Done" chip, and the play controls hiding while a layer is selected. Also check the Home card hiding 5 s after 100 % and the per-clip share buttons in video and audio folders. The Compose call `FontFamily(Typeface(android.graphics.Typeface))` used for font chips was not compiled.
   - Parallel stream copy: several MediaMuxer outputs at once to MediaStore, speed gain, and resume after the process is killed mid-batch.
   - Audio: MP3 (jump3r is pure Java — expect it to be slower than real time × a few on old phones), M4A (device AAC encoder), WAV, segments.
   - Background: leave the app / lock the screen during a long split; notification text "Clip N of M • K left", progress bar,
     scissors animation (notification refreshed ~2×/s; some launchers throttle this), Cancel action, completion notification with Open.
   - Resume after the system kills the process (unfinished clip deleted and redone, finished clips kept).
   - Android 15 foreground-service time limits (mediaProcessing / dataSync ≈ 6 h per day) for very long batches.
   - Launch effect (system icon zoom → logo splash → home zoom-in), iOS push/pop transitions, predictive back on Android 14+, glass blur (real blur on Android 12+, translucent fallback below).
   - Photo-picker permissions after a reboot (persisted read access is requested; if a phone's picker refuses it, a queued job fails with a "pick it again" message).
   - Share All (ACTION_SEND_MULTIPLE) to WhatsApp/Telegram etc.
   - Android 8–9 path (plain files + FileProvider + storage permission).

## Suggested phone test (15 min)

1. Install debug APK, open: check splash animation.
2. Split / Cut → pick a 3–5 min video → 30s pill → SPLIT & EXPORT → go to home screen, open another app, lock the phone.
   Check notification; come back; Export Folders → clip list → play a clip, Share All.
3. Same video: Legenda → add two texts (Heart + Script, Star + Black) and drag them; Figurinha → an emoji, a photo and a transparent PNG logo in a corner; Options → Clip number on → export. Every clip should show the layers in the same spots, and its own number 1, 2, 3 … at the top.
3b. Original resolution with nothing added on a long video: should be much faster than real time, and clips should appear 2–3 at a time.
4. Multi-video: pick 3 videos → SPLIT & EXPORT ALL → check order (Video 1 Completed, Video 2 Exporting %, Video 3 In Queue).
5. Video to Audio: MP3 256 kbps whole, then WAV split every 60s; play the files.
6. Start a long export, tap Cancel on the notification.

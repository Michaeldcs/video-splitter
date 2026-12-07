# Video Splitter (v1.0.0, versionCode 1)

Free Android app to split / cut videos and extract audio. Kotlin + Jetpack Compose.
No ads, no subscriptions, no premium locks, no account, no INTERNET permission.

## Build

Requirements: Android Studio (Ladybug or newer) or a JDK 17+ with the Android SDK (platform 35).

```
./gradlew :core:test          # unit tests (pure Kotlin, no SDK needed: also `./gradlew -p core test`)
./gradlew :app:assembleDebug  # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease  # minified, signed with the debug key for testing; use your own key to publish
```

## Project layout

| Module / package | What it does |
|---|---|
| `core/` (pure Kotlin) | Split math (`SplitPlanner`: Duration/15-30-60-Custom, WhatsApp 60/90, Quantity, File size, Custom Split points, Trim, Custom Cut), key-frame snapping, resolutions, audio options and estimates, WAV header, PCM segmenter, MP3 encoder wrapper, queue/progress texts, colour effect matrices, file naming, overlay layers (`OverlayLayers.kt`: text/emoji/photo/logo layers, fonts, shapes as polygons, placement, clip-number circle, layer save format), parallel-copy math (`Performance.kt`). 69 unit tests. |
| `app/engine` | `StreamCopyEngine` (MediaExtractor -> MediaMuxer, lossless, one reused sample buffer, used for Original resolution with nothing drawn), `TranscodeEngine` (Media3 Transformer with the hardware encoder first: resolution change, layers, effects, adjustments, clip number, frame-exact cuts), `OverlayRenderer` (draws the layers and the clip-number circle; also used by the live preview), `AudioExtractEngine` (MediaCodec decode -> MP3 / M4A(AAC) / WAV, whole or in segments). No FFmpeg, no native code. |
| `app/work` | `ExportWorker` (WorkManager foreground worker: queue processed one video at a time, stream-copy clips 2–3 in parallel, re-encoded clips one at a time, resumes after a kill, clips recorded in Room as they finish), notifications (clips left, progress bar, animated scissors frames, Cancel, completion with Open). |
| `app/data` | Room database: jobs (one per video = one folder) and clips. |
| `app/ui` | Compose screens: launch splash, Home, Split, Extract Audio, Export Folders, clip list, Settings. Glass kit (`ui/components/Glass.kt`, real blur via Haze), iOS push/pop transitions (`ui/nav/IosTransitions.kt`), spring-draggable glass buttons. |

## Output

- Video clips: `Movies/Video Splitter/<video name>/Perform_Split_01.mp4 …` (file-size mode: `Perform_Split_Size_01.mp4`)
- Audio: `Music/Video Splitter/<video name> (Audio)/<name>_Audio_01.mp3 …`

Android 10+ uses MediaStore (no storage permission). Android 8–9 asks for storage write permission.

## Open-source dependencies (all free)

AndroidX (Compose, Room, WorkManager, Navigation, Core, Media3) – Apache 2.0 · Haze – Apache 2.0 ·
jump3r (pure-Java LAME port, MP3 encoding) – LGPL 2.1+ · Kotlin / kotlinx.coroutines – Apache 2.0.

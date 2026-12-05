# Motion Camera Engine — Release Notes

## v1.0.0 (first release)

### What's new
- Single-file Motion Photo (JPEG + MP4 + XMP) produced per LMC 8.4 / Google Camera spec.
- Fixed-duration motion capture: 3.000 s window, still timestamped at capture start.
- Optional AAC audio in the motion clip.
- Gyroscope metadata track embedded in the MP4 (`meta`/`hdlr`/`gdat`, handler `mdta`), readable back via `MotionPhotoMp4MetadataReader`.
- CameraX 1.7.0 backend (preview, still capture, video recording).
- Liquid Glass / iOS-style Compose UI (no default MaterialTheme).

### Public API (frozen)
- `MotionCameraEngine(context, lifecycleOwner, config, outputDirectory)`
  - `prepare()`, `capture(): CaptureResult`, `release()`
  - `state: StateFlow<EngineState>`
  - `setPreviewSurfaceProvider(provider)`
  - `toggleCamera()`, `flashMode`
- `EngineConfig(motionDurationMs = 3_000L, includeAudio = true)`
- `CaptureResult(motionPhoto: MotionPhotoFile)`
- `EngineState` sealed: `Idle`, `Recording`, `Muxing`, `Ready(result)`, `Failed(cause)`

### Format
- APP1 XMP with `GCamera:MotionPhoto="1"`, `MotionPhotoVersion="1"`, `MotionPhotoPresentationTimestampUs`, `Container:Directory` items (image/jpeg Primary + video/mp4 MotionPhoto).
- MP4 appended after JPEG EOI; `Item:Length` matches MP4 byte length.

### Requirements
- minSdk 27
- Permissions: `CAMERA`, `RECORD_AUDIO`

### Acceptance (S6)
- Entire engine test suite green (`:engine:testDebugUnitTest` → exit 0).
- `:app:compileDebugKotlin` green.

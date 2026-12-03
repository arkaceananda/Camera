# :engine

Android library for image/video acquisition and Motion Photo muxing.

The module is deliberately UI-free so it can be tested independently of any screen or `Activity`. Consumers (`:app`) use only the public API in `com.arka.camera.engine.api`.

## Packages

- `api/` — `MotionCameraEngine`, `EngineConfig`, `CaptureResult`, `EngineState`
- `capture/` — capture controller and pre-shutter ring buffer
- `muxer/` — MP4 muxer, XMP writer, EXIF preservation
- `gyro/` — metadata track writer

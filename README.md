# Motion Camera

Android camera application that produces **Motion Photo** files in the Google/LMC single-file format: a still image with a short video appended and described by XMP metadata. The camera UI is built with Jetpack Compose and a custom visual system.

## Features

- Single-file Motion Photo: JPEG/HEIC still + embedded MP4, indexed with `Container:Directory` XMP
- Fixed-duration motion clip with AAC audio
- Gyro/metadata track in the MP4 container
- Two-file fallback output for consumers that do not read Motion Photo metadata
- UI-free `:engine` module, independently testable
- Custom Compose design system (not the default Material 3 appearance)

## Architecture

| Module | Responsibility |
|---|---|
| `:engine` | Android library: capture controller, MP4 muxer, XMP writer, EXIF preservation, gyro metadata |
| `:app` | Jetpack Compose camera UI and theme |

`:app` consumes only the public API in `com.arka.camera.engine.api`. `:engine` contains no Composable, `Activity`, `View`, or UI resources.

## Configuration

| Item | Value |
|---|---|
| `minSdk` | 27 |
| `compileSdk` / `targetSdk` | 37 |
| Motion duration | 3,000 ms (fixed) |
| Audio | AAC enabled |
| Gyro metadata track | Enabled |
| Still format | JPEG + HEIC |

The build uses AGP's built-in Kotlin support; `org.jetbrains.kotlin.android` is intentionally not applied because it would register a duplicate `kotlin` extension.

## Build

```bash
./gradlew :engine:assembleDebug :app:assembleDebug
```

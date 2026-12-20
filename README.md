# Clip Compress

An Android app that compresses local video and audio files into upload-ready files for social media. It is the Android version of `resolve_export.sh`.

## What it does

- Video inputs become H.264 MP4 files with 8-bit `yuv420p`, AAC 320 kb/s, 48 kHz stereo, and faststart.
- Audio-only inputs become AAC M4A files with 320 kb/s, 48 kHz stereo.
- Local files are selected with Android's system pickers. The app uses no network and requests no broad storage permission.
- Share files from a file manager or other app to Clip Compress. The app skips the review step and starts processing directly with the current settings. On Android 10 or newer, the output goes to `Download/Clip Compress`.
- Pick multiple files, or pick a folder. A folder scan reads direct children only and ignores subfolders.
- Output files go flat into a user-picked delivery folder. For a picked input folder, the default is `<input folder>/delivery`. For multi-selected files on Android 10+, the default is `Download/Clip Compress`.
- Existing output files are skipped. If the output path would equal the input path, the app adds `-converted` to the base name.
- FFmpeg writes each output to the app cache first, then copies it into the delivery folder. The app checks free cache space before starting an item.
- The review step checks all supported files by default and shows the generated FFmpeg command for each item.
- Processing runs in a foreground service with a progress notification and a cancel action. Jobs run one at a time by default, with an optional 2-job parallel mode.

## Defaults

| Setting | Default |
| --- | --- |
| Output resolution | 1080p (downscale only, preserve aspect ratio, even dimensions) |
| Bitrate limit | Auto (scaled from output resolution and source frame rate, anchored at 12 Mb/s at 1080p30) |
| Encoder mode | Auto (tests `h264_mediacodec`, falls back to `libx264`) |
| Preset | Medium |
| Rate control | VBR |
| Quality value in Quality mode | 20 (range 0 to 51, lower is better) |
| Parallel jobs | 1 |

Manual bitrate limits set the peak: average is 0.8x the limit and buffer is 2x the limit. In Quality mode, `libx264` uses CRF with the peak cap. Hardware CQ is used only when the device reports support; otherwise the app warns and uses VBR.

## Project layout

- `app/src/main/java/dev/hidayat/clipcompress/domain/`: pure planning, naming, scaling, bitrate, probe parsing, and FFmpeg argument rules.
- `app/src/main/java/dev/hidayat/clipcompress/data/`: Storage Access Framework helpers, FFprobe wrapper, and hardware encoder capability checks.
- `app/src/main/java/dev/hidayat/clipcompress/batch/`: batch state, runner, and execution logic.
- `app/src/main/java/dev/hidayat/clipcompress/service/`: foreground service and notification handling.
- `app/src/main/java/dev/hidayat/clipcompress/ui/`: Jetpack Compose screens and theme.
- `GLOSSARY.md` and `docs/adr/`: domain terms and design decisions.

## Build

Requirements: JDK 17 or newer, Android SDK with platform 37.1 and build-tools 36.0.0 (or 37.0.0).

```bash
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Supported ABIs: `arm64-v8a` and `x86_64`. Minimum Android version: 8.0 (API 26).

## Live wireless development

Pair and connect the phone first:

```bash
adb pair <phone-ip>:<pairing-port>
adb connect <phone-ip>:<debug-port>
```

Then run the watcher script:

```bash
./dev-wireless.sh
```

The script opens `scrcpy`, waits until the phone is unlocked, builds, installs, and launches the app. It watches `app/src/main` and Gradle files, then rebuilds, reinstalls, and relaunches after each save. Pass `-s <serial>` if more than one device is connected. Pass `-n` to skip `scrcpy`. A failed build keeps the watcher running.

This is a save, rebuild, reinstall, and relaunch loop. For Compose hot reload with state preservation, use Android Studio Live Edit with a wireless device run target.

## Third-party note

The app bundles FFmpegKit Full GPL (`dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl:8.1.9`), which includes FFmpeg and `libx264` under GPL v3 terms. See `NOTICE.md`.

# Use a native Android app with embedded FFmpeg

Clip Compress is a native Kotlin and Jetpack Compose app that embeds FFmpeg for probing and transcoding, instead of wrapping the shell script in Termux or using Media3 Transformer. This keeps the batch behavior of `resolve_export.sh`, supports the full set of input formats, audio extraction, and software H.264 encoding with presets, and adds Android hardware encoding through FFmpeg's MediaCodec wrapper. Trade-offs: the APK includes native FFmpeg libraries, and bundling `libx264` brings GPL licensing obligations.

## Considered Options

- Termux shell wrapper: rejected because it needs Termux and a command-line setup, not a standalone app.
- Media3 Transformer: rejected because it does not cover the full input format set, audio extraction, or the software encoder presets.

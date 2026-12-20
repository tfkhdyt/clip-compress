# Always produce 8-bit yuv420p video

The original script preserves sources deeper than 8 bits with High 10 H.264, but social media apps and mobile players expect 8-bit `yuv420p`. Clip Compress always converts video to 8-bit `yuv420p` and gives up 10-bit output to avoid rejected uploads and bad platform conversions.

## Consequences

The app does not need a separate encoder selection path for 10-bit sources. Hardware encoding stays eligible for every video source.

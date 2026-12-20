# Clip Compress

An Android app that compresses local video and audio files into upload-ready files for social media, using the delivery rules of the `resolve_export.sh` script.

## Language

**Input file**:
A local media file chosen by the user, either through multi-select, as a direct child of a picked input folder, or by sharing from another app.
_Avoid_: Source, item, asset

**Input folder**:
A folder chosen by the user whose direct children are offered as input files. Subfolders are not scanned.
_Avoid_: Search path, source directory, root

**Batch**:
The set of input files the user reviews and processes together with one group of settings.
_Avoid_: Job, job list

**Output file**:
A converted file produced from one input file. A video input produces an MP4; an audio-only input produces an M4A.
_Avoid_: Export, result, destination file

**Delivery folder**:
The destination folder for **Output file** entries. For an **Input folder**, its default is a `delivery` child folder. For multi-selected **Input file** entries on Android 10 or newer, its default is `Download/Clip Compress`.
_Avoid_: Export directory, output directory

**Output resolution**:
The maximum resolution of a video output. Scaling reduces a source that is larger than the target and never enlarges a smaller source.
_Avoid_: Target size, downscale setting

**Bitrate limit**:
The optional peak bitrate ceiling for a video output. `Auto` derives the average, peak, and buffer values from the output resolution and source frame rate.
_Avoid_: Max bitrate, target bitrate

**Quality value**:
The encoder-specific quality level from 0 to 51 used in **Quality mode**, where a lower value gives higher quality.
_Avoid_: CRF when speaking about every encoder

**Quality mode**:
A rate-control mode that targets visual quality with a **Quality value** instead of a target bitrate. The default VBR mode uses a target bitrate.
_Avoid_: CRF mode, CQ mode

**Encoder mode**:
The choice between automatic encoder selection, the Android hardware encoder, and the software encoder. Automatic mode tests the hardware encoder and falls back to software.
_Avoid_: Encoder type, codec mode

**Preset**:
A speed and compression choice of Slow, Medium, Fast, or Hp. It applies to the software encoder; hardware encoding ignores it.
_Avoid_: Quality preset, speed setting

**Review step**:
The screen where the user checks the **Input file** entries for a **Batch**, sets the processing settings, and previews the result before starting.
_Avoid_: Dry run, confirmation dialog

**Collision suffix**:
The `-converted` suffix added to a file name when an **Output file** would otherwise have the same path as its **Input file**.
_Avoid_: Rename suffix

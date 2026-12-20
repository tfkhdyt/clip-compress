# Use system file pickers and user-picked destination folders

Clip Compress uses Android's Storage Access Framework for all local input and output, with no broad storage permission. The user either multi-selects input files or picks an input folder whose direct children become input files. Output goes to a destination folder chosen by the user, defaulting to a `delivery` child of the input folder for folder input, or to the `Download/Clip Compress` MediaStore folder for multi-selected files on Android 10 or newer. All outputs are written flat there. This follows scoped storage rules at the cost of working with document URIs instead of direct file paths.

## Considered Options

- Broad storage permissions with direct file paths: rejected because it bypasses scoped storage and fails on modern Android versions.
- App-owned output folder through MediaStore: rejected because the default `delivery` folder beside the input matches the script and is easier to find.

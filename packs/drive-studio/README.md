# ApexStudio Filters Effects — Drive backend

This folder builds the files for the Google Drive folder:

`ApexStudio Filters Effects` — folder id `1mOmFuuGjhd5JOUXsKKe1i33Aa_tj1tys`
(`https://drive.google.com/drive/folders/1mOmFuuGjhd5JOUXsKKe1i33Aa_tj1tys`,
sharing: **Anyone with the link — Viewer**).

## Generate the files

```bash
python3 packs/drive-studio/generate_drive_pack.py
```

The script writes `dist/` with one JSON file per item and a manifest template.
Each item is smaller than 1 MiB. The manifest records the exact byte size and
SHA-256 of every file; the app rejects a file that does not match.

## Upload steps

1. Upload these 7 item files from `dist/` to the Drive folder, names unchanged:
   - `drive_filter_velvet_night.json`
   - `drive_filter_coastal_film.json`
   - `drive_filter_sunlit_skin.json`
   - `drive_filter_steel_rain.json`
   - `drive_effect_aurora_glass.json`
   - `drive_effect_ember_halo.json`
   - `drive_effect_violet_scan.json`
2. For each uploaded file, copy its **file id** from the share link
   (`https://drive.google.com/file/d/<FILE_ID>/view`).
3. Open `dist/apexstudio-drive-manifest.json`. Replace every
   `PASTE_DRIVE_FILE_ID_*` value with the matching real file id. Do not change
   `sizeBytes` or `sha256`.
4. Upload the edited manifest as `apexstudio-drive-manifest.json` to the same
   folder. Copy its file id.
5. Save the manifest id as the project secret / build value
   `APEX_DRIVE_MANIFEST_ID` (env var or `local.properties`), then rebuild. The
   app reads it as `BuildConfig.DRIVE_MANIFEST_FILE_ID`. When it is blank, the
   Drive rows stay hidden and no network request is made.
6. Keep every file as a Drive file (not a Google Doc). The app downloads
   `https://drive.google.com/uc?export=download&id=<FILE_ID>` for the single
   item the user taps.

## What the app checks

- Manifest schema `apexstudio_drive_v1`, version 1, folder id match.
- Item id, category, file name and Drive file id are safe patterns.
- `sizeBytes` is between 1 byte and 1 MiB.
- SHA-256 is 64 lowercase hex characters and must match the file.
- Filter payload `apexstudio_grade_v1`: 9 numeric parameters in strict ranges.
- Effect payload `apexstudio_fx_v1`: allowlisted shader family + numeric range.
- Files are cached under `filesDir/drive_studio/items`; a cached file that no
  longer matches its size or SHA-256 is deleted and not applied.

If you edit a payload, regenerate the pack so the new size and SHA-256 go into
the manifest together with the new file.

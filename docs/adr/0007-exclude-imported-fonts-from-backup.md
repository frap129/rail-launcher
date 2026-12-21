# 7. Exclude Imported fonts and Theme wallpapers from Android backup

- Status: Accepted
- Date: 2026-12-03
- Ticket: rail-v4e.6, RL-27

## Context

Epic rail-v4e lets the user import their own `.ttf` or `.otf` file as an
Imported font. Rail copies each file into its private `fonts` directory under a
generated Font id and stores that id on the Appearance settings row. Font files
can be large, and the user can import several.

ADR 0004 deliberately includes Rail's whole `AppDatabase` in Android cloud
backup and device transfer, private-profile rows included, and keeps the
default file rules, which would include the private `fonts` directory. Android
Auto Backup allows each app 25 MB in total. If a backup passes that quota, the
backup fails as a whole, so oversized Imported fonts could stop the database
from being backed up.

## Decision

`app/src/main/res/xml/backup_rules.xml` and
`app/src/main/res/xml/data_extraction_rules.xml` exclude the private `fonts`
directory (`domain="file"`, `path="fonts/"`) and the private Theme wallpaper
directory (`domain="file"`, `path="theme-wallpapers/"`) from backup and from
both cloud backup and device transfer. The Appearance settings row and the
saved Themes in `AppDatabase` are still backed up, including the stored Font id
and wallpaper file reference.

## Consequences

- Android backup and device transfer never carry Imported fonts, so they cannot
  exhaust the per-app quota or make a backup fail.
- After an Android backup restore, the stored Font id points at a missing file.
  Rail falls back to the system font, shows the message that the chosen font
  could not be loaded, and the user imports the font again and selects it.
- After an Android backup restore, a saved Theme's wallpaper file is missing (a
  Backup file from ADR 0009 carries each saved Theme's referenced wallpapers).
  The Theme preview says its wallpaper could not be loaded, applying it shows
  the missing or damaged wallpaper message without asking for a target,
  exporting leaves it out and reports it, and the Theme remains usable without
  its wallpaper.
- Imported font files are lost when the app is uninstalled or its data is
  cleared, unlike Bundled fonts, which ship in `core:ui`.
- Rail still backs up the database and Rail's other private files under ADR
  0004, such as Gallery Custom icons.

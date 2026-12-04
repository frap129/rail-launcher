# 9. File backup and restore

- Status: Accepted
- Date: 2026-12-04
- Ticket: rail-quf.2

## Context

Rail keeps its whole setup in `AppDatabase`, and ADR 0004 includes that database
and Rail's private files in Android cloud backup and device transfer. Android
chooses when those backups run and only offers them for a device restore or
transfer, so a user cannot keep a copy of their own, move a setup to a phone
that does not share their Google account, or roll back a setup they broke.
Epic rail-quf adds a user-initiated Backup file under Rail Settings > Advanced.

The archive is the interface between the export and every later restore path,
so its layout, manifest and compatibility rules need one record before the
import side exists.

## Decision

**Creating a Backup file.** Settings > Advanced has a Create backup row. Rail
writes the archive to Downloads through `MediaStore.Downloads`, with no storage
permission, named `rail-backup-yyyy-MM-dd-HHmmss.rlb` in the device's time zone.
The Downloads entry stays `IS_PENDING` while Rail writes it and is deleted if
writing fails, so a failed backup leaves no partial file. The write runs on
Rail's application scope, so closing Settings does not cancel it, and the
result names the file Downloads stored after resolving any name collision.

**Archive layout.** A Backup file is a zip holding:

- `manifest.json`, written first.
- `database/app-database`, a consistent copy of the `AppDatabase` taken with
  SQLite's `VACUUM INTO`.
- `icons/`, Rail's private Gallery Custom icon files.
- `fonts/`, Rail's private Imported font files, without the `.tmp` copies of
  imports still in progress.

The `icons/` and `fonts/` entries are always present, even when empty. The
Last-known App list database is never included, because it is derived,
rebuildable data excluded by ADR 0005. Saved themes join the archive when the
Themes epic (rail-krg) adds them, and the wallpaper becomes an opt-in entry in
rail-quf.9; neither changes this format version until it does.

**Manifest.** `manifest.json` records `format_version` (1 for this layout),
`rail_version_code`, `database_schema_version`, `created_at` as an ISO-8601
instant, and the counts of Favorites, Folders and widgets. Rail reads the
schema version and counts from the `VACUUM INTO` snapshot, so they always
describe the archived database rather than a live one that changed mid-export.
The format version changes only when an older Rail could not read the archive;
the schema version lets restore migrate the database copy with Room's own
migrations.

**Restore contract.** A later ticket implements restore against this format:

- The manifest, entry names, entry sizes and schema version are validated
  before anything is replaced. A newer format or schema version, a path that
  escapes the archive, a truncated zip or an unknown entry is refused.
- The database copy is staged in a temporary file and opened without
  destructive fallback, so Room migrates it to the current version or the
  restore fails.
- The live database is swapped atomically only after staging succeeds; the
  icons and fonts directories are replaced afterwards and a failure before the
  swap leaves the current setup untouched.

**Relationship to Android backup.** ADR 0004 still governs Android cloud backup
and device transfer and is unchanged. A Backup file is a separate, explicit
copy the user owns; it includes Imported fonts that ADR 0007 excludes from
Android backup, because here the user chooses the file and its size.

## Consequences

- A user can keep, move and roll back a copy of their setup without a Google
  account.
- A Backup file can be large when many Custom icons or Imported fonts are
  stored, but only the user's own Downloads storage holds it.
- Restore compatibility is gated by the manifest's format and schema versions
  rather than by the Rail version alone.
- Android Auto Backup remains the automatic path, and ADR 0005's Last-known App
  list exclusion applies to both paths.

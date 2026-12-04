# 9. File backup and restore

- Status: Accepted
- Date: 2026-12-04
- Ticket: rail-quf.2, rail-quf.3, rail-quf.5

## Context

Rail keeps its whole setup in `AppDatabase`, and ADR 0004 includes that database
and Rail's private files in Android cloud backup and device transfer. Android
chooses when those backups run and only offers them for a device restore or
transfer, so a user cannot keep a copy of their own, move a setup to a phone
that does not share their Google account, or roll back a setup they broke.
Epic rail-quf adds a user-initiated Backup file under Rail Settings > Advanced.

The archive is the interface between the export and every restore path, so its
layout, manifest, compatibility rules and swap need one record.

## Decision

**Creating a Backup file.** Settings > Advanced has a Create backup row. Rail
writes the archive to Downloads through `MediaStore.Downloads`, with no storage
permission, named `rail-backup-yyyy-MM-dd-HHmmss.rlb` in the device's time zone.
The Downloads entry stays `IS_PENDING` while Rail writes it and is deleted if
writing fails, so a failed backup leaves no partial file. The write runs on
Rail's application scope, so closing Settings does not cancel it, and the
result names the file Downloads stored after resolving any name collision.

**Sharing a Backup file.** Settings > Advanced also has a Share backup row. It
writes the same archive as Create backup and opens the system share sheet for
the Downloads entry, granting the chosen app read access to the entry's content
URI. Rail opens the sheet only while Settings is resumed; a request that
arrives when it is not is dropped and logged, so a share never opens later for
an earlier tap. A share sheet that does not open shows a share failure in the
same status row as a failed Create backup.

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

**Restore contract.** Settings > Advanced has a Restore backup row that opens
the system document picker. The picked file is validated and previewed, and
confirming the preview replaces the current setup:

- The file is validated again when Restore starts, because the picked document
  can change after its preview. The Manifest, entry names, entry sizes and
  schema version are all checked before anything is replaced. A newer format or
  schema version, a path that escapes the archive, a truncated zip or an unknown
  entry is refused.
- The database copy and the assets are staged in app-private temporary files.
  The staged database is opened with Room using `APP_DATABASE_MIGRATIONS` and
  no destructive fallback, so Room migrates it to the current version or the
  Restore fails. A schema with no explicit migration chain is refused before the
  swap.
- The staged database then drops every App Widget id and the pending App Widget
  ids, because ids from the backup host are invalid here; Widget places keep
  their provider, Profile and size for the rebind flow to use. It marks
  onboarding completed so a Restore never returns to onboarding.
- After the restart, startup reconciliation rebinds every restored App Widget
  that has no id. It allocates an id, reserves it in `pending_app_widgets`
  (ADR 0001) until it is stored on the row, and binds it when its provider is
  Available. A refused bind keeps the id and shows a Needs binding placeholder
  whose tap runs the system bind consent through the add flow's bind path, then
  configuration if the provider needs it. A bound Widget whose provider
  requires configuration is marked as needing configuration and offers the
  existing Reconfigure action. Widgets whose Profile or provider is missing are
  removed by the existing gone-provider cleanup, the same rule as a bound
  Widget; Profile serials are never remapped.
- Only then does the swap run. Rail writes a journal in its no-backup storage
  recording that the swap is prepared. The live icons and fonts directories are
  moved aside, into no-backup storage, and the staged ones moved in; then the
  live database is closed, its sidecars are removed, and the staged database is
  renamed over it. That single rename is the commit point.
- Startup recovery runs before the live database first opens. While the staged
  database still exists the commit never happened, so recovery restores the
  aside icons and fonts and deletes the staged setup. Once the staged database
  is gone the commit happened, so recovery keeps the new database and assets and
  deletes the asides. It then removes the journal.
- A failure before the commit restores the old icons and fonts from their aside
  directories and reports Failed without restarting, so the live setup stays
  untouched. A failure after the live database started closing, or a rollback
  that failed, reports SwapFailed; the Settings ViewModel restarts Rail through
  the existing Restart Rail path so startup recovery can finish. A successful
  Restore reports Restored, the screen announces it, and the ViewModel restarts
  Rail after the announcement.
- The Last-known App list is a separate database and is never read or replaced;
  Rail rebuilds it from this device's Apps as usual. Restored Favorites,
  Folders, Pop-ups and customizations resolve through the existing Restored-key
  and Stale-key cleanup rules described in ADR 0004.

**Relationship to Android backup.** ADR 0004 still governs Android cloud backup
and device transfer and is unchanged. A Backup file is a separate, explicit
copy the user owns; it includes Imported fonts that ADR 0007 excludes from
Android backup, because here the user chooses the file and its size. ADR 0007's
fonts exclusion continues to protect Auto Backup's per-app quota.

## Consequences

- A user can keep, move and roll back a copy of their setup without a Google
  account.
- A Backup file can be large when many Custom icons or Imported fonts are
  stored, but only the user's own Downloads storage holds it.
- Restore compatibility is gated by the manifest's format and schema versions
  rather than by the Rail version alone.
- After a Restore, Rail restarts with the backed-up setup, onboarding already
  completed and its restored App Widgets rebound at startup. A Widget whose
  provider cannot be bound stays a Needs binding placeholder until the user
  allows widgets.
- The swap is crash-safe: the journal and startup recovery leave the database,
  icons and fonts all from the old setup or all from the Backup file.
- Android Auto Backup remains the automatic path, and ADR 0005's Last-known App
  list exclusion applies to both paths. ADR 0007's Imported-font exclusion
  still applies only to Android backup.

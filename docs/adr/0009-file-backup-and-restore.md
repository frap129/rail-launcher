# 9. File backup and restore

- Status: Accepted
- Date: 2026-12-04
- Ticket: rail-quf.2, rail-quf.3, rail-quf.5, rail-quf.8, rail-quf.12, rail-quf.15, rail-quf.24, rail-quf.26, RL-26, RL-28, RL-31

## Context

Rail keeps its whole setup in `AppDatabase`, and ADR 0004 includes that database
and Rail's private files in Android cloud backup and device transfer. Android
chooses when those backups run and only offers them for a device restore or
transfer, so a user cannot keep a copy of their own, move a setup to a phone
that does not share their Google account, or roll back a setup they broke.
Epic rail-quf adds a user-initiated Backup file under Rail Settings > Advanced.

The Backup file is the interface between the export and every restore path, so its
layout, manifest, compatibility rules and swap need one record.

## Decision

**Creating a Backup file.** Settings > Advanced has a Create backup row. Rail
writes the Backup file to Downloads through `MediaStore.Downloads`, with no storage
permission, using the `application/octet-stream` MIME type because MediaStore
appends `.zip` to a display name whose extension does not match `application/zip`,
and named `rail-backup-yyyy-MM-dd-HHmmss.rlb` in the device's time zone when the
file is written.
The Downloads entry stays `IS_PENDING` while Rail writes it and is deleted if
writing fails, so a failed backup leaves no partial file. The write runs on
Rail's application scope, so closing Settings does not cancel it, and the
result names the file Downloads stored after resolving any name collision.

**Sharing a Backup file.** Settings > Advanced also has a Share backup row. It
writes the same Backup file as Create backup and opens the system share sheet for
the Downloads entry with the `application/zip` MIME type, because apps such as
Bluetooth accept zips but not the generic type, granting the chosen app read
access to the entry's content URI. Rail opens the sheet only while Settings is
resumed; a request that arrives when it is not is dropped and logged, so a share
never opens later for an earlier tap. A share sheet that does not open shows a
share failure in the same status row as a failed Create backup.

**Backup file layout.** A Backup file is a zip holding:

- `manifest.json`, written first.
- `database/app-database`, a consistent copy of the `AppDatabase` taken with
  SQLite's `VACUUM INTO`.
- `icons/`, Rail's private Gallery Custom icon files.
- `fonts/`, Rail's private Imported font files, without the `.tmp` copies of
  imports still in progress.
- `icons/theme-wallpapers/`, the saved Themes' referenced wallpapers, without
  temporary files. The archive nests them under `icons/` so a format 1 Rail,
  which accepts only `icons/` and `fonts/` asset entries, still reaches the
  format version check and refuses a version 2 Backup file as made by a newer
  Rail instead of as not a Backup file. Rail itself keeps the files in its
  separate private `theme-wallpapers` directory.

The `icons/`, `fonts/` and `icons/theme-wallpapers/` directory entries are
always present, even when empty. The Last-known App list database is never
included, because it is derived, rebuildable data excluded by ADR 0005. Saved
Themes and their wallpapers joined the Backup file in format version 2 (RL-28,
part of the Themes epic RL-8); the device's current wallpaper remains an
opt-in entry in RL-11 and is never part of this format.

Only the wallpapers the database copy's Theme rows reference are carried. An
unreferenced file in the live wallpaper directory, a temporary file, and a
referenced file that is missing, damaged or has an unsafe name are not written;
when a referenced file is left out, the snapshot's Theme row clears its
wallpaper reference and the skip is logged with a generic warning, so the
database copy and the copied files agree. Any other failure copying a
referenced wallpaper, such as full storage, fails the Backup file and leaves
no Downloads entry; a source that disappears during the copy because its Theme
was edited or deleted counts as missing. The write takes the `VACUUM INTO`
snapshot first, stages and checks the snapshot's referenced wallpapers in a
private temporary directory before streaming them into the zip, and never
holds a wallpaper in memory. A Theme edited or deleted while the Backup file is
being written therefore leaves the database copy and the copied files
agreeing: the snapshot keeps the Theme's earlier state with its staged file,
or clears a reference whose file was deleted before it could be staged.

**Manifest.** `manifest.json` records `format_version` (2 for this layout),
`rail_version_code`, `database_schema_version`, `created_at` as an ISO-8601
instant, and the counts of Favorites, Folders, widgets and saved Themes. Rail
reads the schema version and counts from the `VACUUM INTO` snapshot, so they
always describe the database copy rather than a live one that changed
mid-export. Format version 1 is still accepted: it has no `themes_count`, which
reads as zero, and no wallpaper directory, which is not a rejection. A format
version 2 Manifest missing `themes_count`, like any other missing or negative
count, is a malformed Manifest, and a version 2 file missing the wallpaper
directory is truncated, matching the other required asset directories. Required
directories are matched by the directory each entry belongs to, using the most
specific entry prefix, so a wallpaper entry under `icons/` never stands in for
the `icons/` directory. A newer format or database schema version is refused as
made by a newer Rail. The
format version changes only when an older Rail could not read the Backup file;
the schema version lets restore migrate the database copy with Room's own
migrations.

**Restore contract.** Settings > Advanced has a Restore backup row that opens
the system document picker. The picked file is validated and previewed, and
confirming the preview replaces the current setup:

- The file is validated again when Restore starts, because the picked document
  can change after its preview. Rail copies it to a private file first and
  checks the zip's end-of-central-directory record against that file before
  the central directory is parsed, so a file cut off at an entry boundary, or
  one whose recorded entry count and central-directory size disagree with the
  file, is refused as truncated and an oversized central directory is refused
  before it is read. Entry names, entry count and declared sizes come from the
  central directory; the local header only locates an entry's data, so its
  sizes are never trusted. The Manifest and schema version are checked before
  any entry is extracted or anything is replaced. A newer format or schema
  version, a path that escapes the Backup file or holds a control character, a
  duplicate or unknown entry, an entry that expands past Rail's
  compression-ratio bound (200 staged bytes per compressed byte, or 64 for the
  database copy), a truncated zip or one whose data differs from its declared
  size is refused. The database copy is also read through its SQLite header:
  staging never holds more than the smaller of its declared size and the
  header's page size x page count, so a lying central directory cannot stage
  more than the header describes. A Backup file under
  1 MB therefore stages at most 64 MB of database copy before it is refused,
  and a `VACUUM INTO` snapshot of the current schema (about 53:1 compressed
  when empty) stays inside that bound. Each new table adds a mostly empty page
  and raises that ratio; the empty-setup export test fails when a schema change
  crosses the bound, which must then be raised. The newer-format and per-format
  entry checks run before wallpaper name, size and content checks, so a newer
  format still reports made by a newer Rail even with a larger wallpaper, and
  any wallpaper entry in a format 1 file reports not a Backup file. In format
  version 2, each wallpaper entry present, including a `.tmp` entry the writer
  never emits and extraction leaves out, must be a direct, safe single-segment
  file name under the wallpaper directory, no larger than Rail's stored
  wallpaper limit (8 MB); the Zip limits validate its size and compression
  ratio like the other assets, and a missing wallpaper entry is never accepted
  as one whose file is present. Each wallpaper entry is also streamed once
  through a private temporary file and checked with Rail's complete-JPEG check
  (`isUsableWallpaperFile`) before either preview or Restore accepts it, so a
  non-JPEG, truncated or oversized image is refused without loading it into
  memory. Preview therefore validates wallpaper content too without extracting
  the Backup file. Overlapping preview and Restore reads serialize only this
  wallpaper validation step, without holding the lock while a picked file
  spools, so one read cannot delete another read's validation file.
- The database copy and the assets are staged in app-private temporary files.
  The staged database is opened with Room using `APP_DATABASE_MIGRATIONS` and
  no destructive fallback, so Room migrates it to the current version or the
  Restore fails. A schema with no explicit migration chain is refused before the
  swap.
- The staged database then drops every App Widget id and the pending App Widget
  ids, because ids from the backup host are invalid here; Widget places keep
  their provider, Profile and size for the rebind flow to use. It marks
  onboarding completed so a Restore never returns to onboarding. It also checks
  every restored Theme row's wallpaper reference against the staged wallpaper
  directory: a name carrying a path, a temporary name, or a name whose file is
  not in the Backup file clears that Theme's wallpaper reference. Restore
  clears all such references through one DAO call in one transaction, chunked
  below SQLite's bound-variable limit. Restore does
  not reject the Backup file for such a reference, as a missing Custom icon or
  Imported font does not reject it, but no restored Theme is left pointing at a
  missing file, and checking a reference never reads or deletes a path outside
  the staged wallpaper directory. A format version 1 file has no wallpaper
  files, so any Theme rows from a development build that carry references lose
  them here.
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
- Every Shortcut key stored by a Standalone shortcut or a Shortcut item is
  recorded with a Shortcut placeholder mark in one `shortcut_placeholder_marks`
  table. After the swap a marked Shortcut whose Profile Rail still sees shows
  normally when the platform resolves it and loses the mark. One it cannot
  resolve shows as a Shortcut placeholder in its Favorite, Folder and Pop-up
  places, under its Package representative's name or its package name when the
  package has no representative. A Standalone shortcut placeholder is removed
  with Remove shortcut in the App List or its Favorite; a placeholder in a
  Folder or Pop-up is removed with Remove from Pop-up. Removing it clears its
  mark, so a Shortcut added again later is an ordinary Stale key if it still
  cannot resolve. Pinning or adding the Shortcut again replaces it. A marked key
  whose Profile is gone is removed by the existing stale-key cleanup, as any
  marked key is. Clearing the mark as soon as the Shortcut resolves keeps a
  later uninstall an ordinary stale key.
- Only then does the swap run. Rail writes a journal in its no-backup storage
  recording that the swap is prepared. The live database is closed first, before
  anything is moved: a running database user then cannot read the old database
  against the new icons, fonts and wallpapers, and an icon, font or wallpaper
  import cannot write into a directory that was just moved aside. Room 2.8.5's
  close rejects new DAO work and a DAO call after it fails instead of reopening
  the database file (recorded by a unit test), so a database user that runs
  late cannot reopen the old database or leave a WAL file behind. Rail holds
  the Theme wallpaper store's restore lock across the directory swap, so an
  operation already writing or pruning a wallpaper finishes before anything
  moves and later ones wait. Rail then removes the live database's sidecars,
  moves the live database aside into no-backup storage, and renames the staged
  database into its place. Only after that are the live icons, fonts and
  wallpapers directories moved aside and the staged ones moved in, in that
  order. A live asset directory that does not exist is recorded with a marker
  file beside its aside path instead, so a rollback leaves it absent rather
  than keeping the Backup file's directory. Deleting the aside database is the
  commit point; the asides and markers are then removed and the journal last.
  Once the commit point is reached, the swap releases the wallpaper store's
  restore lock as committed, marking that store discarded so it never writes or
  deletes a restored file again, and removes every Theme editor wallpaper draft
  from the draft cache; nothing left in memory or in that cache can touch a
  restored wallpaper before Rail restarts. A format version 1 Backup file
  stages an empty wallpaper directory, so restoring one over a setup with
  wallpapers replaces the old wallpaper directory with that empty one.
- Startup recovery runs before the live database first opens. While the aside
  database still exists the commit never happened, so recovery restores the
  aside icons, fonts and wallpapers, removing a directory its marker records as
  absent, puts the aside database back and deletes the staged setup. Every
  rollback, at startup or after a failed swap, first records a rolling-back phase
  in the journal and then puts the aside database back. Once the aside database
  is gone, a journal in that phase means the rollback finished, so recovery only
  deletes the staged setup and keeps the live assets and the Theme editor
  drafts. A failure to record the phase is logged and does not stop the rollback.
  Without that phase, a staged database that still exists means nothing was
  swapped, so recovery deletes the staged setup. Once both are gone the commit
  happened, so recovery keeps the new database and assets, deletes the asides
  and removes the Theme editor drafts (recovery runs before any store exists,
  so only the drafts remain to clear). It then removes the journal. A journal
  written by a format 1 Rail names no directories and has no wallpaper aside:
  rolling it back leaves the live wallpaper directory it never moved, and
  finishing it keeps the live wallpaper directory it left rather than deleting
  it.
- A failure before the swap starts (while the database copy is staged and
  migrated) reports Failed without restarting, so the live setup stays
  untouched. A failure once the live database is closed reports SwapFailed. A
  failed swap puts the icons, fonts and wallpapers back from their aside
  directories, removing the ones the old setup never had, and then the database
  from its aside copy, in that order, so an interrupted rollback still has the
  aside database recovery can retry. A failed swap releases the wallpaper
  store's restore lock as not committed, so the store keeps working and Theme
  editor drafts remain with the restored old setup. A successful Restore
  reports Restored, and the screen announces it.
  Settings only displays the Restore state; an application-scoped
  `IRestoreRestarter` in `core:lifecycle` restarts Rail through the existing
  Restart Rail path at most once per Restore, after a bounded wait for Restored
  and at once for SwapFailed, so leaving Settings while a Restore runs does not
  strand the closed database. Android reports nothing when an announcement
  finishes, so the wait for Restored is a bound rather than a delivery callback:
  Rail skips it when no accessibility service is enabled, and otherwise asks
  `AccessibilityManager.getRecommendedTimeoutMillis` for the timeout the
  listening service recommends. The 2 s base covers speaking the four-word
  result at a typical rate, and the recommended timeout is capped at 5 s
  because it reflects the user's Time to take action preference, which can be
  minutes, and a restart must not wait that long. The wait still applies when
  Settings is closed and the result is never announced, because the restarter
  cannot know which screen is showing.
- Once a Restore has closed the live database, Rail refuses to create a Backup
  file or to start another Restore until it restarts, because an
  `SQLiteOpenHelper` access could reopen the closed database outside Room's
  close barrier. One check on the repository's closed-database flag decides
  this for every operation that touches the database: Create backup and Share
  backup report Failed, and a second Restore request is dropped. The Backup
  preview stays available, because it never opens the live database: it checks
  the Manifest's schema version against the version this Rail build declares,
  not against the live database, so it cannot reopen the one a Restore closed.
- The Last-known App list is a separate database and is never read or replaced;
  Rail rebuilds it from this device's Apps as usual. Restored Favorites,
  Folders, Pop-ups and customizations resolve through the existing Restored-key
  and Stale-key cleanup rules described in ADR 0004.

**Opening a Backup file.** A Backup file opened from a file manager or another
app opens the same Backup preview. The system hands the file to Rail's normal
Home activity, `MainActivity`, which accepts `ACTION_VIEW` content URIs and
`ACTION_SEND` content URIs in `EXTRA_STREAM`: when Rail is already running,
`singleTask` delivers the file through `onNewIntent` instead of starting
another task, so no trampoline activity is needed. Android registers no MIME
type for `.rlb`, so the filters match `application/octet-stream` (the type Create
backup writes), `application/zip` (the type Share backup sends and other zips)
and, for a provider that reports no type on a view, a content path ending in
`.rlb` (matched by `pathSuffix`); `file://` URIs are not accepted. Rail telling
a Backup file from a Theme file another App opens or shares is recorded in ADR
0010; a shared `.rlb` opens this Backup preview too. A content URI can
therefore arrive for a file that is not a Backup file, and validation refuses
it with the same messages as a file picked from Advanced.

Rail reads the URI with the read grant the sending app attaches to the
activity's intent and does not persist it. The opened file is handed to the
same Backup preview flow as Restore backup, so Settings shows the same dialog.
An activity intent is handled once, so a configuration change or recreation
does not show the same preview again.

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
- Opening a Backup file from another app, on a fresh install as well as with
  Rail running, shows the same Backup preview and replacement warning as
  Restore backup; a foreign content file is refused with the same messages.
- Because `.rlb` has no registered MIME type, the intent filter also matches
  `application/zip` and `application/octet-stream`, so Rail is offered for every
  zip or generic binary content VIEW. Choosing Rail for a foreign file shows the
  same not-a-Rail-backup rejection and changes nothing.
- A restored Shortcut in a Profile Rail still sees stays a Shortcut
  placeholder in every place its key is used until it resolves, or the user
  removes it with Remove shortcut or Remove from Pop-up, which clears its mark.
  One whose Profile is gone is removed by stale-key cleanup.
- The swap is crash-safe: the journal and startup recovery leave the database,
  icons, fonts and wallpapers all from the old setup or all from the Backup
  file.
- Saved Themes survive a Backup file and Restore with their wallpapers and
  Imported fonts; a Restore replaces the Themes and wallpapers that were there.
  Format version 1 Backup files still restore, with a saved-Themes count of zero
  and any dangling Theme wallpaper references cleared, and an older Rail refuses
  a format version 2 file with the newer-Rail message because its entry names
  stay inside the prefixes that Rail already knows.
- Android Auto Backup remains the automatic path, and ADR 0005's Last-known App
  list exclusion applies to both paths. ADR 0007's Imported-font exclusion
  still applies only to Android backup.

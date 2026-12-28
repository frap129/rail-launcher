# 10. Theme files (.rlt)

- Status: Accepted
- Date: 2026-12-21
- Ticket: RL-24, RL-25, RL-26, RL-27, RL-31, RL-32

## Context

A saved Theme is reusable only inside the Rail install that stores it. A user who
wants to share a look with another person or keep a copy before changing phones
needs a portable file, and the recipient needs to know what the file carries and
what Rail intentionally leaves out. The Themes epic (RL-8) defines `.rlt` files
as a zip with a versioned manifest and an `assets/` folder, limited to 20 MB.

Creating and sharing a `.rlt` file has the same Downloads and share-sheet
behaviour as creating and sharing a Backup file (ADR 0009), so that behaviour is
shared rather than copied. The file is the interface between the export here and
future import and wallpaper support, so its layout, limits and compatibility
rules need one record.

## Decision

**Creating and sharing a Theme file.** A saved Theme's actions sheet has Save to
file and Share rows; Ready-made themes keep Edit only. Both export the saved
Theme's stored snapshot, never the live look. Rail writes the Theme file to
Downloads through `MediaStore.Downloads`, with no storage permission, named
`rail-theme-yyyy-MM-dd-HHmmss.rlt` in the device's time zone when the file is
written. The fixed name
carries no Theme name, so unsafe characters in a name can never reach the path
and the name does not leak into Downloads. The entry stays `IS_PENDING` while
Rail writes it, is deleted if writing fails, and is marked complete only after
the whole file is written, so a failed export leaves no partial file. The write
runs on Rail's application scope, so leaving Themes does not cancel it, and one
export runs at a time so a double tap never starts two. Share writes the same
file and opens the system share sheet only while Themes is resumed; a request
arriving when it is not is dropped. A share sheet that does not open reports a
share failure. The status row names the saved file, reports a failed save or
share, and names any fonts that were left out. It sits above the scrolling
Themes list, so it stays visible and announced wherever the list is scrolled
without covering list content or colliding with the Undo Snackbar.

**Theme file layout.** A `.rlt` file is a zip holding, in order:

- `manifest.json`, written first.
- `assets/`, always present even when empty.
- `assets/fonts/`, always present even when empty.
- `assets/fonts/<fontId>`, one entry for each included Imported font.
- `assets/wallpaper.jpg`, when the saved Theme has a Theme wallpaper that fits.

No other entries are written. Every entry has the same fixed local timestamp
(`1980-02-01T00:00:00`, converted through the device's default time zone) and
no comment. The date is safely after the zip DOS floor, so `java.util.zip`
stores the same DOS date and time bytes in every time zone without an
extended-timestamp extra field, and zip metadata carries no export time or
other personal metadata. Sharing sends the file with the `application/zip`
MIME type, because apps such as Bluetooth accept zips but not the generic type.
The Downloads entry uses `application/octet-stream` because Android registers
no MIME type for `.rlt` and MediaStore appends `.zip` when its extension does
not match `application/zip`, as ADR 0009 does for `.rlb`; the entry keeps the
`.rlt` extension in its display name, which is what the share sheet's receiver
reads.

**Manifest.** `manifest.json` records:

- `format_version`, `1` for this layout.
- `created_at`, an ISO-8601 instant for the export.
- `name`, the saved Theme's name.
- `theme`, the Theme snapshot JSON object written by `ThemeSnapshot.toJson()`.
- `fonts`, the included font references, each `{ "id", "entry" }` where `entry`
  is the font's `assets/fonts/<fontId>` path.
- `omitted_fonts`, the left-out fonts, each `{ "id", "name" }` where `name` is
  the font's display name, so a recipient can be told what the file lacks.
- `wallpaper`, optional, `{ "entry": "assets/wallpaper.jpg" }` when the
  wallpaper is included.
- `omitted_wallpaper`, optional `true` when the saved Theme has a Theme
  wallpaper that was left out because its file was missing or unreadable or
  because it did not fit after the fonts. It is absent when no wallpaper was
  included or omitted.

An abbreviated sample Manifest (the `theme` object is the full
`ThemeSnapshot.toJson()` object) is:

```json
{
  "format_version": 1,
  "created_at": "2026-12-21T10:15:30Z",
  "name": "Work",
  "theme": { "version": 1, "theme_mode": "DEFAULT", "font_id": "font-id.ttf" },
  "fonts": [
    { "id": "font-id.ttf", "entry": "assets/fonts/font-id.ttf" }
  ],
  "omitted_fonts": []
}
```

The snapshot inside `theme` keeps its own `version` and lenient read from
`parseThemeSnapshot`; `format_version` versions the file layout and Manifest.
`format_version` changes only when an older Rail could not read the file.
Importers ignore unknown fields and give missing fields their defaults, so a
newer file's optional additions do not need a version bump: import validation
(RL-25) and the optional wallpaper asset and manifest reference (RL-27) use
this same version 1 layout, and an older Rail ignores the wallpaper fields and
entries.

**Fonts and the 20 MB limit.** The file includes exactly the Imported fonts the
snapshot uses. The primary font is used when it is an Imported font. The
decorative font is used only while Two-font mode is on, because applying the
snapshot does not draw it while Two-font mode is off; a decorative font stored
with the mode off is therefore not included and not listed as omitted. Bundled
and system fonts are never included. A font used in both slots is stored once.
Fonts are considered in a deterministic priority order, primary then decorative,
and each is included if the finished file still fits. A font whose file is
missing or unreadable is left out without failing the export, is named in
`omitted_fonts`, and is reported to the user in the same status row as fonts
left out for size, so nothing is dropped silently.

**Theme wallpaper.** A saved Theme's wallpaper is its own private file, named
by a generated id in Rail's private `theme-wallpapers` directory, never a
name from the picker or the file. Duplicated Themes share that one file, and
Rail removes a stored wallpaper only when no Theme row uses it, including
after a replace, a removal or deleting a Theme. Android backup and device
transfer exclude that directory (ADR 0007), so a Theme restored from Android
backup may name a missing wallpaper file and reports it as unavailable; a
Backup file (ADR 0009) carries each saved Theme's referenced wallpapers. A
draft the Theme
editor picks lives in its private cache directory until replace, remove,
confirmed discard or a successful save removes it; a cancelled pick deletes
its own draft file, and the editor does not delete a draft when its ViewModel
is cleared because the SavedStateHandle draft must still restore it. When the
editor is cleared with unsaved changes the user neither saved nor discarded,
as on a Home press, an application-scoped in-memory store keeps that one draft
for Themes to resume; replacing or discarding the kept draft, or deleting the
Theme it edits, deletes its draft file. An editor still open on a deleted Theme
leaves no kept draft when it is cleared. A save that is running when the editor
is cleared finishes, and the draft is kept only when that save fails. A later
pick removes interrupted temporary files and draft files older than 24 hours
that an earlier process left, never the source file of a pick still being read
nor a draft this process picked or an editor in it restored. One editor's pick
therefore never deletes the draft of another open editor or the kept draft,
while abandoned drafts do not stay forever; a draft from an earlier process
that no editor restores within 24 hours can be removed, and its editor then
reports the wallpaper as unavailable. The saved draft survives
configuration changes and process death. A newer pick cancels an earlier
pick and the newest wins; removing the wallpaper, discarding the draft or
saving cancels a running pick, and a pick while a save runs is ignored so
nothing deletes the draft a save uses.

A picked image may be any image the platform can decode, including JPEG, PNG,
WebP, GIF, BMP and HEIC. An imported entry and every stored wallpaper must be
JPEG. A source is at most 32 MB (an imported entry is also bound by the 20 MB
zip limit), 16,384 pixels on either side and 64 million pixels, and must
decode completely: a truncated or otherwise damaged image with a valid header
is refused when picked, imported, stored, exported or applied. The decode is
downsampled to at most 16 million pixels, then EXIF orientation and scaling
to a 2560-pixel longest side run in one step, and Rail re-encodes a fresh
JPEG of at most 8 MB with no EXIF, GPS or other source metadata. The user is
told when an image is refused, and a failure to store it, such as full storage,
is reported as a save failure rather than as a fault in the image. The provider
is read into a private source file on the application scope without holding the
wallpaper store's lock, so a stalled provider blocks no other pick, save, apply
or Restore. Cancelling a pick releases it at once, and a read that finishes
later deletes its own file. Rail rechecks after the copy, so a pick is refused
when a Restore committed meanwhile. A missing or damaged stored wallpaper never
crashes the preview, applying or export: the preview reports it could not be
loaded rather than drawing a partial image, applying asks for no Home-only or
Both target and applies the settings with a message that the wallpaper is
missing or damaged, and a system refusal to set a valid wallpaper is reported
separately. Rail cannot read the device's current wallpaper, so a Theme
snapshot never records a wallpaper and Current matching compares only the
settings; Undo restores the settings only and the Snackbar tells the user the
wallpaper stays.

Applying a Theme wallpaper passes the system a visible crop hint: the largest
rectangle of the stored image with the screen's aspect ratio, centred in the
image, never empty and sized from the default display's natural-orientation
mode, so a phone briefly held in landscape still gets a portrait crop. The
same hint is passed for Home and the lock screen when applied to Both. Rail
sets no offset, so the system keeps only that crop and a rotated Home shows
part of it. In a full-screen window in the display's natural orientation, the
Theme preview draws the wallpaper centre-cropped to the full window size,
top-aligned and clipped by its shorter box, so it is centred on the same part
as Home; a box larger than the window is still filled, and the Dim scrim
covers only the visible box. One hint suits only one orientation, so in
another orientation or in split screen the preview, which follows the current
window's shape, and Home can show different parts. Android itself enlarges
every wallpaper around its centre (1.1 times on Android 16), which no public
API reports, so Home trims slightly more of each edge than the preview.

Export includes the saved Theme's wallpaper when its stored file is a complete
JPEG and the finished file fits; otherwise it is left out and reported in
`omitted_wallpaper` and the status row. Fonts are selected first, primary then
decorative, and the wallpaper after them: a missing Imported font changes every
label, whereas a Theme without its wallpaper still applies its settings over
the recipient's wallpaper, and existing files without a wallpaper keep their
font selection. The wallpaper entry is stored uncompressed, and the exact size
calculation counts the Manifest with its wallpaper fields, the directories, the
chosen font entries and the wallpaper entry. A wallpaper whose file changes
between preparation and writing fails the write like a font.

Import validates the wallpaper entry the Manifest names before storing
anything: an absent entry, a file over the read limits, a non-JPEG format or
one that does not decode completely rejects the whole file as
`UNLOADABLE_WALLPAPER`. A valid entry is re-encoded into the import staging
directory, shown in the Theme import preview and copied to a newly generated
stored wallpaper file when the Theme is added; the copy is removed if the
Theme transaction fails, and cancellation after commit keeps both the Theme
and its stored wallpaper. A Manifest with `omitted_wallpaper: true` imports a
Theme without a wallpaper and the preview says the file left it out. A missing
or damaged stored file leaves the Theme usable without its wallpaper.

The 20 MB limit applies to the finished zip file. Font entries are stored
uncompressed, so an incompressible font can never expand past its own size.
Preparation chooses the fonts from their file sizes and the exact stored-entry
overhead of the Manifest, directories and font entries without holding any file
in memory; a font whose file alone exceeds the limit is not read. Preparation
reads each readable used font once to record its size and checksum. If even
the file without fonts exceeds the limit, preparation returns no plan and the
export fails before any Downloads entry is created. Writing then streams the
Manifest, directories and each chosen font once into the Downloads output
through a stream that refuses any byte past the limit; a chosen font whose
size or checksum no longer matches the plan makes the write fail and the
pending Downloads entry is deleted. A failure to finish or close the output
also fails the export and deletes the pending entry. No written `.rlt` file
can exceed 20 MB. Fonts that would push the file past the limit are left out in
the deterministic order above, named in `omitted_fonts`, and shown to the user
by display name.

**No personal data.** The file is built only from the saved Theme's snapshot,
its name and the used Imported fonts. It never reads or includes the live look,
Favorites, Custom icons, Tap actions, Folders, widgets or any database copy.
Logs name neither the Theme name nor any path or URI.

**Shared export and sharing code.** The pending Downloads entry, deletion on
failure, timestamped name, application-scoped single-operation write and share
request delivery are shared with Backup files through one Downloads writer and
one export runner. Zip entry writing, the resumed share-sheet composable, the
share intent and the announced Settings status row are shared too. Backup files
are unchanged by Theme files, while ADR 0009's Backup file carries saved Themes
and their wallpapers in format version 2.

**Importing a Theme file.** Themes ends its list with an Import theme row that
opens the system document picker for `application/zip` and
`application/octet-stream`, the same MIME types as Restore backup because
Android registers no `.rlt` MIME type. Rail reads the picked URI once with the
picker's grant and never persists it or changes the picked file. The file is
spooled and fully validated before anything is stored, and a valid file shows
the Theme preview dialog before anything changes. The preview's notices name a
missing Icon pack and every font the theme refers to that the file does not
contain. Its actions are Add to My themes and Add and apply; both disable
while an import runs, the ViewModel and repository both ignore a second Add
request, so two quick taps store one Theme, and the latest file arriving
while an import runs is held in the ViewModel and previewed once the import
finishes, so it is not lost. A file arriving while a preview is open
replaces the preview. Add to My themes leaves the live
look unchanged and reports the added Theme in the status row. Add and apply
also applies the Theme and announces the existing Undo Snackbar with the look
it replaced; the import counts as running until its wallpaper is set. The Undo
Snackbar waits while an import preview covers Themes, including while its
Theme is added, and shows once the preview is gone, also when another screen
covered Themes meanwhile. Reading a file covers nothing, so Undo stays shown.
Leaving Themes does not cancel an Add that has started, so a Theme's wallpaper always
follows its applied settings. Rejections appear in the announced status row above the scrolling
Themes list, so every rejection message stays visible and announced wherever
the list is scrolled. Logs name no Theme name, URI, file path or font file
name, and no exception whose message could carry one is logged.

**Opening or sharing a Theme file from another App.** Rail accepts a Theme
file another App opens or shares through its normal Home activity,
`MainActivity`. `ACTION_VIEW` carries the content URI in the intent's data and
`ACTION_SEND` carries its single content URI in `EXTRA_STREAM`; `ACTION_SEND_MULTIPLE`
is not declared, so Android does not offer Rail for a multi-file share and the
handler ignores it if delivered anyway, because one import preview cannot
represent several files. Rail declares only the `application/zip` and
`application/octet-stream` MIME types (the types a provider reports for a
`.rlt` file). For `ACTION_VIEW` only, it also declares a `content` `pathSuffix`
of `.rlt` for a provider that reports no type; no suffix filter is added to
`ACTION_SEND`, because a share carries its file in `EXTRA_STREAM` rather than
the intent data, so a suffix filter could not match. It claims no other MIME
type, although sharing those two zip types still offers Rail in other Apps'
share sheets, as ADR 0009's Backup filter already does for viewing. Rail
accepts only `content://` URIs: a `file://` or other URI, a missing or
malformed `EXTRA_STREAM` (not a single URI) and `ACTION_SEND_MULTIPLE` are
ignored. `LauncherIntentHandler` saves the handled
intent's action and file URI in its saved-state token, so a delivered preview
is not opened again on recreation while a new intent for the same file opens
it again. A file request whose preview has not been delivered yet is saved
separately and requested again on recreation until it is delivered.

Rail tells a `.rlt` Theme file from a `.rlb` Backup file when the intent
arrives, without blocking the main thread. The path extension settles it when
it is `.rlt` or `.rlb`. For an opaque content URI, a bounded provider query for
`OpenableColumns.DISPLAY_NAME` checks those same extensions off the main
thread, and when its name is absent, unrelated or the provider fails, Rail
reads the first zip entry off the main thread, checks that it is
`manifest.json`, and looks for the Theme Manifest's `theme` object or the
Backup Manifest's `database_schema_version`. The provider read and query share
a bounded timeout; timing out or cancelling the read cancels the query's
`CancellationSignal`, interrupts the blocked read and starts no further provider
call. The read ignores a provider that throws or returns nothing and logs
neither the URI nor the file name. A file the rule cannot identify opens the
Backup preview when viewed, keeping every `.rlb` and foreign viewed content URI
on the path it took before, and opens the Theme import preview when shared, so
a shared file that is neither is refused by `IThemeImportRepository` with the
existing Theme rejection in the Themes status row. A `.rlb` opened or shared
this way opens the Backup preview, whose own validation refuses it if it is
not a valid Backup file. The kind rule only reads the path, name and Manifest
for routing; all zip, Manifest, size, path and font validation stays in
`IThemeImportRepository`, and nothing is stored or applied without the
preview's Add actions.

The opened or shared file is read with the temporary read grant the sending
App attached to the activity's intent and never persists the URI or grant; the
preview starts while the activity holds that grant, whether Rail was already
running or started cold. The file request opens the Themes destination from
any state: cold start, Home, Settings, onboarding, an open Themes screen or
the Theme editor. An already open Themes screen receives the request on its own
entry, so its preview replaces the old one. A request arriving over the Theme
editor pushes Themes above the editor, keeping the editor entry and its
unsaved draft intact rather than discarding it, so Back from Themes returns to
the draft; Back from a preview closes it and Back from Themes returns to the
screen beneath. A Backup file arriving while a Theme editor is on the back
stack likewise pushes Settings above it, so Back returns to the draft; without
a Theme editor the Backup preview returns to an open Settings as before.
Logs name no URI or file name.

**Zip validation and limits.** Zip-level validation is shared with Backup files
in `core.data.files`: the picked stream is spooled to a private cache file
whose first bytes must be a zip signature, its compressed size is capped at
20 MB, its end-of-central-directory record is checked before `ZipFile` parses
the central directory (entries on disk and total entries agree, non-ZIP64,
single disk, central directory size fits and its end reaches the file end),
and a truncated or corrupt archive is refused. The archive holds at most 64
entries with unique, safe names (no absolute path, backslash, Windows drive
prefix, empty segment, `..` or control character). The central directory's
declared sizes are never trusted: declared sizes are checked before any entry
is read (at most 20 MB per entry, 1 MB for `manifest.json`, 64 MB declared in
total, and no entry expanding past 200 uncompressed bytes per compressed
byte), and extraction stops at each declared size, refusing an entry that
writes past its declaration with `ENTRY_TOO_LARGE` and one that ends before it
with `TRUNCATED`. Backup file validation stays in its own reader, which also
carries saved Themes and their wallpapers (ADR 0009); rules that differ stay in
each reader.

A Theme file holds `manifest.json` and entries under `assets/`; entries
elsewhere are refused as not a Theme file. Any entry under `assets/` is
accepted (and its name and declared/actual size validated) but unknown ones
are ignored, so a newer file may add an optional wallpaper or other asset
under `assets/` without a `format_version` bump; the directory entries
`assets/` and `assets/fonts/` are accepted but not required. The Manifest's
`format_version` is required and must be an integer: a newer version is
refused as made by a newer Rail, a non-positive or otherwise non-current
version as unsupported, and a missing or non-integer value as a malformed
Manifest. Unknown Manifest fields are ignored and missing `fonts` or
`omitted_fonts` default to empty. The nested `theme` snapshot is parsed from
its `JSONObject` by `parseThemeSnapshot`'s shared body without reserializing
it, so unknown snapshot fields are ignored, missing fields take their defaults
and a newer, missing or invalid snapshot `version` is read leniently; an
unreadable JSON object, missing `theme` or deep nesting whose parse fails is a
malformed Manifest. `created_at` is not needed to import and is ignored. The
Manifest's `name` is sanitized by replacing control characters with spaces,
trimming and capping to the 40-UTF-16-code-unit Theme name limit without
splitting a surrogate pair, and a blank result is a malformed Manifest; an
imported Theme may share a name with a saved Theme,
following `IThemeRepository`'s existing rule that only Duplicate ensures a
unique name. Each `fonts` reference requires a safe single-segment Font id of
at most 255 characters whose `entry` equals `assets/fonts/<id>`, with unique
ids disjoint from the unique `omitted_fonts` ids; a wrong shape, missing id or
mismatched entry is a malformed Manifest. Omitted font names are sanitized and
capped with the Imported font name rules, falling back to the name derived
from the id when absent or blank. `fonts` and `omitted_fonts` may each list at
most 64 fonts, the zip's entry limit. The snapshot's Font ids, including a
dormant decorative font, must also be safe single-segment ids of at most 255
characters, and its Icon pack a syntactically valid package name of at most 255
characters; anything else is a malformed Manifest. These are the snapshot's only
free text, so an accepted snapshot stays a few kilobytes and its row always
fits Android's 2 MB cursor window. Stored snapshots keep the lenient read.

**Importing fonts.** Each Manifest font entry present in the zip is extracted
to a staging file named only by its Manifest position, never by its entry name
or Font id, and must pass Rail's SFNT font check; an entry present in the zip
that is not a loadable font rejects the whole file as `UNLOADABLE_FONT`. A
Manifest font entry absent from the zip is not rejected: it is not contained,
is not stored, and is named in the preview. A font's local file name is never
derived from the file's entry name or Font id: Rail chooses its extension from
the font bytes (`ttf` or `otf`), derives the stored base name by sanitizing and
capping the name in the Manifest Font id (empty when the id carries none), and
generates a fresh UUID-based Imported Font id through
`ImportedFontFileName.generate`. An existing Imported
font is matched by content, not by id alone: an existing font with the same id
and identical bytes is preferred, otherwise any existing Imported font with
identical bytes is reused without writing or overwriting its file; the same id
with different bytes never overwrites or reuses that font and gets a new local
id; two font entries in the file with identical bytes share one local id.
Reused fonts are never deleted during rollback. The snapshot's used Imported
font ids (the primary font, then the decorative font only while Two-font mode
is on) are remapped to their local ids. A used font the file does not contain
is rewritten to the system font rather than reusing any existing recipient
font with that id, because the file's bytes cannot verify that match, and it
is named as missing; a dormant decorative font reference is remapped when the
file carries it but otherwise left unchanged and never reported missing.
Missing font names combine used fonts absent from the file, Manifest `fonts`
entries absent from the zip and every `omitted_fonts` name, in that order,
sanitizing them, falling back to the Font id when a name is empty, and
deduplicating them. A missing Icon pack is named in the
preview only after the installed Icon packs are read successfully, keeps its
package in the snapshot, and resolves to the System pack when applied through
the existing apply resolution. When the installed Icon packs cannot be read,
applying keeps the snapshot's Icon pack because Rail cannot tell it is missing.

**Previewing unstored fonts.** Extracted font files stay in a private cache
staging directory until the preview is dismissed or imported. `ThemePreview`
and `AppTheme` take a map of preview Font files: the preview source treats
those ids as available Fonts when resolving the snapshot, and `AppTheme` reads
a preview id's file from the map before asking `IImportedFontStore`, so the
preview draws the file's own fonts without adding anything to the Imported
fonts list. The preview source has one `preview` method taking the preview
font files map, defaulting to empty. The import preview reuses the full-screen
Theme preview dialog with additional announced notices for the missing Icon
pack and missing fonts.

**Staging, cancellation and rollback.** A preview keeps its result and staged
files in the Themes ViewModel and cache directory, so rotation while the
preview is open keeps the same preview and staged fonts. The provider is read
into a private read file on the application scope without holding the
repository's lock, so a stalled provider never blocks a newer pick or an
import; cancelling a preview releases it at once, and a read that finishes later
deletes its own file. Staging a preview and importing are serialized in the
repository, and only a current, non-discarded read stores its session; a
discarded read always deletes its own staging, and session storage is atomic with the
current-preview and discard state. Dismissing the preview, a rejection, a
failed read or leaving the Themes screen (onCleared) detaches the staging
directory at once and deletes its files off the main thread in the injected
application scope, storing nothing. A killed process leaves cache staging and
spool files behind; the next preview removes stale `rail-theme-import-*`
staging and the zip reader removes stale `rail-theme-read-*` files before
reading, as Backup reads remove stale read files; neither removes a file
another read is still using. Add records each newly
generated Font id before writing its font through `IImportedFontStore`, so a
write cancelled as it returns is still rolled back, then asks
`IThemeRepository.importTheme` to insert the Theme row and, when applying,
write the resolved live look in one Room transaction. The Theme transaction and apply run non-cancellably once
font writes finish, and the commit outcome is recorded there, so cancellation
after commit leaves both the Theme and fonts; a failed write, failed Theme
transaction or cancellation before commit rolls back every newly written font
in reverse order without touching reused fonts and deletes the staging
directory, leaving no Theme row, new font or temporary file; a process killed
while previewing leaves no Theme or font and only its cache staging for the
next preview to remove.

## Consequences

- A saved Theme can be saved to Downloads or sent through the share sheet as a
  `.rlt` file, with the Imported fonts the Theme uses when they fit.
- A `.rlt` file is self-describing: its Manifest names its Theme, its snapshot
  settings, the font entries it carries and the fonts left out.
- No `.rlt` file Rail writes exceeds 20 MB, and no failed export leaves a partial
  Downloads entry.
- A `.rlt` file picked in Themes is validated before anything is stored and
  can be previewed, then added to My themes or added and applied with Undo; its
  fonts become ordinary Imported fonts covered by backups.
- Import validation and wallpaper support extend the version 1 layout with
  optional fields and entries without breaking existing files; a newer format
  version, malformed manifest, unsafe path, oversized content or unreadable
  font is refused with a clear message.
- A font the file does not contain never silently reuses a recipient font by
  id; the preview names it and the imported theme falls back to the system
  font.
- Ready-made themes stay read-only and are exported only after being edited into
  a saved Theme.

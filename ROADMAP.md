# Roadmap

Order for the epics in Kaneo (`RL` project). Simple, quick wins that help
existing users come first; blocking dependencies are respected. Sizes are
rough estimates.

## Phase 1: quick wins for current users

| # | Epic | Size | Notes |
|---|---|---|---|
| 1 | ~~App List additions~~ | S–M | **Done.** Recently installed, haptics toggle, hide the Rail, install into Private Space. Language-aware alphabet last. |
| 2 | ~~Suggested apps on Home~~ | S–M | **Done.** Pure projection over existing launch data. |
| 3 | ~~Agenda sheet and weekday clock~~ | S–M | **Done.** Reuses the calendar source and Header tap targets. Unblocks Keyboard and Integrations. |
| 4 | ~~Keyboard and input~~ | S | **Done.** Keyboard shortcuts, Row focus, mouse wheel, secondary click and hover. |
| 5 | ~~Module layering and code placement~~ | M–L | **Done.** Layer rules documented and enforced by the build; UI, data helpers and utilities placed by kind in the core modules. |
| 6 | ~~Default launcher and first run~~ | S–M | **Done.** Advanced settings, rotation, default-launcher prompt and first-run onboarding. Unblocks Large screens and Integrations. |

## Phase 2: the biggest gaps

| # | Epic | Size | Notes |
|---|---|---|---|
| 7 | ~~Notifications on Home~~ | M | **Done.** Previews on Home and App List rows with open, swipe to dismiss and inline reply; reuses the notification source, actions and inline reply. |
| 8 | ~~Appearance settings~~ | M–L | **Done.** Theme mode, accent and text colour, text size, bundled and imported fonts, two-font mode, icon size, hide status bar and dim wallpaper. Unblocks Themes and Large screens. |
| 9 | ~~Backup and restore~~ | M–L | **Done.** Create, preview and restore `.rlb` backups with a crash-safe staged swap and startup recovery; versioned format picks up themes later. |
| 10 | ~~Double-tap to sleep~~ | S–M | **Done.** Double-tap the Rail, the Scrub edge strip or an empty area to lock the screen; off by default, behind a disclosed accessibility lock service, and never while touch exploration is on. |

## Phase 3: customization depth

| # | Epic | Size | Notes |
|---|---|---|---|
| 11 | ~~Icon styles~~ | M | **Done.** Icon shape with Reshape for old icons, Dots style, per-pack Custom icon memory, on-device suggestions with Auto-fill, and stable icons across activity-alias swaps. |
| 12 | ~~Themes~~ | L | **Done.** Save, apply with Undo, edit and preview themes, `.rlt` export, share and import, theme wallpaper, and themes in backups. Only a placeholder ready-made theme ships. |
| 13 | ~~Floating button~~ | M | **Done.** Off-by-default button on Home with a Tap action (App, Shortcut, Standalone shortcut, Folder's Pop-up, Open Search, Open App List or the Agenda), an optional Swipe-up action, Corner and Height settings, and its setup in backups. |
| 14 | Wallpaper (`RL-15`) | M | Unblocks `/screenshot`. |
| 15 | Notification Summary (`RL-9`) | M–L | |

## Phase 4: niche or broad

| # | Epic | Size | Notes |
|---|---|---|---|
| 16 | Integrations and commands (`RL-13`) | S–M | Waits on Wallpaper (`RL-15`). |
| 17 | Wellbeing and context (`RL-6`) | L | Three separate features. |
| 18 | Large screens (`RL-14`) | L | Tablets and foldables only. |

## Parallel

- Translations (`RL-12`): human work, any time.

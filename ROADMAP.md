# Roadmap

Order for the epics in beads. Simple, quick wins that help
existing users come first; blocking dependencies are respected. Sizes are
rough estimates.

## Phase 1: quick wins for current users

| # | Epic | Size | Notes |
|---|---|---|---|
| 1 | ~~App List additions (`rail-pog`)~~ | S–M | **Done.** Recently installed, haptics toggle, hide the Rail, install into Private Space. Language-aware alphabet last. |
| 2 | ~~Suggested apps on Home (`rail-ccs`)~~ | S–M | **Done.** Pure projection over existing launch data. |
| 3 | ~~Agenda sheet and weekday clock (`rail-dol`)~~ | S–M | **Done.** Reuses the calendar source and Header tap targets. Unblocks Keyboard and Integrations. |
| 4 | ~~Keyboard and input (`rail-49n`)~~ | S | **Done.** Keyboard shortcuts, Row focus, mouse wheel, secondary click and hover. |
| 5 | ~~Module layering and code placement (`rail-aj7`)~~ | M–L | **Done.** Layer rules documented and enforced by the build; UI, data helpers and utilities placed by kind in the core modules. |
| 6 | ~~Default launcher and first run (`rail-746`)~~ | S–M | **Done.** Advanced settings, rotation, default-launcher prompt and first-run onboarding. Unblocks Large screens and Integrations. |

## Phase 2: the biggest gaps

| # | Epic | Size | Notes |
|---|---|---|---|
| 7 | ~~Notifications on Home (`rail-vae`)~~ | M | **Done.** Previews on Home and App List rows with open, swipe to dismiss and inline reply; reuses the notification source, actions and inline reply. |
| 8 | ~~Appearance settings (`rail-v4e`)~~ | M–L | **Done.** Theme mode, accent and text colour, text size, bundled and imported fonts, two-font mode, icon size, hide status bar and dim wallpaper. Unblocks Themes and Large screens. |
| 9 | ~~Backup and restore (`rail-quf`)~~ | M–L | **Done.** Create, preview and restore `.rlb` backups with a crash-safe staged swap and startup recovery; versioned format picks up themes later. |
| 10 | ~~Double-tap to sleep (`rail-t0v`)~~ | S–M | **Done.** Double-tap the Rail, the Scrub edge strip or an empty area to lock the screen; off by default, behind a disclosed accessibility lock service, and never while touch exploration is on. |

## Phase 3: customization depth

| # | Epic | Size | Notes |
|---|---|---|---|
| 11 | ~~Icon styles (`rail-e0l`)~~ | M | **Done.** Icon shape with Reshape for old icons, Dots style, per-pack Custom icon memory, on-device suggestions with Auto-fill, and stable icons across activity-alias swaps. |
| 12 | Themes (`rail-krg`) | L | Needs Appearance settings. Ready-made themes need design work. |
| 13 | Floating Home button (`rail-e9x`) | M | |
| 14 | Wallpaper (`rail-bhv`) | M | Unblocks `/screenshot`. |
| 15 | Notification Summary (`rail-duj`) | M–L | |

## Phase 4: niche or broad

| # | Epic | Size | Notes |
|---|---|---|---|
| 16 | Integrations and commands (`rail-1pe`) | S–M | Waits on `rail-dol`, `rail-bhv` and `rail-746`. |
| 17 | Wellbeing and context (`rail-4sa`) | L | Three separate features. |
| 18 | Large screens (`rail-avp`) | L | Tablets and foldables only. |

## Parallel

- Translations (`rail-dj7`): human work, any time.

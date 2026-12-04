# 8. Reveal the hidden status bar with a timed show

- Status: Accepted
- Date: 2026-12-04
- Ticket: rail-v4e.9

## Context

Hide status bar hides the status bar on Home and the App List. The spec asks a
press-and-hold scroll or a swipe down from the top edge to reveal it briefly
through the system's transient-bars behaviour.

`WindowInsetsControllerCompat` has no API that shows the bars transiently from
code. `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` only tells the system to show the
bars transiently when the user swipes from the top edge, and the system then
hides them again; a hold cannot trigger that behaviour.

## Decision

The top-edge swipe keeps `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`, so the system
shows and re-hides the status bar itself.

The hold-scroll reveal calls `show(WindowInsetsCompat.Type.statusBars())` and
then hides the status bar again after a fixed delay. The controller cancels
that delay whenever the visibility is re-applied, so a destination change, a
configuration change, a window focus change or another hold never leaves the
status bar shown or hides it early. The delay is two seconds.

## Consequences

- A hold shows the status bar for a brief period like a top-edge swipe does,
  but Rail owns the re-hide instead of the system.
- The hold is not the system's transient-bars behaviour: the status bar stays
  shown until the delay elapses or the visibility changes, and a second hold
  restarts the delay.
- If Android later exposes a programmatic transient reveal, the hold path can
  call it and the delay can go.

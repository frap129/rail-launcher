# Issue tracker: Kaneo

Issues and specs for this repo live in Kaneo (`kaneo` CLI), project `RL`
(Rail Launcher) in the Mapleroot Development workspace. IDs look like
`RL-<n>`. `.kaneo.json` selects the workspace and project, so commands run
from the repo need no `-p`.

## Conventions

- Create: `kaneo task create "<title>" --priority <urgent|high|medium|low|no-priority> --label <bug|feature|epic|task|chore> --description-file <file>` (labels are workspace-wide; `kaneo label create <name>` makes a missing one)
- A spec is a task labelled `epic`; implementation tickets are its subtasks: `kaneo task create "<title>" --parent <epic-id> ...`, one ticket per issue
- Triage state is a label (see `triage-labels.md`): `kaneo task edit <id> --add-label <role> --remove-label <old-role>`
- Conversation history: `kaneo comment add <id> -F <file>` (or `"<text>"`)
- Done: `kaneo task status <id> done`; won't do: add the `wontfix` label, then move it to `done`

## When a skill says "publish to the issue tracker"

Run `kaneo task create` with the body written to a temp file and passed via
`--description-file`. Report the returned ticket ID (`--jq .ticketId`).

## When a skill says "fetch the relevant ticket"

`kaneo task view <id>` (add `--jq` for fields; output is JSON by default). Use
`kaneo task list --all`, `kaneo search "<text>" --type tasks`, or the parent's
`subtasks` in `kaneo task view <epic-id>` to find it if no ID is given.

## Wayfinding operations

Used by `/wayfinder`. The **map** is a task labelled `epic` with one **child**
task per ticket. Statuses are column slugs: open tickets are not in `done`;
closed ones are.

- **Map**: an `epic` task whose description holds the Notes / Decisions-so-far / Fog body. Edit with `kaneo task edit <map-id> -F <file>`.
- **Child ticket**: `kaneo task create "<question>" --parent <map-id> --label <research|prototype|grilling|task>`, with the question in the description. The label records the ticket type.
- **Blocking**: `kaneo task relation add <blocked-id> blocked-by <blocker-id>`. A ticket is unblocked when all of its blockers are in `done`.
- **Frontier**: `kaneo task view <map-id>` lists the map's subtasks; for each open one, `kaneo task view <id>` gives its assignee and relations. The frontier is the open subtasks with no assignee and no open `blocks`/`blocked-by` relation; take the first in order.
- **Claim**: `kaneo task assign <id> me` before any work; `kaneo task assign <id> --unassign` releases it.
- **Resolve**: `kaneo comment add <id> -F <file>` with `## Answer ...`, `kaneo task status <id> done`, then append a context pointer (gist + ID) to Decisions-so-far in the map's description.

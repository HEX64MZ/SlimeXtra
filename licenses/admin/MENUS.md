# Custom menus in SFAdmin 1.2.4

After installing/restarting, edit `plugins/SFAdmin/menus.yml`, then run `/sfadmin reload`.
The command requires `sfadmin.reload` (included in `sfadmin.admin`). There is no plugin
hot reload: the command only replaces menu definitions and reloads config.yml. Open
SFAdmin inventories are closed on a successful reload to discard stale actions.
Malformed YAML, conflicting slots, invalid rows/materials, missing target pages and
unknown action names reject the new definitions; the previous menus are retained.

## Create buttons and pages

Add this button under `menus.main.buttons` (slot 34 is free in the supplied main menu):

```yaml
my-page:
  slot: 34
  material: CHEST
  name: '&bPlayer assistance'
  lore:
    - '&7Open my support tools'
  permission: myserver.support
  action: open:support
```

Then add the page under `menus` (at the same indentation as `main`):

```yaml
support:
  title: '&8Player assistance'
  rows: 3
  permission: myserver.support
  buttons:
    help:
      slot: 11
      material: BOOK
      name: '&aHelp menu'
      lore: ['&7Run /help as yourself']
      action: none
      actions:
        - '[player] help'
    announcement:
      slot: 15
      material: BELL
      name: '&eAnnounce support availability'
      permission: myserver.support.announce
      action: none
      actions:
        - '[console] say %player% is available to help!'
        - '[message] &aAnnouncement sent.'
    back:
      slot: 22
      material: ARROW
      name: '&eBack'
      action: main
```

Console actions also require **sfadmin.console**, included in sfadmin.admin. Player
commands run with the clicking player's normal permissions. All custom pages require
sfadmin.panel, plus any configured menu/button permission. Permissions are checked again
when clicked. The example custom permissions must be granted separately.

The supplied `tools` page already contains working examples; edit or delete it. Delete
its `main.buttons.custom-tools` link too if removing the page. Console actions deliberately
allow arbitrary configured commands: menu YAML is administered by trusted file editors.
No command in a menu can be edited by a player through the GUI.

## Menu layout

- `title`: inventory title; `&` colors and `&#RRGGBB` hex supported.
- `rows`: 1 through 6. Slot numbering starts at 0, up to rows*9-1.
- `permission`: an extra permission required to display/access the page.
- `background`: item properties plus a `slots: [0, 1, ...]` list. Backgrounds have no action.
- `buttons`: any number of named button sections. Names are configuration identifiers.
- `content-slots`: slots for generated records on android/player/item pages. May be
  reordered or reduced; pagination adapts to their count. They cannot overlap buttons.
- `entry`: item properties and an optional extra permission for generated list entries.

To shrink an existing menu, relocate its buttons and content slots so all fit the new
size. Button slots must be unique, even if their permissions differ or they are disabled.
Backgrounds may overlap content and buttons; they render underneath them.
All menus (`main`, `timings`, `androids`, `android-details`, `players`, `items`, `confirm`)
are configurable. Keep their menu sections; remove or disable individual buttons freely.
Add additional menu sections with any other IDs. No code change is needed to add pages.

## Button / entry appearance

`material`, `name`, `lore` (YAML list), `amount` (1..64), `custom-model-data` (integer),
`glow` (boolean), `permission`, and `enabled` (button-only, defaults true).
Use `material: DEFAULT` to retain a built-in button's or record's original material.
Use `%default_name%` to retain its live default display name. A lore line consisting
of `%default_lore%` expands into all live default lines. Use `lore: []` to remove lore.
A missing appearance field keeps the original built-in value. A custom button defaults
to PAPER. Only vanilla material names are supported as icons; no skin API calls are made.
The guide's settings entry is configured separately under `guide-button` using the same
appearance properties, an extra permission, and `enabled`.

## Actions

The `action` field selects one built-in action, or `none` for a decorative/custom button.
The `actions` list can additionally execute any number of these in order:

| Syntax | Behavior |
| --- | --- |
| `[player] command args` | Execute a command as the clicking player |
| `[console] command args` | Execute as console; also needs sfadmin.console |
| `[message] &aText` | Send colored text to that player |
| `[open] support` | Open another configured page |
| `[close]` | Close the inventory |

Command names may optionally begin with `/`. A built-in `action` runs before the custom
`actions` list. Unknown actions are rejected. A context-only built-in without a selected
record or required context is hidden. Built-in permissions cannot be weakened by deleting
or changing `permission` in YAML. Menu configuration cannot skip item confirmation.

Global built-ins usable on custom pages: `main`, `back` (defaults to main), `admin-mode`,
`timings`, `androids`, `players`, `items`, `guide-settings`, `close`, `open:MENU_ID`, `none`.
Use `name`/`material`/`lore` for global buttons on custom pages; their default fallback icon
is intentionally generic. Built-in menus preserve their live icon/text by default.

Context-specific built-ins:

| Menu | Additional actions |
| --- | --- |
| main | overview |
| timings | info, highest, average, lowest, refresh, back |
| androids / items | previous, page, next, search, refresh, back |
| players | previous, page, next, refresh, back |
| android-details | info, teleport, back (returns to android list) |
| confirm | info, confirm, cancel |

## Placeholders

All menu titles, icon text and custom actions: `%player%`, `%uuid%`, `%world%` refer to
the administrator. Replacement is single-pass; values are not evaluated as templates.
Icon names/lore also support `%default_name%`, with `%default_lore%` expansion as above.

Performance placeholders are available in all menu titles, icon names/lore and custom
actions (including custom pages):

| Placeholder | Value |
| --- | --- |
| `%sfadmin_tick_time%` | Slimefun's formatted tick time, including its native units/colors |
| `%sfadmin_tick_interval%` | Slimefun's configured tick interval, in server ticks |
| `%sfadmin_thread_pool_status%` | Slimefun's formatted thread pool status |
| `%sfadmin_pool_running%` | Currently running tasks across registered pools |
| `%sfadmin_pool_completed%` | Completed tasks across registered pools |
| `%sfadmin_pool_total_tasks%` | Total submitted tasks across registered pools |
| `%sfadmin_pool_queue%` | Queued tasks across registered pools |

Pool counters are approximate snapshots, summed across all pools in Slimefun's native
report; they are `0` when no pools are registered. Completed/total counts cover each
pool's lifetime. They are read without resetting counters or requesting profiling.

Values are captured when the menu opens. Use the timings `refresh` action or reopen
the menu to update them; open inventories do not update automatically. Custom actions
use the same captured values shown in the menu. These are internal menu placeholders,
not a PlaceholderAPI expansion.

For example, replace `menus.timings.buttons.info.lore` with:

```yaml
lore:
  - '&7Tick time: %sfadmin_tick_time%'
  - '&7Tick interval: %sfadmin_tick_interval% ticks'
  - '&7Running: %sfadmin_pool_running%'
  - '&7Completed: %sfadmin_pool_completed%'
  - '&7Total tasks: %sfadmin_pool_total_tasks%'
  - '&7Queue: %sfadmin_pool_queue%'
```


List navigation/custom buttons: `%page%` (1-based), `%entries%`; android/item list buttons
also have `%query%`. Record-specific placeholders apply to `entry` and to android-details
or confirm buttons, not unrelated pages:

| Context | Placeholders |
| --- | --- |
| Android entry | owner, owner_uuid, item, location, coords, x, y, z, android_world, paused, chunk_status, chunk_loaded |
| Android details | owner, owner_uuid, item, location, coords, x, y, z, android_world, paused, fuel, chunk_status, chunk_loaded |
| Player entry | target, target_uuid, location, ping |
| Item entry | item, item_name, state |
| Item confirmation | item, change |

Wrap each name in `%` (e.g. `%owner%`). Titles support the administrator placeholders;
record/page values are assigned after inventory creation and belong in icon text.
PlaceholderAPI is not integrated. Custom commands can use the supplied placeholders;
new Java-level behaviors still require an addon/API implementation or another plugin's command.

## Different icons for ON and OFF

Admin-mode buttons (including on custom pages) and item-management entries support
`states.enabled` and `states.disabled` appearance overrides:

```yaml
states:
  enabled:
    material: LIME_DYE
    glow: true
  disabled:
    material: GRAY_DYE
    glow: false
```

Place `states` inside the button, or inside `menus.items.entry`. Each state can override
`material`, `name`, `lore`, `amount`, `custom-model-data`, and `glow`. Missing fields use
the shared appearance. The icon refreshes when the toggle reopens its menu.
For existing installations, add this section to `menus.main.buttons.admin-mode` in
`plugins/SFAdmin/menus.yml` and run `/sfadmin reload`. The button's `enabled` field
still controls visibility; it does not represent the setting's ON/OFF value.

## Configurable timings reports (1.2.4)

Inventory layouts/titles stay in `menus.yml`. All timings chat output is configured
in `plugins/SFAdmin/messages.yml`, created automatically on first startup. Run
`/sfadmin reload` to reload both files. Existing menu layouts are preserved.

Under `timings-report` in messages.yml:

- `titles.highest`, `titles.average`, `titles.lowest`: report headings; use an empty
  string for a blank heading.
- `messages.highest`, `messages.average`, `messages.lowest`: ordered lists of chat
  lines. Add/remove/reorder anything; use `[]` for no body lines.
- `collecting`, `cooldown`, `error`: request notices; empty strings suppress these.
  Extra placeholders: `%mode%`, `%seconds%` (cooldown), `%error%` (profiler error).
- `machine-row`: formatting used by ranked cost placeholders. Supports `%rank%`,
  `%machine%` (name without built-in colors), `%item%` (Slimefun ID), `%count%`,
  `%cost_ms%`, `%total_ms%`, `%average_ms%`. Numbers contain no units/colors.
- `missing`: text for unavailable ranks, including before a sample exists.
- `ranks`: number of available ranks, 1..100 (default 5).
- `chunk-row`, `plugin-row`: templates supporting `%item%`, `%count%`, `%total_ms%`.
  A message line consisting of `%chunks%` or `%plugins%` expands into those rows,
  limited to `ranks`. Remove those lines to omit the sections.

All text accepts `&` colors and `&#RRGGBB`. Report templates support the viewing
admin placeholders, performance/pool placeholders, and ranked placeholders below.
There is no automatically added prefix; configure it in each line as desired.

### Ranked placeholders

Replace MODE with `highest`, `average`, or `lowest`, and N with 1 through `ranks`:

| Placeholder | Value |
| --- | --- |
| `%sfadmin_timings_cost_MODE_N%` | Complete row rendered using `machine-row` |
| `%sfadmin_timings_name_MODE_N%` | Machine name without original colors |
| `%sfadmin_timings_id_MODE_N%` | Slimefun item ID |
| `%sfadmin_timings_count_MODE_N%` | Number of measured machines of that type |
| `%sfadmin_timings_total_ms_MODE_N%` | Total measured cost in milliseconds |
| `%sfadmin_timings_average_ms_MODE_N%` | Average cost per machine in milliseconds |
| `%sfadmin_timings_value_ms_MODE_N%` | Total for highest/lowest; average for average |

Highest sorts total cost descending; lowest sorts total cost ascending; average
sorts cost per machine descending. Ties sort by item ID for consistent ranking.
These rank machine *types*, not individual placed block locations.

Also available: `%sfadmin_timings_total_machines%`, `%sfadmin_timings_total_cost_ms%`,
`%sfadmin_timings_sample_available%` (`true`/`false`).

Ranked placeholders work in menu titles, names/lore, custom actions and report
messages. They use the latest completed SFAdmin-requested sample, shared across
admins. Each timings button collects a fresh sample and makes all three rankings
available. Opening a menu does not request profiling; reopen/refresh it after a
report arrives to see the new sample. Samples are cleared on server restart.
These are internal placeholders, not a PlaceholderAPI expansion.

Example messages.yml customization:

```yaml
timings-report:
  titles:
    highest: '&#ff9900Most expensive machines'
  messages:
    highest:
      - '&7Measured: &f%sfadmin_timings_total_machines% machines'
      - '%sfadmin_timings_cost_highest_1%'
      - '%sfadmin_timings_cost_highest_2%'
      - '%sfadmin_timings_cost_highest_3%'
      - '%sfadmin_timings_cost_highest_4%'
      - '%sfadmin_timings_cost_highest_5%'
```

To format one row independently instead of using `machine-row`:

```yaml
- '&b%sfadmin_timings_name_highest_1% &8| &e%sfadmin_timings_total_ms_highest_1% ms'
```

The same placeholders can be used in the timings `info` button's lore in menus.yml.


### Line breaks

Use literal `\n` in single-quoted YAML strings, or YAML's actual newlines with
`|` / double-quoted `"\n"`. Both split timings chat text (including report titles,
machine/chunk/plugin rows and request notices), menu lore and custom `[message]`
actions into separate lines. Consecutive/trailing line breaks preserve blank lines.
Colors carry across line breaks inside a rendered string; use `&r` to reset them.
Inventory titles and item display names remain single-line Minecraft fields.

```yaml
# messages.yml, under timings-report:
machine-row: '&e%rank%. %machine%\n&7Cost: %cost_ms% ms\n&7Amount: %count%\n'
titles:
  highest: '&6Highest cost machines\n&8-------------------'
```

```yaml
# menus.yml, inside a button:
lore:
  - '&ePerformance\n\n%sfadmin_timings_cost_highest_1%'
```

Ranks above `timings-report.ranks` are disabled. Any chat/lore line containing a
ranked placeholder above this limit is omitted, including a literal numbered prefix.
This also applies to individual lines separated with `\n`. You can keep five
configured lines while setting `ranks: 3`; only the first three will appear.
Missing data within the enabled ranks still uses `missing`.

### Templates as YAML lists

All timings text templates also accept YAML lists. List entries render as separate
lines instead of Java-style `[line one, line two]`. This includes `machine-row`,
`chunk-row`, `plugin-row`, report titles and request notices. Brackets explicitly
written in your template remain unchanged. For example, in messages.yml:

```yaml
timings-report:
  machine-row:
    - '&f%machine% &7x%count%: &e%cost_ms% ms'
    - '&8(total %total_ms% ms, average %average_ms% ms)'
```

### Android lore example

Edit `menus.androids.entry.lore` in menus.yml (the records, rather than navigation
buttons). These also work in `menus.android-details.buttons.info.lore`:

```yaml
lore:
  - '&7Owner: &f%owner%'
  - '&7World: &f%android_world%'
  - '&7Coordinates: &f%coords%'
  - '&7Chunk: &f%chunk_status%'
  - '&7Paused: &f%paused%'
```

`%x%`, `%y%`, `%z%` are separate block coordinates. `%chunk_loaded%` is `true` or
`false`; `%chunk_status%` is `Loaded`, `Unloaded`, or `Unavailable`. This checks
whether the chunk is currently loaded; it does not claim the chunk is forced to
stay loaded. Looking at a menu never loads the chunk. `%paused%` is the stored
android pause value (or `Unknown` if unavailable). `%world%` still means the admin's
world; use `%android_world%` for the android's world. Run `/sfadmin reload` after edits.

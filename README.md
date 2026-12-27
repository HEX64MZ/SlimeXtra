# SlimeXtra

One plugin that combines several Slimefun addons for **Paper 1.21.8** (Java 21).

## Install

1. Install Slimefun United.
2. Stop the server and put the SlimeXtra jar in `plugins/`, replacing any older version.
3. Remove the separate jars it replaces: SFAdmin, SFHolo, TinkerTools, HeadLimiter, Barrels and SlimefunTools. Keep their
   data folders: SlimeXtra imports them on first start and leaves the originals alone.
4. Start the server and run `/sfe status`.

Optional integrations: Towny, Residence, Nexo, ProtocolLib, PlaceholderAPI, HeadDatabase, EconomyShopGUI.

## Features

| Addon | What it does |
|---|---|
| Admin Tools | Staff menus for Slimefun |
| Hologram displays | Displays each player can switch on or off |
| Tinker Tools | Tool levels and modifiers |
| Head Limiter | Per-chunk limits on cargo nodes and other blocks |
| Storage | Barrels |
| utools | Skull Remover |
| Slimefun Audit | Look up and roll back Slimefun block changes |

It also adds the Cargo Cloner, which copies settings between cargo nodes, and larger Flasks of Knowledge.

## Commands

| Command | Use |
|---|---|
| `/sfe status` | Show the loaded addons |
| `/sfe reload` | Reload settings |
| `/sfe <admin\|holograms\|headlimiter\|storage\|utools\|audit>` | Use one addon |
| `/sfe audit <inspect\|lookup\|rollback\|restore>` | Slimefun action history |
| `/tt` | Tinker Tools guide and commands |

## Permissions

- `slimextra.admin`: everything, including limit bypasses
- `slimextra.<addon>.admin`: manage one addon, such as `slimextra.storage.admin`
- `slimextra.audit.lookup` and `slimextra.audit.rollback`: view history, or also roll it back
- `slimextra.headlimiter.bypass`: ignore block limits

Staff permissions are off by default, even for operators. Players can use the normal features without setup.

## Configuration

Files are in `plugins/SlimeXtra/`. `config.yml` holds the main and storage settings, `messages.yml` the shared messages, and
`addons/` one folder per addon. Data is stored locally by default; H2, MySQL and MariaDB are also supported.

## Build

Run `./mvnw clean package` with JDK 21. The jar is written to `target/`. Keep `build-deps/`, because the build needs it.

## License

GPL-3.0, see [LICENSE](LICENSE). Bundled components are credited in [THIRD_PARTY.md](THIRD_PARTY.md).

# Coren

Coren is a Paper plugin with a DonutSMP-inspired home selector, teleport requests, and a short PvP combat tag.

## Build

- Runtime target: Paper **26.3** (`plugin.yml` declares API 26.3)
- Compile API: Paper **26.2** (26.3 API snapshot is not yet published in the configured repository)
- Java: **25**
- Build: `mvn clean package`
- Output: `target/Coren.jar`

Install the jar in the server's `plugins/` directory and restart. Homes persist in `plugins/Coren/homes.yml`.

## Commands

| Command | Description |
| --- | --- |
| `/home` or `/homes` | Open the 27-slot home menu. Five bed slots are available; gray beds are unclaimed and blue beds are saved homes. |
| `/home <name>` | Start a five-second teleport warmup to that home. |
| `/sethome <name>` | Save or replace a home at your current location (five homes maximum). |
| `/delhome <name>` | Delete a saved home. |
| `/tpa <player>` | Ask to teleport to a player. |
| `/tpahere <player>` | Ask a player to teleport to you. |
| `/tpaccept [player]` | Open the request GUI, or accept the matching request when a player name is supplied. |
| `/tpdeny [player]` | Deny an incoming request. |
| `/coren` | Show plugin and combat-tag status. |
| `/coren reload` | Reload persisted homes (requires `coren.admin`). |

Click a claimed bed to manage it: teleport, rename (type the new name in chat), or open a delete confirmation. The menus use a dark glass theme, color-coded actions, clear item lore, and click/open feedback. Requests expire after 60 seconds and appear in a GUI with the sender's head, name, dimension, and accept/deny buttons. Accepted requests also use the five-second warmup, with a rising chime, title countdown, portal/ender-rod particles, and arrival effects.

Dealing or receiving player-vs-player damage applies a 20-second combat tag and cancels an active teleport warmup. Teleports are blocked while tagged. The exact chat phrase `mb all` clears your own active tag. `coren.admin` bypasses combat restrictions; `coren.homes.unlimited` removes the five-home cap.

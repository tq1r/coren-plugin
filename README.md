# Coren

Coren is a Paper plugin with homes, teleport requests, PvP combat tags, vein mining, and tree chopping.

## Build

- Runtime target: Paper **26.3** (`plugin.yml` declares API 26.3)
- Compile API: latest published Paper **26.2** API (the 26.3 API artifact is not yet published)
- Java: **25**
- Build: `mvn clean package`
- Output: `target/Coren.jar`

Install the jar in the server's `plugins/` directory and restart. Homes persist in `plugins/Coren/homes.yml`; Veinminer and tree chopper preferences persist in `plugins/Coren/config.yml`.

## Commands

| Command | Description |
| --- | --- |
| `/home` or `/homes` | Open the 27-slot home menu. Five centered bed slots are available; gray beds are unclaimed and blue beds are saved homes. |
| `/home <name>` | Start a five-second teleport warmup to that home. |
| `/sethome <name>` | Save or replace a home at your current location (five homes maximum). |
| `/delhome <name>` | Delete a saved home. |
| `/tpa <player>` | Ask to teleport to a player. |
| `/tpahere <player>` | Ask a player to teleport to you. |
| `/tpaccept` | Open the incoming request menu. |
| `/tpaccept <player>` | Accept the matching request directly. |
| `/tpdeny [player]` | Deny an incoming request. |
| `/veinminer [on|off]` or `/vm` | Toggle mining connected ore blocks (up to 64 total per break). Off by default. |
| `/treechopper [on|off]` or `/treechop` | Toggle chopping connected logs (up to 64 total per break). Off by default. |
| `/coren` | Show plugin and combat-tag status. |

## Rare rings

Rare rings can appear in generated structure chest loot. Keep them anywhere in your inventory; duplicate copies do not amplify the effect.

- **Surveyor's Echo Ring:** When mining an ore with a pickaxe, scans nearby loaded terrain (16 blocks horizontally and 10 vertically) and lists up to five nearby ore locations. It has a 25-second cooldown.
- **Treasure Ring:** Each ore mined with a pickaxe has an 8% chance to drop an ore-themed bonus reward, including rare high-value drops. This is inspired by Sword4000's Treasure Pickaxe; it uses existing ore blocks rather than adding new world-generation ores.
- **Graviton Ring:** A melee hit has a 25% chance to create a gravity well that pulls nearby players toward the wearer. It has a 12-second cooldown.

| `/coren reload` | Reload persisted homes (requires `coren.admin`). |

Click a claimed bed to manage it: teleport, rename (type the new name in chat), or open a delete confirmation. Requests do not open a menu automatically: use `/tpaccept` to open one. Requests expire after 30 seconds. The request menu shows the sender's head, name, dimension, and accept/deny buttons. Accepted requests use the five-second warmup.

Dealing or receiving player-vs-player damage applies a 20-second combat tag and cancels an active teleport warmup. Teleports are blocked while tagged. The exact chat phrase `mb all` clears your own active tag. `coren.admin` bypasses combat restrictions; `coren.homes.unlimited` removes the five-home cap.

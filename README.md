# Coren

Coren is a Paper plugin with homes, teleport requests, combat tags, vein mining, tree chopping, and ten rare inventory rings.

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
| `/coren reload` | Reload persisted homes (requires `coren.admin`). |

## Rings

All ten rings are rare structure-chest loot. Keep a ring anywhere in your inventory; duplicate copies do not amplify its effect. Different ring effects can work together.

### Utility rings

- **Surveyor's Echo Ring:** Mining ore with a pickaxe scans loaded terrain within 16 blocks horizontally and 10 vertically, then lists up to five ore locations. 25-second cooldown.
- **Treasure Ring:** Mining ore with a pickaxe has an 8% chance to drop an ore-themed bonus reward, with rare high-value drops. Inspired by Sword4000's Treasure Pickaxe. Uses existing ores; it does not add world-generation ores.
- **Wayfinder Ring:** If carried when you die, gives you a compass pointing to your death location after respawn. The compass fades after 10 minutes.
- **Cinderforge Ring:** Automatically smelts raw iron, gold, and copper drops from ore. Silk Touch is left unchanged.
- **Greenhand Ring:** Replants mature wheat, carrots, potatoes, beetroot, nether wart, or cocoa when you have the seed in your inventory and the placement is allowed.

### Combat rings

- **Graviton Ring:** A melee hit has a 25% chance to pull nearby players toward you for a short gravity well. 12-second cooldown.
- **Blastcore Ring:** A melee hit has a 20% chance to release a terrain-safe blast wave that launches nearby players. 14-second cooldown.
- **TNT Launcher Ring:** An arrow hit has a 20% chance to trigger a terrain-safe area explosion that damages and knocks back nearby players. 16-second cooldown.
- **Soul Reaper Ring:** Player kills add up to three soul charges. The next melee strike consumes them for bonus damage.
- **Rift Ring:** A melee hit has a 12% chance to swap you with your target when both destinations are safe. 18-second cooldown.

Click a claimed bed to manage it: teleport, rename (type the new name in chat), or open a delete confirmation. TPA requests do not open a menu automatically: use `/tpaccept` to open one. Requests expire after 30 seconds. The request menu shows the sender's head, name, dimension, and accept/deny buttons. Accepted requests use the five-second warmup.

Dealing or receiving player-vs-player damage applies a 20-second combat tag and cancels an active teleport warmup. Teleports are blocked while tagged. The exact chat phrase `mb all` clears your own active tag. `coren.admin` bypasses combat restrictions; `coren.homes.unlimited` removes the five-home cap.

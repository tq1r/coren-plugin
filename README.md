# Coren

Coren is a Paper plugin with homes, teleport requests, combat tags, vein mining, tree chopping, and ten rare inventory rings.

## Build

- Runtime target: Paper **26.3** (`plugin.yml` declares API 26.3)
- Compile API: latest published Paper **26.2** API (the 26.3 API artifact is not yet published)
- Java: **25**
- Build: `mvn clean package`
- Output: `target/Coren.jar`

Install the jar in the server's `plugins/` directory and restart. Homes persist in `plugins/Coren/homes.yml`; player preferences and updater settings persist in `plugins/Coren/config.yml`.

## Automatic updates

Coren checks the latest public GitHub release on startup and every 12 hours. When a newer release is available, it validates the downloaded Coren JAR and stages it in `plugins/update/Coren.jar` for Bukkit/Paper to install on the next server restart; it never hot-swaps a running plugin. The default is enabled. Set `updates.auto-download: false` in `plugins/Coren/config.yml` to disable automatic downloads; `/coren update` remains available to admins for a manual check.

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
| `/veinminer [on|off]` or `/vm` | Toggle mining connected ore blocks (up to 64 total per break). Experience-yielding ores grant XP for each block; Silk Touch suppresses it. Off by default. |
| `/treechopper [on|off]` or `/treechop` | Toggle chopping connected logs (up to 64 total per break). Off by default. |
| `/nv [on|off]` | Toggle night vision; the setting persists across relogs and server restarts. |
| `/coren` | Show plugin and combat-tag status. |
| `/coren reload` | Reload persisted homes (requires `coren.admin`). |
| `/coren update` | Manually check GitHub for a newer Coren release and stage it (requires `coren.admin`). |
| `/coren rings [check|repair] [world]` | Scan generated chunks inside the border against a border-scaled ring target; `repair` adds rings to eligible chests/barrels (requires `coren.admin`). |

## Rings

All ten rings are rare structure-chest loot. Keep a ring anywhere in your inventory; duplicate copies do not amplify its effect. Different ring effects can work together.

### Utility rings

- **Surveyor's Echo Ring:** Mining ore with a pickaxe scans loaded terrain within 16 blocks horizontally and 10 vertically, then lists up to five ore locations. 25-second cooldown.
- **Treasure Ring:** Mining ore with a pickaxe has an 8% chance to drop an ore-themed bonus reward, with rare high-value drops. Inspired by Sword4000's Treasure Pickaxe. Uses existing ores; it does not add world-generation ores.
- **Wayfinder Ring:** Touching a player-dropped item from another carrier reports that carrier’s approximate location (rounded to 100-block coordinates); if they are online in your dimension, your compass points toward them.
- **Cinderforge Ring:** Automatically smelts raw iron, gold, and copper drops from ore. Silk Touch is left unchanged.
- **Greenhand Ring:** Mature wheat, carrots, potatoes, beetroot, nether wart, and cocoa replant for free when block placement is allowed. Each harvest has a 30% chance to duplicate one produce item; seeds are never required.

### Combat rings

- **Graviton Ring:** A melee hit has a 25% chance to pull nearby players toward you for a short gravity well. 12-second cooldown.
- **Blastcore Ring:** A melee hit has a 20% chance to trigger a destructive explosion and blast wave. 14-second cooldown.
- **TNT Launcher Ring:** An arrow hit has a 20% chance to trigger a terrain-breaking area explosion that damages and knocks back nearby players. 16-second cooldown.
- **Soul Reaper Ring:** Melee hits have a 25% chance to steal half the final hit damage as health, capped at four hearts per proc.
- **Rift Ring:** A melee hit has a 15% chance to rend a player for three bonus damage and apply a brief heavy slow. 18-second cooldown.

Click a claimed bed to manage it: teleport, rename (type the new name in chat), or open a delete confirmation. TPA requests do not open a menu automatically: use `/tpaccept` to open one. Requests expire after 30 seconds. The request menu shows the sender's head, name, dimension, and accept/deny buttons. Accepted requests use the five-second warmup.

Dealing or receiving player-vs-player damage applies a 20-second combat tag and cancels an active teleport warmup. Teleports are blocked while tagged. The exact chat phrase `mb all` clears your own active tag. `coren.admin` bypasses combat restrictions; `coren.homes.unlimited` removes the five-home cap.

### Custom ring textures

The supplied ten ring artworks are bundled in the plugin and copied on first start to `plugins/Coren/Coren-Rings-Resource-Pack.zip`. To display the custom inventory icons, install/host that ZIP as your server resource pack and configure the server resource-pack URL (and SHA-1, if configured) in `server.properties` or your server panel. Its SHA-1 is `547cb081a6d2ad321d5fb3f9c236b78e06e2fae9`. The plugin assigns the corresponding custom item models; clients need the pack to render them. The standalone pack is also available as `Coren-Rings-Resource-Pack.zip` in the repository.

### Ring distribution administration

`/coren rings check [world]` scans saved/generated Anvil region chunks intersecting the entire world border, including unloaded chunks, and counts ring items in their serialized inventories. Disk scanning runs asynchronously and reconciles currently loaded chunks against their live inventories without loading the rest of the world. The target is 12–48 rings, scaled by border diameter. `/coren rings repair [world]` adds rings to eligible empty chest/barrel slots found across those generated chunks; it loads only the selected repair chunks, in small batches. Ungenerated terrain has no existing loot containers to scan.


## Geyser compatibility

Gameplay commands and potion effects use Paper/Bukkit APIs rather than Java-client-only commands or packets. `/nv` uses the standard night-vision effect and is usable by Java and Geyser/Bedrock players. For Bedrock/Geyser clients, night vision uses a finite 20-minute effect duration and is refreshed at most once per minute when under five minutes remain, rather than sending an extremely large duration. Custom ring item models still require a compatible client resource pack setup; Bedrock clients may need the pack configured through Geyser separately.

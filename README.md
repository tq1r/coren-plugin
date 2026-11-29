# Coren

Coren is a Paper plugin with homes, teleport requests, combat tags, vein mining, tree chopping, and ten rare inventory rings.

## Build

- Runtime target: Paper **26.3** (`plugin.yml` declares API 26.3)
- Compile API: latest published Paper **26.2** API (the 26.3 API artifact is not yet published)
- Java: **25**
- Build: `mvn clean package`
- Output: `target/Coren.jar`

Install the jar in the server's `plugins/` directory and restart. Homes persist in `plugins/Coren/homes.yml`; night-vision preferences and updater settings persist in `plugins/Coren/config.yml`.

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
| `/nv [on|off]` | Toggle night vision; the setting persists across relogs, deaths, and totem revives. |
| `/coren` | Show plugin and combat-tag status. |
| `/coren reload` | Reload persisted homes (requires `coren.admin`). |
| `/coren update` | Manually check GitHub for a newer Coren release and stage it (requires `coren.admin`). |

## Always-on mining

Vein mining and tree chopping are always active; there are no toggle commands. Vein mining breaks up to 64 connected blocks of the same ore and awards the normal randomized XP for each eligible ore (Silk Touch still suppresses XP). Tree chopping breaks up to 64 connected log and leaf blocks only when the starting log is near leaves, so logs in ordinary builds are left alone unless they are next to foliage. Leaf drops use the normal block loot with the held tool, so saplings and oak/dark-oak apples can still drop (and Silk Touch/Fortune behave normally).

## Rings

All ten rings are rare structure-chest loot. The first time a naturally generated structure chest is opened, it has a 5% chance to add one random ring to the chest loot, which is placed into an available slot. Finding one triggers a server-wide announcement, a title for the discoverer, and a burst of particles and sound at the chest. Player-placed chests do not qualify. Keep a ring anywhere in your inventory; duplicate copies do not amplify its effect. Different ring effects can work together. Rings cannot be placed as their base blocks, preventing accidental loss of their identity. Server operators can grant or replace a ring with `/coren give <user> <ring>`; ring names are tab-completable and `soul` is an alias for `soul_reaper`. Players can upgrade the ring held in their main hand with `/coren upgrade`, up to +5. The cost for the next level is five times that level in XP levels and two times that level in diamonds (for example, +1 costs 5 levels and 2 diamonds; +5 costs 25 levels and 10 diamonds). Upgrades improve each ring's proc chance and/or effect, range, or cooldown as applicable. Successful ring effects now have their own particle and sound feedback.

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

The supplied ten ring artworks are bundled in the plugin and copied on first start to `plugins/Coren/Coren-Rings-Resource-Pack.zip`. Java clients need that ZIP installed/hosted as the server resource pack, with its URL and SHA-1 (`547cb081a6d2ad321d5fb3f9c236b78e06e2fae9`) configured in `server.properties` or your server panel. The standalone ZIP is also available as `Coren-Rings-Resource-Pack.zip` in the repository.

For Bedrock clients using Geyser-Spigot, Coren also bundles a Bedrock `.mcpack` and Geyser custom-item mappings. On startup, if Geyser-Spigot is installed, Coren copies them to Geyser's `packs/` and `custom_mappings/` folders. Restart the whole server once after Coren first installs these files so Geyser loads the pack and mappings on startup. If Geyser runs standalone or on another machine, manually copy `plugins/Coren/Coren-Rings-Bedrock.mcpack` into its `packs/` folder and `plugins/Coren/Coren-Geyser-Custom-Items.json` into `custom_mappings/`, then restart Geyser. Bedrock clients must accept the Geyser resource pack.

## Geyser compatibility

Gameplay commands and potion effects use Paper/Bukkit APIs rather than Java-client-only commands or packets. `/nv` uses the standard night-vision effect and is usable by Java and Geyser/Bedrock players. For Bedrock/Geyser clients, night vision uses a finite 20-minute effect duration and is refreshed at most once per minute when under five minutes remain, rather than sending an extremely large duration. Coren installs its Bedrock ring textures and item mappings into Geyser-Spigot when detected; clients must accept the Geyser resource pack.

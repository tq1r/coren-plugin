package com.coren;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Collections;
import java.util.Set;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadLocalRandom;
import java.time.Duration;

public final class CorenPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private static final int HOME_LIMIT = 5;
    private static final long COMBAT_MILLIS = TimeUnit.SECONDS.toMillis(20);
    private static final long REQUEST_TICKS = 30L * 20L;
    private static final int MAX_CHAIN_BLOCKS = 64;
    private static final int[] HOME_SLOTS = {10, 11, 12, 13, 14};

    private final Map<UUID, LinkedHashMap<String, Home>> homes = new HashMap<>();
    private final Map<UUID, Long> combatUntil = new HashMap<>();
    private final Map<UUID, BukkitTask> warmups = new HashMap<>();
    private final Map<UUID, Request> incoming = new HashMap<>();
    private final Map<UUID, String> renamePrompts = new ConcurrentHashMap<>();
    private final Set<UUID> veinminerEnabled = new HashSet<>();
    private final Set<UUID> treechopperEnabled = new HashSet<>();
    private final Set<UUID> nightVisionEnabled = new HashSet<>();
    private final Set<UUID> processingChainBreak = new HashSet<>();
    private File homesFile;
    private YamlConfiguration homesYaml;
    private BukkitTask combatDisplayTask;
    private BukkitTask nightVisionRefreshTask;
    private BukkitTask ringRepairTask;
    private BukkitTask updateCheckTask;
    private boolean ringScanInProgress;
    private volatile int lastStagedBuild;
    private CorenAutoUpdater autoUpdater;
    private NamespacedKey ringTypeKey;
    private NamespacedKey wayfinderOwnerKey;
    private NamespacedKey wayfinderNameKey;
    private NamespacedKey wayfinderLocationKey;
    private final Map<UUID, Long> surveyCooldowns = new HashMap<>();
    private final Map<UUID, Long> gravitonCooldowns = new HashMap<>();
    private final Map<UUID, Long> blastcoreCooldowns = new HashMap<>();
    private final Map<UUID, Long> launcherCooldowns = new HashMap<>();
    private final Map<UUID, Long> riftCooldowns = new HashMap<>();
    private final Map<UUID, Integer> soulCharges = new HashMap<>();

    @Override
    public void onEnable() {
        ringTypeKey = new NamespacedKey(this, "ring_type");
        wayfinderOwnerKey = new NamespacedKey(this, "wayfinder_owner");
        wayfinderNameKey = new NamespacedKey(this, "wayfinder_name");
        wayfinderLocationKey = new NamespacedKey(this, "wayfinder_location");
        if (!getDataFolder().exists()) getDataFolder().mkdirs();
        File ringPack = new File(getDataFolder(), "Coren-Rings-Resource-Pack.zip");
        if (!ringPack.exists()) saveResource("Coren-Rings-Resource-Pack.zip", false);
        homesFile = new File(getDataFolder(), "homes.yml");
        loadHomes();
        if (!getConfig().contains("updates.auto-download")) {
            getConfig().set("updates.auto-download", true);
            saveConfig();
        }
        loadFeaturePreferences();
        lastStagedBuild = getConfig().getInt("updates.last-staged-build", 0);
        autoUpdater = new CorenAutoUpdater(this);
        if (getConfig().getBoolean("updates.auto-download", true)) {
            Bukkit.getScheduler().runTaskLaterAsynchronously(this, () -> autoUpdater.checkAndStage(lastStagedBuild, null), 100L);
            updateCheckTask = Bukkit.getScheduler().runTaskTimerAsynchronously(this,
                    () -> autoUpdater.checkAndStage(lastStagedBuild, null), 864_000L, 864_000L);
        }
        for (String name : List.of("home", "sethome", "delhome", "tpa", "tpahere", "tpaccept", "tpdeny", "veinminer", "treechopper", "nv", "coren")) {
            if (getCommand(name) != null) {
                getCommand(name).setExecutor(this);
                getCommand(name).setTabCompleter(this);
            }
        }
        getServer().getPluginManager().registerEvents(this, this);
        combatDisplayTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                long remaining = combatRemaining(player.getUniqueId());
                if (remaining > 0 && !warmups.containsKey(player.getUniqueId())) {
                    player.sendActionBar(Component.text("Combat tagged: " + remaining + "s", NamedTextColor.RED));
                }
            }
        }, 20L, 20L);
        nightVisionRefreshTask = Bukkit.getScheduler().runTaskTimer(this, this::refreshNightVisionPlayers, 1200L, 1200L);
        getLogger().info("Coren enabled: homes, teleport requests, combat tags, veinminer, and tree chopper.");
    }

    @Override
    public void onDisable() {
        warmups.values().forEach(BukkitTask::cancel);
        warmups.clear();
        if (combatDisplayTask != null) combatDisplayTask.cancel();
        if (nightVisionRefreshTask != null) nightVisionRefreshTask.cancel();
        if (ringRepairTask != null) ringRepairTask.cancel();
        if (updateCheckTask != null) updateCheckTask.cancel();
        saveHomes();
    }

    void recordStagedBuild(int build) {
        lastStagedBuild = build;
        getConfig().set("updates.last-staged-build", build);
        saveConfig();
    }

    private void loadHomes() {
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().warning("Could not create plugin data folder.");
        }
        homesYaml = YamlConfiguration.loadConfiguration(homesFile);
        ConfigurationSection players = homesYaml.getConfigurationSection("players");
        if (players == null) return;
        for (String uuidText : players.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(uuidText);
                ConfigurationSection playerHomes = players.getConfigurationSection(uuidText);
                if (playerHomes == null) continue;
                LinkedHashMap<String, Home> loaded = new LinkedHashMap<>();
                for (String key : playerHomes.getKeys(false)) {
                    ConfigurationSection section = playerHomes.getConfigurationSection(key);
                    if (section == null) continue;
                    String worldName = section.getString("world", "");
                    World world = Bukkit.getWorld(worldName);
                    if (world == null) continue;
                    Location location = new Location(world, section.getDouble("x"), section.getDouble("y"), section.getDouble("z"),
                            (float) section.getDouble("yaw"), (float) section.getDouble("pitch"));
                    loaded.put(key.toLowerCase(Locale.ROOT), new Home(section.getString("name", key), location));
                }
                if (!loaded.isEmpty()) homes.put(uuid, loaded);
            } catch (IllegalArgumentException ignored) {
                getLogger().warning("Skipping invalid homes owner UUID: " + uuidText);
            }
        }
    }

    private ItemStack createRing(RingType type) {
        ItemStack ring = new ItemStack(type.icon);
        ItemMeta meta = ring.getItemMeta();
        meta.displayName(Component.text(type.displayName, type.color));
        meta.lore(List.of(Component.text(type.description, NamedTextColor.GRAY),
                Component.text("Keep it anywhere in your inventory", NamedTextColor.DARK_GRAY)));
        meta.getPersistentDataContainer().set(ringTypeKey, PersistentDataType.STRING, type.id);
        meta.setItemModel(new NamespacedKey("coren", "ring/" + type.id));
        ring.setItemMeta(meta);
        return ring;
    }

    private boolean hasRing(Player player, RingType type) {
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) continue;
            String id = stack.getItemMeta().getPersistentDataContainer().get(ringTypeKey, PersistentDataType.STRING);
            if (type.id.equals(id)) return true;
        }
        return false;
    }

    @EventHandler
    public void onStructureLoot(LootGenerateEvent event) {
        if (event.getLootTable() == null || !event.getLootTable().getKey().getKey().startsWith("chests/")) return;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (RingType type : RingType.values()) {
            if (random.nextDouble() < 0.006) {
                event.getLoot().add(createRing(type));
                break;
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRingOreBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Material material = event.getBlock().getType();
        if (player.getGameMode() == org.bukkit.GameMode.CREATIVE) return;
        if (!player.getInventory().getItemInMainHand().getType().name().endsWith("_PICKAXE")) return;

        if (hasRing(player, RingType.TREASURE) && isOre(material)
                && ThreadLocalRandom.current().nextDouble() < 0.08) {
            ItemStack bonus = treasureDrop(material);
            Location dropAt = event.getBlock().getLocation().add(0.5, 0.5, 0.5);
            Bukkit.getScheduler().runTask(this, () -> {
                if (player.isOnline() && dropAt.getWorld() != null) {
                    dropAt.getWorld().dropItemNaturally(dropAt, bonus);
                    play(player, Sound.ENTITY_ITEM_PICKUP, 0.5f, 1.35f);
                }
            });
        }

        if (hasRing(player, RingType.SURVEYOR) && isOre(material)) {
            long now = System.currentTimeMillis();
            if (surveyCooldowns.getOrDefault(player.getUniqueId(), 0L) <= now) {
                surveyCooldowns.put(player.getUniqueId(), now + TimeUnit.SECONDS.toMillis(25));
                Bukkit.getScheduler().runTask(this, () -> {
                    if (player.isOnline()) scanForOres(player);
                });
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCinderforgeBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        if (!hasRing(player, RingType.CINDERFORGE) || !event.isDropItems()
                || player.getGameMode() == org.bukkit.GameMode.CREATIVE
                || !player.getInventory().getItemInMainHand().getType().name().endsWith("_PICKAXE")
                || player.getInventory().getItemInMainHand().containsEnchantment(Enchantment.SILK_TOUCH)) return;
        if (!isOre(block.getType())) return;
        List<ItemStack> smelted = new ArrayList<>();
        for (ItemStack drop : block.getDrops(player.getInventory().getItemInMainHand())) {
            Material output = switch (drop.getType()) {
                case RAW_IRON -> Material.IRON_INGOT;
                case RAW_GOLD -> Material.GOLD_INGOT;
                case RAW_COPPER -> Material.COPPER_INGOT;
                default -> null;
            };
            if (output != null) smelted.add(new ItemStack(output, drop.getAmount()));
        }
        if (smelted.isEmpty()) return;
        event.setDropItems(false);
        Location location = block.getLocation().clone();
        Bukkit.getScheduler().runTask(this, () -> {
            if (!location.getBlock().getType().isAir()) return;
            for (ItemStack output : smelted) location.getWorld().dropItemNaturally(location, output);
            location.getWorld().spawnParticle(Particle.FLAME, location.clone().add(0.5, 0.5, 0.5), 8, 0.2, 0.2, 0.2, 0.01);
            play(player, Sound.BLOCK_FURNACE_FIRE_CRACKLE, 0.45f, 1.4f);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGreenhandBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (!hasRing(player, RingType.GREENHAND)) return;
        Block block = event.getBlock();
        BlockData data = block.getBlockData().clone();
        if (!(data instanceof Ageable crop) || crop.getAge() < crop.getMaximumAge()) return;
        Material produce = switch (block.getType()) {
            case WHEAT -> Material.WHEAT;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT;
            case NETHER_WART -> Material.NETHER_WART;
            case COCOA -> Material.COCOA_BEANS;
            default -> null;
        };
        if (produce == null) return;
        boolean duplicate = ThreadLocalRandom.current().nextDouble() < 0.30;
        Bukkit.getScheduler().runTask(this, () -> {
            if (!player.isOnline() || !block.getType().isAir()) return;
            ItemStack emptyHand = new ItemStack(Material.AIR);
            BlockPlaceEvent placeEvent = new BlockPlaceEvent(block, block.getState(), block.getRelative(BlockFace.DOWN),
                    emptyHand, player, true, EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(placeEvent);
            if (placeEvent.isCancelled()) return;
            crop.setAge(0);
            block.setBlockData(crop, false);
            if (duplicate) block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.35, 0.5), new ItemStack(produce));
            play(player, Sound.ITEM_CROP_PLANT, 0.45f, 1.1f);
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onWayfinderDrop(PlayerDropItemEvent event) {
        Player owner = event.getPlayer();
        ItemStack stack = event.getItemDrop().getItemStack();
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().set(wayfinderOwnerKey, PersistentDataType.STRING, owner.getUniqueId().toString());
        meta.getPersistentDataContainer().set(wayfinderNameKey, PersistentDataType.STRING, owner.getName());
        Location location = owner.getLocation();
        String snapshot = location.getWorld().getName() + "," + location.getBlockX() + "," + location.getBlockZ();
        meta.getPersistentDataContainer().set(wayfinderLocationKey, PersistentDataType.STRING, snapshot);
        stack.setItemMeta(meta);
        event.getItemDrop().setItemStack(stack);
    }

    @EventHandler(ignoreCancelled = true)
    public void onWayfinderPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player finder) || !hasRing(finder, RingType.WAYFINDER)) return;
        ItemStack stack = event.getItem().getItemStack();
        if (!stack.hasItemMeta()) return;
        var data = stack.getItemMeta().getPersistentDataContainer();
        String ownerText = data.get(wayfinderOwnerKey, PersistentDataType.STRING);
        String ownerName = data.getOrDefault(wayfinderNameKey, PersistentDataType.STRING, "a former carrier");
        String snapshot = data.get(wayfinderLocationKey, PersistentDataType.STRING);
        if (ownerText == null || snapshot == null) return;
        UUID ownerId;
        try { ownerId = UUID.fromString(ownerText); } catch (IllegalArgumentException ignored) { return; }
        if (ownerId.equals(finder.getUniqueId())) return;
        Player owner = Bukkit.getPlayer(ownerId);
        String[] parts = snapshot.split(",", 3);
        World world = parts.length == 3 ? Bukkit.getWorld(parts[0]) : null;
        int x, z;
        try {
            x = parts.length == 3 ? Integer.parseInt(parts[1]) : 0;
            z = parts.length == 3 ? Integer.parseInt(parts[2]) : 0;
        } catch (NumberFormatException ignored) { return; }
        if (owner != null) { world = owner.getWorld(); x = owner.getLocation().getBlockX(); z = owner.getLocation().getBlockZ(); }
        if (world == null) return;
        int approxX = Math.round(x / 100.0f) * 100;
        int approxZ = Math.round(z / 100.0f) * 100;
        finder.sendMessage(Component.text("Wayfinder traced " + (owner == null ? ownerName : owner.getName())
                + " to approximately " + approxX + ", " + approxZ + " in " + dimensionName(world) + ".", NamedTextColor.GREEN));
        if (owner != null && owner.getWorld().equals(finder.getWorld())) finder.setCompassTarget(owner.getLocation());
        play(finder, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.65f, 1.5f);
    }


    private ItemStack treasureDrop(Material ore) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return switch (ore) {
            case COAL_ORE, DEEPSLATE_COAL_ORE -> random.nextBoolean()
                    ? new ItemStack(Material.GOLD_INGOT, 1) : new ItemStack(Material.TORCH, 8);
            case COPPER_ORE, DEEPSLATE_COPPER_ORE -> new ItemStack(random.nextBoolean() ? Material.AMETHYST_SHARD : Material.COPPER_INGOT, random.nextInt(2, 5));
            case IRON_ORE, DEEPSLATE_IRON_ORE -> new ItemStack(random.nextBoolean() ? Material.GOLD_INGOT : Material.IRON_INGOT, random.nextInt(2, 4));
            case GOLD_ORE, DEEPSLATE_GOLD_ORE, NETHER_GOLD_ORE -> new ItemStack(random.nextBoolean() ? Material.GOLDEN_APPLE : Material.GOLD_INGOT, random.nextInt(1, 3));
            case REDSTONE_ORE, DEEPSLATE_REDSTONE_ORE -> new ItemStack(random.nextBoolean() ? Material.TNT : Material.FIREWORK_ROCKET, random.nextInt(1, 3));
            case LAPIS_ORE, DEEPSLATE_LAPIS_ORE -> new ItemStack(random.nextBoolean() ? Material.EXPERIENCE_BOTTLE : Material.ENCHANTED_BOOK, 1);
            case DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE -> new ItemStack(random.nextInt(5) == 0 ? Material.ENCHANTED_GOLDEN_APPLE : Material.ENDER_PEARL, random.nextInt(1, 3));
            case EMERALD_ORE, DEEPSLATE_EMERALD_ORE -> new ItemStack(random.nextInt(5) == 0 ? Material.EMERALD_BLOCK : Material.EMERALD, random.nextInt(2, 5));
            case NETHER_QUARTZ_ORE -> new ItemStack(random.nextBoolean() ? Material.BLAZE_ROD : Material.GLOWSTONE, random.nextInt(1, 4));
            case ANCIENT_DEBRIS -> new ItemStack(random.nextInt(6) == 0 ? Material.NETHERITE_INGOT : Material.NETHERITE_SCRAP, 1);
            default -> new ItemStack(Material.EMERALD, 1);
        };
    }

    private void scanForOres(Player player) {
        World world = player.getWorld();
        Location origin = player.getLocation();
        int ox = origin.getBlockX(), oy = origin.getBlockY(), oz = origin.getBlockZ();
        int horizontalRadius = 16, verticalRadius = 10;
        Set<Long> loadedChunks = new HashSet<>();
        for (int cx = (ox - horizontalRadius) >> 4; cx <= (ox + horizontalRadius) >> 4; cx++) {
            for (int cz = (oz - horizontalRadius) >> 4; cz <= (oz + horizontalRadius) >> 4; cz++) {
                if (world.isChunkLoaded(cx, cz)) loadedChunks.add((((long) cx) << 32) ^ (cz & 0xffffffffL));
            }
        }
        List<Block> found = new ArrayList<>();
        int maxY = world.getMaxHeight() - 1;
        int minY = world.getMinHeight();
        for (int x = ox - horizontalRadius; x <= ox + horizontalRadius; x++) {
            for (int z = oz - horizontalRadius; z <= oz + horizontalRadius; z++) {
                long chunkKey = (((long) (x >> 4)) << 32) ^ ((z >> 4) & 0xffffffffL);
                if (!loadedChunks.contains(chunkKey)) continue;
                for (int y = Math.max(minY, oy - verticalRadius); y <= Math.min(maxY, oy + verticalRadius); y++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (isOre(block.getType())) found.add(block);
                }
            }
        }
        found.sort(Comparator.comparingDouble(block -> block.getLocation().distanceSquared(origin)));
        player.sendMessage(Component.text("Surveyor's Echo detected nearby ores:", NamedTextColor.AQUA));
        for (Block ore : found.stream().limit(5).toList()) {
            Location location = ore.getLocation();
            player.sendMessage(Component.text(ore.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ')
                    + " at " + location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ(), NamedTextColor.GRAY));
            world.spawnParticle(Particle.END_ROD, location.clone().add(0.5, 0.5, 0.5), 8, 0.25, 0.25, 0.25, 0.01);
        }
        if (found.isEmpty()) player.sendMessage(Component.text("No ores found within 16 blocks.", NamedTextColor.GRAY));
        play(player, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.2f);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlastcoreHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player target) || !(event.getDamager() instanceof Player attacker)
                || !hasRing(attacker, RingType.BLASTCORE)) return;
        UUID uuid = attacker.getUniqueId();
        long now = System.currentTimeMillis();
        if (blastcoreCooldowns.getOrDefault(uuid, 0L) > now || ThreadLocalRandom.current().nextDouble() >= 0.2) return;
        blastcoreCooldowns.put(uuid, now + TimeUnit.SECONDS.toMillis(14));
        blastWave(attacker, target);
    }

    private void blastWave(Player attacker, Player target) {
        Location center = target.getLocation().clone();
        World world = target.getWorld();
        world.spawnParticle(Particle.EXPLOSION, center, 1);
        world.spawnParticle(Particle.FLAME, center, 28, 1.2, 0.6, 1.2, 0.08);
        world.createExplosion(center, 2.0f, false, true, attacker);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.25f);
        for (Player nearby : world.getPlayers()) {
            if (nearby.equals(attacker) || nearby.getLocation().distanceSquared(center) > 25) continue;
            org.bukkit.util.Vector away = nearby.getLocation().toVector().subtract(center.toVector());
            if (away.lengthSquared() < 0.1) away = attacker.getLocation().getDirection();
            nearby.setVelocity(away.normalize().multiply(1.15).setY(0.42));
        }
        attacker.sendMessage(Component.text("Blastcore Ring detonated.", NamedTextColor.RED));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTntLauncherHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Arrow projectile)
                || !(projectile.getShooter() instanceof Player shooter)
                || !(event.getHitEntity() instanceof Player)) return;
        if (!hasRing(shooter, RingType.TNT_LAUNCHER)) return;
        UUID uuid = shooter.getUniqueId();
        long now = System.currentTimeMillis();
        if (launcherCooldowns.getOrDefault(uuid, 0L) > now || ThreadLocalRandom.current().nextDouble() >= 0.2) return;
        launcherCooldowns.put(uuid, now + TimeUnit.SECONDS.toMillis(16));
        Location center = projectile.getLocation().clone();
        World world = projectile.getWorld();
        world.spawnParticle(Particle.EXPLOSION, center, 1);
        world.spawnParticle(Particle.FLAME, center, 36, 1.3, 0.7, 1.3, 0.1);
        world.createExplosion(center, 2.5f, false, true, shooter);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 0.9f);
        for (Player nearby : world.getPlayers()) {
            double distanceSquared = nearby.getLocation().distanceSquared(center);
            if (nearby.equals(shooter) || distanceSquared > 20.25) continue;
            if (nearby != event.getHitEntity()) nearby.damage(4.0, projectile);
            org.bukkit.util.Vector away = nearby.getLocation().toVector().subtract(center.toVector());
            if (away.lengthSquared() < 0.1) away = shooter.getLocation().getDirection();
            nearby.setVelocity(away.normalize().multiply(0.9).setY(0.32));
        }
        shooter.sendMessage(Component.text("TNT Launcher Ring detonated.", NamedTextColor.RED));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSoulReaperHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player) || !(event.getDamager() instanceof Player attacker)
                || !hasRing(attacker, RingType.SOUL_REAPER) || event.getFinalDamage() <= 0) return;
        if (ThreadLocalRandom.current().nextDouble() >= 0.25) return;
        double healing = Math.min(8.0, event.getFinalDamage() * 0.5);
        Bukkit.getScheduler().runTask(this, () -> {
            if (!attacker.isOnline() || attacker.isDead()) return;
            double maxHealth = attacker.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
            attacker.setHealth(Math.min(maxHealth, attacker.getHealth() + healing));
            attacker.getWorld().spawnParticle(Particle.SOUL, attacker.getLocation().add(0, 1, 0), 14, 0.35, 0.45, 0.35, 0.03);
            play(attacker, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 0.7f);
            attacker.sendMessage(Component.text("Soul Reaper siphoned " + String.format(Locale.ROOT, "%.1f", healing) + " health.", NamedTextColor.DARK_PURPLE));
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onRiftHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player target) || !(event.getDamager() instanceof Player attacker)
                || !hasRing(attacker, RingType.RIFT)) return;
        UUID uuid = attacker.getUniqueId();
        long now = System.currentTimeMillis();
        if (riftCooldowns.getOrDefault(uuid, 0L) > now || ThreadLocalRandom.current().nextDouble() >= 0.15) return;
        riftCooldowns.put(uuid, now + TimeUnit.SECONDS.toMillis(18));
        event.setDamage(event.getDamage() + 3.0);
        target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, 40, 1, true, true, true));
        target.getWorld().spawnParticle(Particle.PORTAL, target.getLocation().clone().add(0, 1, 0), 28, 0.45, 0.7, 0.45, 0.12);
        target.getWorld().playSound(target.getLocation(), Sound.ENTITY_ENDERMAN_HURT, 0.7f, 0.65f);
        attacker.sendMessage(Component.text("Rift Rend: the hit tore through space for bonus damage.", NamedTextColor.LIGHT_PURPLE));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGravitonHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player target) || !(event.getDamager() instanceof Player attacker)) return;
        if (!hasRing(attacker, RingType.GRAVITON)) return;
        UUID uuid = attacker.getUniqueId();
        long now = System.currentTimeMillis();
        if (gravitonCooldowns.getOrDefault(uuid, 0L) > now || ThreadLocalRandom.current().nextDouble() >= 0.25) return;
        gravitonCooldowns.put(uuid, now + TimeUnit.SECONDS.toMillis(12));
        createGravityWell(attacker, target);
    }

    private void createGravityWell(Player attacker, Player target) {
        World world = attacker.getWorld();
        Location centerLocation = attacker.getLocation().clone();
        List<Player> affected = world.getPlayers().stream()
                .filter(player -> !player.equals(attacker))
                .filter(player -> player.getLocation().distanceSquared(centerLocation) <= 64)
                .toList();
        attacker.sendMessage(Component.text("Graviton Ring triggered.", NamedTextColor.DARK_PURPLE));
        play(target, Sound.BLOCK_BEACON_POWER_SELECT, 0.65f, 0.7f);
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(this, new Runnable() {
            private int pulses = 0;
            @Override public void run() {
                if (pulses++ >= 8) { task[0].cancel(); return; }
                world.spawnParticle(Particle.PORTAL, centerLocation, 28, 0.7, 0.8, 0.7, 0.12);
                for (Player player : affected) {
                    if (!player.isOnline() || player.getWorld() != world || player.getLocation().distanceSquared(centerLocation) > 100) continue;
                    org.bukkit.util.Vector pull = centerLocation.toVector().subtract(player.getLocation().toVector());
                    if (pull.lengthSquared() < 0.25) continue;
                    player.setVelocity(pull.normalize().multiply(0.38).setY(0.12));
                }
            }
        }, 0L, 3L);
    }

    private void saveHomes() {
        if (homesYaml == null) return;
        homesYaml.set("players", null);
        homes.forEach((uuid, playerHomes) -> playerHomes.forEach((key, home) -> {
            String path = "players." + uuid + "." + key;
            homesYaml.set(path + ".name", home.name);
            homesYaml.set(path + ".world", home.location.getWorld().getName());
            homesYaml.set(path + ".x", home.location.getX());
            homesYaml.set(path + ".y", home.location.getY());
            homesYaml.set(path + ".z", home.location.getZ());
            homesYaml.set(path + ".yaw", home.location.getYaw());
            homesYaml.set(path + ".pitch", home.location.getPitch());
        }));
        try {
            homesYaml.save(homesFile);
        } catch (IOException exception) {
            getLogger().severe("Could not save homes: " + exception.getMessage());
        }
    }

    private void loadFeaturePreferences() {
        loadUuidSet(getConfig().getStringList("veinminer.enabled-players"), veinminerEnabled);
        loadUuidSet(getConfig().getStringList("treechopper.enabled-players"), treechopperEnabled);
        loadUuidSet(getConfig().getStringList("nightvision.enabled-players"), nightVisionEnabled);
    }

    private void loadUuidSet(List<String> values, Set<UUID> destination) {
        for (String value : values) {
            try {
                destination.add(UUID.fromString(value));
            } catch (IllegalArgumentException ignored) {
                getLogger().warning("Ignoring invalid feature preference UUID: " + value);
            }
        }
    }

    private void saveFeaturePreferences() {
        getConfig().set("veinminer.enabled-players", veinminerEnabled.stream().map(UUID::toString).sorted().toList());
        getConfig().set("treechopper.enabled-players", treechopperEnabled.stream().map(UUID::toString).sorted().toList());
        getConfig().set("nightvision.enabled-players", nightVisionEnabled.stream().map(UUID::toString).sorted().toList());
        saveConfig();
    }

    private void toggleFeature(Player player, String[] args, boolean veinminer) {
        if (args.length > 1 || (args.length == 1 && !args[0].equalsIgnoreCase("on") && !args[0].equalsIgnoreCase("off"))) {
            player.sendMessage(Component.text("Usage: /" + (veinminer ? "veinminer" : "treechopper") + " [on|off]", NamedTextColor.RED));
            return;
        }
        Set<UUID> enabled = veinminer ? veinminerEnabled : treechopperEnabled;
        UUID uuid = player.getUniqueId();
        boolean turnOn = args.length == 0 ? !enabled.contains(uuid) : args[0].equalsIgnoreCase("on");
        if (turnOn) enabled.add(uuid); else enabled.remove(uuid);
        saveFeaturePreferences();
        String feature = veinminer ? "Veinminer" : "Tree chopper";
        player.sendMessage(Component.text(feature + (turnOn ? " enabled." : " disabled."), turnOn ? NamedTextColor.GREEN : NamedTextColor.YELLOW));
        play(player, turnOn ? Sound.BLOCK_NOTE_BLOCK_CHIME : Sound.BLOCK_NOTE_BLOCK_BASS, 0.55f, turnOn ? 1.2f : 0.8f);
    }

    private void toggleNightVision(Player player, String[] args) {
        if (args.length > 1 || (args.length == 1 && !args[0].equalsIgnoreCase("on") && !args[0].equalsIgnoreCase("off"))) {
            player.sendMessage(Component.text("Usage: /nv [on|off]", NamedTextColor.RED));
            return;
        }
        UUID uuid = player.getUniqueId();
        boolean turnOn = args.length == 0 ? !nightVisionEnabled.contains(uuid) : args[0].equalsIgnoreCase("on");
        if (turnOn) {
            nightVisionEnabled.add(uuid);
            applyNightVision(player);
        } else {
            nightVisionEnabled.remove(uuid);
            player.removePotionEffect(org.bukkit.potion.PotionEffectType.NIGHT_VISION);
        }
        saveFeaturePreferences();
        player.sendMessage(Component.text("Night vision " + (turnOn ? "enabled." : "disabled."), turnOn ? NamedTextColor.GREEN : NamedTextColor.YELLOW));
    }

    private void applyNightVision(Player player) {
        if (!nightVisionEnabled.contains(player.getUniqueId())) return;
        player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.NIGHT_VISION,
                24_000, 0, true, false, false), true);
    }

    private void refreshNightVisionPlayers() {
        for (UUID uuid : nightVisionEnabled) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) continue;
            org.bukkit.potion.PotionEffect effect = player.getPotionEffect(org.bukkit.potion.PotionEffectType.NIGHT_VISION);
            if (effect == null || effect.getDuration() <= 6_000) applyNightVision(player);
        }
    }

    @EventHandler
    public void onNightVisionJoin(PlayerJoinEvent event) {
        applyNightVision(event.getPlayer());
    }

    @EventHandler
    public void onNightVisionRespawn(PlayerRespawnEvent event) {
        Bukkit.getScheduler().runTask(this, () -> applyNightVision(event.getPlayer()));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if (cmd.equals("coren")) return corenCommand(sender, args);
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        switch (cmd) {
            case "home" -> {
                if (args.length == 0) openHomes(player);
                else teleportHome(player, args[0]);
            }
            case "sethome" -> setHome(player, args);
            case "delhome" -> deleteHome(player, args);
            case "tpa" -> createRequest(player, args, false);
            case "tpahere" -> createRequest(player, args, true);
            case "tpaccept" -> acceptCommand(player, args);
            case "tpdeny" -> denyCommand(player, args);
            case "veinminer" -> toggleFeature(player, args, true);
            case "treechopper" -> toggleFeature(player, args, false);
            case "nv" -> toggleNightVision(player, args);
            default -> player.sendMessage(Component.text("Unknown Coren command.", NamedTextColor.RED));
        }
        return true;
    }

    private boolean corenCommand(CommandSender sender, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("update")) {
            if (!sender.hasPermission("coren.admin")) {
                sender.sendMessage(Component.text("You do not have permission.", NamedTextColor.RED));
                return true;
            }
            if (args.length > 1) {
                sender.sendMessage(Component.text("Usage: /coren update", NamedTextColor.RED));
                return true;
            }
            int stagedBuild = getConfig().getInt("updates.last-staged-build", 0);
            Bukkit.getScheduler().runTaskAsynchronously(this, () -> autoUpdater.checkAndStage(stagedBuild, sender));
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("rings")) {
            if (!sender.hasPermission("coren.admin")) {
                sender.sendMessage(Component.text("You do not have permission.", NamedTextColor.RED));
                return true;
            }
            String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "check";
            World world = args.length > 2 ? Bukkit.getWorld(args[2]) : (sender instanceof Player p ? p.getWorld() : Bukkit.getWorlds().getFirst());
            if (!action.equals("check") && !action.equals("repair")) {
                sender.sendMessage(Component.text("Usage: /coren rings [check|repair] [world]", NamedTextColor.RED));
                return true;
            }
            if (world == null) {
                sender.sendMessage(Component.text("Unknown world. Usage: /coren rings [check|repair] [world]", NamedTextColor.RED));
                return true;
            }
            checkRingDistribution(sender, world, action.equals("repair"));
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("coren.admin")) {
                sender.sendMessage(Component.text("You do not have permission.", NamedTextColor.RED));
                return true;
            }
            homes.clear();
            loadHomes();
            sender.sendMessage(Component.text("Coren homes reloaded.", NamedTextColor.GREEN));
            return true;
        }
        sender.sendMessage(Component.text("Coren: homes, teleport requests, combat protection, veinminer, tree chopper, and ten rings.", NamedTextColor.AQUA));
        sender.sendMessage(Component.text("Admins: /coren rings [check|repair] [world], /coren update", NamedTextColor.GRAY));
        if (sender instanceof Player player) {
            long left = combatRemaining(player.getUniqueId());
            player.sendMessage(left > 0
                    ? Component.text("Combat tag: " + left + "s remaining. Say 'mb all' to clear your tag.", NamedTextColor.RED)
                    : Component.text("You are not combat tagged.", NamedTextColor.GREEN));
        }
        return true;
    }

    private void checkRingDistribution(CommandSender sender, World world, boolean repair) {
        if (ringScanInProgress) {
            sender.sendMessage(Component.text("A ring distribution scan or repair is already running.", NamedTextColor.YELLOW));
            return;
        }
        ringScanInProgress = true;
        double diameter = world.getWorldBorder().getSize();
        double centerX = world.getWorldBorder().getCenter().getX();
        double centerZ = world.getWorldBorder().getCenter().getZ();
        int target = Math.max(12, Math.min(48, (int) Math.ceil(diameter / 500_000.0)));
        java.nio.file.Path regionDirectory = world.getWorldFolder().toPath().resolve("region");
        sender.sendMessage(Component.text("Scanning saved/generated chunks inside " + world.getName()
                + "'s world border. This runs off-thread and does not force-load chunks.", NamedTextColor.AQUA));
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            RegionRingScanner.Result scan;
            try {
                scan = RegionRingScanner.scan(regionDirectory, centerX, centerZ, diameter);
            } catch (Exception exception) {
                getLogger().warning("Ring border scan failed for " + world.getName() + ": " + exception.getMessage());
                Bukkit.getScheduler().runTask(this, () -> {
                    ringScanInProgress = false;
                    sender.sendMessage(Component.text("Ring scan failed while reading region files: " + exception.getMessage(), NamedTextColor.RED));
                });
                return;
            }
            Bukkit.getScheduler().runTask(this, () -> finishRingScan(sender, world, repair, target, diameter,
                    centerX, centerZ, scan));
        });
    }

    private void finishRingScan(CommandSender sender, World world, boolean repair, int target, double diameter,
                                double centerX, double centerZ, RegionRingScanner.Result scan) {
        int count = scan.rings();
        List<RegionRingScanner.ContainerLocation> candidates = new ArrayList<>(scan.containers());
        for (org.bukkit.Chunk chunk : world.getLoadedChunks()) {
            double chunkX = chunk.getX() * 16.0 + 8;
            double chunkZ = chunk.getZ() * 16.0 + 8;
            if (Math.abs(chunkX - centerX) > diameter / 2.0 + 8 || Math.abs(chunkZ - centerZ) > diameter / 2.0 + 8) continue;
            long key = RegionRingScanner.chunkKey(chunk.getX(), chunk.getZ());
            count -= scan.ringCountByChunk().getOrDefault(key, 0);
            count += countRingsInChunk(chunk);
            for (BlockState state : chunk.getTileEntities()) {
                if (!(state instanceof org.bukkit.block.Container container) || !isRingContainer(state.getType())) continue;
                if (container instanceof org.bukkit.loot.Lootable lootable && lootable.getLootTable() != null) continue;
                candidates.add(new RegionRingScanner.ContainerLocation(state.getX(), state.getY(), state.getZ()));
            }
        }
        if (count < 0) count = 0;
        String status = count >= target ? "meets target" : "below target";
        long chunksPerSide = (long) Math.ceil(diameter / 16.0);
        long possibleChunkColumns = chunksPerSide * chunksPerSide;
        sender.sendMessage(Component.text("Ring distribution in " + world.getName() + ": " + count + "/" + target
                + " rings (" + status + ").", count >= target ? NamedTextColor.GREEN : NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("Parsed " + scan.chunksScanned() + " of " + scan.chunksFound()
                + " saved chunk records in the border; the border covers about "
                + String.format(Locale.ROOT, "%,d", possibleChunkColumns) + " possible chunk columns.", NamedTextColor.GRAY));
        if (scan.unreadableChunks() > 0) {
            sender.sendMessage(Component.text("Could not read " + scan.unreadableChunks() + " saved chunk record(s); check the server log/region files.", NamedTextColor.YELLOW));
        }
        if (!repair) {
            ringScanInProgress = false;
            sender.sendMessage(Component.text("Border diameter target scales from 12 to 48 rings. Loaded chunks are reconciled against live inventories.", NamedTextColor.GRAY));
            return;
        }
        if (count >= target) {
            ringScanInProgress = false;
            sender.sendMessage(Component.text("No repair needed.", NamedTextColor.GREEN));
            return;
        }
        startRingRepair(sender, world, candidates, count, target);
    }

    private int countRingsInChunk(org.bukkit.Chunk chunk) {
        int count = 0;
        Set<Inventory> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (BlockState state : chunk.getTileEntities()) {
            if (!(state instanceof org.bukkit.block.Container container)) continue;
            if (container instanceof org.bukkit.loot.Lootable lootable && lootable.getLootTable() != null) continue;
            Inventory inventory = container.getInventory();
            if (!seen.add(inventory)) continue;
            for (ItemStack stack : inventory.getContents()) count += ringStackCount(stack);
        }
        for (Entity entity : chunk.getEntities()) {
            if (entity instanceof org.bukkit.entity.Item dropped) count += ringStackCount(dropped.getItemStack());
        }
        return count;
    }

    private int ringStackCount(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) return 0;
        String id = stack.getItemMeta().getPersistentDataContainer().get(ringTypeKey, PersistentDataType.STRING);
        if (id == null) return 0;
        for (RingType type : RingType.values()) if (type.id.equals(id)) return stack.getAmount();
        return 0;
    }

    private boolean isRingContainer(Material material) {
        return material == Material.CHEST || material == Material.TRAPPED_CHEST || material == Material.BARREL;
    }

    private void startRingRepair(CommandSender sender, World world, List<RegionRingScanner.ContainerLocation> candidates,
                                 int count, int target) {
        java.util.Collections.shuffle(candidates);
        int deficit = target - count;
        int[] index = {0};
        int[] added = {0};
        Set<RegionRingScanner.ContainerLocation> attemptedBlocks = new HashSet<>();
        Set<Inventory> modifiedInventories = Collections.newSetFromMap(new IdentityHashMap<>());
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(this, () -> {
            int attemptsThisTick = 0;
            while (index[0] < candidates.size() && added[0] < deficit && attemptsThisTick++ < 8) {
                RegionRingScanner.ContainerLocation candidate = candidates.get(index[0]++);
                if (!attemptedBlocks.add(candidate)) continue;
                int chunkX = candidate.x() >> 4, chunkZ = candidate.z() >> 4;
                boolean wasLoaded = world.isChunkLoaded(chunkX, chunkZ);
                if (!wasLoaded && !world.loadChunk(chunkX, chunkZ, false)) continue;
                Block block = world.getBlockAt(candidate.x(), candidate.y(), candidate.z());
                BlockState state = block.getState();
                if (!(state instanceof org.bukkit.block.Container container) || !isRingContainer(state.getType())
                        || (container instanceof org.bukkit.loot.Lootable lootable && lootable.getLootTable() != null)) {
                    if (!wasLoaded) world.unloadChunkRequest(chunkX, chunkZ);
                    continue;
                }
                Inventory inventory = container.getInventory();
                if (modifiedInventories.add(inventory)) {
                    int empty = inventory.firstEmpty();
                    if (empty >= 0) {
                        inventory.setItem(empty, createRing(RingType.values()[(count + added[0]) % RingType.values().length]));
                        container.update(true, false);
                        added[0]++;
                    }
                }
                if (!wasLoaded) world.unloadChunkRequest(chunkX, chunkZ);
            }
            if (index[0] >= candidates.size() || added[0] >= deficit) {
                task[0].cancel();
                ringRepairTask = null;
                ringScanInProgress = false;
                int finalCount = count + added[0];
                sender.sendMessage(Component.text("Ring repair added " + added[0] + " rings; distribution is now "
                        + finalCount + "/" + target + (finalCount < target ? " (more eligible chests are needed)." : "."),
                        finalCount >= target ? NamedTextColor.GREEN : NamedTextColor.YELLOW));
            }
        }, 1L, 1L);
        ringRepairTask = task[0];
    }

    private void setHome(Player player, String[] args) {
        if (args.length != 1 || !validHomeName(args[0])) {
            player.sendMessage(Component.text("Usage: /sethome <name> (1-16 letters, numbers, _ or -)", NamedTextColor.RED));
            return;
        }
        String key = args[0].toLowerCase(Locale.ROOT);
        LinkedHashMap<String, Home> playerHomes = homes.computeIfAbsent(player.getUniqueId(), ignored -> new LinkedHashMap<>());
        if (!playerHomes.containsKey(key) && playerHomes.size() >= (player.hasPermission("coren.homes.unlimited") ? Integer.MAX_VALUE : HOME_LIMIT)) {
            player.sendMessage(Component.text("You already have five homes. Delete one before adding another.", NamedTextColor.RED));
            return;
        }
        playerHomes.put(key, new Home(args[0], player.getLocation().clone()));
        saveHomes();
        player.sendMessage(Component.text("Home '" + args[0] + "' saved.", NamedTextColor.GREEN));
        play(player, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.3f);
    }

    private void deleteHome(Player player, String[] args) {
        if (args.length != 1) {
            player.sendMessage(Component.text("Usage: /delhome <name>", NamedTextColor.RED));
            return;
        }
        LinkedHashMap<String, Home> playerHomes = homes.get(player.getUniqueId());
        String key = args[0].toLowerCase(Locale.ROOT);
        if (playerHomes == null || playerHomes.remove(key) == null) {
            player.sendMessage(Component.text("You don't have a home named '" + args[0] + "'.", NamedTextColor.RED));
            return;
        }
        if (playerHomes.isEmpty()) homes.remove(player.getUniqueId());
        saveHomes();
        player.sendMessage(Component.text("Home '" + args[0] + "' deleted.", NamedTextColor.GREEN));
        play(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.55f, 1.1f);
    }

    private boolean validHomeName(String name) {
        return name.length() >= 1 && name.length() <= 16 && name.matches("[A-Za-z0-9_-]+");
    }

    private void teleportHome(Player player, String name) {
        Home home = getHome(player.getUniqueId(), name);
        if (home == null) {
            player.sendMessage(Component.text("No home named '" + name + "'. Use /homes to see your homes.", NamedTextColor.RED));
            return;
        }
        beginWarmup(player, home.location, "home '" + home.name + "'");
    }

    private Home getHome(UUID owner, String name) {
        Map<String, Home> playerHomes = homes.get(owner);
        return playerHomes == null ? null : playerHomes.get(name.toLowerCase(Locale.ROOT));
    }

    private void openHomes(Player player) {
        HomesHolder holder = new HomesHolder(player.getUniqueId());
        Inventory inventory = Bukkit.createInventory(holder, 27, Component.text("Your Homes", NamedTextColor.AQUA));
        frame(inventory, Material.BLACK_STAINED_GLASS_PANE);
        LinkedHashMap<String, Home> playerHomes = homes.get(player.getUniqueId());
        List<Home> saved = playerHomes == null ? List.of() : new ArrayList<>(playerHomes.values());
        for (int i = 0; i < HOME_SLOTS.length; i++) {
            Home home = i < saved.size() ? saved.get(i) : null;
            if (home == null) {
                inventory.setItem(HOME_SLOTS[i], item(Material.GRAY_BED, "Open slot " + (i + 1), NamedTextColor.GRAY,
                        "Not claimed yet", "Use /sethome <name> to save a spot"));
            } else {
                holder.slotHomes.put(HOME_SLOTS[i], home.name);
                inventory.setItem(HOME_SLOTS[i], item(Material.BLUE_BED, home.name, NamedTextColor.AQUA,
                        "Saved destination", locationLabel(home.location), "Click to manage this home"));
            }
        }
        player.openInventory(inventory);
        play(player, Sound.BLOCK_CHEST_OPEN, 0.65f, 1.15f);
    }

    private void openHomeDetails(Player player, String name) {
        Home home = getHome(player.getUniqueId(), name);
        if (home == null) { openHomes(player); return; }
        Inventory inventory = Bukkit.createInventory(new HomeHolder(player.getUniqueId(), name), 27,
                Component.text(home.name, NamedTextColor.AQUA));
        frame(inventory, Material.BLACK_STAINED_GLASS_PANE);
        inventory.setItem(4, item(Material.BLUE_BED, home.name, NamedTextColor.AQUA,
                locationLabel(home.location), "Choose an action below"));
        inventory.setItem(11, item(Material.ENDER_PEARL, "Teleport", NamedTextColor.GREEN,
                "Begin a 5-second warmup", "Stay still until the chime"));
        inventory.setItem(13, item(Material.NAME_TAG, "Rename home", NamedTextColor.YELLOW,
                "Choose a new name", "You will enter it in chat"));
        inventory.setItem(15, item(Material.BARRIER, "Delete home", NamedTextColor.RED,
                "Permanently remove this destination"));
        inventory.setItem(22, item(Material.ARROW, "Back to homes", NamedTextColor.GRAY, "Return to your home slots"));
        player.openInventory(inventory);
        play(player, Sound.UI_BUTTON_CLICK, 0.55f, 1.15f);
    }

    private void openDeleteConfirm(Player player, String name) {
        Inventory inventory = Bukkit.createInventory(new ConfirmHolder(player.getUniqueId(), name), 27,
                Component.text("DELETE HOME?", NamedTextColor.RED));
        frame(inventory, Material.RED_STAINED_GLASS_PANE);
        inventory.setItem(13, item(Material.BLUE_BED, name, NamedTextColor.AQUA,
                "This action cannot be undone"));
        inventory.setItem(11, item(Material.LIME_STAINED_GLASS_PANE, "Confirm delete", NamedTextColor.GREEN,
                "Remove this home permanently"));
        inventory.setItem(15, item(Material.RED_STAINED_GLASS_PANE, "Keep home", NamedTextColor.RED,
                "Go back without deleting"));
        player.openInventory(inventory);
        play(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.55f, 0.75f);
    }

    private void requestHomeRename(Player player, String oldName) {
        player.closeInventory();
        renamePrompts.put(player.getUniqueId(), oldName);
        player.sendMessage(Component.text("Type a new home name in chat, or type 'cancel'.", NamedTextColor.YELLOW));
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String message = event.getMessage().trim();
        String oldName = renamePrompts.remove(player.getUniqueId());
        if (oldName != null) {
            event.setCancelled(true);
            Bukkit.getScheduler().runTask(this, () -> {
                if (message.equalsIgnoreCase("cancel")) {
                    player.sendMessage(Component.text("Rename cancelled.", NamedTextColor.GRAY));
                    return;
                }
                if (!validHomeName(message)) {
                    player.sendMessage(Component.text("Invalid name. Use 1-16 letters, numbers, _ or -. Open the home menu and try again.", NamedTextColor.RED));
                    return;
                }
                LinkedHashMap<String, Home> playerHomes = homes.get(player.getUniqueId());
                Home home = playerHomes == null ? null : playerHomes.remove(oldName.toLowerCase(Locale.ROOT));
                if (home == null) {
                    player.sendMessage(Component.text("That home no longer exists.", NamedTextColor.RED));
                    return;
                }
                String newKey = message.toLowerCase(Locale.ROOT);
                if (!newKey.equals(oldName.toLowerCase(Locale.ROOT)) && playerHomes.containsKey(newKey)) {
                    playerHomes.put(oldName.toLowerCase(Locale.ROOT), home);
                    player.sendMessage(Component.text("You already have a home with that name.", NamedTextColor.RED));
                    return;
                }
                playerHomes.put(newKey, new Home(message, home.location));
                saveHomes();
                player.sendMessage(Component.text("Home renamed to '" + message + "'.", NamedTextColor.GREEN));
                play(player, Sound.BLOCK_ANVIL_USE, 0.45f, 1.6f);
            });
            return;
        }
        if (message.equalsIgnoreCase("mb all")) {
            Bukkit.getScheduler().runTask(this, () -> {
                if (combatUntil.remove(player.getUniqueId()) != null) {
                    player.sendMessage(Component.text("Your combat tag has been cleared.", NamedTextColor.GREEN));
                    player.sendActionBar(Component.text("Combat tag cleared", NamedTextColor.GREEN));
                    player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().clone().add(0, 1, 0), 12, 0.4, 0.55, 0.4, 0.02);
                    play(player, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.35f);
                }
            });
        }
    }

    private void createRequest(Player requester, String[] args, boolean here) {
        if (args.length != 1) {
            requester.sendMessage(Component.text("Usage: /" + (here ? "tpahere" : "tpa") + " <player>", NamedTextColor.RED));
            return;
        }
        Player target = findOnlinePlayer(args[0]);
        if (target == null) {
            requester.sendMessage(Component.text("That player is not online.", NamedTextColor.RED));
            return;
        }
        if (target.equals(requester)) {
            requester.sendMessage(Component.text("You can't send a teleport request to yourself.", NamedTextColor.RED));
            return;
        }
        if (combatRemaining(requester.getUniqueId()) > 0 && !requester.hasPermission("coren.admin")) {
            sendCombatDenied(requester);
            return;
        }
        Request previous = incoming.get(target.getUniqueId());
        if (previous != null && previous.requester.equals(requester.getUniqueId())) {
            requester.sendMessage(Component.text("You already have a pending request with that player.", NamedTextColor.YELLOW));
            return;
        }
        if (previous != null) {
            requester.sendMessage(Component.text(target.getName() + " already has a pending request. Try again shortly.", NamedTextColor.RED));
            return;
        }
        Request request = new Request(requester.getUniqueId(), target.getUniqueId(), here, System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(60));
        incoming.put(target.getUniqueId(), request);
        requester.sendMessage(Component.text((here ? "Teleport-here request sent to " : "Teleport request sent to ") + target.getName() + ".", NamedTextColor.GREEN));
        target.sendMessage(Component.text(requester.getName() + (here ? " wants you to teleport to them." : " wants to teleport to you."), NamedTextColor.AQUA));
        target.sendMessage(Component.text("Use /tpaccept to open the request menu, or /tpdeny to decline. Expires in 30 seconds.", NamedTextColor.GRAY));
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (incoming.get(target.getUniqueId()) == request) {
                incoming.remove(target.getUniqueId());
                if (target.isOnline()) target.sendMessage(Component.text("Teleport request expired.", NamedTextColor.GRAY));
                Player onlineRequester = Bukkit.getPlayer(requester.getUniqueId());
                if (onlineRequester != null) onlineRequester.sendMessage(Component.text("Your teleport request expired.", NamedTextColor.GRAY));
            }
        }, REQUEST_TICKS);
    }

    private Player findOnlinePlayer(String name) {
        for (Player player : Bukkit.getOnlinePlayers()) if (player.getName().equalsIgnoreCase(name)) return player;
        for (Player player : Bukkit.getOnlinePlayers()) if (player.getName().toLowerCase(Locale.ROOT).startsWith(name.toLowerCase(Locale.ROOT))) return player;
        return null;
    }

    private void acceptCommand(Player player, String[] args) {
        Request request = incoming.get(player.getUniqueId());
        if (args.length > 1) {
            player.sendMessage(Component.text("Usage: /tpaccept [player]", NamedTextColor.RED));
            return;
        }
        if (request == null || (args.length == 1 && !requesterMatches(request, args[0]))) {
            player.sendMessage(Component.text("You have no matching teleport requests.", NamedTextColor.RED));
            return;
        }
        if (args.length == 0) { openRequest(player, request); return; }
        acceptRequest(player, request);
    }

    private boolean requesterMatches(Request request, String name) {
        Player requester = Bukkit.getPlayer(request.requester);
        return requester != null && requester.getName().equalsIgnoreCase(name);
    }

    private void denyCommand(Player player, String[] args) {
        if (args.length > 1) {
            player.sendMessage(Component.text("Usage: /tpdeny [player]", NamedTextColor.RED));
            return;
        }
        Request request = incoming.get(player.getUniqueId());
        if (request == null || (args.length == 1 && !requesterMatches(request, args[0]))) {
            player.sendMessage(Component.text("You have no matching teleport requests.", NamedTextColor.RED));
            return;
        }
        denyRequest(player, request);
    }

    private void openRequest(Player receiver, Request request) {
        Player requester = Bukkit.getPlayer(request.requester);
        if (requester == null) {
            incoming.remove(receiver.getUniqueId());
            receiver.sendMessage(Component.text("That player is no longer online.", NamedTextColor.RED));
            return;
        }
        Inventory inventory = Bukkit.createInventory(new RequestHolder(receiver.getUniqueId(), request), 27,
                Component.text("Teleport Request", NamedTextColor.AQUA));
        frame(inventory, Material.BLACK_STAINED_GLASS_PANE);
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta skull = (SkullMeta) head.getItemMeta();
        skull.setOwningPlayer(requester);
        skull.displayName(Component.text(requester.getName(), NamedTextColor.GOLD));
        skull.lore(List.of(Component.text(request.here ? "Wants you to teleport to them" : "Wants to teleport to you", NamedTextColor.GRAY),
                Component.text("Dimension: " + dimensionName(requester.getWorld()), NamedTextColor.DARK_GRAY),
                Component.text("Use the buttons to accept or deny", NamedTextColor.GRAY)));
        head.setItemMeta(skull);
        inventory.setItem(13, head);
        inventory.setItem(11, item(Material.LIME_STAINED_GLASS_PANE, "Accept request", NamedTextColor.GREEN,
                "Allow this teleport", "The traveler has a 5-second warmup"));
        inventory.setItem(15, item(Material.RED_STAINED_GLASS_PANE, "Deny request", NamedTextColor.RED,
                "Decline this teleport"));
        receiver.openInventory(inventory);
        play(receiver, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.35f);
    }

    private void acceptRequest(Player receiver, Request request) {
        if (incoming.get(receiver.getUniqueId()) != request) return;
        Player requester = Bukkit.getPlayer(request.requester);
        incoming.remove(receiver.getUniqueId());
        receiver.closeInventory();
        if (requester == null) {
            receiver.sendMessage(Component.text("That player is no longer online.", NamedTextColor.RED));
            return;
        }
        if (combatRemaining(receiver.getUniqueId()) > 0 && !receiver.hasPermission("coren.admin")) {
            sendCombatDenied(receiver);
            requester.sendMessage(Component.text("The request was accepted, but the receiver is combat tagged.", NamedTextColor.RED));
            return;
        }
        if (combatRemaining(requester.getUniqueId()) > 0 && !requester.hasPermission("coren.admin")) {
            sendCombatDenied(requester);
            receiver.sendMessage(Component.text("The requester is combat tagged; teleport cancelled.", NamedTextColor.RED));
            return;
        }
        Player traveler = request.here ? receiver : requester;
        Player destination = request.here ? requester : receiver;
        receiver.sendMessage(Component.text("Teleport request accepted.", NamedTextColor.GREEN));
        requester.sendMessage(Component.text("Teleport request accepted.", NamedTextColor.GREEN));
        beginWarmup(traveler, destination.getLocation().clone(), "to " + destination.getName());
    }

    private void denyRequest(Player receiver, Request request) {
        if (incoming.get(receiver.getUniqueId()) != request) return;
        incoming.remove(receiver.getUniqueId());
        receiver.closeInventory();
        receiver.sendMessage(Component.text("Teleport request denied.", NamedTextColor.RED));
        Player requester = Bukkit.getPlayer(request.requester);
        if (requester != null) requester.sendMessage(Component.text(receiver.getName() + " denied your teleport request.", NamedTextColor.RED));
    }

    private void beginWarmup(Player player, Location destination, String description) {
        if (combatRemaining(player.getUniqueId()) > 0 && !player.hasPermission("coren.admin")) {
            sendCombatDenied(player);
            return;
        }
        cancelWarmup(player, false);
        Location start = player.getLocation().clone();
        final int[] seconds = {5};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!player.isOnline()) { cancelWarmup(player, false); return; }
            if (seconds[0] <= 0) {
                BukkitTask active = warmups.remove(player.getUniqueId());
                if (active != null) active.cancel();
                warmupStarts.remove(player.getUniqueId());
                player.teleportAsync(destination).thenAccept(success -> Bukkit.getScheduler().runTask(this, () -> {
                    if (success && player.isOnline()) {
                        Location arrived = player.getLocation().clone().add(0, 1, 0);
                        player.getWorld().spawnParticle(Particle.PORTAL, arrived, 48, 0.45, 0.8, 0.45, 0.18);
                        player.getWorld().spawnParticle(Particle.END_ROD, arrived, 18, 0.35, 0.65, 0.35, 0.04);
                        player.sendMessage(Component.text("Teleported " + description + ".", NamedTextColor.GREEN));
                        player.showTitle(Title.title(Component.text("Welcome home", NamedTextColor.AQUA),
                                Component.text(description, NamedTextColor.GRAY),
                                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1200), Duration.ofMillis(350))));
                        play(player, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.25f);
                        play(player, Sound.ENTITY_ENDERMAN_TELEPORT, 0.75f, 1.0f);
                    } else if (player.isOnline()) {
                        player.sendMessage(Component.text("Teleport failed. Try again in a moment.", NamedTextColor.RED));
                        play(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.7f);
                    }
                }));
                return;
            }
            player.sendActionBar(Component.text("Teleporting in " + seconds[0] + "s", NamedTextColor.AQUA));
            player.showTitle(Title.title(Component.text(String.valueOf(seconds[0]), NamedTextColor.AQUA),
                    Component.text("Stay still to teleport", NamedTextColor.GRAY),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(850), Duration.ofMillis(100))));
            Location visual = player.getLocation().clone().add(0, 0.15, 0);
            player.getWorld().spawnParticle(Particle.PORTAL, visual, 12 + (5 - seconds[0]) * 3,
                    0.35, 0.15, 0.35, 0.08);
            player.getWorld().spawnParticle(Particle.END_ROD, visual, 3, 0.28, 0.35, 0.28, 0.01);
            play(player, Sound.BLOCK_NOTE_BLOCK_PLING, 0.55f, 0.75f + (5 - seconds[0]) * 0.15f);
            seconds[0]--;
        }, 0L, 20L);
        warmups.put(player.getUniqueId(), task);
        warmupStarts.put(player.getUniqueId(), start);
    }

    private final Map<UUID, Location> warmupStarts = new HashMap<>();

    private void cancelWarmup(Player player, boolean message) {
        BukkitTask task = warmups.remove(player.getUniqueId());
        if (task != null) task.cancel();
        warmupStarts.remove(player.getUniqueId());
        if (message && task != null) {
            player.sendActionBar(Component.text("Teleport cancelled because you moved.", NamedTextColor.RED));
            player.showTitle(Title.title(Component.text("Cancelled", NamedTextColor.RED),
                    Component.text("You moved before the teleport completed", NamedTextColor.GRAY),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(200))));
            play(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.65f, 0.65f);
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom(), to = event.getTo();
        if (to == null || (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ() && from.getWorld().equals(to.getWorld()))) return;
        Player player = event.getPlayer();
        Location start = warmupStarts.get(player.getUniqueId());
        if (start != null && (start.getWorld() != to.getWorld() || start.getBlockX() != to.getBlockX()
                || start.getBlockY() != to.getBlockY() || start.getBlockZ() != to.getBlockZ())) cancelWarmup(player, true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = playerDamager(event.getDamager());
        if (attacker == null || attacker.equals(victim)) return;
        tagCombat(victim);
        tagCombat(attacker);
        cancelWarmup(victim, true);
        cancelWarmup(attacker, true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChainBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        if (processingChainBreak.contains(uuid)) return;
        Block origin = event.getBlock();
        boolean vein = veinminerEnabled.contains(uuid) && isOre(origin.getType());
        boolean tree = treechopperEnabled.contains(uuid) && Tag.LOGS.isTagged(origin.getType());
        if (!vein && !tree) return;
        processingChainBreak.add(uuid);
        try {
            breakConnectedBlocks(player, origin, vein);
        } finally {
            processingChainBreak.remove(uuid);
        }
    }

    private boolean isOre(Material material) {
        return material.name().endsWith("_ORE") || material == Material.ANCIENT_DEBRIS;
    }

    private void breakConnectedBlocks(Player player, Block origin, boolean vein) {
        ArrayDeque<Block> queue = new ArrayDeque<>();
        Set<BlockKey> visited = new HashSet<>();
        queue.add(origin);
        visited.add(BlockKey.of(origin));
        int extraBlocks = 0;
        while (!queue.isEmpty() && extraBlocks < MAX_CHAIN_BLOCKS - 1) {
            Block current = queue.removeFirst();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        Block next = current.getRelative(dx, dy, dz);
                        BlockKey key = BlockKey.of(next);
                        if (!visited.add(key)) continue;
                        boolean connected = vein ? next.getType() == origin.getType() : Tag.LOGS.isTagged(next.getType());
                        if (!connected) continue;
                        queue.addLast(next);
                        if (breakExtraBlock(player, next)) extraBlocks++;
                        if (extraBlocks >= MAX_CHAIN_BLOCKS - 1) break;
                    }
                    if (extraBlocks >= MAX_CHAIN_BLOCKS - 1) break;
                }
                if (extraBlocks >= MAX_CHAIN_BLOCKS - 1) break;
            }
        }
    }

    private boolean breakExtraBlock(Player player, Block block) {
        if (block.getType().isAir()) return false;
        BlockBreakEvent extraEvent = new BlockBreakEvent(block, player);
        extraEvent.setExpToDrop(oreExperience(block.getType(), player.getInventory().getItemInMainHand()));
        Bukkit.getPluginManager().callEvent(extraEvent);
        if (extraEvent.isCancelled() || block.getType().isAir()) return false;

        Material brokenType = block.getType();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (extraEvent.isDropItems() && player.getGameMode() != org.bukkit.GameMode.CREATIVE) {
            for (ItemStack drop : block.getDrops(tool)) {
                block.getWorld().dropItemNaturally(block.getLocation(), drop);
            }
            int experience = extraEvent.getExpToDrop();
            if (experience > 0) {
                ExperienceOrb orb = (ExperienceOrb) block.getWorld().spawnEntity(block.getLocation(), EntityType.EXPERIENCE_ORB);
                orb.setExperience(experience);
            }
        }
        block.setType(Material.AIR);
        block.getWorld().spawnParticle(Particle.BLOCK, block.getLocation().add(0.5, 0.5, 0.5), 8,
                0.25, 0.25, 0.25, brokenType.createBlockData());
        Sound breakSound = Tag.LOGS.isTagged(brokenType) ? Sound.BLOCK_WOOD_BREAK : Sound.BLOCK_STONE_BREAK;
        block.getWorld().playSound(block.getLocation(), breakSound, 0.35f, 1.1f);
        if (tool.getType().getMaxDurability() > 0 && player.getInventory().getItemInMainHand().equals(tool)) {
            tool.damage(1, player);
        }
        return true;
    }

    private int oreExperience(Material material, ItemStack tool) {
        if (tool.containsEnchantment(Enchantment.SILK_TOUCH)) return 0;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return switch (material) {
            case COAL_ORE, DEEPSLATE_COAL_ORE -> random.nextInt(3); // 0–2 XP
            case DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE, EMERALD_ORE, DEEPSLATE_EMERALD_ORE -> random.nextInt(5) + 3; // 3–7 XP
            case LAPIS_ORE, DEEPSLATE_LAPIS_ORE, NETHER_QUARTZ_ORE -> random.nextInt(4) + 2; // 2–5 XP
            case REDSTONE_ORE, DEEPSLATE_REDSTONE_ORE -> random.nextInt(5) + 1; // 1–5 XP
            case NETHER_GOLD_ORE -> random.nextInt(2); // 0–1 XP
            default -> 0;
        };
    }

    private Player playerDamager(Entity damager) {
        if (damager instanceof Player player) return player;
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player player) return player;
        return null;
    }

    private void tagCombat(Player player) {
        combatUntil.put(player.getUniqueId(), System.currentTimeMillis() + COMBAT_MILLIS);
        player.sendActionBar(Component.text("Combat tagged: 20s", NamedTextColor.RED));
        player.getWorld().spawnParticle(Particle.CRIT, player.getLocation().clone().add(0, 1, 0), 14, 0.35, 0.45, 0.35, 0.12);
        play(player, Sound.ENTITY_PLAYER_HURT, 0.55f, 0.85f);
        play(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.45f, 0.65f);
    }

    private long combatRemaining(UUID uuid) {
        Long until = combatUntil.get(uuid);
        if (until == null) return 0;
        long remaining = until - System.currentTimeMillis();
        if (remaining <= 0) { combatUntil.remove(uuid); return 0; }
        return (remaining + 999) / 1000;
    }

    private void sendCombatDenied(Player player) {
        long remaining = combatRemaining(player.getUniqueId());
        player.sendMessage(Component.text("You are combat tagged. Teleporting is blocked for " + remaining + "s. Say 'mb all' to clear your tag.", NamedTextColor.RED));
        play(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.6f);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (!(holder instanceof CorenHolder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (holder instanceof HomesHolder homesHolder) {
            if (!homesHolder.owner.equals(player.getUniqueId())) return;
            String homeName = homesHolder.slotHomes.get(event.getRawSlot());
            if (homeName != null) openHomeDetails(player, homeName);
            else if (List.of(HOME_SLOTS[0], HOME_SLOTS[1], HOME_SLOTS[2], HOME_SLOTS[3], HOME_SLOTS[4]).contains(event.getRawSlot())) {
                player.closeInventory();
                player.sendMessage(Component.text("Set this home slot with /sethome <name>.", NamedTextColor.GRAY));
            }
            return;
        }
        if (holder instanceof HomeHolder homeHolder) {
            if (!homeHolder.owner.equals(player.getUniqueId())) return;
            if (event.getRawSlot() == 11) {
                Home home = getHome(player.getUniqueId(), homeHolder.name);
                if (home != null) beginWarmup(player, home.location, "home '" + home.name + "'");
                player.closeInventory();
            } else if (event.getRawSlot() == 13) requestHomeRename(player, homeHolder.name);
            else if (event.getRawSlot() == 15) openDeleteConfirm(player, homeHolder.name);
            else if (event.getRawSlot() == 22) openHomes(player);
            return;
        }
        if (holder instanceof ConfirmHolder confirmHolder) {
            if (!confirmHolder.owner.equals(player.getUniqueId())) return;
            if (event.getRawSlot() == 11) {
                deleteHome(player, new String[]{confirmHolder.name});
                openHomes(player);
            } else if (event.getRawSlot() == 15) openHomeDetails(player, confirmHolder.name);
            return;
        }
        if (holder instanceof RequestHolder requestHolder) {
            if (!requestHolder.owner.equals(player.getUniqueId())) return;
            if (event.getRawSlot() == 11) acceptRequest(player, requestHolder.request);
            else if (event.getRawSlot() == 15) denyRequest(player, requestHolder.request);
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof CorenHolder) event.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        cancelWarmup(player, false);
        renamePrompts.remove(player.getUniqueId());
        blastcoreCooldowns.remove(player.getUniqueId());
        launcherCooldowns.remove(player.getUniqueId());
        gravitonCooldowns.remove(player.getUniqueId());
        riftCooldowns.remove(player.getUniqueId());
        soulCharges.remove(player.getUniqueId());
        Request request = incoming.remove(player.getUniqueId());
        if (request != null) {
            Player requester = Bukkit.getPlayer(request.requester);
            if (requester != null) requester.sendMessage(Component.text("Your teleport request was cancelled because the player left.", NamedTextColor.RED));
        }
        incoming.entrySet().removeIf(entry -> entry.getValue().requester.equals(player.getUniqueId()));
    }

    private void frame(Inventory inventory, Material pane) {
        ItemStack filler = item(pane, " ", NamedTextColor.DARK_GRAY);
        for (int slot = 0; slot < inventory.getSize(); slot++) inventory.setItem(slot, filler.clone());
    }

    private ItemStack item(Material material, String name, NamedTextColor color, String... loreLines) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text(name, color));
        if (loreLines.length > 0) {
            List<Component> lore = new ArrayList<>();
            for (String line : loreLines) lore.add(Component.text(line, NamedTextColor.GRAY));
            meta.lore(lore);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private String locationLabel(Location location) {
        return dimensionName(location.getWorld()) + " - " + location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ();
    }

    private String dimensionName(World world) {
        return switch (world.getEnvironment()) {
            case NORMAL -> "Overworld";
            case NETHER -> "Nether";
            case THE_END -> "The End";
            default -> world.getName();
        };
    }

    private void play(Player player, Sound sound, float volume, float pitch) {
        player.playSound(player.getLocation(), sound, volume, pitch);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        List<String> choices = new ArrayList<>();
        if (name.equals("coren")) {
            if (args.length == 1) return List.of("reload", "rings", "update").stream().filter(value -> value.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
            if (args.length == 2 && args[0].equalsIgnoreCase("rings")) return List.of("check", "repair").stream().filter(value -> value.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            if (args.length == 3 && args[0].equalsIgnoreCase("rings")) return Bukkit.getWorlds().stream().map(World::getName).filter(value -> value.toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
        }
        if ((name.equals("veinminer") || name.equals("treechopper") || name.equals("nv")) && args.length == 1) {
            return List.of("on", "off").stream().filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (sender instanceof Player player) {
            if ((name.equals("home") || name.equals("delhome")) && args.length == 1) {
                Map<String, Home> playerHomes = homes.get(player.getUniqueId());
                if (playerHomes != null) choices.addAll(playerHomes.values().stream().map(home -> home.name).toList());
            } else if ((name.equals("tpa") || name.equals("tpahere")) && args.length == 1) {
                choices.addAll(Bukkit.getOnlinePlayers().stream().filter(other -> !other.equals(player)).map(Player::getName).toList());
            } else if ((name.equals("tpaccept") || name.equals("tpdeny")) && args.length == 1) {
                Request request = incoming.get(player.getUniqueId());
                Player requester = request == null ? null : Bukkit.getPlayer(request.requester);
                if (requester != null) choices.add(requester.getName());
            }
        }
        if (name.equals("coren") && args.length == 1 && sender.hasPermission("coren.admin")) choices.add("reload");
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        return choices.stream().filter(choice -> choice.toLowerCase(Locale.ROOT).startsWith(prefix)).sorted(Comparator.naturalOrder()).toList();
    }

    private interface CorenHolder extends InventoryHolder { }

    private static final class HomesHolder implements CorenHolder {
        private final UUID owner;
        private final Map<Integer, String> slotHomes = new HashMap<>();
        private HomesHolder(UUID owner) { this.owner = owner; }
        @Override public Inventory getInventory() { return null; }
    }

    private static final class HomeHolder implements CorenHolder {
        private final UUID owner; private final String name;
        private HomeHolder(UUID owner, String name) { this.owner = owner; this.name = name; }
        @Override public Inventory getInventory() { return null; }
    }

    private static final class ConfirmHolder implements CorenHolder {
        private final UUID owner; private final String name;
        private ConfirmHolder(UUID owner, String name) { this.owner = owner; this.name = name; }
        @Override public Inventory getInventory() { return null; }
    }

    private static final class RequestHolder implements CorenHolder {
        private final UUID owner; private final Request request;
        private RequestHolder(UUID owner, Request request) { this.owner = owner; this.request = request; }
        @Override public Inventory getInventory() { return null; }
    }

    private enum RingType {
        SURVEYOR("surveyor", "Surveyor's Echo Ring", Material.ECHO_SHARD, NamedTextColor.AQUA,
                "Mining ore reveals nearby ore locations."),
        TREASURE("treasure", "Treasure Ring", Material.GOLD_NUGGET, NamedTextColor.GOLD,
                "Ores have a chance to drop rare bonus loot."),
        GRAVITON("graviton", "Graviton Ring", Material.HEART_OF_THE_SEA, NamedTextColor.DARK_PURPLE,
                "Melee hits can trigger an area gravity well."),
        WAYFINDER("wayfinder", "Wayfinder Ring", Material.COMPASS, NamedTextColor.GREEN,
                "Touch a dropped item from another player to trace their approximate location."),
        CINDERFORGE("cinderforge", "Cinderforge Ring", Material.FURNACE, NamedTextColor.GOLD,
                "Automatically smelts iron, gold, and copper ore drops."),
        GREENHAND("greenhand", "Greenhand Ring", Material.WHEAT_SEEDS, NamedTextColor.GREEN,
                "Replants mature crops for free; harvests can duplicate produce."),
        BLASTCORE("blastcore", "Blastcore Ring", Material.FIRE_CHARGE, NamedTextColor.RED,
                "Melee hits can trigger a destructive blast wave."),
        TNT_LAUNCHER("tnt_launcher", "TNT Launcher Ring", Material.TNT, NamedTextColor.DARK_RED,
                "Arrow hits can trigger a terrain-breaking explosion."),
        SOUL_REAPER("soul_reaper", "Soul Reaper Ring", Material.SOUL_SAND, NamedTextColor.DARK_PURPLE,
                "Melee hits have a chance to steal health from your target."),
        RIFT("rift", "Rift Ring", Material.ENDER_PEARL, NamedTextColor.LIGHT_PURPLE,
                "Melee hits can rend a target with bonus damage and a brief slow.");

        private final String id;
        private final String displayName;
        private final Material icon;
        private final NamedTextColor color;
        private final String description;
        RingType(String id, String displayName, Material icon, NamedTextColor color, String description) {
            this.id = id; this.displayName = displayName; this.icon = icon; this.color = color; this.description = description;
        }
    }

    private record Home(String name, Location location) { }
    private record Request(UUID requester, UUID target, boolean here, long expiresAt) { }
    private record BlockKey(UUID world, int x, int y, int z) {
        private static BlockKey of(Block block) {
            return new BlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }
    }
}

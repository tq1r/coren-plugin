package com.coren;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/** Read-only scanner for generated chunks in standard Minecraft Anvil region files. */
final class RegionRingScanner {
    private static final int SECTOR_BYTES = 4096;
    private static final int HEADER_BYTES = 8192;
    private static final int MAX_CANDIDATES = 512;
    private static final int MAX_ARRAY_LENGTH = 16_000_000;
    private static final Pattern REGION_NAME = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
    private static final Set<String> RING_IDS = Set.of("surveyor", "treasure", "graviton", "wayfinder", "cinderforge",
            "greenhand", "blastcore", "tnt_launcher", "soul_reaper", "rift");

    private RegionRingScanner() { }

    static Result scan(Path regionDirectory, double centerX, double centerZ, double borderSize) throws IOException {
        if (!Files.isDirectory(regionDirectory)) return new Result(0, 0, 0, 0, 0, Map.of(), List.of());
        double half = borderSize / 2.0;
        List<Path> regionFiles;
        try (var files = Files.list(regionDirectory)) {
            regionFiles = files.filter(Files::isRegularFile)
                    .filter(path -> REGION_NAME.matcher(path.getFileName().toString()).matches()).toList();
        }
        Random random = new Random(0xC0E3L);
        List<ContainerLocation> candidates = new ArrayList<>();
        Map<Long, Integer> countsByChunk = new HashMap<>();
        int totalRings = 0;
        int chunksFound = 0;
        int chunksScanned = 0;
        int unreadableChunks = 0;
        int candidateCount = 0;
        for (Path regionFile : regionFiles) {
            Matcher matcher = REGION_NAME.matcher(regionFile.getFileName().toString());
            if (!matcher.matches()) continue;
            int regionX = Integer.parseInt(matcher.group(1));
            int regionZ = Integer.parseInt(matcher.group(2));
            try (RandomAccessFile file = new RandomAccessFile(regionFile.toFile(), "r")) {
                if (file.length() < HEADER_BYTES) continue;
                for (int localZ = 0; localZ < 32; localZ++) {
                    for (int localX = 0; localX < 32; localX++) {
                        int chunkX = regionX * 32 + localX;
                        int chunkZ = regionZ * 32 + localZ;
                        double blockX = chunkX * 16.0 + 8.0;
                        double blockZ = chunkZ * 16.0 + 8.0;
                        if (Math.abs(blockX - centerX) > half + 8 || Math.abs(blockZ - centerZ) > half + 8) continue;
                        int locationIndex = localX + localZ * 32;
                        file.seek(locationIndex * 4L);
                        int location = file.readInt();
                        int sectorOffset = (location >>> 8) & 0x00ffffff;
                        int sectorCount = location & 0xff;
                        if (sectorOffset == 0 || sectorCount == 0) continue;
                        chunksFound++;
                        try {
                            long offset = (long) sectorOffset * SECTOR_BYTES;
                            if (offset + 5 > file.length()) { unreadableChunks++; continue; }
                            file.seek(offset);
                            int length = file.readInt();
                            if (length < 1 || length > sectorCount * SECTOR_BYTES - 4 || offset + 4L + length > file.length()) {
                                unreadableChunks++;
                                continue;
                            }
                            int compression = file.readUnsignedByte();
                            byte[] compressed = new byte[length - 1];
                            file.readFully(compressed);
                            Object root = readChunk(compression, compressed);
                            if (root == null) { unreadableChunks++; continue; }
                            chunksScanned++;
                            int rings = countRings(root);
                            if (rings > 0) {
                                totalRings += rings;
                                countsByChunk.put(chunkKey(chunkX, chunkZ), rings);
                            }
                            List<ContainerLocation> found = new ArrayList<>();
                            findContainers(root, found);
                            for (ContainerLocation candidate : found) {
                                candidateCount++;
                                if (candidates.size() < MAX_CANDIDATES) candidates.add(candidate);
                                else {
                                    int replace = random.nextInt(candidateCount);
                                    if (replace < MAX_CANDIDATES) candidates.set(replace, candidate);
                                }
                            }
                        } catch (IOException | RuntimeException malformedChunk) {
                            unreadableChunks++;
                        }
                    }
                }
            } catch (IOException | RuntimeException exception) {
                // Skip a damaged or concurrently-written region and continue scanning the rest of the world.
            }
        }
        return new Result(totalRings, chunksFound, chunksScanned, unreadableChunks, regionFiles.size(), countsByChunk, candidates);
    }

    private static Object readChunk(int compression, byte[] compressed) throws IOException {
        java.io.InputStream decoded = switch (compression) {
            case 1 -> new GZIPInputStream(new ByteArrayInputStream(compressed));
            case 2 -> new InflaterInputStream(new ByteArrayInputStream(compressed));
            case 3 -> new ByteArrayInputStream(compressed);
            default -> null;
        };
        if (decoded == null) return null;
        try (DataInputStream input = new DataInputStream(decoded)) {
            int type = input.readUnsignedByte();
            if (type != 10) return null;
            readString(input); // Root compound name
            return readPayload(input, type, 0);
        } catch (EOFException malformed) {
            return null;
        }
    }

    private static Object readPayload(DataInputStream input, int type, int depth) throws IOException {
        if (depth > 64) throw new IOException("NBT nesting limit exceeded");
        return switch (type) {
            case 1 -> input.readByte();
            case 2 -> input.readShort();
            case 3 -> input.readInt();
            case 4 -> input.readLong();
            case 5 -> input.readFloat();
            case 6 -> input.readDouble();
            case 7 -> {
                int length = checkedLength(input.readInt());
                byte[] value = new byte[length];
                input.readFully(value);
                yield value;
            }
            case 8 -> readString(input);
            case 9 -> {
                int elementType = input.readUnsignedByte();
                int length = checkedLength(input.readInt());
                List<Object> values = new ArrayList<>(length);
                for (int i = 0; i < length; i++) values.add(readPayload(input, elementType, depth + 1));
                yield values;
            }
            case 10 -> {
                Map<String, Object> values = new HashMap<>();
                while (true) {
                    int childType = input.readUnsignedByte();
                    if (childType == 0) break;
                    String name = readString(input);
                    values.put(name, readPayload(input, childType, depth + 1));
                }
                yield values;
            }
            case 11 -> {
                int length = checkedLength(input.readInt());
                int[] values = new int[length];
                for (int i = 0; i < length; i++) values[i] = input.readInt();
                yield values;
            }
            case 12 -> {
                int length = checkedLength(input.readInt());
                long[] values = new long[length];
                for (int i = 0; i < length; i++) values[i] = input.readLong();
                yield values;
            }
            default -> throw new IOException("Invalid NBT tag type: " + type);
        };
    }

    private static int checkedLength(int length) throws IOException {
        if (length < 0 || length > MAX_ARRAY_LENGTH) throw new IOException("Invalid NBT collection length: " + length);
        return length;
    }

    private static String readString(DataInputStream input) throws IOException {
        int length = input.readUnsignedShort();
        byte[] bytes = new byte[length];
        input.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static int countRings(Object node) {
        int total = 0;
        if (node instanceof Map<?, ?> map) {
            Object id = map.get("id");
            if (id instanceof String itemId && itemId.startsWith("minecraft:") && containsRingMarker(map)) {
                Object count = map.get("Count");
                if (!(count instanceof Number)) count = map.get("count");
                total += count instanceof Number number ? Math.max(1, number.intValue()) : 1;
            }
            for (Object value : map.values()) total += countRings(value);
        } else if (node instanceof Iterable<?> values) {
            for (Object value : values) total += countRings(value);
        }
        return total;
    }

    private static boolean containsRingMarker(Object node) {
        if (node instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey()).toLowerCase();
                Object value = entry.getValue();
                if ((key.equals("coren:ring_type") || key.equals("ring_type"))
                        && value instanceof String ringId && RING_IDS.contains(ringId)) return true;
                if (containsRingMarker(value)) return true;
            }
        } else if (node instanceof Iterable<?> values) {
            for (Object value : values) if (containsRingMarker(value)) return true;
        }
        return false;
    }

    private static void findContainers(Object node, List<ContainerLocation> results) {
        if (node instanceof Map<?, ?> map) {
            Object idValue = map.get("id");
            if (idValue instanceof String id && (id.endsWith(":chest") || id.endsWith(":trapped_chest") || id.endsWith(":barrel"))) {
                Object x = map.get("x"), y = map.get("y"), z = map.get("z");
                if (x instanceof Number blockX && y instanceof Number blockY && z instanceof Number blockZ) {
                    if (!map.containsKey("LootTable") && !map.containsKey("loot_table") && hasEmptySlot(map.get("Items"))) {
                        results.add(new ContainerLocation(blockX.intValue(), blockY.intValue(), blockZ.intValue()));
                    }
                }
            }
            for (Object value : map.values()) findContainers(value, results);
        } else if (node instanceof Iterable<?> values) {
            for (Object value : values) findContainers(value, results);
        }
    }

    private static boolean hasEmptySlot(Object value) {
        if (!(value instanceof List<?> items)) return true;
        boolean[] occupied = new boolean[27];
        for (Object item : items) {
            if (!(item instanceof Map<?, ?> itemData)) continue;
            Object slot = itemData.get("Slot");
            if (slot instanceof Number number) {
                int index = number.intValue() & 0xff;
                if (index < occupied.length) occupied[index] = true;
            }
        }
        for (boolean slot : occupied) if (!slot) return true;
        return false;
    }

    static long chunkKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    record ContainerLocation(int x, int y, int z) { }
    record Result(int rings, int chunksFound, int chunksScanned, int unreadableChunks, int regionFiles,
                  Map<Long, Integer> ringCountByChunk, List<ContainerLocation> containers) { }
}

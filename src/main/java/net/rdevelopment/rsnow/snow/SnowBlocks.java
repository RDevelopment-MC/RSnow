package net.rdevelopment.rsnow.snow;

import net.rdevelopment.rsnow.RSnow;
import net.rdevelopment.rsnow.config.Settings;
import net.rdevelopment.rsnow.weather.SnowWeather;
import org.bukkit.Chunk;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.type.Snow;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

public class SnowBlocks {

    public RSnow plugin;
    public NamespacedKey storageKey;
    public Map<ChunkKey, ChunkData> chunks = new HashMap<>();
    public BlockFace[] sides = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
    public List<Material> plants = List.of(
            Objects.requireNonNullElse(Material.getMaterial("SHORT_GRASS"), Material.getMaterial("GRASS")),
            Material.FERN, Material.DEAD_BUSH, Material.DANDELION, Material.POPPY, Material.BLUE_ORCHID,
            Material.ALLIUM, Material.AZURE_BLUET, Material.RED_TULIP, Material.ORANGE_TULIP, Material.WHITE_TULIP,
            Material.PINK_TULIP, Material.OXEYE_DAISY, Material.CORNFLOWER, Material.LILY_OF_THE_VALLEY);
    public Map<Material, Integer> plantIds = new EnumMap<>(Material.class);
    public int plantCode = 8;
    public int waterCode = 255;
    public int budget;
    public int phase;

    public SnowBlocks(RSnow plugin) {
        this.plugin = plugin;
        storageKey = new NamespacedKey(plugin, "blocks");
        for (Material plant : plants) plantIds.put(plant, plantIds.size());
    }

    public ChunkKey key(Chunk chunk) {
        return new ChunkKey(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
    }

    public ChunkKey key(Block block) {
        return new ChunkKey(block.getWorld().getUID(), block.getX() >> 4, block.getZ() >> 4);
    }

    public int position(Block block) {
        return (block.getY() + 2048) << 8 | (block.getX() & 15) << 4 | (block.getZ() & 15);
    }

    public Block block(ChunkData data, int position) {
        return data.chunk.getBlock(position >> 4 & 15, (position >> 8) - 2048, position & 15);
    }

    public void load(Chunk chunk) {
        int[] raw = chunk.getPersistentDataContainer().get(storageKey, PersistentDataType.INTEGER_ARRAY);
        if (raw == null || chunks.containsKey(key(chunk))) return;
        ChunkData data = new ChunkData(chunk);
        for (int value : raw) data.blocks.put(value >>> 8, value & 255);
        chunks.put(key(chunk), data);
    }

    public void unload(Chunk chunk) {
        ChunkData data = chunks.remove(key(chunk));
        if (data != null) save(data);
    }

    public void saveAll() {
        chunks.values().forEach(this::save);
    }

    public void save(ChunkData data) {
        if (!data.dirty) return;
        data.dirty = false;
        if (data.blocks.isEmpty()) {
            data.chunk.getPersistentDataContainer().remove(storageKey);
            return;
        }
        int[] raw = new int[data.blocks.size()];
        int index = 0;
        for (Map.Entry<Integer, Integer> entry : data.blocks.entrySet()) raw[index++] = entry.getKey() << 8 | entry.getValue();
        data.chunk.getPersistentDataContainer().set(storageKey, PersistentDataType.INTEGER_ARRAY, raw);
    }

    public boolean isTracked(Block block) {
        ChunkData data = chunks.get(key(block));
        return data != null && data.blocks.containsKey(position(block));
    }

    public void track(Block block, int original) {
        ChunkData data = chunks.computeIfAbsent(key(block), ignored -> new ChunkData(block.getChunk()));
        data.blocks.put(position(block), original);
        data.dirty = true;
    }

    public void forget(Block block) {
        ChunkData data = chunks.get(key(block));
        if (data != null && data.blocks.remove(position(block)) != null) data.dirty = true;
    }

    public boolean exposed(World world, int x, double y, int z) {
        return world.isChunkLoaded(x >> 4, z >> 4) && y > world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING);
    }

    public void tick() {
        Settings settings = plugin.getSettings();
        budget = settings.maxChanges;
        Random random = ThreadLocalRandom.current();
        for (SnowWeather weather : plugin.getWeathers().values()) {
            if (!settings.accumulate || !weather.snowing() || weather.target == null) continue;
            World world = weather.world;
            for (Player player : world.getPlayers()) {
                Location center = player.getLocation();
                for (int i = 0; i < settings.columnsPerTick && budget > 0; i++) {
                    if (random.nextDouble() >= settings.accumulationChance * weather.accumulation) continue;
                    double direction = random.nextDouble() * Math.PI * 2;
                    double distance = Math.sqrt(random.nextDouble()) * settings.accumulationRadius;
                    int x = (int) Math.floor(center.getX() + Math.cos(direction) * distance);
                    int z = (int) Math.floor(center.getZ() + Math.sin(direction) * distance);
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                    int top = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING);
                    if (top <= world.getMinHeight() || top + 1 >= world.getMaxHeight()) continue;
                    Block surface = world.getBlockAt(x, top, z);
                    if (surface.getType() == Material.SNOW) surface = surface.getRelative(0, -1, 0);
                    if (!settings.climate(surface)) continue;

                    Material type = surface.getType();
                    boolean leaves = Tag.LEAVES.isTagged(type);
                    if (leaves && random.nextDouble() < settings.underLeavesChance) {
                        int ground = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                        if (ground >= world.getMinHeight() && ground < top) grow(world.getBlockAt(x, ground, z), Math.min(settings.underLeavesMaxLayers, weather.maxLayers), 0);
                        continue;
                    }
                    if (leaves && !settings.onLeaves) continue;

                    if (type == Material.WATER) {
                        if (!settings.freeze || weather.accumulation < settings.freezeMin || random.nextDouble() >= settings.freezeChance) continue;
                        if (!(surface.getBlockData() instanceof Levelled water) || water.getLevel() != 0
                                || surface.getLightFromBlocks() > settings.maxLight || !surface.getRelative(0, 1, 0).getType().isAir()) continue;
                        for (BlockFace side : sides) {
                            if (!world.isChunkLoaded((x + side.getModX()) >> 4, (z + side.getModZ()) >> 4)) continue;
                            Block neighbour = surface.getRelative(side);
                            if (neighbour.isLiquid() || neighbour.getType().isAir()) continue;
                            if (change(surface, Material.ICE.createBlockData(), true)) track(surface, waterCode);
                            break;
                        }
                        continue;
                    }

                    if (settings.cauldrons && (type == Material.CAULDRON || type == Material.POWDER_SNOW_CAULDRON)) {
                        if (random.nextInt(4) != 0) continue;
                        boolean empty = type == Material.CAULDRON;
                        BlockData filled = empty ? Material.POWDER_SNOW_CAULDRON.createBlockData() : surface.getBlockData();
                        if (filled instanceof Levelled level && (empty || level.getLevel() < level.getMaximumLevel())) {
                            level.setLevel(empty ? 1 : level.getLevel() + 1);
                            budget--;
                            surface.setBlockData(level);
                        }
                        continue;
                    }

                    if (!leaves && !settings.onRoofs) {
                        boolean roof = false;
                        for (int depth = 1; depth <= 6 && !roof; depth++) {
                            Block below = surface.getRelative(0, -depth, 0);
                            if (below.getY() <= world.getMinHeight()) break;
                            roof = below.getType().isAir() && below.getRelative(0, -1, 0).getType().isAir();
                        }
                        if (roof) continue;
                    }

                    double speed = weather.windSpeed();
                    if (settings.shadowFactor < 1 && speed >= 0.08) {
                        double stepX = -weather.windX / speed;
                        double stepZ = -weather.windZ / speed;
                        double rise = Math.max(0.4, Math.min(3.0, 0.3 / speed));
                        boolean shadowed = false;
                        for (int step = 1; step <= settings.shadowDistance && !shadowed; step++) {
                            int shadowX = (int) Math.floor(x + 0.5 + stepX * step);
                            int shadowZ = (int) Math.floor(z + 0.5 + stepZ * step);
                            int shadowY = surface.getY() + 1 + (int) (rise * step);
                            if (shadowY >= world.getMaxHeight() || !world.isChunkLoaded(shadowX >> 4, shadowZ >> 4)) break;
                            shadowed = world.getBlockAt(shadowX, shadowY, shadowZ).getType().isOccluding();
                        }
                        if (shadowed && random.nextDouble() >= settings.shadowFactor) continue;
                    }
                    grow(surface, weather.maxLayers, settings.driftLayers);
                }
            }
        }

        phase = (phase + 1) % 20;
        List<ChunkData> batch = new ArrayList<>();
        int index = 0;
        for (ChunkData data : chunks.values()) {
            if (index++ % 20 == phase) batch.add(data);
        }
        for (ChunkData data : batch) {
            World world = data.chunk.getWorld();
            SnowWeather weather = plugin.getWeathers().get(world.getUID());
            boolean snowing = weather != null && weather.target != null;
            double chance = !settings.melt || snowing ? 0 : settings.meltRate / 60 * (world.isDayTime() ? 1 : settings.nightFactor) * (world.hasStorm() ? settings.rainFactor : 1);
            for (Map.Entry<Integer, Integer> entry : List.copyOf(data.blocks.entrySet())) {
                if (budget <= 0) return;
                boolean melting = random.nextDouble() < chance;
                boolean heatCheck = settings.meltLight && random.nextInt(15) == 0;
                if (!melting && !heatCheck) continue;
                Block block = block(data, entry.getKey());
                if (heatCheck && block.getLightFromBlocks() > settings.maxLight) melting = true;
                else if (melting && !settings.meltCold && block.getTemperature() < 0.15) continue;
                if (!melting) continue;

                int original = entry.getValue();
                if (original == waterCode) {
                    if (block.getType() != Material.ICE || change(block, Material.WATER.createBlockData(), false)) forget(block);
                    continue;
                }
                if (!(block.getBlockData() instanceof Snow snow)) {
                    forget(block);
                    continue;
                }
                int floor = original < plantCode ? original : 0;
                int next = snow.getLayers() - 1;
                if (next < floor) {
                    forget(block);
                } else if (next > floor) {
                    snow.setLayers(next);
                    change(block, snow, false);
                } else if (change(block, originalData(original), false)) {
                    forget(block);
                }
            }
        }
    }

    public void grow(Block surface, int max, int driftLayers) {
        Settings settings = plugin.getSettings();
        if (surface.isLiquid() || settings.blocked.contains(surface.getType())) return;
        Block block = surface.getRelative(0, 1, 0);
        if (block.getLightFromBlocks() > settings.maxLight) return;
        Material type = block.getType();
        Integer plant = plantIds.get(type);
        int layers;
        if (block.getBlockData() instanceof Snow existing) layers = existing.getLayers();
        else if (type.isAir() || (plant != null && settings.coverPlants)) layers = 0;
        else return;

        int lowest = 8;
        boolean wall = false;
        for (BlockFace side : sides) {
            if (!block.getWorld().isChunkLoaded((block.getX() + side.getModX()) >> 4, (block.getZ() + side.getModZ()) >> 4)) continue;
            Block neighbour = block.getRelative(side);
            if (neighbour.getBlockData() instanceof Snow snow) {
                lowest = Math.min(lowest, snow.getLayers());
            } else if (neighbour.getType().isOccluding()) {
                wall = true;
            } else if (neighbour.isPassable()) {
                Block below = neighbour.getRelative(0, -1, 0);
                lowest = Math.min(lowest, below.isPassable() || below.getType() == Material.SNOW ? 3 : 0);
            }
        }
        int limit = Math.min(7, wall ? max + driftLayers : max);
        if (layers >= limit || layers - lowest >= settings.maxStep) return;

        BlockData data = Material.SNOW.createBlockData();
        if (data instanceof Snow snow) snow.setLayers(layers + 1);
        if (!block.canPlace(data)) return;
        boolean known = layers > 0 && isTracked(block);
        if (change(block, data, true) && !known) track(block, plant != null ? plantCode + plant : layers);
    }

    public boolean change(Block block, BlockData data, boolean forming) {
        BlockState state = block.getState();
        state.setBlockData(data);
        boolean allowed = forming ? new BlockFormEvent(block, state).callEvent() : new BlockFadeEvent(block, state).callEvent();
        if (!allowed) return false;
        budget--;
        block.setBlockData(data, true);
        return true;
    }

    public BlockData originalData(int original) {
        if (original == waterCode) return Material.WATER.createBlockData();
        if (original == 0) return Material.AIR.createBlockData();
        if (original >= plantCode) {
            int index = original - plantCode;
            return (index < plants.size() ? plants.get(index) : Material.AIR).createBlockData();
        }
        BlockData data = Material.SNOW.createBlockData();
        if (data instanceof Snow snow) snow.setLayers(original);
        return data;
    }
}

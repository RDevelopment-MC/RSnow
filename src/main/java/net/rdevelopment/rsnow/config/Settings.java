package net.rdevelopment.rsnow.config;

import net.rdevelopment.rsnow.weather.Mode;
import net.rdevelopment.rsnow.weather.Preset;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.WeatherType;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class Settings {

    public FileConfiguration config;
    public Logger logger;
    public Set<String> enabledWorlds, disabledWorlds;
    public Mode mode;
    public int clearMin, clearMax;
    public double transition;
    public String rainPreset, thunderPreset, alwaysPreset;
    public boolean clientWeather, everywhere;
    public WeatherType warmSky;
    public boolean clientBiomes;
    public double maxTemperature;
    public Set<String> excludedBiomes;
    public Map<String, Preset> presets = new LinkedHashMap<>();
    public boolean particles;
    public Particle particle, hazeParticle;
    public double radius, above, below, fallSpeed, turbulence, density;
    public double turnSpeed, gustStrength, gustSeconds, push;
    public boolean accumulate, onRoofs, onLeaves, coverPlants, cauldrons;
    public int accumulationRadius, columnsPerTick, maxChanges, underLeavesMaxLayers, maxStep, driftLayers, shadowDistance, maxLight;
    public double accumulationChance, underLeavesChance, shadowFactor;
    public Set<Material> blocked = EnumSet.noneOf(Material.class);
    public boolean freeze;
    public double freezeChance, freezeMin;
    public boolean melt, meltCold, meltLight;
    public double meltRate, nightFactor, rainFactor;
    public boolean footprints, footprintParticles;
    public double footprintChance;
    public int footprintMinLayers;
    public boolean cold, coldDamage, breath;
    public double freezeSeconds, warmSeconds, leatherProtection, armorProtection, wetMultiplier;
    public int heatLight;
    public boolean deep;
    public int deepLayers, deepLevel;
    public boolean sounds;
    public String windSound;
    public double volume, indoor, soundMinWind, soundInterval;

    public Settings(FileConfiguration config, Logger logger) {
        this.config = config;
        this.logger = logger;
        enabledWorlds = new HashSet<>(config.getStringList("worlds.enabled"));
        disabledWorlds = new HashSet<>(config.getStringList("worlds.disabled"));
        mode = parse(Mode.class, "weather.mode", Mode.CYCLE);
        clearMin = (int) number("weather.clear-min-seconds", 1, 1e7);
        clearMax = Math.max(clearMin, (int) number("weather.clear-max-seconds", 1, 1e7));
        transition = number("weather.transition-seconds", 0.05, 3600);
        rainPreset = config.getString("weather.vanilla-rain-preset", "");
        thunderPreset = config.getString("weather.vanilla-thunder-preset", "");
        alwaysPreset = config.getString("weather.always-preset", "");
        clientWeather = config.getBoolean("weather.control-client-weather");
        warmSky = parse(WeatherType.class, "weather.warm-biome-sky", WeatherType.CLEAR);
        clientBiomes = config.getBoolean("weather.cold-client-biomes");
        everywhere = config.getBoolean("climate.snow-everywhere");
        maxTemperature = number("climate.max-temperature", -10, 10);
        excludedBiomes = new HashSet<>(config.getStringList("climate.excluded-biomes"));
        ConfigurationSection section = config.getConfigurationSection("presets");
        if (section != null) {
            for (String name : section.getKeys(false)) {
                ConfigurationSection preset = section.getConfigurationSection(name);
                if (preset == null) continue;
                int min = Math.max(1, preset.getInt("min-seconds", 300));
                double weight = Math.max(0, preset.getDouble("weight", 1));
                int max = Math.max(min, preset.getInt("max-seconds", 600));
                double particleCount = Math.max(0.0, Math.min(1000.0, preset.getDouble("particles", 30)));
                double accumulation = Math.max(0, preset.getDouble("accumulation", 1));
                int maxLayers = Math.max(1, Math.min(7, preset.getInt("max-layers", 3)));
                double wind = Math.max(0.0, Math.min(3.0, preset.getDouble("wind", 0.2)));
                double coldRate = Math.max(0, preset.getDouble("cold", 1));
                double haze = Math.max(0.0, Math.min(500.0, preset.getDouble("haze", 0)));
                presets.put(name.toLowerCase(Locale.ROOT), new Preset(name, weight, min, max, particleCount, accumulation, maxLayers, wind, coldRate, haze));
            }
        }
        for (String name : List.of(rainPreset, thunderPreset, alwaysPreset)) {
            if (preset(name) == null) logger.warning("Unknown preset in weather section: " + name);
        }
        particles = config.getBoolean("particles.enabled");
        particle = particle("particles.type", Particle.SNOWFLAKE);
        hazeParticle = particle("particles.haze-type", Particle.WHITE_ASH);
        radius = number("particles.radius", 1, 64);
        above = number("particles.height-above", 0, 64);
        below = number("particles.height-below", 0, 64);
        fallSpeed = number("particles.fall-speed", 0, 5);
        turbulence = number("particles.turbulence", 0, 5);
        density = number("particles.density", 0, 10);
        turnSpeed = number("wind.turn-speed", 0, 360);
        gustStrength = number("wind.gust-strength", 0, 1);
        gustSeconds = number("wind.gust-seconds", 0.5, 600);
        push = number("wind.player-push", 0, 1);
        accumulate = config.getBoolean("accumulation.enabled");
        accumulationRadius = (int) number("accumulation.radius", 4, 256);
        columnsPerTick = (int) number("accumulation.columns-per-tick", 0, 2000);
        accumulationChance = number("accumulation.chance", 0, 1);
        maxChanges = (int) number("accumulation.max-changes-per-tick", 1, 10000);
        onRoofs = config.getBoolean("accumulation.on-roofs");
        onLeaves = config.getBoolean("accumulation.on-leaves");
        underLeavesChance = number("accumulation.under-leaves-chance", 0, 1);
        underLeavesMaxLayers = (int) number("accumulation.under-leaves-max-layers", 0, 7);
        maxStep = (int) number("accumulation.max-step", 1, 8);
        driftLayers = (int) number("accumulation.drift-layers", 0, 7);
        shadowFactor = number("accumulation.wind-shadow-factor", 0, 1);
        shadowDistance = (int) number("accumulation.wind-shadow-distance", 0, 16);
        maxLight = (int) number("accumulation.max-block-light", 0, 15);
        coverPlants = config.getBoolean("accumulation.cover-plants");
        cauldrons = config.getBoolean("accumulation.fill-cauldrons");
        for (String name : config.getStringList("accumulation.blocked-surfaces")) {
            Material material = Material.matchMaterial(name);
            if (material != null) blocked.add(material);
            else logger.warning("Unknown material in accumulation.blocked-surfaces: " + name);
        }
        freeze = config.getBoolean("freezing.enabled");
        freezeChance = number("freezing.chance", 0, 1);
        freezeMin = number("freezing.min-intensity", 0, 100);
        melt = config.getBoolean("melting.enabled");
        meltRate = number("melting.layers-per-minute", 0, 60);
        nightFactor = number("melting.night-factor", 0, 100);
        rainFactor = number("melting.rain-factor", 0, 100);
        meltCold = config.getBoolean("melting.in-cold-biomes");
        meltLight = config.getBoolean("melting.by-block-light");
        footprints = config.getBoolean("footprints.enabled");
        footprintChance = number("footprints.chance", 0, 1);
        footprintMinLayers = (int) number("footprints.min-layers", 1, 7);
        footprintParticles = config.getBoolean("footprints.particles");
        cold = config.getBoolean("cold.enabled");
        freezeSeconds = number("cold.seconds-to-freeze", 1, 1e6);
        warmSeconds = number("cold.seconds-to-warm", 1, 1e6);
        leatherProtection = number("cold.leather-protection", 0, 1);
        armorProtection = number("cold.armor-protection", 0, 1);
        wetMultiplier = number("cold.wet-multiplier", 0, 100);
        heatLight = (int) number("cold.heat-light", 1, 16);
        coldDamage = config.getBoolean("cold.damage");
        breath = config.getBoolean("cold.breath");
        deep = config.getBoolean("deep-snow.enabled");
        deepLayers = (int) number("deep-snow.from-layers", 1, 8);
        deepLevel = (int) number("deep-snow.slowness-level", 1, 10);
        sounds = config.getBoolean("sounds.enabled");
        windSound = config.getString("sounds.wind-sound", "minecraft:item.elytra.flying");
        volume = number("sounds.volume", 0, 4);
        indoor = number("sounds.indoor-factor", 0, 1);
        soundMinWind = number("sounds.min-wind", 0, 10);
        soundInterval = number("sounds.interval-seconds", 1, 600);
    }

    public double number(String path, double min, double max) {
        return Math.max(min, Math.min(max, config.getDouble(path)));
    }

    public <T extends Enum<T>> T parse(Class<T> type, String path, T fallback) {
        try {
            return Enum.valueOf(type, config.getString(path, fallback.name()).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            logger.log(Level.WARNING, "Invalid value at " + path + ", using " + fallback, exception);
            return fallback;
        }
    }

    public Particle particle(String path, Particle fallback) {
        Particle parsed = parse(Particle.class, path, fallback);
        if (parsed.getDataType() == Void.class) return parsed;
        logger.warning("Particle at " + path + " needs extra data, using " + fallback);
        return fallback;
    }

    public Preset preset(String name) {
        return presets.get(name.toLowerCase(Locale.ROOT));
    }

    public boolean worldEnabled(World world) {
        return world.getEnvironment() == World.Environment.NORMAL && !disabledWorlds.contains(world.getName()) && (enabledWorlds.contains("*") || enabledWorlds.contains(world.getName()));
    }

    public boolean climate(Block block) {
        if (!everywhere && block.getTemperature() >= maxTemperature) return false;
        if (excludedBiomes.isEmpty()) return true;
        Keyed biome = block.getBiome();
        return !excludedBiomes.contains(biome.getKey().toString());
    }
}

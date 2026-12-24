package net.rdevelopment.rsnow.player;

import net.rdevelopment.rsnow.RSnow;
import net.rdevelopment.rsnow.config.Settings;
import net.rdevelopment.rsnow.snow.SnowBlocks;
import net.rdevelopment.rsnow.weather.ClientSky;
import net.rdevelopment.rsnow.weather.SnowWeather;
import org.bukkit.GameMode;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.WeatherType;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Snow;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class PlayerEffects {

    public RSnow plugin;
    public NamespacedKey hiddenKey;
    public Map<UUID, Double> cold = new HashMap<>();
    public Set<UUID> weatherSet = new HashSet<>();
    public Set<String> dryBiomes = Set.of(
            "minecraft:desert", "minecraft:savanna", "minecraft:savanna_plateau", "minecraft:windswept_savanna",
            "minecraft:badlands", "minecraft:eroded_badlands", "minecraft:wooded_badlands");
    public int step = 5;
    public Particle breathParticle = Arrays.stream(Particle.values()).filter(particle -> particle.name().equals("POOF") || particle.name().equals("EXPLOSION_NORMAL")).findFirst().orElseThrow();
    public PotionEffectType slowness = Objects.requireNonNull(PotionEffectType.getByKey(NamespacedKey.minecraft("slowness")));
    public long ticks;

    public PlayerEffects(RSnow plugin) {
        this.plugin = plugin;
        hiddenKey = new NamespacedKey(plugin, "hidden");
    }

    public void quit(Player player) {
        if (cold.remove(player.getUniqueId()) != null) player.setFreezeTicks(0);
        resetWeather(player);
    }

    public void resetWeather(Player player) {
        if (weatherSet.remove(player.getUniqueId())) player.resetPlayerWeather();
    }

    public boolean survival(Player player) {
        return player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE;
    }

    public void tick() {
        ticks++;
        Settings settings = plugin.getSettings();
        SnowBlocks blocks = plugin.getSnowBlocks();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            World world = player.getWorld();
            SnowWeather weather = plugin.getWeathers().get(world.getUID());
            Location location = player.getLocation();
            boolean snowing = weather != null && weather.snowing();
            boolean climate = snowing && settings.climate(location.getBlock());
            boolean outside = climate && blocks.exposed(world, location.getBlockX(), location.getY() + 1, location.getBlockZ());
            if (snowing && settings.particles && !player.getPersistentDataContainer().has(hiddenKey)) {
                flakes(player, weather, settings.particle, weather.particles, 1);
                flakes(player, weather, settings.hazeParticle, weather.haze, 1.6);
            }

            if (ticks % 20 == 0) {
                ClientSky sky = plugin.getClientSky();
                boolean free = player.getPlayerWeather() == null || weatherSet.contains(id);
                if (weather == null && world.hasStorm() && sky != null && sky.players.contains(id)) {
                    if (free) {
                        if (player.getPlayerWeather() != WeatherType.CLEAR) player.setPlayerWeather(WeatherType.CLEAR);
                        weatherSet.add(id);
                    }
                } else if (!settings.clientWeather || !climate || weather.target == null) {
                    resetWeather(player);
                } else if (free) {
                    boolean noRain = true;
                    for (int offsetX = -10; offsetX <= 10 && noRain; offsetX += 10) {
                        for (int offsetZ = -10; offsetZ <= 10 && noRain; offsetZ += 10) {
                            int x = location.getBlockX() + offsetX;
                            int z = location.getBlockZ() + offsetZ;
                            int y = location.getBlockY();
                            if (!world.isChunkLoaded(x >> 4, z >> 4) || world.getTemperature(x, y, z) < 0.15) continue;
                            Keyed type = world.getBiome(x, y, z);
                            String biome = type.getKey().toString();
                            noRain = dryBiomes.contains(biome) || (sky != null && sky.players.contains(id) && sky.biomes.contains(biome));
                        }
                    }
                    WeatherType type = noRain ? WeatherType.DOWNFALL : settings.warmSky;
                    if (player.getPlayerWeather() != type) player.setPlayerWeather(type);
                    weatherSet.add(id);
                }
            }

            if (ticks % step == 0) {
                if (!settings.cold || !survival(player) || player.isDead() || player.hasPermission("rsnow.bypass.cold")) {
                    cold.remove(id);
                } else if (outside || cold.containsKey(id)) {
                    double value = cold.getOrDefault(id, 0.0);
                    boolean heat = player.getEyeLocation().getBlock().getLightFromBlocks() >= settings.heatLight || player.getFireTicks() > 0;
                    double seconds = step / 20.0;
                    if (outside && !heat) {
                        double protection = 0;
                        for (ItemStack item : player.getInventory().getArmorContents()) {
                            if (item == null || item.getType().isAir()) continue;
                            protection += item.getType().name().startsWith("LEATHER_") ? settings.leatherProtection : settings.armorProtection;
                        }
                        double rate = weather.coldRate * (1 + weather.windSpeed() * 0.5) * (player.isInWater() ? settings.wetMultiplier : 1);
                        value += rate * Math.max(0, 1 - protection) * seconds / settings.freezeSeconds;
                    } else {
                        value -= seconds / settings.warmSeconds * (heat ? 2 : 1);
                    }
                    value = Math.max(0.0, Math.min(1.0, value));
                    if (value <= 0) {
                        cold.remove(id);
                    } else {
                        cold.put(id, value);
                        int max = player.getMaxFreezeTicks();
                        int freezeTicks = settings.coldDamage && value >= 1 ? max + step * 2 + 2 : (int) (value * (max - 1));
                        if (player.getFreezeTicks() < freezeTicks) player.setFreezeTicks(freezeTicks);
                        if (settings.breath && outside && ticks % 60 == 0) {
                            Location eye = player.getEyeLocation();
                            Vector view = eye.getDirection();
                            world.spawnParticle(breathParticle, eye.add(view.clone().multiply(0.5)).subtract(0, 0.15, 0), 0, view.getX(), view.getY(), view.getZ(), 0.03);
                        }
                    }
                }

                if (settings.deep && survival(player) && !player.isFlying() && !player.isInsideVehicle() && settings.worldEnabled(world)) {
                    Block feet = location.getBlock();
                    if (feet.getBlockData() instanceof Snow snow && snow.getLayers() >= settings.deepLayers) {
                        player.addPotionEffect(new PotionEffect(slowness, 12, settings.deepLevel - 1, true, false, false));
                    }
                }

                if (outside && settings.push > 0 && weather.windSpeed() > 0.3 && survival(player) && !player.isSneaking()) {
                    player.setVelocity(player.getVelocity().add(new Vector(weather.windX, 0, weather.windZ).multiply(settings.push * 0.1)));
                }
            }

            if (climate && settings.sounds && weather.windSpeed() > settings.soundMinWind && (ticks + player.getEntityId()) % (long) (settings.soundInterval * 20) == 0) {
                double volume = settings.volume * Math.min(1, weather.windSpeed() + 0.3) * (outside ? 1 : settings.indoor);
                player.playSound(player, settings.windSound, SoundCategory.WEATHER, (float) volume, outside ? 0.7f : 0.5f);
            }
        }
    }

    public void flakes(Player player, SnowWeather weather, Particle type, double amount, double windFactor) {
        Settings settings = plugin.getSettings();
        Random random = ThreadLocalRandom.current();
        double exact = amount * settings.density;
        int count = (int) exact + (random.nextDouble() < exact % 1 ? 1 : 0);
        Location eye = player.getEyeLocation();
        World world = player.getWorld();
        Location feet = player.getLocation();
        boolean indoors = !plugin.getSnowBlocks().exposed(world, feet.getBlockX(), feet.getY() + 1, feet.getBlockZ());
        for (int i = 0; i < count; i++) {
            double x = 0;
            double y = 0;
            double z = 0;
            boolean open = false;
            for (int attempt = 0; attempt < 4 && !open; attempt++) {
                double direction = random.nextDouble() * Math.PI * 2;
                double spread = indoors ? random.nextDouble() : Math.sqrt(random.nextDouble());
                x = eye.getX() + Math.cos(direction) * spread * settings.radius - weather.windX * 6;
                z = eye.getZ() + Math.sin(direction) * spread * settings.radius - weather.windZ * 6;
                y = eye.getY() - settings.below + random.nextDouble() * (settings.below + settings.above);
                open = plugin.getSnowBlocks().exposed(world, (int) Math.floor(x), y - 1, (int) Math.floor(z));
            }
            if (!open || !settings.climate(world.getBlockAt((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)))) continue;
            double velocityX = weather.windX * 0.5 * windFactor + random.nextGaussian() * settings.turbulence;
            double velocityZ = weather.windZ * 0.5 * windFactor + random.nextGaussian() * settings.turbulence;
            double velocityY = -settings.fallSpeed * (0.7 + random.nextDouble() * 0.6);
            player.spawnParticle(type, x, y, z, 0, velocityX, velocityY, velocityZ, 1);
        }
    }
}

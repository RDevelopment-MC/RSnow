package net.rdevelopment.rsnow.weather;

import net.rdevelopment.rsnow.config.Settings;
import org.bukkit.World;

import java.util.concurrent.ThreadLocalRandom;

public final class SnowWeather {

    public World world;
    public Preset target;
    public double particles, accumulation, baseWind, coldRate, haze;
    public int maxLayers = 1;
    public double windX, windZ;
    public long remaining;
    public Mode mode;
    public boolean forced;
    public double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
    public long age;

    public SnowWeather(World world, Settings settings) {
        this.world = world;
        mode = settings.mode;
        remaining = seconds(settings.clearMin, settings.clearMax);
    }

    public long seconds(int min, int max) {
        return ThreadLocalRandom.current().nextLong(min, max + 1L) * 20;
    }

    public boolean snowing() {
        return particles > 0.5 || accumulation > 0.02;
    }

    public double windSpeed() {
        return Math.hypot(windX, windZ);
    }

    public void tick(Settings settings) {
        age++;
        if (remaining > 0) remaining--;
        if (forced) {
            if (remaining == 0) {
                forced = false;
                target = null;
                remaining = seconds(settings.clearMin, settings.clearMax);
            }
        } else if (settings.mode != Mode.CYCLE) {
            target = switch (settings.mode) {
                case ALWAYS -> settings.preset(settings.alwaysPreset);
                case VANILLA -> world.hasStorm() ? settings.preset(world.isThundering() ? settings.thunderPreset : settings.rainPreset) : null;
                default -> null;
            };
            remaining = -1;
        } else if (remaining <= 0) {
            Preset next = null;
            if (target == null) {
                double roll = ThreadLocalRandom.current().nextDouble() * settings.presets.values().stream().mapToDouble(Preset::weight).sum();
                for (Preset preset : settings.presets.values()) {
                    roll -= preset.weight();
                    if (preset.weight() > 0 && roll <= 0) {
                        next = preset;
                        break;
                    }
                }
            }
            target = next;
            remaining = next == null ? seconds(settings.clearMin, settings.clearMax) : seconds(next.minSeconds(), next.maxSeconds());
        }
        double fade = 1 - Math.exp(-3 / (settings.transition * 20));
        particles += ((target == null ? 0 : target.particles()) - particles) * fade;
        accumulation += ((target == null ? 0 : target.accumulation()) - accumulation) * fade;
        baseWind += ((target == null ? 0 : target.wind()) - baseWind) * fade;
        coldRate += ((target == null ? 0 : target.cold()) - coldRate) * fade;
        haze += ((target == null ? 0 : target.haze()) - haze) * fade;
        if (target != null) maxLayers = target.maxLayers();

        double time = age / 20.0;
        angle += Math.toRadians(settings.turnSpeed) / 20 * Math.sin(time / 37) * 1.5;
        double wave = Math.PI * 2 * time / settings.gustSeconds;
        double gust = 1 + settings.gustStrength * (0.6 * Math.sin(wave) + 0.4 * Math.sin(wave * 2.37 + 1));
        windX = Math.cos(angle) * baseWind * gust;
        windZ = Math.sin(angle) * baseWind * gust;
    }
}

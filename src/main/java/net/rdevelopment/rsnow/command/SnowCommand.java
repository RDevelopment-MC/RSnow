package net.rdevelopment.rsnow.command;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.rdevelopment.rsnow.RSnow;
import net.rdevelopment.rsnow.config.Settings;
import net.rdevelopment.rsnow.snow.ChunkData;
import net.rdevelopment.rsnow.snow.SnowBlocks;
import net.rdevelopment.rsnow.weather.Mode;
import net.rdevelopment.rsnow.weather.Preset;
import net.rdevelopment.rsnow.weather.SnowWeather;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Snow;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

public class SnowCommand implements TabExecutor {

    public RSnow plugin;

    public SnowCommand(RSnow plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NonNull [] args) {
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("toggle")) {
            if (!sender.hasPermission("rsnow.toggle")) {
                plugin.send(sender, "no-permission");
            } else if (!(sender instanceof Player player)) {
                plugin.send(sender, "players-only");
            } else {
                PersistentDataContainer container = player.getPersistentDataContainer();
                boolean wasHidden = container.has(plugin.getPlayerEffects().hiddenKey);
                if (wasHidden) container.remove(plugin.getPlayerEffects().hiddenKey);
                else container.set(plugin.getPlayerEffects().hiddenKey, PersistentDataType.BYTE, (byte) 1);
                plugin.send(player, wasHidden ? "toggle-on" : "toggle-off");
            }
            return true;
        }
        if (!sender.hasPermission("rsnow.admin")) {
            plugin.send(sender, "no-permission");
            return true;
        }
        Settings settings = plugin.getSettings();
        switch (sub) {
            case "start" -> {
                String name = args.length > 1 ? args[1] : "moderate";
                Preset preset = settings.preset(name);
                if (preset == null) {
                    plugin.send(sender, "unknown-preset", Placeholder.unparsed("preset", name));
                    return true;
                }
                long seconds = 0;
                if (args.length > 2) {
                    try {
                        seconds = Math.clamp(Long.parseLong(args[2]), 0L, 100_000_000L);
                    } catch (NumberFormatException exception) {
                        plugin.send(sender, "bad-number");
                        return true;
                    }
                }
                SnowWeather weather = weather(sender, args, 3);
                if (weather == null) return true;
                weather.target = preset;
                weather.forced = true;
                weather.remaining = seconds == 0 ? -1 : seconds * 20;
                plugin.send(sender, "started", Placeholder.unparsed("preset", preset.name()), Placeholder.unparsed("world", weather.world.getName()));
            }
            case "stop" -> {
                SnowWeather weather = weather(sender, args, 1);
                if (weather == null) return true;
                weather.target = null;
                weather.forced = settings.mode != Mode.CYCLE;
                weather.remaining = weather.forced ? -1 : weather.seconds(settings.clearMin, settings.clearMax);
                plugin.send(sender, "stopped", Placeholder.unparsed("world", weather.world.getName()));
            }
            case "info" -> {
                SnowWeather weather = weather(sender, args, 1);
                if (weather == null) return true;
                int tracked = plugin.getSnowBlocks().chunks.values().stream()
                        .filter(data -> data.chunk.getWorld().equals(weather.world))
                        .mapToInt(data -> data.blocks.size())
                        .sum();
                plugin.send(sender, "info", Placeholder.unparsed("world", weather.world.getName()), Placeholder.unparsed("preset", weather.target == null ? plugin.raw("clear") : weather.target.name()), Placeholder.unparsed("intensity", String.valueOf(Math.round(weather.accumulation * 100))), Placeholder.unparsed("wind", String.valueOf(Math.round(weather.windSpeed() * 100))), Placeholder.unparsed("left", weather.remaining < 0 ? "∞" : String.valueOf(weather.remaining / 20)), Placeholder.unparsed("blocks", String.valueOf(tracked)));
            }
            case "world" -> {
                String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
                String name = args.length > 2 ? args[2] : sender instanceof Player player ? player.getWorld().getName() : null;
                if (!action.equals("enable") && !action.equals("disable")) {
                    plugin.send(sender, "help");
                    return true;
                }
                if (name == null) {
                    plugin.send(sender, "unknown-world");
                    return true;
                }
                FileConfiguration config = plugin.getConfig();
                List<String> enabled = new ArrayList<>(config.getStringList("worlds.enabled"));
                List<String> disabled = new ArrayList<>(config.getStringList("worlds.disabled"));
                if (action.equals("disable")) {
                    if (!disabled.contains(name)) disabled.add(name);
                } else {
                    disabled.remove(name);
                    if (!enabled.contains("*") && !enabled.contains(name)) enabled.add(name);
                }
                config.set("worlds.enabled", enabled);
                config.set("worlds.disabled", disabled);
                plugin.saveConfig();
                plugin.applyConfig();
                plugin.send(sender, action.equals("disable") ? "world-disabled" : "world-enabled", Placeholder.unparsed("world", name));
            }
            case "melt" -> {
                SnowBlocks blocks = plugin.getSnowBlocks();
                int restored = 0;
                for (ChunkData data : List.copyOf(blocks.chunks.values())) {
                    for (Map.Entry<Integer, Integer> entry : Map.copyOf(data.blocks).entrySet()) {
                        Block block = blocks.block(data, entry.getKey());
                        int original = entry.getValue();
                        if (original == blocks.waterCode) {
                            if (block.getType() != Material.ICE) continue;
                        } else if (!(block.getBlockData() instanceof Snow snow) || (original > 0 && original < blocks.plantCode && snow.getLayers() <= original)) {
                            continue;
                        }
                        block.setBlockData(blocks.originalData(original), true);
                        restored++;
                    }
                    data.blocks.clear();
                    data.dirty = true;
                    blocks.save(data);
                }
                plugin.send(sender, "melted", Placeholder.unparsed("count", String.valueOf(restored)));
            }
            case "menu" -> {
                if (sender instanceof Player player) plugin.getConfigMenu().open(player, "");
                else plugin.send(sender, "players-only");
            }
            case "reload" -> {
                plugin.reloadConfig();
                plugin.applyConfig();
                plugin.getUpdateChecker().start();
                plugin.send(sender, "reloaded");
            }
            case "version" -> {
                plugin.send(sender, "update-checking");
                plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> plugin.getUpdateChecker().check(sender));
            }
            case "set" -> {
                FileConfiguration config = plugin.getConfig();
                Object old = args.length < 3 ? null : config.get(args[1]);
                if (old == null || old instanceof ConfigurationSection || args[1].equals("version")) {
                    plugin.send(sender, "bad-key");
                    return true;
                }
                String raw = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                Object value;
                try {
                    value = switch (old) {
                        case Boolean ignored -> {
                            if (!raw.equalsIgnoreCase("true") && !raw.equalsIgnoreCase("false")) throw new IllegalArgumentException(raw);
                            yield Boolean.valueOf(raw);
                        }
                        case Integer ignored -> Integer.valueOf(raw);
                        case Number ignored -> {
                            double parsed = Double.parseDouble(raw);
                            if (!Double.isFinite(parsed)) throw new IllegalArgumentException(raw);
                            yield parsed;
                        }
                        case List<?> ignored -> raw.equals("[]") ? List.of() : Arrays.asList(raw.split("[,\\s]+"));
                        default -> raw;
                    };
                } catch (IllegalArgumentException exception) {
                    plugin.send(sender, "bad-key");
                    return true;
                }
                config.set(args[1], value);
                plugin.saveConfig();
                plugin.applyConfig();
                plugin.send(sender, "set", Placeholder.unparsed("key", args[1]), Placeholder.unparsed("value", raw));
            }
            default -> plugin.send(sender, "help");
        }
        return true;
    }

    public SnowWeather weather(CommandSender sender, String[] args, int index) {
        World world = args.length > index ? Bukkit.getWorld(args[index]) : sender instanceof Player player ? player.getWorld() : Bukkit.getWorlds().getFirst();
        SnowWeather weather = world == null ? null : plugin.getWeathers().get(world.getUID());
        if (weather == null) plugin.send(sender, "unknown-world");
        return weather;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NonNull [] args) {
        boolean admin = sender.hasPermission("rsnow.admin");
        Stream<String> options = Stream.empty();
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            options = admin ? Stream.of("start", "stop", "info", "world", "melt", "menu", "set", "reload", "version", "toggle") : Stream.of("toggle");
        } else if (admin) {
            Stream<String> worlds = Bukkit.getWorlds().stream().map(World::getName);
            FileConfiguration config = plugin.getConfig();
            if (sub.equals("start")) {
                if (args.length == 2) options = plugin.getSettings().presets.keySet().stream();
                else if (args.length == 3) options = Stream.of("60", "300", "600");
                else if (args.length == 4) options = worlds;
            } else if ((sub.equals("stop") || sub.equals("info")) && args.length == 2) {
                options = worlds;
            } else if (sub.equals("world")) {
                if (args.length == 2) options = Stream.of("enable", "disable");
                else if (args.length == 3) options = worlds;
            } else if (sub.equals("set")) {
                if (args.length == 2) {
                    options = config.getKeys(true).stream().filter(key -> !config.isConfigurationSection(key) && !key.equals("version"));
                } else if (args.length == 3 && config.get(args[1]) instanceof Boolean) {
                    options = Stream.of("true", "false");
                } else if (args.length == 3 && config.contains(args[1])) {
                    options = Stream.of(String.valueOf(config.get(args[1])));
                }
            }
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}

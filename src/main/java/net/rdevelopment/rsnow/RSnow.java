package net.rdevelopment.rsnow;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.rdevelopment.rsnow.command.SnowCommand;
import net.rdevelopment.rsnow.config.Settings;
import net.rdevelopment.rsnow.listener.SnowListener;
import net.rdevelopment.rsnow.menu.ConfigMenu;
import net.rdevelopment.rsnow.packet.BiomePackets;
import net.rdevelopment.rsnow.player.PlayerEffects;
import net.rdevelopment.rsnow.snow.SnowBlocks;
import net.rdevelopment.rsnow.update.UpdateChecker;
import net.rdevelopment.rsnow.weather.ClientSky;
import net.rdevelopment.rsnow.weather.SnowWeather;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.SimplePie;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Level;

public class RSnow extends JavaPlugin {

    public Settings settings;
    public YamlConfiguration messages;
    public Map<UUID, SnowWeather> weathers = new HashMap<>();
    public SnowBlocks snowBlocks;
    public PlayerEffects playerEffects;
    public ConfigMenu configMenu;
    public UpdateChecker updateChecker;
    public Metrics metrics;
    public int metricsId = 35877;
    public ClientSky clientSky;
    public Object biomePackets;

    @Override
    public void onEnable() {
        String banner = """
                 ██▀███    ██████  ███▄    █  ▒█████   █     █░
                ▓██ ▒ ██▒▒██    ▒  ██ ▀█   █ ▒██▒  ██▒▓█░ █ ░█░
                ▓██ ░▄█ ▒░ ▓██▄   ▓██  ▀█ ██▒▒██░  ██▒▒█░ █ ░█
                ▒██▀▀█▄    ▒   ██▒▓██▒  ▐▌██▒▒██   ██░░█░ █ ░█
                ░██▓ ▒██▒▒██████▒▒▒██░   ▓██░░ ████▓▒░░░██▒██▓
                ░ ▒▓ ░▒▓░▒ ▒▓▒ ▒ ░░ ▒░   ▒ ▒ ░ ▒░▒░▒░ ░ ▓░▒ ▒
                  ░▒ ░ ▒░░ ░▒  ░ ░░ ░░   ░ ▒░  ░ ▒ ▒░   ▒ ░ ░
                  ░░   ░ ░  ░  ░     ░   ░ ░ ░ ░ ░ ▒    ░   ░
                   ░           ░           ░     ░ ░      ░
                """;
        ConsoleCommandSender console = getServer().getConsoleSender();
        console.sendMessage(Component.empty());
        for (String line : banner.lines().toList()) console.sendMessage(MiniMessage.miniMessage().deserialize("<gradient:#38BDF8:#FFFFFF>" + line));
        console.sendMessage(Component.empty());
        console.sendMessage(MiniMessage.miniMessage().deserialize("<gradient:#38BDF8:#FFFFFF>Made by Roland882 | v" + getPluginMeta().getVersion()));
        console.sendMessage(Component.empty());
        saveDefaultConfig();
        applyConfig();
        snowBlocks = new SnowBlocks(this);
        playerEffects = new PlayerEffects(this);
        try {
            clientSky = new ClientSky(getResource("biome-colors.txt"));
        } catch (IOException exception) {
            getLogger().log(Level.WARNING, "Could not read biome-colors.txt", exception);
        }
        if (clientSky != null && getServer().getPluginManager().isPluginEnabled("packetevents") && PacketEvents.getAPI().getServerManager().getVersion().isNewerThanOrEquals(ServerVersion.V_1_20_5)) {
            biomePackets = new BiomePackets(this);
            getLogger().info("PacketEvents found, weather.cold-client-biomes is available.");
        } else if (settings.clientBiomes) {
            getLogger().warning("weather.cold-client-biomes needs Paper 1.20.5 or newer and the PacketEvents plugin, it is off for now.");
        }
        configMenu = new ConfigMenu(this);
        updateChecker = new UpdateChecker(this);
        getServer().getPluginManager().registerEvents(new SnowListener(this), this);
        getServer().getPluginManager().registerEvents(configMenu, this);
        PluginCommand command = Objects.requireNonNull(getCommand("rsnow"));
        SnowCommand executor = new SnowCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
        for (World world : getServer().getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) snowBlocks.load(chunk);
        }
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (World world : getServer().getWorlds()) {
                if (settings.worldEnabled(world)) {
                    weathers.computeIfAbsent(world.getUID(), ignored -> new SnowWeather(world, settings)).tick(settings);
                } else {
                    weathers.remove(world.getUID());
                }
            }
            snowBlocks.tick();
            playerEffects.tick();
        }, 1, 1);
        getServer().getScheduler().runTaskTimer(this, snowBlocks::saveAll, 600, 600);
        updateChecker.start();
        if (metricsId > 0 && getConfig().getBoolean("metrics")) {
            metrics = new Metrics(this, metricsId);
            metrics.addCustomChart(new SimplePie("language", () -> getConfig().getString("language", "en")));
            metrics.addCustomChart(new SimplePie("weather_mode", () -> settings.mode.name()));
            metrics.addCustomChart(new SimplePie("accumulation", () -> String.valueOf(settings.accumulate)));
        }
        getServer().getConsoleSender().sendMessage(MiniMessage.miniMessage().deserialize(raw("prefix") + "<#BAE6FD>Version " + getPluginMeta().getVersion() + " enabled."));
    }

    @Override
    public void onDisable() {
        if (metrics != null) metrics.shutdown();
        if (updateChecker != null) updateChecker.stop();
        if (snowBlocks != null) snowBlocks.saveAll();
        if (playerEffects != null) getServer().getOnlinePlayers().forEach(playerEffects::quit);
        if (biomePackets != null) PacketEvents.getAPI().getEventManager().unregisterListener(((BiomePackets) biomePackets).handle);
    }

    public void applyConfig() {
        FileConfiguration config = getConfig();
        Configuration defaultConfig = config.getDefaults();
        if (defaultConfig != null) {
            boolean presets = config.isConfigurationSection("presets");
            int version = defaultConfig.getInt("version");
            boolean outdated = config.getInt("version") < version;
            if (outdated) config.set("version", version);
            List<String> added = new ArrayList<>();
            for (String path : defaultConfig.getKeys(true)) {
                if (config.isSet(path) || (presets && path.startsWith("presets."))) continue;
                boolean section = defaultConfig.isConfigurationSection(path);
                if (section) config.createSection(path);
                else config.set(path, defaultConfig.get(path));
                config.setComments(path, defaultConfig.getComments(path));
                config.setInlineComments(path, defaultConfig.getInlineComments(path));
                if (!section) added.add(path);
            }
            if (outdated || !added.isEmpty()) saveConfig();
            if (outdated) getLogger().info("Updated config.yml to version " + version + ".");
            if (!added.isEmpty()) getLogger().info("Added new options to config.yml: " + String.join(", ", added));
        }
        settings = new Settings(config, getLogger());
        for (SnowWeather weather : weathers.values()) {
            if (weather.target != null) weather.target = settings.preset(weather.target.name());
            if (weather.mode != settings.mode) {
                weather.mode = settings.mode;
                weather.forced = false;
                weather.remaining = weather.seconds(settings.clearMin, settings.clearMax);
            }
        }
        for (String bundled : List.of("messages_en.yml", "messages_hu.yml")) {
            File file = new File(getDataFolder(), bundled);
            if (!file.exists()) {
                saveResource(bundled, false);
                continue;
            }
            try (Reader reader = Objects.requireNonNull(getTextResource(bundled))) {
                YamlConfiguration latest = YamlConfiguration.loadConfiguration(reader);
                YamlConfiguration stored = YamlConfiguration.loadConfiguration(file);
                int version = latest.getInt("version");
                if (stored.getInt("version") >= version) continue;
                for (String key : latest.getKeys(false)) {
                    if (!key.equals("help") && !key.equals("version") && stored.isSet(key)) continue;
                    stored.set(key, latest.get(key));
                    stored.setComments(key, latest.getComments(key));
                }
                stored.save(file);
                getLogger().info("Updated " + bundled + " to version " + version + ", new messages and the help were added.");
            } catch (IOException exception) {
                getLogger().log(Level.WARNING, "Failed to update " + bundled, exception);
            }
        }
        String name = "messages_" + getConfig().getString("language", "en") + ".yml";
        messages = YamlConfiguration.loadConfiguration(new File(getDataFolder(), name));
        Reader defaults = Objects.requireNonNullElseGet(getTextResource(name), () -> Objects.requireNonNull(getTextResource("messages_en.yml")));
        messages.setDefaults(YamlConfiguration.loadConfiguration(defaults));
    }

    public String raw(String key) {
        return Objects.requireNonNullElse(messages.getString(key), key);
    }

    public void send(CommandSender receiver, String key, TagResolver... tags) {
        receiver.sendMessage(MiniMessage.miniMessage().deserialize(raw("prefix") + raw(key), tags));
    }

    public Settings getSettings() {
        return settings;
    }

    public Map<UUID, SnowWeather> getWeathers() {
        return weathers;
    }

    public SnowBlocks getSnowBlocks() {
        return snowBlocks;
    }

    public PlayerEffects getPlayerEffects() {
        return playerEffects;
    }

    public UpdateChecker getUpdateChecker() {
        return updateChecker;
    }

    public ClientSky getClientSky() {
        return clientSky;
    }

    public ConfigMenu getConfigMenu() {
        return configMenu;
    }
}

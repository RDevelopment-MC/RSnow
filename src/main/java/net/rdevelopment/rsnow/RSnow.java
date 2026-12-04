package net.rdevelopment.rsnow;

import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.rdevelopment.rsnow.command.SnowCommand;
import net.rdevelopment.rsnow.config.Settings;
import net.rdevelopment.rsnow.listener.SnowListener;
import net.rdevelopment.rsnow.menu.ConfigMenu;
import net.rdevelopment.rsnow.player.PlayerEffects;
import net.rdevelopment.rsnow.snow.SnowBlocks;
import net.rdevelopment.rsnow.update.UpdateChecker;
import net.rdevelopment.rsnow.weather.SnowWeather;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.SimplePie;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.Reader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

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
        for (String line : banner.lines().toList()) getServer().getConsoleSender().sendMessage(MiniMessage.miniMessage().deserialize("<gradient:#38BDF8:#FFFFFF>" + line));
        saveDefaultConfig();
        applyConfig();
        snowBlocks = new SnowBlocks(this);
        playerEffects = new PlayerEffects(this);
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
        if (updateChecker != null) {
            updateChecker.stop();
            updateChecker.client.shutdownNow();
        }
        if (snowBlocks != null) snowBlocks.saveAll();
        if (playerEffects != null) getServer().getOnlinePlayers().forEach(playerEffects::quit);
    }

    public void applyConfig() {
        settings = new Settings(getConfig(), getLogger());
        for (SnowWeather weather : weathers.values()) {
            if (weather.target != null) weather.target = settings.preset(weather.target.name());
            if (weather.mode != settings.mode) {
                weather.mode = settings.mode;
                weather.forced = false;
                weather.remaining = weather.seconds(settings.clearMin, settings.clearMax);
            }
        }
        for (String bundled : List.of("messages_en.yml", "messages_hu.yml")) {
            if (!new File(getDataFolder(), bundled).exists()) saveResource(bundled, false);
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

    public ConfigMenu getConfigMenu() {
        return configMenu;
    }
}

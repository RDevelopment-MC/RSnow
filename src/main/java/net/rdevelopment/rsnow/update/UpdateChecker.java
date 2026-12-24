package net.rdevelopment.rsnow.update;

import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.rdevelopment.rsnow.RSnow;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.logging.Level;

public class UpdateChecker {

    public RSnow plugin;
    public URI url = URI.create("https://roland882.dev/updatechecker/rsnow.yml");
    public HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();
    public BukkitTask task;
    public String latest;
    public String download;
    public List<String> changelog = List.of();
    public boolean available;

    public UpdateChecker(RSnow plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        if (!plugin.getConfig().getBoolean("update-checker.enabled")) return;
        long interval = Math.max(1, plugin.getConfig().getInt("update-checker.interval-hours")) * 72000L;
        task = plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin, () -> check(null), 0L, interval);
    }

    public void check(CommandSender requester) {
        HttpRequest request = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(10)).header("User-Agent", "RSnow-UpdateChecker/" + plugin.getPluginMeta().getVersion()).GET().build();
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                plugin.getLogger().warning("Could not check for updates, the update server answered with HTTP " + response.statusCode() + ".");
                fail(requester);
                return;
            }
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(response.body());
            String version = yaml.getString("latestVersion");
            if (version == null || version.isBlank()) {
                plugin.getLogger().warning("Could not check for updates, the update file has no latestVersion.");
                fail(requester);
                return;
            }
            String link = yaml.getString("download");
            List<String> notes = yaml.getStringList("changelog");
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                download = link;
                changelog = notes;
                if (version.equals(latest)) {
                    if (requester != null) report(requester);
                    return;
                }
                latest = version;
                String current = plugin.getPluginMeta().getVersion();
                String[] latestParts = version.split("-", 2)[0].split("\\.");
                String[] currentParts = current.split("-", 2)[0].split("\\.");
                int compare = 0;
                for (int i = 0; compare == 0 && i < Math.max(latestParts.length, currentParts.length); i++) compare = Integer.compare(part(latestParts, i), part(currentParts, i));
                available = compare > 0 || compare == 0 && current.contains("-") && !version.contains("-");
                if (!available) {
                    plugin.getLogger().info("RSnow is up to date (" + current + ", latest " + version + ").");
                    if (requester != null) report(requester);
                    return;
                }
                plugin.getLogger().info("A new version of RSnow is available: " + version + " (you are running " + current + ")." + (download == null ? "" : " Download: " + download));
                for (String line : changelog) plugin.getLogger().info(" - " + MiniMessage.miniMessage().stripTags(line));
                for (Player player : plugin.getServer().getOnlinePlayers()) if (player != requester && player.hasPermission("rsnow.admin")) report(player);
                if (requester != null) report(requester);
            });
        } catch (IOException | InvalidConfigurationException exception) {
            plugin.getLogger().log(Level.WARNING, "Could not check for updates", exception);
            fail(requester);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    public void fail(CommandSender requester) {
        if (requester != null && plugin.isEnabled()) plugin.getServer().getScheduler().runTask(plugin, () -> plugin.send(requester, "update-failed"));
    }

    public int part(String[] parts, int index) {
        if (index >= parts.length) return 0;
        String digits = parts[index].replaceAll("\\D", "");
        return digits.isEmpty() ? 0 : Integer.parseInt(digits);
    }

    public void report(CommandSender sender) {
        String current = plugin.getPluginMeta().getVersion();
        if (!available) {
            plugin.send(sender, "update-current", Placeholder.unparsed("current", current));
            return;
        }
        plugin.send(sender, "update-available", Placeholder.unparsed("current", current), Placeholder.unparsed("latest", latest));
        if (download != null) plugin.send(sender, "update-download", Placeholder.unparsed("url", download), Placeholder.styling("link", ClickEvent.openUrl(download)));
        for (String line : changelog) plugin.send(sender, "update-changelog", Placeholder.unparsed("line", line));
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
    }
}

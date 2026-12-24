package net.rdevelopment.rsnow.listener;

import net.rdevelopment.rsnow.RSnow;
import net.rdevelopment.rsnow.config.Settings;
import net.rdevelopment.rsnow.snow.SnowBlocks;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Snow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.event.world.WorldUnloadEvent;

import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;

public class SnowListener implements Listener {

    public RSnow plugin;
    public Particle footprintParticle = Arrays.stream(Particle.values()).filter(particle -> particle.name().equals("BLOCK") || particle.name().equals("BLOCK_CRACK")).findFirst().orElseThrow();

    public SnowListener(RSnow plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        plugin.getSnowBlocks().load(event.getChunk());
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        plugin.getSnowBlocks().unload(event.getChunk());
    }

    @EventHandler
    public void onWorldSave(WorldSaveEvent event) {
        plugin.getSnowBlocks().saveAll();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWorldUnload(WorldUnloadEvent event) {
        for (Chunk chunk : event.getWorld().getLoadedChunks()) plugin.getSnowBlocks().unload(chunk);
        plugin.getWeathers().remove(event.getWorld().getUID());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        plugin.getSnowBlocks().forget(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        plugin.getSnowBlocks().forget(event.getBlock());
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!plugin.getUpdateChecker().available || !player.hasPermission("rsnow.admin") || !plugin.getConfig().getBoolean("update-checker.notify-admins")) return;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) plugin.getUpdateChecker().report(player);
        }, 40L);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        plugin.getPlayerEffects().quit(event.getPlayer());
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        plugin.getPlayerEffects().cold.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Settings settings = plugin.getSettings();
        if (!settings.footprints || !event.hasChangedBlock()) return;
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.SPECTATOR || player.isFlying() || player.isInsideVehicle()) return;
        Block block = event.getTo().getBlock();
        if (!(block.getBlockData() instanceof Snow snow) || !settings.worldEnabled(block.getWorld())) return;
        if (settings.footprintParticles) player.getWorld().spawnParticle(footprintParticle, event.getTo().clone().add(0, 0.1, 0), 4, 0.2, 0.05, 0.2, 0, snow);
        SnowBlocks blocks = plugin.getSnowBlocks();
        if (ThreadLocalRandom.current().nextDouble() >= settings.footprintChance || !blocks.isTracked(block)) return;
        int original = blocks.chunks.get(blocks.key(block)).blocks.get(blocks.position(block));
        int floor = Math.max(settings.footprintMinLayers, original < blocks.plantCode ? original : 1);
        if (snow.getLayers() <= floor) return;
        snow.setLayers(snow.getLayers() - 1);
        block.setBlockData(snow, false);
    }
}

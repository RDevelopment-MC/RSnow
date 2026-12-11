package net.rdevelopment.rsnow.menu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.rdevelopment.rsnow.RSnow;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class ConfigMenu implements Listener {

    public RSnow plugin;
    public int backSlot = 49;

    public ConfigMenu(RSnow plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, String path) {
        ConfigurationSection section = path.isEmpty() ? plugin.getConfig() : plugin.getConfig().getConfigurationSection(path);
        if (section == null) return;
        MenuHolder holder = new MenuHolder(path);
        holder.inventory = Bukkit.createInventory(holder, 54, MiniMessage.miniMessage().deserialize(plugin.raw("menu-title"), Placeholder.unparsed("path", path.isEmpty() ? "" : "» " + path)));
        for (String key : section.getKeys(false)) {
            if (holder.keys.size() >= 45) break;
            if (key.equals("version")) continue;
            holder.keys.add(path.isEmpty() ? key : path + "." + key);
        }
        fill(holder);
        player.openInventory(holder.inventory);
    }

    public void fill(MenuHolder holder) {
        MiniMessage mini = MiniMessage.miniMessage();
        for (int slot = 0; slot < holder.keys.size(); slot++) {
            String key = holder.keys.get(slot);
            Object value = plugin.getConfig().get(key);
            List<Component> lore = new ArrayList<>();
            for (String line : plugin.getConfig().getComments(key)) {
                if (line != null && !line.isBlank() && !line.contains("====")) lore.add(text(Component.text(line.strip(), NamedTextColor.GRAY)));
            }
            Material icon;
            switch (value) {
                case ConfigurationSection ignored -> {
                    icon = Material.CHEST;
                    lore.add(text(mini.deserialize(plugin.raw("menu-open"))));
                }
                case Boolean flag -> {
                    icon = flag ? Material.LIME_DYE : Material.GRAY_DYE;
                    lore.add(text(Component.text("= " + flag, NamedTextColor.GRAY)));
                    lore.add(text(mini.deserialize(plugin.raw("menu-toggle"))));
                }
                case Number number -> {
                    icon = Material.SNOWBALL;
                    lore.add(text(Component.text("= " + number, NamedTextColor.GRAY)));
                    lore.add(text(mini.deserialize(plugin.raw("menu-number"))));
                }
                case null, default -> {
                    icon = Material.PAPER;
                    lore.add(text(Component.text("= " + value, NamedTextColor.GRAY)));
                    lore.add(text(mini.deserialize(plugin.raw("menu-command"), Placeholder.unparsed("key", key))));
                }
            }
            Component name = Component.text(key.substring(key.lastIndexOf('.') + 1), TextColor.color(0x38BDF8));
            holder.inventory.setItem(slot, item(icon, text(name), lore));
        }
        if (!holder.path.isEmpty()) holder.inventory.setItem(backSlot, item(Material.ARROW, text(mini.deserialize(plugin.raw("menu-back"))), List.of()));
    }

    public ItemStack item(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.displayName(name);
            meta.lore(lore);
        });
        return item;
    }

    public Component text(Component component) {
        return component.decoration(TextDecoration.ITALIC, false);
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof MenuHolder) event.setCancelled(true);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof MenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !player.hasPermission("rsnow.admin")) return;
        int slot = event.getRawSlot();
        if (slot == backSlot && !holder.path.isEmpty()) {
            int dot = holder.path.lastIndexOf('.');
            open(player, dot < 0 ? "" : holder.path.substring(0, dot));
            return;
        }
        if (slot < 0 || slot >= holder.keys.size()) return;
        String key = holder.keys.get(slot);
        switch (plugin.getConfig().get(key)) {
            case ConfigurationSection ignored -> {
                open(player, key);
                return;
            }
            case Boolean flag -> plugin.getConfig().set(key, !flag);
            case Number number -> {
                BigDecimal value = new BigDecimal(number.toString());
                BigDecimal step = number instanceof Integer || value.abs().compareTo(BigDecimal.TEN) >= 0 ? BigDecimal.ONE : value.abs().compareTo(BigDecimal.ONE) >= 0 ? new BigDecimal("0.1") : new BigDecimal("0.01");
                if (event.isShiftClick()) step = step.multiply(BigDecimal.TEN);
                value = event.isRightClick() ? value.subtract(step) : value.add(step);
                if (!key.equals("climate.max-temperature")) value = value.max(BigDecimal.ZERO);
                if (number instanceof Integer) plugin.getConfig().set(key, value.intValue());
                else plugin.getConfig().set(key, value.doubleValue());
            }
            case null, default -> {
                return;
            }
        }
        plugin.saveConfig();
        plugin.applyConfig();
        fill(holder);
    }
}

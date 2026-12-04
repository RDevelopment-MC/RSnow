package net.rdevelopment.rsnow.menu;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class MenuHolder implements InventoryHolder {

    public String path;
    public List<String> keys = new ArrayList<>();
    public Inventory inventory;

    public MenuHolder(String path) {
        this.path = path;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}

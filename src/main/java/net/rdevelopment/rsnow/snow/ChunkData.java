package net.rdevelopment.rsnow.snow;

import org.bukkit.Chunk;

import java.util.HashMap;
import java.util.Map;

public class ChunkData {

    public Chunk chunk;
    public Map<Integer, Integer> blocks = new HashMap<>();
    public boolean dirty;

    public ChunkData(Chunk chunk) {
        this.chunk = chunk;
    }
}

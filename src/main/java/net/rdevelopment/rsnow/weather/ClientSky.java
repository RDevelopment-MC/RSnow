package net.rdevelopment.rsnow.weather;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ClientSky {

    public Set<UUID> players = Collections.synchronizedSet(new HashSet<>());
    public Set<String> biomes = ConcurrentHashMap.newKeySet();
    public Map<String, int[]> colors = new HashMap<>();

    public ClientSky(InputStream table) throws IOException {
        if (table == null) return;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(table, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] parts = line.trim().split(" +");
                if (parts.length != 4) continue;
                colors.put(parts[0], new int[]{Integer.parseInt(parts[1], 16), Integer.parseInt(parts[2], 16), Integer.parseInt(parts[3], 16)});
            }
        }
    }
}

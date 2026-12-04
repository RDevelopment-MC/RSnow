package net.rdevelopment.rsnow.snow;

import java.util.UUID;

public record ChunkKey(UUID world, int x, int z) { }

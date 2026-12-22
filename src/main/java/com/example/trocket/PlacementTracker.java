package com.example.trocket;

import org.bukkit.block.Block;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public final class PlacementTracker {
    private record BlockKey(UUID worldId, int x, int y, int z) {}
    private record PlacementRecord(UUID playerUuid, long placedTimeMs) {}

    private final TRocketConfig config;
    private final Map<BlockKey, PlacementRecord> placedBlocks = new HashMap<>();

    public PlacementTracker(TRocketConfig config) {
        this.config = config;
    }

    public void record(Block block, UUID playerUuid) {
        BlockKey key = new BlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        placedBlocks.put(key, new PlacementRecord(playerUuid, System.currentTimeMillis()));
    }

    public void remove(Block block) {
        BlockKey key = new BlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        placedBlocks.remove(key);
    }

    public boolean wasPlacedBy(Block block, UUID playerUuid) {
        BlockKey key = new BlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        PlacementRecord record = placedBlocks.get(key);
        if (record == null) {
            return false;
        }
        long maxAgeMs = config.buildWindowSeconds * 1000L;
        if (System.currentTimeMillis() - record.placedTimeMs() > maxAgeMs) {
            placedBlocks.remove(key);
            return false;
        }
        return record.playerUuid().equals(playerUuid);
    }

    public void cleanup() {
        long now = System.currentTimeMillis();
        long maxAgeMs = config.buildWindowSeconds * 1000L;
        Iterator<Map.Entry<BlockKey, PlacementRecord>> it = placedBlocks.entrySet().iterator();
        while (it.hasNext()) {
            if (now - it.next().getValue().placedTimeMs() > maxAgeMs) {
                it.remove();
            }
        }
    }

    public void clear() {
        placedBlocks.clear();
    }
}

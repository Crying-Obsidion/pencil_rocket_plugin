package com.example.trocket;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class InvertedTDetector {
    private static final int[][] HORIZONTAL_AXES = new int[][]{{1, 0}, {0, 1}};

    private final TRocketConfig config;
    private final PlacementTracker placementTracker;
    private final RocketManager rocketManager;
    private final Map<UUID, Long> lastLaunchMs = new HashMap<>();

    public InvertedTDetector(TRocketConfig config, PlacementTracker placementTracker, RocketManager rocketManager) {
        this.config = config;
        this.placementTracker = placementTracker;
        this.rocketManager = rocketManager;
    }

    public void clearCooldowns() {
        lastLaunchMs.clear();
    }

    public void checkAndSpawn(Player player, Block placedBlock) {
        if (!config.enabled) {
            return;
        }

        UUID playerUuid = player.getUniqueId();
        placementTracker.record(placedBlock, playerUuid);

        if (config.requireSneaking && !player.isSneaking()) {
            return;
        }

        long now = System.currentTimeMillis();
        Long last = lastLaunchMs.get(playerUuid);
        if (last != null && now - last < config.cooldownSeconds * 1000L) {
            return;
        }

        World world = placedBlock.getWorld();
        int px = placedBlock.getX();
        int py = placedBlock.getY();
        int pz = placedBlock.getZ();

        for (int[] axis : HORIZONTAL_AXES) {
            int ax = axis[0];
            int az = axis[1];

            int[][] candidateCenters = new int[][]{
                    {px, py - 2, pz},
                    {px, py - 1, pz},
                    {px, py, pz},
                    {px - ax, py, pz - az},
                    {px + ax, py, pz + az}
            };

            for (int[] c : candidateCenters) {
                Block center = world.getBlockAt(c[0], c[1], c[2]);
                Block[] positions = new Block[]{
                        world.getBlockAt(c[0] - ax, c[1], c[2] - az),
                        center,
                        world.getBlockAt(c[0] + ax, c[1], c[2] + az),
                        world.getBlockAt(c[0], c[1] + 1, c[2]),
                        world.getBlockAt(c[0], c[1] + 2, c[2])
                };

                if (matchesInvertedT(world, playerUuid, c, ax, az, positions)) {
                    lastLaunchMs.put(playerUuid, now);
                    spawnStructure(world, player, center, positions);
                    return;
                }
            }
        }
    }

    private boolean matchesInvertedT(World world, UUID playerUuid, int[] c, int ax, int az, Block[] positions) {
        Material expectedMaterial = null;

        for (Block block : positions) {
            if (config.requirePlayerPlaced && !placementTracker.wasPlacedBy(block, playerUuid)) {
                return false;
            }
            if (!isValidRocketBlock(block)) {
                return false;
            }
            if (config.requireSameBlock) {
                if (expectedMaterial == null) {
                    expectedMaterial = block.getType();
                } else if (block.getType() != expectedMaterial) {
                    return false;
                }
            }
        }

        if (config.requireFreeSpace) {
            Block[] sideChecks = new Block[]{
                    world.getBlockAt(c[0] - ax, c[1] + 1, c[2] - az),
                    world.getBlockAt(c[0] + ax, c[1] + 1, c[2] + az),
                    world.getBlockAt(c[0] - ax, c[1] + 2, c[2] - az),
                    world.getBlockAt(c[0] + ax, c[1] + 2, c[2] + az)
            };
            for (Block side : sideChecks) {
                if (!side.isEmpty() && !side.isPassable()) {
                    return false;
                }
            }
        }

        return true;
    }

    private boolean isValidRocketBlock(Block block) {
        Material type = block.getType();
        if (type.isAir() || block.isLiquid()) {
            return false;
        }
        if (config.requireFullCube && !type.isOccluding()) {
            return false;
        }
        return type.getHardness() >= 0.0f;
    }

    private void spawnStructure(World world, Player player, Block center, Block[] positions) {
        List<ActiveRocket.BlockPart> parts = new ArrayList<>(5);

        for (Block block : positions) {
            Vector offset = new Vector(
                    block.getX() - center.getX(),
                    block.getY() - center.getY(),
                    block.getZ() - center.getZ()
            );
            parts.add(new ActiveRocket.BlockPart(block.getBlockData(), offset));
            placementTracker.remove(block);
        }

        for (Block block : positions) {
            block.setType(Material.AIR, false);
        }

        RocketProfile profile = RocketProfile.fromMaterial(parts.get(0).blockData().getMaterial());
        rocketManager.spawnRocket(world, player, center, parts, profile);

        if (config.requireSpyglassTarget) {
            if (config.giveSpyglass) {
                ItemStack spyglass = new ItemStack(Material.SPYGLASS);
                var leftover = player.getInventory().addItem(spyglass);
                for (ItemStack drop : leftover.values()) {
                    world.dropItemNaturally(player.getLocation(), drop);
                }
            }
            world.playSound(center.getLocation().add(0.5, 0.5, 0.5), Sound.BLOCK_BEACON_ACTIVATE, 1.5f, 1.4f);
            if (config.messagesEnabled) {
                player.sendActionBar(Component.text(profile.displayName() + " §fготова! Зажмите ПКМ с трубой и отпустите!"));
            }
        } else {
            world.playSound(center.getLocation().add(0.5, 0.5, 0.5), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 2.0f, 0.8f);
            if (config.messagesEnabled) {
                player.sendActionBar(Component.text(profile.displayName() + " §fзапущена!"));
            }
        }
    }
}

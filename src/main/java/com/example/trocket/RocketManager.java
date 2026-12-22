package com.example.trocket;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class RocketManager {
    private final TRocketConfig config;
    private final List<ActiveRocket> rockets = new ArrayList<>();

    public RocketManager(TRocketConfig config) {
        this.config = config;
    }

    public void spawnRocket(World world, Player owner, Block center, List<ActiveRocket.BlockPart> parts, RocketProfile profile) {
        Vector startCenterPos = new Vector(center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5);
        Location spawnLoc = new Location(world, startCenterPos.getX(), startCenterPos.getY(), startCenterPos.getZ());
        List<ActiveRocket.DisplayPart> displayParts = new ArrayList<>(parts.size());
        Quaternionf initialRotation = new Quaternionf();

        for (ActiveRocket.BlockPart part : parts) {
            BlockDisplay display = world.spawn(spawnLoc, BlockDisplay.class, d -> {
                d.setBlock(part.blockData());
                d.setTeleportDuration(2);
                d.setInterpolationDuration(2);
                d.setTransformation(ActiveRocket.buildPartTransformation(part.offset(), initialRotation));
            });
            displayParts.add(new ActiveRocket.DisplayPart(display.getUniqueId(), part.offset(), part.blockData()));
        }

        if (!displayParts.isEmpty()) {
            rockets.add(new ActiveRocket(world, owner.getUniqueId(), startCenterPos, displayParts, profile, config));
        }
    }

    public void tick() {
        if (rockets.isEmpty()) {
            return;
        }
        Iterator<ActiveRocket> it = rockets.iterator();
        while (it.hasNext()) {
            if (it.next().tick()) {
                it.remove();
            }
        }
    }

    public void clear() {
        for (ActiveRocket rocket : rockets) {
            rocket.discardEntities();
        }
        rockets.clear();
    }
}

package com.example.trocket;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.UUID;

public class ActiveRocket {
    public record BlockPart(BlockData blockData, Vector offset) {}
    public record DisplayPart(UUID entityUuid, Vector offset, BlockData blockData) {}

    private enum Phase {
        WAITING_FOR_TARGET,
        LAUNCHING,
        HOMING
    }

    private static final double HIT_RADIUS_SQUARED = 1.9 * 1.9;
    private static final double SPYGLASS_AIM_DOT_THRESHOLD = 0.992;
    private static final Vector3f LOCAL_SHAFT_UP = new Vector3f(0.0f, 1.0f, 0.0f);
    private static final Random RANDOM = new Random();

    private final World world;
    private final UUID ownerPlayerUuid;
    private UUID targetEntityUuid;
    private Vector targetBlockCenter = null;
    private final List<DisplayPart> displayParts;
    private final RocketProfile profile;
    private final TRocketConfig config;
    private final double targetLaunchY;
    private int remainingPierce;

    private Vector centerPos;
    private Vector velocity;
    private Vector currentDir = new Vector(0.0, 1.0, 0.0);
    private Phase phase;
    private int ticksAlive = 0;

    private boolean wasUsingSpyglass = false;
    private UUID previewTargetEntityUuid = null;
    private Block previewTargetBlock = null;
    private UUID highlightEntityUuid = null;

    public ActiveRocket(
            World world,
            UUID ownerPlayerUuid,
            Vector startCenterPos,
            List<DisplayPart> displayParts,
            RocketProfile profile,
            TRocketConfig config
    ) {
        this.world = world;
        this.ownerPlayerUuid = ownerPlayerUuid;
        this.targetEntityUuid = ownerPlayerUuid;
        this.centerPos = startCenterPos;
        this.targetLaunchY = startCenterPos.getY() + config.launchHeight;
        this.velocity = new Vector(0.0, config.launchSpeed * profile.speedMultiplier(), 0.0);
        this.displayParts = displayParts;
        this.profile = profile;
        this.config = config;
        this.remainingPierce = profile.pierceBlocks();
        this.phase = config.requireSpyglassTarget ? Phase.WAITING_FOR_TARGET : Phase.LAUNCHING;
    }

    public boolean tick() {
        ticksAlive++;

        if (config.breakableByProjectiles && !profile.immuneToProjectiles() && checkProjectileHit()) {
            return true;
        }

        return switch (phase) {
            case WAITING_FOR_TARGET -> tickWaitingForTarget();
            case LAUNCHING -> tickLaunching();
            case HOMING -> tickHoming();
        };
    }

    private boolean tickWaitingForTarget() {
        if (ticksAlive % 6 == 0) {
            world.spawnParticle(Particle.ELECTRIC_SPARK, toLocation(centerPos).add(0, 2.3, 0), 2, 0.12, 0.12, 0.12, 0.01);
        }

        Player owner = Bukkit.getPlayer(ownerPlayerUuid);
        if (owner == null || !owner.isOnline() || owner.isDead() || !owner.getWorld().equals(world)) {
            clearPreview();
            return false;
        }

        boolean usingSpyglass = owner.isHandRaised() && owner.getItemInUse() != null && owner.getItemInUse().getType() == Material.SPYGLASS;

        if (usingSpyglass) {
            wasUsingSpyglass = true;

            LivingEntity aimedEntity = findSpyglassEntityTarget(owner, config.spyglassRange);
            if (aimedEntity != null) {
                previewTargetEntityUuid = aimedEntity.getUniqueId();
                previewTargetBlock = null;
                removeHighlightMarker();

                if (config.messagesEnabled) {
                    owner.sendActionBar(Component.text("§a§lЦель: §f" + aimedEntity.getName() + " §7(отпустите ПКМ для пуска)"));
                }
                return false;
            }

            Block aimedBlock = findSpyglassBlockTarget(owner, config.spyglassRange);
            if (aimedBlock != null) {
                previewTargetEntityUuid = null;
                previewTargetBlock = aimedBlock;
                updateHighlightMarker(aimedBlock);

                if (config.messagesEnabled) {
                    owner.sendActionBar(Component.text(String.format(
                            "§c§lБлок: §f%s §7(%d, %d, %d) (отпустите ПКМ)",
                            aimedBlock.getType().name(), aimedBlock.getX(), aimedBlock.getY(), aimedBlock.getZ()
                    )));
                }
                return false;
            }

            previewTargetEntityUuid = null;
            previewTargetBlock = null;
            removeHighlightMarker();
            if (config.messagesEnabled && ticksAlive % 5 == 0) {
                owner.sendActionBar(Component.text("§e§lНаведите прицел на цель или блок..."));
            }
            return false;
        }

        if (wasUsingSpyglass) {
            wasUsingSpyglass = false;
            removeHighlightMarker();

            if (previewTargetEntityUuid != null) {
                Entity locked = Bukkit.getEntity(previewTargetEntityUuid);
                previewTargetEntityUuid = null;
                previewTargetBlock = null;
                if (locked instanceof LivingEntity living && !living.isDead()) {
                    this.targetEntityUuid = living.getUniqueId();
                    this.targetBlockCenter = null;
                    finishLockAndLaunch(owner, living.getName());
                    return false;
                }
            } else if (previewTargetBlock != null) {
                Block b = previewTargetBlock;
                previewTargetEntityUuid = null;
                previewTargetBlock = null;
                this.targetEntityUuid = null;
                this.targetBlockCenter = new Vector(b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5);
                finishLockAndLaunch(owner, b.getType().name() + " (" + b.getX() + ", " + b.getY() + ", " + b.getZ() + ")");
                return false;
            }

            if (config.messagesEnabled) {
                owner.sendActionBar(Component.text("§cЦель не выбрана — зажмите ПКМ с трубой снова!"));
            }
        }
        return false;
    }

    private LivingEntity findSpyglassEntityTarget(Player owner, double range) {
        Location eyeLoc = owner.getEyeLocation();
        Vector eyePos = eyeLoc.toVector();
        Vector lookDir = eyeLoc.getDirection().normalize();

        Collection<Entity> nearby = world.getNearbyEntities(eyeLoc, range, range, range,
                e -> e instanceof LivingEntity && !e.isDead() && !e.getUniqueId().equals(ownerPlayerUuid));

        LivingEntity best = null;
        double bestDot = SPYGLASS_AIM_DOT_THRESHOLD;

        for (Entity e : nearby) {
            LivingEntity candidate = (LivingEntity) e;
            Vector targetCenter = candidate.getLocation().toVector().add(new Vector(0, candidate.getHeight() * 0.5, 0));
            Vector toTarget = targetCenter.clone().subtract(eyePos);
            double dist = toTarget.length();
            if (dist < 0.5 || dist > range) {
                continue;
            }
            double dot = lookDir.dot(toTarget.clone().multiply(1.0 / dist));
            if (dot <= bestDot) {
                continue;
            }

            RayTraceResult blockHit = world.rayTraceBlocks(eyeLoc, toTarget.clone().normalize(), dist, org.bukkit.FluidCollisionMode.NEVER, true);
            if (blockHit != null && blockHit.getHitPosition().distanceSquared(eyePos) < targetCenter.distanceSquared(eyePos) - 1.0) {
                continue;
            }

            bestDot = dot;
            best = candidate;
        }
        return best;
    }

    private Block findSpyglassBlockTarget(Player owner, double range) {
        RayTraceResult hit = owner.rayTraceBlocks(range, org.bukkit.FluidCollisionMode.NEVER);
        return hit != null ? hit.getHitBlock() : null;
    }

    private void updateHighlightMarker(Block block) {
        BlockDisplay marker = null;
        if (highlightEntityUuid != null) {
            Entity existing = Bukkit.getEntity(highlightEntityUuid);
            if (existing instanceof BlockDisplay display && !display.isDead()) {
                marker = display;
            }
        }

        Location loc = block.getLocation();
        if (marker == null) {
            marker = world.spawn(loc, BlockDisplay.class, display -> {
                display.setBlock(Material.RED_STAINED_GLASS.createBlockData());
                display.setGlowing(true);
                display.setBrightness(new Display.Brightness(15, 15));
                display.setTeleportDuration(1);
                display.setTransformation(new Transformation(
                        new Vector3f(-0.02f, -0.02f, -0.02f),
                        new Quaternionf(),
                        new Vector3f(1.04f, 1.04f, 1.04f),
                        new Quaternionf()
                ));
            });
            highlightEntityUuid = marker.getUniqueId();
        } else {
            marker.teleport(loc);
        }

        if (ticksAlive % 4 == 0) {
            world.spawnParticle(Particle.FLAME, loc.clone().add(0.5, 1.05, 0.5), 2, 0.25, 0.05, 0.25, 0.01);
        }
    }

    private void removeHighlightMarker() {
        if (highlightEntityUuid != null) {
            Entity existing = Bukkit.getEntity(highlightEntityUuid);
            if (existing != null && !existing.isDead()) {
                existing.remove();
            }
            highlightEntityUuid = null;
        }
    }

    private void clearPreview() {
        wasUsingSpyglass = false;
        previewTargetEntityUuid = null;
        previewTargetBlock = null;
        removeHighlightMarker();
    }

    private void finishLockAndLaunch(Player owner, String label) {
        this.phase = Phase.LAUNCHING;
        this.velocity = new Vector(0.0, config.launchSpeed * profile.speedMultiplier(), 0.0);

        owner.sendActionBar(Component.text("§a§lЗапуск по цели: §f" + label));

        if (config.consumeSpyglass) {
            if (owner.getInventory().getItemInMainHand().getType() == Material.SPYGLASS) {
                ItemStack main = owner.getInventory().getItemInMainHand();
                main.setAmount(main.getAmount() - 1);
            } else if (owner.getInventory().getItemInOffHand().getType() == Material.SPYGLASS) {
                ItemStack off = owner.getInventory().getItemInOffHand();
                off.setAmount(off.getAmount() - 1);
            } else {
                for (int i = 0; i < owner.getInventory().getSize(); i++) {
                    ItemStack stack = owner.getInventory().getItem(i);
                    if (stack != null && stack.getType() == Material.SPYGLASS) {
                        stack.setAmount(stack.getAmount() - 1);
                        break;
                    }
                }
            }
        }

        world.playSound(toLocation(centerPos), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 2.0f, 0.8f);
        world.playSound(owner.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.2f, 1.1f);
    }

    private boolean tickLaunching() {
        double launchStep = config.launchSpeed * profile.speedMultiplier();
        double remaining = targetLaunchY - centerPos.getY();
        if (remaining <= launchStep) {
            centerPos.setY(targetLaunchY);
            phase = Phase.HOMING;
            velocity = new Vector(0, 0, 0);
            world.playSound(toLocation(centerPos), Sound.ENTITY_TNT_PRIMED, 2.0f, 1.2f);
        } else {
            centerPos.setY(centerPos.getY() + launchStep);
        }

        world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, toLocation(centerPos).add(0, -0.5, 0), 3, 0.25, 0.1, 0.25, 0.02);
        world.spawnParticle(Particle.FLAME, toLocation(centerPos).add(0, -0.5, 0), 4, 0.2, 0.1, 0.2, 0.03);
        updateDisplayPositions();
        return false;
    }

    private boolean tickHoming() {
        Vector targetCenter = null;

        if (targetEntityUuid != null) {
            Entity entity = Bukkit.getEntity(targetEntityUuid);
            if (entity instanceof LivingEntity living && !living.isDead() && living.getWorld().equals(world)) {
                targetCenter = living.getLocation().toVector().add(new Vector(0, living.getHeight() * 0.5, 0));
            }
        } else if (targetBlockCenter != null) {
            targetCenter = targetBlockCenter;
        }

        Vector desiredDir = currentDir;
        if (targetCenter != null) {
            if (isHittingPoint(targetCenter)) {
                explode();
                return true;
            }
            desiredDir = targetCenter.clone().subtract(centerPos).normalize();
        }

        double initSpeed = config.initialHomingSpeed * profile.speedMultiplier();
        double maxSpeed = config.maxHomingSpeed * profile.speedMultiplier();
        double accel = config.homingAcceleration * profile.accelMultiplier();
        double currentSpeed = Math.max(initSpeed, Math.min(maxSpeed, velocity.length() + accel));

        currentDir = lerpVector(currentDir, desiredDir, config.steerFactor).normalize();
        velocity = currentDir.clone().multiply(currentSpeed);
        Vector nextCenterPos = centerPos.clone().add(velocity);
        Vector nextNosePos = nextCenterPos.clone().add(currentDir.clone().multiply(1.8));

        if (ticksAlive > 8 && (isSolidBlockAt(nextCenterPos) || isSolidBlockAt(nextNosePos))) {
            if (remainingPierce > 0) {
                remainingPierce--;
                Block hitBlock = isSolidBlockAt(nextNosePos) ? toLocation(nextNosePos).getBlock() : toLocation(nextCenterPos).getBlock();
                if (hitBlock.getType().getHardness() >= 0.0f) {
                    hitBlock.setType(Material.AIR, true);
                }
                world.spawnParticle(Particle.EXPLOSION, hitBlock.getLocation().add(0.5, 0.5, 0.5), 2, 0.2, 0.2, 0.2, 0.0);
            } else {
                centerPos = nextCenterPos;
                explode();
                return true;
            }
        }

        centerPos = nextCenterPos;
        updateDisplayTransform(currentDir);

        Vector tailPos = centerPos.clone().subtract(currentDir.clone().multiply(0.6));
        Location tailLoc = toLocation(tailPos);
        world.spawnParticle(profile.trailParticle(), tailLoc, 5, 0.18, 0.18, 0.18, 0.02);
        world.spawnParticle(Particle.LARGE_SMOKE, tailLoc, 2, 0.15, 0.15, 0.15, 0.01);

        if (ticksAlive % 6 == 0) {
            world.playSound(toLocation(centerPos), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.7f, 1.4f);
        }
        return false;
    }

    private boolean isHittingPoint(Vector targetCenter) {
        if (targetCenter.distanceSquared(centerPos) <= HIT_RADIUS_SQUARED) {
            return true;
        }
        Vector nosePos = centerPos.clone().add(currentDir.clone().multiply(1.8));
        return targetCenter.distanceSquared(nosePos) <= HIT_RADIUS_SQUARED;
    }

    private boolean isSolidBlockAt(Vector pos) {
        Block block = toLocation(pos).getBlock();
        return !block.isEmpty() && !block.isPassable() && !block.isLiquid();
    }

    private void updateDisplayPositions() {
        Location loc = toLocation(centerPos);
        for (DisplayPart part : displayParts) {
            Entity e = Bukkit.getEntity(part.entityUuid());
            if (e instanceof BlockDisplay display && !display.isDead()) {
                display.teleport(loc);
            }
        }
    }

    private void updateDisplayTransform(Vector dir) {
        Quaternionf rotation = computeRotationToDirection(dir);
        Location loc = toLocation(centerPos);
        for (DisplayPart part : displayParts) {
            Entity e = Bukkit.getEntity(part.entityUuid());
            if (e instanceof BlockDisplay display && !display.isDead()) {
                display.teleport(loc);
                display.setTransformation(buildPartTransformation(part.offset(), rotation));
                display.setInterpolationDelay(0);
            }
        }
    }

    public static Quaternionf computeRotationToDirection(Vector dir) {
        Vector3f target = new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ());
        if (target.lengthSquared() < 1e-6f) {
            return new Quaternionf();
        }
        target.normalize();
        return new Quaternionf().rotationTo(LOCAL_SHAFT_UP, target);
    }

    public static Transformation buildPartTransformation(Vector offset, Quaternionf rotation) {
        Vector3f localCorner = new Vector3f(
                (float) (offset.getX() - 0.5),
                (float) (offset.getY() - 0.5),
                (float) (offset.getZ() - 0.5)
        );
        rotation.transform(localCorner);
        return new Transformation(localCorner, new Quaternionf(rotation), new Vector3f(1f, 1f, 1f), new Quaternionf());
    }

    private boolean checkProjectileHit() {
        Vector nosePos = centerPos.clone().add(currentDir.clone().multiply(1.8));
        BoundingBox box = BoundingBox.of(centerPos, nosePos).expand(1.5);
        Collection<Entity> hits = world.getNearbyEntities(box, e -> e instanceof Projectile && !e.isDead());
        if (hits.isEmpty()) {
            return false;
        }
        for (Entity e : hits) {
            e.remove();
        }
        if (config.projectileTriggersExplosion) {
            explode();
        } else {
            shatter();
        }
        return true;
    }

    public void shatter() {
        removeHighlightMarker();
        for (DisplayPart part : displayParts) {
            Entity e = Bukkit.getEntity(part.entityUuid());
            Location loc = e != null ? e.getLocation() : toLocation(centerPos);
            world.spawnParticle(Particle.BLOCK, loc, 18, 0.35, 0.35, 0.35, 0.15, part.blockData());
            if (e != null && !e.isDead()) {
                e.remove();
            }
        }
        Location c = toLocation(centerPos);
        world.spawnParticle(Particle.POOF, c, 10, 0.5, 0.5, 0.5, 0.05);
        world.playSound(c, Sound.BLOCK_GLASS_BREAK, 2.0f, 0.75f);
        world.playSound(c, Sound.ENTITY_ITEM_BREAK, 1.8f, 0.6f);
    }

    public void explode() {
        discardEntities();
        Location c = toLocation(centerPos);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, c, 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.LARGE_SMOKE, c, 12, 0.5, 0.5, 0.5, 0.08);

        boolean shouldBreak = config.breakBlocks && profile.breakBlocks();
        float power = config.explosionPower * profile.explosionMultiplier();
        world.createExplosion(c, power, profile.createFire(), shouldBreak);
        applySpecialEffect(c);
    }

    private void applySpecialEffect(Location c) {
        switch (profile.specialEffect()) {
            case FREEZE -> {
                for (Entity e : world.getNearbyEntities(c, 6, 6, 6, en -> en instanceof LivingEntity)) {
                    LivingEntity le = (LivingEntity) e;
                    le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20 * 6, 3));
                    le.setFreezeTicks(Math.max(le.getFreezeTicks(), 20 * 8));
                }
                world.spawnParticle(Particle.SNOWFLAKE, c, 45, 2.5, 1.5, 2.5, 0.08);
            }
            case KNOCKBACK -> {
                for (Entity e : world.getNearbyEntities(c, 7, 7, 7, en -> en instanceof LivingEntity)) {
                    Vector push = e.getLocation().toVector().subtract(centerPos);
                    if (push.lengthSquared() < 1e-4) push = new Vector(0, 1, 0);
                    Vector vel = push.normalize().multiply(2.0).setY(1.2);
                    e.setVelocity(vel);
                }
                world.spawnParticle(Particle.ITEM_SLIME, c, 40, 2.0, 1.0, 2.0, 0.15);
            }
            case IGNITE -> {
                for (Entity e : world.getNearbyEntities(c, 5, 5, 5, en -> en instanceof LivingEntity)) {
                    e.setFireTicks(Math.max(e.getFireTicks(), 20 * 5));
                }
                world.spawnParticle(Particle.LAVA, c, 25, 1.8, 1.0, 1.8, 0.1);
            }
            case HONEY_TRAP -> {
                for (Entity e : world.getNearbyEntities(c, 6, 6, 6, en -> en instanceof LivingEntity)) {
                    LivingEntity le = (LivingEntity) e;
                    le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20 * 8, 2));
                    le.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 20 * 8, 1));
                    le.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 20 * 8, 128));
                }
                world.spawnParticle(Particle.DRIPPING_HONEY, c.clone().add(0, 1, 0), 40, 2.2, 1.0, 2.2, 0.05);
            }
            case WITHER_CURSE -> {
                for (Entity e : world.getNearbyEntities(c, 6, 6, 6, en -> en instanceof LivingEntity)) {
                    LivingEntity le = (LivingEntity) e;
                    le.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 20 * 6, 1));
                    le.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 20 * 6, 0));
                }
                world.spawnParticle(Particle.SOUL, c, 35, 2.0, 1.0, 2.0, 0.08);
            }
            case LIGHTNING -> world.strikeLightning(c);
            case CHORUS_TELEPORT -> {
                for (Entity e : world.getNearbyEntities(c, 5, 5, 5, en -> en instanceof LivingEntity)) {
                    double dx = (RANDOM.nextDouble() - 0.5) * 18.0;
                    double dz = (RANDOM.nextDouble() - 0.5) * 18.0;
                    e.teleport(e.getLocation().add(dx, 1.0, dz));
                }
                world.spawnParticle(Particle.REVERSE_PORTAL, c, 50, 2.0, 1.5, 2.0, 0.15);
            }
            case DRAIN_WATER -> {
                int r = 3;
                for (int dx = -r; dx <= r; dx++) {
                    for (int dy = -r; dy <= r; dy++) {
                        for (int dz = -r; dz <= r; dz++) {
                            Block b = world.getBlockAt(c.getBlockX() + dx, c.getBlockY() + dy, c.getBlockZ() + dz);
                            if (b.getType() == Material.WATER) {
                                b.setType(Material.AIR, true);
                            }
                        }
                    }
                }
                world.spawnParticle(Particle.SPLASH, c, 40, 2.5, 1.5, 2.5, 0.15);
            }
            case BLIND_SMOKE -> {
                for (Entity e : world.getNearbyEntities(c, 6, 6, 6, en -> en instanceof LivingEntity)) {
                    LivingEntity le = (LivingEntity) e;
                    le.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 20 * 5, 0));
                    le.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 20 * 5, 0));
                }
                world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, c, 50, 2.5, 1.5, 2.5, 0.04);
            }
            case LEVITATE -> {
                for (Entity e : world.getNearbyEntities(c, 6, 6, 6, en -> en instanceof LivingEntity)) {
                    ((LivingEntity) e).addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 20 * 3, 1));
                }
                world.spawnParticle(Particle.CLOUD, c, 35, 2.0, 1.0, 2.0, 0.08);
            }
            case NONE -> {}
        }
    }

    public void discardEntities() {
        removeHighlightMarker();
        for (DisplayPart part : displayParts) {
            Entity e = Bukkit.getEntity(part.entityUuid());
            if (e != null && !e.isDead()) {
                e.remove();
            }
        }
    }

    private Location toLocation(Vector v) {
        return new Location(world, v.getX(), v.getY(), v.getZ());
    }

    private static Vector lerpVector(Vector a, Vector b, double t) {
        return new Vector(
                a.getX() + (b.getX() - a.getX()) * t,
                a.getY() + (b.getY() - a.getY()) * t,
                a.getZ() + (b.getZ() - a.getZ()) * t
        );
    }
}

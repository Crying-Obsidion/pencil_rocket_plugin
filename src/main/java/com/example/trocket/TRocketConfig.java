package com.example.trocket;

import org.bukkit.configuration.file.FileConfiguration;

public class TRocketConfig {
    public boolean enabled = true;
    public boolean requirePlayerPlaced = true;
    public boolean messagesEnabled = true;

    public boolean requireSameBlock = true;
    public boolean requireFullCube = true;
    public boolean requireFreeSpace = true;
    public boolean requireSneaking = false;
    public int buildWindowSeconds = 15;
    public int cooldownSeconds = 5;

    public boolean requireSpyglassTarget = true;
    public boolean giveSpyglass = true;
    public boolean consumeSpyglass = true;
    public double spyglassRange = 128.0;

    public double launchHeight = 10.0;
    public double launchSpeed = 0.25;
    public double initialHomingSpeed = 0.35;
    public double maxHomingSpeed = 0.90;
    public double homingAcceleration = 0.05;
    public double steerFactor = 0.24;

    public boolean breakableByProjectiles = true;
    public boolean projectileTriggersExplosion = false;

    public float explosionPower = 4.5f;
    public boolean breakBlocks = true;

    public void loadFrom(FileConfiguration cfg) {
        enabled = cfg.getBoolean("enabled", true);
        requirePlayerPlaced = cfg.getBoolean("require-player-placed", true);
        messagesEnabled = cfg.getBoolean("messages-enabled", true);

        requireSameBlock = cfg.getBoolean("require-same-block", true);
        requireFullCube = cfg.getBoolean("require-full-cube", true);
        requireFreeSpace = cfg.getBoolean("require-free-space", true);
        requireSneaking = cfg.getBoolean("require-sneaking", false);
        buildWindowSeconds = clampInt(cfg.getInt("build-window-seconds", 15), 3, 600);
        cooldownSeconds = clampInt(cfg.getInt("cooldown-seconds", 5), 0, 300);

        requireSpyglassTarget = cfg.getBoolean("require-spyglass-target", true);
        giveSpyglass = cfg.getBoolean("give-spyglass", true);
        consumeSpyglass = cfg.getBoolean("consume-spyglass", true);
        spyglassRange = clampDouble(cfg.getDouble("spyglass-range", 128.0), 10.0, 256.0);

        launchHeight = clampDouble(cfg.getDouble("launch-height", 10.0), 1.0, 128.0);
        launchSpeed = clampDouble(cfg.getDouble("launch-speed", 0.25), 0.05, 2.0);
        initialHomingSpeed = clampDouble(cfg.getDouble("initial-homing-speed", 0.35), 0.05, 3.0);
        maxHomingSpeed = clampDouble(cfg.getDouble("max-homing-speed", 0.90), initialHomingSpeed, 4.0);
        homingAcceleration = clampDouble(cfg.getDouble("homing-acceleration", 0.05), 0.0, 1.0);
        steerFactor = clampDouble(cfg.getDouble("steer-factor", 0.24), 0.01, 1.0);

        breakableByProjectiles = cfg.getBoolean("breakable-by-projectiles", true);
        projectileTriggersExplosion = cfg.getBoolean("projectile-triggers-explosion", false);

        explosionPower = (float) clampDouble(cfg.getDouble("explosion-power", 4.5), 0.0, 20.0);
        breakBlocks = cfg.getBoolean("break-blocks", true);
    }

    public void saveTo(FileConfiguration cfg) {
        cfg.set("enabled", enabled);
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double clampDouble(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}

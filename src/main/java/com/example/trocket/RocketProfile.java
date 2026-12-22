package com.example.trocket;

import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;

public record RocketProfile(
        String displayName,
        double speedMultiplier,
        double accelMultiplier,
        float explosionMultiplier,
        boolean breakBlocks,
        boolean createFire,
        boolean immuneToProjectiles,
        int pierceBlocks,
        EffectType specialEffect,
        Particle trailParticle
) {
    public enum EffectType {
        NONE,
        FREEZE,
        KNOCKBACK,
        IGNITE,
        HONEY_TRAP,
        WITHER_CURSE,
        LIGHTNING,
        CHORUS_TELEPORT,
        DRAIN_WATER,
        BLIND_SMOKE,
        LEVITATE
    }

    public static RocketProfile fromMaterial(Material material) {
        if (material == Material.TNT) {
            return new RocketProfile("§c§lТермобарическая", 0.90, 0.90, 1.65f, true, true, false, 0, EffectType.IGNITE, Particle.FLAME);
        }
        if (material == Material.NETHERITE_BLOCK || material == Material.ANCIENT_DEBRIS) {
            return new RocketProfile("§5§lОсадная", 1.05, 1.10, 1.80f, true, true, true, 2, EffectType.NONE, Particle.SOUL_FIRE_FLAME);
        }
        if (material == Material.OBSIDIAN || material == Material.CRYING_OBSIDIAN) {
            return new RocketProfile("§8§lБронебойная", 0.95, 1.00, 1.35f, true, false, true, 1, EffectType.NONE, Particle.PORTAL);
        }
        if (material == Material.ICE || material == Material.PACKED_ICE || material == Material.BLUE_ICE || material == Material.SNOW_BLOCK) {
            return new RocketProfile("§b§lКрио-ракета", 1.25, 1.30, 0.70f, false, false, false, 0, EffectType.FREEZE, Particle.SNOWFLAKE);
        }
        if (material == Material.SLIME_BLOCK) {
            return new RocketProfile("§a§lУдарная волна", 1.15, 1.20, 0.60f, false, false, false, 0, EffectType.KNOCKBACK, Particle.ITEM_SLIME);
        }
        if (material == Material.HONEY_BLOCK) {
            return new RocketProfile("§6§lЛипкая ловушка", 1.00, 1.05, 0.50f, false, false, false, 0, EffectType.HONEY_TRAP, Particle.DRIPPING_HONEY);
        }
        if (material == Material.SOUL_SAND || material == Material.SOUL_SOIL) {
            return new RocketProfile("§3§lПроклятая", 1.15, 1.20, 0.80f, false, false, false, 0, EffectType.WITHER_CURSE, Particle.SOUL);
        }
        if (material == Material.PRISMARINE || material == Material.DARK_PRISMARINE
                || material == Material.PRISMARINE_BRICKS || material == Material.SEA_LANTERN) {
            return new RocketProfile("§3§lГрозовой удар", 1.25, 1.25, 1.00f, true, false, false, 0, EffectType.LIGHTNING, Particle.ELECTRIC_SPARK);
        }
        if (material == Material.END_STONE || material == Material.END_STONE_BRICKS
                || material == Material.PURPUR_BLOCK || material == Material.PURPUR_PILLAR) {
            return new RocketProfile("§d§lЭндер-импульс", 1.35, 1.35, 0.70f, false, false, false, 0, EffectType.CHORUS_TELEPORT, Particle.REVERSE_PORTAL);
        }
        if (material == Material.SPONGE || material == Material.WET_SPONGE) {
            return new RocketProfile("§e§lОсушитель", 1.10, 1.15, 0.50f, false, false, false, 0, EffectType.DRAIN_WATER, Particle.SPLASH);
        }
        if (material == Material.HAY_BLOCK || material == Material.PUMPKIN || material == Material.CARVED_PUMPKIN
                || material == Material.MELON || material == Material.JACK_O_LANTERN) {
            return new RocketProfile("§e§lОслепляющая", 1.20, 1.20, 0.50f, false, false, false, 0, EffectType.BLIND_SMOKE, Particle.CAMPFIRE_COSY_SMOKE);
        }
        if (material == Material.BONE_BLOCK) {
            return new RocketProfile("§f§lВоздушный удар", 1.25, 1.30, 0.90f, true, false, false, 0, EffectType.LEVITATE, Particle.CLOUD);
        }
        if (material == Material.IRON_BLOCK || material == Material.GOLD_BLOCK || material == Material.DIAMOND_BLOCK
                || material == Material.EMERALD_BLOCK || material == Material.COPPER_BLOCK || material == Material.RAW_IRON_BLOCK
                || material == Material.RAW_GOLD_BLOCK || material == Material.LAPIS_BLOCK || material == Material.REDSTONE_BLOCK) {
            return new RocketProfile("§e§lСкоростная", 1.40, 1.50, 1.20f, true, false, false, 0, EffectType.NONE, Particle.ELECTRIC_SPARK);
        }
        if (material == Material.MAGMA_BLOCK || material == Material.NETHERRACK || material == Material.GLOWSTONE
                || material == Material.SHROOMLIGHT) {
            return new RocketProfile("§6§lЗажигательная", 1.10, 1.15, 1.00f, true, true, false, 0, EffectType.IGNITE, Particle.LAVA);
        }
        if (material == Material.GLASS || material == Material.SAND || material == Material.RED_SAND
                || material == Material.GRAVEL || Tag.WOOL.isTagged(material)) {
            return new RocketProfile("§f§lЛёгкая", 1.35, 1.30, 0.60f, false, false, false, 0, EffectType.NONE, Particle.CLOUD);
        }
        if (Tag.PLANKS.isTagged(material) || Tag.LOGS.isTagged(material)) {
            return new RocketProfile("§6Деревянная", 1.15, 1.10, 0.75f, true, false, false, 0, EffectType.NONE, Particle.SMOKE);
        }
        return new RocketProfile("§7Стандартная", 1.00, 1.00, 1.00f, true, false, false, 0, EffectType.NONE, Particle.FLAME);
    }
}

package com.example.trocket;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

public class TRocketPlugin extends JavaPlugin implements Listener, CommandExecutor {
    private final TRocketConfig config = new TRocketConfig();
    private final PlacementTracker placementTracker = new PlacementTracker(config);
    private final RocketManager rocketManager = new RocketManager(config);
    private final InvertedTDetector detector = new InvertedTDetector(config, placementTracker, rocketManager);
    private int tickCounter = 0;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        config.loadFrom(getConfig());

        Bukkit.getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("trocket")).setExecutor(this);

        Bukkit.getScheduler().runTaskTimer(this, () -> {
            tickCounter++;
            rocketManager.tick();
            if (tickCounter % 1200 == 0) {
                placementTracker.cleanup();
            }
        }, 1L, 1L);

        getLogger().info("TRocket Paper plugin v1.0.0 enabled!");
    }

    @Override
    public void onDisable() {
        rocketManager.clear();
        placementTracker.clear();
        detector.clearCooldowns();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        detector.checkAndSpawn(event.getPlayer(), event.getBlockPlaced());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        placementTracker.remove(event.getBlock());
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            sender.sendMessage(String.format(
                    "§e[T-Rocket] §fВкл: %s | Труба: %s (%.0fб) | Высота: %.1f | Взрыв: %.1f | Ломает блоки: %s",
                    config.enabled ? "да" : "нет",
                    config.requireSpyglassTarget ? "да" : "нет",
                    config.spyglassRange,
                    config.launchHeight,
                    config.explosionPower,
                    config.breakBlocks ? "да" : "нет"
            ));
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            config.loadFrom(getConfig());
            sender.sendMessage("§a[T-Rocket] Конфиг перезагружен из config.yml");
            return true;
        }

        if (args[0].equalsIgnoreCase("toggle")) {
            config.enabled = !config.enabled;
            config.saveTo(getConfig());
            saveConfig();
            sender.sendMessage("§e[T-Rocket] Плагин: " + (config.enabled ? "§aВКЛ" : "§cВЫКЛ"));
            return true;
        }

        sender.sendMessage("§cИспользование: /trocket <reload|toggle|status>");
        return true;
    }
}

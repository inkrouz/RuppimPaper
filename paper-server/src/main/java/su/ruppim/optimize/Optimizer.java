package su.ruppim.optimize;

import java.io.File;
import java.io.IOException;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.entity.SpawnCategory;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.spigotmc.SpigotWorldConfig;

/**
 * Снижает нагрузку на сервер при запуске по plugins/RuppimAnvil/optimize.yml.
 * Значения только ограничивают нагрузку: то, что у тебя уже настроено ниже, не повышается.
 * Файлы server.properties, bukkit.yml и spigot.yml не изменяются.
 */
public final class Optimizer implements Listener {
    private final YamlConfiguration config;

    public Optimizer(File folder) {
        File file = new File(folder, "optimize.yml");
        YamlConfiguration defaults = new YamlConfiguration();
        defaults.set("enabled", true);
        defaults.set("view-distance", 8);
        defaults.set("simulation-distance", 5);
        defaults.set("spawn-limits.monsters", 40);
        defaults.set("spawn-limits.animals", 8);
        defaults.set("spawn-limits.water-animals", 3);
        defaults.set("spawn-limits.water-ambient", 8);
        defaults.set("spawn-limits.ambient", 1);
        defaults.set("monster-spawn-ticks", 4);
        defaults.set("activation-range.animals", 16);
        defaults.set("activation-range.monsters", 24);
        defaults.set("activation-range.misc", 8);
        defaults.set("merge-radius.item", 3.5);
        defaults.set("merge-radius.exp", 4.0);
        defaults.set("hopper.transfer-ticks", 8);
        defaults.set("hopper.check-ticks", 8);
        defaults.set("nerf-spawner-mobs", true);
        defaults.set("keep-spawn-in-memory", false);
        if (!file.exists()) {
            try {
                defaults.save(file);
            } catch (IOException e) {
                Bukkit.getLogger().warning("[RuppimOptimize] Не удалось записать optimize.yml: " + e.getMessage());
            }
        }
        this.config = YamlConfiguration.loadConfiguration(file);
        this.config.setDefaults(defaults);
    }

    public void applyAll() {
        Bukkit.getWorlds().forEach(this::apply);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        apply(event.getWorld());
    }

    private void apply(World world) {
        if (!config.getBoolean("enabled")) return;
        world.setViewDistance(Math.max(2, Math.min(world.getViewDistance(), config.getInt("view-distance"))));
        world.setSimulationDistance(Math.max(2, Math.min(world.getSimulationDistance(), config.getInt("simulation-distance"))));
        limit(world, SpawnCategory.MONSTER, "monsters");
        limit(world, SpawnCategory.ANIMAL, "animals");
        limit(world, SpawnCategory.WATER_ANIMAL, "water-animals");
        limit(world, SpawnCategory.WATER_AMBIENT, "water-ambient");
        limit(world, SpawnCategory.AMBIENT, "ambient");
        long ticks = world.getTicksPerSpawns(SpawnCategory.MONSTER);
        int wanted = config.getInt("monster-spawn-ticks");
        if (ticks > 0 && ticks < wanted) world.setTicksPerSpawns(SpawnCategory.MONSTER, wanted);

        SpigotWorldConfig spigot = ((CraftWorld) world).getHandle().spigotConfig;
        spigot.animalActivationRange = Math.min(spigot.animalActivationRange, config.getInt("activation-range.animals"));
        spigot.monsterActivationRange = Math.min(spigot.monsterActivationRange, config.getInt("activation-range.monsters"));
        spigot.miscActivationRange = Math.min(spigot.miscActivationRange, config.getInt("activation-range.misc"));
        // здесь больший радиус означает меньше предметов и опыта на земле
        spigot.itemMerge = Math.max(spigot.itemMerge, config.getDouble("merge-radius.item"));
        spigot.expMerge = Math.max(spigot.expMerge, config.getDouble("merge-radius.exp"));
        // воронки: чем больше интервал, тем реже проверки (только повышаем)
        spigot.hopperTransfer = Math.max(spigot.hopperTransfer, config.getInt("hopper.transfer-ticks"));
        spigot.hopperCheck = Math.max(spigot.hopperCheck, config.getInt("hopper.check-ticks"));
        if (config.getBoolean("nerf-spawner-mobs")) spigot.nerfSpawnerMobs = true;
        if (!config.getBoolean("keep-spawn-in-memory")) world.setKeepSpawnInMemory(false);
        Bukkit.getLogger().info("[RuppimOptimize] Применено к миру " + world.getName());
    }

    private void limit(World world, SpawnCategory category, String key) {
        world.setSpawnLimit(category, Math.min(world.getSpawnLimit(category), config.getInt("spawn-limits." + key)));
    }
}

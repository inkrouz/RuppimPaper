package su.ruppim.anvil;

import io.papermc.paper.plugin.configuration.PluginMeta;
import io.papermc.paper.plugin.lifecycle.event.LifecycleEventManager;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.PluginLoader;

/**
 * Ruppim anvil built into the server core. It is not loaded from plugins/: the server enables it itself
 * (see CraftServer#enablePlugins) and it acts as the owner of the listeners, tasks and commands.
 */
public final class RuppimAnvilCore implements Plugin {
    private static final String NAME = "RuppimAnvil";
    private static RuppimAnvilCore instance;

    private final PluginDescriptionFile description = new PluginDescriptionFile(NAME, "1.0.0", RuppimAnvilCore.class.getName());
    private final Logger logger = Logger.getLogger(NAME);
    private final File dataFolder = new File("plugins", NAME);
    private FileConfiguration config;
    private AnvilListener anvil;
    private boolean enabled;

    private RuppimAnvilCore() {
    }

    /** Called by the server once after all plugins have been enabled. */
    public static synchronized void enable() {
        if (instance != null) {
            return;
        }
        if (Bukkit.getPluginManager().getPlugin(NAME) != null) {
            // An old external RuppimAnvil.jar is still in plugins/, the core build must not be doubled up with it.
            Bukkit.getLogger().warning("[RuppimAnvil] External RuppimAnvil plugin found in plugins/, remove it: the anvil is built into the server core now. Core anvil is disabled.");
            return;
        }
        RuppimAnvilCore core = new RuppimAnvilCore();
        try {
            core.onEnable();
            instance = core;
        } catch (Throwable t) {
            core.enabled = false;
            core.logger.log(Level.SEVERE, "Failed to enable the built-in Ruppim anvil", t);
        }
    }

    /** Called by the server on shutdown. */
    public static synchronized void disable() {
        if (instance != null) {
            instance.onDisable();
            instance = null;
        }
    }

    @Override
    public void onEnable() {
        this.enabled = true;
        this.saveDefaultConfig();
        this.reloadConfig();
        Bukkit.getPluginManager().addPermission(new Permission("ruppimanvil.remote", PermissionDefault.OP));
        Bukkit.getPluginManager().addPermission(new Permission("ruppimanvil.give", PermissionDefault.OP));
        Bukkit.getPluginManager().addPermission(new Permission("ruppimanvil.trash", PermissionDefault.TRUE));

        this.anvil = new AnvilListener(this, this.config.getBoolean("vanilla-on-sneak", true), this.config.getBoolean("geyser-entity-window", false));
        Bukkit.getPluginManager().registerEvents(this.anvil, this);
        Bukkit.getPluginManager().registerEvents(new su.ruppim.command.NamespaceBlocker(), this);
        this.register("rup-anvil", "Открыть наковальню Ruppim без блока", "/rup-anvil", "ruppimanvil.remote", this.anvil::command);
        this.register("rup-charm", "Выдать книгу с кастомным чаром", "/rup-charm <id> <level>", "ruppimanvil.give", this.anvil::command);
        if (this.config.getBoolean("charm-effects", true)) {
            CharmEffects effects = new CharmEffects(this);
            Bukkit.getPluginManager().registerEvents(effects, this);
            this.register("rup-trash", "Фильтр «Очистки» на инструменте в руке", "/rup-trash [material]", "ruppimanvil.trash",
                (sender, command, label, args) -> effects.trash(sender, args));
        }
        this.logger.info("Ruppim anvil enabled (built into the server core)");
    }

    private void register(String name, String description, String usage, String permission, org.bukkit.command.CommandExecutor executor) {
        Command command = new Command(name, description, usage, List.of()) {
            @Override
            public boolean execute(CommandSender sender, String commandLabel, String[] args) {
                if (!sender.hasPermission(permission)) {
                    sender.sendMessage("Нет прав.");
                    return true;
                }
                boolean ok = executor.onCommand(sender, this, commandLabel, args);
                if (!ok) {
                    sender.sendMessage("Использование: " + usage);
                }
                return true;
            }
        };
        command.setPermission(permission);
        Bukkit.getCommandMap().register("ruppim", command);
    }

    @Override
    public void onDisable() {
        this.enabled = false;
        if (this.anvil != null) {
            this.anvil.shutdown();
        }
    }

    @Override
    public void onLoad() {
    }

    @Override
    public File getDataFolder() {
        return this.dataFolder;
    }

    @Override
    public PluginDescriptionFile getDescription() {
        return this.description;
    }

    @Override
    public PluginMeta getPluginMeta() {
        return this.description;
    }

    @Override
    public FileConfiguration getConfig() {
        if (this.config == null) {
            this.reloadConfig();
        }
        return this.config;
    }

    @Override
    public InputStream getResource(String filename) {
        return null;
    }

    @Override
    public void saveConfig() {
        try {
            this.getConfig().save(new File(this.dataFolder, "config.yml"));
        } catch (IOException e) {
            this.logger.log(Level.SEVERE, "Could not save config.yml", e);
        }
    }

    @Override
    public void saveDefaultConfig() {
        File file = new File(this.dataFolder, "config.yml");
        if (file.exists()) {
            return;
        }
        YamlConfiguration defaults = new YamlConfiguration();
        defaults.set("vanilla-on-sneak", true);
        defaults.set("charm-effects", true);
        defaults.set("geyser-entity-window", false);
        defaults.options().header("vanilla-on-sneak: Shift + right click on an anvil opens the vanilla anvil (rename). false = no vanilla anvil at all.\n"
            + "charm-effects: effects of custom charms (drill, magnet, autosmelt...). Disable if they already work from another plugin.\n"
            + "geyser-entity-window: open the menu for Bedrock through the invisible inventoryui entity of RupGeyser. Off by default: that entity breaks the player's inventory.");
        this.dataFolder.mkdirs();
        try {
            defaults.save(file);
        } catch (IOException e) {
            this.logger.log(Level.WARNING, "Could not write default config.yml", e);
        }
    }

    @Override
    public void saveResource(String resourcePath, boolean replace) {
        throw new UnsupportedOperationException("built-in plugin has no resources");
    }

    @Override
    public void reloadConfig() {
        this.config = YamlConfiguration.loadConfiguration(new File(this.dataFolder, "config.yml"));
    }

    @Override
    @SuppressWarnings("deprecation")
    public PluginLoader getPluginLoader() {
        throw new UnsupportedOperationException("built-in plugin has no loader");
    }

    @Override
    public Server getServer() {
        return Bukkit.getServer();
    }

    @Override
    public boolean isEnabled() {
        return this.enabled;
    }

    @Override
    public boolean isNaggable() {
        return false;
    }

    @Override
    public void setNaggable(boolean canNag) {
    }

    @Override
    public ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
        return null;
    }

    @Override
    public BiomeProvider getDefaultBiomeProvider(String worldName, String id) {
        return null;
    }

    @Override
    public Logger getLogger() {
        return this.logger;
    }

    @Override
    public String namespace() {
        return NAME.toLowerCase(java.util.Locale.ROOT);
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public LifecycleEventManager<Plugin> getLifecycleManager() {
        throw new UnsupportedOperationException("built-in plugin has no lifecycle manager");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return false;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return null;
    }
}

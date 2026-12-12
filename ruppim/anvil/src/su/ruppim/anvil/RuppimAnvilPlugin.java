package su.ruppim.anvil;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/** Наковальня Ruppim: полностью заменяет ванильную. Окно с невидимым маркером открывается на Bedrock через невидимую сущность. */
public final class RuppimAnvilPlugin extends JavaPlugin {
    private AnvilListener anvil;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.anvil = new AnvilListener(this, getConfig().getBoolean("vanilla-on-sneak", true));
        getServer().getPluginManager().registerEvents(this.anvil, this);
        bind("rup-anvil", this.anvil::command);
        bind("rup-charm", this.anvil::command);
        if (getConfig().getBoolean("charm-effects", true)) {
            CharmEffects effects = new CharmEffects(this);
            getServer().getPluginManager().registerEvents(effects, this);
            bind("rup-trash", (sender, command, label, args) -> effects.trash(sender, args));
        }
    }

    private void bind(String name, org.bukkit.command.CommandExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command != null) {
            command.setExecutor(executor);
        }
    }

    @Override
    public void onDisable() {
        if (this.anvil != null) {
            this.anvil.shutdown();
        }
    }
}

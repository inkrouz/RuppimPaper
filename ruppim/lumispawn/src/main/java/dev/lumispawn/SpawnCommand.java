package dev.lumispawn;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;

final class SpawnCommand implements TabExecutor {
    private final LumiSpawn plugin;

    SpawnCommand(LumiSpawn plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0) {
            if (!args[0].equalsIgnoreCase("reload")) {
                plugin.send(sender, "messages.usage");
            } else if (!sender.hasPermission("lumispawn.reload")) {
                plugin.send(sender, "messages.no-permission");
            } else {
                plugin.reload();
                plugin.send(sender, "messages.reloaded");
            }
            return true;
        }
        if (!(sender instanceof Player player)) {
            plugin.send(sender, "messages.player-only");
        } else if (!player.hasPermission("lumispawn.use")) {
            plugin.send(player, "messages.no-permission");
        } else if (plugin.teleports().isPending(player)) {
            plugin.send(player, "messages.delay-already");
        } else {
            int delay = plugin.delayFor(player);
            if (delay <= 0) {
                plugin.toSpawn(player, "messages.teleported");
            } else {
                plugin.teleports().start(player, delay);
                plugin.send(player, "messages.delay-start", "{seconds}", String.valueOf(delay));
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 && sender.hasPermission("lumispawn.reload") && "reload".startsWith(args[0].toLowerCase())
                ? List.of("reload") : List.of();
    }
}

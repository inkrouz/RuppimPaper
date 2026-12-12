package su.ruppim.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

/**
 * Players may only use the short command name: "/minecraft:give" or "/plugin:cmd" is treated as unknown
 * when "/give" or "/cmd" exists. Console, command blocks and plugins are not affected.
 */
public final class NamespaceBlocker implements Listener {

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        String label = event.getMessage().substring(1).split(" ", 2)[0];
        int colon = label.indexOf(':');
        if (colon < 0 || Bukkit.getCommandMap().getCommand(label.substring(colon + 1)) == null) {
            return;
        }
        event.setCancelled(true);
        event.getPlayer().sendMessage(Component.translatable("command.unknown.command", NamedTextColor.RED));
    }
}

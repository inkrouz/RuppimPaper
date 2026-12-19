package su.ruppim.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.ServerCommandEvent;

/**
 * Stops "/enchant @s sharpness 666": the level may not exceed the enchantment's normal maximum.
 * Applies to players (operators included) and to the console.
 */
public final class EnchantLimiter implements Listener {

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayer(PlayerCommandPreprocessEvent event) {
        String reason = check(event.getMessage().substring(1));
        if (reason != null) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Component.text(reason, NamedTextColor.RED));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onConsole(ServerCommandEvent event) {
        String reason = check(event.getCommand());
        if (reason != null) {
            event.setCancelled(true);
            event.getSender().sendMessage(Component.text(reason, NamedTextColor.RED));
        }
    }

    /** @return an error message if the command is an over-limit enchant, otherwise null */
    private static String check(String command) {
        String[] args = command.trim().split("\\s+");
        if (args.length < 4) {
            return null; // no explicit level: vanilla uses level 1
        }
        String label = args[0].toLowerCase(java.util.Locale.ROOT);
        if (!label.equals("enchant") && !label.equals("minecraft:enchant")) {
            return null;
        }
        NamespacedKey key = NamespacedKey.fromString(args[2].toLowerCase(java.util.Locale.ROOT));
        if (key == null) {
            return null;
        }
        Enchantment enchantment = Registry.ENCHANTMENT.get(key);
        if (enchantment == null) {
            return null; // vanilla reports the unknown enchantment itself
        }
        int level;
        try {
            level = Integer.parseInt(args[3]);
        } catch (NumberFormatException ex) {
            return null;
        }
        if (level > enchantment.getMaxLevel()) {
            return "Level " + level + " is higher than the maximum level of " + enchantment.getMaxLevel() + " supported by that enchantment";
        }
        return null;
    }
}

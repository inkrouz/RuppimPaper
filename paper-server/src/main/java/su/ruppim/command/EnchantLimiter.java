package su.ruppim.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.inventory.ItemStack;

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
            return;
        }
        if (event.getPlayer().isOp() && enchantUnlimited(event.getPlayer(), event.getMessage().substring(1))) {
            event.setCancelled(true);
        }
    }

    /**
     * OP: /enchant кладёт чар на любой предмет, даже если он несовместим с уже наложенными.
     *
     * @return false, если команду нужно отдать ванильному обработчику (не /enchant или ошибка в аргументах)
     */
    private static boolean enchantUnlimited(Player sender, String command) {
        String[] args = command.trim().split("\\s+");
        if (args.length < 3 || args.length > 4) {
            return false;
        }
        String label = args[0].toLowerCase(java.util.Locale.ROOT);
        if (!label.equals("enchant") && !label.equals("minecraft:enchant")) {
            return false;
        }
        NamespacedKey key = NamespacedKey.fromString(args[2].toLowerCase(java.util.Locale.ROOT));
        Enchantment enchantment = key == null ? null : Registry.ENCHANTMENT.get(key);
        if (enchantment == null) {
            return false;
        }
        int level;
        List<Entity> targets;
        try {
            level = args.length == 4 ? Integer.parseInt(args[3]) : 1;
            targets = Bukkit.selectEntities(sender, args[1]);
        } catch (IllegalArgumentException ex) {
            return false;
        }
        if (level < 1) {
            return false;
        }
        int done = 0;
        for (Entity entity : targets) {
            if (!(entity instanceof LivingEntity living) || living.getEquipment() == null) {
                continue;
            }
            ItemStack item = living.getEquipment().getItemInMainHand();
            if (item.isEmpty()) {
                continue;
            }
            item.addUnsafeEnchantment(enchantment, level);
            living.getEquipment().setItemInMainHand(item);
            done++;
        }
        sender.sendMessage(done > 0
                ? Component.text("Зачаровано предметов: " + done, NamedTextColor.GREEN)
                : Component.text("Нет предмета в руке", NamedTextColor.RED));
        return true;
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

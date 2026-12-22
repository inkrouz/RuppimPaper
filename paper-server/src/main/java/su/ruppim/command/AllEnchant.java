package su.ruppim.command;

import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** /allench: все подходящие предмету ванильные чары максимального уровня сразу. Только для OP. */
public final class AllEnchant {
    /** Шёлковое касание отменяет удачу, тягун мешает верности и громовержцу. */
    private static final Set<String> SKIP = Set.of("silk_touch", "riptide");

    private AllEnchant() {
    }

    public static boolean run(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player) || !player.isOp()) {
            sender.sendMessage(Component.text("Команда только для OP в игре", NamedTextColor.RED));
            return true;
        }
        if (args.length != 0) {
            return false;
        }
        ItemStack item = player.getInventory().getItemInMainHand();
        int added = 0;
        if (!item.isEmpty()) {
            for (Enchantment enchantment : Registry.ENCHANTMENT) {
                NamespacedKey key = enchantment.getKey();
                if (!key.getNamespace().equals(NamespacedKey.MINECRAFT) || enchantment.isCursed()
                        || SKIP.contains(key.getKey()) || !enchantment.canEnchantItem(item)) {
                    continue;
                }
                if (item.getEnchantmentLevel(enchantment) < enchantment.getMaxLevel()) {
                    item.addUnsafeEnchantment(enchantment, enchantment.getMaxLevel());
                    added++;
                }
            }
            player.getInventory().setItemInMainHand(item);
        }
        player.sendMessage(added > 0
                ? Component.text("Наложено чар: " + added, NamedTextColor.GREEN)
                : Component.text("Нечего накладывать на этот предмет", NamedTextColor.RED));
        return true;
    }
}

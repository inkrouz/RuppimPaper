package su.ruppim.anvil;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

final class Recipes {
    private static final Map<String, Set<Integer>> VANILLA = Map.of(
            "protection", Set.of(5), "unbreaking", Set.of(4, 5), "sharpness", Set.of(6, 7),
            "efficiency", Set.of(6, 7, 8, 9, 10), "fortune", Set.of(4, 5, 7));

    record Result(ItemStack item, int levels, int firstUsed, int secondUsed, int limit) {}

    /** unlimited (OP): любые чары на любой предмет, несовместимые вместе, без лимита "слишком дорого". */
    static Result compute(ItemStack first, ItemStack second, boolean unlimited) {
        if (first == null || first.isEmpty() || second == null || second.isEmpty()) return null;
        if (isPotion(first) || isPotion(second)) return null;
        if (first.getAmount() != 1) return null;
        if (second.getType() != Material.ENCHANTED_BOOK) return repair(first, second, unlimited);
        if (second.getAmount() != 1) return null;
        // книги плагина RuppimEnchantsPaper считаются по его правилам
        if (PluginCharms.hasCustom(second)) return PluginCharms.combine(first, second);
        Result result = computeBook(first, second, unlimited);
        if (result == null && PluginCharms.isSpecial(second)) return PluginCharms.combine(first, second);
        return result;
    }

    private static Result computeBook(ItemStack first, ItemStack second, boolean unlimited) {
        ItemStack output = first.clone();
        ItemMeta meta = output.getItemMeta();
        if (meta == null) return null;
        if (!(second.getItemMeta() instanceof EnchantmentStorageMeta source)) return null;
        int levels = mergeEnchantments(first, meta, source.getStoredEnchants(), true, unlimited);
        return levels == 0 ? null : finish(output, meta, second, levels, 1, unlimited);
    }

    private static int mergeEnchantments(ItemStack target, ItemMeta meta, Map<Enchantment, Integer> additions, boolean book, boolean unlimited) {
        EnchantmentStorageMeta storage = meta instanceof EnchantmentStorageMeta m ? m : null;
        Map<Enchantment, Integer> existing = new LinkedHashMap<>(storage == null ? meta.getEnchants() : storage.getStoredEnchants());
        int cost = 0;
        for (var entry : additions.entrySet()) {
            Enchantment enchant = entry.getKey();
            int added = entry.getValue();
            int max = enchant.getMaxLevel();
            if (added > max && (!book || !enchant.getKey().getNamespace().equals("minecraft")
                    || !VANILLA.getOrDefault(enchant.getKey().getKey(), Set.of()).contains(added))) continue;
            // ванильные чары совмещаются все (защита + огнеупорность + взрывоустойчивость и т.д.)
            if (!unlimited && ((storage == null && !enchant.canEnchantItem(target)) || existing.keySet().stream().anyMatch(e -> !e.equals(enchant) && !(isVanilla(e) && isVanilla(enchant)) && e.conflictsWith(enchant)))) continue;
            int old = existing.getOrDefault(enchant, 0);
            int next = Math.min(Math.max(max, added), old == added ? old + 1 : Math.max(old, added));
            if (next <= old) continue;
            if (storage != null) storage.addStoredEnchant(enchant, next, true);
            else meta.addEnchant(enchant, next, true);
            existing.put(enchant, next);
            cost += book ? Math.max(1, next - old) : next;
        }
        return cost;
    }

    private static boolean isVanilla(Enchantment enchant) {
        return enchant.getKey().getNamespace().equals("minecraft");
    }

    private static Result repair(ItemStack first, ItemStack second, boolean unlimited) {
        if (!(first.getItemMeta() instanceof Damageable meta)) return null;
        int max = meta.hasMaxDamage() ? meta.getMaxDamage() : first.getType().getMaxDurability();
        if (max <= 0) return null;
        int cost, used;
        if (materialRepairs(first.getType(), second.getType()) && max >= 4) {
            int quarter = max / 4;
            used = Math.min(second.getAmount(), (int) ((meta.getDamage() + (long) quarter - 1) / quarter));
            if (used == 0) return null;
            meta.setDamage((int) Math.max(0, meta.getDamage() - (long) used * quarter));
            cost = used;
        } else if (first.getType() == second.getType() && second.getAmount() == 1 && second.getItemMeta() instanceof Damageable other) {
            // Do not silently discard custom enchants of the plugin on the sacrificed item.
            if (PluginCharms.hasCustom(second)) return null;
            int currentDamage = meta.getDamage();
            int improved = (int) Math.max(0, currentDamage + (long) other.getDamage() - max - max * 12L / 100);
            cost = mergeEnchantments(first, meta, other.getEnchants(), false, unlimited);
            if (improved < currentDamage) { meta.setDamage(improved); cost += 2; }
            used = 1;
        } else return null;
        return cost == 0 ? null : finish(first.clone(), meta, second, cost, used, unlimited);
    }

    private static boolean materialRepairs(Material target, Material material) {
        String name = target.name();
        return switch (material) {
            case IRON_INGOT -> name.startsWith("IRON_") || name.startsWith("CHAINMAIL_") || target == Material.SHIELD;
            case GOLD_INGOT -> name.startsWith("GOLDEN_");
            case DIAMOND -> name.startsWith("DIAMOND_");
            case NETHERITE_INGOT -> name.startsWith("NETHERITE_");
            case COPPER_INGOT -> name.startsWith("COPPER_");
            case LEATHER -> name.startsWith("LEATHER_");
            case PHANTOM_MEMBRANE -> target == Material.ELYTRA;
            case TURTLE_SCUTE -> target == Material.TURTLE_HELMET;
            case ARMADILLO_SCUTE -> target == Material.WOLF_ARMOR;
            case COBBLESTONE, BLACKSTONE, COBBLED_DEEPSLATE -> name.startsWith("STONE_");
            default -> name.startsWith("WOODEN_") && org.bukkit.Tag.PLANKS.isTagged(material);
        };
    }

    private static Result finish(ItemStack output, ItemMeta meta, ItemStack second, int levels, int used, boolean unlimited) {
        // без штрафа за прошлые использования наковальни: иначе после пары книг уже "слишком дорого"
        if (meta instanceof Repairable r) r.setRepairCost(0);
        output.setItemMeta(meta);
        int limit = unlimited ? Integer.MAX_VALUE : 39;
        return new Result(output, Math.min(levels, limit), 1, used, limit);
    }

    /** Зелья (обычные, взрывные, туманные): совмещение в наковальне отключено. */
    static boolean isPotion(ItemStack item) {
        if (item == null) return false;
        Material type = item.getType();
        return type == Material.POTION || type == Material.SPLASH_POTION || type == Material.LINGERING_POTION;
    }

    /** Почему для этой пары нет результата, словами для игрока. null, если объяснять нечего. */
    static String explain(ItemStack target, ItemStack material, boolean unlimited) {
        if (target == null || target.isEmpty() || material == null || material.isEmpty()) return null;
        if (compute(target, material, unlimited) != null) return null;
        if (isPotion(target) || isPotion(material)) return "Совмещение зелий в наковальне отключено";
        if (material.getType() != Material.ENCHANTED_BOOK) return "Слева предмет, справа книга, материал или такой же предмет";
        if (target.getAmount() != 1) return "Предмет должен быть один, а не стопка";
        if (material.getAmount() != 1) return "Книга должна быть одна";
        return "Эта книга ничего не улучшает у этого предмета";
    }

    static boolean canPay(Player player, Result result) {
        return player.getGameMode() == GameMode.CREATIVE || ((player.isOp() || result.levels <= result.limit) && player.getLevel() >= result.levels);
    }

    static void pay(Player player, Result result) {
        if (player.getGameMode() != GameMode.CREATIVE) player.giveExpLevels(-result.levels);
        player.playSound(player, Sound.BLOCK_ANVIL_USE, 1, 1);
    }
}

package su.ruppim.anvil;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Recipes {
    record Charm(String id, String name, int limit, String targets) {
        NamespacedKey key() {
            return new NamespacedKey("ruppim", "charm_" + id);
        }

        boolean accepts(Material material) {
            String type = material.name();
            for (String target : targets.split(" ")) {
                if (type.equals(target) || type.endsWith("_" + target)) return true;
            }
            return false;
        }
    }

    static final List<Charm> CHARMS = List.of(
            new Charm("drill", "Бур", 2, "PICKAXE SHOVEL"),
            new Charm("lumberjack", "Лесник", 1, "AXE"),
            new Charm("lavawalker", "Лаваход", 2, "BOOTS"),
            new Charm("magnet", "Магнит", 1, "PICKAXE SHOVEL AXE HOE SHEARS"),
            new Charm("auto_smelt", "Автопереплавка", 1, "PICKAXE"),
            new Charm("poison", "Яд", 1, "SWORD"),
            new Charm("teleport", "Телепорт", 1, "BOW CROSSBOW TRIDENT"),
            new Charm("protector", "Защитник", 1, "HOE"),
            new Charm("farmer", "Фермер", 1, "HOE"),
            new Charm("vacuum", "Пылесос", 1, "SHULKER_BOX"),
            new Charm("chance", "Шанс", 1, ""),
            new Charm("trash", "Очистка", 1, "PICKAXE SHOVEL AXE HOE"));

    private static final Map<String, Set<Integer>> VANILLA = Map.of(
            "protection", Set.of(5), "unbreaking", Set.of(4, 5), "sharpness", Set.of(6, 7),
            "efficiency", Set.of(6, 7, 8, 9, 10), "fortune", Set.of(4, 5, 7));
    private static final NamespacedKey MIX = new NamespacedKey("ruppim", "mixed_potion_kinds");

    record Result(ItemStack item, int levels, int firstUsed, int secondUsed) {}

    static int level(ItemStack item, String id) {
        return item == null || !item.hasItemMeta() ? 0 : item.getItemMeta().getPersistentDataContainer()
                .getOrDefault(new NamespacedKey("ruppim", "charm_" + id), PersistentDataType.INTEGER, 0);
    }

    static ItemStack book(String id, int level) {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        EnchantmentStorageMeta meta = (EnchantmentStorageMeta) book.getItemMeta();
        for (Charm charm : CHARMS) {
            if (!charm.id.equals(id) || level < 1 || level > charm.limit) continue;
            meta.getPersistentDataContainer().set(charm.key(), PersistentDataType.INTEGER, level);
            meta.setDisplayName(charm.name + " " + level);
            meta.setEnchantmentGlintOverride(true);
            book.setItemMeta(meta);
            return book;
        }
        if (!VANILLA.getOrDefault(id, Set.of()).contains(level)) return null;
        Enchantment enchantment = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(id));
        if (enchantment == null) return null;
        meta.addStoredEnchant(enchantment, level, true);
        book.setItemMeta(meta);
        return book;
    }

    static Result compute(ItemStack first, ItemStack second) {
        if (first == null || first.isEmpty() || second == null || second.isEmpty()) return null;
        if (first.getType() == Material.POTION && second.getType() == Material.POTION) return mix(first, second);
        if (first.getAmount() != 1) return null;
        if (second.getType() != Material.ENCHANTED_BOOK) return repair(first, second);
        if (second.getAmount() != 1) return null;
        ItemStack output = first.clone();
        ItemMeta meta = output.getItemMeta();
        if (meta == null) return null;
        int levels = 0;
        boolean isBook = meta instanceof EnchantmentStorageMeta;
        var data = meta.getPersistentDataContainer();
        boolean custom = false;
        for (Charm charm : CHARMS) {
            int added = level(second, charm.id);
            if (added < 1 || added > charm.limit) continue;
            custom = true;
            if (!isBook && !charm.accepts(first.getType())
                    && !(charm.id.equals("chance") && first.getType().getMaxDurability() > 0)) continue;
            int old = level(first, charm.id);
            int next = Math.min(charm.limit, old == added ? old + 1 : Math.max(old, added));
            if (next <= old) continue;
            data.set(charm.key(), PersistentDataType.INTEGER, next);
            List<String> lore = meta.getLore() == null ? new ArrayList<>() : new ArrayList<>(meta.getLore());
            lore.remove(charm.name + " " + old);
            lore.add(charm.name + " " + next);
            meta.setLore(lore);
            meta.setEnchantmentGlintOverride(true);
            levels += 2 * (next - old);
        }
        if (!custom) {
            if (!(second.getItemMeta() instanceof EnchantmentStorageMeta source)) return null;
            levels = mergeEnchantments(first, meta, source.getStoredEnchants(), true);
        }
        return levels == 0 ? null : finish(output, meta, second, levels, 1);
    }

    private static int mergeEnchantments(ItemStack target, ItemMeta meta, Map<Enchantment, Integer> additions, boolean book) {
        EnchantmentStorageMeta storage = meta instanceof EnchantmentStorageMeta m ? m : null;
        Map<Enchantment, Integer> existing = new LinkedHashMap<>(storage == null ? meta.getEnchants() : storage.getStoredEnchants());
        int cost = 0;
        for (var entry : additions.entrySet()) {
            Enchantment enchant = entry.getKey();
            int added = entry.getValue();
            int max = enchant.getMaxLevel();
            if (added > max && (!book || !enchant.getKey().getNamespace().equals("minecraft")
                    || !VANILLA.getOrDefault(enchant.getKey().getKey(), Set.of()).contains(added))) continue;
            if ((storage == null && !enchant.canEnchantItem(target)) || existing.keySet().stream().anyMatch(e -> !e.equals(enchant) && e.conflictsWith(enchant))) continue;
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

    private static Result repair(ItemStack first, ItemStack second) {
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
            // Do not silently discard unique charm data on the sacrificed item.
            if (CHARMS.stream().anyMatch(charm -> level(second, charm.id) > 0)) return null;
            int currentDamage = meta.getDamage();
            int improved = (int) Math.max(0, currentDamage + (long) other.getDamage() - max - max * 12L / 100);
            cost = mergeEnchantments(first, meta, other.getEnchants(), false);
            if (improved < currentDamage) { meta.setDamage(improved); cost += 2; }
            used = 1;
        } else return null;
        return cost == 0 ? null : finish(first.clone(), meta, second, cost, used);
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

    private static Result finish(ItemStack output, ItemMeta meta, ItemStack second, int levels, int used) {
        int prior = meta instanceof Repairable r ? r.getRepairCost() : 0;
        int bookPenalty = second.getItemMeta() instanceof Repairable r ? r.getRepairCost() : 0;
        if (meta instanceof Repairable r) r.setRepairCost((int) Math.min(Integer.MAX_VALUE, 2L * Math.max(prior, bookPenalty) + 1));
        output.setItemMeta(meta);
        return new Result(output, (int) Math.min(Integer.MAX_VALUE, (long) levels + prior + bookPenalty), 1, used);
    }

    private static Result mix(ItemStack first, ItemStack second) {
        if (first.getAmount() != second.getAmount()) return null;
        PotionMeta a = (PotionMeta) first.getItemMeta();
        PotionMeta b = (PotionMeta) second.getItemMeta();
        List<PotionEffect> aEffects = effects(a);
        List<PotionEffect> bEffects = effects(b);
        if (aEffects.isEmpty() || bEffects.isEmpty()) return null;
        Set<String> kinds = new java.util.LinkedHashSet<>();
        for (PotionMeta meta : List.of(a, b)) {
            String stored = meta.getPersistentDataContainer().get(MIX, PersistentDataType.STRING);
            if (stored != null) kinds.addAll(List.of(stored.split(",")));
            else if (meta.getBasePotionType() != null) kinds.add(meta.getBasePotionType().getKey().getKey().replaceFirst("^(long_|strong_)", ""));
        }
        if (kinds.contains("turtle_master") && (kinds.contains("healing") || kinds.contains("regeneration"))) return null;
        Map<PotionEffectType, PotionEffect> merged = new LinkedHashMap<>();
        for (List<PotionEffect> pair : List.of(aEffects, bEffects)) {
            for (PotionEffect effect : pair) merged.merge(effect.getType(), effect, (left, right) -> new PotionEffect(left.getType(),
                    left.isInfinite() || right.isInfinite() ? PotionEffect.INFINITE_DURATION : Math.max(left.getDuration(), right.getDuration()),
                    Math.max(left.getAmplifier(), right.getAmplifier())));
        }
        if (merged.size() > 5) return null;
        ItemStack output = new ItemStack(Material.POTION);
        PotionMeta meta = (PotionMeta) output.getItemMeta();
        meta.setMaxStackSize(Math.max(first.getAmount(), Math.min(first.getMaxStackSize(), second.getMaxStackSize())));
        meta.setDisplayName("Смешанное зелье");
        meta.getPersistentDataContainer().set(MIX, PersistentDataType.STRING, String.join(",", kinds));
        merged.values().forEach(effect -> meta.addCustomEffect(effect, true));
        meta.setLore(merged.values().stream().map(effect -> {
            String key = effect.getType().getKey().getKey().replace('_', ' ');
            return "§9" + key + " " + (effect.getAmplifier() + 1) + (effect.isInfinite() ? " ∞" : " · " + effect.getDuration() / 20 + " с");
        }).toList());
        output.setItemMeta(meta);
        output.setAmount(first.getAmount());
        return new Result(output, 5, first.getAmount(), second.getAmount());
    }

    private static List<PotionEffect> effects(PotionMeta meta) {
        List<PotionEffect> effects = new ArrayList<>(meta.getCustomEffects());
        if (meta.getBasePotionType() != null) effects.addAll(meta.getBasePotionType().getPotionEffects());
        return effects;
    }

    static boolean canPay(Player player, Result result) {
        return player.getGameMode() == GameMode.CREATIVE || (result.levels <= 39 && player.getLevel() >= result.levels);
    }

    static void pay(Player player, Result result) {
        if (player.getGameMode() != GameMode.CREATIVE) player.giveExpLevels(-result.levels);
        player.playSound(player, Sound.BLOCK_ANVIL_USE, 1, 1);
    }
}

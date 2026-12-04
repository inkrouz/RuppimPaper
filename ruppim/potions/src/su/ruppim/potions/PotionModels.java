package su.ruppim.potions;

import java.util.List;
import java.util.Map;
import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionType;

/**
 * Модель предмета для каждого зелья: ruppim:potion_N, ruppim:potion_splash_N, ruppim:potion_lingering_N
 * и ruppim:potion_mix_A_B для смесей из двух видов. Как в Ruppim (PotionVariants/MixIcons). Эти же идентификаторы
 * прописаны в маппинге Geyser (ruppim_potions.json), там они получают размер стака 64 и иконку из ruppim_icons.mcpack.
 */
final class PotionModels {
    /** Номер зелья в таблице Ruppim по ключу PotionType. */
    private static final Map<String, Integer> AUX = Map.ofEntries(
        Map.entry("water", 0),
        Map.entry("mundane", 1),
        Map.entry("thick", 3),
        Map.entry("awkward", 4),
        Map.entry("night_vision", 5),
        Map.entry("long_night_vision", 6),
        Map.entry("invisibility", 7),
        Map.entry("long_invisibility", 8),
        Map.entry("leaping", 9),
        Map.entry("long_leaping", 10),
        Map.entry("strong_leaping", 11),
        Map.entry("fire_resistance", 12),
        Map.entry("long_fire_resistance", 13),
        Map.entry("swiftness", 14),
        Map.entry("long_swiftness", 15),
        Map.entry("strong_swiftness", 16),
        Map.entry("slowness", 17),
        Map.entry("long_slowness", 18),
        Map.entry("water_breathing", 19),
        Map.entry("long_water_breathing", 20),
        Map.entry("healing", 21),
        Map.entry("strong_healing", 22),
        Map.entry("harming", 23),
        Map.entry("strong_harming", 24),
        Map.entry("poison", 25),
        Map.entry("long_poison", 26),
        Map.entry("strong_poison", 27),
        Map.entry("regeneration", 28),
        Map.entry("long_regeneration", 29),
        Map.entry("strong_regeneration", 30),
        Map.entry("strength", 31),
        Map.entry("long_strength", 32),
        Map.entry("strong_strength", 33),
        Map.entry("weakness", 34),
        Map.entry("long_weakness", 35),
        Map.entry("turtle_master", 37),
        Map.entry("long_turtle_master", 38),
        Map.entry("strong_turtle_master", 39),
        Map.entry("slow_falling", 40),
        Map.entry("long_slow_falling", 41),
        Map.entry("strong_slowness", 42),
        Map.entry("wind_charged", 43),
        Map.entry("weaving", 44),
        Map.entry("oozing", 45),
        Map.entry("infested", 46));

    /** Порядок видов в таблице иконок смесей (как MixIcons.KINDS). */
    private static final List<String> KINDS = List.of("swiftness", "slowness", "strength", "healing", "harming",
        "leaping", "regeneration", "fire_resistance", "water_breathing", "invisibility", "nightvision", "weakness",
        "poison", "turtle_master", "slow_falling");

    static final int MIXED_AUX = 47;
    static final NamespacedKey KINDS_KEY = new NamespacedKey("ruppim", "mix_kinds");

    private PotionModels() {
    }

    /** Модель предмета для зелья или null, если для него нет варианта. */
    static Key model(ItemStack item) {
        if (!PotionMixer.isPotion(item) || !(item.getItemMeta() instanceof PotionMeta meta)) {
            return null;
        }
        String prefix = switch (item.getType()) {
            case POTION -> "potion_";
            case SPLASH_POTION -> "potion_splash_";
            default -> "potion_lingering_";
        };
        String stored = meta.getPersistentDataContainer().get(KINDS_KEY, PersistentDataType.STRING);
        if (stored != null) {
            String[] kinds = stored.split(",");
            if (item.getType() == Material.POTION && kinds.length == 2) {
                int a = KINDS.indexOf(kinds[0]);
                int b = KINDS.indexOf(kinds[1]);
                if (a >= 0 && b >= 0 && a != b) {
                    return Key.key("ruppim", "potion_mix_" + a + "_" + b);
                }
            }
            return Key.key("ruppim", prefix + MIXED_AUX);
        }
        PotionType base = meta.getBasePotionType();
        if (base == null) {
            return meta.hasCustomEffects() ? Key.key("ruppim", prefix + MIXED_AUX) : null;
        }
        Integer aux = AUX.get(base.getKey().getKey());
        return aux == null ? null : Key.key("ruppim", prefix + aux);
    }
}

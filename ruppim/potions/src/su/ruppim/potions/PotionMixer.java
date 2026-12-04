package su.ruppim.potions;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

/**
 * Совмещение двух питьевых зелий, как в Ruppim (MixedPotion): результат хранит все эффекты обоих зелий.
 * Не больше {@link #MAX_EFFECTS} эффектов, зелье Черепашьего мастера не совмещается с исцелением и регенерацией.
 */
final class PotionMixer {
    static final int MAX_EFFECTS = 5;
    private static final NamespacedKey KINDS = PotionModels.KINDS_KEY;

    private PotionMixer() {
    }

    /** Любое зелье (обычное, взрывное, туманное): для стака. */
    static boolean isPotion(ItemStack item) {
        if (item == null) {
            return false;
        }
        Material type = item.getType();
        return type == Material.POTION || type == Material.SPLASH_POTION || type == Material.LINGERING_POTION;
    }

    /** Все эффекты зелья: базовые и пользовательские. */
    static List<PotionEffect> effectsOf(ItemStack item) {
        List<PotionEffect> result = new ArrayList<>();
        if (!isPotion(item) || !(item.getItemMeta() instanceof PotionMeta meta)) {
            return result;
        }
        PotionType base = meta.getBasePotionType();
        if (base != null) {
            result.addAll(base.getPotionEffects());
        }
        result.addAll(meta.getCustomEffects());
        return result;
    }

    /** Подходит ли для совмещения: питьевое зелье хотя бы с одним эффектом (как в Ruppim). */
    static boolean accepts(ItemStack item) {
        return item != null && item.getType() == Material.POTION && !effectsOf(item).isEmpty();
    }

    private static Set<String> kindsOf(ItemStack item) {
        Set<String> kinds = new LinkedHashSet<>();
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        String stored = meta.getPersistentDataContainer().get(KINDS, PersistentDataType.STRING);
        if (stored != null) {
            for (String kind : stored.split(",")) {
                if (!kind.isEmpty()) {
                    kinds.add(kind);
                }
            }
            return kinds;
        }
        PotionType base = meta.getBasePotionType();
        if (base != null) {
            kinds.add(base.getKey().getKey()
                .replace("long_", "").replace("strong_", "").replace("night_vision", "nightvision"));
        }
        return kinds;
    }

    /**
     * Совмещает два зелья. Количество результата = минимум из двух стаков.
     * Возвращает null, если нельзя: не питьевое зелье, нет эффектов, Черепаший мастер с исцелением или
     * регенерацией, либо больше {@link #MAX_EFFECTS} эффектов.
     */
    static ItemStack combine(ItemStack first, ItemStack second, int stackSize) {
        if (!accepts(first) || !accepts(second)) {
            return null;
        }
        Set<String> kinds = kindsOf(first);
        kinds.addAll(kindsOf(second));
        if (kinds.contains("turtle_master") && (kinds.contains("healing") || kinds.contains("regeneration"))) {
            return null;
        }
        Map<PotionEffectType, PotionEffect> merged = new LinkedHashMap<>();
        for (ItemStack source : new ItemStack[] {first, second}) {
            for (PotionEffect effect : effectsOf(source)) {
                PotionEffect present = merged.get(effect.getType());
                if (present == null) {
                    merged.put(effect.getType(), effect);
                } else {
                    // Как в Ruppim: максимум силы и максимум длительности по отдельности.
                    merged.put(effect.getType(), new PotionEffect(effect.getType(),
                        Math.max(present.getDuration(), effect.getDuration()),
                        Math.max(present.getAmplifier(), effect.getAmplifier())));
                }
            }
        }
        if (merged.size() > MAX_EFFECTS) {
            return null;
        }
        ItemStack result = new ItemStack(Material.POTION);
        PotionMeta meta = (PotionMeta) result.getItemMeta();
        List<Component> lore = new ArrayList<>();
        for (PotionEffect effect : merged.values()) {
            meta.addCustomEffect(effect, true);
            lore.add(line(effect));
        }
        meta.displayName(Component.text("Смешанное зелье", NamedTextColor.LIGHT_PURPLE)
            .decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(KINDS, PersistentDataType.STRING, String.join(",", kinds));
        result.setItemMeta(meta);
        // Эффекты уже в описании: прячем стандартную строку эффектов, чтобы не дублировалась.
        result.setData(DataComponentTypes.TOOLTIP_DISPLAY,
            TooltipDisplay.tooltipDisplay().addHiddenComponents(DataComponentTypes.POTION_CONTENTS).build());
        result.setData(DataComponentTypes.MAX_STACK_SIZE, stackSize);
        net.kyori.adventure.key.Key model = PotionModels.model(result);
        if (model != null) {
            result.setData(DataComponentTypes.ITEM_MODEL, model);
        }
        result.setAmount(Math.min(first.getAmount(), second.getAmount()));
        return result;
    }

    private static Component line(PotionEffect effect) {
        String text = name(effect.getType()) + roman(effect.getAmplifier() + 1);
        if (!effect.getType().isInstant()) {
            int sec = Math.max(0, effect.getDuration() / 20);
            text += " (" + (sec / 60) + ":" + String.format("%02d", sec % 60) + ")";
        }
        return Component.text(text, NamedTextColor.BLUE).decoration(TextDecoration.ITALIC, false);
    }

    private static String roman(int level) {
        return switch (level) {
            case 2 -> " II";
            case 3 -> " III";
            case 4 -> " IV";
            case 5 -> " V";
            default -> level > 5 ? " " + level : "";
        };
    }

    private static String name(PotionEffectType type) {
        return switch (type.getKey().getKey()) {
            case "speed" -> "Скорость";
            case "slowness" -> "Замедление";
            case "haste" -> "Спешка";
            case "mining_fatigue" -> "Усталость";
            case "strength" -> "Сила";
            case "instant_health" -> "Исцеление";
            case "instant_damage" -> "Мгновенный урон";
            case "jump_boost" -> "Прыгучесть";
            case "nausea" -> "Тошнота";
            case "regeneration" -> "Регенерация";
            case "resistance" -> "Сопротивление";
            case "fire_resistance" -> "Огнестойкость";
            case "water_breathing" -> "Подводное дыхание";
            case "invisibility" -> "Невидимость";
            case "blindness" -> "Слепота";
            case "night_vision" -> "Ночное зрение";
            case "hunger" -> "Голод";
            case "weakness" -> "Слабость";
            case "poison" -> "Отравление";
            case "wither" -> "Иссушение";
            case "levitation" -> "Левитация";
            case "slow_falling" -> "Медленное падение";
            default -> type.getKey().getKey();
        };
    }
}

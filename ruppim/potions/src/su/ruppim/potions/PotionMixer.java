package su.ruppim.potions;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

/** Логика совмещения двух зелий в одно с несколькими эффектами. */
final class PotionMixer {
    private PotionMixer() {
    }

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

    /** Подходит ли зелье для совмещения (есть хотя бы один эффект). */
    static boolean accepts(ItemStack item) {
        return isPotion(item) && !effectsOf(item).isEmpty();
    }

    /**
     * Совмещает два зелья. Возвращает null, если нельзя: разные виды (обычное/взрывное/туманное)
     * или у одного из зелий нет эффектов.
     */
    static ItemStack combine(ItemStack first, ItemStack second, int stackSize) {
        if (!accepts(first) || !accepts(second) || first.getType() != second.getType()) {
            return null;
        }
        int pairs = Math.min(first.getAmount(), second.getAmount());
        Map<PotionEffectType, PotionEffect> merged = new LinkedHashMap<>();
        for (PotionEffect effect : effectsOf(first)) {
            merge(merged, effect);
        }
        for (PotionEffect effect : effectsOf(second)) {
            merge(merged, effect);
        }
        ItemStack result = new ItemStack(first.getType());
        PotionMeta meta = (PotionMeta) result.getItemMeta();
        for (PotionEffect effect : merged.values()) {
            meta.addCustomEffect(effect, true);
        }
        meta.displayName(Component.text("Смешанное зелье", NamedTextColor.LIGHT_PURPLE)
            .decoration(TextDecoration.ITALIC, false));
        result.setItemMeta(meta);
        result.setData(io.papermc.paper.datacomponent.DataComponentTypes.MAX_STACK_SIZE, stackSize);
        result.setAmount(pairs);
        return result;
    }

    private static void merge(Map<PotionEffectType, PotionEffect> merged, PotionEffect effect) {
        PotionEffect current = merged.get(effect.getType());
        if (current == null) {
            merged.put(effect.getType(), effect);
            return;
        }
        // Одинаковый эффект: берём сильнее, при равной силе дольше.
        boolean stronger = effect.getAmplifier() > current.getAmplifier();
        boolean longer = effect.getAmplifier() == current.getAmplifier() && effect.getDuration() > current.getDuration();
        if (stronger || longer) {
            merged.put(effect.getType(), effect);
        }
    }
}

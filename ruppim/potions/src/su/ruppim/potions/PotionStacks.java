package su.ruppim.potions;

import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.key.Key;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Делает любые зелья стакающимися через компонент max_stack_size. */
final class PotionStacks {
    private final int size;

    PotionStacks(int size) {
        this.size = Math.max(1, Math.min(99, size));
    }

    int size() {
        return this.size;
    }

    /** Нужно ли выставить размер стака этому предмету. */
    boolean needs(ItemStack item) {
        if (!PotionMixer.isPotion(item) || item.isEmpty()) {
            return false;
        }
        if (item.getMaxStackSize() != this.size) {
            return true;
        }
        Key model = PotionModels.model(item);
        return model != null && !model.equals(item.getData(DataComponentTypes.ITEM_MODEL));
    }

    /** Возвращает копию зелья с нужным размером стака, либо сам предмет, если он не зелье. */
    ItemStack apply(ItemStack item) {
        if (!this.needs(item)) {
            return item;
        }
        ItemStack copy = item.clone();
        copy.setData(DataComponentTypes.MAX_STACK_SIZE, this.size);
        Key model = PotionModels.model(copy);
        if (model != null) {
            copy.setData(DataComponentTypes.ITEM_MODEL, model);
        }
        return copy;
    }

    /** Приводит к стаку все зелья в инвентаре. Возвращает true, если что-то изменилось. */
    boolean fix(Inventory inventory) {
        boolean changed = false;
        int slots = inventory.getSize();
        for (int slot = 0; slot < slots; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item != null && this.needs(item)) {
                inventory.setItem(slot, this.apply(item));
                changed = true;
            }
        }
        return changed;
    }
}

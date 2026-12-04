package su.ruppim.potions;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Меню «Наковальня зелий»: два входных слота и слот результата. */
final class PotionMenu implements InventoryHolder {
    static final int FIRST = 10;
    static final int SECOND = 12;
    static final int RESULT = 15;
    private static final int PLUS = 11;
    private static final int ARROW = 13;
    static final int SIZE = 27;

    private final Inventory inventory;
    private final int cost;
    private final int stackSize;

    PotionMenu(int cost, int stackSize) {
        this.cost = cost;
        this.stackSize = stackSize;
        this.inventory = Bukkit.createInventory(this, SIZE, Component.text("Наковальня зелий"));
        for (int slot = 0; slot < SIZE; slot++) {
            if (slot != FIRST && slot != SECOND && slot != RESULT) {
                this.inventory.setItem(slot, decoration(Material.GRAY_STAINED_GLASS_PANE, " "));
            }
        }
        this.inventory.setItem(PLUS, decoration(Material.ANVIL, "+  положите два зелья"));
        this.inventory.setItem(ARROW, decoration(Material.ARROW, "=  результат справа"));
        this.refresh();
    }

    @Override
    public Inventory getInventory() {
        return this.inventory;
    }

    static boolean isInputSlot(int slot) {
        return slot == FIRST || slot == SECOND;
    }

    private static ItemStack decoration(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        item.setItemMeta(meta);
        return item;
    }

    /** Результат совмещения для текущих входных слотов (null, если нельзя). */
    ItemStack preview() {
        return PotionMixer.combine(this.inventory.getItem(FIRST), this.inventory.getItem(SECOND), this.stackSize);
    }

    void refresh() {
        ItemStack first = this.inventory.getItem(FIRST);
        ItemStack second = this.inventory.getItem(SECOND);
        boolean empty = first == null || second == null;
        ItemStack result = empty ? null : this.preview();
        if (result == null) {
            this.inventory.setItem(RESULT, decoration(Material.BARRIER,
                empty ? "Результат" : "Эти зелья нельзя совместить"));
            return;
        }
        ItemMeta meta = result.getItemMeta();
        List<Component> lore = meta.lore() == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(meta.lore());
        lore.add(Component.text("Нажмите, чтобы забрать", NamedTextColor.GREEN).decoration(TextDecoration.ITALIC, false));
        if (this.cost > 0) {
            lore.add(Component.text("Стоимость: " + this.cost + " ур.", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        }
        meta.lore(lore);
        result.setItemMeta(meta);
        this.inventory.setItem(RESULT, result);
    }

    /** Забирает результат: списывает уровни, выдаёт зелье и пустую бутылку. */
    void combine(Player player) {
        ItemStack result = this.preview();
        if (result == null) {
            return;
        }
        if (this.cost > 0 && player.getGameMode() != org.bukkit.GameMode.CREATIVE) {
            if (player.getLevel() < this.cost) {
                player.sendMessage(Component.text("Нужно уровней опыта: " + this.cost, NamedTextColor.RED));
                return;
            }
            player.setLevel(player.getLevel() - this.cost);
        }
        int pairs = result.getAmount();
        for (int slot : new int[] {FIRST, SECOND}) {
            ItemStack rest = this.inventory.getItem(slot);
            if (rest != null) {
                rest.setAmount(rest.getAmount() - pairs);
                this.inventory.setItem(slot, rest.getAmount() > 0 ? rest : null);
            }
        }
        give(player, result);
        ItemStack bottles = new ItemStack(Material.GLASS_BOTTLE, pairs);
        give(player, bottles);
        player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_ANVIL_USE, 1.0F, 1.0F);
        this.refresh();
    }

    /** Возвращает игроку предметы из входных слотов. */
    void returnInputs(Player player) {
        for (int slot : new int[] {FIRST, SECOND}) {
            ItemStack item = this.inventory.getItem(slot);
            if (item != null) {
                give(player, item);
                this.inventory.setItem(slot, null);
            }
        }
    }

    /** Кладёт стак из инвентаря игрока во входные слоты (докладывает к такому же). Возвращает остаток. */
    ItemStack moveIn(ItemStack item) {
        ItemStack left = item.clone();
        for (int slot : new int[] {FIRST, SECOND}) {
            if (left.isEmpty()) {
                break;
            }
            ItemStack cur = this.inventory.getItem(slot);
            if (cur == null) {
                this.inventory.setItem(slot, left);
                return ItemStack.empty();
            }
            if (cur.isSimilar(left)) {
                int room = cur.getMaxStackSize() - cur.getAmount();
                int moved = Math.min(room, left.getAmount());
                if (moved > 0) {
                    cur.setAmount(cur.getAmount() + moved);
                    this.inventory.setItem(slot, cur);
                    left.setAmount(left.getAmount() - moved);
                }
            }
        }
        return left;
    }

    static void give(Player player, ItemStack item) {
        for (ItemStack left : player.getInventory().addItem(item).values()) {
            player.getWorld().dropItem(player.getLocation(), left);
        }
    }
}

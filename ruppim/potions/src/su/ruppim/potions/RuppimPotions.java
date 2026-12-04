package su.ruppim.potions;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class RuppimPotions extends JavaPlugin implements Listener {
    private int cost;

    @Override
    public void onEnable() {
        this.saveDefaultConfig();
        this.cost = Math.max(0, this.getConfig().getInt("cost-levels", 5));
        this.getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player player) {
            player.openInventory(new PotionMenu(this.cost).getInventory());
        } else {
            sender.sendMessage(Component.text("Команда только для игроков", NamedTextColor.RED));
        }
        return true;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof PotionMenu menu)
            || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        ClickType click = event.getClick();
        if (click == ClickType.DOUBLE_CLICK) {
            event.setCancelled(true);
            return;
        }
        boolean top = event.getClickedInventory() == event.getView().getTopInventory();
        if (!top) {
            // Клик по инвентарю игрока: shift-клик переносим вручную в свободный входной слот.
            if (event.isShiftClick()) {
                event.setCancelled(true);
                ItemStack item = event.getCurrentItem();
                if (item != null && PotionMixer.accepts(item)) {
                    for (int slot : new int[] {PotionMenu.FIRST, PotionMenu.SECOND}) {
                        if (menu.getInventory().getItem(slot) == null) {
                            menu.getInventory().setItem(slot, item.asOne());
                            item.setAmount(item.getAmount() - 1);
                            event.setCurrentItem(item.getAmount() > 0 ? item : null);
                            break;
                        }
                    }
                    this.refreshLater(menu);
                }
            }
            return;
        }
        int slot = event.getSlot();
        if (slot == PotionMenu.RESULT) {
            event.setCancelled(true);
            menu.combine(player);
            return;
        }
        if (!PotionMenu.isInputSlot(slot)) {
            event.setCancelled(true);
            return;
        }
        // Входной слот: можно положить только зелье (одно штуки), забрать можно всё.
        if (click == ClickType.NUMBER_KEY || click == ClickType.SWAP_OFFHAND) {
            event.setCancelled(true);
            return;
        }
        ItemStack cursor = event.getCursor();
        if (!cursor.isEmpty() && (!PotionMixer.accepts(cursor) || cursor.getAmount() > 1
            || menu.getInventory().getItem(slot) != null)) {
            event.setCancelled(true);
            return;
        }
        if (event.isShiftClick()) {
            // Shift-клик по входному слоту: вернуть предмет в инвентарь игрока.
            event.setCancelled(true);
            ItemStack item = event.getCurrentItem();
            if (item != null) {
                PotionMenu.give(player, item);
                menu.getInventory().setItem(slot, null);
            }
        }
        this.refreshLater(menu);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof PotionMenu) {
            for (int raw : event.getRawSlots()) {
                if (raw < PotionMenu.SIZE) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof PotionMenu menu && event.getPlayer() instanceof Player player) {
            menu.returnInputs(player);
        }
    }

    private void refreshLater(PotionMenu menu) {
        this.getServer().getScheduler().runTask(this, menu::refresh);
    }
}

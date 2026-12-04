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
    private PotionStacks stacks;

    @Override
    public void onEnable() {
        this.saveDefaultConfig();
        this.cost = Math.max(0, this.getConfig().getInt("cost-levels", 5));
        this.stacks = new PotionStacks(this.getConfig().getInt("stack-size", 64));
        this.getServer().getPluginManager().registerEvents(this, this);
        this.getServer().getPluginManager().registerEvents(new StackListener(this.stacks), this);
        // Страховка для зелий, выданных командами и другими плагинами.
        this.getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player player : this.getServer().getOnlinePlayers()) {
                this.stacks.fix(player.getInventory());
            }
        }, 20L, 20L);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player player) {
            player.openInventory(new PotionMenu(this.cost, this.stacks.size()).getInventory());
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
            // Shift-клик по инвентарю игрока: переносим стак во входные слоты вручную.
            if (event.isShiftClick()) {
                event.setCancelled(true);
                ItemStack item = event.getCurrentItem();
                if (item != null && PotionMixer.accepts(item)) {
                    ItemStack left = menu.moveIn(this.stacks.apply(item));
                    event.setCurrentItem(left.isEmpty() ? null : left);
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
        if (!PotionMenu.isInputSlot(slot) || click == ClickType.NUMBER_KEY || click == ClickType.SWAP_OFFHAND) {
            event.setCancelled(true);
            return;
        }
        if (event.isShiftClick()) {
            // Shift-клик по входному слоту: вернуть весь стак игроку.
            event.setCancelled(true);
            ItemStack item = event.getCurrentItem();
            if (item != null) {
                PotionMenu.give(player, item);
                menu.getInventory().setItem(slot, null);
            }
            this.refreshLater(menu);
            return;
        }
        // Обычные клики (положить, забрать, разделить, ПКМ по одному) отдаём игре.
        ItemStack cursor = event.getCursor();
        if (!cursor.isEmpty() && !PotionMixer.accepts(cursor)) {
            event.setCancelled(true);
            return;
        }
        this.refreshLater(menu);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof PotionMenu menu)) {
            return;
        }
        boolean touchesTop = false;
        for (int raw : event.getRawSlots()) {
            if (raw < PotionMenu.SIZE) {
                touchesTop = true;
                if (!PotionMenu.isInputSlot(raw)) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
        if (touchesTop) {
            ItemStack cursor = event.getOldCursor();
            if (!PotionMixer.accepts(cursor)) {
                event.setCancelled(true);
                return;
            }
            this.refreshLater(menu);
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

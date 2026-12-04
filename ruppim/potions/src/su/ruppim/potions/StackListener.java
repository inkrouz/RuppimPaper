package su.ruppim.potions;

import java.util.List;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BrewingStartEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

/** Ловит зелья во всех местах, где они появляются, и делает их стакающимися. */
final class StackListener implements Listener {
    private final PotionStacks stacks;

    StackListener(PotionStacks stacks) {
        this.stacks = stacks;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        this.stacks.fix(event.getPlayer().getInventory());
    }

    @EventHandler
    public void onOpen(InventoryOpenEvent event) {
        this.stacks.fix(event.getInventory());
        if (event.getPlayer() instanceof Player player) {
            this.stacks.fix(player.getInventory());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(EntityPickupItemEvent event) {
        this.fixItem(event.getItem());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSpawn(ItemSpawnEvent event) {
        this.fixItem(event.getEntity());
    }

    @EventHandler
    public void onBrew(BrewEvent event) {
        List<ItemStack> results = event.getResults();
        for (int i = 0; i < results.size(); i++) {
            results.set(i, this.stacks.apply(results.get(i)));
        }
    }

    @EventHandler
    public void onCreative(InventoryCreativeEvent event) {
        ItemStack cursor = event.getCursor();
        if (this.stacks.needs(cursor)) {
            event.setCursor(this.stacks.apply(cursor));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        ItemStack current = event.getCurrentItem();
        if (current != null && this.stacks.needs(current)) {
            event.setCurrentItem(this.stacks.apply(current));
        }
    }

    private void fixItem(Item entity) {
        ItemStack stack = entity.getItemStack();
        if (this.stacks.needs(stack)) {
            entity.setItemStack(this.stacks.apply(stack));
        }
    }
}

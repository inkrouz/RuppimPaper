package su.ruppim.anvil;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class AnvilListener implements Listener {
    private static final int FIRST = 10, SECOND = 12, RESULT = 15, HELP = 4, PLUS = 11, ARROW = 13;
    /**
     * Три невидимых символа в начале названия: по ним RupGeyser открывает окно через невидимую сущность
     * inventoryui:inventoryui. Эта сущность привязана к игроку и ломает инвентарь, поэтому по умолчанию маркер
     * выключен (geyser-entity-window: false) и окно открывается обычным путём Geyser, без сущности.
     */
    public static final String MARKER = "\u200B\u200C\u200B";
    private static final String TITLE = "Наковальня";
    private final Plugin plugin;
    private final boolean sneakVanilla;
    private final boolean entityWindow;
    private final Set<Menu> menus = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Когда игроку в последний раз открывали меню: частые клики по наковальне не должны открывать окна одно поверх другого. */
    private final Map<UUID, Long> lastOpen = new HashMap<>();
    private static final long OPEN_COOLDOWN_MS = 700;

    public AnvilListener(Plugin plugin, boolean sneakVanilla, boolean entityWindow) {
        this.plugin = plugin;
        this.sneakVanilla = sneakVanilla;
        this.entityWindow = entityWindow;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAnvil(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        Player player = event.getPlayer();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.useInteractedBlock() == Event.Result.DENY || (sneakVanilla && player.isSneaking()) || block == null) return;
        if (block.getType() != Material.ANVIL && block.getType() != Material.CHIPPED_ANVIL && block.getType() != Material.DAMAGED_ANVIL) return;
        event.setCancelled(true);
        open(player, block.getLocation());
    }

    private void open(Player player, Location anvil) {
        // уже открыто наше меню: второе окно поверх него рассинхронизирует Geyser и ломает все остальные окна
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof Menu) return;
        long now = System.currentTimeMillis();
        Long last = lastOpen.put(player.getUniqueId(), now);
        if (last != null && now - last < OPEN_COOLDOWN_MS) return;
        Menu menu = new Menu(player.getUniqueId(), anvil, entityWindow);
        menus.add(menu);
        if (player.openInventory(menu.inventory) == null) menus.remove(menu);
    }

    public boolean command(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Команда доступна игроку в игре.");
            return true;
        }
        if (args.length != 0) return false;
        open(player, null);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        int slot = event.getRawSlot();
        if (!(event.getWhoClicked() instanceof Player player) || !menu.owner.equals(player.getUniqueId()) || menu.closed
                || event.isShiftClick() || event.getClick() == ClickType.DOUBLE_CLICK || event.getAction() == InventoryAction.COLLECT_TO_CURSOR
                || event.getClick() == ClickType.CREATIVE || slot < 0) {
            event.setCancelled(true);
            return;
        }
        if (slot >= menu.inventory.getSize()) return;
        if ((slot == FIRST || slot == SECOND) && (event.getClick() == ClickType.LEFT || event.getClick() == ClickType.RIGHT)) {
            if (Recipes.isPotion(event.getCursor())) {
                // зелья в наковальне не совмещаются, класть их сюда незачем
                event.setCancelled(true);
                player.sendMessage("§cСовмещение зелий в наковальне отключено.");
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!menu.closed) menu.refresh();
            });
            return;
        }
        event.setCancelled(true);
        if (slot == HELP && (event.getClick() == ClickType.LEFT || event.getClick() == ClickType.RIGHT)) {
            openVanilla(player, menu);
            return;
        }
        if (slot != RESULT || (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT)) return;
        var result = menu.recipe();
        if (result == null) return;
        if (!Recipes.canPay(player, result)) {
            player.sendMessage(result.levels() > result.limit() ? "Слишком дорого (больше " + result.limit() + " уровней)." : "Нужно уровней: " + result.levels());
            return;
        }
        // Resolve from current server slots and debit before handing out any output.
        int[] order = menu.order();
        menu.consume(order[0], result.firstUsed());
        menu.consume(order[1], result.secondUsed());
        menu.refresh();
        Recipes.pay(player, result);
        give(player, result.item());
    }

    /** Закрываем своё меню (вещи вернутся игроку) и чуть позже открываем ванильную наковальню: Geyser не успевает сменить окно в тот же тик. */
    private void openVanilla(Player player, Menu menu) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (menu.closed) return;
            player.closeInventory();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && !player.isDead()) player.openAnvil(menu.anvil, true);
            }, 5L);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu menu
                && (menu.closed || event.getRawSlots().stream().anyMatch(slot -> slot < menu.inventory.getSize()))) event.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastOpen.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player player && event.getInventory().getHolder() instanceof Menu menu
                && menu.owner.equals(player.getUniqueId())) close(menu, player);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (!(player.getOpenInventory().getTopInventory().getHolder() instanceof Menu menu) || menu.closed || event.getKeepInventory()) return;
        menu.closed = true;
        menus.remove(menu);
        for (int slot : new int[]{FIRST, SECOND}) {
            ItemStack item = menu.inventory.getItem(slot);
            if (item != null && !item.isEmpty()) event.getDrops().add(item.clone());
        }
        menu.inventory.clear();
    }

    public void shutdown() {
        for (Menu menu : new ArrayList<>(menus)) {
            Player player = Bukkit.getPlayer(menu.owner);
            if (player != null) {
                close(menu, player);
                if (player.getOpenInventory().getTopInventory().getHolder() == menu) player.closeInventory();
            }
        }
        menus.clear();
    }

    private void close(Menu menu, Player player) {
        if (menu.closed) return;
        menu.closed = true;
        menus.remove(menu);
        ItemStack first = menu.inventory.getItem(FIRST);
        ItemStack second = menu.inventory.getItem(SECOND);
        menu.inventory.clear();
        give(player, first);
        give(player, second);
    }

    static void give(Player player, ItemStack item) {
        if (item == null || item.isEmpty()) return;
        player.getInventory().addItem(item.clone()).values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
    }

    private static ItemStack icon(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.setDisplayName(name);
            if (lore.length > 0) meta.setLore(java.util.List.of(lore));
        });
        return item;
    }

    /** Серое стекло-заполнитель, как в наковальне Ruppim: без названия и подсказки. */
    private static ItemStack filler() {
        ItemStack item = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        item.editMeta(meta -> {
            meta.setDisplayName("§r ");
            meta.setHideTooltip(true);
        });
        return item;
    }

    private static final class Menu implements InventoryHolder {
        final UUID owner;
        final Inventory inventory;
        /** Блок наковальни, по которому кликнули; null для /rup-anvil. */
        final Location anvil;
        boolean closed;

        Menu(UUID owner, Location anvil, boolean entityWindow) {
            this.owner = owner;
            this.anvil = anvil;
            inventory = Bukkit.createInventory(this, 27, net.kyori.adventure.text.Component.text((entityWindow ? MARKER : "") + TITLE));
            // как в Ruppim: всё, кроме двух входов и результата, залито серым стеклом
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                if (slot != FIRST && slot != SECOND && slot != RESULT) inventory.setItem(slot, filler());
            }
            inventory.setItem(HELP, icon(Material.ANVIL, "§r§eВанильная наковальня", "§r§7Нажмите, чтобы открыть (переименование)"));
            inventory.setItem(PLUS, icon(Material.ANVIL, "§r§f+  §7книга, материал или предмет"));
            inventory.setItem(ARROW, icon(Material.ARROW, "§r§f=  §7результат справа"));
            refresh();
        }

        @Override
        public Inventory getInventory() { return inventory; }

        /** Предмет и книга/материал в любом порядке: {слот предмета, слот книги}. */
        int[] order() {
            ItemStack a = inventory.getItem(FIRST);
            ItemStack b = inventory.getItem(SECOND);
            boolean aEmpty = a == null || a.isEmpty();
            boolean bEmpty = b == null || b.isEmpty();
            if ((!aEmpty && a.getType() == Material.ENCHANTED_BOOK && !bEmpty && b.getType() != Material.ENCHANTED_BOOK)
                    || (aEmpty && !bEmpty)) {
                return new int[]{SECOND, FIRST};
            }
            return new int[]{FIRST, SECOND};
        }

        /** OP проверяется при каждом расчёте: после /deop обход пропадает сразу. */
        private boolean unlimited() {
            Player player = Bukkit.getPlayer(owner);
            return player != null && player.isOp();
        }

        Recipes.Result recipe() {
            int[] order = order();
            return Recipes.compute(inventory.getItem(order[0]), inventory.getItem(order[1]), unlimited());
        }

        void consume(int slot, int count) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || item.isEmpty()) return;
            inventory.setItem(slot, item.getAmount() <= count ? null : item.asQuantity(item.getAmount() - count));
        }

        void refresh() {
            var result = recipe();
            if (result == null) {
                ItemStack first = inventory.getItem(FIRST);
                ItemStack second = inventory.getItem(SECOND);
                boolean any = first != null && !first.isEmpty() && second != null && !second.isEmpty();
                if (!any) {
                    inventory.setItem(RESULT, icon(Material.BARRIER, "§r§7Результат"));
                } else {
                    int[] order = order();
                    String reason = Recipes.explain(inventory.getItem(order[0]), inventory.getItem(order[1]), unlimited());
                    inventory.setItem(RESULT, reason == null
                            ? icon(Material.BARRIER, "§r§cЭти предметы нельзя совместить")
                            : icon(Material.BARRIER, "§r§cЭти предметы нельзя совместить", "§r§7" + reason));
                }
                return;
            }
            ItemStack preview = result.item().clone();
            preview.editMeta(meta -> {
                var lore = meta.getLore() == null ? new ArrayList<String>() : new ArrayList<>(meta.getLore());
                lore.add("§r§aНажмите, чтобы забрать");
                lore.add("§r§7Стоимость: " + result.levels() + " ур.");
                meta.setLore(lore);
            });
            inventory.setItem(RESULT, preview);
        }
    }
}

package su.ruppim.anvil;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.ShulkerBox;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class CharmEffects implements Listener {
    private static final NamespacedKey TELEPORT = new NamespacedKey("ruppim", "teleport_projectile");
    private static final NamespacedKey TRASH = new NamespacedKey("ruppim", "trash_filter");
    private static final BlockFace[] NEIGHBORS = {BlockFace.UP, BlockFace.DOWN, BlockFace.EAST, BlockFace.WEST, BlockFace.NORTH, BlockFace.SOUTH};
    private static final Map<Material, Material> SMELT = Map.of(
            Material.RAW_IRON, Material.IRON_INGOT, Material.RAW_GOLD, Material.GOLD_INGOT,
            Material.RAW_COPPER, Material.COPPER_INGOT, Material.ANCIENT_DEBRIS, Material.NETHERITE_SCRAP);
    private static final Set<Material> CROPS = Set.of(Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS, Material.NETHER_WART);
    private static final Set<String> VALUABLES = Set.of("elytra", "diamond", "emerald", "coal", "redstone", "lapis_lazuli", "quartz",
            "totem_of_undying", "nether_star", "ancient_debris", "amethyst_shard", "ender_pearl", "experience_bottle",
            "golden_apple", "enchanted_golden_apple", "netherite_scrap");

    private final JavaPlugin plugin;
    private final Set<UUID> extraBreaks = new HashSet<>();
    private final Map<UUID, MineFace> faces = new HashMap<>();
    private final Map<UUID, Long> poisonTimes = new HashMap<>();
    private final Map<UUID, Long> chopTimes = new HashMap<>();

    public CharmEffects(JavaPlugin plugin) { this.plugin = plugin; }

    private record MineFace(Block block, BlockFace face) {}

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void face(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getClickedBlock() == null
                || event.getAction() != org.bukkit.event.block.Action.LEFT_CLICK_BLOCK) return;
        if (Recipes.level(event.getItem(), "drill") > 0)
            faces.put(event.getPlayer().getUniqueId(), new MineFace(event.getClickedBlock(), event.getBlockFace()));
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        faces.remove(id);
        poisonTimes.remove(id);
        chopTimes.remove(id);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protect(BlockBreakEvent event) {
        if (CROPS.contains(event.getBlock().getType()) && event.getBlock().getBlockData() instanceof Ageable age
                && age.getAge() < age.getMaximumAge() && held(event.getPlayer(), "protector")) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("Культура ещё не выросла");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void mine(BlockBreakEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (player.getGameMode() != GameMode.SURVIVAL || extraBreaks.contains(id)) return;
        Block root = event.getBlock();
        int drill = Recipes.level(player.getInventory().getItemInMainHand(), "drill");
        MineFace face = faces.remove(id);
        if (drill > 0 && face != null && face.block.equals(root)) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (root.isEmpty() && available(player, root, "drill")) drill(player, root, face.face, Math.min(2, drill));
            });
        } else if (Tag.LOGS.isTagged(root.getType()) && !player.isSneaking() && held(player, "lumberjack")
                && cooldown(chopTimes, id, 2000)) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (root.isEmpty() && available(player, root, "lumberjack")) chop(player, root);
            });
        }
    }

    private void drill(Player player, Block root, BlockFace face, int radius) {
        if (!List.of(NEIGHBORS).contains(face)) return;
        for (int depth = 0; depth < 2; depth++) {
            Block center = root.getRelative(face.getOppositeFace(), depth);
            for (int a = -radius; a <= radius; a++) for (int b = -radius; b <= radius; b++) {
                int x = face.getModX() == 0 ? a : 0;
                int y = face.getModY() == 0 ? (face.getModX() == 0 ? b : a) : 0;
                int z = face.getModZ() == 0 ? b : 0;
                Block block = center.getRelative(x, y, z);
                if (!available(player, block, "drill")) return;
                Material tool = player.getInventory().getItemInMainHand().getType();
                boolean mineable = tool.name().endsWith("_PICKAXE") ? Tag.MINEABLE_PICKAXE.isTagged(block.getType())
                        : tool.name().endsWith("_SHOVEL") && Tag.MINEABLE_SHOVEL.isTagged(block.getType());
                if (mineable && block.getType().getHardness() >= 0) breakAsPlayer(player, block);
            }
        }
    }

    private void chop(Player player, Block root) {
        var todo = new ArrayDeque<Block>();
        var seen = new HashSet<Block>();
        var logs = new ArrayList<Block>();
        boolean leaves = false;
        todo.add(root);
        seen.add(root);
        while (!todo.isEmpty() && logs.size() < 256) {
            Block current = todo.remove();
            for (BlockFace face : NEIGHBORS) {
                Block next = current.getRelative(face);
                if (!seen.add(next) || Math.abs(next.getX() - root.getX()) > 12 || Math.abs(next.getZ() - root.getZ()) > 12
                        || Math.abs(next.getY() - root.getY()) > 32 || !loaded(next)) continue;
                if (Tag.LEAVES.isTagged(next.getType()) && next.getBlockData() instanceof org.bukkit.block.data.type.Leaves data && !data.isPersistent()) leaves = true;
                if (Tag.LOGS.isTagged(next.getType())) { logs.add(next); todo.add(next); }
            }
        }
        if (!leaves) return;
        for (Block log : logs) {
            if (!available(player, log, "lumberjack") || !breakAsPlayer(player, log)) break;
        }
    }

    private boolean breakAsPlayer(Player player, Block block) {
        // Route every extra break through Bukkit so protection plugins can cancel it.
        extraBreaks.add(player.getUniqueId());
        try { return player.breakBlock(block); }
        finally { extraBreaks.remove(player.getUniqueId()); }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drops(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        boolean farmer = Recipes.level(tool, "farmer") > 0;
        if (farmer && CROPS.contains(event.getBlockState().getType()) && event.getBlockState().getBlockData() instanceof Ageable age
                && age.getAge() == age.getMaximumAge() && event.getBlock().isEmpty()) {
            Material seed = switch (event.getBlockState().getType()) {
                case WHEAT -> Material.WHEAT_SEEDS;
                case BEETROOTS -> Material.BEETROOT_SEEDS;
                case CARROTS -> Material.CARROT;
                case POTATOES -> Material.POTATO;
                default -> Material.NETHER_WART;
            };
            var iterator = event.getItems().iterator();
            while (iterator.hasNext()) {
                var entity = iterator.next();
                ItemStack drop = entity.getItemStack();
                if (drop.getType() != seed) continue;
                age.setAge(0);
                if (form(player, event.getBlock(), age)) {
                    if (drop.getAmount() == 1) iterator.remove();
                    else entity.setItemStack(drop.asQuantity(drop.getAmount() - 1));
                }
                break;
            }
        }
        boolean smelt = Recipes.level(tool, "auto_smelt") > 0 && !tool.containsEnchantment(Enchantment.SILK_TOUCH);
        boolean magnet = Recipes.level(tool, "magnet") > 0;
        Set<String> trash = filter(tool);
        var iterator = event.getItems().iterator();
        while (iterator.hasNext()) {
            var entity = iterator.next();
            ItemStack stack = entity.getItemStack();
            if (smelt && SMELT.containsKey(stack.getType())) stack = new ItemStack(SMELT.get(stack.getType()), stack.getAmount());
            if (trash.contains(stack.getType().getKey().getKey())) { iterator.remove(); continue; }
            // Move already-spawned, transformed drops one tick later, after all listeners can veto the event.
            entity.setItemStack(stack);
            if (!magnet) continue;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!entity.isValid() || !player.isOnline() || player.getWorld() != entity.getWorld()) return;
                var left = player.getInventory().addItem(entity.getItemStack().clone());
                if (left.isEmpty()) entity.remove();
                else entity.setItemStack(left.get(0));
            });
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void lava(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        int level = Recipes.level(player.getInventory().getBoots(), "lavawalker");
        if (level <= 0 || player.isSneaking() || !event.hasChangedBlock() || !player.isOnGround()) return;
        Block center = event.getTo().getBlock();
        int radius = Math.min(2, level);
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            Block below = center.getRelative(x, -1, z);
            if (loaded(below) && below.getType() == Material.LAVA) form(player, below, Material.OBSIDIAN.createBlockData());
        }
    }

    private static boolean form(Player player, Block block, org.bukkit.block.data.BlockData data) {
        var state = block.getState();
        state.setType(data.getMaterial());
        state.setBlockData(data);
        return new EntityBlockFormEvent(player, block, state).callEvent() && state.update(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void saveTool(PlayerItemDamageEvent event) {
        ItemStack item = event.getItem();
        if (Recipes.level(item, "chance") == 0 || !(item.getItemMeta() instanceof Damageable meta)) return;
        int limit = meta.hasMaxDamage() ? meta.getMaxDamage() : item.getType().getMaxDurability();
        if (meta.getDamage() + event.getDamage() < limit) return;
        event.setCancelled(true);
        meta.setDamage(0);
        meta.getPersistentDataContainer().remove(new NamespacedKey("ruppim", "charm_chance"));
        if (meta.getLore() != null) {
            List<String> lore = new ArrayList<>(meta.getLore());
            lore.remove("Шанс 1");
            meta.setLore(lore.isEmpty() ? null : lore);
        }
        if (Recipes.CHARMS.stream().noneMatch(charm -> meta.getPersistentDataContainer().has(charm.key(), PersistentDataType.INTEGER)))
            meta.setEnchantmentGlintOverride(null);
        item.setItemMeta(meta);
        event.getPlayer().sendMessage("Шанс спас предмет и исчез.");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void shoot(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player && Recipes.level(event.getBow(), "teleport") > 0)
            event.getProjectile().getPersistentDataContainer().set(TELEPORT, PersistentDataType.BYTE, (byte) 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void launch(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof Trident trident && trident.getShooter() instanceof Player
                && Recipes.level(trident.getItemStack(), "teleport") > 0)
            trident.getPersistentDataContainer().set(TELEPORT, PersistentDataType.BYTE, (byte) 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void combat(EntityDamageByEntityEvent event) {
        if (event.getFinalDamage() <= 0 || !(event.getEntity() instanceof LivingEntity target)) return;
        if (event.getDamager() instanceof Player player && held(player, "poison") && ThreadLocalRandom.current().nextInt(100) < 10
                && cooldown(poisonTimes, player.getUniqueId(), 7000)) {
            target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 80, 4));
        }
        if (!(event.getDamager() instanceof org.bukkit.entity.Projectile arrow) || !(arrow.getShooter() instanceof Player shooter)
                || shooter == target || !arrow.getPersistentDataContainer().has(TELEPORT, PersistentDataType.BYTE)
                || !ThreadLocalRandom.current().nextBoolean()) return;
        if (target instanceof Player victim && (victim.getGameMode() == GameMode.CREATIVE || victim.getGameMode() == GameMode.SPECTATOR)) return;
        arrow.getPersistentDataContainer().remove(TELEPORT);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!shooter.isOnline() || shooter.isDead() || target.isDead() || shooter.getWorld() != target.getWorld()) return;
            Location from = shooter.getLocation(), to = target.getLocation();
            if (!safe(from) || !safe(to)) return;
            if (shooter.teleport(to) && !target.teleport(from)) shooter.teleport(from);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void vacuum(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.isSneaking()) return;
        ItemStack drop = event.getItem().getItemStack();
        String key = drop.getType().getKey().getKey();
        if (Tag.SHULKER_BOXES.isTagged(drop.getType()) || !(drop.getType().getMaxDurability() > 0
                || drop.getType() == Material.ENCHANTED_BOOK || VALUABLES.contains(key)
                || key.matches("(raw_)?(diamond|emerald|netherite|gold|iron|copper)(_(ingot|block))?"))) return;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getStorageContents().length; slot++) {
            ItemStack box = inventory.getItem(slot);
            if (Recipes.level(box, "vacuum") == 0 || !(box.getItemMeta() instanceof BlockStateMeta meta)
                    || !(meta.getBlockState() instanceof ShulkerBox shulker) || box.getAmount() != 1) continue;
            var left = shulker.getInventory().addItem(drop.clone());
            ItemStack remainder = left.get(0);
            if (remainder != null && remainder.getAmount() == drop.getAmount()) continue;
            meta.setBlockState(shulker);
            box.setItemMeta(meta);
            inventory.setItem(slot, box);
            event.setCancelled(true);
            if (remainder == null) event.getItem().remove();
            else event.getItem().setItemStack(remainder);
            return;
        }
    }

    public boolean trash(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player) || !held(player, "trash")) {
            sender.sendMessage("Возьмите в руку инструмент с чаром «Очистка».");
            return true;
        }
        ItemStack tool = player.getInventory().getItemInMainHand();
        Set<String> filter = new java.util.TreeSet<>(filter(tool));
        if (args.length == 0) { sender.sendMessage("Фильтр: " + String.join(", ", filter)); return true; }
        if (args.length != 1) return false;
        Material material = Material.matchMaterial(args[0]);
        if (material == null || material.isAir() || !material.isItem()) return false;
        String key = material.getKey().getKey();
        if (!filter.remove(key)) {
            if (filter.size() >= 64) { sender.sendMessage("В фильтре уже 64 предмета."); return true; }
            filter.add(key);
        }
        tool.editMeta(meta -> meta.getPersistentDataContainer().set(TRASH, PersistentDataType.STRING, String.join(",", filter)));
        player.getInventory().setItemInMainHand(tool);
        sender.sendMessage((filter.contains(key) ? "Добавлено: " : "Удалено: ") + key);
        return true;
    }

    private static Set<String> filter(ItemStack tool) {
        if (Recipes.level(tool, "trash") == 0) return Set.of();
        String raw = tool.getItemMeta().getPersistentDataContainer().get(TRASH, PersistentDataType.STRING);
        return raw == null || raw.isEmpty() ? Set.of() : new HashSet<>(Arrays.asList(raw.split(",")));
    }

    private static boolean available(Player player, Block block, String charm) {
        return player.isOnline() && !player.isDead() && player.getWorld() == block.getWorld() && loaded(block) && held(player, charm);
    }

    private static boolean loaded(Block block) {
        return block.getY() >= block.getWorld().getMinHeight() && block.getY() < block.getWorld().getMaxHeight()
                && block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
    }

    private static boolean safe(Location location) {
        return location.getWorld().getWorldBorder().isInside(location) && location.getBlock().isPassable()
                && !location.getBlock().isLiquid() && location.clone().add(0, 1, 0).getBlock().isPassable();
    }

    private static boolean held(Player player, String id) {
        return Recipes.level(player.getInventory().getItemInMainHand(), id) > 0;
    }

    private static boolean cooldown(Map<UUID, Long> map, UUID id, long millis) {
        long now = System.currentTimeMillis();
        if (now - map.getOrDefault(id, 0L) < millis) return false;
        map.put(id, now);
        return true;
    }
}

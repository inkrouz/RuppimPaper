package dev.lumispawn;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class ProtectionListener implements Listener {
    private final LumiSpawn plugin;
    private final Map<UUID, Long> lastMessage = new HashMap<>();

    ProtectionListener(LumiSpawn plugin) { this.plugin = plugin; }

    // Bedrock-клиенты шлют действия часто, поэтому не чаще раза в секунду
    private void warn(Player player, String path) {
        long now = System.currentTimeMillis();
        if (now - lastMessage.getOrDefault(player.getUniqueId(), 0L) < 1000) return;
        lastMessage.put(player.getUniqueId(), now);
        plugin.send(player, path);
    }

    private void guard(Cancellable event, Player player, Block block, String rule, boolean mineAllowed) {
        if (player == null || !plugin.protection(rule) || !plugin.isProtected(block.getWorld())
                || player.hasPermission("lumispawn.protect.bypass")
                || (mineAllowed && plugin.inMine(block.getLocation()))) return;
        event.setCancelled(true);
        warn(player, "protection.messages.protected");
    }

    private boolean minesAllowPlace() {
        return plugin.getConfig().getBoolean("protection.mines-allow-place", false);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        guard(e, e.getPlayer(), e.getBlock(), "block-break", true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        guard(e, e.getPlayer(), e.getBlock(), "block-place", minesAllowPlace());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        guard(e, e.getPlayer(), e.getBlock(), "buckets", true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        guard(e, e.getPlayer(), e.getBlock(), "buckets", true);
    }

    // Рамки, картины, стойки для брони: в Java это сущности, а не блоки
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        Entity remover = e.getRemover();
        if (remover instanceof Projectile p && p.getShooter() instanceof Player shooter) remover = shooter;
        if (remover instanceof Player player) {
            guard(e, player, e.getEntity().getLocation().getBlock(), "block-break", true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent e) {
        guard(e, e.getPlayer(), e.getBlock(), "block-place", minesAllowPlace());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent e) {
        guard(e, e.getPlayer(), e.getBlock(), "block-place", minesAllowPlace());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFrame(PlayerInteractEntityEvent e) {
        if (e.getRightClicked() instanceof ItemFrame frame) {
            guard(e, e.getPlayer(), frame.getLocation().getBlock(), "block-break", true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (plugin.protection("explosions") && plugin.isProtected(e.getEntity().getWorld())) e.blockList().clear();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (plugin.protection("explosions") && plugin.isProtected(e.getBlock().getWorld())) e.blockList().clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        Entity victim = e.getEntity();
        if (!plugin.flag("protection.enabled") || !plugin.isProtected(victim.getWorld())) return;

        // Броня и рамки на спавне тоже не ломаются
        Player attacker = null;
        if (e instanceof EntityDamageByEntityEvent by) {
            Entity damager = by.getDamager();
            if (damager instanceof Player p) attacker = p;
            else if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) attacker = p;
        }
        if (attacker != null && (victim instanceof ItemFrame || victim instanceof org.bukkit.entity.ArmorStand)) {
            guard(e, attacker, victim.getLocation().getBlock(), "block-break", true);
            return;
        }

        if (e.getCause() == EntityDamageEvent.DamageCause.VOID) {
            if (victim instanceof Player player && plugin.flag("protection.no-void-damage")) {
                e.setCancelled(true);
                if (plugin.flag("protection.return.enabled")) {
                    plugin.getServer().getScheduler().runTask(plugin,
                            () -> plugin.toSpawn(player, "protection.messages.returned"));
                }
            }
            return;
        }

        if (!plugin.flag("protection.no-damage.enabled")) return;
        boolean victimInZone = plugin.inNoDamageZone(victim.getLocation());
        if (victim instanceof Player && victimInZone
                && plugin.getConfig().getBoolean("protection.no-damage.all-damage", false)) {
            e.setCancelled(true);
            return;
        }
        if (attacker == null || (!victimInZone && !plugin.inNoDamageZone(attacker.getLocation()))) return;
        if (plugin.getConfig().getBoolean("protection.no-damage.allow-bypass", false)
                && attacker.hasPermission("lumispawn.protect.bypass")) return;
        e.setCancelled(true);
        warn(attacker, "protection.messages.no-damage");
    }
}

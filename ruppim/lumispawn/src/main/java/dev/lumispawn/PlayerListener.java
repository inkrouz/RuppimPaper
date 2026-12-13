package dev.lumispawn;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

final class PlayerListener implements Listener {
    private final LumiSpawn plugin;

    PlayerListener(LumiSpawn plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        // Возврат из Энда через портал - не смерть
        if (event.getRespawnReason() != PlayerRespawnEvent.RespawnReason.DEATH || !plugin.flag("respawn.enabled")) return;
        Location target = plugin.point("respawn").resolve();
        if (target != null) event.setRespawnLocation(target);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (player.hasPlayedBefore() || !plugin.flag("first-join.enabled")) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            Location target = plugin.point("first-join").resolve();
            if (target != null && player.isOnline()) player.teleport(target);
        });
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        plugin.teleports().remove(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.teleports().remove(event.getPlayer());
    }
}

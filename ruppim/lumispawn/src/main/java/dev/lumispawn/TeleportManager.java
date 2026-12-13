package dev.lumispawn;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class TeleportManager implements Runnable {
    private record Pending(Location start, long deadline) {}

    private final LumiSpawn plugin;
    private final Map<UUID, Pending> pending = new HashMap<>();

    TeleportManager(LumiSpawn plugin) { this.plugin = plugin; }

    boolean isPending(Player player) { return pending.containsKey(player.getUniqueId()); }

    void remove(Player player) { pending.remove(player.getUniqueId()); }

    void start(Player player, int seconds) {
        pending.put(player.getUniqueId(), new Pending(player.getLocation(), System.currentTimeMillis() + seconds * 1000L));
    }

    @Override
    public void run() {
        for (var entry : Map.copyOf(pending).entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            Pending p = entry.getValue();
            if (player == null) {
                pending.remove(entry.getKey());
                continue;
            }
            Location now = player.getLocation();
            if (plugin.flag("delay.cancel-on-move")
                    && (now.getWorld() != p.start().getWorld() || now.distanceSquared(p.start()) > 0.09)) {
                pending.remove(entry.getKey());
                plugin.send(player, "messages.delay-cancelled");
                continue;
            }
            long left = p.deadline() - System.currentTimeMillis();
            if (left <= 0) {
                pending.remove(entry.getKey());
                plugin.toSpawn(player, "messages.teleported");
            } else {
                player.sendActionBar(plugin.text("messages.delay-tip", "{seconds}", String.valueOf((left + 999) / 1000)));
            }
        }
    }
}

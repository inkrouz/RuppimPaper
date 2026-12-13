package dev.lumispawn;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

public final class LumiSpawn extends JavaPlugin {
    private final List<Box> mines = new ArrayList<>();
    private final List<Box> noDamageZones = new ArrayList<>();
    private TeleportManager teleports;
    private int boundsTicks;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        load();
        teleports = new TeleportManager(this);
        SpawnCommand command = new SpawnCommand(this);
        getCommand("spawn").setExecutor(command);
        getCommand("spawn").setTabCompleter(command);
        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
        getServer().getPluginManager().registerEvents(new ProtectionListener(this), this);
        getServer().getScheduler().runTaskTimer(this, teleports, 5, 5);
        getServer().getScheduler().runTaskTimer(this, this::checkBounds, 2, 2);
    }

    void reload() {
        reloadConfig();
        load();
    }

    private void load() {
        readBoxes("protection.mines", mines);
        readBoxes("protection.no-damage.zones", noDamageZones);
        for (String section : List.of("spawn", "respawn", "first-join")) {
            Point p = point(section);
            if (p.resolve() == null) getLogger().warning("Мир секции " + section + " не найден: " + p.world());
        }
        if (Bukkit.getWorld(protectedWorld()) == null) {
            getLogger().warning("Мир защиты не найден: " + protectedWorld());
        }
    }

    private void readBoxes(String path, List<Box> out) {
        out.clear();
        for (String line : getConfig().getStringList(path)) {
            Box box = Box.parse(line);
            if (box == null) getLogger().warning("Неверная область в " + path + ": " + line);
            else out.add(box);
        }
    }

    TeleportManager teleports() { return teleports; }

    Point point(String section) { return Point.read(getConfig(), section); }

    boolean flag(String path) { return getConfig().getBoolean(path, true); }

    boolean protection(String key) { return flag("protection.enabled") && flag("protection." + key); }

    private String protectedWorld() {
        String world = getConfig().getString("protection.world", "");
        return world.isBlank() ? point("spawn").world() : world.trim();
    }

    boolean isProtected(World world) { return world.getName().equalsIgnoreCase(protectedWorld()); }

    boolean inMine(Location l) { return mines.stream().anyMatch(b -> b.contains(l)); }

    boolean inNoDamageZone(Location l) {
        return noDamageZones.isEmpty() || noDamageZones.stream().anyMatch(b -> b.contains(l));
    }

    Component text(String path, String... replace) {
        String s = getConfig().getString(path, "");
        for (int i = 0; i + 1 < replace.length; i += 2) s = s.replace(replace[i], replace[i + 1]);
        return LegacyComponentSerializer.legacyAmpersand().deserialize(s);
    }

    void send(CommandSender to, String path, String... replace) {
        if (!getConfig().getString(path, "").isEmpty()) to.sendMessage(text(path, replace));
    }

    int delayFor(Player player) {
        if (!flag("delay.enabled") || player.hasPermission("lumispawn.delay.bypass")) return 0;
        return getConfig().getIntegerList("delay.tiers").stream()
                .filter(n -> n >= 0 && player.hasPermission("lumispawn.delay." + n))
                .mapToInt(Integer::intValue).min()
                .orElse(Math.max(0, getConfig().getInt("delay.default", 5)));
    }

    /** Телепорт на точку spawn, затем сообщение из конфига. */
    void toSpawn(Player player, String successMessage) {
        Point point = point("spawn");
        Location target = point.resolve();
        if (target == null) {
            send(player, "messages.world-not-found", "{world}", point.world());
            return;
        }
        player.leaveVehicle();
        if (player.isGliding()) player.setGliding(false);
        if (player.teleport(target)) {
            player.setFallDistance(0);
            send(player, successMessage);
        } else {
            send(player, "messages.error");
        }
    }

    private void checkBounds() {
        if (!protection("return.enabled")) return;
        boundsTicks += 2;
        if (boundsTicks < Math.max(1, getConfig().getInt("protection.return.check-ticks", 4))) return;
        boundsTicks = 0;
        Location spawn = point("spawn").resolve();
        if (spawn == null) return;
        double radius = getConfig().getDouble("protection.return.radius", 150);
        double minY = getConfig().getDouble("protection.return.min-y", -10);
        double maxY = getConfig().getDouble("protection.return.max-y", 0);
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.isDead() || !isProtected(player.getWorld())) continue;
            Location l = player.getLocation();
            double dx = l.getX() - spawn.getX(), dz = l.getZ() - spawn.getZ();
            if (l.getY() < minY || (maxY > 0 && l.getY() > maxY) || (radius > 0 && dx * dx + dz * dz > radius * radius)) {
                toSpawn(player, "protection.messages.returned");
            }
        }
    }
}

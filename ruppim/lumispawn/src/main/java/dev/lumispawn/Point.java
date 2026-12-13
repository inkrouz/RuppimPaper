package dev.lumispawn;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

record Point(String world, double x, double y, double z, float yaw, float pitch) {
    static Point read(ConfigurationSection c, String path) {
        return new Point(c.getString(path + ".world", "world"),
                c.getDouble(path + ".x", 0.5), c.getDouble(path + ".y", 64), c.getDouble(path + ".z", 0.5),
                (float) c.getDouble(path + ".yaw"), (float) c.getDouble(path + ".pitch"));
    }

    Location resolve() {
        World w = Bukkit.getWorld(world);
        return w == null ? null : new Location(w, x, y, z, yaw, pitch);
    }
}

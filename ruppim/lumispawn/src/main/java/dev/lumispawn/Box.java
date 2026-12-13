package dev.lumispawn;

import org.bukkit.Location;

record Box(int x1, int y1, int z1, int x2, int y2, int z2) {
    static Box parse(String s) {
        String[] p = s.trim().split("[\\s,;]+");
        if (p.length != 6) return null;
        try {
            int[] n = new int[6];
            for (int i = 0; i < 6; i++) n[i] = (int) Math.floor(Double.parseDouble(p[i]));
            return new Box(Math.min(n[0], n[3]), Math.min(n[1], n[4]), Math.min(n[2], n[5]),
                    Math.max(n[0], n[3]), Math.max(n[1], n[4]), Math.max(n[2], n[5]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    boolean contains(Location l) {
        int x = l.getBlockX(), y = l.getBlockY(), z = l.getBlockZ();
        return x >= x1 && x <= x2 && y >= y1 && y <= y2 && z >= z1 && z <= z2;
    }
}

package su.ruppim.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.stream.Stream;

/**
 * Точка входа Ruppim Paper: ставит встроенный плагин зелий и файлы для Geyser, затем запускает Paperclip.
 */
public final class RuppimLauncher {
    private RuppimLauncher() {
    }

    public static void main(String[] args) throws Exception {
        try {
            install("/ruppim/RuppimPotions.jar", Path.of("plugins", "RuppimPotions.jar"));
            Files.deleteIfExists(Path.of("plugins", "RuppimAnvil.jar")); // anvil is built into the core now
            // Копия для отдельного Geyser (standalone или на прокси).
            install("/ruppim/geyser/ruppim_potions.json", Path.of("plugins", "RuppimPotions", "geyser", "ruppim_potions.json"));
            install("/ruppim/geyser/ruppim_icons.mcpack", Path.of("plugins", "RuppimPotions", "geyser", "ruppim_icons.mcpack"));
            if (hasGeyserPlugin()) {
                Path geyser = Path.of("plugins", "Geyser-Spigot");
                install("/ruppim/geyser/ruppim_potions.json", geyser.resolve("custom_mappings").resolve("ruppim_potions.json"));
                install("/ruppim/geyser/ruppim_icons.mcpack", geyser.resolve("packs").resolve("ruppim_icons.mcpack"));
            }
        } catch (IOException e) {
            System.err.println("[Ruppim] Install failed: " + e);
        }
        io.papermc.paperclip.Main.main(args);
    }

    private static boolean hasGeyserPlugin() throws IOException {
        Path plugins = Path.of("plugins");
        if (Files.isDirectory(plugins.resolve("Geyser-Spigot"))) {
            return true;
        }
        try (Stream<Path> files = Files.list(plugins)) {
            return files.anyMatch(f -> f.getFileName().toString().toLowerCase().contains("geyser")
                && f.getFileName().toString().toLowerCase().endsWith(".jar"));
        }
    }

    private static void install(String resource, Path target) throws IOException {
        try (InputStream in = RuppimLauncher.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("bundled file not found: " + resource);
            }
            byte[] bundled = in.readAllBytes();
            if (Files.exists(target) && Arrays.equals(Files.readAllBytes(target), bundled)) {
                return;
            }
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.write(tmp, bundled);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            System.out.println("[Ruppim] Installed " + target);
        }
    }
}

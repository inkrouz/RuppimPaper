package su.ruppim.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

/** Точка входа Ruppim Paper: ставит встроенный плагин зелий в plugins/ и запускает Paperclip. */
public final class RuppimLauncher {

    private RuppimLauncher() {
    }

    public static void main(String[] args) throws Exception {
        try {
            installPlugin("RuppimPotions");
        } catch (IOException e) {
            System.err.println("[Ruppim] Failed to install RuppimPotions: " + e);
        }
        // The anvil is built into the server core now; remove the old standalone plugin so it is not loaded twice.
        try {
            if (Files.deleteIfExists(Path.of("plugins", "RuppimAnvil.jar"))) {
                System.out.println("[Ruppim] Removed old plugins/RuppimAnvil.jar (anvil is built into the core)");
            }
        } catch (IOException e) {
            System.err.println("[Ruppim] Could not remove old plugins/RuppimAnvil.jar, delete it manually: " + e);
        }
        io.papermc.paperclip.Main.main(args);
    }

    private static void installPlugin(String name) throws IOException {
        Path dir = Path.of("plugins");
        Files.createDirectories(dir);
        Path target = dir.resolve(name + ".jar");
        try (InputStream in = RuppimLauncher.class.getResourceAsStream("/ruppim/" + name + ".jar")) {
            if (in == null) {
                throw new IOException("bundled plugin not found in jar");
            }
            byte[] bundled = in.readAllBytes();
            if (Files.exists(target) && Arrays.equals(Files.readAllBytes(target), bundled)) {
                return;
            }
            Path tmp = dir.resolve(name + ".jar.tmp");
            Files.write(tmp, bundled);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            System.out.println("[Ruppim] " + name + " installed to plugins/");
        }
    }
}

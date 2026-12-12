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
        try {
            installPlugin("RuppimAnvil");
        } catch (IOException e) {
            System.err.println("[Ruppim] Failed to install RuppimAnvil: " + e);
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

package su.ruppim.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

/** Точка входа Ruppim Paper: ставит встроенный плагин зелий в plugins/ и запускает Paperclip. */
public final class RuppimLauncher {
    private static final String RESOURCE = "/ruppim/RuppimPotions.jar";

    private RuppimLauncher() {
    }

    public static void main(String[] args) throws Exception {
        try {
            installPlugin();
        } catch (IOException e) {
            System.err.println("[Ruppim] Failed to install RuppimPotions: " + e);
        }
        io.papermc.paperclip.Main.main(args);
    }

    private static void installPlugin() throws IOException {
        Path dir = Path.of("plugins");
        Files.createDirectories(dir);
        Path target = dir.resolve("RuppimPotions.jar");
        try (InputStream in = RuppimLauncher.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IOException("bundled plugin not found in jar");
            }
            byte[] bundled = in.readAllBytes();
            if (Files.exists(target) && Arrays.equals(Files.readAllBytes(target), bundled)) {
                return;
            }
            Path tmp = dir.resolve("RuppimPotions.jar.tmp");
            Files.write(tmp, bundled);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            System.out.println("[Ruppim] RuppimPotions installed to plugins/");
        }
    }
}

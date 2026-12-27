package cz.hxteascral.slimextra.addons.tinkertools.utils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Moves a legacy installation only when there is no populated replacement folder. */
public final class DataFolderMigration {
    private DataFolderMigration() {}

    public static void migrate(Path target) throws IOException {
        Path legacy = null;
        for (String name : java.util.List.of("TrenSlimefun-Tinker", "MineTinker")) {
            Path candidate = target.resolveSibling(name);
            if (candidate.equals(target) || !Files.isDirectory(candidate)) continue;
            if (legacy == null) legacy = candidate;
            try (var entries = Files.list(candidate)) {
                if (entries.findAny().isPresent()) { legacy = candidate; break; }
            }
        }
        if (legacy == null) return;
        if (Files.exists(target)) {
            if (!Files.isDirectory(target)) throw new IOException("Data folder path is not a directory: " + target);
            try (var entries = Files.list(target)) {
                if (entries.findAny().isPresent()) return;
            }
            Files.delete(target); // Only an empty directory can be deleted here.
        }
        Files.move(legacy, target);
    }
}

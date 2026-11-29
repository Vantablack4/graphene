package tytoo.grapheneui.internal.bundle;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tytoo.grapheneui.server.bundle.GrapheneBundleArchive;
import tytoo.grapheneui.server.bundle.GrapheneBundleSignature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Bundles already downloaded, by sha256, under {@code <game dir>/graphene/bundles/<sha256>.zip}. Every read checks
 * the hash again; a file that no longer matches is deleted.
 */
final class GrapheneBundleCache {
    private static final Logger LOGGER = LoggerFactory.getLogger(GrapheneBundleCache.class);
    private static final int MAX_FILES = 32;

    private GrapheneBundleCache() {
    }

    static byte[] read(String sha256) {
        if (!GrapheneBundleSignature.isSha256Hex(sha256)) {
            return null;
        }
        Path path = directory().resolve(sha256 + ".zip");
        try {
            if (!Files.isRegularFile(path) || Files.size(path) > GrapheneBundleArchive.MAX_ZIP_BYTES) {
                return null;
            }
            byte[] bytes = Files.readAllBytes(path);
            if (!sha256.equals(GrapheneBundleSignature.sha256Hex(bytes))) {
                LOGGER.warn("Cached Graphene bundle {} does not match its hash; deleting it", sha256);
                Files.deleteIfExists(path);
                return null;
            }
            Files.setLastModifiedTime(path, FileTime.fromMillis(System.currentTimeMillis()));
            return bytes;
        } catch (IOException exception) {
            LOGGER.debug("Could not read cached Graphene bundle {}", sha256, exception);
            return null;
        }
    }

    static void write(String sha256, byte[] bytes) {
        if (!GrapheneBundleSignature.isSha256Hex(sha256)) {
            return;
        }
        Path directory = directory();
        try {
            Files.createDirectories(directory);
            Path temporary = Files.createTempFile(directory, sha256, ".part");
            Files.write(temporary, bytes);
            Files.move(temporary, directory.resolve(sha256 + ".zip"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            prune(directory);
        } catch (IOException exception) {
            LOGGER.warn("Could not cache Graphene bundle {}", sha256, exception);
        }
    }

    private static void prune(Path directory) throws IOException {
        List<Path> files;
        try (Stream<Path> stream = Files.list(directory)) {
            files = stream.filter(path -> path.getFileName().toString().endsWith(".zip"))
                    .sorted(Comparator.comparing(GrapheneBundleCache::modified).reversed())
                    .toList();
        }
        for (int index = MAX_FILES; index < files.size(); index++) {
            Files.deleteIfExists(files.get(index));
        }
    }

    private static FileTime modified(Path path) {
        try {
            return Files.getLastModifiedTime(path);
        } catch (IOException exception) {
            return FileTime.fromMillis(0);
        }
    }

    private static Path directory() {
        return FabricLoader.getInstance().getGameDir().resolve("graphene").resolve("bundles");
    }
}

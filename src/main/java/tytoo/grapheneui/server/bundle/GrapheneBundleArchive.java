package tytoo.grapheneui.server.bundle;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * The static files of one server bundle, read from its zip. Only plain relative paths are accepted; anything else
 * refuses the whole bundle. The entry page is {@value #ENTRY_PATH} at the root.
 * <p>
 * JDK only: used by the signing tool, the server (to check a bundle when it is registered) and the client (to mount
 * it after verification).
 */
public final class GrapheneBundleArchive {
    public static final String ENTRY_PATH = "index.html";
    /** Largest bundle zip sent over the game connection. */
    public static final int MAX_ZIP_BYTES = 4 * 1024 * 1024;
    public static final int MAX_UNPACKED_BYTES = 16 * 1024 * 1024;
    public static final int MAX_ENTRIES = 512;
    private static final Pattern PATH_SEGMENT = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9_.@+-]{0,127}");
    private static final int MAX_PATH_LENGTH = 256;

    private final Map<String, byte[]> files;

    private GrapheneBundleArchive(Map<String, byte[]> files) {
        this.files = Collections.unmodifiableMap(files);
    }

    public static GrapheneBundleArchive read(byte[] zipBytes) throws IOException {
        if (zipBytes == null || zipBytes.length == 0) {
            throw new IOException("Bundle zip is empty");
        }
        if (zipBytes.length > MAX_ZIP_BYTES) {
            throw new IOException("Bundle zip is larger than " + MAX_ZIP_BYTES + " bytes");
        }

        Map<String, byte[]> files = new LinkedHashMap<>();
        long unpacked = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (entry.isDirectory()) {
                    if (!name.endsWith("/") || !isSafePath(name.substring(0, name.length() - 1))) {
                        throw new IOException("Bundle zip has an unsafe directory entry: " + name);
                    }
                    continue;
                }
                if (!isSafePath(name)) {
                    throw new IOException("Bundle zip has an unsafe path: " + name);
                }
                if (files.size() >= MAX_ENTRIES) {
                    throw new IOException("Bundle zip has more than " + MAX_ENTRIES + " files");
                }
                if (files.containsKey(name)) {
                    throw new IOException("Bundle zip lists " + name + " twice");
                }

                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[16 * 1024];
                int read;
                while ((read = zip.read(buffer)) >= 0) {
                    unpacked += read;
                    if (unpacked > MAX_UNPACKED_BYTES) {
                        throw new IOException("Bundle unpacks to more than " + MAX_UNPACKED_BYTES + " bytes");
                    }
                    output.write(buffer, 0, read);
                }
                files.put(name, output.toByteArray());
            }
        } catch (IllegalArgumentException exception) {
            throw new IOException("Bundle zip is malformed", exception);
        }

        if (!files.containsKey(ENTRY_PATH)) {
            throw new IOException("Bundle zip has no " + ENTRY_PATH + " at its root");
        }

        return new GrapheneBundleArchive(files);
    }

    /** Whether {@code path} is a plain relative path: segments of safe characters, no dot segments, no backslashes. */
    public static boolean isSafePath(String path) {
        if (path == null || path.isEmpty() || path.length() > MAX_PATH_LENGTH) {
            return false;
        }
        for (String segment : path.split("/", -1)) {
            if (!PATH_SEGMENT.matcher(segment).matches() || segment.equals(".") || segment.equals("..")) {
                return false;
            }
        }
        return true;
    }

    public Map<String, byte[]> files() {
        return files;
    }

    public byte[] file(String path) {
        return files.get(path);
    }
}

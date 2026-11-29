package tytoo.grapheneui.server.bundle;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The detached signature of one server bundle version ({@code <bundle>.sig.json}).
 * <p>
 * The Ed25519 signature covers the canonical JSON of {@code {bundleId, version, sha256, signedAt, expiry}}: keys in
 * alphabetical order, no whitespace, times in epoch seconds. See {@link #canonicalPayload()}.
 * <p>
 * JDK only, so the signing tool runs without Minecraft on the classpath.
 */
public record GrapheneBundleSignature(
        String keyId,
        String bundleId,
        String version,
        String sha256,
        long signedAt,
        long expiry,
        String signatureBase64
) {
    public static final int FORMAT = 1;
    /** The longest a signature may be valid: expiry is the working revocation. */
    public static final long MAX_VALIDITY_SECONDS = 30L * 24L * 60L * 60L;
    /** Tolerance for clock skew when checking {@code signedAt} and {@code expiry}. */
    public static final long CLOCK_SKEW_SECONDS = 24L * 60L * 60L;
    public static final int MAX_JSON_LENGTH = 4096;

    private static final Pattern KEY_ID = Pattern.compile("[0-9a-f]{16}");
    private static final Pattern BUNDLE_ID = Pattern.compile("[a-z0-9][a-z0-9_.:-]{0,63}");
    private static final Pattern VERSION = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._+-]{0,31}");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    private static final String ALGORITHM = "Ed25519";

    public GrapheneBundleSignature {
        Objects.requireNonNull(keyId, "keyId");
        Objects.requireNonNull(bundleId, "bundleId");
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(sha256, "sha256");
        Objects.requireNonNull(signatureBase64, "signatureBase64");
        if (!KEY_ID.matcher(keyId).matches()) {
            throw new IllegalArgumentException("keyId must be 16 lowercase hex characters");
        }
        requireValidBundleId(bundleId);
        requireValidVersion(version);
        if (!SHA256.matcher(sha256).matches()) {
            throw new IllegalArgumentException("sha256 must be 64 lowercase hex characters");
        }
        if (expiry <= signedAt) {
            throw new IllegalArgumentException("expiry must be after signedAt");
        }
    }

    public static void requireValidBundleId(String bundleId) {
        if (bundleId == null || !BUNDLE_ID.matcher(bundleId).matches()) {
            throw new IllegalArgumentException("bundleId must match " + BUNDLE_ID.pattern() + ": " + bundleId);
        }
    }

    public static void requireValidVersion(String version) {
        if (version == null || !VERSION.matcher(version).matches()) {
            throw new IllegalArgumentException("version must match " + VERSION.pattern() + ": " + version);
        }
    }

    public static boolean isSha256Hex(String value) {
        return value != null && SHA256.matcher(value).matches();
    }

    /** The bytes the signature covers. */
    public static String canonicalPayload(String bundleId, String version, String sha256, long signedAt, long expiry) {
        return "{\"bundleId\":" + quote(bundleId)
                + ",\"expiry\":" + expiry
                + ",\"sha256\":" + quote(sha256)
                + ",\"signedAt\":" + signedAt
                + ",\"version\":" + quote(version)
                + "}";
    }

    public String canonicalPayload() {
        return canonicalPayload(bundleId, version, sha256, signedAt, expiry);
    }

    public static GrapheneBundleSignature sign(
            PrivateKey privateKey,
            String keyId,
            String bundleId,
            String version,
            String sha256,
            long signedAt,
            long expiry
    ) throws GeneralSecurityException {
        Signature signer = Signature.getInstance(ALGORITHM);
        signer.initSign(privateKey);
        signer.update(canonicalPayload(bundleId, version, sha256, signedAt, expiry).getBytes(StandardCharsets.UTF_8));
        String signature = Base64.getEncoder().encodeToString(signer.sign());
        return new GrapheneBundleSignature(keyId, bundleId, version, sha256, signedAt, expiry, signature);
    }

    /** Whether the Ed25519 signature over {@link #canonicalPayload()} verifies with {@code publicKey}. */
    public boolean verifies(PublicKey publicKey) {
        try {
            byte[] signatureBytes = Base64.getDecoder().decode(signatureBase64);
            Signature verifier = Signature.getInstance(ALGORITHM);
            verifier.initVerify(publicKey);
            verifier.update(canonicalPayload().getBytes(StandardCharsets.UTF_8));
            return verifier.verify(signatureBytes);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            return false;
        }
    }

    /** Whether {@code expiry - signedAt} stays within {@link #MAX_VALIDITY_SECONDS}. */
    public boolean validityWithinLimit() {
        return expiry - signedAt <= MAX_VALIDITY_SECONDS;
    }

    /** Whether the signature is current at {@code nowSeconds}, with {@link #CLOCK_SKEW_SECONDS} of tolerance. */
    public boolean currentAt(long nowSeconds) {
        return signedAt <= nowSeconds + CLOCK_SKEW_SECONDS && nowSeconds <= expiry + CLOCK_SKEW_SECONDS;
    }

    public String toJson() {
        return "{\n"
                + "  \"format\": " + FORMAT + ",\n"
                + "  \"keyId\": " + quote(keyId) + ",\n"
                + "  \"bundleId\": " + quote(bundleId) + ",\n"
                + "  \"version\": " + quote(version) + ",\n"
                + "  \"sha256\": " + quote(sha256) + ",\n"
                + "  \"signedAt\": " + signedAt + ",\n"
                + "  \"expiry\": " + expiry + ",\n"
                + "  \"signature\": " + quote(signatureBase64) + "\n"
                + "}\n";
    }

    public static GrapheneBundleSignature parse(String json) {
        Objects.requireNonNull(json, "json");
        if (json.length() > MAX_JSON_LENGTH) {
            throw new IllegalArgumentException("Bundle signature JSON is too long");
        }

        Map<String, Object> fields = FlatJson.parse(json);
        Object format = fields.get("format");
        if (!(format instanceof Long formatNumber) || formatNumber != FORMAT) {
            throw new IllegalArgumentException("Unsupported bundle signature format: " + format);
        }

        return new GrapheneBundleSignature(
                stringField(fields, "keyId"),
                stringField(fields, "bundleId"),
                stringField(fields, "version"),
                stringField(fields, "sha256"),
                longField(fields, "signedAt"),
                longField(fields, "expiry"),
                stringField(fields, "signature")
        );
    }

    public static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    /** The key id of a public key: the first 16 hex characters of the SHA-256 of its X.509 encoding. */
    public static String keyIdOf(PublicKey publicKey) {
        return sha256Hex(publicKey.getEncoded()).substring(0, 16);
    }

    private static String stringField(Map<String, Object> fields, String name) {
        if (fields.get(name) instanceof String value) {
            return value;
        }

        throw new IllegalArgumentException("Bundle signature field " + name + " must be a string");
    }

    private static long longField(Map<String, Object> fields, String name) {
        if (fields.get(name) instanceof Long value) {
            return value;
        }

        throw new IllegalArgumentException("Bundle signature field " + name + " must be an integer");
    }

    static String quote(String value) {
        StringBuilder builder = new StringBuilder(value.length() + 2).append('"');
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"' -> builder.append("\\\"");
                case '\\' -> builder.append("\\\\");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                default -> {
                    if (character < 0x20) {
                        builder.append(String.format("\\u%04x", (int) character));
                    } else {
                        builder.append(character);
                    }
                }
            }
        }
        return builder.append('"').toString();
    }

    /** A strict parser for one flat JSON object of string and integer values. */
    static final class FlatJson {
        private final String text;
        private int position;

        private FlatJson(String text) {
            this.text = text;
        }

        static Map<String, Object> parse(String text) {
            FlatJson parser = new FlatJson(text);
            Map<String, Object> fields = parser.object();
            parser.skipWhitespace();
            if (parser.position != text.length()) {
                throw parser.error("trailing characters");
            }
            return fields;
        }

        private Map<String, Object> object() {
            Map<String, Object> fields = new LinkedHashMap<>();
            skipWhitespace();
            expect('{');
            skipWhitespace();
            if (peek() == '}') {
                position++;
                return fields;
            }

            while (true) {
                skipWhitespace();
                String name = string();
                skipWhitespace();
                expect(':');
                skipWhitespace();
                Object value = peek() == '"' ? string() : number();
                if (fields.put(name, value) != null) {
                    throw error("duplicate key " + name);
                }
                skipWhitespace();
                char next = next();
                if (next == '}') {
                    return fields;
                }
                if (next != ',') {
                    throw error("expected , or }");
                }
            }
        }

        private String string() {
            expect('"');
            StringBuilder builder = new StringBuilder();
            while (true) {
                char character = next();
                if (character == '"') {
                    return builder.toString();
                }
                if (character < 0x20) {
                    throw error("control character in string");
                }
                if (character != '\\') {
                    builder.append(character);
                    continue;
                }

                char escaped = next();
                switch (escaped) {
                    case '"', '\\', '/' -> builder.append(escaped);
                    case 'n' -> builder.append('\n');
                    case 'r' -> builder.append('\r');
                    case 't' -> builder.append('\t');
                    case 'b' -> builder.append('\b');
                    case 'f' -> builder.append('\f');
                    case 'u' -> {
                        if (position + 4 > text.length()) {
                            throw error("short unicode escape");
                        }
                        builder.append((char) Integer.parseInt(text.substring(position, position + 4), 16));
                        position += 4;
                    }
                    default -> throw error("bad escape");
                }
            }
        }

        private Long number() {
            int start = position;
            if (peek() == '-') {
                position++;
            }
            while (position < text.length() && Character.isDigit(text.charAt(position))) {
                position++;
            }
            if (start == position || (position - start == 1 && text.charAt(start) == '-')) {
                throw error("expected a string or an integer");
            }
            try {
                return Long.parseLong(text.substring(start, position));
            } catch (NumberFormatException exception) {
                throw error("integer out of range");
            }
        }

        private void skipWhitespace() {
            while (position < text.length() && Character.isWhitespace(text.charAt(position))) {
                position++;
            }
        }

        private char peek() {
            if (position >= text.length()) {
                throw error("unexpected end");
            }
            return text.charAt(position);
        }

        private char next() {
            char character = peek();
            position++;
            return character;
        }

        private void expect(char expected) {
            if (next() != expected) {
                throw error("expected " + expected);
            }
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException("Invalid bundle signature JSON at " + position + ": " + message);
        }
    }
}
